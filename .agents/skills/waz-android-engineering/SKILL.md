---
name: waz-android-engineering
description: Use for every code, architecture, UI, testing, backlog, review, commit or publishing task in the WAZ / WADHAKKIR Android repository. Establishes the product identity, repository-first handoff, one-task workflow, Kotlin/Compose specialist routing, verification gates and honest device-dependent reporting.
---

# WAZ Android engineering

WAZ is the repository codename. The approved user-facing product identity is
**WaZaker** («وَذَكِّر» stands only inside the logo), an Arabic-first, RTL Android app built with
Kotlin, Jetpack Compose and Material 3. Do not rename the product or package.

## Start from repository truth

1. Read `CONTRIBUTING.md`, `workflow/WORKFLOW.md`, `workflow/CONVENTIONS.md`,
   `docs/DECISIONS.md`, `docs/CONTENT_ACCURACY.md`, `docs/PRODUCT_BACKLOG.md`,
   `docs/SPRINT_PLAN.md`, `docs/PROGRESS.md` and `docs/PROJECT_STATUS.md`.
2. Inspect `git status`, `git log` and the relevant source/tests. Markdown may be
   stale; the newest source plus live backlog status wins.
3. Read `docs/HANDOFF_OPENCODE.md` for the current continuation order. Recover and
   reconcile reported local work before rebuilding it. If the work cannot be located,
   pause implementation and record the recovery audit in the active task's Work Log
   instead of silently rebuilding and losing the original work. Then continue the
   next dependency-ready task; do not restart work already implemented or verified.
4. Work one task at a time. Claim it by moving its active task file from `tasks/` to
   `progress/`, then record changed files, decisions and validation in its Work Log.
   Move to `review/` only after implementation and checks; a reviewer moves it to
   `done/` after CI. Older completed records may remain in their historical folders.
5. Stop at the task boundary. Put newly discovered work in the backlog instead of
   silently expanding scope.

## Non-negotiable implementation rules

- Follow ADR-001 through ADR-008. Keep the existing single-module architecture,
  manual `AppContainer` DI and matched Gradle/Kotlin/KSP/Compose versions.
- Use Compose UI → ViewModel (`StateFlow`) → repository → Room DAO. Keep timing,
  scheduling, rollover and gate decisions pure under `feature/*/domain`, with no
  Android imports and direct JVM tests.
- Use semantic Atlantic Fresh tokens and shared `Wa*` components. Approved brand:
  blue path toward light/horizon, aqua accent and the وَذَكِّر wordmark; do not import
  another app's visual identity. Arabic UI text, English code/comments/identifiers/
  commit messages, 4-space Kotlin style.
- Add dependencies only through `gradle/libs.versions.toml`.
- Every Room entity change means: register the entity, export schemas, bump the
  database version, add a non-destructive migration, update `ALL_MIGRATIONS`, and
  extend the real-SQLite migration test. Never use destructive fallback.
- Preserve all local work. Never reset, clean, overwrite, stash or discard changes
  that were not created for the current task.
- Never invent Quran or hadith. Keep Quran, hadith, tafsir, scholarly explanation
  and editorial reminders explicitly separate and sourced. Unreviewed religious
  text must remain honestly labeled and must not be presented as verified.

## Route to the installed specialist skills

Load `using-chrisbanes-skills` when several Kotlin/Compose concerns overlap. For a
clear concern, load the focused skill directly before editing:

| Concern | Skill |
|---|---|
| State ownership, Flow collection, screen effects, navigation/snackbar | `compose-state-and-effects` |
| Coroutines, cancellation, StateFlow/events, `stateIn` | `kotlin-concurrency-and-flow` |
| Kotlin domain types, function ownership, platform seams | `kotlin-api-design` |
| Branching, sealed types, exhaustive `when`, smart casts | `kotlin-control-flow` |
| Reusable Compose APIs, modifiers, slots, caller placement | `compose-component-design` |
| Compose motion and content transitions | `compose-animations` |
| Recomposition/stability/frame-time state reads | `compose-performance` |
| Keyboard/TV/D-pad/accessibility focus | `compose-focus-navigation` |
| Semantics, callback tests, state-driven Compose tests | `compose-ui-testing-patterns` |
| Any agent-initiated Gradle execution or failure diagnosis | `gradle-run` |
| Explicit cleanup/simplification of the current diff | `simplify-changes` |

