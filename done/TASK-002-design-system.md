# TASK-002 — Atlantic Fresh design system

- **Epic:** E01 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** TASK-001

## Why
The brief demands one coherent identity (Atlantic Fresh) applied app-wide, with a
properly designed dark theme and centralized semantic tokens (no hardcoded colors).

## What was built (`core/designsystem/`)
- `theme/Color.kt` — raw Atlantic palette + a designed dark family.
- `theme/ExtendedColors.kt` — semantic roles M3 lacks (surfaceSecondary, accent,
  focus states, status); `WaTheme.colors`.
- `theme/Theme.kt` — `WaDhakkirTheme` with light (default) + dark schemes, dynamic
  color disabled; provides extended colors + spacing via CompositionLocals.
- `theme/Type.kt` (`WaTypography`), `theme/Shape.kt` (`WaShapes`), `theme/Spacing.kt`.
- `component/Components.kt` — `WaCard`, `WaPrimaryButton`, `WaSecondaryButton`,
  `SectionHeader`, `ComingSoonScreen`.

## Acceptance criteria
- [x] Semantic tokens centralized; screens never need raw hex.
- [x] Light default + designed (non-inverted) dark.
- [x] Reusable components exist.
- [ ] Compiles in CI (with TASK-003+).

## Out of scope
Real Arabic/Quran fonts (TASK-016); full component library (grows per feature).

## Work Log
- Font family is `FontFamily.Default` placeholder routed through `WaUiFontFamily`;
  swapping to IBM Plex Sans Arabic/Tajawal is a one-line change (TASK-016).
- Full spec in `docs/DESIGN_SYSTEM.md`.
