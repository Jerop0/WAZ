#!/usr/bin/env python3
"""Packs the books of «سورة» (مركز تفسير) that the app carries, from the SQLite files of the source.

    usage: build_word_books.py <folder with project-<id>-<slug>/project-<id>.sqlite>

The originals stay outside git. A file of app/src/main/assets/quran/books holds each different text once:
    "WZB1", places, texts, blocks   (ints, big endian)
    for each block                  first text, length
    length of the index, the index  deflated: for each place a varint, 0 for nothing, else 1 + the number of its text
    the blocks                      deflated: for each text a varint with its length, then UTF-8
A place is a word (77430), an ayah (6236) or a surah (114) of our own text. No word of a source is changed: only the spaces at the ends,
the characters without a shape, and a «>» left over from HTML go away. The signs «@», «/», «---{}---», «_» become a look in the app.
"""
import json
import re
import sqlite3
import struct
import sys
import unicodedata
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/assets/quran/books"
QURAN = ROOT / "app/src/main/assets/quran/quran_hafs20.json"
SOURCE_WORDS = 77432
BLOCK = 65536
BOOKS = {
    "maani": (31, "word"), "eerab": (22, "word"), "tasreef": (37, "word"), "qeraat": (36, "word"), "rasm": (73, "word"), "pic": (39, "word"),
    "amaaken": (42, "word"), "mokhtasar": (33, "ayah"), "maqased": (27, "surah"),
}
# «مَا لِيَ» is two words in the source and one in our text: the ayah and the first of the two.
JOINED = {(27, 20): 4, (36, 22): 1}
POINT = re.compile(r"(?:@|/web/)-?\d{1,2}(?:\.\d+)?,-?\d{1,3}(?:\.\d+)?")


def our_words():
    """(surah, ayah, its words); the sign of a quarter belongs to the word after it."""
    quran = json.loads(QURAN.read_text(encoding="utf-8"))
    out = []
    for surah in range(1, 115):
        for ayah, text in enumerate(quran[str(surah)], 1):
            words, before = [], ""
            for part in text.split(" "):
                if part == "\u06de":
                    before = part + " "
                else:
                    words.append(before + part)
                    before = ""
            out.append((surah, ayah, words))
    return out


# The same comparison as WordKeys in the app.
LETTER = "\u0621-\u063a\u0641-\u064a"
CARRIES_ALIF = re.compile(f"[\u0648\u0649][\u06df-\u06e1\u064b-\u0652\u06ea]*\u0670(?=[^{LETTER}]*[{LETTER}])")
NOT_LETTER = re.compile(f"[^{LETTER}]")


def letters(word):
    bare = NOT_LETTER.sub("", CARRIES_ALIF.sub("", word)).replace("\u0629", "\u0647").replace("\u0649", "\u064a")
    return re.sub("[\u0621-\u0627]", "", bare)


def exact(word):
    return letters(word).replace("\u0644\u0644", "\u0644")


def close(word):
    return re.sub(r"(.)\1+", r"\1", re.sub("[\u0648\u064a]", "", letters(word))).replace("\u062a", "\u0647")


def same(a, b):
    def sin(w):
        return re.sub(f"\u0635(?=[^{LETTER}]*\u06dc)", "\u0633", w)
    return exact(a) == exact(b) or close(a) == close(b) or exact(sin(a)) == exact(sin(b))


def meaningful(text):
    """What must not change: letters, marks and digits."""
    return [c for c in text if unicodedata.category(c)[0] in "LMN"]


def clean(name, text):
    out = re.sub("[\u200b-\u200f\u202a-\u202e\u2060\ufeff]", "", text.replace("\u00a0", " ").replace("\r\n", "\n")).strip()
    out = re.sub(r"\s*>+$", "", out)
    assert meaningful(out) == meaningful(text), text
    if name == "rasm" and (out == "-" or re.search(r"\[\d+\]", out)):
        return ""
    if name == "amaaken" and not POINT.search(out):
        return ""
    return out


def rows(folder, number):
    file = next(Path(folder).glob(f"project-{number}-*/project-{number}.sqlite"))
    db = sqlite3.connect(f"file:{file}?mode=ro", uri=True)
    got = db.execute("SELECT sura_id, aya_id, word_id, title, content FROM project_contents ORDER BY COALESCE(word_id, aya_id, sura_id)").fetchall()
    return [(s, a, w, t or "", c.decode() if isinstance(c, bytes) else c or "") for s, a, w, t, c in got]


def word_texts(name, got, ours):
    assert [r[2] for r in got] == list(range(1, SOURCE_WORDS + 1)), name
    out, at = [], 0
    for number, (surah, ayah, words) in enumerate(ours, 1):
        for n, word in enumerate(words, 1):
            mine = got[at:at + 2] if JOINED.get((surah, ayah)) == n else got[at:at + 1]
            at += len(mine)
            assert all(r[0] == surah and r[1] == number for r in mine), (name, surah, ayah, n)
            assert same("".join(r[3] for r in mine), word), (name, surah, ayah, n, word, mine)
            texts = [(r[3], clean(name, r[4])) for r in mine]
            texts = [t for t in texts if t[1]]
            # Both halves of the joined word keep their text, each under its own name.
            out.append(texts[0][1] if len(texts) == 1 and len(mine) == 1 else "\n".join(f"---{{{t}}}---\n{c}" for t, c in texts))
    assert at == SOURCE_WORDS
    return out


def varint(n):
    out = bytearray()
    while n > 127:
        out.append(n & 127 | 128)
        n >>= 7
    out.append(n)
    return bytes(out)


def pack(texts):
    # Alike texts beside each other become much smaller.
    each = sorted({t for t in texts if t})
    number = {t: i for i, t in enumerate(each)}
    index = zlib.compress(b"".join(varint(number[t] + 1 if t else 0) for t in texts), 9)
    blocks, first, now = [], 0, b""
    for i, t in enumerate(each):
        raw = t.encode("utf-8")
        now += varint(len(raw)) + raw
        if len(now) >= BLOCK or i == len(each) - 1:
            blocks.append((first, zlib.compress(now, 9)))
            first, now = i + 1, b""
    head = b"WZB1" + struct.pack(">iii", len(texts), len(each), len(blocks)) + b"".join(struct.pack(">ii", f, len(b)) for f, b in blocks)
    return head + struct.pack(">i", len(index)) + index + b"".join(b for _, b in blocks), len(each)


def main():
    folder = sys.argv[1]
    ours = our_words()
    OUT.mkdir(parents=True, exist_ok=True)
    total = 0
    for name, (number, kind) in BOOKS.items():
        got = rows(folder, number)
        if kind == "word":
            texts = word_texts(name, got, ours)
        elif kind == "ayah":
            assert [(r[0], r[1]) for r in got] == [(s, i) for i, (s, _, _) in enumerate(ours, 1)], name
            texts = [clean(name, r[4]) for r in got]
        else:
            assert [r[0] for r in got] == list(range(1, 115)), name
            texts = [clean(name, r[4]) for r in got]
        data, different = pack(texts)
        (OUT / f"{name}.bin").write_bytes(data)
        total += len(data)
        print(f"{name:10} {len(texts):6} places, {sum(1 for t in texts if t):6} with a text, {different:6} different, {len(data):8} bytes")
    print("together", total)


if __name__ == "__main__":
    main()
