# Project status — the truth about the current app

Written from the remote application source baseline at e4f8de5 (2026-11-29), not from README or earlier summaries. Later handoff commits add documentation/task files only, not Android implementation.
Verification available in this environment: **Gradle build and JVM unit tests in GitHub
Actions, a CI emulator job (real-SQLite migration/Room tests + a Compose UI smoke), and a
local JVM harness for domain code.** UI behaviour beyond the CI smoke is **not yet
hand-verified on a real device** (WAZ-030) — no UI task is called DONE until it is.

## Architecture (actual)
- Single-module Android app, Kotlin + Jetpack Compose + Material 3, minSdk 26 / target 35.
- One Activity (`MainActivity`) → `AppRoot` (Navigation Compose, string routes).
- Persistence: Room DB `wadhakkir.db` **v8** (`purpose`, `purpose_reflection`, `task`,
  `task_completion`, `task_skip`, `saved_ayah`, `focus_session`, `availability`), additive
  migrations 1→…→8, no destructive fallback. DataStore `wadhakkir_prefs` (onboarding flag,
  theme, first day of week, 12/24-hour time).
- Layers: Compose screen → ViewModel (StateFlow) → Repository → Room DAO.
  Pure domain logic in `feature/*/domain` (JVM-tested), no Android imports (ADR-006).
- DI: manual `AppContainer`. No network permission; no analytics; nothing uploaded.

## What exists and works (in code; build/unit-test level)
| Area | Reality |
|---|---|
| Startup | Waits for preferences, applies persisted theme, sends first-run users to onboarding. |
| Onboarding | 2 short steps (intro, life purpose + one long-term goal), skippable. |
| MY PURPOSE / Targets | Full hierarchy LIFE→LONG_TERM→ANNUAL→MONTHLY→WEEKLY→DAILY→ACTIVITY: create, edit, complete/reopen, priority, target date, reorder, move under another goal, archive (keep sub-goals or whole branch), restore, "needs next step", why-chain, honest "x of y" progress, 10 optional reflection questions. |
| Today | Mandatory daily ayah (real reference + source, bookmark, "اقرأ في السياق"), akhirah reflection, life purpose, today's main goal, today's schedule and open steps (complete in place). Real data only. |
| Tasks | `task` table separate from goals: title, notes, category, priority, date, start/end time, duration, all-day, recurrence (daily / selected weekdays), goal link; create/edit/complete/reopen/archive/restore; idempotent save; unscheduled stays unscheduled. |
| My Time (وقتي) | Week strip, day agenda, hourly timeline (tap-an-hour to create, current-time line, overlap columns), unscheduled list, and declared weekly free-time with an outside-availability warning. |
| Recurrence | Per-day occurrences, per-occurrence completion, overlap/conflict warning, edit this / this-and-following / whole series. |
| Focus (التركيز) | First-class tab: pick a target + duration, start; timer rebuilt from stored timestamps (survives process death), pause/resume/complete, emergency exit, history. |
| Settings | Theme (persisted, applied), first day of week, 12/24-hour, privacy facts, version, font license, replay intro. |
| Design system | Atlantic Fresh tokens (light + designed dark), IBM Plex Sans Arabic, shared components, RTL. |

## What does NOT exist yet (the important gaps)
| Missing | Consequence for the user |
|---|---|
| Focus **app-restriction** (AccessibilityService / app gate) | Focus times and records sessions, but cannot yet block other apps; marked honestly as device-only (WAZ-019). |
| Reminder Mode (short-interval sentence reminders) | Not present in the remote app source at e4f8de5; owner reports local pure-core work requiring reconciliation. |
| Worship tracking | Honest placeholder under المزيد. |
| Alarms, notifications, Unlock Moment, Rescue My Day | Not built. |
| Zad, Library/PDF | Not built. |
| Data export / backup | Not built. |
| Scholarly verification of bundled Qur'anic text | Pending (WAZ-033) — verses are referenced and transcribed, marked **not yet verified**. |
| Hand device testing | Only the CI emulator smoke so far (WAZ-030). |

## Persistence — what survives a restart
Purpose hierarchy, reflections, tasks + completions + skips, saved ayah, focus sessions,
weekly availability (Room v8); theme, onboarding flag and scheduling prefs (DataStore).
Migrations 1→…→8 are additive and exercised by an instrumented migration test that builds a
genuine v1 database on real SQLite and asserts the final version is 8.

## Build and test status
- CI: `.github/workflows/android-ci.yml` on push to `main`. **build** job: lint
  (non-blocking), `testDebugUnitTest`, `assembleDebug`, uploads `wadhakkir-debug-apk`.
  **instrumented** job: boots an API-34 emulator and runs `connectedDebugAndroidTest`
  (real-SQLite migration + Room repository tests + a Compose startup/navigation/ayah smoke).
- Build job green at `4695e2a` (run #19); the emulator UI smoke is being re-run after the
  غايتي anchor fix — see `PROGRESS.md` and `CI_STATUS.md`.
- Unit tests: 131 in the remote progress record at e4f8de5. The owner-reported 143-test reminder core is not in that remote commit; verify the local checkout and its exact test output before changing this count.

## Risks
1. **Device verification is only the CI smoke** — broader UI behaviour, insets, RTL,
   pickers on a real phone are still unproven (WAZ-030).
2. Bundled Qur'anic text is transcribed, not scholar-verified (WAZ-033).
3. Strings are inline Arabic (no `strings.xml` localization yet).
4. Lint is non-blocking.


## OpenCode handoff note
The owner reports that Protected Day PD2 and a pure Reminder core may exist in an unpushed/uncommitted local checkout. Remote app source at e4f8de5 is still Room v8 and does not contain those files. Do not duplicate or claim completion until TASK-022 and the local Git recovery audit resolve this discrepancy.
