#!/usr/bin/env python3
"""Writes the books of «سورة» for our own server, from the SQLite files of the source: for each book a line for every place of our text.

    usage: export_quran_books.py <folder with project-<id>-<slug>/project-<id>.sqlite> <out folder>

A line is {"p": place, "t": text exactly as the source has it, "w": its word}; a place without a text has no "t". The places are those of
backend/src/QuranTexts.php. Then, on the server: php bin/import-quran-books.php <out folder>"""
import gzip
import json
import multiprocessing
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build_word_books import JOINED, our_words, rows, same  # noqa: E402

BOOKS = {
    "mokhtasar": (33, "ayah"), "saadi": (32, "ayah"), "katheer": (2, "ayah"), "tabary": (81, "ayah"), "baghawy": (79, "ayah"), "nozool": (19, "ayah"), "tajweed": (68, "ayah"),
    "eerab-aya": (45, "ayah"), "eerab-full": (12, "ayah"), "maani": (31, "word"), "eerab": (22, "word"), "tasreef": (37, "word"), "qeraat": (36, "word"), "amaaken": (42, "word"),
    "fawaed": (38, "page"), "names": (4, "surah"), "fadael": (20, "surah"), "nozool-sowar": (17, "surah"), "makki": (13, "surah"), "adad": (16, "surah"), "adad-fn": (14, "surah"),
}


def places(folder, name, ours):
    number, kind = BOOKS[name]
    if kind == "page":
        import sqlite3
        file = next(Path(folder).glob(f"project-{number}-*/project-{number}.sqlite"))
        got = sqlite3.connect(f"file:{file}?mode=ro", uri=True).execute("SELECT CAST(title AS INTEGER), content FROM project_contents WHERE content IS NOT NULL").fetchall()
        texts = {p: c.decode() if isinstance(c, bytes) else c for p, c in got if c.strip()}
        return [(f"p{p}", texts.get(p, ""), "") for p in range(1, 605)]
    got = rows(folder, number)
    if kind == "surah":
        texts = {r[0]: r[4] for r in got}
        return [(str(s), texts.get(s, ""), "") for s in range(1, 115)]
    if kind == "ayah":
        texts = {r[1]: r[4] for r in got}
        assert all(r[0] == ours[r[1] - 1][0] for r in got), name
        return [(f"{s}:{a}", texts.get(i, ""), "") for i, (s, a, _) in enumerate(ours, 1)]
    out, at = [], 0
    for s, a, words in ours:
        for n, word in enumerate(words, 1):
            mine = got[at:at + 2] if JOINED.get((s, a)) == n else got[at:at + 1]
            at += len(mine)
            assert all(r[0] == s for r in mine) and same("".join(r[3] for r in mine), word), (name, s, a, n)
            text = mine[0][4] if len(mine) == 1 else "\n".join(f"---{{{r[3]}}}---\n{r[4]}" for r in mine if r[4].strip())
            out.append((f"{s}:{a}:{n}", text, " ".join(r[3] for r in mine)))
    assert at == len(got), name
    return out


def write(job):
    folder, out, name = job
    got = places(folder, name, our_words())
    with gzip.open(Path(out) / f"{name}.jsonl.gz", "wt", encoding="utf-8", compresslevel=5) as f:
        for place, text, word in got:
            line = {"p": place}
            if word:
                line["w"] = word
            if text.strip():
                line["t"] = text
            f.write(json.dumps(line, ensure_ascii=False) + "\n")
    return f"{name:13} {len(got):6} places, {sum(1 for g in got if g[1].strip()):6} with a text"


def main():
    folder, out = sys.argv[1:3]
    Path(out).mkdir(parents=True, exist_ok=True)
    with multiprocessing.Pool(3) as pool:
        for line in pool.imap(write, [(folder, out, name) for name in BOOKS]):
            print(line, flush=True)


if __name__ == "__main__":
    main()
