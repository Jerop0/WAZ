#!/usr/bin/env python3
"""Generate WADHAKKIR's bundled Arabic Quran assets from Al Quran Cloud.

Source: https://api.alquran.cloud/v1  (free, no key). Edition `quran-uthmani` = the
authentic Hafs ʿan ʿAsim Uthmani text. This is the same provider the /server game_quran
module uses for its translations; here we take the ARABIC text + Arabic surah names, which
that module skipped (its bitmap fonts can't render Arabic).

Outputs (committed, so the app needs no network at runtime):
  app/src/main/assets/quran/surahs.json        [{"n":1,"name":"الفاتحة","ayahs":7,"type":"مكية"}, ...]
  app/src/main/assets/quran/quran_uthmani.json {"1":["ayah1", ...], ..., "114":[...]}

Verse text is stored EXACTLY as the source returns it (only surrounding whitespace is
trimmed — no Quranic characters are altered). Run once: `python3 tools/build_quran_assets.py`.
"""
import json
import os
import re
import sys
import urllib.request

BASE = "https://api.alquran.cloud/v1"

# Canonical Arabic surah names (metadata, not verse text) for clean display.
SURAH_NAMES = [
    "الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس",
    "هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه",
    "الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم",
    "لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر",
    "فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق",
    "الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة",
    "الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج",
    "نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس",
    "التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد",
    "الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات",
    "القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر",
    "المسد","الإخلاص","الفلق","الناس",
]
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "quran")

# Canonical ayah counts for validation (1..114).
AYAH_COUNTS = [7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,112,78,118,64,77,227,93,88,69,60,34,30,73,54,45,83,182,88,75,85,54,53,89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,12,30,52,52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,5,4,5,6]


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return json.loads(urllib.request.urlopen(req, timeout=120).read())


def clean_name(arabic_name):
    # API returns e.g. "سُورَةُ ٱلْفَاتِحَةِ"; drop the leading word سورة and diacritics for a clean label.
    name = re.sub(r"^\s*سُورَةُ?\s+", "", arabic_name)
    name = re.sub(r"[ً-ْٰٓ-ٕـ]", "", name)  # harakat, dagger alif, tatweel
    return name.strip()


def arabic_type(revelation_type):
    return "مكية" if revelation_type == "Meccan" else "مدنية"


def main():
    data = get(BASE + "/quran/quran-uthmani")["data"]["surahs"]
    if len(data) != 114:
        sys.exit("expected 114 surahs, got %d" % len(data))
    os.makedirs(OUT, exist_ok=True)

    surahs = []
    quran = {}
    for s in sorted(data, key=lambda x: x["number"]):
        n = s["number"]
        verses = [a["text"].replace("﻿", "").strip() for a in sorted(s["ayahs"], key=lambda a: a["numberInSurah"])]
        if len(verses) != AYAH_COUNTS[n - 1]:
            sys.exit("surah %d: %d verses, expected %d" % (n, len(verses), AYAH_COUNTS[n - 1]))
        quran[str(n)] = verses
        surahs.append({
            "n": n,
            "name": SURAH_NAMES[n - 1],
            "ayahs": len(verses),
            "type": arabic_type(s.get("revelationType", "Meccan")),
        })

    with open(os.path.join(OUT, "surahs.json"), "w", encoding="utf-8") as f:
        json.dump(surahs, f, ensure_ascii=False)
    with open(os.path.join(OUT, "quran_uthmani.json"), "w", encoding="utf-8") as f:
        json.dump(quran, f, ensure_ascii=False)

    total = sum(len(v) for v in quran.values())
    print("wrote %d surahs, %d ayat -> %s" % (len(surahs), total, OUT))


if __name__ == "__main__":
    main()
