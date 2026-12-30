#!/usr/bin/env python3
"""Runs bench (bench.c) over the clips of prepare.py and writes down how well and how fast tinyasr does.

    measure.py quality <bench> <packs> <clips> <results.json>      error rates, language detection, mixed speech
    measure.py speed   <bench> <packs> <clips> <results.json>      real-time factor and memory; compares the texts
                                                                   with results.json of the quality run
    measure.py same    <results.json> <program and its launcher>... <packs> <clips>     a few clips on another ABI

Error rates: lower case, no punctuation, no Arabic vowel marks; then words (WER) or characters without spaces (CER)
changed, added or missing per 100 of the reference, over all clips together. "Same letters" also counts the spellings
one keyboard has and another hasn't as equal (ي and ی, ك and ک, أ and ا, ё and е).
"""
import collections
import json
import pathlib
import random
import re
import statistics
import subprocess
import sys
import tempfile
import unicodedata

MARKS = re.compile("[ؐ-ؚـً-ٰٟۖ-ۭ]")
SAME = {
    "ur": str.maketrans({"ي": "ی", "ى": "ی", "ك": "ک", "ه": "ہ", "ة": "ہ", "ۀ": "ہ", "ۂ": "ہ", "أ": "ا", "ؤ": "و"}),
    "ar": str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ي", "ة": "ه"}),
    "ru": str.maketrans({"ё": "е"}),
}


def say(text=""):
    print(text, flush=True)


def plain(text, language, same=False):
    text = unicodedata.normalize("NFKC", text).casefold()
    text = MARKS.sub("", text)
    out = []
    for c in text:
        kind = unicodedata.category(c)
        if c in "'’ʼ`" or kind == "Cf":
            continue
        out.append(" " if kind[0] in "PSZ" or c.isspace() else c)
    text = " ".join("".join(out).split())
    return text.translate(SAME[language]) if same and language in SAME else text


def distance(a, b):
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        last, row[0] = row[0], i
        for j, y in enumerate(b, 1):
            last, row[j] = row[j], min(row[j] + 1, row[j - 1] + 1, last + (x != y))
    return row[-1]


def counts(reference, text, language, same=False):
    r, t = plain(reference, language, same), plain(text, language, same)
    words, letters = r.split(), r.replace(" ", "")
    return distance(words, t.split()), len(words), distance(letters, t.replace(" ", "")), len(letters)


def rates(pairs, language):
    """[(reference, text)] -> WER, its 95% range (clips drawn again 1000 times), CER, WER and CER with the same letters"""
    exact = [counts(r, t, language) for r, t in pairs]
    same = [counts(r, t, language, True) for r, t in pairs] if language in SAME else exact

    def rate(rows, i):
        return 100 * sum(x[i] for x in rows) / max(1, sum(x[i + 1] for x in rows))

    draw = random.Random(1)
    again = sorted(rate(draw.choices(exact, k=len(exact)), 0) for _ in range(1000))
    return {"wer": rate(exact, 0), "low": again[25], "high": again[974], "cer": rate(exact, 2),
            "same_wer": rate(same, 0), "same_cer": rate(same, 2), "words": sum(x[1] for x in exact),
            "empty": sum(not plain(t, language) for _, t in pairs),
            "lost": sum(len(plain(t, language).split()) < 0.6 * len(r.split()) for r, t in pairs)}


def scripts(text):
    found = collections.Counter()
    for c in text:
        if c.isalpha():
            found[unicodedata.name(c, "?").split()[0].capitalize()] += 1
    return found


def text_of(line):
    text = ""
    for word in (w for piece in line["pieces"] for w in piece):
        text += word["text"] if word.get("join") or not text or text.endswith("\n") else " " + word["text"]
    return text


def words_of(line):
    return [w for piece in line["pieces"] for w in piece]


