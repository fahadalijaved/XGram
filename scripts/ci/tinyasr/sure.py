#!/usr/bin/env python3
"""How sure is tinyasr of each word (xgram.patch adds it), and does that help with Urdu and English in one recording?

    sure.py <bench> <packs> <clips>

1. Are the words it isn't sure of the wrong ones?
2. Heard with the pack of the other language, is it less sure? Then that tells the language, also of a few words.
3. Everything heard in both languages and the surer words kept, against what the app does now (phrases.py). What is
   tuned is tuned on one half of the recordings and measured on the other.
"""
import array
import collections
import concurrent.futures
import itertools
import json
import pathlib
import random
import sys
import tempfile

import measure
from measure import plain, say, words_of
from phrases import PACKS, RATE, SURE, choose, gaps, split

FRAME = 0.04


def aligned(reference, words):
    """reference: [word], words: [(word, ...)] -> for each of words, is it right?"""
    n, m = len(reference), len(words)
    table = [list(range(m + 1))] + [[i] + [0] * m for i in range(1, n + 1)]
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            table[i][j] = min(table[i - 1][j] + 1, table[i][j - 1] + 1, table[i - 1][j - 1] + (reference[i - 1] != words[j - 1][0]))
    right, i, j = [False] * m, n, m
    while i and j:
        if table[i][j] == table[i - 1][j - 1] + (reference[i - 1] != words[j - 1][0]):
            i, j = i - 1, j - 1
            right[j] = reference[i] == words[j][0]
        elif table[i][j] == table[i][j - 1] + 1:
            j -= 1
        else:
            i -= 1
    return right


def pick(heard, seconds, own, setting):
    """heard: {language: words}, own: [(language of the phrase, from, to)] in seconds -> the words kept, in order.
    Every moment belongs to one language: the one that is surer of what it wrote there, and changing costs something."""
    key, cost, trust = setting
    frames = int(seconds / FRAME) + 1
    worth = {}
    for language in PACKS:
        row = [0.0] * frames
        for w in heard[language]:
            for i in range(int(w["start"] / FRAME), min(frames, max(int(w["end"] / FRAME), int(w["start"] / FRAME) + 1))):
                row[i] = w[key]
        for code, start, end in own:
            if code == language:
                for i in range(int(start / FRAME), min(frames, int(end / FRAME))):
                    row[i] += trust
        worth[language] = row
    a, b = PACKS
    cost /= FRAME
    best, back = {a: 0.0, b: 0.0}, []
    for i in range(frames):
        step = {}
        came = {}
        for language, other in ((a, b), (b, a)):
            stay, change = best[language], best[other] - cost
            came[language] = language if stay >= change else other
            step[language] = max(stay, change) + worth[language][i]
        best = step
        back.append(came)
    language, path = max(best, key=best.get), [None] * frames
    for i in range(frames - 1, -1, -1):
        path[i] = language
        language = back[i][language]
    kept = []
    for language in PACKS:
        for w in heard[language]:
            middle = min(frames - 1, int((w["start"] + w["end"]) / 2 / FRAME))
            if path[middle] == language:
                kept.append(w)
    return sorted(kept, key=lambda w: w["start"])


