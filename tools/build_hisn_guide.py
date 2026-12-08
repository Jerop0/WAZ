#!/usr/bin/env python3
"""Add each Hisn al-Muslim chapter's occasion and «المعنى والفائدة» to assets/adhkar/hisn_full.json.

Source: docs/sources/Husn_Al_Muslim_Audit_and_Benefit_Guide_AR.docx, the owner-supplied research guide
(WaZaker, 8 December 2026). It explains each of the book's 132 chapters (occasion + meaning/benefit);
it is explanation, NOT text of the book and NOT hadith, and the app labels it so.

Virtue policy: a specific reward is never shown as part of a meaning. The guide's chapter notes contain
eight reward statements (chapters 9, 15, 28, 50, 81, 88, 129, 130); they are cut out of the meaning here,
verbatim, and listed in docs/HISN_AL_MUSLIM_AUDIT.md for hadith review. They are not shown in the app
until each is matched to its narration (per-dhikr verified virtues live in benefits.json).

The script also checks that the guide's numbering covers exactly the asset's 132 chapters and keeps the
chapters in the book's order (1..132). Re-running it is idempotent.

Usage: python3 -I tools/build_hisn_guide.py
"""
import json
import os
import re
import sys
import zipfile

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
GUIDE = os.path.join(ROOT, "docs", "sources", "Husn_Al_Muslim_Audit_and_Benefit_Guide_AR.docx")
ASSET = os.path.join(ROOT, "app", "src", "main", "assets", "adhkar", "hisn_full.json")

# chapter -> reward statement cut from the meaning, verbatim (with its leading separator).
VIRTUE_CLAUSES = {
    9: "؛ ومن الفضائل الثابتة في صحيح مسلم فتح أبواب الجنة الثمانية لمن أتم الوضوء وقال الشهادة الواردة.",
    15: "؛ والوقت بين الأذان والإقامة موضع ترجى فيه إجابة الدعاء في الحديث الحسن الوارد في الترمذي.",
    28: "؛ ومن الفضائل الصحيحة: حفظ من قرأ آية الكرسي عند النوم من الشيطان حتى يصبح، وكفاية آخر آيتين من البقرة في الليل.",
    50: "؛ وفي صحيح مسلم أن عائد المريض يكون في خرفة الجنة حتى يرجع، أي في جناها وثمرها.",
    81: "؛ وفي صحيح البخاري وعدٌ خاص بحفظ الولد من الشيطان إذا قيل الدعاء المأثور قبل الجماع.",
    88: "؛ وقراءة أوائل سورة الكهف وردت في صحيح مسلم.",
    129: " ومن الفضائل الخاصة الثابتة لسيّد الاستغفار أن من قاله موقناً به نهاراً فمات قبل المساء أو ليلاً فمات قبل الصباح كان من أهل الجنة.",
    130: " وتثبت فضائل خاصة لبعض الصيغ مع أعدادها، مثل التهليل مئة مرة والتسبيح مئة مرة في صحيح مسلم 2691.",
}
SOURCE_LABEL = "دليل WaZaker البحثي لأبواب حصن المسلم (8 ديسمبر 2026)"


def guide_paragraphs(path):
    xml = zipfile.ZipFile(path).read("word/document.xml").decode("utf-8")
    xml = re.sub(r"</w:p>", "\n", xml)
    return [re.sub(r"<[^>]+>", "", line).strip() for line in xml.split("\n")]


def parse_guide(paragraphs):
    out = {}
    for i, line in enumerate(paragraphs[:-1]):
        m = re.match(r"^(\d+)\. (.+)$", line)
        nxt = paragraphs[i + 1]
        if not m or not nxt.startswith("المناسبة:") or "| الفائدة:" not in nxt:
            continue
        n = int(m.group(1))
        occasion, meaning = nxt.split("| الفائدة:", 1)
        out[n] = {
            "title": m.group(2).strip(),
            "occasion": occasion.replace("المناسبة:", "", 1).strip(),
            "meaning": meaning.strip(),
        }
    return out


def main():
    guide = parse_guide(guide_paragraphs(GUIDE))
    if sorted(guide) != list(range(1, 133)):
        sys.exit(f"guide does not number chapters 1..132 (found {len(guide)})")
    with open(ASSET, encoding="utf-8") as f:
        chapters = json.load(f)
    if sorted(c["hisnId"] for c in chapters) != list(range(1, 133)):
        sys.exit("asset does not hold chapters 1..132")
    chapters.sort(key=lambda c: c["hisnId"])
    for c in chapters:
        g = guide[c["hisnId"]]
        meaning = g["meaning"]
        clause = VIRTUE_CLAUSES.get(c["hisnId"])
        if clause is not None:
            if clause not in meaning:
                sys.exit(f"chapter {c['hisnId']}: reward statement no longer found in the guide")
            meaning = meaning.replace(clause, "").rstrip("؛ ") 
            if not meaning.endswith("."):
                meaning += "."
        for k in ("occasion", "meaning", "virtue", "meaningSource"):
            c.pop(k, None)
        c["occasionAr"] = g["occasion"]
        c["meaningAr"] = meaning
        c["meaningSource"] = SOURCE_LABEL
    with open(ASSET, "w", encoding="utf-8") as f:
        json.dump(chapters, f, ensure_ascii=False, indent=1)
    print(f"{len(chapters)} chapters in book order; {len(VIRTUE_CLAUSES)} reward statements held for review")


if __name__ == "__main__":
    main()
