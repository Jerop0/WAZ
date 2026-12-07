#!/usr/bin/env python3
"""Verify a built Mushaf package and derive its navigation index from the OFFICIAL page images.

The KFGQPC pages carry no text layer (every glyph is an outline), so everything is measured on the
shipped WebP pages themselves:

  integrity   604 pages numbered 001..604 with no gaps, each matching its manifest SHA-256 and size,
              one common width.
  ayah index  every Madinah page begins at an ayah, so walking the pages in order and advancing by the
              number of verse-end markers (the green rosettes inside the text frame) gives the first
              sura:aya of every page. The walk must end exactly after 6236 ayat (114:6), and the sura
              boundaries it crosses must coincide, page by page, with the detected sura heading banners
              (114 in total). A miscounted marker would shift a sura boundary off its banner.
  juz index   the page of each juz's first ayah; each must carry a margin ornament (the "الجزء N"
              ornament is confirmed by eye on the generated juz sheet).
  cross-check differences from Tanzil's page index are listed (and must be confirmed by eye on the
              generated diff sheet: the first verse marker on each listed page is its first ayah).

Pages 1 and 2 use the decorative opening layout; their content (1:1-7, 2:1-5, one banner each) is
fixed below and confirmed by eye on the opening sheet.

Writes verification.json; with --write-index also writes the derived index into manifest.json.
Exits 1 on any failure. Requires numpy, scipy, Pillow.

Usage: verify_mushaf_package.py PACKAGE_DIR [--sheets DIR] [--write-index] [--jobs 4]
"""
import argparse
import concurrent.futures
import hashlib
import json
import os
import re
import sys

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

PAGE_COUNT = 604
AYAH_TOTAL = 6236
GREEN = (191, 232, 193)
# Opening pages (decorative layout): (sura banners, verse markers), confirmed visually.
OPENING = {1: (1, 7), 2: (1, 5)}


def runs(mask, minlen=1):
    lab, _ = ndimage.label(mask)
    return [(s[0].start, s[0].stop) for s in ndimage.find_objects(lab) if s[0].stop - s[0].start >= minlen]


def analyse(path):
    """(sura banners, verse markers, margin ornaments) of one framed page."""
    a = np.asarray(Image.open(path).convert("RGB")).astype(np.int16)
    green = (abs(a[..., 0] - GREEN[0]) < 30) & (abs(a[..., 1] - GREEN[1]) < 30) & (abs(a[..., 2] - GREEN[2]) < 30)
    col_runs = runs(green.mean(0) > 0.6, 3)
    row_runs = runs(green.mean(1) > 0.6, 3)
    x0, x1, y0, y1 = col_runs[0][1], col_runs[-1][0], row_runs[0][1], row_runs[-1][0]

    inner = green[y0 + 4:y1 - 4, x0 + 4:x1 - 4]
    w = inner.shape[1]
    edge = int(w * 0.12)
    band = (inner[:, 6:edge].mean(1) > 0.85) & (inner[:, w - edge:w - 6].mean(1) > 0.85)
    banners = runs(band, 30)

    markers = inner.copy()
    for s, t in banners:
        markers[max(0, s - 20):t + 20, :] = False
    markers = ndimage.binary_opening(markers, iterations=2)
    lab, n = ndimage.label(markers)
    count = 0
    if n:
        areas = ndimage.sum(markers, lab, range(1, n + 1))
        for area, o in zip(areas, ndimage.find_objects(lab)):
            h, ww = o[0].stop - o[0].start, o[1].stop - o[1].start
            if area >= 150:
                if not (1200 <= area <= 3200 and 40 <= h <= 85 and 30 <= ww <= 70):
                    raise ValueError("unexpected green shape %dx%d area %d" % (ww, h, area))
                count += 1

    # Margin ornaments: tall green shapes outside the frame (rub'/hizb/juz marks).
    margin = green.copy()
    margin[:, col_runs[0][0] - 2:col_runs[-1][1] + 2] = False
    lab, n = ndimage.label(margin)
    ornaments = sum(1 for o in ndimage.find_objects(lab) if o[0].stop - o[0].start >= 80) if n else 0
    return len(banners), count, ornaments


def _job(args):
    n, path = args
    try:
        return n, analyse(path), None
    except Exception as e:  # noqa: BLE001 - reported as a failure
        return n, None, str(e)