def main():
    bench = measure.Bench([sys.argv[1]], sys.argv[2])
    root = pathlib.Path(sys.argv[3])
    listed = json.loads((root / "clips.json").read_text(encoding="utf-8"))
    draw = random.Random(7)
    clips = {}
    for language in PACKS:
        clips[language] = [c for c in listed if c["set"] == language and c["seconds"] <= 14]
        draw.shuffle(clips[language])
        clips[language] = clips[language][:180]
    pool = concurrent.futures.ThreadPoolExecutor(2)

    with tempfile.TemporaryDirectory() as folder:
        number = itertools.count()

        def file(data):
            path = pathlib.Path(folder) / f"{next(number)}.s16"
            path.write_bytes(data.tobytes())
            return path

        def sound(path):
            return array.array("h", pathlib.Path(path).read_bytes())

        def hear(files, beam=4):
            """files: {language: [file]} -> {language: [words]}, both packs at the same time"""
            def one(language):
                own = files[language]
                return [words_of(x) for x in bench.asr(PACKS[language], [(language, f) for f in own], beam=beam)[1]] if own else []
            return dict(zip(PACKS, pool.map(one, PACKS)))

        def detect(files):
            return [(x["code"], x["p"]) for x in bench.lid(files, "en,ur")[1]] if files else []

        # 1. each clip with its own pack
        own = hear({x: [c["level"] for c in clips[x]] for x in PACKS})
        say("## Are the words it isn't sure of the wrong ones?\n")
        say("\"Low\" is its least sure piece of a word, \"sure\" the average of all its pieces.\n")
        say("| Speech | By | Under | Words | Wrong ones found | Right ones marked by mistake | Clips with a mistake found | Clips without one marked |\n|---|---|---|---|---|---|---|---|")
        for language in PACKS:
            judged = []
            for c, words in zip(clips[language], own[language]):
                flat = [(x, w["low"], w["sure"]) for w in words for x in plain(w["text"], language, True).split()]
                c["heard"], c["right"] = words, aligned(plain(c["reference"], language, True).split(), flat)
                c["perfect"] = plain(c["reference"], language, True).split() == [x[0] for x in flat]
                judged.append((c["perfect"], [(ok, *x[1:]) for ok, x in zip(c["right"], flat)]))
            words = [w for _, of in judged for w in of]
            for by, at in (("low", 1), ("sure", 2)):
                for under in (0.3, 0.4, 0.5, 0.6, 0.7, 0.8):
                    wrong, right = [w for w in words if not w[0]], [w for w in words if w[0]]
                    bad, good = [of for ok, of in judged if not ok], [of for ok, of in judged if ok]
                    share = lambda some, test: f"{100 * sum(map(test, some)) / max(1, len(some)):.0f} %"
                    marked = lambda of: any(w[at] < under for w in of)
                    say(f"| {language} | {by} | {under} | {len(words)} | {share(wrong, lambda w: w[at] < under)} | {share(right, lambda w: w[at] < under)} | {share(bad, marked)} | {share(good, marked)} |")

        # 2. a few seconds with both packs
        say("\n## Does it tell the language?\n")
        say("How often its own pack is surer (all words, by their length), against the language detector.\n")
        say("| Speech | Seconds | Low | Sure | Detector |\n|---|---|---|---|---|")
        for language in PACKS:
            for seconds in (1, 2, 3, 6):
                files = [file(sound(c["level"])[RATE // 2:RATE // 2 + int(seconds * RATE)]) for c in clips[language][:120]]
                both = hear({x: files for x in PACKS})
                found = detect(files)
                other = next(x for x in PACKS if x != language)

                def total(words, key):
                    return sum(w[key] * max(FRAME, w["end"] - w["start"]) for w in words)

                cells = [sum(total(a, key) > total(b, key) for a, b in zip(both[language], both[other])) for key in ("low", "sure")]
                cells.append(sum(code == language for code, _ in found))
                say(f"| {language} | {seconds} | " + " | ".join(f"{100 * x / len(files):.0f} %" for x in cells) + " |")

        # 3. recordings in both languages
        room = random.Random(8)

        def quiet(seconds):
            return array.array("h", (room.randint(-30, 30) for _ in range(int(RATE * seconds))))

        recordings = []

        def add(kind, parts, pause):
            """parts: [(language, sound, reference)]"""
            data, reference = array.array("h"), []
            for _, piece, text in parts:
                data += piece + quiet(pause)
                reference.append(text)
            recordings.append({"kind": kind, "data": data, "reference": " ".join(reference)})

        stock = {x: list(clips[x]) for x in PACKS}
        for kind, orders in (("sentences", [["ur", "en", "ur"], ["en", "ur", "en"]] * 12), ("only ur", [["ur"] * 2] * 20), ("only en", [["en"] * 2] * 20)):
            for order in orders:
                chosen = [(x, stock[x].pop()) for x in order]
                add(kind, [(x, sound(c["level"]), c["reference"]) for x, c in chosen], 0.5)

        # a few words of each, without a pause: cut out of clips that were heard without a mistake
        pieces = {x: [] for x in PACKS}
        for language in PACKS:
            for c in clips[language]:
                if not c["perfect"]:
                    continue
                data, words, at = sound(c["level"]), c["heard"], 0
                while len(words) - at >= 3:
                    many = draw.randint(3, 6)
                    some = words[at:at + many]
                    cuts = []
                    for before, after in ((words[at - 1] if at else None, some[0]), (some[-1], words[at + many] if at + many < len(words) else None)):
                        if before is None:
                            cuts.append(max(0, int((after["start"] - 0.1) * RATE)))
                        elif after is None:
                            cuts.append(min(len(data), int((before["end"] + 0.2) * RATE)))
                        else:
                            low, high = int((before["end"] - 0.08) * RATE), int((after["start"] + 0.08) * RATE)
                            step = RATE // 100
                            cuts.append(min(range(max(0, low), min(high, len(data) - step), step), key=lambda i: sum(abs(x) for x in data[i:i + step]), default=low))
                    if cuts[1] - cuts[0] > RATE // 2:
                        pieces[language].append((language, data[cuts[0]:cuts[1]], " ".join(w["text"] for w in some)))
                    at += many
            draw.shuffle(pieces[language])
        for n in range(48):
            order = ["ur", "en"] * 3 if n % 2 else ["en", "ur"] * 3
            if all(len(pieces[x]) >= 3 for x in PACKS):
                add("a few words", [pieces[x].pop() for x in order], 0.06)

        for c in listed:
            if c["set"] == "mixed":
                recordings.append({"kind": "clinic", "data": sound(c["level"]), "reference": c["reference"]})

        say("\n## Mistakes in recordings with both languages\n")
        say(", ".join(f"{kind}: {many}" for kind, many in collections.Counter(r["kind"] for r in recordings).items()) + " recordings\n")
        firsts = detect([file(r["data"][:30 * RATE]) for r in recordings])
        cuts = []
        for r in recordings:
            r["phrases"] = split(r["data"])
            cuts += [file(r["data"][a:min(b, a + 10 * RATE)]) for a, b in r["phrases"]]
        found = iter(detect(cuts))
        runs = []
        for i, (r, (first, _)) in enumerate(zip(recordings, firsts)):
            answers = [(*next(found), min(b - a, 10 * RATE)) for a, b in r["phrases"]]
            r["own"] = [(x, a / RATE, b / RATE) for x, (a, b) in zip(choose(first, answers, SURE), r["phrases"])]
            for x, a, b in r["own"]:
                if runs and runs[-1][0] == i and runs[-1][1] == x:
                    runs[-1][3] = b
                else:
                    runs.append([i, x, a, b])

        def part(i, a, b):
            return file(recordings[i]["data"][int(a * RATE):int(b * RATE)])

        def moved(words, by):
            return [{**w, "start": w["start"] + by, "end": w["end"] + by} for w in words]

        def join(words, more):
            return sorted(words + more, key=lambda w: w["start"])

        # as the app does it now: every run of phrases in its own language, long gaps again in the other
        for r in recordings:
            r["now"] = []
        lists = {x: [run for run in runs if run[1] == x] for x in PACKS}
        said = hear({x: [part(i, a, b) for i, _, a, b in lists[x]] for x in PACKS})
        for x in PACKS:
            for run, words in zip(lists[x], said[x]):
                run.append(words)
        lists = {x: [(run, a, b) for run in runs if run[1] != x for a, b in gaps(run[4], run[3] - run[2])] for x in PACKS}
        said = hear({x: [part(run[0], run[2] + a, run[2] + b) for run, a, b in lists[x]] for x in PACKS})
        for x in PACKS:
            for (run, a, _), words in zip(lists[x], said[x]):
                run[4] = join(run[4], moved(words, a))
        for i, _, a, _, words in runs:
            recordings[i]["now"] = join(recordings[i]["now"], moved(words, a))

        # all of it in both languages
        files = [file(r["data"]) for r in recordings]
        both = hear({x: files for x in PACKS})
        lists = []
        for i, r in enumerate(recordings):
            r["heard"] = {x: both[x][i] for x in PACKS}
            lists += [(i, a, b) for a, b in gaps(join(both["ur"][i], both["en"][i]), len(r["data"]) / RATE)]
        files = [part(*x) for x in lists]
        said = hear({x: files for x in PACKS}, beam=1)
        for x in PACKS:
            for (i, a, _), words in zip(lists, said[x]):
                recordings[i]["heard"][x] = join(recordings[i]["heard"][x], moved(words, a))

        def mistakes(rows, texts):
            of = [measure.counts(r["reference"], t, "ur", True) for r, t in zip(rows, texts)]
            return sum(x[0] for x in of), sum(x[1] for x in of)

        def text(words):
            return " ".join(w["text"] for w in words)

        def kept(r, setting):
            return text(pick(r["heard"], len(r["data"]) / RATE, r["own"], setting))

        settings = list(itertools.product(("low", "sure"), (0.1, 0.25, 0.5, 1.0), (0, 0.1, 0.2, 0.4)))
        kinds = ("sentences", "a few words", "only ur", "only en")
        halves = [[r for n, r in enumerate(x for x in recordings if x["kind"] == kind) if n % 2 == half] for half in (0, 1) for kind in kinds]
        tune, check = halves[:4], halves[4:]
        tried = []
        for setting in settings:
            # every kind counts the same
            tried.append((sum(bad / many for bad, many in (mistakes(rows, [kept(r, setting) for r in rows]) for rows in tune)), setting))
        tried.sort()
        plain_sure = min(x for x in tried if x[1][2] == 0)
        clinic = [r for r in recordings if r["kind"] == "clinic"]
        ways = [
            ("the app now: one language per phrase", lambda r: text(r["now"])),
            (f"both languages, the surer words {tried[0][1]}", lambda r: kept(r, tried[0][1])),
            (f"the same without the detector {plain_sure[1]}", lambda r: kept(r, plain_sure[1])),
            ("all as Urdu", lambda r: text(r["heard"]["ur"])),
            ("all as English", lambda r: text(r["heard"]["en"])),
        ]
        say("Wrong words per 100. Setting: by what, seconds a change costs, how much the detector counts.\n")
        say("| How | " + " | ".join(kinds) + " | clinic (3 real ones) |\n|---|" + "---|" * 5)
        for name, way in ways:
            cells = [mistakes(rows, [way(r) for r in rows]) for rows in (*check, clinic)]
            say(f"| {name} | " + " | ".join(f"{100 * bad / max(1, many):.1f}" for bad, many in cells) + " |")
        say("\nThe best ones on the other half: " + ", ".join(f"{setting} {100 * x / 4:.1f}" for x, setting in tried[:8]))
        say("\n## To read\n")
        for r in [*check[1][:4], *check[0][:1], *clinic]:
            say(f"- {r['kind']}, said: {r['reference']}")
            for name, way in ways[:3]:
                say(f"  - {name}: {way(r)}")


if __name__ == "__main__":
    main()
