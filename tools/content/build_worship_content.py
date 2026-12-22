#!/usr/bin/env python3
"""Build content/ar/*.json from the authored libraries in tools/content/library/.

Authors write only their own words (titles, notification lines, explanations, practical actions)
and *source specs*. Every quoted text is filled in here, never typed by hand:

  Q("2:45")                                  Quran, exact text from the bundled Tanzil file
  H("muslim", 482, "أقرب ما يكون", "الدعاء")   hadith, verbatim matn cut from hadith-api by phrase
  B("asrar", "<start phrase>", "<end phrase>", "<section>")   Ibn al-Qayyim, verbatim from the book text
  F("islamqa", "<title>", "<url>", "<summary of what the page says>")   fatwa / ruling page that was read

Grades: al-Bukhari and Muslim are graded by inclusion in their Sahih. Any other hadith needs a
HadeethEnc entry (second source) graded sahih or hasan that contains the same phrase; the dataset's
graders are recorded beside it. A hadith that fails the check is kept out of the content and listed in
content/ar/rejected.json for the report.

`{s0}`, `{s1}` ... in a full post are replaced by the exact quote of that source with its citation;
`{q0}` ... by the bare quote in guillemets, for use inside a sentence (the citation stays in `sources`).
Every record is written with review_status "pending" and enabled false: approval is a human act.

Usage: python3 -I tools/content/build_worship_content.py [--only file1,file2]
`--only` rebuilds the named library files and leaves every other content/ar file as it is.
"""
from __future__ import annotations

import datetime as dt
import re
import importlib
import json
import os
import sys
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
OUT = ROOT / "content" / "ar"
sys.path.insert(0, str(HERE))

import hadith_source as HS  # noqa: E402
import hadeethenc_source as ENC  # noqa: E402
import quran_source as QS  # noqa: E402

ACCESSED = dt.date.today().isoformat()
BOOK_CACHE = Path(os.environ.get("WAZ_BOOK_CACHE", Path.home() / ".cache" / "waz-books"))
BOOKS = {
    "asrar": {
        "title": "أسرار الصلاة والفرق والموازنة بين ذوق الصلاة والسماع",
        "author": "ابن قيم الجوزية",
        "wikisource": "أسرار_الصلاة",
        "url": "https://ar.wikisource.org/wiki/%D8%A3%D8%B3%D8%B1%D8%A7%D8%B1_%D8%A7%D9%84%D8%B5%D9%84%D8%A7%D8%A9",
    },
    "wabil": {
        "title": "الوابل الصيب من الكلم الطيب",
        "author": "ابن قيم الجوزية",
        "wikisource": "كتاب الوابل الصيب",
        "url": "https://ar.wikisource.org/wiki/%D9%83%D8%AA%D8%A7%D8%A8_%D8%A7%D9%84%D9%88%D8%A7%D8%A8%D9%84_%D8%A7%D9%84%D8%B5%D9%8A%D8%A8",
    },
}
CONTENT_TYPES = {"quran", "hadith", "scholarly_explanation", "educational_reflection", "suggested_intention", "practical_advice"}
SAHIHAYN = {"bukhari", "muslim"}
# Owner decision 2026-12-22: for now the library cites hadith from Sahih al-Bukhari and Sahih Muslim only.
# Any other hadith source rejects its record (listed in rejected.json) until this is lifted.
SAHIHAYN_ONLY = True
POLICY_REASON = "مؤجل بقرار المالك: يقتصر المحتوى حاليًا على أحاديث البخاري ومسلم"
GRADE_AR = {"Sahih": "صحيح", "Hasan": "حسن", "Hasan Sahih": "حسن صحيح", "Isnaad Sahih": "إسناده صحيح",
            "Daif": "ضعيف", "Da'if": "ضعيف", "Isnaad Hasan": "إسناده حسن"}


# --- source specs -----------------------------------------------------------------------------

def Q(ref: str) -> dict:
    return {"kind": "quran", "ref": ref}


