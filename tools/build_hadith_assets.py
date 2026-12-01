#!/usr/bin/env python3
"""Generate WADHAKKIR's bundled hadith library from the fawazahmed0 hadith-api.

Source: https://github.com/fawazahmed0/hadith-api (CDN, Arabic editions). We bundle two
small, famous, authentic collections suitable for a general reader:
  - ara-nawawi  -> الأربعون النووية  (An-Nawawi's Forty)
  - ara-qudsi   -> الأربعون القدسية  (Forty Hadith Qudsi)

HONEST SCOPE (per the brief): this is NOT the full corpus and is NOT a sunnah.com dump.
The dataset does not carry per-hadith authenticity grades, so `gradeAr` is left null rather
than inventing one. Text + collection + number + reference are preserved verbatim.

Output: app/src/main/assets/hadith/hadith.json  (array of records seeded into Room once).
"""
import json
import os
import urllib.request

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "hadith")
EDITIONS = [
    ("ara-nawawi", "الأربعون النووية"),
    ("ara-qudsi", "الأربعون القدسية"),
]
CDN = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/%s.min.json"


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return json.loads(urllib.request.urlopen(req, timeout=90).read())


def main():
    records = []
    for slug, collection_ar in EDITIONS:
        data = get(CDN % slug)
        for h in data["hadiths"]:
            text = (h.get("text") or "").strip()
            if not text:
                continue
            records.append({
                "collectionAr": collection_ar,
                "numberAr": str(h.get("hadithnumber", "")),
                "textAr": text,
                "narratorAr": None,
                "gradeAr": None,               # dataset provides no grade -> do not invent one
                "sourceAr": collection_ar,
            })
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "hadith.json"), "w", encoding="utf-8") as f:
        json.dump(records, f, ensure_ascii=False)
    print("wrote %d hadith records" % len(records))


if __name__ == "__main__":
    main()