def fill(bench, pack, clips, lines, beam=1, gap=1.5):
    """The search sometimes loses a whole sentence. Wherever no word was heard for [gap] seconds, that stretch is heard
    again by itself with [beam]; its words go in between. clips: [(language, file)], lines: what bench said about them."""
    with tempfile.TemporaryDirectory() as folder:
        again, places = [], []
        for i, ((language, file), line) in enumerate(zip(clips, lines)):
            edges = [(0.0, 0.0), *((w["start"], w["end"]) for w in words_of(line)), (line["audio"], line["audio"])]
            data = None
            for (_, end), (start, _) in zip(edges, edges[1:]):
                if start - end >= gap:
                    data = data or pathlib.Path(file).read_bytes()
                    piece = pathlib.Path(folder) / f"{len(again)}.s16"
                    piece.write_bytes(data[int(end * 16000) * 2: int(start * 16000) * 2])
                    again.append((language, piece))
                    places.append((i, end))
        found = bench.asr(pack, again, beam=beam)[1] if again else []
    full = [words_of(line) for line in lines]
    for (i, at), line in zip(places, found):
        full[i] += [{**w, "start": w["start"] + at, "end": w["end"] + at} for w in words_of(line)]
    texts = [text_of({"pieces": [sorted(words, key=lambda w: w["start"])]}) for words in full]
    return texts, len(again), sum(x["audio"] for x in found), sum(bool(words_of(x)) for x in found), sum(x["time"] for x in found)


class Bench:
    def __init__(self, command, packs):
        self.command, self.packs = command, pathlib.Path(packs)

    def run(self, *args, env=None):
        done = subprocess.run([*self.command, *map(str, args)], stdout=subprocess.PIPE, check=True, env=env)
        return [json.loads(line) for line in done.stdout.decode("utf-8").splitlines()]

    def asr(self, pack, clips, threads=2, beam=4, paragraphs=False, env=None):
        """clips: [(language, file)] or [(language, file, score, "name|name")] -> what bench says at the start, per clip, and at the end"""
        with tempfile.NamedTemporaryFile("w", suffix=".txt") as f:
            f.write("".join("\t".join(map(str, clip)) + "\n" for clip in clips))
            f.flush()
            lines = self.run("asr", self.packs / f"{pack}.tzf", self.packs / "silero_vad.onnx",
                             self.packs / "tinypar.tpar" if paragraphs else "-", threads, beam, f.name, env=env)
        return lines[0], lines[1:-1], lines[-1]

    def lid(self, files, candidates="-", threads=2):
        with tempfile.NamedTemporaryFile("w", suffix=".txt") as f:
            f.write("".join(f"-\t{file}\n" for file in files))
            f.flush()
            lines = self.run("lid", self.packs / "tinylid.bin", self.packs / "silero_vad.onnx", threads, candidates, f.name)
        return lines[0], lines[1:-1], lines[-1]


