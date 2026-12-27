#!/usr/bin/env python3
"""Turns the downloaded recordings into the clips the check runs on.

    prepare.py <downloads> <clips>

Every clip is written twice as raw 16 kHz mono 16-bit samples: "clean" as recorded, and "voice" as XGram would hand it
over from a voice message: up to 48 kHz, OGG/Opus at 32 kbit/s (app/jni/voice.c), decoded, and down to 16 kHz with the
same mean of every three samples as XgramLocalSpeech.decode(). clips/clips.json lists them with their references.
"""
import csv
import io
import json
import pathlib
import sys
import tarfile

import numpy as np
import soundfile as sf

RATE = 16000
# FLEURS folder, language, how many clips (None: the whole test split). Fewer than all: evenly spread over the
# sentences in the order of their numbers, one recording each, so nobody picks them.
SETS = [("ur_pk", "ur", None), ("en_us", "en", None), ("hi_in", "hi", 30), ("ru_ru", "ru", 10), ("ar_eg", "ar", 10)]
SMALLEST_BITRATE, LARGEST_BITRATE = 6000, 256000  # libsndfile's compression_level goes from one to the other
VOICE_BITRATE = 32000


def write(path, samples):
    path.parent.mkdir(parents=True, exist_ok=True)
    np.clip(np.trunc(samples), -32768, 32767).astype("<i2").tofile(path)


def up_to_48(x):
    n = len(x)
    spectrum = np.fft.rfft(x)
    wide = np.zeros(n * 3 // 2 + 1, dtype=complex)
    wide[: len(spectrum)] = spectrum
    return np.fft.irfft(wide, n * 3) * 3


def as_voice_message(x):
    """float samples at 16 kHz -> 16-bit samples as XGram's decoder makes them"""
    encoded = io.BytesIO()
    level = (LARGEST_BITRATE - VOICE_BITRATE) / (LARGEST_BITRATE - SMALLEST_BITRATE)
    sf.write(encoded, np.clip(up_to_48(x), -1, 1), RATE * 3, format="OGG", subtype="OPUS", compression_level=level)
    size = encoded.tell()
    encoded.seek(0)
    decoded, rate = sf.read(encoded, dtype="int16")
    assert rate == RATE * 3 and decoded.ndim == 1
    groups = decoded[: len(decoded) // 3 * 3].astype(np.int64).reshape(-1, 3).sum(axis=1)
    return np.trunc(groups / 3), size


def louder(samples):
    """Its loudest thousandth at half of the full range, but at most 30 times as loud -> the samples, how loud it was"""
    peak = max(1.0, float(np.quantile(np.abs(samples), 0.999)))
    return samples * min(16384 / peak, 30), peak


def read_wav(data):
    x, rate = sf.read(io.BytesIO(data), dtype="float64")
    assert rate == RATE and x.ndim == 1, (rate, x.shape)
    return x


def main():
    downloads, clips = map(pathlib.Path, sys.argv[1:3])
    listed, encoded_bytes, encoded_seconds = [], 0, 0.0

    def add(name, kind, language, data, **more):
        nonlocal encoded_bytes, encoded_seconds
        x = read_wav(data)
        voice, size = as_voice_message(x)
        encoded_bytes += size
        encoded_seconds += len(x) / RATE
        files = {}
        level, peak = louder(voice)
        for variant, samples in (("clean", x * 32768), ("voice", voice), ("level", level)):
            path = clips / variant / f"{name}.s16"
            write(path, samples)
            files[variant] = str(path)
        listed.append({"name": name, "set": kind, "language": language, "seconds": len(x) / RATE,
                       "loudness": 20 * float(np.log10(peak / 32768)), **files, **more})

    for folder, language, count in SETS:
        with open(downloads / f"{folder}.tsv", encoding="utf-8", newline="") as f:
            rows = sorted(csv.reader(f, delimiter="\t", quoting=csv.QUOTE_NONE), key=lambda r: (int(r[0]), r[1]))
        if count is not None:
            first = list({r[0]: r for r in reversed(rows)}.values())[::-1]
            rows = [first[i * len(first) // count] for i in range(count)]
        wanted = {r[1]: r for r in rows}
        with tarfile.open(downloads / f"{folder}.tar.gz") as tar:
            for member in tar:
                row = wanted.pop(pathlib.PurePosixPath(member.name).name, None) if member.isfile() else None
                if row is not None:
                    add(f"{language}/{row[1][:-4]}", language, language, tar.extractfile(member).read(),
                        sentence=int(row[0]), reference=row[3], written=row[2], gender=row[6])
        assert not wanted, f"{folder}: {len(wanted)} recordings are missing"

    for i in (1, 2, 3):
        reference = (downloads / f"mixed{i}.txt").read_text(encoding="utf-8").strip()
        add(f"mixed/{i}", "mixed", "ur", (downloads / f"mixed{i}.wav").read_bytes(),
            sentence=i, reference=reference, written=reference, gender="MALE")

    listed.sort(key=lambda c: (c["set"], c["sentence"], c["name"]))

    # nothing to hear: silence, and quiet noise
    noise = np.random.default_rng(1).normal(0, 300, RATE * 5)
    write(clips / "empty" / "silence.s16", np.zeros(RATE * 5))
    write(clips / "empty" / "noise.s16", noise)

    # long recordings, for the memory they take: clips one after another with half a second in between
    for language in ("ur", "en"):
        parts, said, seconds = [], [], 0.0
        for clip in (c for c in listed if c["set"] == language):
            parts += [np.fromfile(clip["voice"], dtype="<i2"), np.zeros(RATE // 2, dtype="<i2")]
            said.append(clip["reference"])
            seconds += clip["seconds"] + 0.5
            if seconds > 600:
                break
        whole = np.concatenate(parts).astype(np.float64)
        write(clips / "long" / f"{language}.s16", whole)
        write(clips / "long" / f"{language}-level.s16", louder(whole)[0])
        (clips / "long" / f"{language}.txt").write_text(" ".join(said), encoding="utf-8")

    (clips / "clips.json").write_text(json.dumps(listed, ensure_ascii=False, indent=1), encoding="utf-8")
    for kind in sorted({c["set"] for c in listed}):
        chosen = [c for c in listed if c["set"] == kind]
        print(f"{kind}: {len(chosen)} clips, {sum(c['seconds'] for c in chosen) / 60:.1f} minutes")
    print(f"Opus: {encoded_bytes * 8 / encoded_seconds / 1000:.1f} kbit/s")


if __name__ == "__main__":
    main()
