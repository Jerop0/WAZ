#!/usr/bin/env python3
"""Build app/src/main/assets/adhkar/benefits.json: verified virtues shown under specific adhkar.

Every `benefitAr` is cut VERBATIM (only directional marks and quote glyphs removed) from the Arabic
hadith text of https://github.com/fawazahmed0/hadith-api (editions ara-bukhari, ara-muslim,
ara-tirmidhi), fetched by its standard hadith number on 2026-12-08. The script refuses to write
anything if a clause is not found exactly. Gradings: al-Bukhari and Muslim are rated by inclusion in
their Sahih; al-Tirmidhi 3388 carries the grade listed for al-Albani in the same dataset; 212 and 3426 carry al-Tirmidhi's own words, printed in the same text.

Second source (2026-12-17): where CROSS_CHECK names an entry of the HadeethEnc encyclopedia
(https://hadeethenc.com, public API), the script also requires that entry to be graded sahih and to
contain the same key phrase. Records added from that date on must have one. This is a text and reference
check, not a scholar's review; the review fields stay empty until a person signs them.

Usage: python3 -I tools/build_adhkar_benefits.py <dir with ara-muslim.json, <book>-<n>.json and
       hadeethenc-<id>.json files>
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
    (16, ["hisn_10"], "tirmidhi", "3426", "أنس بن مالك", "مَنْ قَالَ", "وَتَنَحَّى عَنْهُ الشَّيْطَانُ", "حسن صحيح غريب", "الترمذي"),
    (23, ["hisn_15"], "muslim", "386", "سعد بن أبي وقاص", "مَنْ قَالَ حِينَ يَسْمَعُ الْمُؤَذِّنَ", "غُفِرَ لَهُ ذَنْبُهُ", "صحيح", "مسلم في صحيحه"),
    (25, ["hisn_15"], "bukhari", "614", "جابر بن عبد الله", "مَنْ قَالَ حِينَ يَسْمَعُ النِّدَاءَ", "شَفَاعَتِي يَوْمَ الْقِيَامَةِ", "صحيح", "البخاري في صحيحه"),
    (26, ["hisn_15"], "tirmidhi", "212", "أنس بن مالك", "الدُّعَاءُ لاَ يُرَدُّ", "وَالإِقَامَةِ", "حسن", "الترمذي"),
    (94, ["morning"], "muslim", "2726", "جويرية", "لَقَدْ قُلْتُ بَعْدَكِ", "وَمِدَادَ كَلِمَاتِهِ", "صحيح", "مسلم في صحيحه"),
    (154, ["hisn_53"], "muslim", "918", "أم سلمة", "مَا مِنْ مُسْلِمٍ تُصِيبُهُ مُصِيبَةٌ", "إِلاَّ أَخْلَفَ اللَّهُ لَهُ خَيْرًا مِنْهَا", "صحيح", "مسلم في صحيحه"),
    (192, ["hisn_81"], "bukhari", "6388", "ابن عباس", "لَوْ أَنَّ أَحَدَهُمْ", "لَمْ يَضُرَّهُ شَيْطَانٌ أَبَدًا", "صحيح", "البخاري في صحيحه"),
    (199, ["hisn_88"], "muslim", "809", "أبو الدرداء", "مَنْ حَفِظَ عَشْرَ آيَاتٍ", "عُصِمَ مِنَ الدَّجَّالِ", "صحيح", "مسلم في صحيحه"),
    (216, ["hisn_104"], "muslim", "2708", "خولة بنت حكيم", "مَنْ نَزَلَ مَنْزِلاً", "يَرْتَحِلَ مِنْ مَنْزِلِهِ ذَلِكَ", "صحيح", "مسلم في صحيحه"),
    (254, ["hisn_130"], "muslim", "2691", "أبو هريرة", "وَمَنْ قَالَ سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "مِثْلَ زَبَدِ الْبَحْرِ", "صحيح", "مسلم في صحيحه"),
    (256, ["hisn_130"], "muslim", "2694", "أبو هريرة", "كَلِمَتَانِ خَفِيفَتَانِ", "سُبْحَانَ اللَّهِ الْعَظِيمِ", "صحيح", "مسلم في صحيحه"),
    (257, ["hisn_130"], "muslim", "2695", "أبو هريرة", "لأَنْ أَقُولَ", "طَلَعَتْ عَلَيْهِ الشَّمْسُ", "صحيح", "مسلم في صحيحه"),
    (258, ["hisn_130"], "muslim", "2698", "سعد بن أبي وقاص", "يُسَبِّحُ مِائَةَ تَسْبِيحَةٍ", "أَلْفُ خَطِيئَةٍ", "صحيح", "مسلم في صحيحه"),
    (261, ["hisn_130"], "muslim", "2137", "سمرة بن جندب", "أَحَبُّ الْكَلاَمِ إِلَى اللَّهِ أَرْبَعٌ", "لاَ يَضُرُّكَ بِأَيِّهِنَّ بَدَأْتَ", "صحيح", "مسلم في صحيحه"),
]
# hisn ref -> (HadeethEnc entry, phrase that must occur in both texts)
CROSS_CHECK = {
    16: (3504, "ووقيت"), 23: (6272, "غفر له ذنبه"), 25: (10635, "حلت له شفاعتي يوم القيامة"),
    26: (5479, "الدعاء لا يرد بين الأذان والإقامة"), 69: (10948, "مثل زبد البحر"), 79: (5503, "فهو من أهل الجنة"),
    86: (6093, "الذي لا يضر مع اسمه شيء"), 93: (65905, "حتى يمسي"), 94: (5508, "ومداد كلماته"),
    101: (6274, "كفتاه"), 106: (6076, "خير لكما من خادم"), 154: (65772, "أخلف الله له خيرا منها"),
    192: (65955, "جنبنا الشيطان"), 199: (6265, "عصم من الدجال"), 216: (5932, "لم يضره شيء حتى يرتحل"),
    254: (5516, "حطت خطاياه"), 256: (5507, "ثقيلتان في الميزان"), 257: (6211, "مما طلعت عليه الشمس"),
    258: (3762, "فيكتب له ألف حسنة"), 261: (5475, "لا يضرك بأيهن بدأت"),
}
SINGLE_SOURCE_BEFORE_THE_RULE = {91, 100}
CHECKED_AT = "2026-12-17"
COLLECTION = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم", "tirmidhi": "جامع الترمذي"}
CLEAN = re.compile(r"[\u200e\u200f\"]")
DIAC = re.compile(r"[\u064B-\u0652\u0670\u0640]")


def skeleton(t):
    t = re.sub("[\u0622\u0623\u0625\u0671]", "\u0627", DIAC.sub("", CLEAN.sub("", t)))
    t = t.replace("\u0649", "\u064a").replace("\u0629", "\u0647")
    return re.sub(r"\s+", " ", re.sub(r"[^\u0621-\u064a ]", " ", t)).strip()


def second_source(src, ref, full_text):
    """The entry that confirms [ref], or None for the two records accepted before this rule."""
    if ref not in CROSS_CHECK:
        if ref not in SINGLE_SOURCE_BEFORE_THE_RULE:
            sys.exit(f"dhikr {ref} has no second source")
        return None
    number, phrase = CROSS_CHECK[ref]
    entry = json.load(open(os.path.join(src, f"hadeethenc-{number}.json"), encoding="utf-8"))
    for name, text in (("HadeethEnc", entry["hadeeth"]), ("the collection", full_text)):
        if skeleton(phrase) not in skeleton(text):
            sys.exit(f"dhikr {ref}: phrase not in {name}")
    if entry["grade"] != "صحيح":
        sys.exit(f"dhikr {ref}: HadeethEnc grade is {entry['grade']}")
    return f"https://hadeethenc.com/ar/browse/hadith/{number}"


def text_of(src, book, number):
    if book == "muslim":
        hadiths = json.load(open(os.path.join(src, "ara-muslim.json"), encoding="utf-8"))["hadiths"]
        # Standard (Arabic) numbering; the first sub-number carries the full wording.
        match = [h for h in hadiths if str(h.get("arabicnumber")).split(".")[0] == number]
        return match[0]["text"]
    return json.load(open(os.path.join(src, f"{book}-{number}.json"), encoding="utf-8"))["hadiths"][0]["text"]


def save_second_sources(part, addresses):
    path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "content", "second_sources.json")
    known = json.load(open(path, encoding="utf-8")) if os.path.exists(path) else {}
    known[part] = addresses
    with open(path, "w", encoding="utf-8") as f:
        json.dump(known, f, ensure_ascii=False, indent=1)
        f.write("\n")


def main(src):
    out, seconds = [], {}  # the app ships no website address: they are kept in content/second_sources.json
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
        confirmed = second_source(src, ref, text)
        for section in sections:
            out.append({
                "id": f"{section}-{ref}", "adhkarId": f"hisn-{ref}", "sectionId": section,
                "benefitAr": clause, "sourceAr": f"{COLLECTION[book]} ({number})",
                "hadithId": f"{book}:{number}", "narratorAr": narrator, "collectionAr": COLLECTION[book],
                "hadithNumber": number, "gradingAr": grading, "graderAr": grader, "verification": "VERIFIED",
                "checkedAt": CHECKED_AT, "secondSourceChecked": bool(confirmed), "scholarReviewer": None,
            })
            seconds[f"{section}-{ref}"] = confirmed
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    save_second_sources("adhkar_benefits", seconds)
    print(f"{len(out)} benefit records for {len(RECORDS)} adhkar")


if __name__ == "__main__":
    main(sys.argv[1])
