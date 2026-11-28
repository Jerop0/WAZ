# Atlantic Fresh — design system

White-first, modern, bright, premium, calm, Arabic RTL. 60 / 30 / 10 distribution.
Implemented in `app/src/main/java/com/wadhakkir/core/designsystem/theme/`.

## Color roles (light theme = default)

| Role | Hex | Where |
|------|-----|-------|
| background (60%) | `#FFFFFF` | app background, reading surfaces |
| canvas alt | `#F8FAFC` | secondary canvas |
| surfaceSecondary (30%) | `#EAF1F7` (Ice Blue) | cards grouping, calendar bg, containers |
| primary (10%) | `#245B91` (Atlantic Blue) | main buttons, active nav, key actions |
| onPrimary | `#FFFFFF` | text/icon on primary |
| accent (10%) | `#19A98F` (Aqua) | progress, focus-active, completion, highlights |
| onAccent | sufficiently dark / white only if contrast-checked | — |
| textPrimary | `#14263D` | headings, body |
| textSecondary | `#657386` | secondary text |
| border | `#E1E7EF` | hairlines, card borders |
| success | `#2E9E6B` | — |
| warning | `#E0A23B` | — |
| error | `#D1495B` | — |
| focusActive | Aqua | running focus session |
| focusCompleted | Atlantic Blue | completed |

**Contrast:** white text on Atlantic Blue is fine. Do **not** put white text on Aqua
for small text/buttons unless a contrast check passes (use dark text on Aqua). Target
WCAG AA.

## Dark theme (designed, not inverted)
Separate palette in `Color.kt` (`Dark*`): background `#0E1620`, surface `#162231`,
surface-secondary `#1E2E40`, blue `#4C8ECB`, aqua `#3FC9AC`, text `#E7EEF6` /
`#9DB0C4`, border `#2B3B4F`. Mapped in `Theme.kt` `DarkScheme`/`DarkExtended`.

## How to consume tokens (MANDATORY)
```kotlin
MaterialTheme.colorScheme.primary        // blue
MaterialTheme.colorScheme.surface        // white
WaTheme.colors.accent                    // aqua
WaTheme.colors.textSecondary
WaTheme.spacing.md                       // 16.dp
MaterialTheme.typography.titleLarge
MaterialTheme.shapes.large               // 20dp card radius
```
Never write a raw `Color(0x...)` or raw `.dp` spacing in a screen. Missing token →
add it to the design system, don't inline.

## Spacing scale (4dp base)
`xs 4 · sm 8 · md 16 · lg 24 · xl 32 · xxl 48`. Screen side gutter 16dp. No horizontal
page scroll on phone width.

## Shape
`extraSmall 8 · small 12 · medium 16 (buttons) · large 20 (cards) · extraLarge 28`.
Restrained rounding, subtle 1dp elevation + hairline border on cards. No heavy
gradients, no dense Islamic-pattern decoration.

## Typography
`WaTypography` in `Type.kt`. Scale from `labelMedium 12` → `displayLarge 40`.
**Font TODO (TASK-016):** bundle IBM Plex Sans Arabic or Tajawal as `WaUiFontFamily`
(single-point change; every style already routes through it) and a verified Quran
font for Quranic text (never substitute a UI font for Quran glyphs).

## RTL & Arabic
- `android:supportsRtl="true"`; app forces `LayoutDirection.Rtl` for now
  (per-user locale setting is EPIC-E20).
- UI copy is Arabic. Check mirroring of icons, nav order, and alignment at phone and
  tablet widths.

## Components (reuse, don't restyle)
`WaCard`, `WaPrimaryButton`, `WaSecondaryButton`, `SectionHeader`, `ComingSoonScreen`
in `core/designsystem/component/`. Add new shared components there so the identity
stays consistent app-wide. Large touch targets, clear labels that say what a tap does.

## States to always design (EPIC-E23)
Empty, loading, error, and confirmation for every screen. Friendly Arabic messages,
no hidden critical actions.
