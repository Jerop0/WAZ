#!/usr/bin/env python3
"""Build content/ar/notification_pools.json, notification_templates.json and NOTIFICATION_EXAMPLES.md.

A template is an editorial combination: a title, a short collapsed line and up to four expanded lines,
with slots. A slot is filled from a pool (rotating, never repeating until the pool is used up), from a
fixed record (the editor's manual choice), or `linked` to another slot's record (e.g. the name of Allah
linked to the chosen intention), so combinations stay coherent instead of joining unrelated lines.

Slot values come from a record's own fields only: `short` = notification_short, `action` =
practical_action, `name_prayer` / `name_life` = the name's prayer or daily-life variant. Templates never
contain sources, grades or links. Everything is written pending and disabled.

Usage: python3 -I tools/content/build_notifications.py
"""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CONTENT = ROOT / "content" / "ar"
PRAYER_AR = {"fajr": "الفجر", "dhuhr": "الظهر", "asr": "العصر", "maghrib": "المغرب", "isha": "العشاء"}


def load() -> dict[str, dict]:
    recs = {}
    for path in sorted(CONTENT.glob("*.json")):
        if path.name in {"rejected.json", "held_for_review.json", "notification_templates.json",
                         "notification_pools.json", "import_package.json"}:
            continue
        for r in json.loads(path.read_text(encoding="utf-8")):
            recs[r["id"]] = r
    return recs


def pool(id_, title, members, note=""):
    return {"id": id_, "title": title, "members": members, "rotation": "no_repeat_until_exhausted",
            "cooldown_days": 3, "note": note, "review_status": "pending", "enabled": False}


def build_pools(recs: dict[str, dict]) -> list[dict]:
    by_cat: dict[str, list[str]] = {}
    for r in recs.values():
        by_cat.setdefault(r["category"], []).append(r["id"])
    names = sorted(by_cat["allah_names"])
    prayer_int = [i for i in by_cat["prayer_intentions"] if not recs[i].get("prayers")]
    pools = [
        pool("pool_prayer_intentions", "نوايا الصلاة العامة", prayer_int),
        pool("pool_prayer_preparation", "التهيئة للصلاة", by_cat["prayer_preparation"]),
        pool("pool_prayer_meanings", "معاني الصلاة", by_cat["prayer_meanings"] + by_cat["prayer_khushu"]),
        pool("pool_prayer_benefits", "فضل الصلاة", [i for i in by_cat["prayer_benefits"] if not recs[i].get("prayers")]),
        pool("pool_names", "أسماء الله الحسنى", names, "يُستعمل منها متغيّر الصلاة أو متغيّر الحياة بحسب القالب"),
        pool("pool_after_prayer", "الأذكار بعد الصلاة", by_cat["prayer_adhkar"]),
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
    "maghrib": ("int_prayer_shukr", "pp_013_rest_heart", "name_shakur", "pm_023_sujud_dua"),
    "isha": ("int_prayer_kaffara", "pp_003_wudu_calm", "name_ghafur", "pm_029_after_istighfar"),
}


