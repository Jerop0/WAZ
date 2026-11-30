# TASK-031 — Focus Mode: app-restriction integration (device-verified)

- **Epic:** E08 Focus · **Phase:** 2 · **Priority:** P0 · **Status:** tasks
- **Depends on:** TASK-030 (Dhikr Tap landed), existing Protected Day RestrictionService
- **Estimate:** M

## Why
The Focus foreground service, mm:ss persistent notification, task/goal association, and
custom duration are now in. The remaining Focus gap from the product list is actually
**blocking the selected distracting apps during the session**, not just displaying "focus
is active". This task wires Focus into the existing Protected Day restriction engine so
the user can select apps to block for the duration of a specific Focus session.

## Scope — build exactly this
1. **Per-session restricted packages (DB schema v10 → v11, additive):** add a nullable
   `restrictedPackages` CSV column to `focus_session`. Default empty string. Migration test
   asserts v11 + a round-trip of the new column.
2. **FocusAppSelectionRepository** (`feature/focus/data/`): DataStore-backed set of package
   names the user wants blocked by default during any Focus session. Reuses the same
   DataStore store as Protected Day's `AppSelectionRepository` only if that doesn't conflict
   with that repository's keys; otherwise use `focus_prefs`.
3. **Focus app-picker screen** (`feature/focus/ui/FocusAppPickerScreen.kt`): lists installed
   launcher apps (via PackageManager + the `<queries>` entry already in the manifest),
   checkbox per app, "Done" persists the selection. Route `FOCUS_APP_PICKER` added to
   `Destinations.kt` and wired in `AppRoot`.
4. **ConfigCard extension:** show the current selection count + an "Edit blocked apps"
   button that navigates to the picker. At session start, pass the current selection into
   `FocusRepository.start(..., restrictedPackages = ...)`.
5. **Restriction engine integration:** extend
   `ProtectedDayRestrictionManager` (or make a parallel `FocusRestrictionManager`) so that
   when a Focus session is ACTIVE, any package in that session's `restrictedPackages`
   triggers the same `BlockingActivity` + accessibility fallback, in addition to Protected
   Day commitments. Must respect the Focus session state — resume blocking on Resume, stop
   on Complete/Abandon.
6. **Blocking screen** reuses `BlockingActivity`; add a header line "وقت التركيز نشط" with
   the dhikr-style countdown so the user knows why.

## Acceptance criteria
- [ ] User can select installed apps to block from `FocusAppPickerScreen`.
- [ ] Opening a blocked app during an ACTIVE session shows `BlockingActivity`.
- [ ] Pause/Resume toggles blocking off/on without ending the session.
- [ ] Complete/Abandon clears the Focus block list for the engine.
- [ ] Protected Day blocking still works unchanged (regression check).
- [ ] Schema migration test: builds v1 → v11 on real SQLite; `restrictedPackages`
      round-trips with insert+read.
- [ ] `./gradlew testDebugUnitTest assembleDebug` green in CI.
- [ ] Owner-device-verified: on a real phone, blocking triggers and clears cleanly for 3
      typical apps (Instagram, TikTok, generic browser) under both the UsageStats-only mode
      and the AccessibilityService-enhanced mode. Tested across backgrounding + reboot.

## Out of scope
- Any DB changes to non-focus tables.
- Changes to Protected Day's commitment logic or UI.
- A separate reminder/notification system (Reminder Mode).

## Device-only notes
Compose / JVM tests cannot prove that a phone's launcher actually brings up the blocking
screen. Only CI compile + unit coverage of the selection/intent logic can be automated.
Real-device verification (OEM battery optimisation, Doze whitelist, foreground service
limits on Android 14+) is a required part of DONE for this task.

## Work Log
- (empty)
