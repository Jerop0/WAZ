"""أذكار المساء."""
from library._adhkar_me import ITEMS

FILE = "evening_adhkar"


def rec(it):
    r = {"id": f"ae_{it['key']}", "category": "evening_adhkar", "content_type": "hadith", "title": it["title"],
         "notification_title": "أذكار المساء", "notification_short": it["short"],
         "notification_expanded": it["short"] + "\n" + it["expanded"], "full_post": it["body"],
         "practical_action": "قل هذا الذكر في مسائك.", "meaning": it["meaning"], "count": it["count"],
         "count_note": it["count_note"], "occasion": "المساء", "related_allah_names": it["names"],
         "related_intentions": ["int_daily_sleep"], "events": ["evening", "asr", "maghrib", "after_prayer"],
         "prayers": ["asr", "maghrib"], "sources": it["sources"], "dhikr": it.get("dhikr_evening", it["dhikr"])}
    if it.get("hisn"):
        r["hisn_ref"] = it["hisn"]
    if it.get("narration_note"):
        r["narration_note"] = it["narration_note"]
    return r


RECORDS = [rec(it) for it in ITEMS if "evening" in it["sections"]]
