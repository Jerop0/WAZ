# V1-10 — Complete in-app Quran (القرآن) 🔶

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-02 · **Est:** XL

## Why
Provide the full Quran in-app (no external site). Today's "اقرأ في السياق" must open the
in-app reader at the verse. The existing `daily_quran` table only tracks reading progress.

## Scope (code-level)
- **Decision first (🔶):** source the complete Arabic text (114 surahs, 6236 ayat, Hafs
  `uthmani`). RECOMMENDED: bundle a licensed JSON dataset (Tanzil/QUL) at
  `assets/quran/quran_uthmani.json` + surah metadata `assets/quran/surahs.json`; load into
  Room on first run (offline, cached). Alternative: fetch-once-from-API + cache. Verify the
  license permits redistribution. Do NOT scrape, paraphrase, or alter characters.
- Data: `@Entity("quran_ayah")` { surah:Int, ayah:Int, textAr, @PrimaryKey "surah:ayah" } +
  `@Entity("quran_surah")` { number, nameAr, ayahCount, revelationPlaceAr }. DAO (surah list,
  ayat of surah, search). `QuranRepository` + first-run seeding guard (a DataStore flag).
  Migration = next sequential version for the tables.
- UI: `feature/quran/ui/QuranSurahListScreen.kt`, `QuranReaderScreen.kt` (by surah, scroll
  to ayah, correct numbering + surah names, search where supported, source attribution,
  loading/error). Route in More + from the daily ayah ("اقرأ في السياق" → reader at verse).
- Keep existing `daily_quran` progress tracking intact and separate.

## DB
Next sequential version for `quran_ayah`/`quran_surah`. Additive. (Large seed — load from
asset, do not hand-type.)

## Acceptance
- [ ] 114 surahs, correct ordering/numbering/names; reader opens at a given verse; offline
      after first seed; source attributed; text unaltered. 🔶 Dataset/provider owner-decided.

## Work Log
- Source wired: **Al Quran Cloud** (`api.alquran.cloud/v1`, edition `quran-uthmani`) — the
  same provider the `/server` game_quran module uses for its translations. Here we take the
  Arabic text + Arabic surah names that module skipped. `tools/build_quran_assets.py` fetches
  and writes `assets/quran/surahs.json` + `quran_uthmani.json` (114 surahs / 6236 ayat,
  verbatim; BOM stripped, canonical names). `QuranSeeder` loads them into Room on first launch
  (offline thereafter). Reader + surah list live; the daily ayah opens the reader at the verse.
- Optional extras from the same provider (not built): 4 translations (en/pl/sv/pt) and per-ayah
  recitation audio (audio.qurancdn.com, Ogg). Add if/when wanted.
