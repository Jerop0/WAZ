# TASK-017 — Compose UI test for Today + instrumented smoke

- **Epic:** E21 · **Phase:** 1 · **Priority:** P2 · **Status:** tasks · **Depends on:** TASK-008 · **Est:** S

## Scope
- A Compose test (`app/src/androidTest/...`) that renders `TodayScreen` with a fake
  `PurposeViewModel`/repository and asserts the daily-purpose card and empty-state CTA.
- A minimal instrumented smoke test launching `MainActivity`.
- Note: instrumented tests need an emulator; CI currently runs JVM unit tests only. Add
  an optional CI job (or document) for `connectedCheck` on a managed emulator later; do
  not block the main build on it.

## Acceptance criteria
- [ ] Compose test compiles and passes on a device/emulator (documented).
- [ ] Prefer extracting a stateless `TodayContent(state, onEdit)` composable so it is
      testable without a real ViewModel. (Refactor `TodayScreen` accordingly.)
- [ ] Main CI stays green (JVM).

## Work Log
- (empty)
