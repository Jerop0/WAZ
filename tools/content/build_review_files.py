#!/usr/bin/env python3
"""Build the review deliverables from content/ar/*.json:

  WORSHIP_CONTENT_REVIEW.xlsx  one sheet per category, a review sheet with every flag, and the held items
  ALL_CONTENT.md               every record as a readable Arabic post
  import_additions.json        the records added on 2026-12-22 only, with the pools and templates
  app/src/main/assets/worship/library.json  the library the app ships, in the public catalog's shape
  import_package.json          one package for the dashboard import (records, pools, templates, held)
  SOURCES.md                   every source used, with the records that cite it
  CONTENT_REVIEW.md            status report: ready for review, needs attention, disputed, held, not used

Usage: python3 -I tools/content/build_review_files.py   (needs openpyxl)
"""
from __future__ import annotations

import collections
import datetime as dt
import json
from pathlib import Path

from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill

ROOT = Path(__file__).resolve().parents[2]
CONTENT = ROOT / "content" / "ar"
SKIP = {"rejected.json", "held_for_review.json", "notification_templates.json", "notification_pools.json",
        "import_package.json", "import_additions.json"}
CATEGORY_AR = {
    "prayer_meanings": "معاني الصلاة", "prayer_khushu": "الخشوع", "prayer_intentions": "نوايا الصلاة",
    "prayer_preparation": "التهيئة للصلاة", "prayer_benefits": "فضل الصلاة", "prayer_adhkar": "الأذكار بعد الصلاة",
    "allah_names": "أسماء الله الحسنى", "allah_names_posts": "منشورات الأسماء", "work_intentions": "نوايا العمل",
    "daily_intentions": "نوايا العادات اليومية", "morning_adhkar": "أذكار الصباح", "evening_adhkar": "أذكار المساء",
    "sunrise_duha": "الشروق والضحى", "night_prayer": "قيام الليل", "witr": "الوتر", "sunnah_prayers": "السنن الرواتب",
    "sleep_adhkar": "أذكار النوم والاستيقاظ", "after_prayer_intentions": "نوايا ما بعد الصلاة",
    "dhikr_benefits": "فوائد الذكر",
}
TYPE_AR = {"quran": "قرآن", "hadith": "حديث", "scholarly_explanation": "كلام أهل العلم",
           "educational_reflection": "تأمل تحريري", "suggested_intention": "نية مقترحة", "practical_advice": "نصيحة عملية"}


def load():
    recs = []
    for path in sorted(CONTENT.glob("*.json")):
        if path.name not in SKIP:
            recs += json.loads(path.read_text(encoding="utf-8"))
    held = json.loads((CONTENT / "held_for_review.json").read_text(encoding="utf-8"))
    pools = json.loads((CONTENT / "notification_pools.json").read_text(encoding="utf-8"))
    templates = json.loads((CONTENT / "notification_templates.json").read_text(encoding="utf-8"))
    return recs, held, pools, templates


def flags(rec: dict) -> list[str]:
    out = []
    for s in rec["sources"]:
        if s["type"] == "hadith":
            if not s.get("number_confirmed"):
                out.append(f"رقم غير مؤكد: {s['citation']}")
            if s.get("single_source"):
                out.append(f"مصدر واحد: {s['citation']}")
            if s.get("grade_dispute"):
                out.append(f"خلاف في الدرجة: {s['citation']}")
        if s.get("single_copy"):
            out.append(f"نسخة واحدة من التفسير: {s['citation']}")
        if s["type"] == "scholarly" and "shamela" not in (s.get("url") or ""):
            out.append(f"يطابق على طبعة محققة: {s['book']}")
    if rec.get("dua_type") == "content_authored":
        out.append("دعاء من صياغة المحتوى")
    if rec.get("narration_note"):
        out.append("ملاحظة رواية")
    return out


def sources_line(rec: dict) -> str:
    parts = []
    for s in rec["sources"]:
        g = f" — {s['grade']}" if s.get("grade") else ""
        parts.append(f"{s['citation']}{g}")
    return "\n".join(parts)


