#!/usr/bin/env python3
"""Generate WADHAKKIR's bundled Adhkar assets from a Hisn al-Muslim (حصن المسلم) dataset.

Source: https://github.com/rn0x/Adhkar-json (adhkar.json) — a community transcription of
حصن المسلم with per-item repeat `count`. Text + counts are taken VERBATIM; nothing is
rewritten and no counts are invented.

Output: app/src/main/assets/adhkar/adhkar.json — the five sections the product asks for:
  أذكار الصباح · أذكار المساء · أذكار النوم · أذكار دخول المسجد · أذكار الخروج من المسجد

NOTE on morning/evening: the source groups them as one authentic list ("أذكار الصباح
والمساء", recited at both times), so both sections reference that same verbatim list rather
than splitting (which would require altering wording like أصبحنا/أمسينا). Documented in the
app and the final report. Source credit: حصن المسلم.

WARNING — DO NOT blindly re-run and overwrite the shipped asset. The evening section in
app/src/main/assets/adhkar/adhkar.json has since been HAND-CORRECTED against حصن المسلم:
  * morning-only wording moved to the authentic evening variant (أصبح→أمسى, اليوم→الليلة)
    in the "أمسينا/أمسيت" items;
  * "حسبي الله ..." repeat count fixed from 1 → 7 to match its stated "(سبع مرات)";
  * morning-only "(... إذا أصبح)" time-qualifiers stripped from evening items.
Re-running this fetch-only generator would RE-COPY the morning list into evening and undo all
of the above. If you must regenerate, re-apply those evening corrections afterward.
"""
import json
import os
import urllib.request

SRC = "https://raw.githubusercontent.com/rn0x/Adhkar-json/main/adhkar.json"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "adhkar")
SOURCE = "حصن المسلم"


def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    return json.loads(urllib.request.urlopen(req, timeout=90).read())


def items_of(cat):
    out = []
    for it in cat.get("array", []):
        text = (it.get("text") or "").strip()
        if not text:
            continue
        count = it.get("count")
        try:
            count = int(count)
        except (TypeError, ValueError):
            count = 1
        out.append({"text": text, "count": max(1, count)})
    return out


def main():
    data = get(SRC)
    by_id = {c["id"]: c for c in data}
    morning_evening = items_of(by_id[1])          # أذكار الصباح والمساء
    sleep = items_of(by_id[2])                     # أذكار النوم
    mosque_enter = items_of(by_id[10]) + items_of(by_id[11])  # الذهاب + دخول المسجد
    mosque_exit = items_of(by_id[12])              # الخروج من المسجد

    note_me = "تُقال في الصباح والمساء وفق مصدرها (حصن المسلم)؛ المصدر يجمعها في قائمة واحدة."
    sections = [
        {"id": "morning", "title": "أذكار الصباح", "note": note_me, "source": SOURCE, "items": morning_evening},
        {"id": "evening", "title": "أذكار المساء", "note": note_me, "source": SOURCE, "items": morning_evening},
        {"id": "sleep", "title": "أذكار النوم", "note": "", "source": SOURCE, "items": sleep},
        {"id": "mosque_enter", "title": "أذكار دخول المسجد", "note": "", "source": SOURCE, "items": mosque_enter},
        {"id": "mosque_exit", "title": "أذكار الخروج من المسجد", "note": "", "source": SOURCE, "items": mosque_exit},
    ]
    for s in sections:
        if not s["items"]:
            raise SystemExit("empty section: " + s["id"])

    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "adhkar.json"), "w", encoding="utf-8") as f:
        json.dump(sections, f, ensure_ascii=False)
    print("wrote %d sections: %s" % (len(sections), ", ".join("%s(%d)" % (s["id"], len(s["items"])) for s in sections)))


if __name__ == "__main__":
    main()
