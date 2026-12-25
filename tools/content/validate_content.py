#!/usr/bin/env python3
"""Validate content/ar/*.json. Runs offline (bundled Tanzil only), in CI on every push touching content/.

Fails on: a missing required field, a duplicate id, an unknown content_type, a religious record without
a source, a Quran source whose text differs from the bundled Tanzil text, a related_* id that does not
exist, enabled=true without an approved review naming a reviewer, a template slot or pool member that
does not exist, and any grade, reference, URL or «open the app» wording inside notification text.
Warns (does not fail) on a collapsed notification longer than 90 characters.

Usage: python3 -I tools/content/validate_content.py
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import quran_source as QS  # noqa: E402

CONTENT = HERE.parents[1] / "content" / "ar"
NOT_RECORDS = {"rejected.json", "held_for_review.json", "notification_templates.json", "notification_pools.json",
               "import_package.json", "import_additions.json", "line_numbers.json"}
CONTENT_TYPES = {"quran", "hadith", "scholarly_explanation", "educational_reflection", "suggested_intention",
                 "practical_advice"}
NEEDS_SOURCE = {"quran", "hadith", "scholarly_explanation"}
REQUIRED = ["id", "language", "category", "content_type", "title", "notification_short", "full_post", "sources",
            "review_status", "enabled", "eligible_notification_events"]
REVIEW = {"pending", "approved", "disputed", "rejected"}
# Notification text is what the user sees collapsed or expanded: no grades, references or links.
FORBIDDEN = [
    (re.compile(r"https?://|www\."), "رابط"),
    (re.compile(r"رواه|أخرجه|صححه|حسّنه|ضعّفه"), "تخريج"),
    (re.compile(r"\((?:\d+|[٠-٩]+)\)"), "رقم حديث"),
    (re.compile(r"(?:^|\s)(?:حديث )?(?:صحيح|حسن|ضعيف)(?:\s|$|[،.])"), "درجة"),
    (re.compile(r"افتح التطبيق|اضغط لفتح"), "دعوة لفتح التطبيق"),
    (re.compile(r"صفحة \d|ج\s?\d+\s?/|ص\s?\d+"), "رقم صفحة"),
]


def main() -> int:
    errors: list[str] = []
    warnings: list[str] = []
    records: dict[str, dict] = {}
    for path in sorted(CONTENT.glob("*.json")):
        if path.name in NOT_RECORDS:
            continue
        for rec in json.loads(path.read_text(encoding="utf-8")):
            rid = rec.get("id", f"<no id in {path.name}>")
            if rid in records:
                errors.append(f"{rid}: duplicate id ({path.name})")
            records[rid] = rec
            for field in REQUIRED:
                if field not in rec or rec[field] in (None, ""):
                    errors.append(f"{rid}: missing {field}")
            if rec.get("content_type") not in CONTENT_TYPES:
                errors.append(f"{rid}: unknown content_type {rec.get('content_type')!r}")
            if rec.get("content_type") in NEEDS_SOURCE and not rec.get("sources"):
                errors.append(f"{rid}: {rec.get('content_type')} without a source")
            if rec.get("review_status") not in REVIEW:
                errors.append(f"{rid}: unknown review_status {rec.get('review_status')!r}")
            if rec.get("enabled") and not (rec.get("review_status") == "approved" and rec.get("reviewer")
                                           and rec.get("reviewed_at")):
                errors.append(f"{rid}: enabled without an approved review naming a reviewer and date")
            for src in rec.get("sources", []):
                if src.get("type") == "quran":
                    expected = QS.verses(src["ref"])
                    if src.get("text") != expected:
                        errors.append(f"{rid}: Quran {src['ref']} differs from the bundled Tanzil text")
                if src.get("type") == "hadith" and not src.get("grade"):
                    errors.append(f"{rid}: hadith source {src.get('citation')} has no grade")
            for field in ("notification_title", "notification_short", "notification_expanded"):
                text = rec.get(field) or ""
                for pattern, label in FORBIDDEN:
                    if label == "درجة" and rid.startswith("name_asma_"):
                        continue  # the owner's own prose uses «الضعيف» and «حسن» as ordinary words
                    if pattern.search(text):
                        errors.append(f"{rid}: {label} in {field}: {text[:60]}")
            if len(rec.get("notification_short", "")) > 90:
                warnings.append(f"{rid}: collapsed notification is {len(rec['notification_short'])} characters")
    ids = set(records)
    for rid, rec in records.items():
        for field in ("related_intentions", "related_allah_names", "related_posts"):
            for ref in rec.get(field, []):
                if ref not in ids:
                    errors.append(f"{rid}: {field} -> {ref} does not exist")
    for name in ("notification_templates.json", "notification_pools.json"):
        path = CONTENT / name
        if not path.exists():
            continue
        for item in json.loads(path.read_text(encoding="utf-8")):
            for ref in item.get("members", []) + [v for v in item.get("fixed", {}).values() if v]:
                if ref not in ids and not ref.startswith("pool_"):
                    errors.append(f"{item.get('id')}: refers to missing {ref}")
            if item.get("enabled") and item.get("review_status") != "approved":
                errors.append(f"{item.get('id')}: enabled without approval")
    for w in warnings:
        print("warning:", w)
    for e in errors:
        print("error:", e)
    print(f"{len(records)} records, {len(errors)} errors, {len(warnings)} warnings")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
