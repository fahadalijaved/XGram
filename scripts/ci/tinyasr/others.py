#!/usr/bin/env python3
"""How well do other open speech models hear Urdu and English in one sentence, beside tinyasr's Hindi?

    others.py clips <folder>                  downloads real mixed speech and writes it as WAV files, with clips.json
    others.py hear <model> <folder> <out>     one of MODELS hears all of it -> a JSON file with what it wrote and how long it took

The recordings: 130 of Pakistani films, interviews and vlogs (Azizkhan22/roman-urdu-cs-asr, validation, CC BY 4.0; audio of
UrduSpeech, Haq et al., 2026), 100 of Indian adults (HiACC, Singh et al., 2025, CC BY 4.0), and read-aloud Urdu and English
(google/fleurs, CC BY 4.0).
"""
import base64
import csv
import hashlib
import io
import json
import pathlib
import subprocess
import sys
import tarfile
import time
import urllib.request
import zipfile

RATE = 16000
HUB = "https://huggingface.co/"
LLAMA = "ghcr.io/ggml-org/llama.cpp@sha256:"
SERVER = LLAMA + "78a923e719db95803ffc5d1ab7f2c34e75eaebf12aad0d22e4eeb2ecc6d1c97c"
FULL = LLAMA + "ba48ffe5fc87f1d6810a4c918f07211c945b18c1bbb1dafd69428349a3feca80"
URDU = HUB + "zaltahir/qwen3-asr-0.6b-urdu/resolve/8077041aa087879b8e8e2a0c699d00fe9477ed8b/"
SMALL = HUB + "ggml-org/Qwen3-ASR-0.6B-GGUF/resolve/b98bf4381df3b400b929dcaff0dc83b6dafe221b/"
LARGE = HUB + "ggml-org/Qwen3-ASR-1.7B-GGUF/resolve/3b2c29585c2180452ccb14d3b6b58127f352400d/"
GEMMA = HUB + "ggml-org/gemma-4-E2B-it-GGUF/resolve/2a8538c2e2d4687953a86c422c7c623cfd022880/"

# name: (kind, what to load, the languages to tell it)
MODELS = {
    "qwen-0.6b-urdu": ("qwen", [(URDU + "urdu-asr-0.6b-q8_0.gguf", "75225121267bfa6d00ba706c0cfa75454f04261e500459f43abf63f8f3ff328d"),
                                (URDU + "mmproj-urdu-asr-0.6b-f16.gguf", "3ae671971069b414209bbfc4e1c0986056261be9750347f4aa8e7554d063fce5")],
                       ["Roman urdu", "Urdu"]),
    "qwen-0.6b": ("qwen", [(SMALL + "Qwen3-ASR-0.6B-Q8_0.gguf", "05c9e10cecb37f6fc0cac0e786195dba82f12c15021f0b8a09473dbf3b6f090d"),
                           (SMALL + "mmproj-Qwen3-ASR-0.6B-Q8_0.gguf", "3b5e371a03e7d14bc1b5a66f38ff3c5eec3a99b3f96deb72b3814da9adafb16d")], [None]),
    "qwen-1.7b": ("qwen", [(LARGE + "Qwen3-ASR-1.7B-Q8_0.gguf", "cd5f5ce9d7c9c03ff47d54d7f2726e63a39e61e3001640c5d08b6e4d3aed1e6d"),
                           (LARGE + "mmproj-Qwen3-ASR-1.7B-Q8_0.gguf", "24eaf9a96fa94fe36ed0c1de68d44cccdb3f2229ee614e5b1b5bab951bc37883")], [None]),
    "qwen-0.6b-hinglish": ("convert", ("moorlee/qwen3-asr-0.6b-hinglish", "188ae2b61f932feb998e3b3c7a868e927a467031"), [None]),
    "gemma-4-e2b": ("gemma", [(GEMMA + "gemma-4-E2B-it-Q4_0.gguf", "8e30dff3ac4c8434c49a7036fa15564bdbb6044e42bf04550bf1a096ad7e6a52"),
                              (GEMMA + "mmproj-gemma-4-E2B-it-Q8_0.gguf", "042cc2561806cd3b5cb5efb25cab76911e3100c43cc09d854904f921924b1429")], [None]),
    "whisper-small-roman-urdu": ("whisper", ("cheetos18/whisper-small-roman-urdu", "0ffecc10e510b4cd9d97959e1304fede6cdf0f05"), [None]),
    "whisper-base-hinglish": ("whisper", ("Oriserve/Whisper-Hindi2Hinglish-Swift", "cd0d4d013062d542569135460a79025337df1982"), ["en"]),
    "whisper-turbo-hinglish": ("whisper", ("Oriserve/Whisper-Hindi2Hinglish-Apex", "f3214eed20b4e4d4144e739982d911f87b9cb223"), ["en"]),
}

