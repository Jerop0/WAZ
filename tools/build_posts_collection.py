#!/usr/bin/env python3
"""Build the Intention and Death/Hereafter post collections published through the content backend.

Every post = a short editorial line (our wording, never attributed to the Prophet ﷺ) + one quoted
text taken VERBATIM:
  * Quran: app/src/main/assets/quran/quran_uthmani.json (Tanzil Uthmani, already bundled in the app);
  * hadith: https://github.com/fawazahmed0/hadith-api editions ara-bukhari / ara-muslim / ara-tirmidhi,
    by standard number, fetched 2026-12-08. Anchors are matched without diacritics; the clause is cut
    from the original vocalised text. The script fails rather than write an unverifiable quote.

Each intention post carries ONE intention (title + one line + its evidence), so it is a separate,
notification-ready post. Stable keys give stable post ids, so publishing twice never duplicates.

Usage: python3 -I tools/build_posts_collection.py <hadith dir>   ->  backend/data/posts_collection.json
"""
import json
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
QURAN = os.path.join(ROOT, "app", "src", "main", "assets", "quran", "quran_uthmani.json")
SURAHS = os.path.join(ROOT, "app", "src", "main", "assets", "quran", "surahs.json")
OUT = os.path.join(ROOT, "backend", "data", "posts_collection.json")
DIAC = re.compile(r"[ً-ْٰـۡ-ࣰۭ-ࣿ]")
CLEAN = re.compile(r"[‎‏\"]")
BOOK = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم", "tirmidhi": "جامع الترمذي"}

INTENTION = "intention_general"
DEATH = "death_hereafter"

