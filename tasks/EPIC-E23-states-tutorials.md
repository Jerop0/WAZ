# EPIC-E23 — Empty/loading/error states + tutorials  (Phase 5)

**Status:** 🧩 epic. Cross-cutting — apply as features land.

## Scope
- Every screen gets designed empty, loading, error, and confirmation states (friendly
  Arabic copy, no hidden critical actions). Build reusable composables in
  `core/designsystem/component/` (e.g. `WaEmptyState`, `WaLoading`, `WaError`,
  `WaConfirmDialog`).
- Short tutorials showing the ACTUAL interface for: weekly scheduling, creating
  activities, Quran reading, adhkar, Focus Mode, notifications, PDF reading, personal
  goals. Skip + replay options.

## Acceptance
Reusable state components exist and are used app-wide; tutorials show real UI with
skip/replay; usability holds for a non-technical user without external explanation.
