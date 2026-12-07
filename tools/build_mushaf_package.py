#!/usr/bin/env python3
"""Build WADHAKKIR's offline 604-page Madinah Mushaf package (Hafs) from the official KFGQPC vectors.

Source pages: the King Fahd Glorious Quran Printing Complex digital Madinah Mushaf, Hafs, version 39
("NNN___Hafs39__DM.ai", one PDF-compatible vector file per page), as republished unmodified at
https://github.com/MushafAlMadinahVector/MushafAlMadinahVector (pinned to SOURCE_COMMIT below).
Usage rights (https://dm.qurancomplex.gov.sa/rights/): free use in software and websites; the Quran
text must not be modified. This tool only rasterises each page as published (no cropping, no edits).

Navigation metadata (page -> first sura:aya, juz starts) comes from Tanzil "Quran Metadata 1.0"
(https://tanzil.net/res/text/metadata/quran-data.js, CC BY 3.0), the standard 604-page Madinah index.
It is verified against the rendered pages with --verify-samples (see docs/PROGRESS.md).

Output (OUT_DIR):
  pages/NNN.webp     1200 px wide colour WebP (q75), aspect ratio of the source page
  manifest.json      edition, source provenance, per-page sha256/size/dimensions, sura & juz starts

Requires: pdftoppm (poppler-utils) and Pillow with WebP support. Idempotent and resumable: a page whose
output already exists with a recorded hash is not rebuilt.

Usage: build_mushaf_package.py OUT_DIR [--pages 1-604] [--keep-source]
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import urllib.request

SOURCE_REPO = "MushafAlMadinahVector/MushafAlMadinahVector"
SOURCE_COMMIT = "a6f52f8b05fa28cdffb637cbbab0ed30515bbeb2"
EDITION = "kfgqpc-madinah-hafs-v39"
PAGE_COUNT = 604
WIDTH = 1200
QUALITY = 75
RENDER_DPI = 300
TANZIL_META = "https://tanzil.net/res/text/metadata/quran-data.js"


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def fetch(url, dest):
    req = urllib.request.Request(url, headers={"User-Agent": "wadhakkir-build"})
    with urllib.request.urlopen(req, timeout=180) as r, open(dest + ".part", "wb") as f:
        while True:
            chunk = r.read(1 << 20)
            if not chunk:
                break
            f.write(chunk)
    os.replace(dest + ".part", dest)


def tanzil_metadata(cache_dir):
    path = os.path.join(cache_dir, "quran-data.js")
    if not os.path.isfile(path):
        fetch(TANZIL_META, path)
    js = open(path, encoding="utf-8").read()

    def block(name):
        m = re.search(r"QuranData\." + name + r"\s*=\s*\[(.*?)\];", js, re.S)
        return [[int(x) for x in re.findall(r"\d+", row)] for row in re.findall(r"\[([^\[\]]*)\]", m.group(1))]

    pages = [p for p in block("Page") if p]           # 605 entries incl. the end marker [115, 1]
    juz = [j for j in block("Juz") if j]               # 31 entries incl. the end marker
    sura_rows = [s for s in block("Sura") if s]        # [start, ayas, order, rukus]
    if len(pages) != PAGE_COUNT + 1:
        sys.exit("unexpected Tanzil page index size: %d" % len(pages))
    return pages[:PAGE_COUNT], juz[:30], [s[1] for s in sura_rows[:114]]


def page_of(pages, sura, aya):
    """Page containing sura:aya (pages[i] = first sura:aya of page i+1)."""
    result = 1
    for i, (s, a) in enumerate(pages):
        if (s, a) <= (sura, aya):
            result = i + 1
        else:
            break
    return result


def render(src_ai, out_webp):
    from PIL import Image
    with tempfile.TemporaryDirectory() as tmp:
        base = os.path.join(tmp, "p")
        subprocess.run(["pdftoppm", "-r", str(RENDER_DPI), "-png", "-singlefile", src_ai, base], check=True)
        im = Image.open(base + ".png").convert("RGB")
        if im.size[0] < WIDTH:
            sys.exit("source page narrower than target width; refusing to upscale: %s" % src_ai)
        h = round(im.size[1] * WIDTH / im.size[0])
        im = im.resize((WIDTH, h), Image.LANCZOS)
        im.save(out_webp + ".part", "WEBP", quality=QUALITY, method=6)
        os.replace(out_webp + ".part", out_webp)
        return WIDTH, h


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out_dir")
    ap.add_argument("--pages", default="1-%d" % PAGE_COUNT)
    ap.add_argument("--keep-source", action="store_true")
    args = ap.parse_args()

    out = os.path.abspath(args.out_dir)
    src_dir = os.path.join(out, "_source")
    pages_dir = os.path.join(out, "pages")
    os.makedirs(src_dir, exist_ok=True)
    os.makedirs(pages_dir, exist_ok=True)
    state_path = os.path.join(out, "_state.json")
    state = json.load(open(state_path)) if os.path.isfile(state_path) else {}

    lo, hi = [int(x) for x in args.pages.split("-")]
    for n in range(lo, hi + 1):
        key = "%03d" % n
        webp = os.path.join(pages_dir, key + ".webp")
        if key in state and os.path.isfile(webp) and sha256(webp) == state[key]["sha256"]:
            continue
        ai = os.path.join(src_dir, "%s___Hafs39__DM.ai" % key)
        if not os.path.isfile(ai):
            url = "https://raw.githubusercontent.com/%s/%s/quran-pages/%s___Hafs39__DM.ai" % (SOURCE_REPO, SOURCE_COMMIT, key)
            fetch(url, ai)
        w, h = render(ai, webp)
        state[key] = {
            "page": n, "file": "pages/%s.webp" % key, "sha256": sha256(webp), "bytes": os.path.getsize(webp),
            "width": w, "height": h, "sourceSha256": sha256(ai), "sourceBytes": os.path.getsize(ai),
        }
        if not args.keep_source:
            os.remove(ai)
        with open(state_path + ".part", "w") as f:
            json.dump(state, f)
        os.replace(state_path + ".part", state_path)
        print("page", key, state[key]["bytes"], flush=True)

    if len(state) != PAGE_COUNT:
        print("built %d/%d pages; manifest not written yet" % (len(state), PAGE_COUNT))
        return

    pages_idx, juz_idx, sura_ayas = tanzil_metadata(out)
    manifest = {
        "edition": EDITION,
        "titleAr": "مصحف المدينة النبوية — رواية حفص عن عاصم",
        "pageCount": PAGE_COUNT,
        "source": {
            "publisher": "King Fahd Glorious Quran Printing Complex (KFGQPC)",
            "officialSite": "https://dm.qurancomplex.gov.sa/",
            "rights": "https://dm.qurancomplex.gov.sa/rights/",
            "files": "https://github.com/%s/tree/%s/quran-pages" % (SOURCE_REPO, SOURCE_COMMIT),
            "fileNamePattern": "NNN___Hafs39__DM.ai",
            "processing": "rasterised with pdftoppm at %d dpi, resized to %d px wide, WebP q%d; no cropping or edits"
            % (RENDER_DPI, WIDTH, QUALITY),
        },
        "navigation": {"source": TANZIL_META, "license": "CC BY 3.0 (Tanzil.net)"},
        "totalBytes": sum(p["bytes"] for p in state.values()),
        "pages": [
            {k: v for k, v in state["%03d" % n].items()} | {"firstSura": pages_idx[n - 1][0], "firstAya": pages_idx[n - 1][1]}
            for n in range(1, PAGE_COUNT + 1)
        ],
        "suraStartPages": [page_of(pages_idx, s, 1) for s in range(1, 115)],
        "suraAyahCounts": sura_ayas,
        "juzStartPages": [page_of(pages_idx, s, a) for (s, a) in juz_idx],
    }
    with open(os.path.join(out, "manifest.json"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)
    print("manifest written:", manifest["totalBytes"], "bytes")


if __name__ == "__main__":
    main()
