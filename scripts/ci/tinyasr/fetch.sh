#!/usr/bin/env bash
# Downloads a group of pins.txt into a folder and checks every file against its SHA-256.
#   fetch.sh <group> <folder>
set -euo pipefail
here=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
group=$1
folder=$2
mkdir -p "$folder"

found=0
while read -r name hash file url; do
  [[ "$name" == "$group" ]] || continue
  found=1
  curl -sSfL --retry 4 --retry-delay 5 -o "$folder/$file" "$url"
  echo "$hash  $folder/$file" | sha256sum -c -
done < "$here/pins.txt"
[[ "$found" == 1 ]] || { echo "No group $group in pins.txt" >&2; exit 1; }
