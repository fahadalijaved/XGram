#!/usr/bin/env python3
"""Makes app/src/main/assets/xgram_hindi.txt: how the words tinyasr writes in Hindi letters are typed in Pakistan.

    spellings.py <folder>     writes the list. The folder has the three files hi/lexicons/hi.translit.sampled.*.tsv of Dakshina
                              (a 2 GB archive); the transcripts are downloaded into it, without their audio.

The spellings are those of 4,596 transcripts of Pakistani films, interviews and vlogs (Azizkhan22/roman-urdu-cs-asr, train,
CC BY 4.0), where XGram's own list (xgram_roman_urdu.txt) doesn't have one for the word. English words in Hindi letters are
from the Dakshina dataset (Roark et al., 2020, Google, CC BY-SA 4.0). Needs pyarrow.
"""
import collections
import io
import json
import pathlib
import re
import sys
import unicodedata
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[3]
OWN = ROOT / "app/src/main/assets/xgram_roman_urdu.txt"
OUT = ROOT / "app/src/main/assets/xgram_hindi.txt"
TRANSCRIPTS = "https://huggingface.co/datasets/Azizkhan22/roman-urdu-cs-asr/resolve/bf56492c325c716a5d0adf4aedc7def1433a3c3a/data/train-0000%d-of-00002.parquet"

# Hindi letters, Roman, Urdu; "_" is a space. The commonest words, and those that would be found wrong by their sound.
BY_HAND = """
मैं main میں|में mein میں|मे mein میں|है hai ہے|हैं hain ہیں|हूँ hoon ہوں|हूं hoon ہوں|हु hoon ہوں|हो ho ہو|नहीं nahi نہیں|नही nahi نہیں|वो wo وہ|वह wo وہ|ये ye یہ|यह ye یہ
कि ke کہ|की ki کی|के ke کے|का ka کا|को ko کو|से se سے|ने ne نے|पे pe پہ|पर par پر|और aur اور|क्या kya کیا|किया kiya کیا|क्यों kyun کیوں|क्यूँ kyun کیوں|क्यूं kyun کیوں|क्योंकि kyunke کیونکہ|क्यूंकि kyunke کیونکہ
तो to تو|भी bhi بھی|ही hi ہی|था tha تھا|थी thi تھی|थे thay تھے|थीं theen تھیں|गया gaya گیا|गई gayi گئی|गयी gayi گئی|गए gaye گئے|गये gaye گئے|हुआ hua ہوا|हुई hui ہوئی|हुए hue ہوئے|हुये hue ہوئے
जी ji جی|हाँ haan ہاں|हां haan ہاں|ना na نا|न na نہ|कोई koi کوئی|कुछ kuch کچھ|बहुत bohat بہت|बोहोत bohat بہت|अच्छा acha اچھا|अच्छी achi اچھی|अच्छे ache اچھے|ज़्यादा zyada زیادہ|ज्यादा zyada زیادہ|एक ek ایک
मुझे mujhe مجھے|तुम tum تم|आप aap آپ|हम hum ہم|इस is اس|उस us اس|इन in ان|उन un ان|ऐसे aise ایسے|ऐसा aisa ایسا|ऐसी aisi ایسی|कैसे kaise کیسے|कैसा kaisa کیسا|कैसी kaisi کیسی|जैसे jaise جیسے|जैसा jaisa جیسا|जैसी jaisi جیسی|वैसे waise ویسے
ठीक theek ٹھیک|लिए liye لیے|लिये liye لیے|चाहिए chahiye چاہیے|चाहिये chahiye چاہیے|दो do دو|तीन teen تین|चार chaar چار|पाँच paanch پانچ|पांच paanch پانچ|छह chay چھ|छे chay چھ|छः chay چھ|सात saat سات|आठ aath آٹھ|नौ nau نو|दस das دس|बीस bees بیس|सौ sau سو|हज़ार hazar ہزار|हजार hazar ہزار|पचास pachas پچاس
यहाँ yahan یہاں|यहां yahan یہاں|वहाँ wahan وہاں|वहां wahan وہاں|कहाँ kahan کہاں|कहां kahan کہاں|जहाँ jahan جہاں|जहां jahan جہاں|कहीं kahin کہیں|इसलिए is_liye اس_لیے|लेकिन lekin لیکن|मगर magar مگر|यार yaar یار|भाई bhai بھائی|सही sahi صحیح
पहले pehle پہلے|बाद baad بعد|ऊपर upar اوپر|नीचे neeche نیچے|बाहर bahar باہر|अंदर andar اندر|साथ saath ساتھ|हमारा hamara ہمارا|हमारी hamari ہماری|हमारे hamare ہمارے|तुम्हें tumhe تمہیں|हमें humein ہمیں|उन्हें unhein انہیں|इन्हें inhein انہیں
उन्होंने unhone انہوں_نے|इन्होंने inhone انہوں_نے|मैंने maine میں_نے|हमने humne ہم_نے|आपने aapne آپ_نے|तुमने tumne تم_نے|उसने usne اس_نے|इसने isne اس_نے|किसने kisne کس_نے|जिसने jisne جس_نے|जिस jis جس|किस kis کس|उसे use اسے|इसे ise اسے|पता pata پتا|वगैरह waghera وغیرہ|वग़ैरह waghera وغیرہ
इंशाल्लाह inshallah ان_شاء_اللہ|इंशाअल्लाह inshallah ان_شاء_اللہ|माशाल्लाह mashallah ماشاءاللہ|माशाअल्लाह mashallah ماشاءاللہ|अल्हम्दुलिल्लाह alhamdulillah الحمدللہ|अल्लाह Allah اللہ|सलाम salam سلام|अस्सलाम assalam السلام|अलैकुम alaikum علیکم|वालेकुम walaikum وعلیکم|शुक्रिया shukriya شکریہ|ख़ुदा khuda خدا|खुदा khuda خدا
वक्त waqt وقت|वक़्त waqt وقت|मतलब matlab مطلب|बिल्कुल bilkul بالکل|बिलकुल bilkul بالکل|ज़रूरत zaroorat ضرورت|जरूरत zaroorat ضرورت|ज़रूर zaroor ضرور|जरूर zaroor ضرور|सिर्फ sirf صرف|सिर्फ़ sirf صرف|रहा raha رہا|रही rahi رہی|रहे rahe رہے|मेरा mera میرا|मेरी meri میری|मेरे mere میرے|तेरा tera تیرا
वही wohi وہی|यही yehi یہی|अभी abhi ابھی|कभी kabhi کبھی|जब jab جب|तब tab تب|अब ab اب|सब sab سب|रह reh رہ|कह keh کہہ|सर sir سر|मैम ma'am میم|मैडम madam میڈم|उर्दू Urdu اردو|पाकिस्तान Pakistan پاکستان|कराची Karachi کراچی|लाहौर Lahore لاہور|सो so سو|चलो chalo چلو|हाल haal حال|काम kaam کام
छोड़ chhor چھوڑ|छोड़ा chhora چھوڑا|छोड़ी chhori چھوڑی|छोड़े chhore چھوڑے|छोड़ो chhoro چھوڑو|छोड़ें chhorein چھوڑیں|आजा aaja آجا|ताकि taake تاکہ|शेर sher شیر|कमर kamar کمر|इलाके ilaqe علاقے|इलाकों ilaqon علاقوں|इलाको ilaqon علاقوں|जगा jaga جگا|जगह jagah جگہ|आजाओ aa_jao آ_جاؤ|होगा hoga ہوگا|होगी hogi ہوگی|होंगे honge ہوں_گے|होगे hoge ہوگے
"""

