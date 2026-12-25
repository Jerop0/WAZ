#!/usr/bin/env python3
"""Build app/src/main/assets/fasting/guide.json: the meanings («أسرار») and the rules of fasting.

Every entry is a short explanation written for the app plus its evidence. The evidence is never typed: an
ayah is cut from the bundled Tanzil text, a hadith from Sahih al-Bukhari or Sahih Muslim by its standard
number, both between a start and an end phrase. A phrase that is not found stops the build.
The explanations are editorial and still need a scholar's review (`scholarReviewer` stays null).

Usage: python3 -I tools/build_fasting_guide.py   (downloads the two collections once, see hadith_source.py)
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools" / "content"))
import hadith_source as HS  # noqa: E402
import quran_source as QS  # noqa: E402

OUT = ROOT / "app/src/main/assets/fasting/guide.json"
AR = str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩")


def Q(ref: str, start: str = "", end: str = "") -> dict:
    surah, number, _ = QS.parse(ref)
    text = QS.ayah(surah, number)
    if start:
        text = HS.excerpt(text, start, end)
    text = re.sub(r"\s+", " ", re.sub("[\u06d6-\u06db]", "", text)).strip()
    name = QS.citation(ref).split("،")[0].replace("سورة ", "")
    return {"type": "quran", "textAr": text, "citationAr": f"{name}: {str(number).translate(AR)}"}


def H(book: str, number: int, start: str, end: str) -> dict:
    for h in HS.edition(f"ara-{book}"):
        if HS._ref_number(book, h) != number:
            continue
        try:
            text = HS.excerpt(h["text"], start, end)
        except ValueError:
            continue
        text = re.sub(r"\s+", " ", re.sub("[\u200e\u200f\"]", "", text)).strip()
        return {"type": "hadith", "textAr": text, "citationAr": f"{HS.COLLECTIONS[book]}، رقم {str(number).translate(AR)}"}
    raise SystemExit(f"{book} {number}: «{start}» … «{end}» not found")


SECRETS = [
    ("سر بينك وبين الله", "لا يعلم أحد أنك صائم حقًا إلا الله. اجعل صيامك له وحده، ولا تنتظر أن يراك الناس.",
     H("bukhari", 1904, "كل عمل ابن آدم له", "وأنا أجزي به")),
    ("الغاية هي التقوى", "ليس المقصود أن تجوع، بل أن يتعلم قلبك مراقبة الله وترك ما لا يرضيه.", Q("2:183")),
    ("تترك ما تحب لأجل الله", "الطعام أمامك ولا تمد يدك إليه. من قدر على ترك الحلال ساعات، قدر على ترك الحرام.",
     H("bukhari", 1894, "يترك طعامه وشرابه", "من أجلي")),
    ("لسانك يصوم أيضًا", "إذا صام بطنك فليصم لسانك عن الكذب والغيبة، وعينك عما لا يحل.",
     H("bukhari", 1903, "من لم يدع قول الزور", "طعامه وشرابه")),
    ("الصيام درع", "يحميك من الغضب والجدال. إن أساء إليك أحد فتذكر أنك صائم، وقلها بهدوء.",
     H("bukhari", 1894, "الصيام جنة", "إني صائم")),
    ("اغتنم الدعاء", "جاءت آية الدعاء بين آيات الصيام. أكثر من الدعاء وأنت صائم.", Q("2:186", "وإذا سألك عبادي", "إذا دعان")),
    ("تعرف قدر النعمة", "كوب الماء عند المغرب نعمة كبيرة. اشكر الله عليها، وتذكر من لا يجدها.", Q("2:185", "ولتكبروا الله", "تشكرون")),
    ("فرحتان للصائم", "فرحة عند الفطر، وفرحة أكبر عند لقاء الله. تذكرهما إذا تعبت.",
     H("bukhari", 1904, "للصائم فرحتان", "فرح بصومه")),
]

RULES = [
    ("النية في القلب", "اعزم بقلبك من الليل أنك صائم غدًا. لا يلزم أن تنطق بشيء.",
     H("bukhari", 1, "إنما الأعمال بالنيات", "ما نوى")),
    ("من الفجر إلى المغرب", "يبدأ الصيام مع أذان الفجر، وينتهي مع أذان المغرب.", Q("2:187", "وكلوا واشربوا", "إلى اليل")),
    ("عمّ تمتنع؟", "عن الطعام والشراب والشهوة طوال هذا الوقت.", H("bukhari", 1894, "يترك طعامه وشرابه", "من أجلي")),
    ("تسحّر ولو بشربة ماء", "السحور سنة، ويعينك على يومك.", H("bukhari", 1923, "تسحروا", "بركة")),
    ("أفطر فور الغروب", "إذا دخل وقت المغرب فأفطر ولا تؤخر.", H("bukhari", 1957, "لا يزال الناس بخير", "عجلوا الفطر")),
    ("أكلت أو شربت ناسيًا؟", "أكمل صومك، فصيامك صحيح.", H("bukhari", 1933, "إذا نسي فأكل", "وسقاه")),
    ("المريض والمسافر", "لهما أن يفطرا في رمضان، ثم يصوما أيامًا بعده بدلًا منها.",
     Q("2:185", "ومن كان مريضا", "أيام أخر")),
    ("الحائض", "لا تصوم أيام حيضها، وتصوم بدلًا منها بعد رمضان.",
     H("muslim", 335, "كان يصيبنا ذلك", "بقضاء الصلاة")),
    ("بداية رمضان ونهايته", "برؤية الهلال، وإلا أكملنا الشهر ثلاثين يومًا. اتبع الإعلان الرسمي في بلدك.",
     H("bukhari", 1909, "صوموا لرؤيته", "شعبان ثلاثين")),
]

NOTE = "هذه قواعد عامة مع أدلتها. إن كنت مريضًا أو لك حالة خاصة، فاسأل طبيبك وأهل العلم."


def main() -> int:
    rows = lambda items: [{"titleAr": t, "textAr": x, "evidence": e} for t, x, e in items]
    data = {"schemaVersion": 1, "scholarReviewer": None, "noteAr": NOTE, "secrets": rows(SECRETS), "rules": rows(RULES)}
    OUT.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{OUT.relative_to(ROOT)}: {len(SECRETS)} secrets, {len(RULES)} rules")
    return 0


if __name__ == "__main__":
    sys.exit(main())