# key, topic, title, editorial line, evidence, narrator / note, grade
# evidence: ("hadith", book, number, start, end) or ("quran", surah, first ayah, last ayah)
POSTS = [
    # T08: the five examples of the Intention screen, one post each («نيّة العمل» already exists).
    ("intention-eating", INTENTION, "نيّة الأكل", "كُل لتتقوّى على طاعة الله، فيصير طعامك عبادة تؤجر عليها.",
     ("hadith", "bukhari", "1", "إِنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ", "لِكُلِّ امْرِئٍ مَا نَوَى"), "عن عمر بن الخطاب", "صحيح"),
    ("intention-marriage", INTENTION, "نيّة الزواج", "انوِ بزواجك العفاف وبناء أسرة صالحة؛ فالحلال الذي تُحسن نيته أجر.",
     ("hadith", "muslim", "1006", "وَفِي بُضْعِ أَحَدِكُمْ صَدَقَةٌ", "كَانَ لَهُ أَجْرٌ"), "عن أبي ذر", "صحيح"),
    ("intention-sleep", INTENTION, "نيّة النوم", "نَم لتستريح وتقوم نشيطًا للطاعة، فتحتسب نومك كما تحتسب قيامك.",
     ("hadith", "bukhari", "4342", "فَأَحْتَسِبُ نَوْمَتِي", "قَوْمَتِي"), "من قول معاذ بن جبل رضي الله عنه", "صحيح"),
    ("intention-learning", INTENTION, "نيّة التعلّم", "تعلّم العلم النافع لتنفع به نفسك والناس، واطلب به وجه الله.",
     ("hadith", "muslim", "2699", "وَمَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ", "طَرِيقًا إِلَى الْجَنَّةِ"), "عن أبي هريرة", "صحيح"),
    ("intention-renew", INTENTION, "جدّد نيتك", "حتى العبادات قد تصير عادة؛ توقّف لحظة واسأل: لمن أفعل هذا؟",
     ("hadith", "bukhari", "1", "إِنَّمَا الْأَعْمَالُ بِالنِّيَّاتِ", "لِكُلِّ امْرِئٍ مَا نَوَى"), "عن عمر بن الخطاب", "صحيح"),
    # T09: more ordinary permissible acts that become worship with a sincere intention.
    ("intention-family-spending", INTENTION, "نيّة النفقة على الأهل", "ما تنفقه على بيتك وأهلك تحتسبه عند الله صدقة.",
     ("hadith", "bukhari", "55", "إِذَا أَنْفَقَ الرَّجُلُ", "فَهُوَ لَهُ صَدَقَةٌ"), "عن أبي مسعود البدري", "صحيح"),
    ("intention-feeding-family", INTENTION, "لقمة في فم أهلك", "حتى اللقمة تضعها في فم زوجتك تُؤجر عليها إذا ابتغيت بها وجه الله.",
     ("hadith", "bukhari", "56", "إِنَّكَ لَنْ تُنْفِقَ نَفَقَةً", "فِي فَمِ امْرَأَتِكَ"), "عن سعد بن أبي وقاص", "صحيح"),
    ("intention-planting", INTENTION, "نيّة الزرع", "ازرع أو اغرس ولو شيئًا صغيرًا، وانوِ نفع خلق الله.",
     ("hadith", "bukhari", "2320", "مَا مِنْ مُسْلِمٍ يَغْرِسُ غَرْسًا", "كَانَ لَهُ بِهِ صَدَقَةٌ"), "عن أنس بن مالك", "صحيح"),
    ("intention-good-word", INTENTION, "نيّة الكلمة الطيبة", "كلمتك اللطيفة لأهلك وزملائك صدقة إذا قصدت بها الخير.",
     ("hadith", "bukhari", "2989", "وَالْكَلِمَةُ الطَّيِّبَةُ صَدَقَةٌ", "وَالْكَلِمَةُ الطَّيِّبَةُ صَدَقَةٌ"), "عن أبي هريرة", "صحيح"),
    ("intention-walk-to-prayer", INTENTION, "نيّة الطريق إلى الصلاة", "احتسب خطواتك إلى المسجد؛ كل خطوة لها أجر.",
     ("hadith", "bukhari", "2989", "وَكُلُّ خَطْوَةٍ يَخْطُوهَا", "إِلَى الصَّلاَةِ صَدَقَةٌ"), "عن أبي هريرة", "صحيح"),
    ("intention-remove-harm", INTENTION, "نيّة إماطة الأذى", "إذا أزلت شيئًا يؤذي الناس من الطريق فانوِ به وجه الله.",
     ("hadith", "bukhari", "2989", "وَيُمِيطُ الأَذَى", "عَنِ الطَّرِيقِ صَدَقَةٌ"), "عن أبي هريرة", "صحيح"),
    ("intention-helping", INTENTION, "نيّة مساعدة الناس", "حين تعين أحدًا في حمل متاعه أو قضاء حاجته فاحتسبها صدقة.",
     ("hadith", "bukhari", "2989", "وَيُعِينُ الرَّجُلَ عَلَى دَابَّتِهِ", "مَتَاعَهُ صَدَقَةٌ"), "عن أبي هريرة", "صحيح"),
    ("intention-smile", INTENTION, "نيّة الابتسامة", "ابتسامتك في وجه أخيك عمل يسير، فاجعله لله.",
     ("hadith", "tirmidhi", "1956", "تَبَسُّمُكَ فِي وَجْهِ أَخِيكَ", "لَكَ صَدَقَةٌ"), "عن أبي ذر", "صحيح — صححه الألباني"),
    ("intention-serving-others", INTENTION, "نيّة خدمة الآخرين", "حين تكون في حاجة أخيك فأنت في عون الله.",
     ("hadith", "muslim", "2699", "وَاللَّهُ فِي عَوْنِ الْعَبْدِ", "فِي عَوْنِ أَخِيهِ"), "عن أبي هريرة", "صحيح"),
    # T11: Death and the Hereafter.
    ("death-every-soul", DEATH, "كل نفس ذائقة الموت", "الموت موعد مؤكد لكل أحد، والفوز الحقيقي أن تُزحزح عن النار.",
     ("quran", 3, 185, 185), None, None),
    ("death-cannot-flee", DEATH, "لا مهرب منه", "ما نهرب من التفكير فيه آتٍ لا محالة، فلنستعد له بدل أن نغفل عنه.",
     ("quran", 62, 8, 8), None, None),
    ("death-before-it-comes", DEATH, "قبل أن يأتي أحدكم الموت", "تصدّق اليوم، فهناك من يتمنى يومًا واحدًا ليتصدق فيه.",
     ("quran", 63, 10, 10), None, None),
    ("death-agony", DEATH, "سكرة الموت", "لحظة ستأتي على كل واحد منا؛ فلتجدنا مستعدين.",
     ("quran", 50, 19, 19), None, None),
    ("hereafter-true-life", DEATH, "الحياة الحقيقية", "الدنيا ممر، والدار الآخرة هي الحياة الكاملة الباقية.",
     ("quran", 29, 64, 64), None, None),
    ("hereafter-atom-weight", DEATH, "مثقال ذرة", "لا تحقرن عملًا صغيرًا من الخير، ولا تستهن بذنب صغير.",
     ("quran", 99, 7, 8), None, None),
    ("death-stranger", DEATH, "كأنك غريب", "عِش في الدنيا عيش المسافر: يأخذ منها ما يبلّغه، وقلبه في وطنه.",
     ("hadith", "bukhari", "6416", "كُنْ فِي الدُّنْيَا", "أَوْ عَابِرُ سَبِيلٍ"), "عن عبد الله بن عمر", "صحيح"),
    ("death-what-remains", DEATH, "ما الذي يبقى معك؟", "الأهل والمال يرجعون من المقبرة، ويبقى عملك وحده؛ فاعتنِ به.",
     ("hadith", "bukhari", "6514", "يَتْبَعُ الْمَيِّتَ ثَلاَثَةٌ", "وَيَبْقَى عَمَلُهُ"), "عن أنس بن مالك", "صحيح"),
    ("death-lasting-deeds", DEATH, "عمل لا ينقطع", "اترك بعدك صدقة جارية أو علمًا نافعًا أو ولدًا صالحًا يدعو لك.",
     ("hadith", "muslim", "1631", "إِذَا مَاتَ الإِنْسَانُ", "وَلَدٍ صَالِحٍ يَدْعُو لَهُ"), "عن أبي هريرة", "صحيح"),
    ("death-meeting-allah", DEATH, "لقاء الله", "اعمل اليوم ما يجعلك تحب لقاء ربك.",
     ("hadith", "bukhari", "6507", "مَنْ أَحَبَّ لِقَاءَ اللَّهِ", "كَرِهَ اللَّهُ لِقَاءَهُ"), "عن عبادة بن الصامت", "صحيح"),
]