# English words that would come out as they sound, or as an Urdu word ("case" as the name Qais); and Urdu ones that the list
# takes for English
ENGLISH = """
टीचर teacher|टीचर्स teachers|साइलेंट silent|क्लास class|फ़िल्म film|फिल्म film|मैसेज message|मेसेज message|ऑफिस office|ऑफ़िस office|फ़ोन phone|फोन phone|प्रॉब्लम problem|मीटिंग meeting|टेस्ट test|ऐप app|एप app|ओके okay|शेयर share|क्वेश्चन question|प्लस plus|माइनस minus|किचन kitchen|मैच match|फ्यूचर future|फ़्यूचर future
हस्पताल hospital|केस case|केसेस cases|एजुकेशन education|बेस base|कल्चर culture|आप्शन option|ऑप्शन option|रिलेशनशिप relationship|रिलेशन relation|नेचुरल natural|पिक्चर picture|पिक्चर्स pictures|जज judge|पोजीशन position|पोज़ीशन position|जनरेशन generation|रिएक्शन reaction|कम्युनिकेशन communication|एक्शन action|लंदन London
फीचर feature|फ़ीचर feature|इलेक्शन election|फंक्शन function|फ़ंक्शन function|एप्लीकेशन application|अप्लीकेशन application|एप्लिकेशन application|सेवन seven|जनवरी January|फरवरी February|फ़रवरी February|मार्च March|अप्रैल April|मई May|जून June|जुलाई July|अगस्त August|सितंबर September|अक्टूबर October|नवंबर November|दिसंबर December
मंडे Monday|ट्यूसडे Tuesday|वेडनेसडे Wednesday|थर्सडे Thursday|फ्राइडे Friday|फ़्राइडे Friday|सैटरडे Saturday|संडे Sunday|ईमेल email|मेल mail|फ़ाइल file|लैपटॉप laptop|इंटरनेट internet|सेटिंग्स settings|डाउनलोड download|वेबसाइट website|पासवर्ड password|पेमेंट payment|डिस्काउंट discount|कस्टमर customer|बिज़नेस business|सॉरी sorry
थैंक्यू thank_you|प्लीज please|प्लीज़ please|हैलो hello|ब्रेकफास्ट breakfast|लंच lunch|कॉफ़ी coffee|फ़्लाइट flight|वीजा visa|वीज़ा visa|ट्रैफ़िक traffic|कार car|टैक्सी taxi|लोकेशन location|मेडिसिन medicine|एग्जाम exam|एग्ज़ाम exam|वर्जन version|वर्ज़न version|बग bug|फिक्स fix|फ़िक्स fix|एरर error|सर्वर server|डिज़ाइन design
साइज़ size|म्यूज़िक music|मैसेजेस messages|रियली really|एक्चुअली actually|बेसिकली basically|फाइनली finally|फ़ाइनली finally|क्लोज close|इम्पोर्टेन्ट important|इंपॉर्टेंट important|पॉसिबल possible|फ़ैमिली family|फुल full|फ़र्स्ट first|ऑलरेडी already|सबमिट submit|अप्रूवल approval|कॉन्ट्रैक्ट contract|शेड्यूल schedule|ओन own
आप्शंस options|केसिज cases|रिलेशंस relations|क्वेश्चंस questions
"""
NOT_ENGLISH = {unicodedata.normalize("NFD", word) for word in "डस नव्य पूरे पुरे कील बाग ठान डटे टके टूक बैल जूने बील पिए ऊनी अरे दी थन बन गोल आई आईं ऐंठ दुष्ट जार पास उसे थे".split()}


