#!/usr/bin/env python3
"""Exact Quran text from the app's bundled Tanzil Uthmani file, by surah:ayah or surah:from-to.

Usage: quran_source.py 2:45  |  quran_source.py 23:1-2
"""
from __future__ import annotations

import json
import sys
from functools import lru_cache
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
QURAN = ROOT / "app/src/main/assets/quran/quran_uthmani.json"
SURAHS = ROOT / "app/src/main/assets/quran/surahs.json"


@lru_cache(maxsize=1)
def _quran() -> dict:
    return json.loads(QURAN.read_text(encoding="utf-8"))


@lru_cache(maxsize=1)
def _surah_names() -> dict[int, str]:
    data = json.loads(SURAHS.read_text(encoding="utf-8"))
    rows = data if isinstance(data, list) else data.get("surahs", [])
    out = {}
    for i, row in enumerate(rows, start=1):
        if isinstance(row, dict):
            out[int(row.get("number", row.get("id", i)))] = row.get("nameAr") or row.get("name_ar") or row.get("name") or str(i)
    return out


def parse(ref: str) -> tuple[int, int, int]:
    surah, _, ayat = ref.partition(":")
    start, _, end = ayat.partition("-")
    return int(surah), int(start), int(end or start)


def ayah(surah: int, number: int) -> str:
    """One ayah exactly as stored, minus the basmala the dataset prefixes to ayah 1 of suras other than
    1 and 9 (the same split the reader applies; the stored text itself is never edited)."""
    text = _quran()[str(surah)][number - 1]
    if number == 1 and surah not in (1, 9):
        words = text.split(" ")
        if len(words) > 4 and words[0].endswith("سْمِ"):
            text = " ".join(words[4:])
    return text


def verses(ref: str) -> str:
    """The exact text of `ref`, ayat joined by a space with their number in ornate brackets."""
    s, a, b = parse(ref)
    count = len(_quran()[str(s)])
    if not (1 <= a <= b <= count):
        raise ValueError(f"no such ayah range {ref}")
    return " ".join(f"{ayah(s, i)} ﴿{i}﴾" for i in range(a, b + 1))


def citation(ref: str) -> str:
    s, a, b = parse(ref)
    name = _surah_names().get(s, str(s))
    return f"سورة {name}، الآية {a}" if a == b else f"سورة {name}، الآيات {a}-{b}"


if __name__ == "__main__":
    for r in sys.argv[1:]:
        print(citation(r), "\n", verses(r))
