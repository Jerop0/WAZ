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