def sha256(path):
    with open(path, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def tanzil_block(js, name):
    m = re.search(r"QuranData\." + name + r"\s*=\s*\[(.*?)\];", js, re.S)
    rows = [[int(x) for x in re.findall(r"\d+", r)] for r in re.findall(r"\[([^\[\]]*)\]", m.group(1))]
    return [r for r in rows if len(r) >= 2]


def page_of(index, sura, aya):
    result = 1
    for i, first in enumerate(index):
        if tuple(first) <= (sura, aya):
            result = i + 1
        else:
            break
    return result


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("package")
    ap.add_argument("--sheets")
    ap.add_argument("--write-index", action="store_true")
    ap.add_argument("--jobs", type=int, default=os.cpu_count() or 2)
    args = ap.parse_args()
    root = os.path.abspath(args.package)
    manifest_path = os.path.join(root, "manifest.json")
    m = json.load(open(manifest_path, encoding="utf-8"))
    failures = []

    # Integrity.
    pages = m["pages"]
    if m["pageCount"] != PAGE_COUNT or [p["page"] for p in pages] != list(range(1, PAGE_COUNT + 1)):
        failures.append("page list is not exactly 1..604")
    on_disk = sorted(f for f in os.listdir(os.path.join(root, "pages")) if f.endswith(".webp"))
    if on_disk != ["%03d.webp" % n for n in range(1, PAGE_COUNT + 1)]:
        failures.append("pages/ does not contain exactly 001..604.webp")
    for p in pages:
        f = os.path.join(root, p["file"])
        if os.path.getsize(f) != p["bytes"] or sha256(f) != p["sha256"]:
            failures.append("hash/size mismatch on page %d" % p["page"])
    widths = sorted({p["width"] for p in pages})
    if len(widths) != 1:
        failures.append("pages differ in width: %s" % widths)

    counts = m["suraAyahCounts"]
    if len(counts) != 114 or sum(counts) != AYAH_TOTAL:
        failures.append("sura ayah counts do not total 6236")

    # Measure every framed page.
    measured = {n: (OPENING[n][0], OPENING[n][1], 0) for n in OPENING}
    jobs = [(n, os.path.join(root, "pages/%03d.webp" % n)) for n in range(1, PAGE_COUNT + 1) if n not in OPENING]
    with concurrent.futures.ProcessPoolExecutor(max_workers=args.jobs) as pool:
        for n, result, err in pool.map(_job, jobs):
            if err:
                failures.append("page %d could not be analysed: %s" % (n, err))
            else:
                measured[n] = result

    # Derive the index: walk the pages, advancing by the markers on each.
    index, sura_start_pages = [], {}
    sura, aya = 1, 1
    for n in range(1, PAGE_COUNT + 1):
        banners, markers, _ = measured.get(n, (0, 0, 0))
        index.append([sura, aya])
        starts = 0
        if aya == 1 and sura <= 114:
            starts += 1
            sura_start_pages[sura] = n
        left = markers
        while left > 0 and sura <= 114:
            remaining = counts[sura - 1] - aya + 1
            if left >= remaining:
                left -= remaining
                sura, aya = sura + 1, 1
                if left > 0:
                    starts += 1
                    sura_start_pages[sura] = n
            else:
                aya += left
                left = 0
        if left:
            failures.append("page %d: more verse markers than ayat remain" % n)
        if starts != banners:
            failures.append("page %d: %d sura banners but the marker walk starts %d suras" % (n, banners, starts))
    if (sura, aya) != (115, 1):
        failures.append("marker walk ends at %d:%d instead of after 114:6" % (sura, aya))
    if sorted(sura_start_pages) != list(range(1, 115)):
        failures.append("not every sura start was located")

    # Juz: the page of each juz's first ayah must carry a margin ornament.
    js = open(os.path.join(root, "quran-data.js"), encoding="utf-8").read()
    juz_ayat = tanzil_block(js, "Juz")[:30]
    juz_pages = [page_of(index, s, a) for s, a in juz_ayat]
    for j, p in enumerate(juz_pages, start=1):
        if p not in OPENING and measured.get(p, (0, 0, 0))[2] < 1:
            failures.append("juz %d: page %d has no margin ornament" % (j, p))
    if juz_pages != sorted(juz_pages) or len(set(juz_pages)) != 30:
        failures.append("juz pages not strictly increasing: %s" % juz_pages)

    tanzil_pages = tanzil_block(js, "Page")[:PAGE_COUNT]
    differences = [{"page": i + 1, "official": index[i], "tanzil": tanzil_pages[i]}
                   for i in range(PAGE_COUNT) if list(tanzil_pages[i][:2]) != index[i]]

    report = {
        "edition": m["edition"],
        "archiveSha256": m["source"]["archiveSha256"],
        "publishedSha256": m["source"]["publishedSha256"],
        "pageCount": len(pages),
        "totalBytes": m["totalBytes"],
        "pageWidth": widths,
        "verseMarkersCounted": sum(v[1] for v in measured.values()),
        "suraBannersCounted": sum(v[0] for v in measured.values()),
        "suraStartPages": [sura_start_pages.get(s) for s in range(1, 115)],
        "juzStartPages": juz_pages,
        "openingPagesFixed": {str(k): {"banners": v[0], "markers": v[1]} for k, v in OPENING.items()},
        "differencesFromTanzilPageIndex": differences,
        "failures": failures,
        "result": "PASS" if not failures else "FAIL",
    }
    with open(os.path.join(root, "verification.json"), "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=1)
    summary = {k: v for k, v in report.items() if k not in ("failures", "differencesFromTanzilPageIndex", "suraStartPages")}
    summary["differencesFromTanzil"] = [d["page"] for d in differences]
    print(json.dumps(summary, ensure_ascii=False))
    for msg in failures[:60]:
        print("FAIL", msg)

    if not failures and args.write_index:
        for p, first in zip(m["pages"], index):
            p["firstSura"], p["firstAya"] = first
        m["suraStartPages"] = report["suraStartPages"]
        m["juzStartPages"] = juz_pages
        m["navigation"] = {
            "pageIndex": "derived from the official page images (verse markers + sura banners) by "
                         "tools/verify_mushaf_package.py; juz pages confirmed by the margin juz ornaments",
            "inputs": m["navigation"].get("inputs"),
            "differsFromTanzilOnPages": [d["page"] for d in differences],
        }
        with open(manifest_path + ".part", "w", encoding="utf-8") as f:
            json.dump(m, f, ensure_ascii=False, indent=1)
        os.replace(manifest_path + ".part", manifest_path)
        print("index written to manifest.json")

    if args.sheets:
        write_sheets(root, args.sheets, index, juz_pages, [d["page"] for d in differences])
    sys.exit(0 if not failures else 1)


def write_sheets(root, out, index, juz_pages, diff_pages):
    """Contact sheets for the visual checks: opening pages, juz ornaments, Tanzil differences, sura starts."""
    os.makedirs(out, exist_ok=True)
    page = lambda n: Image.open(os.path.join(root, "pages/%03d.webp" % n)).convert("RGB")  # noqa: E731
    sheet = Image.new("RGB", (1440, 1029), "white")
    for i, n in enumerate((2, 1)):
        sheet.paste(page(n).resize((720, 1029)), (720 * i, 0))
    sheet.save(os.path.join(out, "opening_pages.png"))
    for k in range(0, len(juz_pages), 15):
        sheet = Image.new("RGB", (15 * 200, 1060), "white")
        d = ImageDraw.Draw(sheet)
        for i, n in enumerate(juz_pages[k:k + 15]):
            im = page(n)
            strip = im.crop((0, 0, 290, im.size[1])) if n % 2 == 0 else im.crop((im.size[0] - 290, 0, im.size[0], im.size[1]))
            sheet.paste(strip.resize((200, round(strip.size[1] * 200 / 290))).crop((0, 0, 200, 1030)), (i * 200, 30))
            d.text((i * 200 + 50, 8), "p%d juz %d" % (n, k + i + 1), fill="black")
        sheet.save(os.path.join(out, "juz_%02d.png" % (k // 15 + 1)))
    for k in range(0, len(diff_pages), 5):
        sheet = Image.new("RGB", (1440, 1500), "white")
        d = ImageDraw.Draw(sheet)
        for i, n in enumerate(diff_pages[k:k + 5]):
            sheet.paste(page(n).crop((0, 120, 1440, 420)), (0, 300 * i))
            d.rectangle((0, 300 * i, 330, 300 * i + 34), fill="black")
            d.text((6, 300 * i + 8), "p%d first %d:%d" % (n, *index[n - 1]), fill="white")
        sheet.resize((960, 1000)).save(os.path.join(out, "tanzil_diff_%02d.png" % (k // 5 + 1)))


if __name__ == "__main__":
    main()
