# TASK-006 — Purpose setup screen ("لماذا أنا هنا؟")

- **Epic:** E04 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** TASK-005, TASK-003

## What was built
- `feature/purpose/ui/PurposeSetupScreen.kt` — life purpose + daily purpose text
  fields, save (persists via ViewModel), back. Reached from Today via
  `Routes.PURPOSE_SETUP`.

## Acceptance criteria
- [x] User can set/edit life + daily purpose; values persist and reflect on Today.
- [x] Uses design-system components + tokens only.
- [ ] CI green.

## Out of scope
Multi-level hierarchy (annual/monthly/weekly), the full "Why am I here?" question set
(what do I want to be remembered for, habit to drop, etc.) → TASK-007.

## Work Log
- Fields prefill from existing values; keyed `rememberSaveable` on entity id so edits
  reload correctly.
