#!/usr/bin/env python3
"""Which language is each phrase in? Does XgramTinySpeech's way (phrases, languageOf) hear Urdu and English in one
recording better than one language for all of it, and does it do no harm where only one is spoken?

    phrases.py <bench> <packs> <clips>

The recordings are made of the clips of prepare.py, with half a second of quiet room between them. split() and the rule
below are the same as in XgramTinySpeech.java: change both together.
"""
import array
import collections
import json
import math
import pathlib
import random
import statistics
import sys
import tempfile

import measure
from measure import say

RATE = 16000
FRAME = RATE // 50
PAUSE, SHORTEST, LONGEST, LOOK_BACK = 20, 75, 600, 200
SURE = 0.5
PACKS = {"ur": "hi-mr-ur", "en": "en-ru-uk"}


def split(data):
    frames = len(data) // FRAME
    levels = [math.sqrt(sum(x * x for x in data[i * FRAME:(i + 1) * FRAME]) / FRAME) for i in range(frames)]
    loud = max(sorted(levels)[frames // 5] * 2.5 if frames else 0, 300)
    phrases, start, pause = [], 0, 0
    for i in range(frames):
        pause = 0 if levels[i] > loud else pause + 1
        cut = -1
        if pause >= PAUSE and i - start >= SHORTEST:
            cut = i - PAUSE // 2
        elif i - start >= LONGEST:
            cut = min(range(i, i - LOOK_BACK, -1), key=lambda at: levels[at])
        if cut > start:
            phrases.append((start * FRAME, cut * FRAME))
            start, pause = cut, 0
    phrases.append((start * FRAME, len(data)))
    return phrases


def choose(first, answers, sure):
    """answers: [(code, probability, samples)] of the phrases, first: of the first half minute"""
    language, chosen = first or "en", []
    for code, p, samples in answers:
        if code and (code == language or (samples >= RATE and p >= sure)):
            language = code
        chosen.append(language)
    return chosen


def gaps(line, seconds, least=1.5):
    """the stretches of a recording without a word: [(place in the words, from, to)], in seconds"""
    found, end = [], 0.0
    words = measure.words_of(line)
    for i, start in enumerate([w["start"] for w in words] + [seconds]):
        if start - end >= least:
            found.append((i, end, start))
        end = words[i]["end"] if i < len(words) else end
    return found


def with_gaps(line, texts):
    """texts: place in the words -> what was heard there"""
    words = []
    for i, word in enumerate(measure.words_of(line) + [None]):
        words += [{"text": texts[i]}] if texts.get(i) else []
        words += [word] if word else []
    return measure.text_of({"pieces": [words]})


def main():
    bench = measure.Bench([sys.argv[1]], sys.argv[2])
    root = pathlib.Path(sys.argv[3])
    clips = collections.defaultdict(list)
    for clip in json.loads((root / "clips.json").read_text(encoding="utf-8")):
        if clip["set"] in PACKS and clip["seconds"] <= 14:
            clips[clip["set"]].append(clip)
    draw = random.Random(7)
    for of in clips.values():
        draw.shuffle(of)
    room = random.Random(8)

    def quiet():
        return array.array("h", (room.randint(-30, 30) for _ in range(RATE // 2)))

    recordings = []
    for kind, orders in (("mixed", [["ur", "en", "ur", "en"], ["en", "ur", "en", "ur"]] * 15), ("only ur", [["ur"] * 3] * 20), ("only en", [["en"] * 3] * 20)):
        for order in orders:
            data, parts, reference = array.array("h"), [], []
            for language in order:
                clip = clips[language].pop()
                sound = array.array("h", pathlib.Path(clip["level"]).read_bytes())
                parts.append((len(data), len(data) + len(sound), language))
                data += sound + quiet()
                reference.append(clip["reference"])
            recordings.append({"kind": kind, "data": data, "parts": parts, "reference": " ".join(reference)})

    with tempfile.TemporaryDirectory() as folder:
        number = 0

        def file(data):
            nonlocal number
            number += 1
            path = pathlib.Path(folder) / f"{number}.s16"
            path.write_bytes(data.tobytes())
            return path

        def detect(files):
            return [(x["code"], x["p"]) for x in bench.lid(files, "en,ur")[1]]

        firsts = detect([file(r["data"][:30 * RATE]) for r in recordings])
        pieces = []
        for r, (code, _) in zip(recordings, firsts):
            r["first"], r["phrases"] = code, split(r["data"])
            pieces += [file(r["data"][a:min(b, a + 10 * RATE)]) for a, b in r["phrases"]]
        found = iter(detect(pieces))
        for r in recordings:
            r["answers"] = [(*next(found), min(b - a, 10 * RATE)) for a, b in r["phrases"]]

        say("## Which language is each phrase in\n")
        lengths = sorted((b - a) / RATE for r in recordings for a, b in r["phrases"])
        say(f"{len(lengths)} phrases of {lengths[0]:.1f} to {lengths[-1]:.1f} s, half shorter than {statistics.median(lengths):.1f} s. Share of the speech heard in the wrong language:\n")
        say("| How | mixed | only ur | only en |\n|---|---|---|---|")

        def wrong(r, chosen):
            total = bad = 0
            for start, end, language in r["parts"]:
                for (a, b), heard in zip(r["phrases"], chosen):
                    both = max(0, min(b, end) - max(a, start))
                    total += both
                    bad += both if heard != language else 0
            return bad, total

        def share(kind, choice):
            rows = [wrong(r, choice(r)) for r in recordings if r["kind"] == kind]
            return f"{100 * sum(x[0] for x in rows) / sum(x[1] for x in rows):.1f} %"

        ways = [("one for all, by the first half minute (before)", lambda r: [r["first"] or "en"] * len(r["phrases"]))]
        ways += [(f"each phrase, another one than before from {sure}", lambda r, sure=sure: choose(r["first"], r["answers"], sure)) for sure in (0.5, 0.6, 0.7, 0.8, 0.9, 0.95, 0.99)]
        for name, choice in ways:
            say(f"| {name} | " + " | ".join(share(kind, choice) for kind in ("mixed", "only ur", "only en")) + " |")

        say("\n## Mistakes in the words\n")
        say("| Recordings | How | Words | Wrong words per 100, same letters | 95% range |\n|---|---|---|---|---|")
        each = lambda r: choose(r["first"], r["answers"], SURE)
        for name, choice, again_in_urdu in (
            (*ways[0], False),
            (f"each phrase, from {SURE}", each, False),
            (f"each phrase, from {SURE}, and where English gives no word for 1.5 s, that part in Urdu", each, True),
            ("everything in Urdu", lambda r: ["ur"] * len(r["phrases"]), False),
        ):
            runs = []
            for i, r in enumerate(recordings):
                last = None
                for (a, b), language in zip(r["phrases"], choice(r)):
                    if last and last[1] == language:
                        last[3] = b
                    else:
                        runs.append(last := [i, language, a, b])
            texts = [[] for _ in recordings]
            heard = {}
            for language, pack in PACKS.items():
                own = [n for n, run in enumerate(runs) if run[1] == language]
                if own:
                    lines = bench.asr(pack, [(language, file(recordings[runs[n][0]]["data"][runs[n][2]:runs[n][3]])) for n in own])[1]
                    heard.update((n, measure.text_of(line)) for n, line in zip(own, lines))
                    if again_in_urdu and language == "en":
                        asked = []
                        for n, line in zip(own, lines):
                            i, _, a, b = runs[n]
                            asked += [(n, place, file(recordings[i]["data"][a + int(start * RATE):min(b, a + int(end * RATE))])) for place, start, end in gaps(line, (b - a) / RATE)]
                        found = bench.asr(PACKS["ur"], [("ur", path) for _, _, path in asked])[1] if asked else []
                        extra = collections.defaultdict(dict)
                        for (n, place, _), line in zip(asked, found):
                            extra[n][place] = measure.text_of(line)
                        heard.update((n, with_gaps(line, extra[n])) for n, line in zip(own, lines) if n in extra)
            for n, run in enumerate(runs):
                texts[run[0]].append(heard[n])
            for kind in ("mixed", "only ur", "only en"):
                pairs = [(r["reference"], " ".join(t)) for r, t in zip(recordings, texts) if r["kind"] == kind]
                rates = measure.rates(pairs, "ur")
                again = random.Random(1)
                rows = [measure.counts(a, b, "ur", True) for a, b in pairs]
                spread = sorted(100 * sum(x[0] for x in d) / sum(x[1] for x in d) for d in (again.choices(rows, k=len(rows)) for _ in range(1000)))
                say(f"| {kind} | {name} | {rates['words']} | {rates['same_wer']:.1f} | {spread[25]:.1f} to {spread[974]:.1f} |")
                if kind == "mixed":
                    example = f"- said: {pairs[0][0]}\n- got, {name}: {pairs[0][1]}"
            say_later.append(example)
        say("\n## The first mixed one\n")
        for example in say_later:
            say(example)

        say("\n## Short phrases\n")
        say("| Speech | Seconds | Right | Wrong | Wrong but sure enough | Right but not sure enough |\n|---|---|---|---|---|---|")
        for language in PACKS:
            for seconds in (1, 1.5, 2, 3, 5):
                some = clips[language][:100]
                middle = [array.array("h", pathlib.Path(c["level"]).read_bytes()) for c in some]
                cut = [file(d[(at := max(0, len(d) // 2 - int(seconds * RATE / 2))):at + int(seconds * RATE)]) for d in middle]
                answers = [x for x in detect(cut) if x[0]]
                right = [p for code, p in answers if code == language]
                bad = [p for code, p in answers if code != language]
                say(f"| {language} | {seconds} | {len(right)} | {len(bad)} | {sum(p >= SURE for p in bad)} | {sum(p < SURE for p in right)} |")


say_later = []

if __name__ == "__main__":
    main()
