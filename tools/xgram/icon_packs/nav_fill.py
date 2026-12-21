#!/usr/bin/env python3
"""The navigation bar's filled icons (Glide): each pack's own drawing with a soft fill inside.

Phosphor, MingCute and Pixel only have outlines. The selected tab's icon is the same drawing with its inside filled as
the XGram Duotone pack does it (which is the filled twin of XGram Line), so only the fill comes in as a tab is selected:
no line moves.

    python3 tools/xgram/icon_packs/nav_fill.py      # writes app/src/main/res/drawable/xgram_nav_fill_*.xml
"""
import os
import re
import xml.etree.ElementTree as ET

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..")
RES = os.path.join(ROOT, "app", "src", "main", "res", "drawable")
A = "{http://schemas.android.com/apk/res/android}"
ALPHA = "0.32"  # as XGram Duotone
ARGS = {"m": 2, "l": 2, "h": 1, "v": 1, "c": 6, "s": 4, "q": 4, "t": 2, "a": 7, "z": 0}

# The closed outlines to fill, as (path, subpath); two of them: the second is a hole in the first
FILLS = {
    "xgf": {"chat_bubble": [(0, 0)], "phone": [(0, 0)], "notifications": [(0, 0), (0, 1)], "article": [(0, 0)],
            "settings": [(0, 2), (0, 1)], "contacts": [(0, 0)]},
    "xgm": {"chat_bubble": [(0, 2)], "phone": [(0, 0)], "notifications": [(0, 1)], "article": [(0, 0)],
            "settings": [(0, 0), (1, 0)], "contacts": [(0, 4)]},
}
PIXEL = ["chat_bubble", "phone", "notifications", "article", "settings", "contacts"]


def fmt(v):
    return ("%.3f" % v).rstrip("0").rstrip(".")


def read_args(data, i, letter):
    """The numbers of one command from i on; an arc's two flags may be glued to what follows."""
    out = []
    for n in range(ARGS[letter.lower()]):
        while i < len(data) and data[i] in " ,\n":
            i += 1
        if letter.lower() == "a" and n in (3, 4):
            out.append(float(data[i]))
            i += 1
            continue
        m = re.compile(r"-?(?:\d+\.\d*|\.\d+|\d+)(?:e-?\d+)?").match(data, i)
        out.append(float(m.group()))
        i = m.end()
    return out, i


def subpaths(data):
    """The subpaths of a path, each starting with its own absolute M."""
    out, x, y, sx, sy, i, letter = [], 0.0, 0.0, 0.0, 0.0, 0, None
    while True:
        while i < len(data) and data[i] in " ,\n":
            i += 1
        if i >= len(data):
            break
        if data[i].isalpha():
            letter = data[i]
            i += 1
        low, rel = letter.lower(), letter.islower()
        args, i = read_args(data, i, letter)
        if low == "m":
            x, y = (x + args[0], y + args[1]) if rel else (args[0], args[1])
            sx, sy = x, y
            out.append(["M%s %s" % (fmt(x), fmt(y))])
            letter = "l" if rel else "L"
            continue
        if low == "z":
            out[-1].append("Z")
            x, y = sx, sy
            letter = None
            continue
        if out[-1][-1] == "Z":  # drawing goes on from the start of the one just closed
            out.append(["M%s %s" % (fmt(x), fmt(y))])
        out[-1].append(letter + " ".join(fmt(a) for a in args))
        if low == "h":
            x = x + args[0] if rel else args[0]
        elif low == "v":
            y = y + args[0] if rel else args[0]
        else:
            x, y = (x + args[-2], y + args[-1]) if rel else (args[-2], args[-1])
    return ["".join(p) if p[-1] == "Z" else "".join(p) + "Z" for p in out]


def points(sub):
    """The corners of a Pixel subpath (straight lines along the grid)."""
    out, x, y = [], 0, 0
    for letter, num in re.findall(r"([a-zA-Z])([^a-zA-Z]*)", sub):
        a = [float(v) for v in re.findall(r"-?\d+(?:\.\d+)?", num)]
        if letter == "M":
            x, y = a
        elif letter in "hH":
            x = x + a[0] if letter == "h" else a[0]
        elif letter in "vV":
            y = y + a[0] if letter == "v" else a[0]
        elif letter in "lL":
            x, y = (x + a[0], y + a[1]) if letter == "l" else a
        else:
            continue
        out.append((x, y))
    return out


def pixel_inside(paths, size=24):
    """The grid's cells closed in by the drawing, as one path of runs."""
    drawn = [[False] * size for _ in range(size)]
    for data in paths:
        polys = [points(s) for s in subpaths(data)]
        for r in range(size):
            for c in range(size):
                cx, cy, inside = c + .5, r + .5, False
                for poly in polys:
                    for (x1, y1), (x2, y2) in zip(poly, poly[1:] + poly[:1]):
                        if (y1 > cy) != (y2 > cy) and cx < x1 + (cy - y1) * (x2 - x1) / (y2 - y1):
                            inside = not inside
                drawn[r][c] = drawn[r][c] or inside
    outside, todo = set(), [(-1, -1)]
    while todo:
        r, c = todo.pop()
        if (r, c) in outside or not (-1 <= r <= size and -1 <= c <= size):
            continue
        if 0 <= r < size and 0 <= c < size and drawn[r][c]:
            continue
        outside.add((r, c))
        todo += [(r + 1, c), (r - 1, c), (r, c + 1), (r, c - 1)]
    out = []
    for r in range(size):
        c = 0
        while c < size:
            start = c
            while c < size and not drawn[r][c] and (r, c) not in outside:
                c += 1
            if c > start:
                out.append("M%d %dh%dv1h-%dz" % (start, r, c - start, c - start))
            c = max(c, start + 1)
    return "".join(out)


def write(pack, name, fill):
    with open(os.path.join(RES, "%s_%s.xml" % (pack, name)), encoding="utf-8") as f:
        text = f.read()
    path = ('  <path\n    android:pathData="%s"\n    android:fillColor="#FF000000"\n    android:fillAlpha="%s"\n'
            '    android:fillType="evenOdd" />\n' % (fill, ALPHA))
    text = re.sub(r"<!-- .*? -->", "<!-- %s_%s with a soft fill, generated by tools/xgram/icon_packs/nav_fill.py -->" % (pack, name), text, count=1)
    i = text.index("  <path")
    with open(os.path.join(RES, "xgram_nav_fill_%s_%s.xml" % (pack[-1], name)), "w", encoding="utf-8") as f:
        f.write(text[:i] + path + text[i:])


def paths_of(pack, name):
    root = ET.parse(os.path.join(RES, "%s_%s.xml" % (pack, name))).getroot()
    return [p.get(A + "pathData") for p in root.iter("path")]


def main():
    for pack, icons in FILLS.items():
        for name, picks in icons.items():
            subs = [subpaths(p) for p in paths_of(pack, name)]
            write(pack, name, "".join(subs[p][s] for p, s in picks))
    for name in PIXEL:
        write("xgp", name, pixel_inside(paths_of("xgp", name)))


if __name__ == "__main__":
    main()
