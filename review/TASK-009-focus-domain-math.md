# TASK-009 — Focus session domain math + unit tests

- **Epic:** E08 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** none (pure Kotlin)

## What was built
- `feature/focus/domain/FocusSession.kt` — `FocusSession`, `FocusSessionState`
  (SCHEDULED/ACTIVE/PAUSED/COMPLETED/ABANDONED), `CompletionCondition`
  (MANUAL/TIMER/ACTIVITIES_DONE), and `FocusSessionMath` with:
  - `progress(session, now)` — elapsed/remaining/fraction, clamps across clock jumps
    and long closures.
  - `recoverState(session, now, allLinkedActivitiesDone)` — the critical recovery
    logic: timestamps, not an in-memory ticker, decide state on reopen.
- `app/src/test/java/com/wadhakkir/focus/FocusSessionMathTest.kt` — 7 JVM tests
  including the "start 7pm, reopen 10pm → COMPLETED, not a new session" case.

## Acceptance criteria
- [x] Pure Kotlin, no Android imports (unit-testable in CI).
- [x] Recovery + clamping covered by tests.
- [ ] `testDebugUnitTest` green in CI.

## Why this matters
This is the heart of the brief's "focus sessions must survive process death / hours
away / restart" requirement. The Android service/persistence layers (TASK-010/011)
MUST use this math and never re-implement timing.

## Work Log
- Terminal states never revert on recovery; MANUAL sessions stay ACTIVE past the timer
  until the user confirms.
