#!/usr/bin/env python3
"""How sure is tinyasr of each word (xgram.patch adds it), and does that help with Urdu and English in one recording?

    sure.py <bench> <packs> <clips> <raw.json>

1. Are the words it isn't sure of the wrong ones?
2. Heard with the pack of the other language, is it less sure? Then that tells the language, also of a few words.
3. Every phrase heard in both languages and the surer words kept, with the language detector asked every half second,
   against what the app does now (phrases.py). What is tuned is tuned on one half of the recordings and measured on the
   other. <raw.json> gets all that was heard, to try other ways of putting it together without hearing it again.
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
import time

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


def path_of(worth, cost):
    """worth: {language: [how much it is worth there, per frame]} -> the language of each frame; changing costs [cost] seconds"""
    a, b = PACKS
    frames, cost = len(worth[a]), cost / FRAME
    best, back = {a: 0.0, b: 0.0}, []
    for i in range(frames):
        step, came = {}, {}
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
    return path


def pick(heard, chances, setting, fill=False):
    """heard: {language: words}, chances: {how: [how likely it is Urdu, per frame]} -> the words kept, in order. Every
    moment belongs to one language: the one that is surer of what it wrote there, also asking the detector.
    fill: where the one it belongs to has no words for a second, the other one's stay."""
    key, cost, trust, how = setting
    a, b = PACKS
    chance = chances[how]
    frames = len(chance)
    worth = {a: [trust * p for p in chance], b: [trust * (1 - p) for p in chance]}
    if key:
        for language in PACKS:
            for w in heard[language]:
                for i in range(int(w["start"] / FRAME), min(frames, max(int(w["end"] / FRAME), int(w["start"] / FRAME) + 1))):
                    worth[language][i] += w[key]
    path = path_of(worth, cost)
    kept, left = [], []
    for language in PACKS:
        for w in heard[language]:
            middle = min(frames - 1, int((w["start"] + w["end"]) / 2 / FRAME))
            (kept if path[middle] == language else left).append(w)
    kept.sort(key=lambda w: w["start"])
    if fill:
        for start, end in gaps(kept, frames * FRAME, 1.0):
            kept += [w for w in left if start - 0.1 <= w["start"] and w["end"] <= end + 0.1]
        kept.sort(key=lambda w: w["start"])
    return kept