def H(collection: str, number: int, start: str, end: str, narrator: str = "", enc: int | None = None,
      check: str | None = None) -> dict:
    """`check`: the phrase that must occur in the HadeethEnc text too (defaults to `start`), for entries that
    open the narration with different words."""
    return {"kind": "hadith", "collection": collection, "number": number, "start": start, "end": end,
            "narrator": narrator, "enc": enc, "check": check}


def E(entry_id: int, start: str, end: str, narrator: str = "") -> dict:
    """A hadith whose collection is not in hadith-api (e.g. al-Nasa'i's al-Kubra): text and grade from the
    HadeethEnc entry itself. Flagged single_source for the reviewer."""
    return {"kind": "encyclopedia", "enc": entry_id, "start": start, "end": end, "narrator": narrator}


def B(book: str, start: str, end: str, section: str) -> dict:
    return {"kind": "book", "book": book, "start": start, "end": end, "section": section}


# كتب نُقل النص منها من صفحتها في المكتبة الشاملة، ويُحفظ رقم الصفحة المطبوعة ورابطها.
SHAMELA = {
    "wabil_ataat": ("الوابل الصيب", "طبعة عطاءات العلم", 18128),
    "madarij_ataat": ("مدارج السالكين", "طبعة عطاءات العلم", 199),
    "zad_ataat": ("زاد المعاد", "طبعة عطاءات العلم", 197),
}


def S(book: str | None, text: str, page: str, page_id: int | None, said_by: str, author: str = "ابن القيم",
      title: str = "", url: str = "") -> dict:
    """A scholar's words copied from the page itself (page number and link kept). Works offline.
    `said_by` differs from `author` when the author reports someone else's words."""
    edition = ""
    if book:
        title, edition, bid = SHAMELA[book]
        url = f"https://shamela.ws/book/{bid}/{page_id}"
    return {"kind": "scholar", "author": author, "said_by": said_by, "title": title, "edition": edition, "page": page,
            "url": url, "text": text.replace(" \ufdff", " عز وجل")}


TAFSIR = {  # quran.com API resource id, tafsir.app source key, display name
    "saadi": (91, "saadi", "تفسير السعدي (تيسير الكريم الرحمن)"),
    "ibnkathir": (14, "ibn-katheer", "تفسير ابن كثير"),
    "tabari": (15, "tabari", "تفسير الطبري (جامع البيان)"),
}


def T(tafsir: str, ref: str, start: str, end: str) -> dict:
    return {"kind": "tafsir", "tafsir": tafsir, "ref": ref, "start": start, "end": end}


def F(site: str, title: str, url: str, start: str, end: str, mufti: str = "") -> dict:
    """A fatwa page that was read: the quote is cut from the page's own text by phrase."""
    return {"kind": "fatwa", "site": site, "title": title, "url": url, "start": start, "end": end, "mufti": mufti}


def _page_text(url: str) -> str:
    import hashlib
    import html as _html
    BOOK_CACHE.mkdir(parents=True, exist_ok=True)
    path = BOOK_CACHE / ("page-" + hashlib.sha1(url.encode()).hexdigest()[:16] + ".txt")
    if not path.exists():
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (waz-content-tools)"})
        with urllib.request.urlopen(req, timeout=60) as r:
            raw = r.read().decode("utf-8", errors="ignore")
        raw = re.sub(r"<script.*?</script>|<style.*?</style>", "", raw, flags=re.S)
        path.write_text(re.sub(r"\s+", " ", _html.unescape(re.sub(r"<[^>]+>", " ", raw))), encoding="utf-8")
    return path.read_text(encoding="utf-8")


# --- resolution -------------------------------------------------------------------------------

def _book_text(book: str) -> str:
    BOOK_CACHE.mkdir(parents=True, exist_ok=True)
    path = BOOK_CACHE / f"{book}.txt"
    if not path.exists():
        title = urllib.request.quote(BOOKS[book]["wikisource"].replace(" ", "_"))
        url = f"https://ar.wikisource.org/w/index.php?title={title}&action=raw"
        req = urllib.request.Request(url, headers={"User-Agent": "waz-content-tools"})
        with urllib.request.urlopen(req, timeout=60) as r:
            path.write_bytes(r.read())
    return path.read_text(encoding="utf-8")


class Rejected(Exception):
    pass


