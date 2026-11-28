# START HERE — وَذَكِّر (Wa-Dhakkir)

If you are an AI model or a developer picking up this project, read in this order:

1. **`workflow/LOWER_LLM_INSTRUCTIONS.md`** — how to work here (read fully first).
2. **`workflow/WORKFLOW.md`** — the task lifecycle: `tasks/ → progress/ → review/ → done/`.
3. **`docs/DECISIONS.md`** — what is already decided (don't re-litigate).
4. **`docs/ARCHITECTURE.md`** + **`docs/DESIGN_SYSTEM.md`** — structure + the look.
5. **`docs/CONTENT_ACCURACY.md`** — religious-content rules (mandatory).
6. **`docs/ROADMAP.md`** — every task/epic and its status.
7. **`review/`** — detailed records of what's already built (so you don't redo it).

Then pick ONE task from `tasks/` whose dependencies are met and follow the loop in
`LOWER_LLM_INSTRUCTIONS.md`.

## One-paragraph status
Greenfield Android app (Kotlin + Jetpack Compose, Material 3). The Phase-1 foundation
is built and in `review/` (compiling project, Atlantic Fresh design system, 5-section
RTL navigation, MY PURPOSE feature with Room persistence, Today dashboard, Focus-engine
domain math + unit tests, and a GitHub Actions workflow that builds a debug APK). The
three engines (Focus platform layer, High Alarm, Notifications), the scheduler, content,
Quran/adhkar, PDF library and the rest are specified as tasks/epics in `tasks/`.

## Development workflow
`main` is the canonical branch. Commit ordinary changes **directly to `main`** and push
to `origin main` — no temporary/Claude branches, and no pull requests for routine
owner-directed changes (PRs remain available for optional external contributions).
Then verify GitHub Actions.

## Build
Local Android builds need an Android SDK (not present in the original dev container).
The real build runs in **GitHub Actions** (`.github/workflows/android-ci.yml`) and
uploads `wadhakkir-debug-apk`. See `README.md`.
