# V1-08 — Daily self-accountability data (حاسب نفسك)

- **Epic:** V1 · **Priority:** P0 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-02 (for version ordering) · **Est:** M

## Why
Persist the user's explicit daily marks: 5 prayers + 5 worship items. Per-day rows; new day
= fresh; history preserved; never inferred from opening a screen.

## Scope (code-level)
- **Prayers:** reuse the existing `prayer_time` table + `PrayerRepository.setDone(...)`
  (fajr/dhuhr/asr/maghrib/isha booleans already exist, per-day, user-marked). Do not
  duplicate.
- **Adhkar/Quran self-accountability:** new entity
  `@Entity("daily_accountability") { @PrimaryKey dateEpochDay:Long; wirdAdhkar, morningAdhkar,
  eveningAdhkar, sleepAdhkar, quran : Boolean = false; updatedAtMs:Long }` in
  `feature/accountability/data/`. DAO (observe/get/upsert) + `AccountabilityRepository`
  (getOrCreate(day), toggle(day, field)). Register in `AppContainer`.
- Add entity + DAO to `WaDhakkirDatabase`, bump **version = 12**, add `MIGRATION_11_12`
  (CREATE TABLE daily_accountability …), register in `ALL_MIGRATIONS`, extend migration test.
- The Today "حاسب نفسك" card (V1-07) reads prayer_time + daily_accountability; checkboxes
  write through these repos only on explicit tap.

## DB
v11 → **v12** (after V1-02's v11). Additive, non-destructive.

## Acceptance
- [ ] Five prayers + five worship items persist per local day; a new day starts empty;
      prior days retained; nothing auto-marks.

## Work Log
- (empty)
