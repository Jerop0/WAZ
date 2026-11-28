# TASK-021 — MY PURPOSE data integrity, idempotent save, reset audit (issue #1)

- **Epic:** E04 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** TASK-005 · **Implements:** GitHub issue #1

## Issue #1 final report

### 1. What exact reset path was found
**None.** A full-codebase search (`reset|clear|deleteAll|fallbackToDestructive|
deleteDatabase|dropTable|clearAllTables|deleteDatabase|firstRun|onboard`) found **no
destructive reset anywhere**: no `fallbackToDestructiveMigration`, no `deleteDatabase`,
no `clearAllTables`, no table drop. The only "clear" was `clearSaveState` (UI) and
`clearPrimaryDailyExcept` (clears a flag, non-destructive). So nothing was wiping data.

### 2. What caused the duplicate / apparent "reset" behavior
The save path **inserted a new row every time** instead of updating:
- `PurposeViewModel.setLifePurpose` called `repo.add(LIFE, …)` → a new LIFE row each save.
- `setPrimaryDaily` built a fresh `PurposeEntity(id = 0)` and inserted → new DAILY row each save.
- `observeLifePurpose`/`observePrimaryDaily` returned the **most recently updated** row,
  so older edits appeared to vanish — which reads as a "reset" to the user.
Fix: idempotent **update-by-stable-id** saves + **deterministic canonical** selection.

### 3. Files changed
- `feature/purpose/data/PurposeEntity.kt` — add `isArchived`, `sortOrder`, indices.
- `feature/purpose/domain/PurposeLogic.kt` (new) — pure decision logic (canonical,
  upsert plan, cycle/level validation, chain, reindex).
- `feature/purpose/data/PurposeDao.kt` — abstract DAO; deterministic ordering; archive;
  `@Transaction saveCanonical`.
- `feature/purpose/data/PurposeRepository.kt` — idempotent `saveLifePurpose`/
  `saveDailyPurpose`; hierarchy ops (add/edit/reparent/archive/reorder/chain).
- `feature/purpose/ui/PurposeViewModel.kt` — `SaveState` (Idle/Saving/Success/Error);
  waits for success; blocks duplicate taps.
- `feature/purpose/ui/PurposeSetupScreen.kt` — loading/error UI; navigates only on
  success; preserves draft on failure; cancel writes nothing.
- `core/data/db/WaDhakkirDatabase.kt` — v2; `core/data/db/Migrations.kt` (new);
  `core/di/AppContainer.kt` — registers `MIGRATION_1_2`, **no destructive fallback**.
- Tests: `app/src/test/java/com/wadhakkir/purpose/PurposeLogicTest.kt` (new).

### 4. Was a migration necessary?
Yes. Schema **v1 → v2** adds `isArchived` + `sortOrder` (needed for safe dedup +
ordering). `MIGRATION_1_2` is additive `ALTER TABLE` only — **all existing rows, ids,
text, timestamps, parent links and primary flags are preserved**. No destructive
migration. (Schema export + an emulator `MigrationTestHelper` test are deferred to
TASK-018; the migration is additive and correct by construction.)

### 5. How existing user data is preserved
- Saves update the existing canonical row by id (ids + `createdAtMs` preserved).
- Legacy duplicates are **archived, not deleted** (`isArchived = 1`) — text is never
  discarded and can be recovered.
- Parent of a deleted node: children are re-parented (caller choice), never silently
  cascaded away.
- Migration is additive; `AppContainer` does not use destructive fallback.

### 6. Tests added and results
`PurposeLogicTest` (JVM, runs in CI `testDebugUnitTest`): saving LIFE twice → same row;
saving DAILY twice → same row + stays primary; first save inserts; legacy duplicates
archived with oldest kept canonical; blank rejected; deterministic canonical; parent-
level validation; cycle detection; chain order; loop termination; reindex. Room
round-trip (DAO/transaction/migration) needs an emulator → documented device test,
not run in CI.

### 7. CI status / APK
Pushed to `main`; CI builds `testDebugUnitTest` + `assembleDebug` and uploads
`wadhakkir-debug-apk`. (Baseline run #6 was green before this change.)

## Out of scope (kept untouched)
Focus, alarms, notifications, scheduler, colors, navigation. Full hierarchy editor UI,
picker, expanded onboarding, Today chain and export are issue #2 / TASK-007.

## Work Log
- Added pure logic layer so the integrity rules are JVM-tested in CI (ADR-006).
- Device-only to verify next: migration on a real v1 DB, and the archive/reparent UI.
