# TASK-018 — Room schema export + migrations infrastructure

- **Epic:** E00 · **Phase:** 1 · **Priority:** P1 · **Status:** tasks · **Depends on:** TASK-004 · **Est:** S

## Why
Protect user data. Destructive migration must never run in release. The brief forbids
changing tables without a documented migration + impact.

## Scope
- Enable `exportSchema = true` and configure the KSP schema dir:
  ```kotlin
  // app/build.gradle.kts
  ksp { arg("room.schemaLocation", "$projectDir/schemas") }
  android { sourceSets["androidTest"].assets.srcDir("$projectDir/schemas") }
  ```
- Commit `app/schemas/`.
- Add a `migrations` package and a pattern/example Migration. Add a `MigrationTest`
  (androidTest) using exported schemas once there are ≥2 versions.
- Document in `docs/ARCHITECTURE.md`: every entity change = version bump + Migration +
  impact note.

## Acceptance criteria
- [ ] Schema JSON exported + committed; build green.
- [ ] A documented migration pattern exists for feature tasks to follow.

## Work Log
- (empty)