def workbook(recs, held, pools, templates, path: Path):
    wb = Workbook()
    head_font, wrap = Font(bold=True), Alignment(wrap_text=True, vertical="top", readingOrder=2)
    fill = PatternFill("solid", fgColor="DDEFEA")
    review = wb.active
    review.title = "المراجعة"
    review.sheet_view.rightToLeft = True
    cols = ["المعرف", "القسم", "النوع", "العنوان", "الإشعار المختصر", "المصادر والدرجات", "ملاحظات للمراجع",
            "القرار (موافق/تعديل/رفض)", "اسم المراجع", "تاريخ المراجعة", "ملاحظات المراجع"]
    review.append(cols)
    for r in recs:
        review.append([r["id"], CATEGORY_AR.get(r["category"], r["category"]), TYPE_AR[r["content_type"]], r["title"],
                       r["notification_short"], sources_line(r), "\n".join(flags(r)), "", "", "", ""])
    by_cat = collections.defaultdict(list)
    for r in recs:
        by_cat[r["category"]].append(r)
    for cat, rows in by_cat.items():
        ws = wb.create_sheet(CATEGORY_AR.get(cat, cat)[:31])
        ws.sheet_view.rightToLeft = True
        ws.append(["المعرف", "النوع", "العنوان", "عنوان الإشعار", "المختصر", "الموسّع", "المنشور الكامل",
                   "التطبيق العملي", "النص المأثور", "العدد", "النوايا المرتبطة", "الأسماء المرتبطة",
                   "المناسبات", "المصادر"])
        for r in rows:
            ws.append([r["id"], TYPE_AR[r["content_type"]], r["title"], r["notification_title"], r["notification_short"],
                       r["notification_expanded"], r["full_post"], r["practical_action"],
                       r.get("arabic_text") or r.get("dua", ""), r.get("count", ""),
                       "، ".join(r["related_intentions"]), "، ".join(r["related_allah_names"]),
                       "، ".join(r["eligible_notification_events"]), sources_line(r)])
    ws = wb.create_sheet("معلّق للمراجعة")
    ws.sheet_view.rightToLeft = True
    ws.append(["المعرف", "العنوان", "المصدر", "الحالة", "السبب"])
    for h in held:
        ws.append([h["id"], h["title"], h["source"], h["status"], h["reason"]])
    ws = wb.create_sheet("قوالب الإشعارات")
    ws.sheet_view.rightToLeft = True
    ws.append(["المعرف", "المناسبة", "الصلوات", "النوع", "العنوان", "المختصر", "الموسّع", "الخانات"])
    for t in templates:
        ws.append([t["id"], t["occasion"], "، ".join(t["prayers"]), t["kind"], t["title"], t["body"], t["expanded"],
                   json.dumps(t["slots"], ensure_ascii=False)])
    for sheet in wb.worksheets:
        for cell in sheet[1]:
            cell.font, cell.fill = head_font, fill
        for row in sheet.iter_rows(min_row=2):
            for cell in row:
                cell.alignment = wrap
        for col in sheet.columns:
            sheet.column_dimensions[col[0].column_letter].width = 28
        sheet.freeze_panes = "B2"
    wb.save(path)


def markdown(recs, path: Path):
    lines = ["# المحتوى الإيماني — النسخة المقروءة", "",
             f"تاريخ التوليد: {dt.date.today().isoformat()}. كل ما هنا **قيد المراجعة الشرعية وغير منشور**.", ""]
    by_cat = collections.defaultdict(list)
    for r in recs:
        by_cat[r["category"]].append(r)
    for cat, rows in by_cat.items():
        lines += [f"## {CATEGORY_AR.get(cat, cat)} ({len(rows)})", ""]
        for r in rows:
            lines += [f"### {r['title']}", "", f"`{r['id']}` · {TYPE_AR[r['content_type']]}", "",
                      f"**الإشعار:** {r['notification_title']} — {r['notification_short']}", ""]
            if r.get("arabic_text"):
                lines += ["**الذكر:**", "", *[f"> {l}" for l in r["arabic_text"].split("\n")], ""]
            lines += [r["full_post"], ""]
            if r.get("practical_action"):
                lines += [f"**تطبيق عملي:** {r['practical_action']}", ""]
            lines += ["**المصادر:**", "", *[f"- {s['citation']}" + (f" — {s['grade']}" if s.get("grade") else "")
                                             + (f" — {s['url']}" if s.get("url") else "") for s in r["sources"]], ""]
    path.write_text("\n".join(lines), encoding="utf-8")