def stretches(path):
    """[(language, from, to)] in seconds"""
    found = []
    for i, language in enumerate(path):
        if found and found[-1][0] == language:
            found[-1][2] = (i + 1) * FRAME
        else:
            found.append([language, i * FRAME, (i + 1) * FRAME])
    return found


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
                for under in (0.3, 0.5, 0.7, 0.8, 0.9, 0.95):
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

        # every phrase in both languages, a short one in a quiet room, long gaps again word by word: as the app hears them
        places, files = [], []
        for i, r in enumerate(recordings):
            for a, b in r["phrases"]:
                piece = r["data"][a:b]
                before = 0.3 if b - a < 2 * RATE else 0
                places.append((i, a / RATE - before, a / RATE, b / RATE))
                files.append(file(quiet(0.3) + piece + quiet(0.6) if before else piece))
            r["heard"] = {x: [] for x in PACKS}
        both = hear({x: files for x in PACKS})
        again = {x: [] for x in PACKS}
        for x in PACKS:
            for (i, by, start, end), words in zip(places, both[x]):
                recordings[i]["heard"][x] += [{**w, "start": max(start, w["start"]), "end": min(end, w["end"])} for w in moved(words, by)]
                again[x] += [(i, start + a, start + b) for a, b in gaps(words, end - start)] if end - start >= 2 else []
        said = hear({x: [part(*place) for place in again[x]] for x in PACKS}, beam=1)
        for x in PACKS:
            for (i, a, _), words in zip(again[x], said[x]):
                recordings[i]["heard"][x] = join(recordings[i]["heard"][x], moved(words, a))

        # the detector, on windows half a second apart
        for r in recordings:
            frames = int(len(r["data"]) / RATE / FRAME) + 1
            r["chances"] = {"phrases": [0.5] * frames}
            for x, start, end in r["own"]:
                for f in range(int(start / FRAME), min(frames, int(end / FRAME))):
                    r["chances"]["phrases"][f] = 1.0 if x == "ur" else 0.0
        for size in (1.5, 2.0, 3.0):
            windows, files = [], []
            for i, r in enumerate(recordings):
                for a, b in r["phrases"]:
                    a, b = a / RATE, b / RATE
                    starts = [a + n * 0.5 for n in range(int(max(0.0, b - a - size) / 0.5) + 1)]
                    if b - a > size and b - size - starts[-1] > 0.1:
                        starts.append(b - size)
                    for start in starts:
                        windows.append((i, start, min(b, start + size)))
                        files.append(part(*windows[-1]))
            started = time.monotonic()
            found = detect(files)
            say(f"{len(files)} windows of {size} s: {1000 * (time.monotonic() - started) / len(files):.0f} ms each\n")
            for r in recordings:
                r["sums"] = [[0.0, 0] for _ in r["chances"]["phrases"]]
            for (i, a, b), (code, p) in zip(windows, found):
                sums = recordings[i]["sums"]
                for f in range(int(a / FRAME), min(len(sums), int(b / FRAME) + 1)):
                    sums[f][0] += p if code == "ur" else 1 - p if code else 0.5
                    sums[f][1] += 1
            for r in recordings:
                r["chances"][str(size)] = [total / many if many else 0.5 for total, many in r.pop("sums")]

        # or: the detector alone says where a language begins, and each stretch is heard by itself
        lists = {x: [] for x in PACKS}
        for i, r in enumerate(recordings):
            r["cut"] = []
            chance = r["chances"]["2.0"]
            for x, a, b in stretches(path_of({"ur": chance, "en": [1 - p for p in chance]}, 0.5)):
                lists[x].append((i, max(0.0, a - 0.1), min(len(r["data"]) / RATE, b + 0.1)))
        said = hear({x: [part(*place) for place in lists[x]] for x in PACKS})
        for x in PACKS:
            for (i, a, _), words in zip(lists[x], said[x]):
                recordings[i]["cut"] = join(recordings[i]["cut"], moved(words, a))

        with open(sys.argv[4], "w", encoding="utf-8") as raw:
            json.dump({"recordings": [{x: r[x] for x in ("kind", "reference", "phrases", "own", "now", "heard", "chances", "cut")} for r in recordings],
                       "clips": {x: [{"reference": c["reference"], "heard": c["heard"]} for c in clips[x]] for x in PACKS}}, raw, ensure_ascii=False)

        def mistakes(rows, texts):
            of = [measure.counts(r["reference"], t, "ur", True) for r, t in zip(rows, texts)]
            return sum(x[0] for x in of), sum(x[1] for x in of)

        def text(words):
            return " ".join(w["text"] for w in words)

        def kept(r, setting, fill=False):
            return text(pick(r["heard"], r["chances"], setting, fill))

        settings = [(key, cost, trust, how) for key, cost, trust, how in itertools.product(("low", "sure"), (0.1, 0.25, 0.5, 1.0), (0, 0.3, 0.6, 1.2), ("phrases", "1.5", "2.0", "3.0")) if trust or how == "phrases"]
        settings += [(None, cost, 1.0, how) for cost in (0.1, 0.25, 0.5, 1.0) for how in ("1.5", "2.0", "3.0")]
        kinds = ("sentences", "a few words", "only ur", "only en")
        halves = [[r for n, r in enumerate(x for x in recordings if x["kind"] == kind) if n % 2 == half] for half in (0, 1) for kind in kinds]
        tune, check = halves[:4], halves[4:]
        tried = []
        for setting in settings:
            # every kind counts the same
            tried.append((sum(bad / many for bad, many in (mistakes(rows, [kept(r, setting) for r in rows]) for rows in tune)), setting))
        tried.sort(key=lambda x: x[0])
        plain_sure = next(x for x in tried if x[1][2] == 0)
        only = next(x for x in tried if x[1][0] is None)
        clinic = [r for r in recordings if r["kind"] == "clinic"]
        ways = [
            ("the app now: one language per phrase", lambda r: text(r["now"])),
            (f"both languages, the surer words {tried[0][1]}", lambda r: kept(r, tried[0][1])),
            ("the same, holes from the other", lambda r: kept(r, tried[0][1], True)),
            (f"without the detector {plain_sure[1]}", lambda r: kept(r, plain_sure[1])),
            (f"only the detector {only[1]}", lambda r: kept(r, only[1])),
            ("each stretch by itself, where the detector says", lambda r: text(r["cut"])),
            ("all as Urdu", lambda r: text(r["heard"]["ur"])),
            ("all as English", lambda r: text(r["heard"]["en"])),
        ]
        say("Wrong words per 100. Setting: by what, seconds a change costs, how much the detector counts, and on what.\n")
        say("| How | " + " | ".join(kinds) + " | clinic (3 real ones) |\n|---|" + "---|" * 5)
        for name, way in ways:
            cells = [mistakes(rows, [way(r) for r in rows]) for rows in (*check, clinic)]
            say(f"| {name} | " + " | ".join(f"{100 * bad / max(1, many):.1f}" for bad, many in cells) + " |")
        say("\nThe best ones on the other half: " + ", ".join(f"{setting} {100 * x / 4:.1f}" for x, setting in tried[:8]))
        say("\n## To read\n")
        for r in [*check[1][:4], *check[0][:1], *clinic]:
            say(f"- {r['kind']}, said: {r['reference']}")
            for name, way in (ways[0], ways[1], ways[5]):
                say(f"  - {name}: {way(r)}")


if __name__ == "__main__":
    main()
