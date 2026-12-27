"""The short text of each line, for the form «مختصر»: one row of the phone with its label.

Nothing here is new wording. A short text is one of these, and check() refuses anything else:
- of an intention or plain advice of our own: the first part of the line, when it says something whole;
- of a name of Allah: the name with the first clause of its meaning;
- of a line about an ayah, a hadith or a scholar's words: the whole line, or our own title of its post, or whole
  clauses of our own practical step. Never a piece of the ayah, the hadith or the scholar's words.
Each one was read by itself. A line without a good one is not here: it stays in «كامل» only and is listed for the
owner in LINES_REVIEW_AR.md.
"""
from __future__ import annotations

import re

MARKS = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")
ROW = 46  # letters in one row, the label included; the same number as AlertText.ROW and LineBook::LETTERS
LABEL = {"niyyah": "النية: ", "name": "الاسم: "}
THIRD = "الصلاة: "  # the longest label of the third row («اليوم» and «الليلة» are not longer)
OWN = ("suggested_intention", "practical_advice")

# id -> its short text
SHORT = {
    # intentions after the prayer
    "ap_shukr": "انوِ بأذكارك شكر الله", "ap_tathbit": "انوِ أن يبقى أثر هذه الصلاة معك", "ap_qurb": "انوِ بجلوسك في مصلاك القرب من الله",
    "ap_ittiba": "انوِ بهذه الأذكار اتباع النبي ﷺ", "ap_qabul": "انوِ أن تسأل الله قبول صلاتك", "ap_khuluq": "انوِ أن يظهر أثر صلاتك في لسانك",
    "ap_dua": "انوِ أن تذكر في دعائك والديك", "ap_intizar": "انوِ من الآن الصلاة القادمة",
    # intentions of the prayer
    "int_prayer_obey": "انوِ بصلاتك امتثال أمر الله", "int_prayer_near": "انوِ التقرب إلى الله", "int_prayer_fard": "انوِ المحافظة على الصلاة في وقتها",
    "int_prayer_shukr": "انوِ بصلاتك شكر الله على نعمه", "int_prayer_dhikr": "انوِ بصلاتك ذكر الله", "int_prayer_huda": "انوِ بصلاتك طلب الهداية",
    "int_prayer_sunnah": "انوِ أن تصلي كما صلى النبي ﷺ", "int_prayer_jamaah": "إن تيسّر لك، فانوِ أداء الصلاة في جماعة",
    "int_prayer_heart": "انوِ بصلاتك إصلاح قلبك", "int_prayer_dua": "انوِ بصلاتك دعاء الله", "int_prayer_ihsan": "انوِ أن تصلي صلاة من يعلم أن الله يراه",
    "int_prayer_fajr": "انوِ أن تبدأ يومك بطاعة الله", "int_prayer_asr": "انوِ المحافظة على العصر", "int_prayer_isha_fajr": "إن تيسر لك، فانوِ صلاة العشاء في جماعة",
    "int_prayer_family": "انوِ أن تكون قدوة لأهلك في الصلاة", "int_prayer_tawbah": "انوِ بصلاتك الرجوع إلى الله",
    "int_rawatib_near": "انوِ بالسنن الرواتب التقرب إلى الله",
    "int_night_near": "انوِ بقيامك القرب من الله", "int_witr_sunnah": "انوِ بوترك اتباع وصية النبي ﷺ", "int_duha_shukr": "انوِ بركعتي الضحى شكر الله",
    # intentions of the day
    "int_daily_principle": "حوّل عادتك اليومية إلى عبادة بتغيير نيتك", "int_daily_eating": "كُل بنية التقوّي على طاعة الله",
    "int_daily_sleep": "نم بنية أن تستعيد قوتك لطاعة الله وعملك", "int_daily_waking": "انوِ مع استيقاظك أن يكون يومك شكرًا لله",
    "int_daily_study": "انوِ بدراستك طلب العلم النافع", "int_daily_quran_learning": "انوِ أن تتعلم من القرآن اليوم ولو آية",
    "int_daily_rest": "خذ راحتك بنية أن تعود بقوة إلى ما ينفعك", "int_daily_parents": "زر والديك أو اتصل بهما بنية البر",
    "int_daily_ties": "صِل رحمك بنية طاعة الله", "int_daily_helping": "أعِن أخاك بنية التقرب إلى الله",
    "int_daily_family_needs": "انوِ بقضاء حاجات بيتك القيام بالمسؤولية", "int_daily_spending": "انوِ بما تنفقه على أهلك الصدقة",
    "int_daily_travel": "اجعل سفرك في طاعة أو مباح بنية صالحة", "int_daily_cleanliness": "نظّف بيتك وبدنك بنية الطهارة",
    "int_daily_mercy": "انوِ أن ترحم من حولك اليوم", "int_daily_tongue": "انوِ أن تقول خيرًا أو تصمت",
    "int_work_halal": "انوِ بعملك طلب الرزق الحلال", "int_work_family": "انوِ بعملك الإنفاق على أهلك",
    "int_work_no_asking": "انوِ بعملك أن تستغني عن سؤال الناس", "int_work_benefit": "استحضر نية نفع الناس بعملك",
    "int_work_amanah": "انوِ بعملك أداء الأمانة", "int_work_ihsan": "انوِ أن تحسن عملك وتتقنه", "int_work_honesty": "انوِ الصدق في تعاملك",
    "int_work_charity": "انوِ أن يكون لك من كسبك الحلال صدقة", "int_work_rights": "انوِ بعملك أن تفي بحقوق الناس عليك",
    "int_work_strength": "انوِ أن تبدأ اليوم بما ينفعك", "int_work_ease": "انوِ في عملك التيسير على الناس",
    "int_work_colleagues": "انوِ أن تحب لزملائك ما تحب لنفسك", "int_work_knowledge": "انوِ أن تتعلم في عملك ما ينفعك",
    "int_work_effort_reward": "انوِ أن تحتسب تعبك في عملك عند الله", "int_work_lasting": "انوِ أن يكون لك من عملك علمٌ يُنتفع به",
    "int_work_balance": "انوِ أن تعطي مع عملك حق ربك ونفسك وأهلك",
}

