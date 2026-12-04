#!/usr/bin/env python3
"""Readable Telegram notes (parse_mode=HTML) from commit subjects.

    git log --format='%s' RANGE | notes_html.py --heading TEXT --max-chars N [--more-url URL]

Commit subjects are written for users ("Profile music: edit a song's name ..."), so the notes group them by the
part before the first colon (the feature) and list what changed under it:

    <b>What's new</b>
    Profile music · Translation · Birthdays
    <blockquote expandable><b>Profile music</b>
    • Edit a song's name and artist ...
    ...</blockquote>

The feature line stays visible; the details are in an expandable quote (Telegram's collapsed block), so the post is
short until opened. Build and CI housekeeping (TDLib upgrades, upstream markers, CI, build fixes) is left out.
Escapes & < > and { (the bot fills {{NAME}} placeholders in .html notes). Visible text stays under --max-chars.
"""
import argparse
import html
import re
import sys

SKIP = re.compile(r"^(upgrade tdlib|upstream|ci\b|ci:|build\b|build:|docs?:|chore|refactor|merge|bump|revert \"?ci)", re.I)
BUILD_FIX = re.compile(r"(stopped|broke|fix(es|ed)?) the build|build (fix|error)", re.I)


def esc(text):
    return html.escape(text, quote=False).replace("{", "&#123;")


def shorten(text, limit):
    if len(text) <= limit:
        return text
    cut = text[:limit].rsplit(" ", 1)[0].rstrip(",;:(—-")
    return cut + "…"


def split(subject):
    """("Profile music", "Edit a song's name ...") or (None, subject)."""
    m = re.match(r"^([^:]{2,48}):\s+(.+)$", subject)
    if not m or "(" in m.group(1) and ")" not in m.group(1):
        return None, subject
    head, rest = m.group(1).strip(), m.group(2).strip()
    return head, rest[:1].upper() + rest[1:]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--heading", default="What's new")
    ap.add_argument("--footer", default="")
    ap.add_argument("--max-chars", type=int, default=3500)
    ap.add_argument("--item-chars", type=int, default=220)
    args = ap.parse_args()

    groups = {}   # feature -> items, in the order features first appear (newest first, as git log lists them)
    other = []
    for line in sys.stdin.read().splitlines():
        subject = line.strip()
        if not subject or SKIP.search(subject) or BUILD_FIX.search(subject):
            continue
        head, rest = split(subject)
        if head is None:
            other.append(subject)
        else:
            groups.setdefault(head, []).append(rest)
    # Close names ("Chat theme" / "Chat themes") share a group
    merged = {}
    for head, items in groups.items():
        key = next((k for k in merged if k.lower().rstrip("s") == head.lower().rstrip("s")), head)
        merged.setdefault(key, []).extend(items)
    if other:
        merged.setdefault("Also", []).extend(other)

    if not merged:
        print("<i>Fixes and improvements under the hood.</i>")
        return

    out_visible = 0
    lines_head = ["<b>%s</b>" % esc(args.heading), esc(" · ".join(merged.keys()))]
    out_visible += sum(len(html.unescape(re.sub("<[^>]+>", "", l))) + 1 for l in lines_head)
    body = []
    dropped = 0
    budget = args.max_chars - out_visible - len(args.footer) - 40
    for head, items in merged.items():
        block = ["<b>%s</b>" % esc(head)]
        cost = len(head) + 1
        for item in items:
            text = "• " + shorten(item, args.item_chars)
            if cost + len(text) + 1 > budget:
                dropped += 1
                continue
            block.append(esc(text))
            cost += len(text) + 1
        if len(block) > 1:
            body.extend(block)
            budget -= cost
        else:
            dropped += len(items)
    if dropped:
        body.append("<i>…and %d more change%s</i>" % (dropped, "" if dropped == 1 else "s"))
    print("\n".join(lines_head))
    print("<blockquote expandable>" + "\n".join(body) + "</blockquote>")
    if args.footer:
        print(args.footer)


if __name__ == "__main__":
    main()
