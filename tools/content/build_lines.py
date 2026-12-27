#!/usr/bin/env python3
"""Give every record of content/ar its place in the notifications: a fixed number, a type, the moments and
prayers it fits, on or off, and for a quote who said it, where, about what, and what it is linked to.

The app and the dashboard build each notification from these fields only (3 to 5 sections, always in the same
order), so a line can never appear at another prayer or under a label it does not fit. The rules below were
decided line by line; nothing here writes an ayah, a hadith, a grade or a scholar's words. A line that looks
wrong is turned off with its reason and stays readable.

Run after build_notifications.py and before build_review_files.py:
    python3 -I tools/content/build_lines.py
Writes the "line" field of content/ar/*.json, content/ar/line_numbers.json and content/ar/LINES_REVIEW_AR.md.
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import quran_source as QS  # noqa: E402
import short_texts as ST  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
CONTENT = ROOT / "content" / "ar"
NOT_RECORDS = {"rejected.json", "held_for_review.json", "notification_templates.json", "notification_pools.json",
               "import_package.json", "import_additions.json", "line_numbers.json"}
MARKS = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")

# ---- texts the owner may write himself: intentions and plain advice -----------------------------------------
# These intentions were the wording of a hadith. They now say the intention; the hadith and its source stay in the post.
INTENTION_TEXT = {
    "int_daily_mercy": "انوِ أن ترحم من حولك اليوم رجاء رحمة الله.",
    "int_daily_quran_learning": "انوِ أن تتعلم من القرآن اليوم ولو آية، وأن تعلّمها غيرك.",
    "int_daily_smile": "انوِ ببشاشتك في وجوه الناس إدخال السرور عليهم ابتغاء الأجر.",
    "int_daily_time": "انوِ أن تستعمل صحتك ووقت فراغك فيما ينفعك عند الله.",
    "int_daily_waking": "انوِ مع استيقاظك أن يكون يومك شكرًا لله الذي أحياك.",
    "int_daily_ties": "صِل رحمك بنية طاعة الله، وابدأ بمن انقطع عنك.",
    "int_daily_skill": "تعلّم مهارة تنفعك بنية الاستعانة بها على الخير.",
    "int_daily_spending": "انوِ بما تنفقه على أهلك الصدقة، واحتسب أجره عند الله.",
    "int_work_strength": "انوِ أن تبدأ اليوم بما ينفعك، مستعينًا بالله.",
    "int_work_effort_reward": "انوِ أن تحتسب تعبك في عملك عند الله؛ فلا يضيع عنده.",
    "int_work_balance": "انوِ أن تعطي مع عملك حق ربك ونفسك وأهلك.",
    "int_prayer_ihsan": "انوِ أن تصلي صلاة من يعلم أن الله يراه.",
}
# No fixed minutes inside a line: the reminder before the prayer comes at the time each user chose.
ACTION_TEXT = {"pp_001_stand_before": "قبل الأذان، احفظ عملك وأغلق ما يشغلك."}

# ---- when each line fits ------------------------------------------------------------------------------------
# id or category -> (type, moments, prayers or None to keep the record's own, label of a "moment" line)
CATEGORY = {
    "prayer_intentions": ("niyyah", ["before", "at"], None, ""),
    "after_prayer_intentions": ("niyyah", ["after"], None, ""),
    "work_intentions": ("niyyah", ["morning"], None, ""),
    "daily_intentions": ("niyyah", ["morning"], None, ""),
    "prayer_benefits": ("faidah", ["before", "at"], None, ""),
    "prayer_meanings": ("faidah", ["before", "at"], None, ""),
    "prayer_khushu": ("faidah", ["before", "at"], None, ""),
    "prayer_preparation": ("moment", ["before", "at"], None, "prepare"),
    "prayer_adhkar": ("dhikr", ["after"], None, ""),
    "morning_adhkar": ("dhikr", ["after", "morning"], ["fajr"], ""),
    "evening_adhkar": ("dhikr", ["after"], ["asr", "maghrib"], ""),
    "sleep_adhkar": ("dhikr", ["evening"], None, ""),
    "sunnah_prayers": ("moment", ["after"], None, "sunnah"),
    "sunrise_duha": ("moment", ["morning"], None, "today"),
    "night_prayer": ("moment", ["evening"], None, "tonight"),
    "witr": ("moment", ["evening"], None, "tonight"),
    "allah_names": ("name", ["before", "at", "after", "morning", "evening"], [], ""),  # a name suits every prayer
    "dhikr_benefits": ("qawl", ["after", "morning", "evening"], None, ""),
    "allah_names_posts": ("", [], None, ""),  # full posts, never a line: they open as related posts of their name
}
ITEM = {
    # Intentions of their own prayer or hour.
    "int_prayer_isha_fajr": ("niyyah", ["before", "at"], ["isha"], ""),
    "int_night_near": ("niyyah", ["evening"], None, ""),
    "int_witr_sunnah": ("niyyah", ["evening"], None, ""),
    "int_duha_shukr": ("niyyah", ["morning"], None, ""),
    "int_rawatib_near": ("niyyah", ["before", "at"], ["fajr", "dhuhr"], ""),
    "int_daily_sleep": ("niyyah", ["evening"], None, ""),
    "int_daily_rest": ("niyyah", ["morning", "evening"], None, ""),
    "int_daily_parents": ("niyyah", ["morning", "evening"], None, ""),
    "int_daily_ties": ("niyyah", ["morning", "evening"], None, ""),
    "int_daily_children": ("niyyah", ["morning", "evening"], None, ""),
    "int_daily_family_needs": ("niyyah", ["morning", "evening"], None, ""),
    "int_daily_tongue": ("niyyah", ["morning", "evening"], None, ""),
    # Its short line speaks of Isha only, so it does not come at Fajr.
    "pb_010_isha_fajr_jamaah": ("faidah", ["before", "at"], ["isha"], ""),
    # It speaks of the Quran of Fajr.
    "pb_011_times": ("faidah", ["before", "at"], ["fajr"], ""),
    # The seat of prayer after the salam: beside the dhikr that follows the prayer.
    "pb_014_angels_pray": ("dhikr", ["after"], None, ""),
    "pm_029_after_istighfar": ("dhikr", ["after"], None, ""),
    "pm_028_taslim": ("moment", ["after"], None, "after"),
    # Wudu and the way to the prayer belong before it, not at its time.
    "pm_002_wudu_inner": ("faidah", ["before"], None, ""),
    "pm_003_wudu_after": ("faidah", ["before"], None, ""),
    # Voluntary prayer: not shortly before Dhuhr, and not after Asr until the sun has set.
    "pm_004_two_rakahs": ("moment", ["before"], ["fajr", "isha"], "prepare"),
    "pk_006_distractions": ("moment", ["before"], None, "prepare"),
    "pk_013_drowsy": ("moment", ["evening"], None, "tonight"),
    # The Sunnah prayer of each time. Asr has none, and the one of Fajr is before it.
    "sp_001_twelve": ("moment", ["after"], ["dhuhr", "maghrib", "isha"], "sunnah"),
    "sp_002_ten": ("moment", ["after"], ["dhuhr", "maghrib", "isha"], "sunnah"),
    "sp_003_fajr_world": ("moment", ["before", "at"], ["fajr"], "sunnah"),
    "sp_004_fajr_recitation": ("moment", ["before", "at"], ["fajr"], "sunnah"),
    "sp_005_light": ("moment", ["before", "at"], ["fajr"], "sunnah"),
    "sp_006_dhuhr_four": ("moment", ["before", "at"], ["dhuhr"], "sunnah"),
    "sp_007_home": ("moment", ["after"], ["maghrib", "isha"], "sunnah"),
    "sd_002_after_fajr_sitting": ("moment", ["after"], ["fajr"], "after"),
    "sl_003_wake": ("dhikr", ["morning"], None, ""),
    "am_tahlil_100": ("dhikr", ["after", "morning"], ["fajr"], ""),
    "am_subhan_100": ("dhikr", ["after", "morning"], ["fajr"], ""),
}
# Quotes of the dhikr after the prayer only.
QUOTE_AFTER_ONLY = {"db_z_kursi"}
# Quotes about the prayer as remembrance: they also fit beside these intentions and benefits.
QUOTE_LINKS = {"db_ankabut": ["int_prayer_dhikr", "pk_012_dhikr"], "db_iqama": ["dhikr", "int_prayer_dhikr", "pk_012_dhikr"]}
QUOTE_ABOUT = {"db_ankabut": "الصلاة وذكر الله فيها", "db_z_kursi": "آية الكرسي بعد الصلاة", "db_m_tawatu": "مراتب الذكر"}

# ---- turned off, with the reason the owner reads ------------------------------------------------------------
WEBSITE = "مصدره الوحيد موقع على الإنترنت، فلا يُعرض في التطبيق."
CUT = "نص الذكر فيه مقطوع بنقاط، ولا يتسع الإشعار لنصه الكامل. النص الكامل باقٍ في صفحة الأذكار."
UNCLEAR = "كلام مقتطع لا يتضح وحده عن ماذا يتكلم."
NO_PAGE = "رقم الصفحة غير مسجل، ولا يُعرض قول عالم دون كتابه وصفحته."
OFF = {
    "np_003_how_computed": WEBSITE, "sd_003_duha_window": WEBSITE, "sd_009_ishraq": WEBSITE,
    "am_sayyid_istighfar": CUT, "ae_sayyid_istighfar": CUT, "am_tahlil_100": CUT, "pa_002_la_mani": CUT, "sl_001_aslamtu": CUT,
    "sp_002_ten": "يجمع سنن الصلوات كلها في سطر واحد، فلا يناسب صلاة بعينها.",
    "sd_001_sunrise_not_duha": "يصف لحظة الشروق نفسها، ولم يعد للشروق إشعار مستقل.",
    "np_002_descent": "يقول «الآن الثلث الأخير»، ولم يعد لهذا الوقت إشعار مستقل.",
    "db_yadhkuruk": UNCLEAR, "db_ghadwa": UNCLEAR, "db_majlis": UNCLEAR, "db_janna": UNCLEAR, "db_sujud_it": UNCLEAR,
    "db_mahbus": UNCLEAR, "db_shajara": UNCLEAR, "db_iwad": UNCLEAR, "db_thawab_ajil": UNCLEAR, "db_nisyan": UNCLEAR,
    "db_m_khatima": UNCLEAR, "db_bab": UNCLEAR,
    "db_nawawi_qalb": NO_PAGE, "db_nawawi_hudur": NO_PAGE, "db_rajab_aqib": NO_PAGE,
    "pb_013_companion": "نص الحديث في منشوره يبدأ بجزء من السند. يحتاج نقله من جديد من صحيح مسلم.",
    "name_asma_085": "لا توجد آية مرتبطة بهذا الاسم، والاسم وآيته لا يفترقان في الإشعار.",
    "name_asma_094": "آيته تتكلم عن وقت الموت، لا عن معنى الاسم. تحتاج اختيار آية أخرى.",
    "name_asma_095": "آيته تتكلم عن وقت الموت، لا عن معنى الاسم. تحتاج اختيار آية أخرى.",
}
# The copied hadith stopped in the middle («من لا يَرحم» without its answer): the post no longer quotes it.
CUT_QUOTE = {"int_daily_mercy": "«مَنْ لاَ يَرْحَمُ»"}
WEBSITE_ONLY = {i for i, why in OFF.items() if why is WEBSITE}

# ---- the names ----------------------------------------------------------------------------------------------
# The two lines of a name were written as "in your prayer" and "in your day", but for many names the same daily
# advice sat in both. Only a line about the prayer itself may come under «وأنت تصلي».
# id -> (moments, label) of the line that speaks of the prayer
PRAYER_LINE = {
    "name_salam": (["after"], "after"), "name_ghaffar": (["after"], "after"), "name_hayy": (["after"], "after"),
    "name_karim": (["before", "at"], "prepare"), "name_fattah": (["before"], "prepare"),
    "name_razzaq": (["before", "at"], "prepare"), "name_asma_006": (["at"], "prepare"),
    "name_asma_079": (["before", "at"], "prepare"), "name_asma_099": (["evening"], "tonight"),
}
# Written for both, and about the prayer: kept as the prayer line only.
SAME_BUT_PRAYER = {"name_asma_001", "name_asma_005", "name_asma_066", "name_asma_086", "name_asma_088", "name_asma_099"}
# Different texts, but the "prayer" one is daily advice, or speaks of another prayer than the one at hand.
# (and the du'a of الغفور is cut in the middle: it stays in the post, whole).
NOT_PRAYER = {"name_ghafur", "name_alim", "name_halim", "name_hakim", "name_shakur"}
# The evening closes the day, so this one fits there.
EVENING_LIFE = {"name_asma_007"}


# ---- the words around a hadith -------------------------------------------------------------------------------
# The posts introduced every narration with «قال رسول الله ﷺ». Many of these texts are a companion describing what
# the Prophet ﷺ did, or speaking himself, so those are introduced as the companion's hadith. The quoted text is
# never touched. Matched by how the quoted text starts, without marks.
FRAME = re.compile("عن ([^«»\\n]{2,40}?) رضي الله عنه، قال رسول الله ﷺ: «([^»]*)»")
NOT_HIS_WORDS = ("إذا أراد أن ينام قال", "أنام أول الليل", "أوصاني خليلي", "أى العمل أحب إلى الله قال", "إن لربك عليك حقا",
                 "ثلاث ساعات كان رسول الله", "حفظت من النبي", "سلمة، حدثني", "فصلى ثماني", "قرأ في ركعتى", "كان ",
                 "لم يكن النبي", "ما كان يزيد", "يخفف الركعتين")
QUDSI = ("إن رحمتي غلبت غضبي", "وما تقرب إلى عبدي")
WOMEN = ("عائشة", "أم ", "جويرية", "أسماء", "حفصة", "ميمونة")
BOTH = ("عبد الله بن عمر", "عبد الله بن عباس", "عبد الله بن عمرو", "عبد الله بن الزبير", "جابر بن عبد الله", "أبي حميد أو أبي أسيد",
        "أبي سعيد الخدري وأبي هريرة")


def reframe(match: re.Match) -> str:
    who, words = match[1], match[2]
    plain = re.sub(r"\s+", " ", MARKS.sub("", words)).strip()
    pleased = "عنها" if who.startswith(WOMEN) else "عنهما" if who in BOTH else "عنه"
    if plain.startswith(NOT_HIS_WORDS):
        return f"في حديث {who} رضي الله {pleased}: «{words}»"
    by = "قال رسول الله ﷺ فيما يرويه عن ربه عز وجل" if plain.startswith(QUDSI) else "قال رسول الله ﷺ"
    return f"عن {who} رضي الله {pleased}، {by}: «{words}»"


def clean_post(rec: dict) -> str:
    """The full post without a paragraph taken from a website, when the post has a book as its source too."""
    parts = FRAME.sub(reframe, rec["full_post"]).split("\n\n")
    if rec["id"] not in WEBSITE_ONLY:
        sites = [s["site"] for s in rec["sources"] if s["type"] == "fatwa"]
        parts = [p for p in parts if not any(site in p for site in sites)]
    if rec["id"] in CUT_QUOTE:
        parts = [p for p in parts if CUT_QUOTE[rec["id"]] not in p]
    return "\n\n".join(parts)


def fold(text: str) -> str:
    """Letters only, for comparing a name with its ayah: no marks, one alif, one ya."""
    text = text.replace("\u0670", "ا").replace("ٱ", "ا")
    text = MARKS.sub("", text)
    text = re.sub("[أإآء]", "ا", text).replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("وو", "و").replace("ئ", "ي")
    return re.sub(r"\s+", " ", text)


def skeleton(text: str) -> str:
    """Without alifs: the Uthmani script writes many of them above the line or not at all."""
    return fold(text).replace("ا", "")


def ayah_has_name(name: str, verse: str) -> bool:
    core = skeleton(re.sub("^(ال|الإ|الأ)", "", name))
    if name == "الله":
        core = skeleton("لله")
    body = skeleton(verse.split("﴾")[0])
    return any(core in w for w in body.split())


def load() -> dict[Path, list[dict]]:
    return {p: json.loads(p.read_text(encoding="utf-8")) for p in sorted(CONTENT.glob("*.json")) if p.name not in NOT_RECORDS}


def numbers(ids: list[str]) -> dict[str, int]:
    """Fixed for ever: a new record takes the next number, and no number is used twice."""
    path = CONTENT / "line_numbers.json"
    known = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for i in ids:
        if i not in known:
            known[i] = max(known.values(), default=0) + 1
    path.write_text(json.dumps(known, ensure_ascii=False, indent=0) + "\n", encoding="utf-8")
    return known


def quote_of(rec: dict) -> dict:
    src = next(s for s in rec["sources"] if s["type"] == "scholarly")
    about = QUOTE_ABOUT.get(rec["id"], "الذكر")
    links = QUOTE_LINKS.get(rec["id"], ["dhikr"])
    return {"by": rec["quote_by"], "book": src.get("book", ""), "page": str(src.get("page") or ""), "about": about, "links": links}


def quote_text(rec: dict, q: dict) -> str:
    by = {"ابن تيمية": "شيخ الإسلام ابن تيمية"}.get(q["by"], q["by"])
    words = rec["quote"].replace(" ﷿", " عز وجل")
    listed = re.match("أنه? |أن ", words) and q["by"] == "ابن القيم" and q["about"] == "الذكر"
    return f"قال {by} {'في فوائد الذكر' if listed else 'عن ' + q['about']}: «{words}»"


def line_of(rec: dict, no: int) -> dict:
    kind, moments, prayers, label = ITEM.get(rec["id"], CATEGORY[rec["category"]])
    prayers = rec.get("prayers", []) if prayers is None else prayers
    line = {"no": no, "type": kind, "on": kind != "" and rec["id"] not in OFF, "moments": moments, "prayers": prayers}
    if label:
        line["label"] = label
    if rec["id"] in OFF:
        line["why"] = OFF[rec["id"]]
    if kind == "name":
        line["name"] = name_of(rec)
        line["text"] = rec["name_line"]
    elif kind == "qawl":
        q = quote_of(rec)
        line["quote"] = q
        line["text"] = quote_text(rec, q)
        if rec["id"] in QUOTE_AFTER_ONLY:
            line["moments"] = ["after"]
        if "dhikr" not in q["links"]:
            line["moments"] = ["before", "at"]
        elif len(q["links"]) > 1:
            line["moments"] = ["before", "at", "after", "morning", "evening"]
    else:
        line["text"] = rec["notification_short"]
    # A quote has no short text: a scholar's words are shown whole or not at all.
    short = ST.short_of(rec, line) if kind not in ("", "qawl") else ""
    if short:
        line["short"] = short
    return line


def name_of(rec: dict) -> dict:
    i = rec["id"]
    prayer, life = rec["variations"][1].strip(), rec["variations"][2].strip()
    same = prayer == life
    about_prayer = (i in SAME_BUT_PRAYER) if same else (i not in NOT_PRAYER)
    out = {"meaning": rec["name_line"].split(" — ", 1)[1], "ayah": rec.get("verse") or "", "life": "", "prayer": ""}
    if about_prayer:
        moments, label = PRAYER_LINE.get(i, (["at"], "praying"))
        out.update(prayer=prayer, prayerMoments=moments, prayerLabel=label)
    if not (same and about_prayer):
        out["life"] = life
        # «اليوم»: in the morning, or after a prayer while the day is still on (the app leaves out Maghrib and Isha).
        out["lifeMoments"] = ["evening"] if i in EVENING_LIFE else ["after", "morning"]
    for key, table in (("prayer", ST.NAME_PRAYER), ("life", ST.NAME_LIFE)):
        short = ST.advice_of(table, rec, out[key])
        if short:
            out[key + "Short"] = short
    return out


def review(recs: list[dict]) -> str:
    out = ["# سطور تحتاج نظر المالك أو المراجع", "",
           "يُبنى هذا الملف من tools/content/build_lines.py. لم يتغير فيه نص آية ولا حديث ولا درجة ولا كلام عالم.", "",
           "## سطور موقوفة وأسبابها", ""]
    for r in recs:
        if r["line"].get("why"):
            out.append(f"- سطر {r['line']['no']} — {r['title']}: {r['line']['why']}")
    out += ["", "## منشورات نقص فيها نص الحديث", "",
            *[f"- سطر {r['line']['no']} — {r['title']}: النص المنقول كان مبتورًا، فحُذف من المنشور وبقي رقم الحديث. يحتاج نقله كاملًا."
              for r in recs if r["id"] in CUT_QUOTE]]
    out += ["", "## أسماء لا ترد بلفظها في الآية المرتبطة بها", "",
            "قد تتكلم الآية عن معنى الاسم، لكن اختيارها يحتاج مراجعة من أهل العلم.", ""]
    for r in recs:
        if r["line"]["type"] == "name" and not ayah_has_name(r["name"], r["line"]["name"]["ayah"]):
            out.append(f"- سطر {r['line']['no']} — {r['name']}: {r['line']['name']['ayah'] or 'لا توجد آية'}")
    out += ["", "## أذكار يعرض الإشعار جزءًا منها", "", "النص الكامل يظهر في «عرض المنشور».", ""]
    for r in recs:
        full = fold(r.get("arabic_text") or "")
        if r["line"]["type"] == "dhikr" and r["line"]["on"] and len(full) > len(fold(r["line"]["text"])) + 25:
            out.append(f"- سطر {r['line']['no']} — {r['line']['text']}")
    names = {"niyyah": "نوايا", "name": "أسماء الله الحسنى", "faidah": "فوائد", "dhikr": "أذكار", "moment": "سطور الوقت"}
    without = [r for r in recs if r["line"]["on"] and r["line"]["type"] in names and not r["line"].get("short")]
    out += ["", f"## سطور بلا نص مختصر ({len(without)})", "",
            "تظهر في الشكل «كامل» فقط. لا يُختصر حديث ولا آية ولا كلام عالم. لتظهر في «مختصر» يُكتب لها نص مختصر كامل المعنى من اللوحة.", ""]
    for kind, title in names.items():
        rows = [r for r in without if r["line"]["type"] == kind]
        out += [f"### {title} ({len(rows)})", ""] + [f"- سطر {r['line']['no']} — {r['line']['text']}" for r in rows] + [""]
    return "\n".join(out).rstrip("\n") + "\n"


def main() -> int:
    files = load()
    recs = [r for rows in files.values() for r in rows]
    ids = {r["id"] for r in recs}
    for group in (INTENTION_TEXT, ACTION_TEXT, ITEM, OFF, PRAYER_LINE, QUOTE_LINKS, ST.SHORT, ST.NAME_NOT_ENOUGH, ST.NAME_PRAYER, ST.NAME_LIFE):
        assert set(group) <= ids, set(group) - ids
    no = numbers([r["id"] for r in recs])
    for r in recs:
        if r["id"] in INTENTION_TEXT:
            r["notification_short"] = r["notification_expanded"] = INTENTION_TEXT[r["id"]]
        if r["id"] in ACTION_TEXT:
            r["practical_action"] = ACTION_TEXT[r["id"]]
        r["full_post"] = clean_post(r)
        r["line"] = line_of(r, no[r["id"]])
    for path, rows in files.items():
        path.write_text(json.dumps(rows, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    recs.sort(key=lambda r: r["line"]["no"])
    (CONTENT / "LINES_REVIEW_AR.md").write_text(review(recs), encoding="utf-8")
    on = [r for r in recs if r["line"]["on"]]
    print(f"{len(recs)} records, {len(on)} lines on, {sum(1 for r in recs if r['line'].get('why'))} turned off")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