def sources_md(recs, path: Path):
    used = collections.defaultdict(list)
    for r in recs:
        for s in r["sources"]:
            used[(s["type"], s["citation"], s.get("url") or "")].append(r["id"])
    groups = {"quran": "القرآن الكريم (نص تنزيل العثماني المضمّن في التطبيق)", "hadith": "الحديث",
              "scholarly": "كتب أهل العلم (ويكي مصدر، والمكتبة الشاملة لفوائد الذكر)", "tafsir": "التفسير", "fatwa": "الفتاوى"}
    lines = ["# سجل المصادر", "",
             "أدوات التحقق: نص القرآن من `app/src/main/assets/quran/quran_uthmani.json`؛ نص الحديث من مجموعات "
             "`fawazahmed0/hadith-api` (ملكية عامة) بالرقم المعياري؛ المصدر الثاني للحكم من الموسوعة الحديثية "
             "(hadeethenc.com)؛ تفسير السعدي من quran.com مقارنًا بـ tafsir.app؛ الفتاوى من صفحاتها في binbaz.org.sa و"
             "islamqa.info. تعذّر فتح dorar.net و sunnah.com آليًا (403).", ""]
    for t, title in groups.items():
        items = sorted((k, v) for k, v in used.items() if k[0] == t)
        lines += [f"## {title} ({len(items)})", ""]
        for (_, cite, url), ids in items:
            lines.append(f"- {cite}" + (f" — {url}" if url else "") + f" — في {len(ids)} سجل: {', '.join(ids[:6])}"
                         + (" …" if len(ids) > 6 else ""))
        lines.append("")
    path.write_text("\n".join(lines), encoding="utf-8")


def review_md(recs, held, path: Path):
    flagged = [r for r in recs if flags(r)]
    clean = [r for r in recs if not flags(r)]
    counts = collections.Counter(r["category"] for r in recs)
    disputed = [h for h in held if h["status"] == "disputed_grade"]
    not_used = [h for h in held if h["status"] == "not_used"]
    pending = [h for h in held if h not in disputed and h not in not_used]
    lines = ["# تقرير المراجعة الشرعية", "",
             "لا يوجد في هذا المحتوى أي موافقة شرعية: كل السجلات `review_status: pending` و`enabled: false`. "
             "«متحقق آليًا» يعني أن النص قُطع من مصدره بالحرف وأن الحكم وُجد في مصدرين؛ ولا يغني عن مراجعة عالم.", "",
             "| القسم | العدد |", "|---|---:|", *[f"| {CATEGORY_AR.get(c, c)} | {n} |" for c, n in counts.items()],
             f"| **المجموع** | **{len(recs)}** |", "",
             "## الحالات", "",
             f"- **متحقق آليًا بلا ملاحظات (ينتظر المراجعة):** {len(clean)}",
             f"- **متحقق مع ملاحظات للمراجع** (رقم غير مؤكد، مصدر واحد، نسخة تفسير واحدة، نص ابن القيم يطابق على طبعة محققة، دعاء من صياغة المحتوى): {len(flagged)}",
             f"- **خلاف في الدرجة (معلّق):** {len(disputed)}",
             f"- **معلّق لنقص مصدر ثانٍ أو نص:** {len(pending)}",
             f"- **مرفوض/غير مستعمل:** {len(not_used)}", "",
             "## المعلّق والمختلف فيه", ""]
    for h in held:
        lines.append(f"- **{h['title']}** ({h['source']}) — `{h['status']}`: {h['reason']}")
    lines += ["", "## سجلات عليها ملاحظات", ""]
    for r in flagged:
        lines.append(f"- `{r['id']}` {r['title']}: " + "؛ ".join(flags(r)))
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


