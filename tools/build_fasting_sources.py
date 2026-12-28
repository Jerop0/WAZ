#!/usr/bin/env python3
"""Build app/src/main/assets/fasting/sources.json: the narrations behind the fasting feature.

Each quote is cut verbatim from the collection text of https://github.com/fawazahmed0/hadith-api
(fetched by its standard number) and kept only when the HadeethEnc encyclopedia
(https://hadeethenc.com) has an entry graded sahih or hasan whose references cite the same
collection number. Nothing is paraphrased; a record that fails a check stops the build.
This is a text and reference check, not a scholar's review.

Usage: python3 -I tools/build_fasting_sources.py <dir with ara-muslim.json, <book>-<n>.json, enc_all.json>
"""
import json
import os
import re
import sys
import time
import urllib.request

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "fasting", "sources.json")
MARKS = re.compile("[\u064b-\u0652\u0670\u0640\u200e\u200f]")
COLLECTION = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم", "tirmidhi": "جامع الترمذي"}
REF_NAME = {"bukhari": "البخاري", "muslim": "مسلم", "tirmidhi": "الترمذي"}

# HadeethEnc titles hold only the start of a narration: these records name their entry and the phrase
# that must occur in it.
ENTRY = {
    "shield": (3546, "والصيام جنة"), "reward": (3546, "كل عمل ابن آدم له"), "two_joys": (3546, "للصائم فرحتان"),
    "no_quarrel": (3546, "فلا يرفث ولا يصخب"), "arafah": (65874, "يوم عرفة"),
    "ashura": (65874, "يوم عاشوراء"), "dhul_hijjah": (6255, "أيام العشر"), "before_ramadan": (4508, "لا تقدموا رمضان"),
}

