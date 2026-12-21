"""أسماء الله الحسنى الثلاثون: سجل لكل اسم بمعناه ودليله وصلته بالصلاة والدعاء والعمل."""
from library._ids import PRAYERS
from library._names_data import NAMES

FILE = "allah_names"

CONTEXT_EVENTS = {"work": ["work"], "income": ["work"], "study": ["study"], "repentance": ["night", "last_third"],
                  "dua": ["sujud", "last_third"], "hardship": ["daily"], "dhikr": ["morning", "evening"],
                  "after_prayer": ["after_prayer"], "family": ["daily"], "sincerity": ["daily"], "mosque": ["before_prayer"]}


def events_for(n):
    ev = list(PRAYERS)
    for c in n["contexts"]:
        for e in CONTEXT_EVENTS.get(c, []):
            if e not in ev and e != "sujud":
                ev.append(e)
    return ev


def record(n):
    has_hadith = len(n["sources"]) > 2
    body = ("الدليل من القرآن: {s0}\n\n"
            "المعنى: {s1}\n\n"
            + ("ومن السنة: {s2}\n\n" if has_hadith else "")
            + f"كيف نتعبد لله بهذا الاسم؟ {n['worship']}\n\n"
            f"أثره في حياتنا: {n['effect']}\n\n"
            f"في الصلاة: {n['prayer']}\n\n"
            "في الدعاء: {dua_line}\n\n"
            f"في العمل والحياة اليومية: {n['life']}")
    rec = {
        "id": n["id"], "category": "allah_names", "content_type": "scholarly_explanation",
        "title": n["name"], "name": n["name"], "vocalized": n["vocalized"],
        "notification_title": "من أسماء الله الحسنى", "notification_short": n["n_main"],
        "notification_expanded": n["n_main"] + "\n" + n["short"],
        "full_post": body, "practical_action": n["action_life"],
        "meaning_short": n["short"], "worship_by_name": n["worship"], "effect": n["effect"],
        "in_prayer": n["prayer"], "in_dua": "انظر الدعاء أدناه", "in_work": n["life"],
        "variations": [n["n_main"], n["n_prayer"], n["n_life"]], "contexts": n["contexts"],
        "prayers": n["prayers"], "events": events_for(n), "sources": n["sources"],
        "related_posts": [n["id"].replace("name_", "anp_") + "_prayer", n["id"].replace("name_", "anp_") + "_life"],
    }
    if "dua_src" in n:
        rec["dua_span"] = n["dua_src"]
    else:
        rec["dua"] = n["dua"]
    return rec


RECORDS = [record(n) for n in NAMES]