def _fetch_json(url: str, cache_name: str) -> dict:
    BOOK_CACHE.mkdir(parents=True, exist_ok=True)
    path = BOOK_CACHE / cache_name
    if not path.exists():
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (waz-content-tools)"})
        with urllib.request.urlopen(req, timeout=60) as r:
            path.write_bytes(r.read())
    return json.loads(path.read_text(encoding="utf-8"))


def _tafsir_text(tafsir: str, ref: str) -> tuple[str, str]:
    """(quran.com text without markup, tafsir.app text) for one ayah."""
    import html
    import re
    rid, app_key, _ = TAFSIR[tafsir]
    s, a, _b = QS.parse(ref)
    qc = _fetch_json(f"https://api.quran.com/api/v4/tafsirs/{rid}/by_ayah/{s}:{a}", f"tafsir-{tafsir}-{s}-{a}.json")
    text = html.unescape(re.sub(r"<[^>]+>", "", qc["tafsir"]["text"]))
    app = _fetch_json(f"https://tafsir.app/get.php?src={app_key}&s={s}&a={a}", f"tafsirapp-{tafsir}-{s}-{a}.json")
    return re.sub(r"\s+", " ", text).strip(), app.get("data", "")


def _second_source(spec: dict, quote: str) -> dict:
    """A HadeethEnc entry graded sahih/hasan whose text holds the start phrase and whose reference
    names the same collection."""
    names = {"abudawud": "أبو داود", "tirmidhi": "الترمذي", "nasai": "النسائي", "ibnmajah": "ابن ماجه",
             "bukhari": "البخاري", "muslim": "مسلم"}
    needle = HS._norm_map(spec.get("check") or spec["start"])[0].strip()
    pool = [(str(spec["enc"]), HS._norm_map(ENC.entry(spec["enc"]).get("hadeeth", ""))[0], ENC.entry(spec["enc"]))] \
        if spec.get("enc") else ENC.all_entries()
    candidates = []
    for i, text, e in pool:
        if needle not in text:
            continue
        grade = e.get("grade") or ""
        attribution = e.get("attribution") or ""
        if not any(g in grade for g in ("صحيح", "حسن")):
            raise Rejected(f"HadeethEnc {i} grades it «{grade}»")
        if names[spec["collection"]] not in attribution + (e.get("reference") or ""):
            continue
        books = {"bukhari": "صحيح البخاري", "muslim": "صحيح مسلم", "abudawud": "سنن أبي داود",
                 "tirmidhi": "الترمذي", "nasai": "سنن النسائي", "ibnmajah": "سنن ابن ماجه"}
        cited = []
        for line in (e.get("reference") or "").splitlines():
            if books[spec["collection"]] in line:
                cited += [int(n) for n in re.findall(r"\((\d+)\)", line)]
        candidates.append({"id": i, "grade": grade, "attribution": attribution, "cited_numbers": cited,
                           "url": f"https://hadeethenc.com/ar/browse/hadith/{i}"})
    if not candidates:
        raise Rejected("no HadeethEnc entry with this wording and collection")
    # Prefer an entry that cites this very number, so the number is confirmed too.
    return next((c for c in candidates if spec["number"] in c["cited_numbers"]), candidates[0])


