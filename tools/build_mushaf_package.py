#!/usr/bin/env python3
"""Build WADHAKKIR's offline 604-page Madinah Mushaf package (Hafs) from the OFFICIAL KFGQPC archive.

Source (the only accepted page source):
  King Fahd Glorious Quran Printing Complex, "مصحف المدينة النبوية لأعمال الطباعة"
  page https://qurancomplex.gov.sa/mushaf-printing  ("النسخة الرقمية (برواية حفص)", AI vectors)
  file https://qurancomplex.gov.sa/files/downloads/1441-mushaf-hafs-ai.zip
  The archive holds 604 single-page vector files "1441-mushaf-hafs-ai/NNN___Hafs39__DM.ai".
  The build refuses to run unless the archive's SHA-256 equals --expected-sha256 (the value published
  next to the download link). Usage rights: free use including websites and computer programs; the
  Complex is not responsible for technical errors arising from use. The Quran text is not modified.

Processing is a display-format conversion only: each page is rasterised whole (full MediaBox, no
cropping, no edits, aspect ratio kept) at RENDER_DPI, downscaled (never upscaled) to WIDTH px and saved
as WebP. Nothing is drawn, removed or re-positioned.

Navigation is NOT taken from any external page database. The build only records two standard
inputs from Tanzil "Quran Metadata 1.0" (https://tanzil.net/res/text/metadata/quran-data.js, CC BY 3.0):
the ayah count of each sura (Hafs/Kufan, 6236) and the ayah at which each juz begins. The page index
(first sura:aya of every page, sura and juz start pages) is then DERIVED from the official page images
by tools/verify_mushaf_package.py --write-index. (Tanzil's own page index disagrees with this official
edition on 25 pages, e.g. page 598 begins at 96:13, so it is deliberately not used.)

Output (OUT_DIR):
  pages/NNN.webp   one official page per page number
  manifest.json    edition, provenance, per-page sha256/bytes/size + source member sha256 (no index yet)

Requires: pdftoppm (poppler-utils) and Pillow with WebP. Idempotent: a page already built from the
same source member with the recorded hash is kept.

Usage: build_mushaf_package.py ARCHIVE.zip OUT_DIR --expected-sha256 HEX [--jobs 4]
"""
import argparse
import concurrent.futures
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import urllib.request
import zipfile

OFFICIAL_PAGE = "https://qurancomplex.gov.sa/mushaf-printing"
OFFICIAL_FILE = "https://qurancomplex.gov.sa/files/downloads/1441-mushaf-hafs-ai.zip"
RELEASE = "1441-mushaf-hafs-ai (Hafs39__DM page files)"
EDITION = "kfgqpc-madinah-hafs-1441-v1"
PAGE_COUNT = 604
MEMBER = re.compile(r"^1441-mushaf-hafs-ai/(\d{3})___Hafs39__DM\.ai$")
WIDTH = 1440
QUALITY = 78
RENDER_DPI = 300
TANZIL_META = "https://tanzil.net/res/text/metadata/quran-data.js"


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def tanzil_metadata(cache_dir):
    path = os.path.join(cache_dir, "quran-data.js")
    if not os.path.isfile(path):
        req = urllib.request.Request(TANZIL_META, headers={"User-Agent": "mushaf-package-build"})
        with urllib.request.urlopen(req, timeout=120) as r, open(path + ".part", "wb") as f:
            f.write(r.read())
        os.replace(path + ".part", path)
    js = open(path, encoding="utf-8").read()

    def block(name):
        m = re.search(r"QuranData\." + name + r"\s*=\s*\[(.*?)\];", js, re.S)
        return [[int(x) for x in re.findall(r"\d+", row)] for row in re.findall(r"\[([^\[\]]*)\]", m.group(1))]

    juz = [j for j in block("Juz") if j]               # 31 entries incl. the end marker
    sura_rows = [s for s in block("Sura") if s]        # [start, ayas, order, rukus, ...]
    if len(juz) < 30 or len(sura_rows) < 114:
        sys.exit("unexpected Tanzil metadata shape")
    return juz[:30], [s[1] for s in sura_rows[:114]]


