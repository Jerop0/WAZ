# START HERE — وَذَكِّر (Wa-Dhakkir)

If you are picking up this project, read in this order:

1. **`.agents/skills/waz-android-engineering/SKILL.md`** — the OpenCode/agent handoff.
2. **`CONTRIBUTING.md`** — how to work here (read fully first).
3. **`workflow/WORKFLOW.md`** + **`workflow/CONVENTIONS.md`** — lifecycle + code rules.
4. **`docs/DECISIONS.md`** — what is already decided (don't re-litigate).
5. **`docs/ARCHITECTURE.md`** + **`docs/DESIGN_SYSTEM.md`** — structure + the look.
6. **`docs/CONTENT_ACCURACY.md`** — religious-content rules (mandatory).
7. **`docs/HANDOFF_OPENCODE.md`** — current continuation order and recovery rules.
8. **`docs/PRODUCT_BACKLOG.md`**, **`docs/SPRINT_PLAN.md`** and **`docs/PROGRESS.md`** —
   the live task plan and actual status. `docs/ROADMAP.md` is historical.
9. **`docs/PROJECT_STATUS.md`** — source-derived reality; inspect code/tests to confirm it.

Then pick ONE dependency-ready task from the live handoff and follow the loop in
`CONTRIBUTING.md`. Recover reported local work before rebuilding it.

## One-paragraph status
Greenfield Android app (Kotlin + Jetpack Compose, Material 3). The Phase-1 foundation
is built and in `review/` (compiling project, Atlantic Fresh design system, 5-section
RTL navigation, MY PURPOSE feature with Room persistence, Today dashboard, Focus-engine
domain math + unit tests, and a GitHub Actions workflow that builds a debug APK). The
three engines (Focus platform layer, High Alarm, Notifications), the scheduler, content,
Quran/adhkar, PDF library and the rest are specified as tasks/epics in `tasks/`.

## Development workflow
`main` is the canonical branch. Commit ordinary changes **directly to `main`** and push
to `origin main` — no temporary feature branches, and no pull requests for routine
owner-directed changes (PRs remain available for optional external contributions).
Then verify GitHub Actions.

## Build
Local Android builds need an Android SDK (not present in the original dev container).
The real build runs in **GitHub Actions** (`.github/workflows/android-ci.yml`) and
uploads `wadhakkir-debug-apk`. See `README.md`.
