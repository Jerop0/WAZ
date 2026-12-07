# Official Madinah Mushaf — source and verification report

Date: 2026-12-07. Package edition: `kfgqpc-madinah-hafs-1441-v1`.

## 1. Source

| Item | Value |
|---|---|
| Publisher | King Fahd Glorious Quran Printing Complex (مجمع الملك فهد لطباعة المصحف الشريف), Al-Madinah |
| Edition | مصحف المدينة النبوية — النسخة الرقمية (برواية حفص), AI vector format |
| Narration | Hafs 'an 'Asim (رواية حفص عن عاصم) |
| Official page | https://qurancomplex.gov.sa/mushaf-printing ("مصحف المدينة النبوية لأعمال الطباعة") |
| Download | https://qurancomplex.gov.sa/files/downloads/1441-mushaf-hafs-ai.zip |
| Release identity | `1441-mushaf-hafs-ai`: 604 files `NNN___Hafs39__DM.ai` (Hafs, v39, one PDF-compatible vector page each); server `Last-Modified: 16 Nov 2026`, ETag `W/"1a743d54-1a1e4442e60"` |
| Archive size | 443,825,492 bytes (the page lists "423.3 MB" = MiB) |
| Published SHA-256 | `C2FA8D93A7C4F689B58EB32756E1AE56CD1B7CE4826F63E09723BE8B092224FB` (shown next to that download link) |
| Calculated SHA-256 | `c2fa8d93a7c4f689b58eb32756e1ae56cd1b7ce4826f63e09723be8b092224fb` — **match** |
| Source artifact | kept unmodified on the staging server outside the web root |

**The two checksums in the brief.** `dm.qurancomplex.gov.sa` now redirects (HTTP 301) to
`qurancomplex.gov.sa`; its old listing with `280C5D71…9EEF` is no longer served, and that value appears
nowhere on the current official pages. The only current official listing is the one above, and the
downloaded file matches it exactly. `280C5D71…` was not used.

