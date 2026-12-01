# V1-11 — Automatic prayer times (city, no GPS) + advance reminders

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** — · **Est:** L
- See HANDOFF §6 (no location permission).

## Why
Prayer screen must give automatic daily times from a manually selected city (NO GPS / no
background location) and a simple advance (pre-Adhan) reminder per prayer.

## Scope (code-level)
- **City selection (no permission):** bundle `assets/cities.json` (name_ar, country,
  lat, lon). `CityRepository` loads/searches it. User picks a city once; store
  city+country+lat+lon (the `prayer_time` entity already has these columns — reuse; add a
  small DataStore "selected city" for the default so each day inherits it). Allow changing
  city. Never substitute Cairo/any city silently; if none chosen, prompt to choose.
- **Calculation:** add a prayer-times calculation (pure domain, JVM-tested) from lat/lon +
  date + method (methods enum already exists in `PrayerTimeEntity.CalculationMethod`).
  Either implement the standard sun-angle algorithm in `feature/prayer/domain/PrayerTimes.kt`
  or add a small vetted library (document choice + license in `libs.versions.toml`).
  Recompute when the date changes; use device clock/zone (reuse `WaDates`).
- **Reminders:** per-prayer enable/disable + configurable advance minutes. Reuse the
  AlarmManager chain pattern from `feature/reminder/data/ReminderAlarmScheduler` (exact +
  inexact fallback) and the Boot/TZ receivers to reschedule on reboot/time/zone change.
  New channel for prayer reminders in a notifier. Respect notification + exact-alarm
  permission; do NOT promise exact delivery; no full Adhan audio (no approved asset).
- Store scheduled minutes into the existing `prayer_time` row; may add columns
  (reminderAdvanceMinutes, perPrayerReminder flags) → next sequential migration if needed.

## DB
Only if adding reminder columns → next sequential version, additive.

## Acceptance
- [ ] City chosen manually (no location permission in manifest); times computed per city +
      date; recompute on date/tz change + reboot; per-prayer advance reminder toggles;
      honest about delivery limits. 🔶 Default method per city = owner confirm.

## Work Log
- (empty)