def spread(items, count):
    return [items[i * len(items) // count] for i in range(count)] if len(items) > count else list(items)


def factor(lines):
    return sum(x["time"] for x in lines) / sum(x["audio"] for x in lines)


def quality(bench, clips, out):
    of = collections.defaultdict(list)
    for clip in clips:
        of[clip["set"]].append(clip)
    kept = {"texts": {}, "rates": {}, "detected": {}}

    def recognize(label, kind, pack, language, variant, beam=4, some=None):
        chosen = spread(of[kind], some) if some else of[kind]
        _, lines, _ = bench.asr(pack, [(language, c[variant]) for c in chosen], beam=beam)
        texts = [text_of(x) for x in lines]
        kept["texts"][label] = {c["name"]: t for c, t in zip(chosen, texts)}
        return chosen, lines, texts

    say("## How many mistakes\n")
    say("| Speech | Pack | Sound | Beam | Clips | Words | WER | 95% range | CER | WER, same letters | CER, same letters |")
    say("|---|---|---|---|---|---|---|---|---|---|---|")
    plan = [("ur", "hi-mr-ur"), ("en", "en-es-it-pt"), ("en", "en-ru-uk"), ("hi", "hi-mr-ur"), ("ru", "en-ru-uk"), ("ar", "ar")]
    times = {}
    for language, pack in plan:
        for variant, beam in (("clean", 4), ("voice", 4)) + ((("voice", 1),) if language in ("ur", "en") else ()):
            label = f"{language} {pack} {variant} {beam}"
            chosen, lines, texts = recognize(label, language, pack, language, variant, beam)
            r = rates([(c["reference"], t) for c, t in zip(chosen, texts)], language)
            kept["rates"][label] = r
            times[label] = lines
            say(f"| {language} | {pack} | {variant} | {beam} | {len(chosen)} | {r['words']} | {r['wer']:.1f} | {r['low']:.1f} to {r['high']:.1f} | {r['cer']:.1f} | {r['same_wer']:.1f} | {r['same_cer']:.1f} |")

    say("\n## Lost sentences, and what helps (voice message sound)\n")
    say("| Speech | Pack | How | WER | 95% range | CER | Clips with no text | Clips that lost over 40% of their words |")
    say("|---|---|---|---|---|---|---|---|")
    packs = (("ur", "hi-mr-ur"), ("en", "en-ru-uk"), ("en", "en-es-it-pt"))
    for language, pack in packs:
        chosen = of[language]
        names = [c["name"] for c in chosen]
        ways = {}
        for beam in (4, 1):
            ways[f"beam {beam}"] = kept["texts"][f"{language} {pack} voice {beam}"]
        # beam 2 was as bad as beam 4 on 2026-12-27, and hearing the gaps again with beam 4 didn't find the words either
        louder = recognize(f"{language} {pack} level 4", language, pack, language, "level", 4)[1]
        ways["made louder, beam 4"] = kept["texts"][f"{language} {pack} level 4"]
        for variant, lines, way in (("voice", times[f"{language} {pack} voice 4"], ""), ("level", louder, "made louder, ")):
            texts, pieces, seconds, useful, _ = fill(bench, pack, [(language, c[variant]) for c in chosen], lines)
            kept["texts"][f"{language} {pack} {variant} filled"] = dict(zip(names, texts))
            ways[f"{way}beam 4, then gaps again with beam 1 ({pieces} gaps, {seconds:.0f} s, words in {useful})"] = dict(zip(names, texts))
        for way, texts in ways.items():
            r = rates([(c["reference"], texts[c["name"]]) for c in chosen], language)
            say(f"| {language} | {pack} | {way} | {r['wer']:.1f} | {r['low']:.1f} to {r['high']:.1f} | {r['cer']:.1f} | {r['empty']} | {r['lost']} |")

    say("\nThe clips with no text at beam 4, how loud they are (the loudest thousandth, 0 dB is the most there is):\n")
    for language, pack in packs:
        texts = kept["texts"][f"{language} {pack} voice 4"]
        levels = sorted(c["loudness"] for c in of[language])
        say(f"- {language}, {pack}: " + (", ".join(f"{c['loudness']:.0f} dB" for c in of[language] if not texts[c["name"]]) or "none") + f"; all clips: {levels[0]:.0f} to {levels[-1]:.0f}, half below {statistics.median(levels):.0f}")

    say("\n## Ten minutes in one recording\n")
    say("| Speech | Pack | How | Words said | Words found | WER | Time |")
    say("|---|---|---|---|---|---|---|")
    for language, pack in packs:
        reference = (bench.root / "long" / f"{language}.txt").read_text(encoding="utf-8")
        for name, louder, beam in (("", "", 4), ("", "", 1), ("-level", "made louder, ", 4)):
            clip = (language, bench.root / "long" / f"{language}{name}.s16")
            lines = bench.asr(pack, [clip], beam=beam)[1]
            ways = [(f"{louder}beam {beam}", text_of(lines[0]), lines[0]["time"])]
            if beam == 4:
                texts, pieces, seconds, _, took = fill(bench, pack, [clip], lines)
                ways.append((f"{louder}beam 4, then {pieces} gaps ({seconds:.0f} s) with beam 1", texts[0], lines[0]["time"] + took))
            for way, text, took in ways:
                said, found = plain(reference, language).split(), plain(text, language).split()
                say(f"| {language} | {pack} | {way} | {len(said)} | {len(found)} | {100 * distance(said, found) / len(said):.1f} | {took:.1f} s |")

    say("\n## English in the Urdu pack\n")
    chosen, _, texts = recognize("en as ur", "en", "hi-mr-ur", "ur", "voice", some=200)
    r = rates([(c["reference"], t) for c, t in zip(chosen, texts)], "en")
    letters = dict(sum((scripts(t) for t in texts), collections.Counter()))
    say(f"- {len(chosen)} English clips recognized as ur: WER {r['wer']:.1f} ({r['low']:.1f} to {r['high']:.1f}), CER {r['cer']:.1f}, {r['empty']} with no text, letters {letters}")
    for pack in ("en-ru-uk", "en-es-it-pt"):
        r = rates([(c["reference"], kept["texts"][f"en {pack} voice 4"][c["name"]]) for c in chosen], "en")
        say(f"- the same clips as en with {pack}: WER {r['wer']:.1f} ({r['low']:.1f} to {r['high']:.1f}), CER {r['cer']:.1f}")

    say("\n## Letters used\n")
    for label, texts in kept["texts"].items():
        if "voice 4" in label:
            clips_with = collections.Counter(s for t in texts.values() for s in scripts(t))
            total = sum((scripts(t) for t in texts.values()), collections.Counter())
            say(f"- {label}: letters {dict(total)}, clips that have them {dict(clips_with)}")

    say("\n## Word times\n")
    for label, lines in times.items():
        if "voice 4" not in label:
            continue
        words = bad = 0
        for x in lines:
            before = 0.0
            for w in (w for p in x["pieces"] for w in p):
                words += 1
                bad += not (before - 0.001 <= w["start"] <= w["end"] <= x["audio"] + 0.3)
                before = w["start"]
        say(f"- {label}: {words} words, {bad} with times out of order or past the end")

    say("\n## Examples (voice message sound, made louder, gaps heard again; evenly spread, not chosen)\n")
    for language, pack, count in (("ur", "hi-mr-ur", 5), ("en", "en-es-it-pt", 3), ("en", "en-ru-uk", 3), ("ar", "ar", 2), ("ru", "en-ru-uk", 2)):
        texts = kept["texts"].get(f"{language} {pack} level filled") or kept["texts"][f"{language} {pack} voice 4"]
        # the middle of each stretch, so the first example isn't always the first sentence
        listed = of[language]
        for clip in (listed[(2 * i + 1) * len(listed) // (2 * count)] for i in range(count)):
            e = counts(clip["reference"], texts[clip["name"]], language)
            say(f"- {language}, {pack}, {clip['name']}, {clip['seconds']:.0f} s, {e[0]} of {e[1]} words wrong")
            say(f"  - said: {clip['written']}")
            say(f"  - got: {texts[clip['name']]}")

    say("\n## Worst Urdu clips\n")
    texts = kept["texts"]["ur hi-mr-ur voice 4"]
    worst = sorted(of["ur"], key=lambda c: -counts(c["reference"], texts[c["name"]], "ur")[0] / len(c["reference"].split()))
    for clip in worst[:6]:
        e = counts(clip["reference"], texts[clip["name"]], "ur")
        say(f"- {clip['name']}, {e[0]} of {e[1]}\n  - said: {clip['written']}\n  - got: {texts[clip['name']]}")

    say("\n## Urdu mixed with English (3 clips of 36 s)\n")
    for pack, language in (("hi-mr-ur", "ur"), ("hi-mr-ur", "hi"), ("en-es-it-pt", "en")):
        chosen, _, texts = recognize(f"mixed as {language}", "mixed", pack, language, "voice")
        if language == "ur":
            r = rates([(c["reference"], t) for c, t in zip(chosen, texts)], "ur")
            say(f"- as ur: WER {r['wer']:.1f}, CER {r['cer']:.1f}; same letters: WER {r['same_wer']:.1f}, CER {r['same_cer']:.1f}")
        for clip, text in zip(chosen, texts):
            say(f"- clip {clip['name']} as {language}: {text}" + (f"\n  - said: {' '.join(clip['reference'].split())}" if language == "ur" else ""))

    say("\n## The wrong language asked for\n")
    for kind, pack, language, some in (("hi", "hi-mr-ur", "ur", None), ("ur", "hi-mr-ur", "hi", 30), ("ru", "en-es-it-pt", "en", 5), ("ar", "hi-mr-ur", "ur", 5)):
        chosen, _, texts = recognize(f"{kind} as {language}", kind, pack, language, "voice", some=some)
        total = sum((scripts(t) for t in texts), collections.Counter())
        say(f"- {kind} speech as {language} ({pack}), {len(chosen)} clips, letters {dict(total)}")
        for clip, text in list(zip(chosen, texts))[:3]:
            say(f"  - said: {clip['written']}\n  - got: {text}")

    say("\n## What it says to no, several or an unknown language, and to a cut-off pack\n")
    for x in bench.run("errors", bench.packs / "hi-mr-ur.tzf", bench.packs / "silero_vad.onnx"):
        say(f"- {json.dumps(x, ensure_ascii=False)}")

    say("\n## Nobody speaks\n")
    for pack, language in (("hi-mr-ur", "ur"), ("en-es-it-pt", "en"), ("en-ru-uk", "en"), ("ar", "ar")):
        empty = [bench.root / "empty" / f"{n}.s16" for n in ("silence", "noise")]
        _, lines, _ = bench.asr(pack, [(language, f) for f in empty])
        say(f"- {pack} as {language}: " + ", ".join(repr(text_of(x)) for x in lines))
    _, lines, _ = bench.lid([bench.root / "empty" / f"{n}.s16" for n in ("silence", "noise")])
    say("- tinylid: " + ", ".join(f"{x['result']} {x['code']!r}" for x in lines))

    say("\n## Which language is it (tinylid)\n")
    say("| Speech | Candidates | Sound | Clips | Answers | How sure when right | How sure when wrong | Seconds per clip |")
    say("|---|---|---|---|---|---|---|---|")

    def detect(kind, candidates, seconds=None):
        files = [c["voice"] for c in of[kind]]
        with tempfile.TemporaryDirectory() as folder:
            if seconds:
                cut = []
                for i, f in enumerate(files):
                    cut.append(pathlib.Path(folder) / f"{i}.s16")
                    cut[-1].write_bytes(pathlib.Path(f).read_bytes()[: int(seconds * 32000)])
                files = cut
            _, lines, _ = bench.lid(files, candidates)
        right = "ur" if kind == "mixed" else kind
        answers = collections.Counter(x["code"] or "no speech" for x in lines)
        sure = [x["p"] for x in lines if x["code"] == right]
        unsure = [x["p"] for x in lines if x["code"] and x["code"] != right]

        def middle(p):
            return f"{statistics.median(p):.2f} ({min(p):.2f} to {max(p):.2f})" if p else "-"

        label = f"{kind} {candidates} {seconds or 'whole'}"
        kept["detected"][label] = [[x["code"], x["p"]] for x in lines]
        say(f"| {kind} | {'all it knows' if candidates == '-' else candidates} | {f'first {seconds} s' if seconds else 'whole'} | {len(lines)} | {', '.join(f'{k} {v}' for k, v in answers.most_common())} | {middle(sure)} | {middle(unsure)} | {statistics.mean(x['time'] for x in lines):.3f} |")

    for kind in ("ur", "hi", "en", "ru", "ar", "mixed"):
        for candidates in ("-", "en,ur", "en,hi,mr,ur"):
            detect(kind, candidates)
    for kind in ("ur", "en"):
        for seconds in (3, 5):
            for candidates in ("-", "en,ur"):
                detect(kind, candidates, seconds)

    say("\n## Paragraphs (10 minutes of Urdu and of English)\n")
    for pack, language in (("hi-mr-ur", "ur"), ("en-es-it-pt", "en")):
        _, lines, end = bench.asr(pack, [(language, bench.root / "long" / f"{language}.s16")], paragraphs=True)
        text = text_of(lines[0])
        say(f"- {language}: {lines[0]['audio']:.0f} s in {lines[0]['time']:.1f} s, first words after {lines[0]['first']:.2f} s, {len(text.split())} words in {len([p for p in text.split(chr(10)) if p.strip()])} paragraphs, at most {end['peak_kb'] / 1024:.0f} MB")

    out.write_text(json.dumps(kept, ensure_ascii=False, indent=1), encoding="utf-8")


def speed(bench, clips, out):
    import os
    before = json.loads(out.read_text(encoding="utf-8"))["texts"] if out.exists() else {}
    of = {kind: spread([c for c in clips if c["set"] == kind], 30) for kind in ("ur", "en")}
    work = [("ur", "hi-mr-ur"), ("en", "en-es-it-pt")]
    kernels = [""] if "x86" in os.uname().machine else ["", "dot", "neon"]
    say(f"## Speed and memory on {os.uname().machine}\n")
    say(pathlib.Path("/proc/cpuinfo").read_text().split("\n\n")[0].split("flags")[0].split("Features")[0].strip().replace("\n", "; ").replace("\t", ""))
    say("\n| Speech | Pack | Kernels | Threads | Beam | Audio | Work / audio | Times faster than speech | Load | After loading | At most | Same text as x86 |")
    say("|---|---|---|---|---|---|---|---|---|---|---|---|")
    for kernel in kernels:
        env = {**os.environ, **({"TINYASR_KERNEL": kernel} if kernel else {})}
        for threads, beam in ((1, 4), (2, 4), (4, 4), (1, 1)) if not kernel else ((1, 4), (2, 4)):
            for language, pack in work:
                chosen = of[language]
                start, lines, end = bench.asr(pack, [(language, c["voice"]) for c in chosen], threads, beam, env=env)
                f = factor(lines)
                old = before.get(f"{language} {pack} voice {beam}", {})
                same = sum(old.get(c["name"]) == text_of(x) for c, x in zip(chosen, lines))
                say(f"| {language} | {pack} | {kernel or 'its choice'} | {threads} | {beam} | {sum(x['audio'] for x in lines):.0f} s | {f:.4f} | {1 / f:.0f} | {start['load']:.2f} s | {start['loaded_kb'] / 1024:.0f} MB | {end['peak_kb'] / 1024:.0f} MB | {same} of {len(chosen)} |")
    say("\nLong recordings (voice message sound), 2 threads:\n")
    for language, pack in work:
        start, lines, end = bench.asr(pack, [(language, bench.root / "long" / f"{language}.s16")], 2)
        say(f"- {language}: {lines[0]['audio']:.0f} s in {lines[0]['time']:.1f} s, first words after {lines[0]['first']:.2f} s, {start['before_kb'] / 1024:.0f} MB before loading, {start['loaded_kb'] / 1024:.0f} MB loaded, {end['peak_kb'] / 1024:.0f} MB at most, {end['freed_kb'] / 1024:.0f} MB after freeing it")
    for threads in (1, 2):
        start, lines, end = bench.lid([c["voice"] for c in of["ur"]], threads=threads)
        say(f"- tinylid, {threads} thread(s): {statistics.mean(x['time'] for x in lines):.3f} s per clip, loaded in {start['load']:.3f} s, {start['count']} answers known, {end['peak_kb'] / 1024:.0f} MB at most")


def same(results, bench, clips):
    before = json.loads(results.read_text(encoding="utf-8"))["texts"]
    equal = total = 0
    for language, pack in (("ur", "hi-mr-ur"), ("en", "en-es-it-pt")):
        chosen = sorted((c for c in clips if c["set"] == language), key=lambda c: c["seconds"])[:4]
        _, lines, end = bench.asr(pack, [(language, c["voice"]) for c in chosen], 1)
        for clip, line in zip(chosen, lines):
            old, new = before[f"{language} {pack} voice 4"][clip["name"]], text_of(line)
            total += 1
            equal += old == new
            say(f"- {clip['name']}: {'same' if old == new else 'different'}\n  - x86-64: {old}\n  - here: {new}")
    code = bench.lid([c["voice"] for c in chosen])[1][0]
    say(f"- {equal} of {total} the same, at most {end['peak_kb'] / 1024:.0f} MB; tinylid: {code['code']} {code['p']}")


def main():
    mode = sys.argv[1]
    if mode == "same":
        *command, packs, clips = sys.argv[3:]
    else:
        command, packs, clips = [sys.argv[2]], sys.argv[3], sys.argv[4]
    bench = Bench(command, packs)
    bench.root = pathlib.Path(clips)
    listed = json.loads((bench.root / "clips.json").read_text(encoding="utf-8"))
    if mode == "same":
        same(pathlib.Path(sys.argv[2]), bench, listed)
    else:
        {"quality": quality, "speed": speed}[mode](bench, listed, pathlib.Path(sys.argv[5]))


if __name__ == "__main__":
    main()
