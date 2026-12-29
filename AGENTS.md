# WaZaker (repository codename: WAZ)

An Arabic-first Android app for purposeful daily planning and focus, built with
Kotlin, Jetpack Compose and Material 3.

## Product rules

- The name is **WaZaker**, everywhere a person can read it (the owner, 29 December 2026). «وَذَكِّر» stands only inside the logo.
  Never change the package `com.wadhakkir`, the signing key, or the names of channels, files, tables, preferences, addresses and server folders.
- Arabic-first, RTL UI; English code, comments and commit messages.
- Use the existing Atlantic Fresh design system and semantic tokens.
- Follow the settled architecture and ADRs; do not rewrite or re-architect.
- Never invent or misattribute Quran, hadith, tafsir or scholarly rulings.

## Working agreement

1. Read `START_HERE.md`, `CONTRIBUTING.md` and
   `.agents/skills/waz-android-engineering/SKILL.md`.
2. Read `docs/HANDOFF_OPENCODE.md` for the current execution order, then use
   `docs/PRODUCT_BACKLOG.md`, `docs/SPRINT_PLAN.md` and `docs/PROGRESS.md` for status.
   Inspect source and tests rather than trusting stale summaries. Recover reported
   local work before rebuilding it; if it cannot be located, pause implementation and
   record the recovery audit in the active task's Work Log.
3. Implement one task at a time. Claim active task files by moving `tasks/` →
   `progress/`; record scope, changed files, decisions and actual verification in
   the Work Log. Move to `review/` after checks and leave `done/` to review after CI.
4. Preserve all existing local work. Never reset, clean, stash or discard it.
5. Add tests at the cheapest seam that proves the behavior. Keep engine logic pure
   and JVM-tested; use real SQLite for Room migrations.
6. For Room changes: export schemas, bump the version, add a non-destructive
   migration and extend migration tests. Never enable destructive fallback.
7. Use the installed Kotlin/Compose skill that owns the concrete decision. Use the
   `gradle-run` wrapper for agent-initiated Gradle work.
8. Commit focused changes directly to `main` and push to `origin/main`. Do not create
   branches, repositories or pull requests for routine owner-directed work.
9. Verify GitHub Actions for the pushed commit. Report build, unit, emulator and
   real-device evidence separately. Never claim device-only behavior works without
   the required phone check.
10. Stop at the task boundary. Add newly discovered work to the backlog instead of
    expanding the current task.

## Repository map

- `app/src/main/java/com/wadhakkir/core/` — design system, database, preferences, DI, time.
- `app/src/main/java/com/wadhakkir/feature/` — feature data/domain/UI layers.
- `app/src/test/` — JVM domain/repository tests.
- `app/src/androidTest/` — real-SQLite and Compose emulator tests.
- `.agents/skills/` — project and Kotlin/Compose engineering skills.
- `docs/` — product, architecture, workflow and actual project status.
- `.github/workflows/android-ci.yml` — APK build, JVM tests and emulator tests.