The selected Chris Banes cluster covers Kotlin and Compose engineering. Do not
load Suchobits' full Android collection by default: its architecture, Hilt,
modularization and design-system guidance overlaps the settled WAZ architecture.
Add a narrowly selected external skill only after identifying a real gap.

## Verification and completion gates

1. Add tests at the cheapest seam that proves the behavior. Domain logic gets JVM
   tests; Room changes get real-SQLite instrumented tests; UI changes get a Compose
   assertion or smoke where feasible.
2. Use the `gradle-run` wrapper for local Gradle work. This environment may lack a
   JDK/Android SDK; report that limit rather than pretending a build ran.
3. Commit focused work directly to canonical `main`, then push to `origin/main`.
   Do not create branches, repositories or pull requests for routine owner work.
4. Verify GitHub Actions for the pushed commit. Do not mark a task DONE from code
   inspection alone. Keep device-dependent work IN PROGRESS until the required
   real-phone checks are actually performed.
5. Report separately: implemented, JVM-tested, CI build/unit-test result,
   emulator result, and real-device result. Never collapse these into “works”.

## Publishing check

The expected remote is `git@github.com:Jerop0/WAZ.git` (`origin`) and the canonical
branch is `main`. Read access and `git ls-remote` prove connectivity, but only a
real push proves write access. Never print credentials or embed tokens in files.
A GitHub MCP server is optional; authenticated local Git is sufficient for normal
source changes.

## Handoff format

Finish with:

- Task ID and scope completed.
- Important files changed.
- Tests/checks run and their actual outcomes.
- Commit SHA and push result.
- CI/emulator/device evidence, with unverified items stated plainly.
- The next dependency-ready task, without starting it in the same task.

## Current handoff priorities

Read `docs/HANDOFF_OPENCODE.md` before coding. It contains the approved Protected Day
and Reminder decisions and the recovery order. The owner reports earlier local PD2 and
reminder-core work: reconcile actual files and Git history before rebuilding anything.
TASK-022 is the recovery audit; TASK-023 through TASK-029 are the active physical task
files. Do not assume the older `WAZ-xxx` summaries override this handoff.

## Protected Day persistence contract

- Use one reusable template plus an independent snapshot per local date. Copy commitment
  title, target, requirement and unit into each snapshot; template edits never rewrite history.
- Applying template edits to today requires an explicit merge. One-off items are day-only.
- Link existing tasks/goals rather than duplicating `TaskEntity` records.
- Only today's incomplete REQUIRED commitments can restrict browsing. Optional, long-term
  and annual goals never block. Empty required work is released; completion is never inferred.
- Carry-forward is selected per item, preserves partial progress and source lineage, is
  deduplicated, and resolves the source occurrence so it cannot be carried repeatedly.
- Persist release for the rest of the day. Editing a template must not reactivate it.
- Keep emergency exit, calls, camera, Settings, disable and uninstall available.
- UsageStatsManager is the approved first mechanism; AccessibilityService is a separately
  disclosed, explicit opt-in. Never bypass Android security or collect screen contents.

## Reminder contract

- The 100 prompts are editorial reflections, not Quran, hadith or transmitted adhkar.
- Do not copy the reference application's Kotlin implementation verbatim; its archive had
  no declared root license. Confirm text publication rights before adding exact prompt text.
- Use no-repeat rotation across the eligible pool; shuffled mode avoids a cycle-boundary repeat.
- Use a stable notification ID, permission/channel checks and generic lock-screen preview by default.
- Respect quiet hours, selected days, pause and daily cap. Never use periodic WorkManager for
  1/5-minute delivery. One reminder per genuine unlock cycle; no per-second polling.
