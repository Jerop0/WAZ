"""منشوران لكل اسم: الاسم في صلاتك، والاسم في يومك. كلام تحريري مبني على مصادر الاسم."""
from library._ids import PRAYERS
from library._names_data import NAMES

FILE = "allah_names_posts"

LIFE_EVENTS = {"work": "work", "income": "work", "study": "study", "family": "daily", "hardship": "daily",
               "repentance": "night", "dhikr": "morning", "sincerity": "daily"}


def posts(n):
    slug = n["id"].replace("name_", "anp_")
    has_hadith = len(n["sources"]) > 2
    prayer_post = {
        "id": slug + "_prayer", "category": "allah_names_posts", "content_type": "educational_reflection",
        "title": f"اسم الله {n['name']} في صلاتك",
        "notification_title": f"اسم الله {n['name']}", "notification_short": n["n_prayer"],
        "notification_expanded": n["n_prayer"] + "\n" + n["short"],
        "full_post": (f"{n['prayer']}\n\n"
                      f"ومعنى اسم الله {n['name']}: {n['short']}\n\n"
                      "قال تعالى: {s0}\n\n"
                      + ("{s2}\n\n" if has_hadith else "")
                      + f"فإذا وقفت في صلاتك، فاجعل لهذا الاسم حظًا من قلبك: {n['worship']}"),
        "practical_action": n["action_prayer"], "related_allah_names": [n["id"]],
        "related_posts": [slug + "_life"], "events": PRAYERS + ["before_prayer", "after_prayer"],
        "prayers": n["prayers"], "sources": n["sources"], "name_id": n["id"],
    }
    life_events = sorted({LIFE_EVENTS[c] for c in n["contexts"] if c in LIFE_EVENTS} | {"daily"})
    life_post = {
        "id": slug + "_life", "category": "allah_names_posts", "content_type": "educational_reflection",
        "title": f"اسم الله {n['name']} في يومك",
        "notification_title": f"اسم الله {n['name']}", "notification_short": n["n_life"],
        "notification_expanded": n["n_life"] + "\n" + n["effect"],
        "full_post": (f"{n['life']}\n\n"
                      f"أثر الإيمان بهذا الاسم: {n['effect']}\n\n"
                      f"وكيف تتعبد لله به؟ {n['worship']}\n\n"
                      "وقد جاء الاسم في قوله تعالى: {s0}\n\n"
                      "وفي معناه: {s1}"),
        "practical_action": n["action_life"], "related_allah_names": [n["id"]],
        "related_posts": [slug + "_prayer"], "events": life_events, "prayers": [],
        "sources": n["sources"], "name_id": n["id"],
    }
    return [prayer_post, life_post]


RECORDS = [p for n in NAMES for p in posts(n)]
