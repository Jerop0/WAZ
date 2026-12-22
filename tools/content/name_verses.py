"""The short ayah and the one-line meaning shown with each name of Allah in notifications.

The text is always a contiguous cut of the bundled Tanzil text (whole waqf segments, or whole words where
an ayah has none); only waqf marks and the ayah-number ornament are left out. Nothing is typed by hand.
"""
from __future__ import annotations

import re

import quran_source as QS

WAQF = re.compile("[\u06d6-\u06dc]")
AR = str.maketrans("0123456789", "٠١٢٣٤٥٦٧٨٩")

# ref -> (first waqf segment, one past the last); a negative first counts from the end.
SEGMENTS = {
    "59:24": (0, 2), "42:11": (-2, None), "2:235": (-1, None), "27:40": (-1, None), "4:1": (-1, None),
    "11:61": (-1, None), "12:64": (-2, None), "4:86": (-1, None), "11:57": (-1, None), "36:81": (-1, None),
    "2:143": (-1, None), "2:158": (-1, None), "22:17": (-1, None), "2:20": (-1, None), "2:186": (0, 2),
    "13:16": (-1, None), "11:73": (-2, None), "12:18": (-1, None), "4:85": (-1, None), "2:245": (-1, None),
    "28:77": (2, 3), "16:61": (1, 3), "35:10": (1, 2), "32:7": (0, 1), "6:114": (0, 1), "4:28": (0, 1),
}
# (ref, first word, one past the last word) for an ayah without a usable waqf mark
WORDS = {"3:173": (-4, None), "3:164": (0, 5)}
# Names whose own evidence is a hadith, or whose first ayah is long: an ayah on the same meaning.
BY_ID = {
    "name_karim": ("82:6", None), "name_hayy": ("2:255", (0, 1)), "name_qayyum": ("2:255", (0, 1)), "name_azim": ("2:255", (-2, None)),
    "name_asma_044": ("2:255", (-2, None)), "name_asma_049": ("75:40", None), "name_asma_082": ("32:7", None),
    "name_asma_083": ("96:3", None), "name_asma_084": ("6:114", None), "name_asma_086": ("1:2", None),
    "name_asma_087": ("4:28", None), "name_asma_088": ("59:23", (1, 2)), "name_asma_089": ("112:2", None),
    "name_asma_090": ("26:80", None), "name_asma_091": ("35:10", None), "name_asma_092": ("2:245", None),
    "name_asma_093": ("2:245", None), "name_asma_094": ("16:61", None), "name_asma_095": ("16:61", None),
    "name_asma_096": ("28:77", None), "name_asma_097": ("20:50", None), "name_asma_098": ("3:164", None),
    "name_asma_099": ("112:1", None),
}


def short_verse(rec: dict) -> str:
    """«﴿…﴾ [سورة: آية]», or "" when no ayah is linked to the name."""
    if rec["id"] in BY_ID:
        ref, seg = BY_ID[rec["id"]]
    else:
        ref = next((s["ref"] for s in rec["sources"] if s["type"] == "quran"), "")
        seg = None
        if not ref:
            return ""
    surah, first, last = QS.parse(ref)
    raw = " ".join(QS.ayah(surah, i) for i in range(first, last + 1)).replace("۞", "").strip()
    seg = seg or SEGMENTS.get(ref)
    if seg:
        parts = [p.strip() for p in re.split("[\u06d6-\u06db]", raw)]
        raw = " ".join(parts[seg[0]:seg[1]])
    elif ref in WORDS:
        a, b = WORDS[ref]
        raw = " ".join(raw.split()[a:b])
    text = re.sub(r"\s+", " ", re.sub("[\u06d6-\u06db]", "", raw)).strip()
    name = QS.citation(ref).split("،")[0].replace("سورة ", "")
    return f"﴿{text}﴾ [{name}: {str(first).translate(AR)}]"


def name_line(rec: dict) -> str:
    meaning = (rec.get("meaning_short") or rec["notification_short"]).strip()
    return f"{rec['name']} — {meaning}"


def quote_line(rec: dict) -> str:
    by = {"ابن تيمية": "شيخ الإسلام ابن تيمية"}.get(rec["quote_by"], rec["quote_by"])
    quote = rec["quote"].replace(" ﷿", " عز وجل")
    listed = " في فوائد الذكر" if re.match("أنه? |أن ", quote) and rec["quote_by"] == "ابن القيم" else ""
    return f"قال {by}{listed}: «{quote}»"
