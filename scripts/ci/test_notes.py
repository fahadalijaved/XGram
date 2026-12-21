#!/usr/bin/env python3
"""The test channel's notes: one commit subject per line, cut to what fits in one Telegram post.

    git log --no-merges --format=%s A..B | python3 scripts/ci/test_notes.py > notes/test.txt

Reads everything first (never closes the pipe early: with pipefail that failed the job once there were many changes).
"""
import sys

LINE, TOTAL = 150, 3400  # characters; a post holds 4096 with its heading


def shorten(subject):
    if len(subject) <= LINE:
        return subject
    cut = subject[:LINE]
    for mark in (". ", ": ", "; ", ", ", " "):  # at the end of a thought if there is one, else of a word
        i = cut.rfind(mark)
        if i >= LINE // 3:
            return cut[:i].rstrip(".,;:") + "…"
    return cut + "…"


def main():
    subjects = [line.strip() for line in sys.stdin.buffer.read().decode("utf-8", "replace").splitlines() if line.strip()]
    out, used = [], 0
    for i, subject in enumerate(subjects):
        line = "• " + shorten(subject)
        if used + len(line) + 1 > TOTAL:
            out.append("…and %d more" % (len(subjects) - i))
            break
        out.append(line)
        used += len(line) + 1
    sys.stdout.buffer.write(("\n".join(out) + "\n").encode("utf-8") if out else b"")


if __name__ == "__main__":
    main()
