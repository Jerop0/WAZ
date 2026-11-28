# EPIC-E17 — Religious content data layer (sourced)  (Phase 5, foundational for content)

**Status:** 🧩 epic. **Depends on:** TASK-004. **READ docs/CONTENT_ACCURACY.md FIRST.**

## Goal
A single, strictly-typed content store that keeps Quran, hadith, tafsir, scholarly
explanation, editorial advice, and motivational quotes SEPARATE and sourced.

## Scope
- Room tables: `quran_ayah`, `hadith`, `tafsir`, `editorial_item`, plus a `content_type`
  discriminator wherever content is surfaced. Hadith requires: arabicText, narrator,
  collection, book/hadith number, grading, sourceUrl, reviewedBy, reviewedAt. Quran
  requires exact text + reliable source identity.
- Seed with the 5 verified examples (Bukhari 6412/6464/5027/69, Muslim 2664) — verify
  each against sunnah.com before storing; do not paste from memory.
- An API other features use to fetch a random/dated item of a given type WITH its
  source, so UI can always display attribution.
- Review workflow gate: nothing hadith-typed renders without a verified source. No
  AI-generated hadith/rulings ever.

## Acceptance
Types never blur; every hadith/verse carries its source; seed data verified; a
type-safe fetch API exists; editorial never styled as scripture. Unit-test the type
separation + "no hadith without source" invariant.
