# TASK-005 — MY PURPOSE data layer + ViewModel

- **Epic:** E04 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** TASK-004

## What was built (`feature/purpose/`)
- `data/PurposeEntity.kt` — entity + `PurposeLevel` enum (LIFE…ACTIVITY), `parentId`
  for hierarchy, `isPrimaryDaily` flag.
- `data/PurposeDao.kt` — observe all/by-level/life/primary-daily (Flow); insert/update/
  delete; `clearPrimaryDailyExcept`.
- `data/PurposeRepository.kt` — add/edit/delete/setPrimaryDaily.
- `ui/PurposeViewModel.kt` — `PurposeUiState` via `combine` of life + daily + all;
  `Factory` for manual DI.

## Acceptance criteria
- [x] Purpose persists across app restarts (Room).
- [x] Exactly one primary daily purpose enforced.
- [ ] CI green.

## Out of scope
Full hierarchy editor UI (TASK-007). Linking activities to purpose (EPIC-E07).

## Work Log
- Repository is the only type ViewModels touch; DAO stays internal to data layer.
