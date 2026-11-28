# TASK-004 — Room database foundation

- **Epic:** E00 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** TASK-001

## What was built
- `core/data/db/WaDhakkirDatabase.kt` — `@Database(version=1)`, `purposeDao()`.
- `core/data/db/Converters.kt` — `PurposeLevel` ↔ String type converter.
- Room wired via KSP in `app/build.gradle.kts`.

## Acceptance criteria
- [x] Room compiles; DB builds via `AppContainer`.
- [ ] CI green.

## Known follow-ups (do NOT redo above; these are new tasks)
- `exportSchema = false` for now → TASK-018 enables schema export + migrations.
- New feature tables register their entities here and bump `version` with a Migration.

## Work Log
- Destructive migration intentionally NOT enabled; migrations are mandatory once real
  user data exists.
