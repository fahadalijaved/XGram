#!/usr/bin/env python3
"""Three things other apps do with tinyasr. Do they help with Urdu and English?

    tricks.py <bench> <packs> <clips>

1. Words it should expect (names of the people in the chat), given to it before it listens.
2. A little silence before and after a short recording, so its first or last word isn't lost.
3. The letters a pack writes the other language in: does the Urdu one write English in Latin letters?
"""
import array
import collections
import json
import pathlib
import random
import sys
import tempfile

import measure
from measure import plain, say, text_of, words_of

RATE = 16000
PACKS = {"ur": "hi-mr-ur", "en": "en-ru-uk"}


def names_of(clips, language):
    """clip name -> its rare words: names for English (capital letters inside a sentence), for Urdu words of 5 letters
    and more; both only when no other sentence has them"""
    sentences = collections.defaultdict(set)
    for c in clips:
        for word in set(plain(c["reference"], language).split()):
            sentences[word].add(c["sentence"])
    found = {}
    for c in clips:
        words = c["written"].split()
        own = []
        for before, word in zip(["."] + words, words):
            word = word.strip(".,;:!?\"'()[]“”‘’،۔؟|")
            key = plain(word, language)
            if " " in key or len(key) < 4 or len(sentences.get(key, ())) != 1:
                continue
            if language == "en" and (before[-1] in ".!?\"“" or not word[:1].isupper() or word.isupper()):
                continue
            if language == "ur" and (len(key) < 5 or not key.isalpha()):
                continue
            if word not in own:
                own.append(word)
        found[c["name"]] = own
    return found


def hints(bench, of):
    say("## Words it should expect\n")
    say("| Speech | What it is told | Score | Clips | Names said | Names right | Wrong words per 100 | Names written that nobody said |\n|---|---|---|---|---|---|---|---|")
    for language, pack in PACKS.items():
        names = names_of(of[language], language)
        clips = [c for c in of[language] if names[c["name"]]][:220]
        everything = sorted({n for c in clips for n in names[c["name"]]})
        draw = random.Random(3)
        others = {c["name"]: draw.sample([n for n in everything if n not in names[c["name"]]], 20) for c in clips}

        def told(c, how):
            own = names[c["name"]] if how != "20 others" else []
            rest = others[c["name"]] if how != "only its names" else []
            both = own + rest
            random.Random(c["name"]).shuffle(both)
            return "|".join(both)

        ways = [("nothing", 0)] + [(how, score) for how in ("only its names", "its names and 20 others", "20 others") for score in (1.3, 2.0)]
        for how, score in ways:
            asked = [(language, c["level"]) + ((score, told(c, how)) if score else ()) for c in clips]
            texts = [text_of(x) for x in bench.asr(pack, asked)[1]]
            said = right = invented = 0
            for c, text in zip(clips, texts):
                heard = set(plain(text, language, True).split())
                for n in names[c["name"]]:
                    said += 1
                    right += plain(n, language, True) in heard
                spoken = set(plain(c["reference"], language, True).split())
                invented += sum((w := plain(n, language, True)) in heard and w not in spoken for n in others[c["name"]])
            rate = measure.rates([(c["reference"], t) for c, t in zip(clips, texts)], language)
            say(f"| {language} | {how} | {score or ''} | {len(clips)} | {said} | {100 * right / max(1, said):.1f} % | {rate['same_wer']:.1f} | {invented} |")
    say()


