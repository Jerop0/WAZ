# Roadmap & task index

> **Superseded.** The live plan is `docs/PRODUCT_BACKLOG.md`, `docs/SPRINT_PLAN.md` and `docs/PROGRESS.md`. Kept for history.

Phases follow the brief's own priority order. Status reflects the folder each task
file lives in. Keep this table in sync when you move tasks.

Legend: ✅ done · 🟦 review (pending CI) · 🟨 in progress · ⬜ backlog (tasks/) · 🧩 epic (needs splitting)

## Phase 1 — Foundation, Purpose, Focus core, CI
| ID | Title | Status |
|----|-------|--------|
| TASK-001 | Project skeleton + Gradle + wrapper + CI | 🟦 review (pending CI green) |
| TASK-002 | Atlantic Fresh design system | 🟦 review |
| TASK-003 | App shell + 5-section navigation (RTL) | 🟦 review |
| TASK-004 | Room database foundation | 🟦 review |
| TASK-005 | MY PURPOSE data layer + ViewModel | 🟦 review |
| TASK-006 | Purpose setup screen ("لماذا أنا هنا؟") | 🟦 review |
| TASK-008 | Today dashboard + daily purpose card | 🟦 review |
| TASK-009 | Focus session domain math + unit tests | 🟦 review |
| TASK-007 | Purpose hierarchy editor (all levels, link activities) | ⬜ |
| TASK-010 | Focus session Room persistence + repository | ⬜ |
| TASK-011 | Focus foreground service + recovery (reopen/boot) | ⬜ |
| TASK-012 | Focus app-selection (installed apps picker) | ⬜ |
| TASK-013 | Focus app gate (AccessibilityService vs UsageStats) | ⬜ |
| TASK-014 | Focus UI (timer / config / gate screens) | ⬜ |
| TASK-015 | First-run onboarding flow wiring | ⬜ |
| TASK-016 | Arabic UI font + Quran font bundling | ⬜ |
| TASK-017 | Compose UI test for Today + instrumented smoke | ⬜ |
| TASK-018 | Room schema export + migrations infra | ⬜ |
| TASK-019 | ktlint/detekt formatting + static analysis in CI | ⬜ |
| TASK-020 | (optional) Hilt DI migration | ⬜ |

## Phase 2 — High Alarm Engine
| ID | Title | Status |
|----|-------|--------|
| EPIC-E09 | High Alarm Engine (exact alarms, full-screen, challenges, recovery) | 🧩 |

## Phase 3 — Intelligent Notifications + schedule integration
| ID | Title | Status |
|----|-------|--------|
| EPIC-E10 | Notification Engine (channels, grouping, quiet hours, dedupe, missed) | 🧩 |
| EPIC-E06 | 168-hour weekly scheduler | 🧩 |
| EPIC-E07 | Daily activity engine (recurrence, conflicts, multi-per-hour) | 🧩 |

## Phase 4 — Purpose-driven moments
| ID | Title | Status |
|----|-------|--------|
| EPIC-E11 | Unlock Moment (intentional phone use) | 🧩 |
| EPIC-E12 | Rescue My Day + daily review + usage insights | 🧩 |

## Phase 5 — Content, worship, library, polish
| ID | Title | Status |
|----|-------|--------|
| EPIC-E17 | Religious content data layer (Quran/hadith/editorial, sourced) | 🧩 |
| EPIC-E16 | ZAD content feed + admin scheduling + voting | 🧩 |
| EPIC-E13 | Quran reader | 🧩 |
| EPIC-E14 | Adhkar (morning/evening/prayer/sleep, sourced) | 🧩 |
| EPIC-E15 | Prayer times + reminders + learning | 🧩 |
| EPIC-E18 | Library + PDF reader (original + reflow) | 🧩 |
| EPIC-E19 | Goals & learning paths | 🧩 |
| EPIC-E20 | Settings / profile / permissions / locale | 🧩 |
| EPIC-E23 | Empty/loading/error states + tutorials | 🧩 |

## How the engines connect (target)
A central activity/schedule service ties it together: a scheduled activity (e.g.
Quran 7pm) → gentle reminder at 6:55 (E10) → focus session starts at 7:00 (E08) →
restricted apps gated → on completion restrictions lift and Today shows the next
action → if missed, logged and offered for reschedule → end-of-day review (E12).
Every step references the user's purpose (E04).

## Definition of done for the WHOLE product (from the brief)
Design language applied app-wide · scheduler works · activity engine works · focus
persists correctly · notifications behave intelligently · content distinguishes
authentic sources from editorial · PDF reader works · app compiles via GitHub
Actions with a downloadable APK. We are at the **foundation** of this.
