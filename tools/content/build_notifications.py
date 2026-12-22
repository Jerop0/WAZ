#!/usr/bin/env python3
"""Build content/ar/notification_pools.json, notification_templates.json and NOTIFICATION_EXAMPLES.md.

A template is an editorial combination: a title, a short collapsed line and up to four expanded lines,
with slots. A slot is filled from a pool (rotating, never repeating until the pool is used up), from a
fixed record (the editor's manual choice), or `linked` to another slot's record (e.g. the name of Allah
linked to the chosen intention), so combinations stay coherent instead of joining unrelated lines.

Slot values come from a record's own fields only: `short` = notification_short, `action` =
practical_action, `name_prayer` / `name_life` = the name's prayer or daily-life variant, `name_line` = the
name with its meaning, `verse` = a short ayah for the name, `quote_line` = the scholar's own words. A text
line whose slots are all empty is left out with its label. Everything is written pending and disabled.

Usage: python3 -I tools/content/build_notifications.py
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import name_verses as NV  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
CONTENT = ROOT / "content" / "ar"
NOT_RECORDS = {"rejected.json", "held_for_review.json", "notification_templates.json", "notification_pools.json",
               "import_package.json", "import_additions.json"}
PRAYER_AR = {"fajr": "الفجر", "dhuhr": "الظهر", "asr": "العصر", "maghrib": "المغرب", "isha": "العشاء"}


def load() -> dict[str, dict]:
    recs = {}
    for path in sorted(CONTENT.glob("*.json")):
        if path.name in NOT_RECORDS:
            continue
        for r in json.loads(path.read_text(encoding="utf-8")):
            recs[r["id"]] = r
    return recs


def enrich() -> None:
    """Adds the derived notification fields to the built records (idempotent)."""
    for path in sorted(CONTENT.glob("*.json")):
        if path.name in NOT_RECORDS:
            continue
        rows = json.loads(path.read_text(encoding="utf-8"))
        for r in rows:
            r["full_post"] = r["full_post"].replace("دعاء من صياغة المحتوى، وليس نصًا مأثورًا:", "دعاء مقترح:")
            if r["category"] == "allah_names":
                r["name_line"], r["verse"] = NV.name_line(r), NV.short_verse(r)
            if r.get("quote"):
                r["quote_line"] = NV.quote_line(r)
        path.write_text(json.dumps(rows, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")


def pool(id_, title, members, note="", cooldown=7):
    return {"id": id_, "title": title, "members": members, "rotation": "no_repeat_until_exhausted",
            "cooldown_days": cooldown, "note": note, "review_status": "pending", "enabled": False}


def build_pools(recs: dict[str, dict]) -> list[dict]:
    by_cat: dict[str, list[str]] = {}
    for r in recs.values():
        by_cat.setdefault(r["category"], []).append(r["id"])
    names = sorted(by_cat["allah_names"])
    own_event = {"int_night_near", "int_duha_shukr", "int_witr_sunnah", "int_rawatib_near"}
    prayer_int = [i for i in by_cat["prayer_intentions"]
                  if not recs[i].get("prayers") and i not in own_event]
    pools = [
        pool("pool_prayer_intentions", "نوايا الصلاة العامة", prayer_int),
        pool("pool_prayer_preparation", "التهيئة للصلاة", by_cat["prayer_preparation"]),
        pool("pool_prayer_meanings", "معاني الصلاة", by_cat["prayer_meanings"] + by_cat["prayer_khushu"]),
        pool("pool_prayer_benefits", "فضل الصلاة", [i for i in by_cat["prayer_benefits"] if not recs[i].get("prayers")]),
        pool("pool_names", "أسماء الله الحسنى", names, "يُستعمل منها متغيّر الصلاة أو متغيّر الحياة بحسب القالب"),
        pool("pool_after_prayer", "الأذكار بعد الصلاة", by_cat["prayer_adhkar"]),
        pool("pool_after_prayer_intentions", "نوايا ما بعد الصلاة", by_cat["after_prayer_intentions"]),
        pool("pool_dhikr_benefits", "فوائد الذكر من كلام أهل العلم", by_cat["dhikr_benefits"]),
        pool("pool_dhikr_after_prayer", "فوائد الذكر بعد الصلاة",
             [i for i in by_cat["dhikr_benefits"] if "after_prayer" in recs[i]["eligible_notification_events"]]
             + [i for i in by_cat["dhikr_benefits"] if "after_prayer" not in recs[i]["eligible_notification_events"]]),
        pool("pool_morning", "أذكار الصباح", by_cat["morning_adhkar"]),
        pool("pool_evening", "أذكار المساء", by_cat["evening_adhkar"]),
        pool("pool_sleep", "أذكار النوم", [i for i in by_cat["sleep_adhkar"] if "sleep" in recs[i]["eligible_notification_events"]]),
        pool("pool_duha", "الضحى", [i for i in by_cat["sunrise_duha"] if "duha" in recs[i]["eligible_notification_events"]]),
        pool("pool_night", "قيام الليل", [i for i in by_cat["night_prayer"] if "night" in recs[i]["eligible_notification_events"]]),
        pool("pool_last_third", "الثلث الأخير", [i for i in by_cat["night_prayer"] if "last_third" in recs[i]["eligible_notification_events"]]),
        pool("pool_witr", "الوتر", by_cat["witr"]),
        pool("pool_rawatib", "السنن الرواتب", by_cat["sunnah_prayers"]),
        pool("pool_work_intentions", "نوايا العمل", by_cat["work_intentions"]),
        pool("pool_daily_intentions", "نوايا العادات اليومية", by_cat["daily_intentions"]),
    ]
    for p in PRAYER_AR:
        pools.append(pool(f"pool_{p}_specific", f"محتوى خاص بصلاة {PRAYER_AR[p]}",
                          sorted(i for i, r in recs.items() if p in r.get("prayers", []) and r["category"] in
                                 ("prayer_intentions", "prayer_benefits", "sunnah_prayers"))))
    return pools


def tpl(id_, occasion, title, body, expanded, slots, prayers=None, weight=1, kind="rotating", note=""):
    return {"id": id_, "occasion": occasion, "prayers": prayers or [], "kind": kind, "title": title, "body": body,
            "expanded": expanded, "slots": slots, "weight": weight, "note": note, "review_status": "pending",
            "enabled": False}


def P(pool_id, field="short"):
    return {"pool": pool_id, "field": field}


def FX(record_id, field="short"):
    return {"fixed": record_id, "field": field}


def L(slot, via, field="short"):
    return {"linked": slot, "via": via, "field": field}


EDITORIAL = {  # the owner's examples, one fixed combination per prayer
    "fajr": ("int_prayer_fajr", "pp_002_leave_busy", "name_razzaq", "pm_009_takbir"),
    "dhuhr": ("int_prayer_near", "pp_004_not_movements", "name_hakim", "pm_017_ihdina"),
    "asr": ("int_prayer_asr", "pp_009_phone", "name_sami", "pm_023_sujud_dua"),
    "maghrib": ("int_prayer_shukr", "pp_005_no_rush", "name_shakur", "pm_019_ruku"),
    "isha": ("int_prayer_kaffara", "pp_003_wudu_calm", "name_ghafur", "pm_029_after_istighfar"),
}


NAME = "من أسماء الله: {name}"
VERSE = "آية لصلاتك: {verse}"
REFLECT = "آية للتدبر: {verse}"


def lines(*parts: str) -> str:
    return "\n".join(parts)


def any_name() -> dict:
    """A rotating name with its own ayah and its prayer line, always three parts of one record."""
    return {"name": P("pool_names", "name_line"), "verse": L("name", "self", "verse"),
            "in_prayer": L("name", "self", "name_prayer")}


def linked_name(slot: str) -> dict:
    return {"name": L(slot, "related_allah_names", "name_line"), "verse": L("name", "self", "verse")}


def fixed_name(record_id: str) -> dict:
    return {"name": FX(record_id, "name_line"), "verse": L("name", "self", "verse"),
            "in_prayer": L("name", "self", "name_prayer")}


def build_templates() -> list[dict]:
    t = []
    for p, ar in PRAYER_AR.items():
        intention, prep, name, meaning = EDITORIAL[p]
        title = f"حان وقت صلاة {ar}"
        t.append(tpl(f"tpl_{p}_editorial", "prayer_at", title, "{intention}",
                     lines("النيّة: {intention}", "تهيّأ للوقوف بين يدي الله: {preparation}", NAME, VERSE,
                           "وأنت تصلي: {in_prayer}", "معنى تستحضره: {meaning}"),
                     {"intention": FX(intention), "preparation": FX(prep), **fixed_name(name), "meaning": FX(meaning)},
                     [p], weight=3, kind="editorial",
                     note="تركيبة تحريرية ثابتة على نمط أمثلة المالك؛ لها الأولوية في أول ظهور"))
        t.append(tpl(f"tpl_{p}_rotating", "prayer_at", title, "{intention}",
                     lines("النيّة: {intention}", NAME, VERSE, "وأنت تصلي: {in_prayer}", "معنى تستحضره: {meaning}"),
                     {"intention": P("pool_prayer_intentions"), **any_name(), "meaning": P("pool_prayer_meanings")},
                     [p], weight=2))
        if p in ("dhuhr", "maghrib"):
            continue  # one record each: it would come back every other day
        t.append(tpl(f"tpl_{p}_specific", "prayer_at", title, "{special}",
                     lines("{special}", NAME, VERSE, "وأنت تصلي: {in_prayer}", "معنى تستحضره: {meaning}"),
                     {"special": P(f"pool_{p}_specific"), **any_name(), "meaning": P("pool_prayer_meanings")}, [p]))
    after = {"quote": P("pool_dhikr_after_prayer", "quote_line"), "name": P("pool_names", "name_line"),
             "verse": L("name", "self", "verse")}
    dhikr = {"quote": P("pool_dhikr_benefits", "quote_line")}
    t += [
        tpl("tpl_before_prayer", "prayer_before", "بعد {minutes_phrase} صلاة {prayer}",
            "تهيّأ للوقوف بين يدي الله. {intention}",
            lines("تهيّأ للوقوف بين يدي الله.", "النيّة: {intention}", NAME, VERSE, "وأنت تصلي: {in_prayer}",
                  "{quote}"),
            {"intention": P("pool_prayer_intentions"), **any_name(), "quote": P("pool_dhikr_benefits", "quote_line")},
            note="{prayer} و{minutes_phrase} يملؤهما التطبيق"),
        tpl("tpl_before_prayer_minutes", "prayer_before", "بعد {minutes_phrase} صلاة {prayer}",
            "تهيّأ للوقوف بين يدي الله. {preparation}",
            lines("تهيّأ للوقوف بين يدي الله.", "النيّة: {intention}", "قبل الصلاة: {preparation}", "{action}", NAME,
                  VERSE, "وأنت تصلي: {in_prayer}"),
            {"preparation": P("pool_prayer_preparation"), "action": L("preparation", "self", "action"),
             "intention": P("pool_prayer_intentions"), **any_name()}, weight=2),
        tpl("tpl_after_prayer", "prayer_after", "بعد صلاة {prayer}", "{intention}",
            lines("النيّة: {intention}", "{dhikr}", "{quote}", NAME, REFLECT),
            {"intention": P("pool_after_prayer_intentions"), "dhikr": P("pool_after_prayer"), **after}, weight=3),
        tpl("tpl_after_prayer_benefit", "prayer_after", "أذكار ما بعد صلاة {prayer}", "{dhikr}",
            lines("{dhikr}", "النيّة: {intention}", "{quote}", "{benefit}", NAME, REFLECT),
            {"dhikr": P("pool_after_prayer"), "intention": P("pool_after_prayer_intentions"),
             "benefit": P("pool_prayer_benefits"), **after}, weight=2),
        tpl("tpl_rawatib", "prayer_after", "السنة الراتبة بعد {prayer}", "{sunnah}",
            lines("{sunnah}", "النيّة: {intention}", "{quote}", NAME, REFLECT),
            {"sunnah": P("pool_rawatib"), "intention": FX("int_rawatib_near"), **after}, ["dhuhr", "maghrib", "isha"]),
        tpl("tpl_sunrise", "sunrise", "وقت الشروق", "{line}",
            lines("{line}", "{sitting}", "{quote}", NAME, REFLECT),
            {"line": FX("sd_001_sunrise_not_duha"), "sitting": FX("sd_002_after_fajr_sitting"), **dhikr,
             "name": P("pool_names", "name_line"), "verse": L("name", "self", "verse")}, kind="editorial"),
        tpl("tpl_duha", "duha", "حان وقت صلاة الضحى", "{duha}",
            lines("{duha}", "النيّة: {intention}", NAME, VERSE),
            {"duha": P("pool_duha"), "intention": FX("int_duha_shukr"), **linked_name("duha")}),
        tpl("tpl_night", "night", "وقت قيام الليل", "{night}",
            lines("{night}", "النيّة: {intention}", NAME, VERSE, "{action}"),
            {"night": P("pool_night"), "intention": FX("int_night_near"), **linked_name("night"),
             "action": L("night", "self", "action")}),
        tpl("tpl_last_third", "last_third", "الثلث الأخير من الليل", "{line}",
            lines("{line}", "النيّة: {intention}", NAME, VERSE, "وأنت تصلي: {in_prayer}"),
            {"line": FX("np_002_descent"), "intention": FX("int_night_near"), **fixed_name("name_mujib")},
            kind="editorial", weight=3),
        tpl("tpl_last_third_rotating", "last_third", "الثلث الأخير من الليل", "{line}",
            lines("{line}", "النيّة: {intention}", NAME, VERSE, "{action}"),
            {"line": P("pool_last_third"), "intention": FX("int_night_near"), **linked_name("line"),
             "action": L("line", "self", "action")}),
        tpl("tpl_witr", "witr", "صلاة الوتر", "{witr}",
            lines("{witr}", "النيّة: {intention}", NAME, VERSE, "{action}"),
            {"witr": P("pool_witr"), "intention": FX("int_witr_sunnah"), **linked_name("witr"),
             "action": L("witr", "self", "action")}),
        tpl("tpl_sleep", "sleep", "قبل النوم", "{dhikr}",
            lines("{dhikr}", "النيّة: {intention}", "{quote}", NAME, REFLECT),
            {"dhikr": P("pool_sleep"), "intention": FX("int_daily_sleep"), **dhikr, **linked_name("dhikr")}),
        tpl("tpl_wake", "wake", "صباح الخير بذكر الله", "{dhikr}", lines("{dhikr}", "{quote}", NAME, REFLECT),
            {"dhikr": FX("sl_003_wake"), **dhikr, "name": FX("name_hayy", "name_line"),
             "verse": L("name", "self", "verse")}, kind="editorial"),
        tpl("tpl_morning", "adhkar_morning", "أذكار الصباح", "{dhikr}",
            lines("{dhikr}", "{quote}", NAME, REFLECT),
            {"dhikr": P("pool_morning"), **dhikr, **linked_name("dhikr")}),
        tpl("tpl_evening", "adhkar_evening", "أذكار المساء", "{dhikr}",
            lines("{dhikr}", "{quote}", NAME, REFLECT),
            {"dhikr": P("pool_evening"), **dhikr, **linked_name("dhikr")}),
        tpl("tpl_work", "work", "جدد نيتك قبل العمل", "{intention}",
            lines("النيّة: {intention}", NAME, "{life}", REFLECT, "{action}"),
            {"intention": P("pool_work_intentions"), **linked_name("intention"),
             "life": L("name", "self", "name_life"), "action": L("intention", "self", "action")}, weight=2),
        tpl("tpl_work_editorial", "work", "اجعل عملك عبادة", "{intention}",
            lines("النيّة: {intention}", NAME, "{life}", REFLECT, "{action}"),
            {"intention": FX("int_work_halal"), "name": FX("name_razzaq", "name_line"),
             "verse": L("name", "self", "verse"), "life": L("name", "self", "name_life"),
             "action": FX("int_work_amanah", "action")}, kind="editorial"),
        tpl("tpl_study", "study", "قبل أن تذاكر", "{intention}",
            lines("النيّة: {intention}", NAME, "{life}", REFLECT),
            {"intention": FX("int_daily_study"), "name": FX("name_fattah", "name_line"),
             "verse": L("name", "self", "verse"), "life": L("name", "self", "name_life")}, kind="editorial"),
        tpl("tpl_daily", "daily", "حوّل عادتك إلى عبادة", "{intention}",
            lines("النيّة: {intention}", "{quote}", NAME, REFLECT, "{action}"),
            {"intention": P("pool_daily_intentions"), **dhikr, **linked_name("intention"),
             "action": L("intention", "self", "action")}),
    ]
    return t


def field_text(rec: dict, field: str) -> str:
    if field == "short":
        return rec["notification_short"]
    if field == "action":
        return rec.get("practical_action", "")
    if field in ("name_line", "verse", "quote_line"):
        return rec.get(field, "")
    if field in ("name_prayer", "name_life"):
        v = rec.get("variations") or [rec["notification_short"]] * 3
        return v[1] if field == "name_prayer" else v[2]
    return rec.get(field, "")


def render(t: dict, recs: dict, pools: dict, prayer: str = "fajr", minutes: str = "١٠ دقائق") -> dict:
    """Deterministic preview: the first member of each pool. The app's engine rotates."""
    chosen: dict[str, dict] = {}
    values: dict[str, str] = {}
    for slot, spec in t["slots"].items():
        if "fixed" in spec:
            rec = recs[spec["fixed"]]
        elif "pool" in spec:
            rec = recs[pools[spec["pool"]]["members"][0]]
        else:
            base = chosen[spec["linked"]]
            if spec["via"] == "self":
                rec = base
            else:
                linked = [i for i in base.get(spec["via"], []) if i in recs]
                rec = recs[linked[0]] if linked else None
        if rec is None:
            values[slot] = ""
            continue
        chosen[slot] = rec
        values[slot] = field_text(rec, spec["field"])
    values.update({"prayer": PRAYER_AR.get(prayer, ""), "minutes_phrase": minutes})

    def fill(text: str) -> str:
        out = []
        for line in text.split("\n"):
            slots = re.findall(r"\{([a-z_]+)\}", line)
            if not slots or any(values.get(s, "").strip() for s in slots):
                out.append(line.format(**values).strip())
        return "\n".join(x for x in out if x)

    return {"title": fill(t["title"]), "body": fill(t["body"]), "expanded": fill(t["expanded"]),
            "opens": [r["id"] for r in chosen.values()]}