**Usage terms** (section «حقوق الاستخدام» of the official page): the complete digital copy of the Madinah
Mushaf may be used free of charge for personal and institutional work, printing, publishing, websites,
**computer programs** and other uses, inside and outside Saudi Arabia; the Complex is not responsible for
technical or programming errors arising from use. The Quran text itself is never modified (cf. the
republished licence at https://github.com/MushafAlMadinahVector/MushafAlMadinahVector/blob/main/LICENSE).

**Attribution shown in the app** (download screen and «المصدر» in the reader):
«مصحف المدينة النبوية — مجمع الملك فهد لطباعة المصحف الشريف، المدينة المنورة، رواية حفص عن عاصم.» It also
states that the app is not affiliated with and does not represent the Complex.

## 2. Page preparation

The archive's pages are outlined vector art: there is no text layer, so no text can be extracted or
altered. `tools/build_mushaf_package.py` refuses to run unless the archive hash equals the published
value. It reads each member straight from the zip, rasterises the **whole page (full MediaBox, no crop)**
with `pdftoppm` at 300 dpi (1595 × 2280 px), downscales it to **1440 × 2058 px** (aspect ratio kept,
never upscaled), and saves it as WebP q78. No drawing, removal or repositioning takes place. Each page
records the SHA-256 of its source member and of the produced WebP.

| Result | |
|---|---|
| Pages | 604 (001–604, no gaps), one official page per page number |
| Format | WebP, 1440 px wide, 2058 px high |
| Package size | 101,649,884 bytes (≈ 102 MB, 99 MiB on disk) |
| Manifest | `manifest.json`, 248 KB; per-page SHA-256/size, source member hash, verified index |

## 3. Navigation index — derived from the official pages

The page index (first ayah of each page, sura start pages, juz start pages) is **derived from the
official page images** by `tools/verify_mushaf_package.py` and is not copied from any page database:

- Every Madinah page begins at an ayah. Walking pages 1→604 and advancing by the number of verse-end
  markers (green rosettes inside the frame) on each page gives each page's first ayah.
- Checks: the walk ends after exactly **6236** ayat (114:6). The sura boundaries it crosses coincide,
  page by page, with the **114** detected sura heading banners; a single miscounted marker would push a
  boundary off its banner.
- Juz start pages: the page holding each juz's first ayah. Each has a margin ornament, and all 30
  «الجزء N» ornaments were **read by eye** on their pages: 1, 22, 42, 62, 82, 102, 121, 142, 162, 182,
  201, 222, 242, 262, 282, 302, 322, 342, 362, 382, 402, 422, 442, 462, 482, 502, 522, 542, 562, 582.
- Pages 1–2 (decorative opening layout) were checked by eye: page 1 is al-Fatiha 1–7, with the
  Bismillah numbered as ayah 1. Page 2 is al-Baqarah 1–5 under one unnumbered Bismillah.

**The Tanzil page index does not match this edition on 25 pages.** These are pages 121–123, 145,
532–534, 565, 568, 570, 576, 584, 586 and 588–600; for example, page 598 begins at 96:13 (Tanzil gives
97:1). On every one of the 25 pages the first verse marker / opening words were read on the official
image, and each confirmed the derived value (e.g. 5:78, 55:19, 80:41, 96:13, 98:6, 100:6). The
previous build, which used the Tanzil index, would have opened the wrong page for these. Tanzil also
gives 3:93 for juz 4; the official page 62 begins with 3:92 under «الجزء الرابع» (same page either way).

The verifier's result was **PASS**. It counted 6236 verse markers and 114 sura banners, found all
604 pages with matching hashes and found no failures.

## 4. Bismillah

The app renders nothing but the page image: no text, font, overlay or added Bismillah. Checked on the
official images:

- Al-Fatiha (p1): Bismillah as numbered ayah 1.
- Al-Baqarah (p2): one Bismillah.
- At-Tawbah (p187): banner, no Bismillah, 9:1 directly.
- Al-Mu'minun (p342): banner, one Bismillah, then 23:1–17 with 17 markers; header «الجزء الثامن عشر» /
  «سورة المؤمنون», page number ٣٤٢.

The duplicated Bismillah of the old text reader cannot occur, because that reader and its text no
longer exist.

## 5. Delivery and offline status

| Check | Status |
|---|---|
| Package staged on the VPS (`/srv/wadhakkir/mushaf/<edition>/`, outside the web root, read-only API) | DONE |
| Backend release with `GET /api/v1/mushaf/{edition}/manifest` and `/pages/NNN.webp` deployed | DEPLOYED |
| All 604 pages downloaded over the public HTTPS URL and matched against the hashes pinned in the APK | VERIFIED (server side, scripted) |
| Android install: downloads all 604 pages, verifies each against the pinned manifest, resumes, then marks offline-ready | IMPLEMENTED, JVM-TESTED — CI pending |
| Reading all pages on a phone with the network disabled | **NOT VERIFIED — requires the phone check** |

The Mushaf must **not** be called fully offline on a device until the phone check is done: install,
let all 604 pages verify, enable airplane mode, then open and turn pages, including 1, 2, 187, 342
and 604.

## 6. User data

Database v22 drops only the seeded `quran_ayah` text table (app content, never user data); a
real-SQLite migration test covers this. Ayah bookmarks (`quran_bookmark`) are kept unchanged and shown
on their verified official page; any reference the index cannot place is kept and listed as a
recoverable sura:aya. The text reader's last-read ayah is moved once onto its verified page, but only
if the Mushaf has no position yet. Page bookmarks and preferred-ayah notification choices are kept.

## 7. Performance design

- **Decoding:** only the visible page and one neighbour on each side are composed. Pages are decoded
  on `Dispatchers.IO` at their native 1440 px (sharp when zoomed) into an LRU bounded by bytes
  (≤ 1/8 of the heap, at most 64 MB, roughly 5 pages).
- **Downloading:** download and verification run in WorkManager and never on the main thread.
- **Gestures:** pinch / double-tap zoom up to 5×; while zoomed the pager is locked and one finger pans.
- **Page direction:** the layout direction is forced right-to-left, so page N+1 lies to the left and
  the reader swipes rightwards to advance.

Device memory, smoothness and page-turn feel are **NOT VERIFIED** and need the phone check.

## 8. Updating the package in future

1. Download the official archive and compare its SHA-256 with the value published beside the link.
2. `build_mushaf_package.py ARCHIVE OUT/<new-edition> --expected-sha256 <published>` (set `EDITION`).
3. `verify_mushaf_package.py OUT/<new-edition> --write-index --sheets SHEETS`; it must report PASS.
   Then review the sheets: the opening pages, the 30 juz ornaments, and every page that differs from
   Tanzil.
4. Copy `pages/`, `manifest.json` and `verification.json` to `/srv/wadhakkir/mushaf/<new-edition>/`.
5. Replace `app/src/main/assets/quran/mushaf_manifest.json` with the new manifest and update
   `MushafIndexTest`. The app pins the edition, so a new edition reaches users only through an app
   update. It then downloads the new pages once and removes the old edition's folder.
