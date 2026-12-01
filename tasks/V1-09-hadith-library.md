# V1-09 — Hadith library (الأحاديث) 🔶

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED (shell — awaiting owner dataset) · **Depends on:** V1-02 · **Est:** L

## Why
Daily hadith on Today + a browsable/searchable library. No hadith exists in the repo yet.

## Scope (code-level)
- **Decision first (🔶):** choose a verified Arabic hadith dataset/provider with text +
  collection + number + grade + license permitting redistribution. Document candidates and
  limitations in this file; do NOT pick one for having an API alone; do NOT invent grades.
- Data: `@Entity("hadith")` { id, collectionAr, numberAr, textAr, gradeAr?, narratorAr?,
  topicId?, sourceAr } + DAO (browse paged, search by text, by id, random-for-day) +
  `HadithRepository` in `AppContainer`. Migration = next version (**v12→v13** if after
  V1-08). Seed from a bundled `assets/hadith/*.json` loaded on first run (offline) once the
  owner supplies the dataset.
- UI: `feature/hadith/ui/HadithListScreen.kt` (browse+search), `HadithDetailScreen.kt`
  (text, collection, number, grade if present, source, related). Route in More.
- Daily hadith: deterministic pick-by-epochDay (like `DailyContent.ayahFor`) feeding the
  Today `HadithOfDayCard` (V1-07).
- Until the dataset is provided: ship the shell + honest empty state; daily card shows a
  neutral "سيتوفر قريبًا" placeholder. Never fabricate.

## DB
Next sequential version. Additive.

## Acceptance
- [ ] Library + search + detail + daily-hadith shell build; loads from bundled dataset when
      present; honest empty states; zero fabricated text/grades. 🔶 Dataset owner-supplied.

## Work Log
- (empty)
