#!/usr/bin/env python3
"""Build app/src/main/assets/adhkar/benefits.json: verified virtues shown under specific adhkar.

Every `benefitAr` is cut VERBATIM (only directional marks and quote glyphs removed) from the Arabic
hadith text of https://github.com/fawazahmed0/hadith-api (editions ara-bukhari, ara-muslim,
ara-tirmidhi), fetched by its standard hadith number on 2026-12-08. The script refuses to write
anything if a clause is not found exactly. Gradings: al-Bukhari and Muslim are rated by inclusion in
their Sahih; al-Tirmidhi 3388 carries the grade listed for al-Albani in the same dataset.

Usage: python3 -I tools/build_adhkar_benefits.py <dir with ara-muslim.json and <book>-<n>.json files>
"""
import json
import os
import re
import sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "adhkar", "benefits.json")

# (hisn ref, sections, book, number, narrator, start, end, grading, grader)
RECORDS = [
    (79, ["morning", "evening"], "bukhari", "6306", "شداد بن أوس", "وَمَنْ قَالَهَا مِنَ النَّهَارِ", "فَمَاتَ قَبْلَ أَنْ يُصْبِحَ، فَهْوَ مِنْ أَهْلِ الْجَنَّةِ", "صحيح", "البخاري في صحيحه"),
    (86, ["morning", "evening"], "tirmidhi", "3388", "عثمان بن عفان", "مَا مِنْ عَبْدٍ يَقُولُ", "فَيَضُرُّهُ شَيْءٌ", "حسن صحيح", "الألباني"),
    (91, ["morning", "evening"], "muslim", "2692", "أبو هريرة", "مَنْ قَالَ حِينَ يُصْبِحُ", "أَوْ زَادَ عَلَيْهِ", "صحيح", "مسلم في صحيحه"),
    (93, ["morning"], "bukhari", "3293", "أبو هريرة", "مَنْ قَالَ لاَ إِلَهَ إِلاَّ اللَّهُ", "إِلاَّ أَحَدٌ عَمِلَ أَكْثَرَ مِنْ ذَلِكَ", "صحيح", "البخاري في صحيحه"),
    (100, ["sleep"], "bukhari", "2311", "أبو هريرة", "قَالَ لِي إِذَا أَوَيْتَ إِلَى فِرَاشِكَ فَاقْرَأْ آيَةَ الْكُرْسِيِّ مِنْ أَوَّلِهَا", "وَهُوَ كَذُوبٌ", "صحيح", "البخاري في صحيحه (تعليقًا بصيغة الجزم)"),
    (101, ["sleep"], "bukhari", "5009", "أبو مسعود البدري", "مَنْ قَرَأَ بِالآيَتَيْنِ", "كَفَتَاهُ", "صحيح", "البخاري في صحيحه"),
    (106, ["sleep"], "bukhari", "3705", "علي بن أبي طالب", "أَلاَ أُعَلِّمُكُمَا", "خَيْرٌ لَكُمَا مِنْ خَادِمٍ", "صحيح", "البخاري في صحيحه"),
    (69, ["hisn_25"], "muslim", "597", "أبو هريرة", "مَنْ سَبَّحَ اللَّهَ", "مِثْلَ زَبَدِ الْبَحْرِ", "صحيح", "مسلم في صحيحه"),
]
COLLECTION = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم", "tirmidhi": "جامع الترمذي"}
CLEAN = re.compile(r"[\u200e\u200f\"]")
DIAC = re.compile(r"[\u064B-\u0652\u0670\u0640]")


def text_of(src, book, number):
    if book == "muslim":
        hadiths = json.load(open(os.path.join(src, "ara-muslim.json"), encoding="utf-8"))["hadiths"]
        # Standard (Arabic) numbering; the first sub-number carries the full wording.
        match = [h for h in hadiths if str(h.get("arabicnumber")).split(".")[0] == number]
        return match[0]["text"]
    return json.load(open(os.path.join(src, f"{book}-{number}.json"), encoding="utf-8"))["hadiths"][0]["text"]


def main(src):
    out = []
    for ref, sections, book, number, narrator, start, end, grading, grader in RECORDS:
        text = re.sub(r"\s+([.،])", r"\1", re.sub(r"\s+", " ", CLEAN.sub("", text_of(src, book, number))))
        # Anchors are matched without diacritics (their stored order differs between sources); the
        # clause itself is cut from the original, fully vocalised text.
        bare, pos = [], []
        for k, ch in enumerate(text):
            if not DIAC.match(ch):
                bare.append(ch)
                pos.append(k)
        bare = "".join(bare)
        i, j = bare.find(DIAC.sub("", start)), bare.find(DIAC.sub("", end))
        if i < 0 or j < i:
            sys.exit(f"clause not found verbatim: {book} {number}")
        last = pos[j + len(DIAC.sub("", end)) - 1]
        while last + 1 < len(text) and DIAC.match(text[last + 1]):
            last += 1
        clause = text[pos[i]:last + 1].strip(" .،")
        for section in sections:
            out.append({
                "id": f"{section}-{ref}", "adhkarId": f"hisn-{ref}", "sectionId": section,
                "benefitAr": clause, "sourceAr": f"{COLLECTION[book]} ({number})",
                "hadithId": f"{book}:{number}", "narratorAr": narrator, "collectionAr": COLLECTION[book],
                "hadithNumber": number, "gradingAr": grading, "graderAr": grader, "verification": "VERIFIED",
            })
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print(f"{len(out)} benefit records for {len(RECORDS)} adhkar")


if __name__ == "__main__":
    main(sys.argv[1])
