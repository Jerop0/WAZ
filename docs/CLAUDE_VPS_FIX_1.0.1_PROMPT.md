# WaZaker 1.0.1: fix the crash after setup, push, build

You are Claude on the owner's VPS. Talk to Mostafa in Egyptian Arabic; keep code and commits in English. He has asked
for this fix to be applied, pushed to GitHub over SSH and built. Do it; do not stop at a plan.

He reported three things: the app crashes, automatic location is unreliable, and after finishing the setup the app
never opens again.

## The cause

`WorshipReminders.next` called `LocalDate.ofInstant`, which exists only from Android 14 (API 34); `minSdk` is 26. On an
older phone it throws `NoSuchMethodError`. That is an `Error`, so `NotificationCoordinator.isolate` (which caught
`Exception`) and `MainActivity.onResume` (which caught `IOException`) let it through. The line runs only when a sunrise,
night or other worship alert is on. The setup switches those on, so the first start worked and every later one crashed.
CI missed it because its emulator is API 34 and lint does not block.

This was proved by comparing every platform call in the compiled app with the real `android.jar` of API 26, 28, 30, 31,
33, 35 and 36: it was the only unguarded missing call. It was not reproduced on a phone, and the owner's Android version
is not known. If his phone has Android 14 or newer, there is another cause: see section 4.

## What the patch changes

- the call itself; and `keepRunning`, so that a failure while alarms are armed is logged and never closes the app;
- `DeviceLocation`: asks every source at once (fused, network and GPS from Android 12; network before that), waits up to
  35 s, falls back to a position from the last day, and says what is missing with a button to the right settings page.
  The permission is still approximate only, as `ManifestPolicyTest` and the privacy page promise;
- a position far from every listed city gets its country's calculation method;
- `ReopenAfterSetupTest`: full setup with a city, then the app is opened twice more. CI also runs it on API 29, and a
  new CI step fails on any lint `NewApi` finding;
- version 1.0.1, versionCode 4. No backend, database or content change: do not deploy or import anything.

## Rules

- Read `AGENTS.md` first. Never reset, clean, stash or force-push. Keep every local and remote change.
- Commit under the owner's identity as before, with no AI author or trailer.
- Never ask for, print, log or commit a password, key, token or keystore. Do not run Gradle on the production VPS.
- Do not upload anything to Google Play. Do not remove a test or weaken an assertion to get a green run.

## 1. Apply

```bash
cd <your clone of Jerop0/WAZ> && git status && git fetch origin && git log --oneline -3 origin/main
git switch main && git merge --ff-only origin/main
git apply --check /path/wadhakkir-1.0.1.patch && git apply --index /path/wadhakkir-1.0.1.patch
```

The patch was made on `c961067`. If `main` has moved and it does not apply, use `git apply --3way` and keep both sides'
intent. Read the diff, then commit.

## 2. Push and watch

Push `main` over SSH and watch `Android CI` until all three jobs end: build, emulator on API 34, and the new
`older-android` job on API 29. The Kotlin was type-checked with hand-written AndroidX signatures and 453 unit tests
passed, but real Compose, lint, R8 and the emulators have not run on this change. Fix what fails with small commits.

If you can, prove the new test: on a temporary branch put `LocalDate.ofInstant` back and take `LinkageError` out of
`keepRunning`; the `older-android` job must fail. Delete the branch afterwards. Never do this on `main`.

If the API 29 image does not start on GitHub, use another level from 28 to 33. Not 34 or newer: the bug does not exist there.

## 3. The APK for his phone

- Signed APK: if the four `WAZ_*` secrets exist, run `Android Release` on `main` and give him that APK. This is the real
  one, with R8. If they are missing, he follows step 1 of `play-store/OWNER_GUIDE_AR.md` himself.
- Until then: `wadhakkir-debug-apk` from the green CI run.
- Find out which APK he installed before (`com.wadhakkir` or `com.wadhakkir.debug`, and who signed it). An update
  installs only over the same package and key. If the key differs, tell him before he uninstalls that this deletes the
  app's data on the phone. With the same key he just installs over it and the app opens with his settings.
- Do not give out the 1.0.0 APK any more.

## 4. If it still crashes on his phone

Ask him for the phone model and Android version, then get the real stack trace instead of guessing:
`adb logcat -b crash -d` over USB, or a bug report from the phone's developer options. Test the release APK as well as
the debug one: R8 is new, and a crash only there means a missing keep rule, not a reason to turn R8 off.

## 5. What only his phone can prove

1. Setup from start to finish with a city and all alerts on; close the app from recents; open it three times.
2. Automatic location: with location on; with the phone's location switch off (it must open that settings page and
   continue by itself on return); and with the permission refused.
3. The sunrise and night alerts arrive on time.

## 6. Record and report

Add the fix to `docs/PROGRESS.md` and a short `progress/TASK-fix-1.0.1.md` (cause, changed files, CI runs). Then tell the
owner in Egyptian Arabic: the commit, the three CI results, where the APK is, how to install it, and what was not tested.
