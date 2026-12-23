# Fix 1.0.1: the app closes after the setup and never opens again

Source request: `docs/CLAUDE_VPS_FIX_1.0.1_PROMPT.md` (owner's package `WaZaker-1.0.1-crash-fix.zip`).
Claimed on the VPS on 2026-12-23.

## Cause

`WorshipReminders.next` called `LocalDate.ofInstant`, which exists only from Android 14 (API 34); `minSdk` is 26. Older
phones throw `NoSuchMethodError`, an `Error` that the `Exception` and `IOException` handlers around it let through. It
runs only when a worship alert is on. The setup switches those on, so every start after the setup crashed.

## Scope

- The call itself, and `keepRunning` around the alarm work, so a failure there is logged and the app still opens.
- `DeviceLocation`: every source at once, a 35 s wait, a position from the last day as a fallback, clear problems.
- The country's calculation method for a position far from every listed city.
- `ReopenAfterSetupTest`; CI also runs it on API 29 and fails on lint `NewApi` findings.
- Version 1.0.1 (versionCode 4). No backend, database or content change.

Changed files: `git show --stat` of the fix commit.

## Work log

- The patch applied cleanly on `c961067`; `origin/main` had not moved. The diff was read before the commit.
- No Gradle run on the VPS: it is the production server.
- Pushed as `e8de56b`. Android CI run 51371414775 passed on the first run: build (lint, the new `NewApi` check, unit
  tests, debug APK, unsigned R8 bundle), emulator on API 34, and `older-android` on API 29.
- Proof of the new test: on a temporary branch the old call was put back and `LinkageError` taken out of `keepRunning`.
  Run 51371522907 failed on API 29 in both `ReopenAfterSetupTest` tests with `NoSuchMethodError: LocalDate.ofInstant` at
  `WorshipReminders.next`. The branch was deleted; `main` never had this change.
- `Android Release` was not run: starting it needs a GitHub login, which the VPS does not have. It has never been run,
  and whether the four `WAZ_*` secrets exist cannot be seen from here.
- Debug APKs from CI are signed with a key that each runner creates anew, so one does not install over another.

## Open

- Owner: the four signing secrets if missing, then `Android Release` on `main`.
- Owner's phone (model and Android version not known yet): setup then reopen three times, the three automatic
  location cases, and the sunrise and night alerts on time. The R8 build has not been opened on any device.