def resolve(spec: dict) -> dict:
    kind = spec["kind"]
    if kind == "quran":
        return {"type": "quran", "ref": spec["ref"], "citation": QS.citation(spec["ref"]),
                "text": QS.verses(spec["ref"]), "edition": "Tanzil Uthmani (bundled quran_uthmani.json)",
                "url": "https://quran.com/" + spec["ref"].replace(":", "/"), "accessed": ACCESSED}
    if kind == "hadith" and SAHIHAYN_ONLY and spec["collection"] not in SAHIHAYN:
        raise Rejected(POLICY_REASON)
    if kind == "encyclopedia" and SAHIHAYN_ONLY:
        raise Rejected(POLICY_REASON)
    if kind == "hadith":
        rows = HS.get(spec["collection"], spec["number"])
        if not rows:
            raise Rejected(f"{spec['collection']} {spec['number']} not in the edition")
        quote = None
        for row in rows:
            try:
                quote = HS.excerpt(row["text"], spec["start"], spec["end"])
                graders = row["grades"]
                break
            except ValueError:
                continue
        if quote is None:
            raise Rejected(f"phrase not found in {spec['collection']} {spec['number']}")
        quote = quote.replace("\u200f", "").replace("\u200e", "").replace('"', "").strip(" ‏")
        coll_ar = HS.COLLECTIONS[spec["collection"]]
        src = {"type": "hadith", "collection": coll_ar, "number": spec["number"], "narrator": spec["narrator"],
               "citation": f"{coll_ar} ({spec['number']})", "text": quote, "url": HS.SOURCE_URL[spec["collection"]].format(n=spec["number"]),
               "text_source": "fawazahmed0/hadith-api (ara-" + spec["collection"] + ")", "accessed": ACCESSED}
        def confirm(second):
            # The hadith-api numbering drifts from sunnah.com's in places: link sunnah.com only when the
            # encyclopedia cites the same number; otherwise link the encyclopedia and flag it.
            if second and spec["number"] in second.get("cited_numbers", []):
                src["number_confirmed"] = True
            else:
                src["number_confirmed"] = False
                src["url"] = second["url"] if second else None
                src["number_note"] = "رقم الحديث بحسب ترقيم نسخة hadith-api؛ لم تؤكده الموسوعة الحديثية، فيُراجع الرقم"
        if spec["collection"] in SAHIHAYN:
            src["grade"] = "صحيح"
            src["grader"] = f"أخرجه {'البخاري' if spec['collection'] == 'bukhari' else 'مسلم'} في صحيحه"
            try:
                src["second_source"] = _second_source(spec, quote)
            except (Rejected, OSError):  # no entry, or the encyclopedia is unreachable from here
                src["second_source"] = None
            confirm(src["second_source"])
        else:
            second = _second_source(spec, quote)
            src["second_source"] = second
            src["grade"] = second["grade"]
            confirm(second)
            src["grader"] = "؛ ".join(f"{g['name']}: {GRADE_AR.get(g['grade'], g['grade'])}" for g in graders) or "—"
            if any(g["grade"].lower().startswith("da") for g in graders):
                src["grade_dispute"] = "أحد المحققين في بيانات hadith-api ضعّفه؛ يُعرض على المراجع"
        return src
    if kind == "encyclopedia":
        e = ENC.entry(spec["enc"])
        grade = e.get("grade") or ""
        if not any(g in grade for g in ("صحيح", "حسن")):
            raise Rejected(f"HadeethEnc {spec['enc']} grades it «{grade}»")
        quote = HS.excerpt(e["hadeeth"], spec["start"], spec["end"])
        refs = [l.strip() for l in (e.get("reference") or "").splitlines() if l.strip()]
        return {"type": "hadith", "collection": e.get("attribution", ""), "number": None, "narrator": spec["narrator"],
                "citation": "؛ ".join(refs[:2]), "text": quote, "grade": grade, "grader": "الموسوعة الحديثية (هادي)",
                "url": f"https://hadeethenc.com/ar/browse/hadith/{spec['enc']}", "text_source": "HadeethEnc",
                "single_source": True, "number_confirmed": False,
                "number_note": "النص والحكم من الموسوعة الحديثية وحدها؛ الكتاب غير متاح في hadith-api", "accessed": ACCESSED}
    if kind == "book":
        meta = BOOKS[spec["book"]]
        quote = HS.excerpt(_book_text(spec["book"]), spec["start"], spec["end"])
        return {"type": "scholarly", "author": meta["author"], "book": meta["title"], "section": spec["section"],
                "citation": f"{meta['author']}، {meta['title']}، فصل: {spec['section']}", "text": quote,
                "url": meta["url"], "edition_note": "نص ويكي مصدر؛ يُطابَق على طبعة محققة قبل الاعتماد",
                "accessed": ACCESSED}
    if kind == "scholar":
        where = f"{spec['title']} ({spec['page']})" + (f"، {spec['edition']}" if spec["edition"] else "")
        return {"type": "scholarly", "author": spec["author"], "said_by": spec["said_by"], "book": spec["title"],
                "page": spec["page"], "citation": f"{spec['author']}، {where}", "text": spec["text"], "url": spec["url"],
                "edition_note": "منقول من صفحته المذكورة دون تشكيل", "accessed": ACCESSED}
    if kind == "tafsir":
        text, app_text = _tafsir_text(spec["tafsir"], spec["ref"])
        quote = HS.excerpt(text, spec["start"], spec["end"])
        letters = lambda x: re.sub(r"[^\w]|[\d٠-٩]", "", HS.normalize(x))  # noqa: E731 - punctuation/numbering differ
        q, app = letters(quote), letters(app_text)
        if q and q in app:
            second_copy = "مطابق"
        else:
            import difflib
            best = 0.0
            step = max(1, len(q) // 4)
            for k in range(0, max(1, len(app) - len(q) + 1), step):
                best = max(best, difflib.SequenceMatcher(None, q, app[k:k + len(q)]).ratio())
            second_copy = f"مطابق مع فروق يسيرة ({best:.0%})" if best >= 0.9 else None
        name = TAFSIR[spec["tafsir"]][2]
        return {"type": "tafsir", "book": name, "ref": spec["ref"], "citation": f"{name}، {QS.citation(spec['ref'])}",
                "text": quote, "url": f"https://quran.com/{spec['ref'].replace(':', '/')}/tafsirs",
                "second_source": f"https://tafsir.app/{TAFSIR[spec['tafsir']][1]}/{spec['ref'].replace(':', '/')}",
                "second_copy": second_copy or "نسخة tafsir.app بلفظ مختلف في هذا الموضع؛ اعتُمد نص quran.com وحده",
                "single_copy": second_copy is None, "accessed": ACCESSED}
    if kind == "fatwa":
        quote = HS.excerpt(_page_text(spec["url"]), spec["start"], spec["end"])
        who = f"{spec['mufti']}، " if spec["mufti"] else ""
        return {"type": "fatwa", "site": spec["site"], "title": spec["title"], "url": spec["url"], "mufti": spec["mufti"],
                "text": quote, "citation": f"{who}{spec['site']}: «{spec['title']}»", "accessed": ACCESSED}
    raise ValueError(kind)


def _render_quote(src: dict) -> str:
    if src["type"] == "quran":
        return f"﴿{src['text']}﴾ [{src['citation']}]"
    if src["type"] == "hadith":
        lead = f"عن {src['narrator']} رضي الله عنه، " if src["narrator"] else ""
        return f"{lead}قال رسول الله ﷺ: «{src['text']}» [{src['citation']}، {src['grade']}]"
    if src["type"] == "tafsir":
        return f"جاء في {src['book']}: «{src['text']}»"
    if src["type"] == "scholarly" and src.get("said_by"):
        if src["said_by"] != src["author"]:
            return f"نقل {src['author']} رحمه الله عن {src['said_by']}: «{src['text']}» [{src['book']}، {src['page']}]"
        return f"قال {src['author']} رحمه الله: «{src['text']}» [{src['book']}، {src['page']}]"
    if src["type"] == "scholarly":
        return f"قال {src['author']} رحمه الله: «{src['text']}» [{src['book']}]"
    if src["type"] == "fatwa":
        return f"{src['citation']}: «{src['text']}»"
    return f"[{src['citation']}]"


def build_record(rec: dict, rejected: list) -> dict | None:
    sources = []
    for spec in rec.get("sources", []):
        try:
            sources.append(resolve(spec))
        except Rejected as why:
            rejected.append({"record": rec["id"], "spec": spec, "reason": str(why)})
            return None
    try:
        return _assemble(rec, sources)
    except ValueError as why:  # a dhikr or dua span that does not occur in its source
        rejected.append({"record": rec["id"], "spec": "span", "reason": str(why)})
        return None


def _assemble(rec: dict, sources: list) -> dict:
    if "dhikr" in rec:  # (source index, start phrase, end phrase): the recited words, cut from the source
        spans = rec["dhikr"] if isinstance(rec["dhikr"], list) else [rec["dhikr"]]
        parts = [HS.excerpt(sources[i]["text"], a, b) if a else sources[i]["text"] for i, a, b in spans]
        rec = dict(rec, arabic_text="\n".join(parts))
    if "dua_span" in rec:  # a ma'thur supplication cut from one of the record's sources
        i, a, b = rec["dua_span"]
        rec = dict(rec, dua=HS.excerpt(sources[i]["text"], a, b) if a else sources[i]["text"], dua_type="ma'thur",
                   dua_source=sources[i]["citation"])
    full = rec.get("full_post", "")
    if "{dua_line}" in full:
        if rec.get("dua_type") == "ma'thur":
            line = f"دعاء مأثور ({rec['dua_source']}): «{rec['dua']}»"
        else:
            rec = dict(rec, dua_type="content_authored")
            line = f"دعاء مقترح: «{rec['dua']}»"
        full = full.replace("{dua_line}", line)
    for i, src in enumerate(sources):
        full = full.replace("{s%d}" % i, _render_quote(src))
        full = full.replace("{q%d}" % i, "«" + src.get("text", src.get("summary", "")) + "»")
    out = {
        "id": rec["id"], "language": "ar", "category": rec["category"], "content_type": rec["content_type"],
        "title": rec["title"],
        "notification_title": rec.get("notification_title", ""),
        "notification_short": rec.get("notification_short", ""),
        "notification_expanded": rec.get("notification_expanded", ""),
        "full_post": full,
        "practical_action": rec.get("practical_action", ""),
        "related_intentions": rec.get("related_intentions", []),
        "related_allah_names": rec.get("related_allah_names", []),
        "related_posts": rec.get("related_posts", []),
        "related_prayer_stages": rec.get("related_prayer_stages", []),
        "eligible_notification_events": rec.get("events", []),
        "prayers": rec.get("prayers", []),
        "sources": sources,
        "authenticity": rec.get("authenticity") or _authenticity(rec["content_type"], sources),
        "review_status": "pending", "reviewer": None, "reviewed_at": None, "enabled": False,
    }
    for extra in ("arabic_text", "meaning", "count", "count_note", "occasion", "narration_note", "hisn_ref",
                  "name", "vocalized", "meaning_short", "meaning_detail", "worship_by_name", "effect", "in_prayer",
                  "in_dua", "in_work", "dua", "dua_type", "dua_source", "variations", "contexts", "slots", "name_id",
                  "quote", "quote_by"):
        if extra in rec:
            out[extra] = rec[extra]
    if out["content_type"] not in CONTENT_TYPES:
        raise SystemExit(f"{rec['id']}: unknown content_type {out['content_type']}")
    return out


def _authenticity(ctype: str, sources: list) -> str:
    if ctype in ("educational_reflection", "suggested_intention", "practical_advice"):
        return "كلام تحريري مبني على الأدلة المذكورة، وليس نصًا شرعيًا"
    grades = [s.get("grade") for s in sources if s["type"] == "hadith"]
    if ctype == "hadith":
        return "، ".join(g for g in grades if g) or "—"
    if ctype == "quran":
        return "قرآن كريم"
    return "منقول بنصه من المصدر المذكور"


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)
    rejected: list = []
    held: list = []
    lib_dir = HERE / "library"
    only = set(sys.argv[sys.argv.index("--only") + 1].split(",")) if "--only" in sys.argv else None
    for path in sorted(lib_dir.glob("*.py")):
        if path.name.startswith("_") or (only and path.stem not in only):
            continue
        mod = importlib.import_module(f"library.{path.stem}")
        if getattr(mod, "RAW", False):
            built = mod.RECORDS
        else:
            built = [r for r in (build_record(rec, rejected) for rec in mod.RECORDS) if r is not None]
        target = OUT / f"{mod.FILE}.json"
        target.write_text(json.dumps(built, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        print(f"{target.relative_to(ROOT)}: {len(built)} records")
        held.extend(getattr(mod, "HELD", []))
    if only:
        for r in rejected:
            print("rejected:", r["record"], r["reason"])
        return 1 if rejected else 0
    (OUT / "rejected.json").write_text(json.dumps(rejected, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    (OUT / "held_for_review.json").write_text(json.dumps(held, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"held for review: {len(held)}")
    print(f"rejected: {len(rejected)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
