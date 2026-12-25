#!/usr/bin/env python3
"""Write docs/content-review/: what every hadith and every dhikr still needs before it may be called verified.

Reads only the bundled assets, so the report cannot claim more than the app ships.
Usage: python3 -I tools/build_religious_review_queue.py
"""
import csv
import json
import os
import re

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
OUT = os.path.join(ROOT, "docs", "content-review")
MARKS = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u0640]")

# Findings of the 2026-12-17 check that a reviewer should start from.
NOTES = {
    13: "Muslim 234 read in the collection text; no second source found yet",
    71: "Virtue only in HadeethEnc 10950 (al-Nasa'i, al-Kubra 9848); needs the collection text",
    91: "Accepted on 2026-12-08 from one source (Muslim 2692); add a second",
    97: "Muslim 2709 has this wording in the evening without a count; the source of three times is missing",
    100: "Accepted on 2026-12-08 from one source (Bukhari 2311, mu'allaq); add a second",
    149: "Not the wording of Muslim 2568 (a different narration); needs its own source and grade",
    219: "Wording is part of Muslim 384; Muslim 408 says (one) instead; needs a second source for 384",
    224: "Book text differs from Muslim 54 in one word (tadkhulu / tadkhulun); needs a source match",
    255: "HadeethEnc 5517 confirms it (Bukhari 6404, Muslim 2693); collection text not read yet",
    260: "Muslim 2704 read in the collection text; no second source found yet",
}


def load(path):
    return json.load(open(os.path.join(ASSETS, path), encoding="utf-8"))


def write(name, header, rows):
    with open(os.path.join(OUT, name), "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(header)
        w.writerows(rows)


def adhkar():
    chapters = load("adhkar/hisn_full.json")
    daily = {i["ref"] for s in load("adhkar/adhkar.json") for i in s["items"]}
    benefits = {int(b["adhkarId"].split("-")[1]): b for b in load("adhkar/benefits.json") if b["verification"] == "VERIFIED"}
    meanings = {m["ref"] for m in load("adhkar/meanings.json")["items"]}
    quran = {q["ref"]: "; ".join(a["labelAr"] for a in q["ayat"]) for q in load("adhkar/quran_refs.json")["items"]}
    rows, pending = [], 0
    second = json.load(open(os.path.join(ROOT, "content/second_sources.json"), encoding="utf-8"))["adhkar_benefits"]
    for c in chapters:
        for i in c["items"]:
            ref, text = i["ref"], i["text"]
            quran_only = "((" not in text and "﴿" in text and ref in quran
            benefit = benefits.get(ref)
            missing = ["word-by-word match with the reference edition"]
            if not benefit and not quran_only:
                missing.append("narrator, collection, number, grade and grader")
            if benefit and not benefit["secondSourceChecked"]:
                missing.append("second source")
            missing.append("scholar review of the meaning" if ref in meanings else "meaning written or approved by a scholar")
            if "scholarReviewer" in (benefit or {}) and not benefit["scholarReviewer"]:
                missing.append("scholar review of the virtue")
            status = "VIRTUE_TEXT_VERIFIED" if benefit else "QURAN_REFERENCE_MATCHED" if quran_only else "UNVERIFIED"
            pending += status == "UNVERIFIED"
            rows.append([
                1 if ref in daily else 2 if ref in NOTES else 3, ref, c["hisnId"], status, i["count"], i.get("countNote") or "",
                benefit["sourceAr"] if benefit else "", second.get(benefit["id"]) or "" if benefit else "", quran.get(ref, ""),
                "yes" if ref in meanings else "no", "; ".join(missing), NOTES.get(ref, ""),
            ])
    rows.sort(key=lambda r: (r[0], r[1]))
    write("adhkar_review_queue.csv", ["priority", "ref", "chapter", "status", "count", "count_note", "source", "second_source",
                                      "ayat", "meaning", "missing", "finding"], rows)
    return {"chapters": len(chapters), "adhkar": len(rows), "meanings": len(meanings), "virtues": len(benefits),
            "two_sources": sum(1 for b in benefits.values() if b["secondSourceChecked"]),
            "quran_only_matched": sum(1 for r in rows if r[3] == "QURAN_REFERENCE_MATCHED"), "unverified": pending}


def hadith():
    source = open(os.path.join(ROOT, "app/src/main/java/com/wadhakkir/feature/hadith/domain/HadithProvenance.kt"), encoding="utf-8").read()
    parallels = {int(n): s for n, s in re.findall(r'^\s+(\d+) to Parallel\("[^"]*", "([^"]*)"', source, re.M)}
    rows, verified = [], 0
    for h in load("hadith/hadith.json"):
        nawawi = "النووية" in h["collectionAr"]
        plain = re.sub(r"\s+", " ", MARKS.sub("", h["textAr"].replace("<br>", " "))).strip()
        cited = re.findall(r"(?:رواه|حديث حسن|حديث صحيح)[^.]{0,90}", plain)
        number = int(h["numberAr"])
        is_verified = h.get("verificationStatus") == "VERIFIED"
        verified += is_verified
        rows.append([
            ("nawawi40-" if nawawi else "qudsi40-") + h["numberAr"], h["collectionAr"], h["numberAr"],
            "VERIFIED" if is_verified else "UNVERIFIED", h.get("narratorAr") or "", cited[-1].strip() if cited else "",
            parallels.get(number, "") if nawawi else "",
            "; ".join(label for key, label in (
                ("narratorAr", "narrator"), ("bookAr", "book and chapter"), ("gradeAr", "grade"), ("graderAr", "grader"),
                ("gradingReferenceAr", "grading reference"), ("isnadAr", "chain"), ("sourceUrl", "source URL"),
                ("reviewer", "reviewer and date")) if not h.get(key)),
        ])
    write("hadith_review_queue.csv", ["key", "collection", "number", "status", "narrator_field", "takhrij_as_printed_in_text",
                                      "parallel_narration_shown", "missing"], rows)
    return {"hadith": len(rows), "verified": verified, "unverified": len(rows) - verified,
            "with_parallel": sum(1 for r in rows if r[6]), "takhrij_printed_in_text": sum(1 for r in rows if r[5])}


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    print(json.dumps({"adhkar": adhkar(), "hadith": hadith()}, indent=1))
