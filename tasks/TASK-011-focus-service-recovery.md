# TASK-011 — Focus foreground service + recovery (reopen / boot)

- **Epic:** E08 Focus · **Phase:** 1 · **Priority:** P0 · **Status:** tasks
- **Depends on:** TASK-010
- **Estimate:** L

## Why
An active focus session needs a persistent, OS-visible presence (foreground service +
ongoing notification), accurate timing that survives being backgrounded, and correct
restoration after the app is killed or the device reboots.

## Scope — build exactly this
- A **foreground Service** (`FocusService`) that, while a session is ACTIVE:
  - posts an ongoing notification (channel "focus_active", low/ongoing, not alarm-like)
    showing title, remaining time, and a complete/emergency-exit action;
  - derives remaining time from stored timestamps via `FocusSessionMath` (tick for
    display only; never as the source of truth);
  - stops itself and lifts restrictions when the session completes/abandons.
- **Scheduling:** use `AlarmManager` (`setExactAndAllowWhileIdle` where permitted) to
  fire session end for TIMER sessions, so completion is accurate even if the app is not
  foreground. Request `SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM` appropriately; fall back
  to inexact + on-open recovery if not granted (document it).
- **Boot recovery:** a `BOOT_COMPLETED` `BroadcastReceiver` that re-reads the current
  session and reschedules/relaunches the service as needed.
- **App-open recovery:** call `focusSessionRepository.recoverOnLaunch(now)` from
  `MainActivity`/app start and route the UI to the correct state.
- Declare the service (with `foregroundServiceType`), receiver, and permissions in the
  manifest. Create the notification channel at app start.

## Files to create / change
- `feature/focus/service/FocusService.kt` (new)
- `feature/focus/service/FocusBootReceiver.kt` (new)
- `feature/focus/service/FocusAlarmScheduler.kt` (new)
- `feature/focus/service/FocusNotifications.kt` (new) — channel + ongoing notification
- `AndroidManifest.xml` (edit) — service, receiver, permissions:
  `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` or a specific type,
  `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM`,
  `WAKE_LOCK` (ring/limited use only).
- `MainActivity.kt` (edit) — call recovery on launch.

## Acceptance criteria
- [ ] Starting a session shows an ongoing notification and a running timer.
- [ ] Completing/emergency-exit stops the service and clears the notification.
- [ ] After force-stop + reopen, the session resumes in the correct state (uses domain
      recovery; add a JVM test for the recovery decision).
- [ ] Builds green in CI.

## How to verify
- JVM: recovery-decision tests (already partly in TASK-009) + scheduler input tests.
- **Device-only (cannot be done in CI — document steps):** start a 1-min session,
  background the app, confirm it completes; reboot with an active session and confirm
  restoration; verify behavior when exact-alarm permission is denied.

## Out of scope
App detection/blocking gate (TASK-013), focus screens polish (TASK-014).

## Platform honesty
OEMs may kill background services; exact alarms and `POST_NOTIFICATIONS` are
runtime-gated on API 33/34+. Implement correctly, provide fallbacks, and never claim
guaranteed background survival. See `docs/ARCHITECTURE.md`.

## Work Log
- (empty)
