# TASK-010 — Focus session Room persistence + repository

- **Epic:** E08 Focus · **Phase:** 1 · **Priority:** P0 · **Status:** tasks
- **Depends on:** TASK-004 (Room), TASK-009 (domain math)
- **Estimate:** M

## Why
Focus sessions must survive app close, process death and reboot. That is impossible
with in-memory state — the session must live in Room and be rehydrated through
`FocusSessionMath.recoverState`.

## Scope — build exactly this
- A Room entity mirroring `FocusSession` (store `restrictedPackages`/`allowedPackages`
  as a joined String via a `TypeConverter`, or a child table — pick the converter,
  simpler).
- A DAO: observe active session (Flow), get by id, insert, update state, list history.
- A repository exposing: `startSession(...)`, `observeCurrent()`, `markCompleted(id)`,
  `markAbandoned(id)`, `pause/resume`, and `recoverOnLaunch(now)` which loads the
  latest non-terminal session, recomputes state with `FocusSessionMath.recoverState`,
  persists the corrected state, and returns it.
- Map entity ↔ `FocusSession` domain model (do not leak the entity above the repo).

## Files to create / change
- `feature/focus/data/FocusSessionEntity.kt` (new)
- `feature/focus/data/FocusSessionDao.kt` (new)
- `feature/focus/data/FocusConverters.kt` (new) — List<String> ↔ String (e.g. `\n`-joined)
- `feature/focus/data/FocusSessionRepository.kt` (new)
- `core/data/db/WaDhakkirDatabase.kt` (edit) — add entity, bump version to 2, add
  Migration 1→2 (see TASK-018 if that lands first; otherwise add the Migration inline)
- `core/di/AppContainer.kt` (edit) — expose `focusSessionRepository`
- `app/src/test/java/com/wadhakkir/focus/FocusRepositoryMappingTest.kt` (new) — test the
  entity↔domain mapping and that `recoverOnLaunch` corrects a stale ACTIVE→COMPLETED.

## Acceptance criteria
- [ ] A started session is readable after a simulated restart (repo reload path tested).
- [ ] `recoverOnLaunch` returns the corrected state using the domain math.
- [ ] Packages round-trip through the converter.
- [ ] `testDebugUnitTest assembleDebug` green in CI.
- [ ] No design-token / schema-migration shortcuts (real Migration, not destructive).

## How to verify
JVM tests for mapping + recovery (use an in-memory Room DB with
`Room.inMemoryDatabaseBuilder` in an `androidTest`, or keep mapping pure and test on
JVM). Full lifecycle with the service is TASK-011.

## Out of scope
The foreground service, alarms, UI, and app blocking (TASK-011/013/014).

## References
`feature/focus/domain/FocusSession.kt`, `docs/ARCHITECTURE.md` (Focus Engine),
`docs/CONVENTIONS.md` (domain/repo rules).

## Work Log
- (empty)