def plain(word):
    return re.sub("[\u200c\u200d]", "", unicodedata.normalize("NFD", word))


class Far(io.RawIOBase):
    """A file on a server, of which only the parts that are read are downloaded."""

    def __init__(self, url):
        self.url, self.at = url, 0
        with urllib.request.urlopen(urllib.request.Request(url, headers={"Range": "bytes=0-0"}), timeout=60) as answer:
            self.size = int(answer.headers["Content-Range"].split("/")[1])

    def readable(self):
        return True

    def seekable(self):
        return True

    def tell(self):
        return self.at

    def seek(self, offset, whence=0):
        self.at = offset if whence == 0 else self.at + offset if whence == 1 else self.size + offset
        return self.at

    def readinto(self, into):
        count = min(len(into), self.size - self.at)
        if count <= 0:
            return 0
        with urllib.request.urlopen(urllib.request.Request(self.url, headers={"Range": f"bytes={self.at}-{self.at + count - 1}"}), timeout=60) as answer:
            data = answer.read()
        into[:len(data)] = data
        self.at += len(data)
        return len(data)


def transcripts(folder):
    kept = folder / "transcripts.json"
    if not kept.exists():
        import pyarrow.parquet as parquet
        rows = []
        for part in range(2):
            rows += parquet.ParquetFile(io.BufferedReader(Far(TRANSCRIPTS % part), 1 << 16)).read(columns=["text", "text_tagged", "source_text"]).to_pylist()
        kept.write_text(json.dumps(rows, ensure_ascii=False), encoding="utf-8")
    return json.loads(kept.read_text(encoding="utf-8"))


# Two alphabets by their consonants, to line up a sentence in Urdu letters with the same one in Latin ones
URDU = dict(zip("بپتٹثجچخدڈذرڑزژسشصضطظغفقککگلمنں", "bpttsjckddjrrjjsssjtjgfkkkglmnn"))


def skeleton(word):
    if re.match("[a-z0-9]", word):
        for a, b in (("ph", "f"), ("sh", "s"), ("ch", "c"), ("tion", "sn"), ("ck", "k"), ("x", "ks"), ("q", "k"), ("gh", "g"), ("z", "j")):
            word = word.replace(a, b)
        key = re.sub("[^kgcjtdnpfbmrls]", "", word)
    else:
        key = "".join(URDU.get(c, "") for c in word)
    return re.sub(r"(.)\1+", r"\1", key) or "~"


def words(text):
    text = re.sub(r"['’\u200c\u200d\u064b-\u065f\u0670]", "", unicodedata.normalize("NFC", text.lower()))
    return re.findall("[a-z0-9]+|[\u0620-\u064a\u0671-\u06d3\u06ee-\u06ff]+", text)