ADDED = {"allah_names_69.json", "after_prayer_intentions.json", "dhikr_benefits.json"}
APP_LIBRARY = CONTENT.parents[1] / "app/src/main/assets/worship/library.json"


def app_library(recs, pools, templates) -> dict:
    """The library bundled in the app, in the public catalog's shape (GET /api/v1/catalog/worship).

    The owner chose to ship it (docs/CONTENT_ACCURACY.md, 2026-12-22). That is the owner's decision, not a
    scholar's review: the records here and in the dashboard keep review_status "pending".

    The links of the sources stay in content/ar and in the dashboard; the app names the book and its
    number only, never a website (the owner, 2026-12-24)."""
    ids = {r["id"] for r in recs}
    items = [{
        "id": r["id"], "category": r["category"], "contentType": r["content_type"], "title": r["title"],
        "notificationTitle": r.get("notification_title", ""), "notificationShort": r["notification_short"],
        "notificationExpanded": r.get("notification_expanded", ""), "fullPost": r["full_post"],
        "practicalAction": r.get("practical_action", ""), "arabicText": r.get("arabic_text") or "",
        "count": r.get("count") or 0, "countNote": r.get("count_note") or "",
        "events": r["eligible_notification_events"], "prayers": r.get("prayers", []),
        "relatedItems": [i for i in dict.fromkeys(r["related_intentions"] + r["related_allah_names"] + r["related_posts"]) if i in ids],
        "sources": [{k: s[k] for k in ("citation", "text", "summary", "grade") if s.get(k)} for s in r["sources"]],
        "extra": {k: r[k] for k in ("variations", "name_line", "verse", "quote_line") if r.get(k)},
    } for r in recs]
    combos = []
    for t in templates:
        slots = {k: ({**v, "via": "related_items"} if v.get("via") not in (None, "self") else v) for k, v in t["slots"].items()}
        combos.append({"id": t["id"], "occasion": t["occasion"], "prayers": t["prayers"],
                       "mode": "editorial" if t["kind"] == "editorial" else "rotating", "title": t["title"],
                       "body": t["body"], "expanded": t["expanded"], "slots": slots, "weight": t["weight"]})
    return {"schemaVersion": 1, "revision": 0,
            "approval": {"by": "app owner", "date": "2026-12-22", "scholar_reviewed": False},
            "items": items, "pools": [{"id": p["id"], "title": p["title"], "members": p["members"],
                                       "cooldownDays": p["cooldown_days"]} for p in pools], "combos": combos}


def main() -> int:
    recs, held, pools, templates = load()
    workbook(recs, held, pools, templates, CONTENT / "WORSHIP_CONTENT_REVIEW.xlsx")
    markdown(recs, CONTENT / "ALL_CONTENT.md")
    sources_md(recs, CONTENT / "SOURCES.md")
    review_md(recs, held, CONTENT / "CONTENT_REVIEW.md")
    package = {"schema": "wadhakkir.worship_content", "schema_version": 1, "language": "ar",
               "generated": dt.date.today().isoformat(), "records": recs, "pools": pools, "templates": templates,
               "held_for_review": held,
               "import_rules": "every record imports as pending and disabled; nothing publishes on import"}
    (CONTENT / "import_package.json").write_text(json.dumps(package, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    # New records only, with the current pools and templates: safe on a database whose older records were edited.
    added = {r["id"] for name in ADDED for r in json.loads((CONTENT / name).read_text(encoding="utf-8"))}
    additions = {**package, "records": [r for r in recs if r["id"] in added], "held_for_review": []}
    (CONTENT / "import_additions.json").write_text(json.dumps(additions, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    APP_LIBRARY.parent.mkdir(parents=True, exist_ok=True)
    APP_LIBRARY.write_text(json.dumps(app_library(recs, pools, templates), ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"{len(added)} new records in import_additions.json")
    print(f"{len(recs)} records, {len(held)} held, {len(pools)} pools, {len(templates)} templates")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