def silence(bench, of, folder):
    say("## Silence around short recordings\n")
    say("Pieces of 1 to 3 words, cut out at the times the whole recording gave them; right: the same words come out again.\n")
    say("| Speech | Words | Silence before and after | Pieces | Nothing heard | All right | First word right | Last word right |\n|---|---|---|---|---|---|---|---|")
    room = random.Random(5)
    number = 0
    for language, pack in PACKS.items():
        whole = of[language][:200]
        lines = bench.asr(pack, [(language, c["level"]) for c in whole])[1]
        for length in (1, 2, 3):
            pieces = []
            for c, line in zip(whole, lines):
                words = [w for w in words_of(line) if not w.get("join")]
                spoken = set(plain(c["reference"], language, True).split())
                for i in range(2, len(words) - length - 1, 5):
                    some = words[i:i + length]
                    keys = [plain(w["text"], language, True) for w in some]
                    if all(k in spoken and len(k) > 2 for k in keys) and words[i + length]["start"] - words[i + length - 1]["end"] < 1:
                        pieces.append((c, some[0]["start"], words[i + length]["start"], keys))
            pieces = random.Random(6).sample(pieces, min(len(pieces), 250))
            for before, after, noisy in ((0, 0, False), (0, .4, False), (.3, .6, False), (.3, .6, True)):
                asked = []
                for c, start, end, _ in pieces:
                    data = array.array("h", pathlib.Path(c["level"]).read_bytes())[int(start * RATE):int(end * RATE)]

                    def quiet(seconds):
                        return array.array("h", (room.randint(-30, 30) if noisy else 0 for _ in range(int(seconds * RATE))))

                    number += 1
                    path = folder / f"{number}.s16"
                    path.write_bytes((quiet(before) + data + quiet(after)).tobytes())
                    asked.append((language, path))
                got = [plain(text_of(x), language, True).split() for x in bench.asr(pack, asked)[1]]
                share = lambda test: f"{100 * sum(bool(test(k, g)) for (_, _, _, k), g in zip(pieces, got)) / max(1, len(pieces)):.0f} %"
                say(f"| {language} | {length} | {before} and {after} s{', a quiet room' if noisy else ''} | {len(pieces)} | {share(lambda k, g: not g)} | {share(lambda k, g: k == g)} | {share(lambda k, g: g and g[0] == k[0])} | {share(lambda k, g: g and g[-1] == k[-1])} |")
    say()


def letters(bench, of):
    say("## The letters each pack writes the other language in\n")
    say("| Speech | Heard as | Pack | Latin letters | Letters per second | Recordings with mostly Latin letters |\n|---|---|---|---|---|---|")
    examples = []
    for speech in PACKS:
        clips = of[speech][:120]
        for language, pack in PACKS.items():
            lines = bench.asr(pack, [(language, c["level"]) for c in clips])[1]
            texts = [text_of(x) for x in lines]
            found = [measure.scripts(t) for t in texts]
            count = sum(sum(f.values()) for f in found)
            latin = sum(f["Latin"] for f in found)
            mostly = sum(2 * f["Latin"] > sum(f.values()) for f in found)
            say(f"| {speech} | {language} | {pack} | {100 * latin / max(1, count):.0f} % | {count / sum(c['seconds'] for c in clips):.1f} | {mostly} of {len(clips)} |")
            if speech != language:
                examples += [f"- {speech} heard as {language}: {c['reference'][:120]} -> {t[:160]}" for c, t in list(zip(clips, texts))[:6]]
    say("\n" + "\n".join(examples))
    say("\n## English inside Urdu sentences\n")
    mixed = of["mixed"]
    english = [w for w in ("meeting", "office", "report", "file", "email", "phone", "message", "please", "time", "update")]
    for told in (None, "|".join(english)):
        asked = [("ur", c["level"]) + ((1.3, told) if told else ()) for c in mixed]
        for c, line in zip(mixed, bench.asr("hi-mr-ur", asked)[1]):
            say(f"- {c['name']}{', told English words' if told else ''}: {c['reference']} -> {text_of(line)}")


def main():
    bench = measure.Bench([sys.argv[1]], sys.argv[2])
    of = collections.defaultdict(list)
    for clip in json.loads((pathlib.Path(sys.argv[3]) / "clips.json").read_text(encoding="utf-8")):
        if clip["seconds"] <= 20:
            of[clip["set"]].append(clip)
    for name in ("ur", "en"):
        random.Random(9).shuffle(of[name])
    letters(bench, of)
    hints(bench, of)
    with tempfile.TemporaryDirectory() as folder:
        silence(bench, of, pathlib.Path(folder))


if __name__ == "__main__":
    main()
