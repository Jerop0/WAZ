#!/usr/bin/env python3
"""Build app/src/main/assets/adhkar/quran_refs.json: the exact ayat quoted inside the adhkar.

Every ﴿…﴾ passage of hisn_full.json is compared with the bundled Tanzil text
(backend/data/quran_uthmani.json). The two use different spelling, so both sides are reduced to their
consonants (no marks, no hamza, no alef) before comparing; the stored texts are never changed. A
passage that does not match a run of consecutive ayat is reported and gets no reference.

Usage: python3 -I tools/build_adhkar_quran_refs.py
"""
import json
import os
import re
import unicodedata

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
PASSAGE = re.compile("﴿([^﴾]*)﴾")


def consonants(text):
    t = unicodedata.normalize("NFKC", text)
    t = re.sub("[\u0621-\u0627\u0670\u0671]", "", t)
    t = t.replace("\u0649", "\u064a").replace("\u0629", "\u0647")
    return re.sub("[^\u0628-\u064a]", "", re.sub("\u0640", "", t))


def without_long_vowels(skeleton):
    """Second pass for long passages only: مَوْلَىٰنَا / مولانا and ٱلَّيْل / الليل differ in spelling."""
    return re.sub("\u0644+", "\u0644", re.sub("[\u0648\u064a]", "", skeleton))


# A part of an ayah: its words in the Quran file, counted from 0 between spaces.
WORDS = {50: (17, 21), 74: (18, 26), 206: (11, 24), 207: (11, 24), 235: (3, 14), 236: (0, 6)}


def main():
    quran = json.load(open(os.path.join(ASSETS, "..", "..", "..", "..", "backend", "data", "quran_uthmani.json"), encoding="utf-8"))
    names = {s["n"]: s["name"] for s in json.load(open(os.path.join(ASSETS, "quran", "surahs.json"), encoding="utf-8"))}
    chapters = json.load(open(os.path.join(ASSETS, "adhkar", "hisn_full.json"), encoding="utf-8"))
    basmala = consonants("بسم الله الرحمن الرحيم")
    suras = {}
    for n, ayat in quran.items():
        parts = [consonants(a) for a in ayat]
        if n not in ("1", "9") and parts[0].startswith(basmala) and len(parts[0]) > len(basmala):
            parts[0] = parts[0][len(basmala):]
        suras[int(n)] = parts

    def locate(passage, reduce=lambda x: x):
        hits = []
        passage = reduce(passage)
        for n, parts in suras.items():
            parts = [reduce(x) for x in parts]
            joined, starts = "", []
            for p in parts:
                starts.append(len(joined))
                joined += p
            at = joined.find(passage)
            if at < 0:
                continue
            first = max(i for i, s in enumerate(starts) if s <= at)
            last = max(i for i, s in enumerate(starts) if s < at + len(passage))
            whole = at == starts[first] and at + len(passage) == (starts + [len(joined)])[last + 1]
            hits.append({"surah": n, "from": first + 1, "to": last + 1, "whole": whole})
        return hits

    out, problems = [], []
    for item in (i for c in chapters for i in c["items"]):
        refs = []
        for raw in PASSAGE.findall(item["text"]):
            passage = consonants(raw)
            hits = locate(passage) if len(passage) >= 8 else []
            if not hits and len(passage) >= 80:
                hits = locate(passage, without_long_vowels)
            if not hits:
                problems.append((item["ref"], raw[:60]))
                continue
            hit = hits[0]
            hit["alsoElsewhere"] = len(hits) > 1
            refs.append(hit)
        if refs:
            for r in refs:
                span = f"{r['from']}" if r["from"] == r["to"] else f"{r['from']}-{r['to']}"
                r["labelAr"] = f"{names[r['surah']]}: {span}"
                if item["ref"] in WORDS:
                    r["fromWord"], r["toWord"] = WORDS[item["ref"]]
            out.append({"ref": item["ref"], "ayat": refs})
    with open(os.path.join(ASSETS, "adhkar", "quran_refs.json"), "w", encoding="utf-8") as f:
        json.dump({"schemaVersion": 1, "method": "consonant match with the bundled Tanzil text", "items": out}, f, ensure_ascii=False, indent=1)
        f.write("\n")
    for o in out:
        print(o["ref"], [(a["labelAr"], "whole" if a["whole"] else "part", "repeated" if a["alsoElsewhere"] else "") for a in o["ayat"]])
    print("no reference:", problems)


if __name__ == "__main__":
    main()
