# TASK-001 — Project skeleton + Gradle + wrapper + CI

- **Epic:** E00 Foundation · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** none

## Why
A compiling, buildable Android project is the floor everything else stands on, and the
brief requires a GitHub Actions build producing a downloadable debug APK.

## What was built
- Gradle project: `settings.gradle.kts`, root `build.gradle.kts`, `gradle.properties`,
  `app/build.gradle.kts`, version catalog `gradle/libs.versions.toml`.
- Wrapper pinned to Gradle 8.11.1 (`gradle/wrapper/`, `gradlew`, `gradlew.bat`).
- `app/src/main/AndroidManifest.xml`, adaptive launcher icon, `themes.xml`, `strings.xml`.
- CI: `.github/workflows/android-ci.yml` — JDK 17 + Android SDK, lint (non-blocking),
  `testDebugUnitTest`, `assembleDebug`, uploads `wadhakkir-debug-apk` + reports.
- Versions (ADR-002): AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28, Compose BOM
  2024.10.01, compileSdk/targetSdk 35, minSdk 26.

## Acceptance criteria
- [x] Project structure + wrapper committed.
- [x] `./gradlew --version` works locally (wrapper verified).
- [ ] CI builds `assembleDebug` green and uploads the APK artifact. ← verify in Actions.

## How to verify
Push to main → open GitHub Actions → job "Lint, test, build debug APK" green → download
`wadhakkir-debug-apk`. Local Android build NOT possible in the dev container (no SDK;
`dl.google.com` blocked) — CI is the source of truth.

## Work Log
- Generated wrapper in a temp dir (project config needs blocked Google Maven) and
  copied it in. Lint set non-blocking (`abortOnError=false`) to avoid surprise CI fails
  on a fresh project; tighten in TASK-019.
- **CI BLOCKED (not code):** two runs failed in ~2s with no logs — account-level
  GitHub Actions block (billing/spending-limit or Actions disabled). See
  `docs/CI_STATUS.md`. Simplified the workflow to GitHub-authored actions only + the
  runner's preinstalled SDK; same instant failure, confirming it is not an actions
  policy. This task stays in `review/` until a run goes green. Owner must enable
  Actions / set a spending limit, or make the repo public.