def build_templates() -> list[dict]:
    t = []
    for p, ar in PRAYER_AR.items():
        intention, prep, name, meaning = EDITORIAL[p]
        t.append(tpl(f"tpl_{p}_editorial", "prayer_at", f"حان وقت صلاة {ar}", "{intention}",
                     "{intention}\n{preparation}\n{name}\n{meaning}",
                     {"intention": FX(intention), "preparation": FX(prep), "name": FX(name, "short" if p == "isha" else "name_prayer"),
                      "meaning": FX(meaning)}, [p], weight=3, kind="editorial",
                     note="تركيبة تحريرية ثابتة على نمط أمثلة المالك؛ لها الأولوية في أول ظهور"))
        t.append(tpl(f"tpl_{p}_rotating", "prayer_at", f"حان وقت صلاة {ar}", "{intention}",
                     "{intention}\n{name}\n{meaning}",
                     {"intention": P("pool_prayer_intentions"), "name": L("intention", "related_allah_names", "name_prayer"),
                      "meaning": P("pool_prayer_meanings")}, [p], weight=2,
                     note="الاسم مرتبط بالنية المختارة، والمعنى من مجموعة معاني الصلاة"))
        t.append(tpl(f"tpl_{p}_specific", "prayer_at", f"حان وقت صلاة {ar}", "{special}",
                     "{special}\n{name}", {"special": P(f"pool_{p}_specific"),
                                           "name": L("special", "related_allah_names", "name_prayer")}, [p]))
    t += [
        tpl("tpl_before_prayer", "prayer_before", "تهيأ لصلاة {prayer}", "{preparation}",
            "{preparation}\n{meaning}", {"preparation": P("pool_prayer_preparation"), "meaning": P("pool_prayer_meanings")},
            note="{prayer} و{minutes_phrase} يملؤهما التطبيق"),
        tpl("tpl_before_prayer_minutes", "prayer_before", "بعد {minutes_phrase} صلاة {prayer}", "{preparation}",
            "{preparation}\n{action}", {"preparation": P("pool_prayer_preparation"),
                                        "action": L("preparation", "self", "action")}),
        tpl("tpl_after_prayer", "prayer_after", "بعد صلاة {prayer}", "{dhikr}", "{dhikr}\n{benefit}",
            {"dhikr": P("pool_after_prayer"), "benefit": P("pool_prayer_benefits")}),
        tpl("tpl_rawatib", "prayer_after", "السنن الرواتب", "{sunnah}", "{sunnah}\n{action}",
            {"sunnah": P("pool_rawatib"), "action": L("sunnah", "self", "action")}),
        tpl("tpl_sunrise", "sunrise", "وقت الشروق", "{line}", "{line}\n{action}",
            {"line": FX("sd_001_sunrise_not_duha"), "action": FX("sd_002_after_fajr_sitting", "short")}, kind="editorial"),
        tpl("tpl_duha", "duha", "حان وقت صلاة الضحى", "{duha}", "{duha}\n{name}",
            {"duha": P("pool_duha"), "name": L("duha", "related_allah_names", "short")}),
        tpl("tpl_night", "night", "وقت قيام الليل", "{night}", "{night}\n{name}",
            {"night": P("pool_night"), "name": L("night", "related_allah_names", "short")}),
        tpl("tpl_last_third", "last_third", "الثلث الأخير من الليل", "{line}", "{line}\n{name}",
            {"line": FX("np_002_descent"), "name": FX("name_mujib", "name_prayer")}, kind="editorial", weight=3),
        tpl("tpl_last_third_rotating", "last_third", "الثلث الأخير من الليل", "{line}", "{line}\n{name}",
            {"line": P("pool_last_third"), "name": L("line", "related_allah_names", "short")}),
        tpl("tpl_witr", "witr", "صلاة الوتر", "{witr}", "{witr}\n{action}",
            {"witr": P("pool_witr"), "action": L("witr", "self", "action")}),
        tpl("tpl_sleep", "sleep", "قبل النوم", "{dhikr}", "{dhikr}\n{intention}",
            {"dhikr": P("pool_sleep"), "intention": FX("int_daily_sleep")}),
        tpl("tpl_wake", "wake", "صباح الخير بذكر الله", "{dhikr}", "{dhikr}\n{intention}",
            {"dhikr": FX("sl_003_wake"), "intention": FX("name_hayy", "short")}, kind="editorial"),
        tpl("tpl_morning", "adhkar_morning", "أذكار الصباح", "{dhikr}", "{dhikr}",
            {"dhikr": P("pool_morning")}),
        tpl("tpl_evening", "adhkar_evening", "أذكار المساء", "{dhikr}", "{dhikr}",
            {"dhikr": P("pool_evening")}),
        tpl("tpl_work", "work", "جدد نيتك قبل العمل", "{intention}", "{intention}\n{name}\n{action}",
            {"intention": P("pool_work_intentions"), "name": L("intention", "related_allah_names", "name_life"),
             "action": L("intention", "self", "action")}, weight=2,
            note="نية العمل + اسم من أسماء الله مرتبط بها + نصيحة عملية؛ تركيبة مختلفة كل يوم"),
        tpl("tpl_work_editorial", "work", "اجعل عملك عبادة", "{intention}", "{intention}\n{name}\n{action}",
            {"intention": FX("int_work_halal"), "name": FX("name_razzaq", "name_life"),
             "action": FX("int_work_amanah", "action")}, kind="editorial"),
        tpl("tpl_study", "study", "قبل أن تذاكر", "{intention}", "{intention}\n{name}",
            {"intention": FX("int_daily_study"), "name": FX("name_fattah", "name_life")}, kind="editorial"),
        tpl("tpl_daily", "daily", "حوّل عادتك إلى عبادة", "{intention}", "{intention}\n{name}",
            {"intention": P("pool_daily_intentions"), "name": L("intention", "related_allah_names", "name_life")}),
    ]
    return t


def field_text(rec: dict, field: str) -> str:
    if field == "short":
        return rec["notification_short"]
    if field == "action":
        return rec.get("practical_action", "")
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
    fill = lambda s: "\n".join(line for line in s.format(**values).split("\n") if line.strip())  # noqa: E731
    return {"title": fill(t["title"]), "body": fill(t["body"]), "expanded": fill(t["expanded"]),
            "opens": [r["id"] for r in chosen.values()]}


def main() -> int:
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
    lines = ["# أمثلة الإشعارات", "",
             "معاينة حتمية لكل قالب (أول عنصر من كل مجموعة). المحرك في التطبيق يدوّر العناصر ولا يكررها قبل استنفاد المجموعة.",
             "كل القوالب والمحتوى بحالة «قيد المراجعة» وغير مفعّلة.", ""]
    for t in templates:
        prayer = t["prayers"][0] if t["prayers"] else "dhuhr"
        r = render(t, recs, pool_map, prayer)
        lines += [f"## {t['id']} — {t['occasion']}" + (f" ({PRAYER_AR[prayer]})" if t["prayers"] else ""), "",
                  f"**العنوان:** {r['title']}", "", f"**المختصر:** {r['body']}", "", "**الموسّع:**", "",
                  *[f"> {line}" for line in r["expanded"].split("\n")], "",
                  f"يفتح عند النقر: {', '.join(r['opens'])}", ""]
    (CONTENT / "NOTIFICATION_EXAMPLES.md").write_text("\n".join(lines), encoding="utf-8")
    print(f"{len(pools)} pools, {len(templates)} templates")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
