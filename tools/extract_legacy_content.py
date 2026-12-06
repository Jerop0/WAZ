#!/usr/bin/env python3
"""Extracts the bundled seed content (ContentSeeder.kt) and hadith.json into backend/data/*.json,
so the server database starts with exactly what the APK ships. Text is copied, never retyped."""
import json, re, sys, textwrap, pathlib

root = pathlib.Path(__file__).resolve().parent.parent
src = (root / "app/src/main/java/com/wadhakkir/feature/content/data/ContentSeeder.kt").read_text(encoding="utf-8")

CONST = {"TOPIC_DEATH": "death_hereafter", "TOPIC_REPENTANCE": "repentance_istighfar", "TOPIC_PROVISION": "provision_trust",
         "TOPIC_INTENTION": "intention_general", "TOPIC_CHARACTER": "character_general",
         "TOPIC_CHARACTER_NEIGHBORS": "character_neighbors", "SENTINEL_ID": 1011}

def split_top(s, sep=","):
    parts, depth, i, cur, n = [], 0, 0, [], len(s)
    while i < n:
        if s.startswith('"""', i):
            j = s.index('"""', i + 3) + 3; cur.append(s[i:j]); i = j; continue
        c = s[i]
        if c == '"':
            j = i + 1
            while s[j] != '"':
                j += 2 if s[j] == "\\" else 1
            cur.append(s[i:j + 1]); i = j + 1; continue
        if c in "([{": depth += 1
        if c in ")]}": depth -= 1
        if c == sep and depth == 0:
            parts.append("".join(cur)); cur = []
        else:
            cur.append(c)
        i += 1
    if "".join(cur).strip(): parts.append("".join(cur))
    return parts

def value(v):
    v = v.strip()
    if v.startswith('"""'):
        body = v[3:v.rindex('"""')]
        lines = body.split("\n")
        if lines and not lines[0].strip(): lines = lines[1:]
        if lines and not lines[-1].strip(): lines = lines[:-1]
        return textwrap.dedent("\n".join(lines))
    if v.startswith('"'):
        return json.loads(v)
    if v in ("true", "false"): return v == "true"
    if v in CONST: return CONST[v]
    m = re.fullmatch(r"(\d+)L?", v)
    if m: return int(m.group(1))
    m = re.fullmatch(r"ContentSection\.(\w+)\.name", v) or re.fullmatch(r"ContentType\.(\w+)\.name", v)
    if m: return m.group(1)
    raise ValueError("cannot evaluate: " + v[:60])

def args(call_body):
    out = {}
    for part in split_top(call_body):
        if "=" not in part: continue
        k, v = part.split("=", 1)
        v = v.strip()
        out[k.strip()] = value(v[:-len(".trimIndent()")] if v.endswith(".trimIndent()") else v)
    return out

start = src.index("private val ITEMS")
body = src[src.index("listOf(", start) + 7:]
items = []
i = 0
for entry in split_top(body[:body.rindex("\n        )\n    }\n}")]):
    e = entry.strip()
    if not e or e.startswith("//") and "(" not in e.split("\n", 1)[-1]: continue
    e = "\n".join(l for l in e.split("\n") if not l.strip().startswith("//")).strip()
    m = re.match(r"(\w+)\(", e)
    if not m: continue
    kind, inner = m.group(1), e[m.end():e.rindex(")")]
    a = args(inner)
    row = {"legacyLocalId": a["id"], "sortOrder": a.get("sortOrder", 0), "title": a["titleAr"]}
    if kind == "article":
        row.update(section="POSTS", topic=a["topicId"], type="ARTICLE", body=a["bodyAr"], reference=a.get("referenceAr"),
                   source=a.get("sourceAr"), grade=a.get("gradeAr"), notify=True)
    elif kind == "intention":
        row.update(section="INTENTION", topic="intention_general", type="ARTICLE", body=a["bodyAr"], notify=True)
    elif kind == "bundledVideo":
        row.update(section="POSTS", topic=a["topicId"], type="VIDEO", body="", videoAsset=a["assetPath"],
                   source="فيديو مُضمَّن داخل التطبيق", notify=False)
    elif kind == "externalVideo":
        row.update(section="POSTS", topic=a["topicId"], type="VIDEO", body="", author=a.get("authorAr"), videoUrl=a["url"],
                   source="يوتيوب — فيديو خارجي يُفتح خارج التطبيق (يتطلب اتصالاً بالإنترنت)", notify=False)
    elif kind == "ContentItemEntity":
        row.update(section=a["section"], topic=a["topicId"], type=a["type"], body=a.get("bodyAr", ""), reference=a.get("referenceAr"),
                   source=a.get("sourceAr"), grade=a.get("gradeAr"), notify=bool(a.get("notifyEligible", False)))
    else:
        raise SystemExit("unknown entry kind " + kind)
    items.append(row)

topics = [
    {"id": "death_hereafter", "section": "POSTS", "title": "الموت والآخرة", "sortOrder": 0},
    {"id": "repentance_istighfar", "section": "POSTS", "title": "التوبة والاستغفار", "sortOrder": 1},
    {"id": "provision_trust", "section": "POSTS", "title": "الرزق والتوكل", "sortOrder": 2},
    {"id": "intention_general", "section": "INTENTION", "title": "النية والإخلاص", "sortOrder": 0},
    {"id": "character_general", "section": "CHARACTER", "title": "حسن الخلق", "sortOrder": 0},
    {"id": "character_neighbors", "section": "CHARACTER", "title": "آداب الجار", "sortOrder": 1},
]
cat = {"death_hereafter": "hereafter", "repentance_istighfar": "adhkar", "provision_trust": "work_rizq",
       "intention_general": "intention", "character_general": "work_rizq", "character_neighbors": "work_rizq"}
for r in items: r["category"] = cat[r["topic"]]

out = root / "backend/data"
(out / "legacy_posts.json").write_text(json.dumps({"topics": topics, "posts": items}, ensure_ascii=False, indent=1), encoding="utf-8")
hadith = json.loads((root / "app/src/main/assets/hadith/hadith.json").read_text(encoding="utf-8"))
(out / "legacy_hadith.json").write_text(json.dumps(hadith, ensure_ascii=False, indent=1), encoding="utf-8")
print(len(items), "posts,", len(hadith), "hadith")
