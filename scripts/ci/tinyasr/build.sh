#!/usr/bin/env bash
# Builds libxgramasr.so (tinyasr, tinylid and XGram's JNI bridge) for the phone, and a small program for the runner to
# measure the very same static library with.
#   build.sh <tinyasr source> <rust folder> <ndk folder> <output folder>
#
#   <output>/so/<abi>/libxgramasr.so          for the APK: stripped, only the bridge's functions visible, 16 KB pages
#   <output>/symbols/<abi>/libxgramasr.so     the same with its symbol names, to read crash reports
#   <output>/bench/<abi>/bench                static program (bench.c)
#   <output>/host/libxgramasr.so              for the runner's Java, to check the bridge
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)
src=$(cd "$1" && pwd)
rust=$(cd "$2" && pwd)
ndk=$(cd "$3" && pwd)
mkdir -p "$4"
out=$(cd "$4" && pwd)
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
bridge="$root/app/jni/tinyasr"
target="$out/cargo"
api=24

# tinyasr has no dependencies, so its lock file names only itself
cp "$bridge/Cargo.lock" "$src/Cargo.lock"
if grep -A1 '^\[dependencies\]' "$src/Cargo.toml" | tail -n 1 | grep -q '='; then
  echo "tinyasr has dependencies now: write a new app/jni/tinyasr/Cargo.lock" >&2
  exit 1
fi

export RUSTC="$rust/bin/rustc" CARGO_TARGET_DIR="$target" CARGO_INCREMENTAL=0 SOURCE_DATE_EPOCH=0
"$RUSTC" --version
"$bin/clang" --version | head -n 1

library() { # <rust target> [flag]
  # paths of this machine stay out of the library
  local flags="--remap-path-prefix=$src=tinyasr"$'\x1f'"--remap-path-prefix=$rust=rust"$'\x1f'"-Cdebuginfo=0"
  [[ -n "${2:-}" ]] && flags+=$'\x1f'"$2"
  (cd "$src" && CARGO_ENCODED_RUSTFLAGS="$flags" "$rust/bin/cargo" rustc --locked --offline --release \
    --features c-api --crate-type staticlib --target "$1")
}

for abi in arm64-v8a armeabi-v7a x86_64; do
  extra=
  case "$abi" in
    arm64-v8a) triple=aarch64-linux-android clang=aarch64-linux-android ;;
    # NEON, as the NDK does for C code; Rust leaves it off for this target
    armeabi-v7a) triple=armv7-linux-androideabi clang=armv7a-linux-androideabi extra=-Ctarget-feature=+neon ;;
    x86_64) triple=x86_64-linux-android clang=x86_64-linux-android ;;
  esac
  echo "::group::$abi"
  library "$triple" "$extra"
  archive="$target/$triple/release/libtinyasr.a"
  mkdir -p "$out/so/$abi" "$out/symbols/$abi" "$out/bench/$abi"
  "$bin/clang" "--target=$clang$api" -shared -fPIC -O2 -Wall -Wextra -Wno-unused-parameter -Werror \
    "-ffile-prefix-map=$root=xgram" "-I$src/include" "$bridge/tinyasr_jni.c" "$archive" \
    -Wl,-soname,libxgramasr.so "-Wl,--version-script=$bridge/exports.map" -Wl,--exclude-libs,ALL -Wl,--gc-sections \
    -Wl,--icf=safe -Wl,--no-undefined -Wl,-z,max-page-size=16384 -Wl,--build-id=sha1 -lm -ldl \
    -o "$out/symbols/$abi/libxgramasr.so"
  "$bin/llvm-strip" --strip-all -o "$out/so/$abi/libxgramasr.so" "$out/symbols/$abi/libxgramasr.so"
  # The NDK's static C library has a copy of Rust's standard library too, so the program sees only tinyasr's own functions
  "$bin/ld.lld" -r --whole-archive "$archive" -o "$target/$abi.o"
  "$bin/llvm-objcopy" --wildcard --keep-global-symbol='tinyasr_*' --keep-global-symbol='tinylid_*' "$target/$abi.o"
  "$bin/clang" "--target=$clang$api" -static -O2 -Wall "-I$src/include" "$root/scripts/ci/tinyasr/bench.c" "$target/$abi.o" \
    -Wl,--gc-sections -lm -ldl -o "$out/bench/$abi/bench"
  echo "::endgroup::"
done

echo "::group::host"
library x86_64-unknown-linux-gnu
java_home=${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}
mkdir -p "$out/host"
cc -shared -fPIC -O2 "-I$src/include" "-I$java_home/include" "-I$java_home/include/linux" "$bridge/tinyasr_jni.c" \
  "$target/x86_64-unknown-linux-gnu/release/libtinyasr.a" "-Wl,--version-script=$bridge/exports.map" \
  -Wl,--no-undefined -lm -ldl -lpthread -o "$out/host/libxgramasr.so"
echo "::endgroup::"

# What must be true of every library that goes into the APK
{
  echo "| ABI | libxgramasr.so | gzipped | page alignment | needs |"
  echo "|---|---|---|---|---|"
  for abi in arm64-v8a armeabi-v7a x86_64; do
    so="$out/so/$abi/libxgramasr.so"
    align=$("$bin/llvm-readelf" -lW "$so" | awk '$1 == "LOAD" { print $NF }' | sort -u | tr '\n' ' ')
    needs=$("$bin/llvm-readelf" -d "$so" | sed -n 's/.*(NEEDED).*\[\(.*\)\]/\1/p' | tr '\n' ' ')
    echo "| $abi | $(stat -c %s "$so") | $(gzip -9 -n -c "$so" | wc -c) | $align | $needs |"
    [[ "$align" == "0x4000 " ]] || { echo "$abi isn't aligned to 16 KB: $align" >&2; exit 1; }
    others=$("$bin/llvm-nm" -D --defined-only "$so" | awk '{ print $NF }' | grep -vc '^Java_com_fahadali_xgram_chats_XgramTinyAsr_' || true)
    [[ "$others" == 0 ]] || { echo "$abi shows $others functions besides the bridge" >&2; exit 1; }
  done
} | tee "$out/sizes.md"
(cd "$out" && sha256sum so/*/libxgramasr.so | tee SHA256SUMS.txt)
