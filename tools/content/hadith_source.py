#!/usr/bin/env python3
"""Exact hadith text by collection and number, from the public-domain fawazahmed0/hadith-api editions.

Editions are downloaded once into a local cache (never into the repository). Numbers follow the usual
references: Bukhari and the Sunan by their standard numbers; Sahih Muslim by the Fuad Abd al-Baqi
number (hadith-api's `arabicnumber`, e.g. 482 matches 482, 482.01, 482.02 ...).

Usage:
  hadith_source.py get muslim 482          # Arabic matn plus the English edition's grades
  hadith_source.py search bukhari "أقرب ما يكون العبد"   # diacritic-insensitive text search
"""
from __future__ import annotations

import json
import os
import re
import sys
import urllib.request
from pathlib import Path

BASE = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/"
CACHE = Path(os.environ.get("WAZ_HADITH_CACHE", Path.home() / ".cache" / "waz-hadith"))
COLLECTIONS = {
    "bukhari": "صحيح البخاري",
    "muslim": "صحيح مسلم",
    "abudawud": "سنن أبي داود",
    "tirmidhi": "جامع الترمذي",
    "nasai": "سنن النسائي",
    "ibnmajah": "سنن ابن ماجه",
}
SOURCE_URL = {
    "bukhari": "https://sunnah.com/bukhari:{n}",
    "muslim": "https://sunnah.com/muslim:{n}",
    "abudawud": "https://sunnah.com/abudawud:{n}",
    "tirmidhi": "https://sunnah.com/tirmidhi:{n}",
    "nasai": "https://sunnah.com/nasai:{n}",
    "ibnmajah": "https://sunnah.com/ibnmajah:{n}",
}
_DIACRITICS = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")


def normalize(text: str) -> str:
    """Strip harakat and tatweel and unify alef/ya/ta marbuta forms, for searching only."""
    t = _DIACRITICS.sub("", text)
    t = re.sub("[إأآٱ]", "ا", t).replace("ى", "ي").replace("ة", "ه")
    return re.sub(r"\s+", " ", t).strip()


def edition(name: str) -> list[dict]:
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / f"{name}.json"
    if not path.exists():
        req = urllib.request.Request(BASE + f"{name}.min.json", headers={"User-Agent": "waz-content-tools"})
        with urllib.request.urlopen(req, timeout=120) as r:
            path.write_bytes(r.read())
    return json.loads(path.read_text(encoding="utf-8"))["hadiths"]


def _ref_number(collection: str, h: dict) -> int | None:
    raw = h.get("arabicnumber") if collection == "muslim" else h.get("hadithnumber")
    try:
        return int(float(raw))
    except (TypeError, ValueError):
        return None


def get(collection: str, number: int) -> list[dict]:
    """Every record whose standard reference number is `number`, with the English edition's grades."""
    ara = [h for h in edition(f"ara-{collection}") if _ref_number(collection, h) == number]
    eng = {h["hadithnumber"]: h for h in edition(f"eng-{collection}")}
    out = []
    for h in ara:
        grades = eng.get(h["hadithnumber"], {}).get("grades") or h.get("grades") or []
        out.append({
            "collection": collection,
            "collection_ar": COLLECTIONS[collection],
            "number": number,
            "api_hadithnumber": h["hadithnumber"],
            "arabicnumber": h.get("arabicnumber"),
            "text": h["text"],
            "grades": grades,
            "url": SOURCE_URL[collection].format(n=number),
        })
    return out


def search(collection: str, phrase: str, limit: int = 10) -> list[dict]:
    needle = _norm_map(phrase)[0].strip()
    hits = []
    for h in edition(f"ara-{collection}"):
        if needle in _norm_map(h["text"])[0]:
            hits.append({"number": _ref_number(collection, h), "arabicnumber": h.get("arabicnumber"),
                         "text": h["text"][:400]})
            if len(hits) >= limit:
                break
    return hits


def main(argv: list[str]) -> int:
    if len(argv) < 3 or argv[0] not in ("get", "search") or argv[1] not in COLLECTIONS:
        print(__doc__, file=sys.stderr)
        return 2
    result = get(argv[1], int(argv[2])) if argv[0] == "get" else search(argv[1], " ".join(argv[2:]))
    print(json.dumps(result, ensure_ascii=False, indent=1))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))


def _norm_map(text: str) -> tuple[str, list[int]]:
    """normalize() applied character by character, with the original index of every kept character."""
    out, idx = [], []
    for i, ch in enumerate(text):
        n = normalize(ch) if not ch.isspace() else " "
        if n and n != " " and not n.isalnum():
            continue  # punctuation and quote marks never block a match; the quote keeps them
        for c in n:
            if c == " " and out and out[-1] == " ":
                continue
            out.append(c)
            idx.append(i)
    return "".join(out), idx


def excerpt(text: str, start: str, end: str) -> str:
    """The exact original substring of `text` from phrase `start` through phrase `end`, both matched
    without diacritics. Raises if either phrase is missing, so a quote can never be typed by hand."""
    flat, idx = _norm_map(text)
    start_n, end_n = _norm_map(start)[0].strip(), _norm_map(end)[0].strip()
    s = flat.find(start_n)
    if s < 0:
        raise ValueError(f"start phrase not found: {start}")
    e = flat.find(end_n, s)
    if e < 0:
        raise ValueError(f"end phrase not found: {end}")
    e_last = idx[e + len(end_n) - 1]
    # Extend through trailing harakat of the last letter.
    while e_last + 1 < len(text) and _DIACRITICS.match(text[e_last + 1]):
        e_last += 1
    return text[idx[s]:e_last + 1].strip()