def pairs(urdu, roman):
    """Words at the same place of both, by the cheapest way to make one of the other."""
    a, b = [skeleton(w) for w in urdu], [skeleton(w) for w in roman]
    cost = [[i + j if not i or not j else 0 for j in range(len(b) + 1)] for i in range(len(a) + 1)]
    for i in range(1, len(a) + 1):
        for j in range(1, len(b) + 1):
            cost[i][j] = min(cost[i - 1][j] + 1, cost[i][j - 1] + 1, cost[i - 1][j - 1] + (a[i - 1] != b[j - 1]))
    i, j, found = len(a), len(b), []
    while i and j:
        if cost[i][j] == cost[i - 1][j - 1] + (a[i - 1] != b[j - 1]):
            i, j = i - 1, j - 1
            if a[i] == b[j]:
                found.append((urdu[i], roman[j]))
        elif cost[i][j] == cost[i - 1][j] + 1:
            i -= 1
        else:
            j -= 1
    return found


def own():
    found = {}
    for line in OWN.read_text(encoding="utf-8").splitlines():
        parts = line.split()
        if len(parts) > 1 and parts[0][0] not in "#~=vw" and "|" not in parts[0]:
            found.setdefault(parts[0], parts[1])
    return found


def rough(word):
    word = re.sub("ee|ii|iy(?=a)|y(?=a)", "i", word.lower().replace("chh", "ch").replace("w", "v").replace("q", "k"))
    word = re.sub("a+", "a", re.sub("oo|uu", "u", word))
    return re.sub("(?<=[aeiou])h$", "", re.sub("ai|ei|ay|ey", "e", re.sub(r"([b-df-hj-np-tvxz])\1+", r"\1", word)))


def main(folder):
    folder.mkdir(parents=True, exist_ok=True)
    rows = transcripts(folder)
    typed = collections.defaultdict(collections.Counter)  # Roman word -> the Urdu it stands for
    english, urdu = collections.Counter(), collections.Counter()
    for row in rows:
        for a, b in pairs(words(row["source_text"]), words(row["text"])):
            if re.match("[\u0620-\u06ff]", a) and re.fullmatch("[a-z]+", b):
                typed[b][a] += 1
        for outside, inside in re.findall(r"([^\[\]]+)|\[([^\]]*)\]", row["text_tagged"]):
            urdu.update(re.findall("[a-z']+", outside.lower()))
            english.update(re.findall("[a-z']+", inside.lower()))
    mine = own()
    lines = {}
    for word, meant in typed.items():
        letters, count = meant.most_common(1)[0]
        if re.search("[eo]n?g[aei]$|[aeiou]g[aei]$", word) and (len(letters) == 2 or not letters.endswith({"a": "گا", "i": "گی", "e": "گے"}[word[-1]])):
            continue  # "will come" is two words in Urdu, and only one of them was found
        if english[word] > urdu[word] and not letters in mine:
            continue  # an English word somebody wrote in Urdu letters
        spelling = mine.get(letters)
        if spelling and (rough(spelling) != rough(word) or (spelling.endswith("ay") and word.endswith("e")) or spelling == word):
            spelling = None
        lines[word] = (count, letters, spelling)
    for letters, word in mine.items():
        if word.islower() and re.fullmatch("[a-z]+", word) and word not in lines:
            lines[word] = (1, letters, None)
    loans = {}
    seen = collections.defaultdict(collections.Counter)
    for part in ("train", "dev", "test"):
        file = folder / f"hi.translit.sampled.{part}.tsv"
        for line in file.read_text(encoding="utf-8").splitlines():
            hindi, latin, count = line.split("\t")
            seen[plain(hindi)][latin.lower()] += int(count)
    for hindi, latin in seen.items():
        word, count = next(((w, c) for w, c in latin.most_common() if english[w] >= 2 and english[w] > urdu[w] and len(w) > 2), (None, 0))
        # Hindi writes the t and d of English with letters of their own: without them it is another word ("said", saeed)
        if word and count * 2 >= latin.most_common(1)[0][1] and (not re.search("[td]", word) or re.search("[टडठॉऑ]", hindi) or "th" in word) and hindi not in NOT_ENGLISH:
            loans[hindi] = word
    with OUT.open("w", encoding="utf-8", newline="\n") as out:
        out.write("# Hindi letters to Roman Urdu and Urdu, for XgramHindi. Made by scripts/ci/tinyasr/spellings.py, which says how; change it there.\n"
                  "# From Azizkhan22/roman-urdu-cs-asr (CC BY 4.0) and the Dakshina dataset by Google (CC BY-SA 4.0).\n")
        for entry in BY_HAND.strip().replace("\n", "|").split("|"):
            out.write(entry + "\n")
        for hindi, word in (entry.split() for entry in ENGLISH.strip().replace("\n", "|").split("|")):
            out.write(f"{hindi} {word} {word}\n")
        for hindi, word in sorted(loans.items()):
            out.write(f"= {hindi} {word}\n")
        for word, (count, letters, spelling) in sorted(lines.items(), key=lambda x: (-x[1][0], x[0])):
            out.write(f"{word} {count} {letters}" + (f" {spelling}" if spelling else "") + "\n")
    print(len(lines), "spellings,", len(loans), "English words")


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
