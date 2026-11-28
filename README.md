# وَذَكِّر — Wa-Dhakkir

> وقتك أمانة. اجعله يعني شيئاً. · *Your time is an amanah. Make it count.*

An Arabic-first Android app that helps a Muslim understand **why** they pick up their
phone, manage their time and worship, and take real steps toward their purpose — built
around one idea: **MY PURPOSE — لماذا أنا هنا؟**, connecting every focus session, alarm,
and reminder to the user's goals in life.

It is **not** a web-filter / surveillance product. No DNS/VPN filtering, content
blocking, keylogging, or browser monitoring (see `docs/DECISIONS.md` ADR-008). Focus
Mode — voluntary, user-configured app restriction during sessions you schedule — stays.

## Status: foundation (Phase 1)
This repository was built from zero. What exists and compiles:
- Kotlin + Jetpack Compose (Material 3) project, Gradle wrapper pinned to 8.11.1.
- **Atlantic Fresh** design system (white-first 60/30/10, light + designed dark, Arabic
  RTL, semantic tokens, reusable components).
- 5-section bottom navigation (اليوم · عبادتي · وقتي · زاد · مكتبتي).
- **MY PURPOSE** — life + daily purpose, persisted with Room, shown on Today.
- **Today** dashboard with the daily-purpose card.
- **Focus Engine** session/recovery **math**, fully unit-tested (the service, app-gate,
  and UI layers are specified tasks, not yet built).
- GitHub Actions CI that builds a **debug APK** artifact.

Everything else (alarms, notifications, 168h scheduler, activity engine, unlock moment,
rescue-my-day, Quran, adhkar, ZAD, PDF library, goals, settings) is specified in
`tasks/` and `docs/ROADMAP.md`. Nothing unbuilt is faked or claimed complete.

## For contributors / the next AI model
Read **`START_HERE.md`**. Work flows through `tasks/ → progress/ → review/ → done/`
(see `workflow/WORKFLOW.md`). Instructions written for a lower-capability model are in
`workflow/LOWER_LLM_INSTRUCTIONS.md`.

**Branch model:** `main` is the canonical branch — commit ordinary changes directly to
`main` and push; CI runs there. No temporary branches, and no pull requests for routine
owner-directed changes (PRs stay available for optional external contributions).

## Tech
Kotlin · Jetpack Compose · Material 3 · Room · DataStore · Coroutines · Navigation
Compose · AGP 8.7.3 / Kotlin 2.0.21 / minSdk 26 / target 35. Versions are centralized in
`gradle/libs.versions.toml` (ADR-002).

## Build
```bash
# The dev container has no Android SDK; the real build runs in CI.
# With a local Android SDK + JDK 17:
./gradlew assembleDebug            # -> app/build/outputs/apk/debug/*.apk
./gradlew testDebugUnitTest        # JVM unit tests (focus math, etc.)
```
In GitHub Actions, every push runs lint (non-blocking) + unit tests + `assembleDebug`
and uploads the APK as artifact **`wadhakkir-debug-apk`**. Install it with
`adb install -r <apk>` or by downloading the artifact from the Actions run.

## Repository layout
```
app/                 Android module (Kotlin/Compose source, resources, tests)
docs/                audit, decisions, architecture, design system, content rules, roadmap
workflow/            how to work: lower-LLM instructions, task lifecycle, conventions, template
tasks/               backlog (TASK-xxx) + epics (EPIC-Exx, to split)
progress/ review/ done/   task lifecycle folders
.github/workflows/   CI
```

## Religious content
Quran, hadith, and editorial advice are kept strictly separate and sourced. See
`docs/CONTENT_ACCURACY.md`. No hadith ships without a verified source; nothing invented.
