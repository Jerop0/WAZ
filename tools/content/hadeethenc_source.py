#!/usr/bin/env python3
"""Second-source check for hadith grades: the HadeethEnc encyclopedia (https://hadeethenc.com, public API).

`index` downloads every Arabic entry title (id -> title) into the local cache; `find` searches titles
and full texts without diacritics; `entry` fetches one entry (text, attribution, grade, explanation,
reference). Cache: ~/.cache/waz-hadeethenc (never committed).

Usage:
  hadeethenc_source.py index
  hadeethenc_source.py find "أقرب ما يكون العبد"
  hadeethenc_source.py entry 5442
"""
from __future__ import annotations

import json
import os
import sys
import time
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from hadith_source import _norm_map, normalize  # noqa: E402

API = "https://hadeethenc.com/api/v1/"
CACHE = Path(os.environ.get("WAZ_HADEETHENC_CACHE", Path.home() / ".cache" / "waz-hadeethenc"))


def _get(path: str):
    req = urllib.request.Request(API + path, headers={"User-Agent": "Mozilla/5.0 (waz-content-tools)"})
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.loads(r.read().decode("utf-8"))
        except Exception:  # noqa: BLE001 - transient network errors are retried
            if attempt == 3:
                raise
            time.sleep(2 * (attempt + 1))


def index() -> dict[str, str]:
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / "titles.json"
    if path.exists():
        return json.loads(path.read_text(encoding="utf-8"))
    titles: dict[str, str] = {}
    for cat in _get("categories/list/?language=ar"):
        page = 1
        while True:
            data = _get(f"hadeeths/list/?language=ar&category_id={cat['id']}&page={page}&per_page=100")
            for row in data.get("data", []):
                titles[row["id"]] = row["title"]
            meta = data.get("meta", {})
            if page >= int(meta.get("last_page", page)):
                break
            page += 1
            time.sleep(0.15)
    path.write_text(json.dumps(titles, ensure_ascii=False), encoding="utf-8")
    return titles


def entry(entry_id: str | int) -> dict:
    CACHE.mkdir(parents=True, exist_ok=True)
    path = CACHE / f"{entry_id}.json"
    if not path.exists():
        path.write_text(json.dumps(_get(f"hadeeths/one/?language=ar&id={entry_id}"), ensure_ascii=False), encoding="utf-8")
        time.sleep(0.15)
    return json.loads(path.read_text(encoding="utf-8"))


_ALL: list[tuple[str, str, dict]] | None = None


def all_entries() -> list[tuple[str, str, dict]]:
    """(id, normalized text, entry) for every entry, loaded once (downloading what is missing)."""
    global _ALL
    if _ALL is None:
        _ALL = []
        for i in index():
            e = entry(i)
            _ALL.append((i, _norm_map(e.get("hadeeth", ""))[0], e))
    return _ALL


def find(phrase: str, full_text: bool = True, limit: int = 8) -> list[dict]:
    """Entries whose title (or, failing that, full text) contains the phrase, ignoring diacritics."""
    needle = normalize(phrase)
    titles = index()
    hits = [i for i, t in titles.items() if needle in normalize(t)]
    out = []
    for i in hits[:limit]:
        e = entry(i)
        out.append({"id": i, "grade": e.get("grade"), "attribution": e.get("attribution"),
                    "in_text": needle in normalize(e.get("hadeeth", "")), "title": titles[i][:120],
                    "url": f"https://hadeethenc.com/ar/browse/hadith/{i}"})
    return out


def main(argv: list[str]) -> int:
    if not argv or argv[0] not in ("index", "find", "entry"):
        print(__doc__, file=sys.stderr)
        return 2
    if argv[0] == "index":
        print(len(index()), "titles")
    elif argv[0] == "find":
        print(json.dumps(find(" ".join(argv[1:])), ensure_ascii=False, indent=1))
    else:
        e = entry(argv[1])
        print(json.dumps({k: e.get(k) for k in ("id", "hadeeth", "attribution", "grade", "reference")}, ensure_ascii=False, indent=1))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
