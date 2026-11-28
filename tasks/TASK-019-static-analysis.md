# TASK-019 — ktlint/detekt formatting + static analysis in CI

- **Epic:** E22 · **Phase:** 1 · **Priority:** P2 · **Status:** tasks · **Depends on:** TASK-001 · **Est:** S

## Why
The brief's CI should run formatting + static analysis. Kept out of the foundation to
avoid early build friction.

## Scope
- Add Spotless (ktlint) and/or detekt via the version catalog. Configure a sane rule
  set (official style, 100-ish cols).
- Add CI steps: `spotlessCheck` and `detekt`. Start them non-blocking (continue-on-error)
  for one pass, then flip to blocking once the tree is clean.
- Fix existing violations.

## Acceptance criteria
- [ ] `spotlessCheck`/`detekt` run in CI; tree passes; eventually blocking.
- [ ] Lint `abortOnError` can be reconsidered (raise to true for errors).

## Work Log
- (empty)
