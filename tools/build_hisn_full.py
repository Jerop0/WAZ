#!/usr/bin/env python3
"""Build WADHAKKIR's complete حصن المسلم (Hisn al-Muslim) assets.

Primary source: the official Hisn al-Muslim API, https://www.hisnmuslim.com/api/ar/husn_ar.json
(132 chapters) and https://www.hisnmuslim.com/api/ar/<chapter>.json (267 adhkar, numbered 1-267
as in the book). Text and REPEAT are taken VERBATIM.

Independent cross-check: https://github.com/rn0x/Adhkar-json (the community transcription the
first five sections were built from). On 2026-12-08 both agreed on all 132 chapters and all 267
adhkar (text compared without diacritics, and every repeat count).

Repeat-count corrections (T14): the stored REPEAT is replaced ONLY where the dhikr's own text states
a single explicit count for the whole dhikr and REPEAT contradicts it. Composite adhkar whose text
gives several counts inside it (e.g. 33/33/34) keep REPEAT and get a `countNote`.

Outputs (app/src/main/assets/adhkar/):
  hisn_full.json  every chapter: {id: "hisn_<n>", hisnId, title, items: [{ref, text, count, countNote?}]}
  adhkar.json     the five existing sections are NOT rewritten (their evening wording was hand-corrected);
                  each item only gains `ref`, the matching Hisn number, and an explicit-count fix.

Usage: python3 -I tools/build_hisn_full.py <dir with husn_ar.json, ch/<n>.json and rn0x.json>
Then: python3 -I tools/build_hisn_guide.py (adds each chapter's occasion and meaning from the owner's guide).
"""
import difflib
import json
import os
import re
import sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "adhkar")

# ref -> (source REPEAT, corrected count, the text's own wording)
COUNT_FIXES = {
    83: (1, 7, "سبع مرات"),
    130: (1, 3, "ثلاث مرات"),
    148: (1, 7, "سبع مرات"),
}
# Composite adhkar: several counts are stated inside the text; the counter counts the whole dhikr once.
COUNT_NOTES = {
    66: "«أستغفر الله» ثلاثًا ثم يتمّ الذكر، كما في النص.",
    67: "الجملة الأولى ثلاثًا كما في النص.",
    106: "التسبيح ٣٣ والتحميد ٣٣ والتكبير ٣٤، كما في النص.",
    114: "أفعال متتابعة: ينفث ثلاثًا ويستعيذ ثلاثًا، كما في النص.",
    138: "التفل على اليسار ثلاثًا، كما في النص.",
}

DIAC = re.compile(r"[ً-ْٰـ]")
PUNCT = re.compile(r"[\s\(\)\[\]«»\.،,*﴿﴾:؛\-]")


def norm(s):
    return PUNCT.sub("", DIAC.sub("", s))


def load(path):
    with open(path, encoding="utf-8-sig") as f:
        return json.load(f)


def main(src):
    index = load(os.path.join(src, "husn_ar.json"))["العربية"]
    community = {c["category"].strip(): c for c in load(os.path.join(src, "rn0x.json"))}
    chapters = []
    by_ref = {}
    for c in index:
        (title, arr), = load(os.path.join(src, "ch", f"{c['ID']}.json")).items()
        other = community[title.strip()]["array"]
        if len(other) != len(arr):
            sys.exit(f"cross-check failed: chapter {c['ID']} has {len(arr)} vs {len(other)} items")
        items = []
        for a, b in zip(arr, other):
            if norm(a["ARABIC_TEXT"]) != norm(b["text"]) or int(a["REPEAT"]) != int(b["count"] or 1):
                sys.exit(f"cross-check failed at dhikr {a['ID']}")
            ref = int(a["ID"])
            count = int(a["REPEAT"]) or 1
            if ref in COUNT_FIXES:
                was, fixed, wording = COUNT_FIXES[ref]
                if count != was or DIAC.sub("", wording) not in DIAC.sub("", a["ARABIC_TEXT"]):
                    sys.exit(f"count fix for {ref} no longer matches the source")
                count = fixed
            item = {"ref": ref, "text": a["ARABIC_TEXT"].strip(), "count": max(1, count)}
            if ref in COUNT_NOTES:
                item["countNote"] = COUNT_NOTES[ref]
            items.append(item)
            by_ref[ref] = item
        chapters.append({"id": f"hisn_{c['ID']}", "hisnId": int(c["ID"]), "title": title.strip(), "items": items})
    # The API index lists 27 and 28 first; the book (and this asset) runs 1..132.
    chapters.sort(key=lambda ch: ch["hisnId"])
    if len(by_ref) != 267 or len(chapters) != 132:
        sys.exit(f"incomplete: {len(chapters)} chapters, {len(by_ref)} adhkar")
    with open(os.path.join(OUT, "hisn_full.json"), "w", encoding="utf-8") as f:
        json.dump(chapters, f, ensure_ascii=False, indent=1)

    # Existing five sections: add `ref` by best text match inside the matching official chapters.
    pools = {"morning": 27, "evening": 27, "sleep": 28, "mosque_enter": (12, 13), "mosque_exit": 14}
    official = {ch["hisnId"]: ch["items"] for ch in chapters}
    path = os.path.join(OUT, "adhkar.json")
    curated = load(path)
    for section in curated:
        ids = pools[section["id"]]
        candidates = [it for i in (ids if isinstance(ids, tuple) else (ids,)) for it in official[i]]
        for item in section["items"]:
            # Evening wording was corrected from the morning text (أصبح -> أمسى) and official items may carry
            # bracketed notes, so the score is the share of the curated text found in the official one.
            key = norm(item["text"])
            alt = key.replace("أمسينا", "أصبحنا").replace("أمسى", "أصبح").replace("أمسيت", "أصبحت").replace("الليلة", "اليوم")

            def cover(text, other):
                m = difflib.SequenceMatcher(None, text, other, autojunk=False)
                return sum(b.size for b in m.get_matching_blocks()) / max(1, len(text))

            scored = [(max(cover(key, norm(it["text"])), cover(alt, norm(it["text"]))), it) for it in candidates]
            score, best = max(scored, key=lambda p: p[0])
            if score < 0.8:
                sys.exit(f"no confident Hisn match for {section['id']}: {item['text'][:40]} ({score:.2f})")
            item["ref"] = best["ref"]
            if best["ref"] in COUNT_FIXES and item["count"] != COUNT_FIXES[best["ref"]][1]:
                item["count"] = COUNT_FIXES[best["ref"]][1]
            if best["ref"] in COUNT_NOTES:
                item["countNote"] = COUNT_NOTES[best["ref"]]
    with open(path, "w", encoding="utf-8") as f:
        json.dump(curated, f, ensure_ascii=False, indent=1)
    print(f"{len(chapters)} chapters, {len(by_ref)} adhkar; refs added to {sum(len(s['items']) for s in curated)} curated items")


if __name__ == "__main__":
    main(sys.argv[1])