# By the fixed number of the line, for the third row: before the prayer, in it, after it, and the thing to do today or tonight.
THIRD_ROW = {
    293: "أحب الأعمال إلى الله: الصلاة على وقتها", 298: "لا تفوّت صلاة العصر", 300: "رتب مواعيد يومك حول الصلوات لا العكس",
    326: "إذا شرد ذهنك في الصلاة فلا تحزن", 330: "صلِّ في مكان هادئ بعيد عن الشاشات", 333: "الصلاة راحة لا عبء", 334: "الخشوع يجعل الصلاة خفيفة",
    339: "توضأ اليوم بهدوء دون عجلة", 342: "امشِ إلى الصلاة بسكينة", 343: "انتظار الصلاة صلاة", 344: "وجهك إلى الكعبة، وقلبك إلى رب الكعبة",
    345: "قبل أن تكبّر: لمن تصلي؟ اجعلها لله وحده", 346: "قل تكبيرة الإحرام القادمة ببطء", 349: "الفاتحة حوار بينك وبين ربك",
    356: "الركوع: تعظيم الرب", 357: "لا تستعجل في الرفع من الركوع", 360: "اجتهد في الدعاء وأنت ساجد",
    361: "لا تجعل الجلسة بين السجدتين لحظة عابرة",
    331: "أزل ما يشغلك قبل أن تصلي", 341: "صلِّ ركعتين بعد وضوئك القادم", 368: "اقترب موعد الوقوف بين يدي الله", 369: "اترك ما يشغل قلبك قبل أن تكبّر",
    370: "توضأ واستحضر أنك تتطهر للقاء ربك", 371: "الصلاة ليست حركات فقط", 372: "حاول أن تدخل صلاتك دون استعجال", 373: "استحضر معاني الفاتحة قبل أن تقرأها",
    374: "من سنن التهيؤ للصلاة السواك", 375: "البس للصلاة ثوبًا نظيفًا حسنًا", 376: "اجعل هاتفك بعيدًا", 377: "بادر إلى الصلاة قبل إقامتها",
    379: "أحسن الوضوء والخشوع والركوع", 390: "ركعتا الفجر خير من الدنيا وما فيها", 392: "خفّف سنة الفجر", 393: "كان النبي ﷺ لا يدع أربعًا قبل الظهر",
    # after it
    266: "«سبحان الله وبحمده» مئة مرة", 270: "«سبحان الله وبحمده» مئة مرة", 290: "لا تقم من مصلاك حتى تتم المائة", 303: "الملائكة تدعو لك ما دمت في مصلاك",
    365: "عامل أول شخص تلقاه بلطف وهدوء", 366: "استغفر ثلاثًا وقل الذكر بتأنٍ", 388: "حافظ اليوم على راتبة واحدة كنت تتركها", 394: "صلِّ النافلة في بيتك",
    396: "الجلوس بعد الفجر حتى تطلع الشمس",
    # today and tonight
    403: "انوِ بركعتي الضحى شكر الله", 273: "صلِّ الليلة ركعتين قبل الوتر", 276: "ادعُ الليلة قبل نومك وعند استيقاظك", 278: "ابدأ بالقليل الدائم",
    279: "ابدأ قيامك الليلة بركعتين قصيرتين", 284: "ادعُ الليلة بدعاء يجمع الخوف والرجاء", 285: "لا تخبر أحدًا بقيامك", 286: "أيقظ أهلك للصلاة",
    337: "صلِّ وأنت تعقل ما تقول", 404: "اجعل آخر صلاتك بالليل وترًا", 408: "وصية: الوتر قبل النوم",
    381: "«باسمك اللهم أموت وأحيا»", 383: "النفث بالمعوذات ثلاثًا", 384: "آية الكرسي عند النوم", 385: "آخر آيتين من سورة البقرة",
    386: "التسبيح والتحميد والتكبير عند النوم",
}

