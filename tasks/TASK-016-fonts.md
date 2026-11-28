# TASK-016 — Arabic UI font + Quran font bundling

- **Epic:** E01 · **Phase:** 1 · **Priority:** P1 · **Status:** tasks · **Depends on:** TASK-002 · **Est:** S/M

## Why
Arabic-first app needs a proper Arabic UI font and a correct Quran text font. The
foundation uses `FontFamily.Default` as a placeholder.

## Scope
- Bundle **IBM Plex Sans Arabic** or **Tajawal** (verify license permits bundling;
  both are OFL — include the license file) under `res/font/`. Build a `FontFamily` and
  set it as `WaUiFontFamily` in `Type.kt` (single-point swap; all styles already route
  through it).
- Bundle a reliable **Quran text font** (e.g. a verified Uthmani/Hafs font — check
  license) for Quranic text ONLY. Add a separate `QuranFontFamily`. Never use a UI font
  for Quran glyphs.
- Verify glyph rendering (tashkeel, ligatures) in a preview/screenshot.

## Files
- `app/src/main/res/font/*.ttf` + `*_license.txt`, edit `Type.kt`, add
  `core/designsystem/theme/QuranType.kt`.

## Acceptance criteria
- [ ] UI renders in the Arabic font; Quran sample renders correctly in the Quran font.
- [ ] Font licenses included; no license violation.
- [ ] APK size impact noted; CI green.

## Work Log
- (empty)