# (id, topic, book, number, narrator, start, end, grade, grader)
RECORDS = [
    ("shield", "VIRTUE", "bukhari", "1904", "أبو هريرة", "وَالصِّيَامُ جُنَّةٌ", "وَالصِّيَامُ جُنَّةٌ", "صحيح", "البخاري في صحيحه"),
    ("rayyan", "VIRTUE", "bukhari", "1896", "سهل بن سعد", "إِنَّ فِي الْجَنَّةِ بَابًا", "لاَ يَدْخُلُ مِنْهُ أَحَدٌ غَيْرُهُمْ", "صحيح", "البخاري في صحيحه"),
    ("reward", "VIRTUE", "bukhari", "1904", "أبو هريرة", "كُلُّ عَمَلِ ابْنِ آدَمَ لَهُ", "وَأَنَا أَجْزِي بِهِ", "صحيح", "البخاري في صحيحه"),
    ("two_joys", "VIRTUE", "bukhari", "1904", "أبو هريرة", "لِلصَّائِمِ فَرْحَتَانِ", "فَرِحَ بِصَوْمِهِ", "صحيح", "البخاري في صحيحه"),
    # These three were read in Sahih Muslim on hdith.com and in the public-domain edition (2026-12-28); al-Tirmidhi 747 and 761 were replaced.
    ("monday", "MONDAY_THURSDAY", "muslim", "1162", "أبو قتادة الأنصاري", "سُئِلَ عَنْ صَوْمِ الاِثْنَيْنِ", "وَفِيهِ أُنْزِلَ عَلَىَّ", "صحيح", "مسلم في صحيحه"),
    ("deeds_shown", "MONDAY_THURSDAY", "muslim", "2565", "أبو هريرة", "تُعْرَضُ الأَعْمَالُ", "لاَ يُشْرِكُ بِاللَّهِ شَيْئًا", "صحيح", "مسلم في صحيحه"),
    ("three_days", "WHITE_DAYS", "bukhari", "1981", "أبو هريرة", "أَوْصَانِي خَلِيلِي", "مِنْ كُلِّ شَهْرٍ", "صحيح", "البخاري في صحيحه"),
    ("white_days", "WHITE_DAYS", "muslim", "1162", "أبو قتادة الأنصاري", "ثَلاَثٌ مِنْ كُلِّ شَهْرٍ", "صِيَامُ الدَّهْرِ كُلِّهِ", "صحيح", "مسلم في صحيحه"),
    ("arafah", "ARAFAH", "muslim", "1162", "أبو قتادة الأنصاري", "صِيَامُ يَوْمِ عَرَفَةَ", "وَالسَّنَةَ الَّتِي بَعْدَهُ", "صحيح", "مسلم في صحيحه"),
    ("ashura", "ASHURA", "muslim", "1162", "أبو قتادة الأنصاري", "وَصِيَامُ يَوْمِ عَاشُورَاءَ", "السَّنَةَ الَّتِي قَبْلَهُ", "صحيح", "مسلم في صحيحه"),
    ("tasua", "ASHURA", "muslim", "1134", "عبد الله بن عباس", "لَئِنْ بَقِيتُ إِلَى قَابِلٍ", "لأَصُومَنَّ التَّاسِعَ", "صحيح", "مسلم في صحيحه"),
    ("shawwal", "SHAWWAL", "muslim", "1164", "أبو أيوب الأنصاري", "مَنْ صَامَ رَمَضَانَ", "كَانَ كَصِيَامِ الدَّهْرِ", "صحيح", "مسلم في صحيحه"),
    ("dhul_hijjah", "DHUL_HIJJAH", "bukhari", "969", "عبد الله بن عباس", "مَا الْعَمَلُ فِي أَيَّامٍ", "فِي هَذِهِ", "صحيح", "البخاري في صحيحه"),
    ("shaban", "SHABAN", "bukhari", "1969", "عائشة", "وَمَا رَأَيْتُهُ أَكْثَرَ صِيَامًا", "فِي شَعْبَانَ", "صحيح", "البخاري في صحيحه"),
    ("false_speech", "CONDUCT", "bukhari", "1903", "أبو هريرة", "مَنْ لَمْ يَدَعْ قَوْلَ الزُّورِ", "طَعَامَهُ وَشَرَابَهُ", "صحيح", "البخاري في صحيحه"),
    ("no_quarrel", "CONDUCT", "bukhari", "1904", "أبو هريرة", "وَإِذَا كَانَ يَوْمُ صَوْمِ أَحَدِكُمْ", "إِنِّي امْرُؤٌ صَائِمٌ", "صحيح", "البخاري في صحيحه"),
    ("eid", "FORBIDDEN", "bukhari", "1990", "عمر بن الخطاب", "هَذَانِ يَوْمَانِ", "مِنْ نُسُكِكُمْ", "صحيح", "البخاري في صحيحه"),
    ("tashreeq", "FORBIDDEN", "muslim", "1141", "نبيشة الهذلي", "أَيَّامُ التَّشْرِيقِ", "أَيَّامُ أَكْلٍ وَشُرْبٍ", "صحيح", "مسلم في صحيحه"),
    ("friday", "FORBIDDEN", "bukhari", "1985", "أبو هريرة", "لاَ يَصُومَنَّ أَحَدُكُمْ يَوْمَ الْجُمُعَةِ", "يَوْمًا قَبْلَهُ أَوْ بَعْدَهُ", "صحيح", "البخاري في صحيحه"),
    ("before_ramadan", "FORBIDDEN", "bukhari", "1914", "أبو هريرة", "لاَ يَتَقَدَّمَنَّ أَحَدُكُمْ رَمَضَانَ", "فَلْيَصُمْ ذَلِكَ الْيَوْمَ", "صحيح", "البخاري في صحيحه"),
]


def skeleton(t):
    t = re.sub("[\u0622\u0623\u0625\u0671]", "\u0627", MARKS.sub("", t))
    t = t.replace("\u0649", "\u064a").replace("\u0629", "\u0647")
    return re.sub(r"\s+", " ", re.sub(r"[^\u0621-\u064a ]", " ", t)).strip()


