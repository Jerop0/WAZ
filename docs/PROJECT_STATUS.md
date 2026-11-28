# Project status — the truth about the current app

Audit of `main` at commit `2164df8` (2026-11-28). Written from the source code, not from
README or earlier summaries. Verification available in this environment: **Gradle build
and JVM unit tests in GitHub Actions, plus a local JVM harness for domain code.**
**No device or emulator has run this app yet** — nothing below is device-verified.

## Architecture (actual)
- Single-module Android app, Kotlin + Jetpack Compose + Material 3, minSdk 26 / target 35.
- One Activity (`MainActivity`) → `AppRoot` (Navigation Compose, string routes).
- Persistence: Room DB `wadhakkir.db` **v3** (tables `purpose`, `purpose_reflection`),
  additive migrations 1→2→3, no destructive fallback. DataStore `wadhakkir_prefs`
  (onboarding flag, theme mode).
- Layers: Compose screen → ViewModel (StateFlow) → `PurposeRepository` → Room DAO.
  Pure domain logic in `feature/*/domain` (JVM-tested).
- DI: manual `AppContainer`. No network permission; no analytics; nothing uploaded.

## What exists and works (in code; build/unit-test level)
| Area | Reality |
|---|---|
| Startup | Waits for preferences, applies persisted theme, sends first-run users to onboarding. |
| Onboarding | 2 short steps (intro, life purpose + one long-term goal), skippable. |
| MY PURPOSE / Targets | Full hierarchy LIFE→LONG_TERM→ANNUAL→MONTHLY→WEEKLY→DAILY→ACTIVITY: create, edit, complete/reopen, priority, target date, reorder, move under another goal, archive (keep sub-goals or whole branch), restore, "needs next step", why-chain, honest "x of y" progress, 10 optional reflection questions. |
| Today | Life purpose, today's main goal + why it matters, today's progress, next open steps (complete in place). Real data only. |
| Settings | Theme (system/light/dark, persisted, applied), privacy facts, version, font license, replay intro. |
| Design system | Atlantic Fresh tokens (light + designed dark), IBM Plex Sans Arabic, shared components, RTL. |

## What does NOT exist (the important gaps)
| Missing | Consequence for the user |
|---|---|
| **Tasks as schedulable items** (title, notes, category, date, start/end time, duration, recurrence, reminder) | You cannot create a timed task. "Steps" are goals (DAILY/ACTIVITY) with an optional *date* only. |
| **Time selection** | No time picker anywhere. |
| **My Time / weekly schedule / daily timeline** | Tab shows an honest "not built" screen. |
| Worship tracking | Not built (honest placeholder). |
| Focus Mode | Only session-timing math exists (unit-tested); no service, app gate or UI. |
| Alarms, notifications, Unlock Moment, Rescue My Day | Not built. |
| Zad, Library/PDF | Not built. |
| Settings groups for notifications / scheduling / focus / alarms | Not built — will be added with those features, not as dead switches. |
| Data export / backup | Not built. |
| Instrumented tests (real SQLite, migrations, Compose UI) and device testing | None yet. |

## Persistence — what survives a restart
Purpose hierarchy, reflections (Room); theme and onboarding flag (DataStore). Migrations
1→2→3 are additive. *Not yet verified on a device or by an instrumented migration test.*

## Build and test status
- CI: `.github/workflows/android-ci.yml` on push to `main` → lint (non-blocking),
  `testDebugUnitTest`, `assembleDebug`, uploads `wadhakkir-debug-apk`.
- Last verified green: `ea5e873` (run #11). `2164df8` (Targets UI) — see `PROGRESS.md`.
- Unit tests: 49 (Focus math 7, PurposeLogic 11, PurposeTree 12, PurposeRepository 14
  over an in-memory DAO, WaDates 5).

## Risks
1. **No device verification** — UI behavior, insets, RTL, DatePicker, migrations on a
   real v1/v2 database are unproven until run on a device/emulator (WAZ-030).
2. Repository tests use an in-memory DAO, not SQLite; Room-generated SQL is only
   compile-checked (WAZ-029 adds instrumented DB tests).
3. Strings are inline Arabic (no `strings.xml` localization yet).
4. Lint is non-blocking.