# The first clause of the meaning fits the row, but it does not say enough by itself.
NAME_NOT_ENOUGH = {
    "name_tawwab": "«أولًا» تنتظر بقيتها.",
    "name_asma_092": "معنى القابض يُفهم مع الباسط، كما في نصه.",
}
# id -> the name's line about the prayer, short
NAME_PRAYER = {
    "name_rahim": "بين السجدتين قل: رب اغفر لي وارحمني", "name_aziz": "حين تركع للعزيز فأنت في أعز مقام", "name_ghaffar": "استغفر بعد صلاتك ثلاثًا بقلب حاضر",
    "name_basir": "صلِّ هذه الصلاة كأنك ترى الله", "name_latif": "اسجد اليوم بما يهمّك", "name_wadud": "صلِّ هذه الصلاة تودّدًا إلى من يحبك",
    "name_nasir": "استعذ بالله في صلاتك", "name_asma_001": "حين تبدأ صلاتك، استحضر لمن تقوم", "name_asma_011": "صلاتك من برّ الله بك أن أذن لك بها",
    "name_asma_017": "احفظ صلاتك يحفظك الله بها", "name_asma_037": "ربك شهيد على صلاتك؛ فأتقنها له وحده", "name_asma_047": "أنت المحتاج إلى صلاتك، والله غني عنها",
    "name_asma_052": "ادعُ في سجودك بما تظنه بعيدًا؛ فربك قدير", "name_asma_062": "اعتمد في قيامك على المتين لا على نشاطك",
    "name_asma_077": "اسأل الواسع في صلاتك حاجتك كلها", "name_asma_080": "سلّم أمرك في سجودك لوليّك",
}
# id -> the name's line about the day, short
NAME_LIFE = {
    "name_quddus": "نزّه لسانك اليوم عن كلمة لا تليق", "name_salam": "ابدأ اليوم بالسلام على من تلقاه", "name_aziz": "لا تذل نفسك اليوم لأحد لأجل مصلحة",
    "name_ghafur": "سامح اليوم من أساء إليك", "name_wahhab": "أعطِ اليوم مما وهبك الله", "name_razzaq": "قبل عملك: الرزق بيد الرزاق",
    "name_fattah": "أمر متعسّر عليك؟ اسأل الفتاح", "name_basir": "تعبك الذي لا يراه أحد يراه البصير", "name_latif": "ما فاتك اليوم لعله لطف من الله بك",
    "name_karim": "أكرم اليوم أحدًا بلا مقابل", "name_hakim": "قدر صعب؟ الحكيم يضع كل شيء في موضعه", "name_qayyum": "لا تعتمد اليوم على نفسك وحدها",
    "name_nasir": "انصر اليوم مظلومًا بكلمة حق", "name_asma_002": "اختر عملًا صالحًا تخفيه", "name_asma_006": "قبل أول عمل اليوم، سمِّ الله واقصده",
    "name_asma_011": "برّ اليوم والديك أو من أحسن إليك", "name_asma_017": "خرجت من بيتك؟ استودع الله أهلك ومالك",
    "name_asma_037": "ظنّ بك أحد سوءًا؟ يكفيك أن الله شهيد", "name_asma_047": "لا تذلّ لصاحب مال؛ واسأل الغني من فضله",
    "name_asma_052": "تعذّر عليك أمر؟ هو على الله يسير", "name_asma_053": "شعرت بالوحدة اليوم؟ ربك قريب، فكلّمه",
    "name_asma_062": "تقلّبت بك الظروف؟ تمسّك بمن لا يتغيّر", "name_asma_064": "لا تطلب مجدك عند الناس", "name_asma_080": "حرت في أمرك؟ قل: اللهم تولَّ أمري",
    "name_asma_090": "ادعُ لمريض باسمه", "name_asma_098": "اذكر نعمة الهداية والعافية في دعائك",
}