ASK = ("Write down this voice message word for word. The speaker mixes Urdu and English in one sentence. Write the Urdu words in Latin "
       "letters, the way people type them in chats (Roman Urdu), and the English words in English. Answer with the words only.")


def download(url, path, digest, kind="sha256"):
    path.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["curl", "-sSfL", "--retry", "4", "--retry-delay", "5", "-o", str(path), url], check=True)
    with open(path, "rb") as f:
        assert hashlib.file_digest(f, kind).hexdigest() == digest, f"{url} is another file now"
    return path


def spread(items, count):
    return [items[i * len(items) // count] for i in range(count)]


def clips(folder):
    import numpy as np
    import pyarrow.parquet as pq
    import soundfile as sf

    listed = []

    def add(name, kind, data, **more):
        x, rate = sf.read(io.BytesIO(data), dtype="float32")
        assert rate == RATE and x.ndim == 1, (name, rate, x.shape)
        # as loud as XgramTinySpeech makes it
        x = x * min(0.5 / max(1 / 32768, float(np.quantile(np.abs(x), 0.999))), 30)
        path = folder / f"{name}.wav"
        path.parent.mkdir(parents=True, exist_ok=True)
        sf.write(path, np.clip(x, -1, 1), RATE, subtype="PCM_16")
        listed.append({"name": name, "set": kind, "seconds": len(x) / RATE, **more})

    work = folder / "downloads"
    table = download(HUB + "datasets/Azizkhan22/roman-urdu-cs-asr/resolve/bf56492c325c716a5d0adf4aedc7def1433a3c3a/data/validation-00000-of-00001.parquet",
                     work / "pakistan.parquet", "885f9bd7cf0ffba02fa8ff3258751e743a0de9eae3f91d50a86d49994f62ef76")
    for i, row in enumerate(pq.read_table(table).to_pylist()):
        add(f"pakistan/{i:03}", "pakistan", row["audio"]["bytes"], reference=row["text"], tagged=row["text_tagged"], urdu=row["source_text"])

    corpus = download("https://zenodo.org/api/records/15551669/files/Corpus.zip/content", work / "india.zip", "dd6cc9354e1dee5e2f25bc5243df88ac", "md5")
    with zipfile.ZipFile(corpus) as z:
        said = dict(line.split(",", 1) for line in z.read("Corpus/adult/transcription/combined_output_changed_test_output.txt").decode("utf-8").splitlines() if "," in line)
        for name in spread(sorted(n for n in z.namelist() if n.startswith("Corpus/adult/audio/test_split/") and n.endswith(".wav")), 100):
            short = name.rsplit("/", 1)[-1]
            if said.get(short, "").strip():
                add(f"india/{short[:-4]}", "india", z.read(name), reference=said[short].strip())

    pins = [line.split() for line in (pathlib.Path(__file__).parent / "pins.txt").read_text(encoding="utf-8").splitlines() if line.startswith("speech ")]
    for name in ("ur_pk", "en_us"):
        for _, digest, file, url in pins:
            if file.startswith(name):
                download(url, work / file, digest)
        with open(work / f"{name}.tsv", encoding="utf-8", newline="") as f:
            rows = {r[1]: r for r in spread(sorted({r[0]: r for r in csv.reader(f, delimiter="\t", quoting=csv.QUOTE_NONE)}.values(), key=lambda r: int(r[0])), 30)}
        with tarfile.open(work / f"{name}.tar.gz") as tar:
            for member in tar:
                row = rows.get(pathlib.PurePosixPath(member.name).name) if member.isfile() else None
                if row:
                    add(f"{name}/{row[1][:-4]}", name[:2], tar.extractfile(member).read(), reference=row[2])
    subprocess.run(["rm", "-r", str(work)], check=True)
    (folder / "clips.json").write_text(json.dumps(listed, ensure_ascii=False), encoding="utf-8")
    for kind in ("pakistan", "india", "ur", "en"):
        some = [c["seconds"] for c in listed if c["set"] == kind]
        print(kind, len(some), "recordings,", round(sum(some)), "s")


class Llama:
    """llama-server in a container of its own"""
    URL = "http://127.0.0.1:8080"

    def __init__(self, kind, files):
        self.kind = kind
        folder = files[0].parent.resolve()
        subprocess.run(["docker", "run", "--rm", "-d", "--name", "llama", "-p", "127.0.0.1:8080:8080", "-v", f"{folder}:/m:ro", SERVER,
                        "-m", f"/m/{files[0].name}", "--mmproj", f"/m/{files[1].name}", "-c", "4096", "-np", "1", "-t", "4", "--host", "0.0.0.0", "--port", "8080"], check=True)
        for _ in range(180):
            time.sleep(1)
            try:
                self.marker = json.loads(urllib.request.urlopen(self.URL + "/props", timeout=5).read())["media_marker"]
                return
            except (OSError, KeyError):
                pass
        subprocess.run(["docker", "logs", "--tail", "60", "llama"])
        sys.exit("llama-server didn't start")

    def post(self, path, body):
        request = urllib.request.Request(self.URL + path, json.dumps(body).encode(), {"Content-Type": "application/json"})
        with urllib.request.urlopen(request, timeout=300) as answer:
            return json.loads(answer.read())

    def hear(self, path, language):
        sound = base64.b64encode(path.read_bytes()).decode()
        if self.kind == "gemma":
            answer = self.post("/v1/chat/completions", {"temperature": 0, "max_tokens": 300, "chat_template_kwargs": {"enable_thinking": False}, "messages": [
                {"role": "user", "content": [{"type": "input_audio", "input_audio": {"data": sound, "format": "wav"}}, {"type": "text", "text": ASK}]}]})
            return answer["choices"][0]["message"]["content"]
        prompt = f"<|im_start|>system\n<|im_end|>\n<|im_start|>user\n{self.marker}<|im_end|>\n<|im_start|>assistant\n" + (f"language {language}<asr_text>" if language else "")
        return self.post("/completion", {"prompt": {"prompt_string": prompt, "multimodal_data": [sound]}, "n_predict": 300, "temperature": 0, "cache_prompt": False})["content"]


class Whisper:
    def __init__(self, name, revision):
        import torch
        from transformers import WhisperForConditionalGeneration, WhisperProcessor
        torch.set_num_threads(4)
        self.torch = torch
        self.processor = WhisperProcessor.from_pretrained(name, revision=revision)
        self.model = WhisperForConditionalGeneration.from_pretrained(name, revision=revision, use_safetensors=True, dtype=torch.float32).eval()

    def hear(self, path, language):
        import soundfile as sf
        x, _ = sf.read(path, dtype="float32")
        features = self.processor(x, sampling_rate=RATE, return_tensors="pt").input_features
        more = {"language": language, "task": "transcribe"} if language else {}
        with self.torch.no_grad():
            ids = self.model.generate(features, max_new_tokens=300, **more)
        return self.processor.batch_decode(ids, skip_special_tokens=True)[0]


def load(kind, what):
    folder = pathlib.Path("model").resolve()
    if kind == "whisper":
        return Whisper(*what)
    if kind == "convert":
        from huggingface_hub import snapshot_download
        snapshot_download(what[0], revision=what[1], local_dir=folder / "hub", allow_patterns=["*.json", "*.safetensors", "*.txt", "*.jinja"])
        files = [folder / "model.gguf", folder / "mmproj.gguf"]
        for file, more in zip(files, (["--outtype", "q8_0"], ["--outtype", "f16", "--mmproj"])):
            subprocess.run(["docker", "run", "--rm", "-v", f"{folder}:/m", FULL, "--convert", *more, "--outfile", f"/m/{file.name}", "/m/hub"], check=True)
        return Llama("qwen", files)
    return Llama(kind, [download(url, folder / url.rsplit("/", 1)[-1], digest) for url, digest in what])


def hear(name, folder, out):
    kind, what, languages = MODELS[name]
    listed = json.loads((folder / "clips.json").read_text(encoding="utf-8"))
    model = load(kind, what)
    model.hear(folder / f"{listed[0]['name']}.wav", languages[0])  # the first one takes longer
    result = {}
    for language in languages:
        heard = result[f"{name} {language}" if len(languages) > 1 else name] = {}
        for clip in listed:
            start = time.monotonic()
            text = model.hear(folder / f"{clip['name']}.wav", language)
            heard[clip["name"]] = {"text": text, "time": time.monotonic() - start}
        spent, sound = sum(h["time"] for h in heard.values()), sum(c["seconds"] for c in listed)
        print(name, language or "", f"{spent:.0f} s for {sound:.0f} s of sound", flush=True)
        out.write_text(json.dumps(result, ensure_ascii=False), encoding="utf-8")
        for clip in listed[::45]:
            print("  said: ", clip["reference"], "\n  heard:", heard[clip["name"]]["text"], flush=True)


if __name__ == "__main__":
    if sys.argv[1] == "clips":
        clips(pathlib.Path(sys.argv[2]))
    else:
        hear(sys.argv[2], pathlib.Path(sys.argv[3]), pathlib.Path(sys.argv[4]))