def render(job):
    """Render one source page (bytes) to WebP. Runs in a worker process."""
    key, archive, member, out_webp = job
    from PIL import Image
    with tempfile.TemporaryDirectory() as tmp:
        src = os.path.join(tmp, "page.ai")
        with zipfile.ZipFile(archive) as z, open(src, "wb") as f:
            f.write(z.read(member))
        base = os.path.join(tmp, "p")
        subprocess.run(["pdftoppm", "-r", str(RENDER_DPI), "-png", "-singlefile", src, base], check=True)
        im = Image.open(base + ".png").convert("RGB")
        if im.size[0] < WIDTH:
            raise SystemExit("page %s renders narrower than %d px; refusing to upscale" % (key, WIDTH))
        h = round(im.size[1] * WIDTH / im.size[0])
        im = im.resize((WIDTH, h), Image.LANCZOS)
        im.save(out_webp + ".part", "WEBP", quality=QUALITY, method=6)
        os.replace(out_webp + ".part", out_webp)
        return key, WIDTH, h


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("archive")
    ap.add_argument("out_dir")
    ap.add_argument("--expected-sha256", required=True, help="SHA-256 published next to the official download")
    ap.add_argument("--jobs", type=int, default=os.cpu_count() or 2)
    args = ap.parse_args()

    archive_sha = sha256_file(args.archive)
    if archive_sha.lower() != args.expected_sha256.strip().lower():
        sys.exit("archive SHA-256 %s does not match the published %s; refusing to build" % (archive_sha, args.expected_sha256))
    archive_bytes = os.path.getsize(args.archive)

    out = os.path.abspath(args.out_dir)
    pages_dir = os.path.join(out, "pages")
    os.makedirs(pages_dir, exist_ok=True)
    state_path = os.path.join(out, "_state.json")
    state = json.load(open(state_path)) if os.path.isfile(state_path) else {}

    with zipfile.ZipFile(args.archive) as z:
        members = {}
        for name in z.namelist():
            m = MEMBER.match(name)
            if m:
                members[int(m.group(1))] = name
        if sorted(members) != list(range(1, PAGE_COUNT + 1)):
            sys.exit("archive does not contain exactly pages 001..604")

        jobs, source_info = [], {}
        for n in range(1, PAGE_COUNT + 1):
            key = "%03d" % n
            data = z.read(members[n])
            src_sha = hashlib.sha256(data).hexdigest()
            source_info[key] = (members[n], src_sha, len(data))
            webp = os.path.join(pages_dir, key + ".webp")
            done = state.get(key)
            if done and done["sourceSha256"] == src_sha and os.path.isfile(webp) and sha256_file(webp) == done["sha256"]:
                continue
            jobs.append((key, os.path.abspath(args.archive), members[n], webp))

    with concurrent.futures.ProcessPoolExecutor(max_workers=args.jobs) as pool:
        for key, w, h in pool.map(render, jobs):
            webp = os.path.join(pages_dir, key + ".webp")
            member, src_sha, src_bytes = source_info[key]
            state[key] = {
                "page": int(key), "file": "pages/%s.webp" % key, "sha256": sha256_file(webp),
                "bytes": os.path.getsize(webp), "width": w, "height": h,
                "sourceMember": member, "sourceSha256": src_sha, "sourceBytes": src_bytes,
            }
            with open(state_path + ".part", "w") as f:
                json.dump(state, f)
            os.replace(state_path + ".part", state_path)
            print("page", key, state[key]["bytes"], flush=True)

    if sorted(state) != ["%03d" % n for n in range(1, PAGE_COUNT + 1)]:
        sys.exit("built %d/%d pages; manifest not written" % (len(state), PAGE_COUNT))

    _, sura_ayas = tanzil_metadata(out)  # quran-data.js is kept in OUT_DIR for the verifier
    manifest = {
        "edition": EDITION,
        "titleAr": "مصحف المدينة النبوية — رواية حفص عن عاصم",
        "attributionAr": "مصحف المدينة النبوية — مجمع الملك فهد لطباعة المصحف الشريف، المدينة المنورة، رواية حفص عن عاصم.",
        "pageCount": PAGE_COUNT,
        "source": {
            "publisher": "King Fahd Glorious Quran Printing Complex (KFGQPC), Al-Madinah",
            "narration": "Hafs 'an 'Asim",
            "officialPage": OFFICIAL_PAGE,
            "officialFile": OFFICIAL_FILE,
            "release": RELEASE,
            "archiveBytes": archive_bytes,
            "archiveSha256": archive_sha,
            "publishedSha256": args.expected_sha256.strip().upper(),
            "rights": OFFICIAL_PAGE + "#rights",
            "processing": "whole page rasterised with pdftoppm at %d dpi, downscaled to %d px wide, WebP q%d; "
                          "no cropping, no edits, aspect ratio kept" % (RENDER_DPI, WIDTH, QUALITY),
        },
        "navigation": {"inputs": TANZIL_META + " (sura ayah counts, juz start ayat; CC BY 3.0 Tanzil.net)",
                       "pageIndex": "pending: tools/verify_mushaf_package.py --write-index"},
        "totalBytes": sum(p["bytes"] for p in state.values()),
        "pages": [state["%03d" % n] for n in range(1, PAGE_COUNT + 1)],
        "suraAyahCounts": sura_ayas,
    }
    with open(os.path.join(out, "manifest.json.part"), "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=1)
    os.replace(os.path.join(out, "manifest.json.part"), os.path.join(out, "manifest.json"))
    print("manifest written:", manifest["totalBytes"], "bytes")


if __name__ == "__main__":
    main()