def letters(text: str) -> int:
    return len(MARKS.sub("", text).strip())


def fits(text: str, label: str) -> bool:
    return letters(label + text) <= ROW


def bare(text: str) -> str:
    return text.strip().rstrip(".").strip()


def starts(text: str, short: str, clause: bool) -> bool:
    """The short text opens the text, and stops at a whole word, or at a whole clause."""
    text = bare(text)
    if text == short:
        return True
    rest = text[len(short):]
    return text.startswith(short) and (rest[0] in "؛،.:؟" if clause else rest[0] in "؛،.: ")


def in_step(step: str, short: str) -> bool:
    """Whole clauses of our own practical step."""
    at = bare(step).find(short)
    return at >= 0 and (at == 0 or bare(step)[:at].rstrip()[-1] in "؛،.:") and starts(bare(step)[at:], short, True)


def name_short(name: str, meaning: str) -> str:
    """The name with as many whole clauses of its meaning as one row holds."""
    best = ""
    for m in re.finditer("[؛،.]|$", meaning):
        text = f"{name}، {meaning[:m.start()].strip()}"
        if meaning[:m.start()].strip() and fits(text, LABEL["name"]):
            best = text
    return best


def short_of(rec: dict, line: dict) -> str:
    """The short text of the line, checked; empty when it has none."""
    if line["type"] == "name":
        return "" if rec["id"] in NAME_NOT_ENOUGH or not line["on"] else name_short(rec["name"], line["name"]["meaning"])
    short = SHORT.get(rec["id"]) if line["type"] == "niyyah" else THIRD_ROW.get(line["no"])
    if not short:
        return ""
    title, step = rec["title"].strip(), rec.get("practical_action", "")
    own = rec["content_type"] in OWN and starts(line["text"], short, False)
    assert own or bare(line["text"]) == short or title == short or in_step(step, short), f"{rec['id']}: not from its own text: {short}"
    assert fits(short, LABEL.get(line["type"], THIRD)), f"{rec['id']}: {letters(short)} letters: {short}"
    assert not re.search("[﴿﴾…]|\\.\\.", short), rec["id"]
    return short


def advice_of(table: dict, rec: dict, text: str) -> str:
    short = table.get(rec["id"], "")
    assert not short or (starts(text, short, True) and fits(short, THIRD)), f"{rec['id']}: {letters(short)}: {short}"
    return short
