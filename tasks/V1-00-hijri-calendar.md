# V1-00 — Hijri date + calendar (Umm al-Qura)

- **Epic:** V1 · **Priority:** P0 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** — · **Est:** M
- Implemented in this commit. See `docs/HANDOFF_V1_RESTRUCTURE.md` §7.

## What was built
- `core/time/HijriDates.kt` — Umm al-Qura via `java.time.chrono.HijrahChronology` (native
  since minSdk 26; no fallback algorithm). Gregorian↔Hijri, ±1-day adjustment, Arabic month
  names, month-grid model. Recalculates from the device's current local date; no stored
  stale date; offline.
- `core/data/prefs/AppPrefs.kt` — `hijriAdjustment` (−1/0/+1), default 0, clamped.
- Today (`feature/today/TodayScreen.kt` + `TodayViewModel.kt`) — Hijri line under the
  Gregorian date (e.g. «21 جمادى الآخرة 1448 هـ»), tappable → calendar.
- `feature/hijri/ui/HijriCalendarScreen.kt` — month nav (prev/next + jump-to-today), today
  highlight, Friday distinct (accent), Gregorian under each Hijri day, RTL grid starting
  Saturday, Umm al-Qura convention note.
- Settings (`feature/settings/SettingsScreen.kt`) — ±1-day adjustment with live preview.
- Routing: `Routes.HIJRI_CALENDAR` in `Destinations.kt` + `AppRoot.kt`.
- Tests: `app/src/test/.../core/HijriDatesTest.kt` (round-trip, adjustment, month invariants,
  today-highlight, Friday flag).

## Convention
Umm al-Qura (أم القرى), default adjustment 0. Local moon-sighting may differ ±1 day → user
adjustable. Adjustment affects only the displayed Hijri date + calendar, never the Gregorian
system date or prayer-time math.

## Not verified
No Android SDK / JDK in the authoring environment → not compiled or run. Owner reviews on
device + CI compiles.

## Work Log
- Added HijriDates + prefs + calendar screen + Today line + settings control + unit test;
  wired route. No Room change (adjustment in DataStore).