def collection_text(src, book, number):
    if book == "muslim":
        hadiths = json.load(open(os.path.join(src, "ara-muslim.json"), encoding="utf-8"))["hadiths"]
        return " ".join(h["text"] for h in hadiths if str(h.get("arabicnumber")).split(".")[0] == number)
    return json.load(open(os.path.join(src, f"{book}-{number}.json"), encoding="utf-8"))["hadiths"][0]["text"]


def cut(text, start, end):
    text = re.sub(r"\s+", " ", re.sub("[\u200e\u200f\"]", "", text))
    bare, pos = [], []
    for k, ch in enumerate(text):
        if not MARKS.match(ch):
            bare.append(ch)
            pos.append(k)
    bare = "".join(bare)
    i = bare.find(MARKS.sub("", start))
    j = bare.find(MARKS.sub("", end), i)
    if i < 0 or j < 0:
        return None
    last = pos[j + len(MARKS.sub("", end)) - 1]
    while last + 1 < len(text) and MARKS.match(text[last + 1]):
        last += 1
    return text[pos[i]:last + 1].strip(" .،")


def encyclopedia(src, rid, phrase, book, number):
    """A HadeethEnc entry whose text contains the phrase and whose references cite book (number)."""
    titles = json.load(open(os.path.join(src, "enc_all.json"), encoding="utf-8"))
    if rid in ENTRY:
        entry_ids, phrase = [str(ENTRY[rid][0])], ENTRY[rid][1]
    else:
        entry_ids = [i for i, title in titles.items() if skeleton(phrase) in skeleton(title)]
    for entry_id in entry_ids:
        path = os.path.join(src, f"hadeethenc-{entry_id}.json")
        if not os.path.exists(path):
            url = f"https://hadeethenc.com/api/v1/hadeeths/one/?language=ar&id={entry_id}"
            data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=40).read()
            open(path, "wb").write(data)
            time.sleep(0.3)
        entry = json.load(open(path, encoding="utf-8"))
        if skeleton(phrase) not in skeleton(entry.get("hadeeth") or ""):
            continue
        cited = re.sub(r"[\u0660-\u0669]", lambda m: str(ord(m.group()) - 0x660), entry.get("reference") or "")
        names_book = REF_NAME[book] in (entry.get("reference") or "") + (entry.get("attribution") or "")
        # Some entries cite the collection without a number: accepted only when no other number is cited.
        same_number = re.search(rf"\({number}[\)\-،,]", cited) or not re.search(r"\(\d+\)", cited)
        grade = entry.get("grade") or ""
        if re.search("صحيح|حسن", grade) and "ضعيف" not in grade and names_book and same_number:
            return f"https://hadeethenc.com/ar/browse/hadith/{entry_id}"
    return None


def save_second_sources(part, addresses):
    path = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "content", "second_sources.json")
    known = json.load(open(path, encoding="utf-8")) if os.path.exists(path) else {}
    known[part] = addresses
    with open(path, "w", encoding="utf-8") as f:
        json.dump(known, f, ensure_ascii=False, indent=1)
        f.write("\n")


def main(src):
    out, seconds = [], {}  # the app ships no website address: they are kept in content/second_sources.json
    for rid, topic, book, number, narrator, start, end, grade, grader in RECORDS:
        quote = cut(collection_text(src, book, number), start, end)
        if not quote:
            sys.exit(f"{rid}: quote not found in {book} {number}")
        second = encyclopedia(src, rid, start, book, number)
        if not second:
            sys.exit(f"{rid}: no HadeethEnc entry citing {book} {number}")
        out.append({
            "id": rid, "topic": topic, "quoteAr": quote, "collectionAr": COLLECTION[book], "number": number,
            "narratorAr": narrator, "gradeAr": grade, "graderAr": grader,
            "checkedAt": "2026-12-17", "secondSourceChecked": True, "scholarReviewer": None,
        })
        seconds[rid] = second
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump({"schemaVersion": 1, "records": out}, f, ensure_ascii=False, indent=1)
        f.write("\n")
    save_second_sources("fasting", seconds)
    print(f"{len(out)} records")


if __name__ == "__main__":
    main(sys.argv[1])