def main() -> int:
    enrich()
    recs = load()
    pools = build_pools(recs)
    templates = build_templates()
    pool_map = {p["id"]: p for p in pools}
    for t in templates:  # every reference must exist before writing
        for spec in t["slots"].values():
            assert spec.get("fixed", "x") == "x" or spec["fixed"] in recs, spec
            assert spec.get("pool", "x") == "x" or spec["pool"] in pool_map, spec
    (CONTENT / "notification_pools.json").write_text(json.dumps(pools, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    (CONTENT / "notification_templates.json").write_text(json.dumps(templates, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    md = ["# أمثلة الإشعارات", "",
             "معاينة حتمية لكل قالب (أول عنصر من كل مجموعة). المحرك في التطبيق يدوّر العناصر ولا يكررها قبل استنفاد المجموعة.",
             "كل القوالب والمحتوى بحالة «قيد المراجعة» وغير مفعّلة.", ""]
    for t in templates:
        prayer = t["prayers"][0] if t["prayers"] else "dhuhr"
        r = render(t, recs, pool_map, prayer)
        md += [f"## {t['id']} — {t['occasion']}" + (f" ({PRAYER_AR[prayer]})" if t["prayers"] else ""), "",
                  f"**العنوان:** {r['title']}", "", f"**المختصر:** {r['body']}", "", "**الموسّع:**", "",
                  *[f"> {line}" for line in r["expanded"].split("\n")], "",
                  f"يفتح عند النقر: {', '.join(r['opens'])}", ""]
    (CONTENT / "NOTIFICATION_EXAMPLES.md").write_text("\n".join(md), encoding="utf-8")
    print(f"{len(pools)} pools, {len(templates)} templates")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