def bare_index(text):
    bare, pos = [], []
    for k, ch in enumerate(text):
        if not DIAC.match(ch):
            bare.append(ch)
            pos.append(k)
    return "".join(bare), pos


def cut(text, start, end):
    bare, pos = bare_index(text)
    s, e = DIAC.sub("", start), DIAC.sub("", end)
    i = bare.find(s)
    j = bare.find(e, i)
    if i < 0 or j < 0:
        return None
    last = pos[j + len(e) - 1]
    while last + 1 < len(text) and DIAC.match(text[last + 1]):
        last += 1
    return text[pos[i]:last + 1].strip(" .،")


def hadith_text(src, book, number):
    if book == "muslim":
        hs = json.load(open(os.path.join(src, "ara-muslim.json"), encoding="utf-8"))["hadiths"]
        text = [h for h in hs if str(h.get("arabicnumber")).split(".")[0] == number][0]["text"]
    else:
        text = json.load(open(os.path.join(src, f"{book}-{number}.json"), encoding="utf-8"))["hadiths"][0]["text"]
    return re.sub(r"\s+([.،])", r"\1", re.sub(r"\s+", " ", CLEAN.sub("", text)))


def main(src):
    quran = json.load(open(QURAN, encoding="utf-8"))
    names = {}
    for s in json.load(open(SURAHS, encoding="utf-8")):
        names[int(s["n"])] = s["name"]
    out = []
    for order, (key, topic, title, line, ev, narrator, grade) in enumerate(POSTS):
        if ev[0] == "quran":
            _, sura, first, last = ev
            ayat = quran[str(sura)][first - 1:last]
            quote = " ".join(ayat)
            ref = f"سورة {names[sura]}: {first}" + (f"–{last}" if last != first else "")
            body = f"{line}\n\n﴿{quote}﴾"
            source = ref
            reference = ref
        else:
            _, book, number, start, end = ev
            quote = cut(hadith_text(src, book, number), start, end)
            if not quote:
                sys.exit(f"{key}: quote not found verbatim in {book} {number}")
            body = f"{line}\n\n«{quote}»"
            source = f"{BOOK[book]} ({number})"
            reference = f"{source}، {narrator}" if narrator else source
        out.append({
            "key": key, "topic_id": topic, "title": title, "body": body,
            "category": "intention" if topic == INTENTION else "hereafter",
            "source": source, "reference_text": reference, "grade": grade or "",
            "sort_order": 100 + order,
        })
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    print(f"{len(out)} posts -> {OUT}")


if __name__ == "__main__":
    main(sys.argv[1])
