# Adhan at the prayer time (2026-12-17)

Scope: workstream 4. Details, limits and how to add a recording: `docs/ADHAN_AUDIO.md`.

## Work Log
- New: `Adhan.kt` (pure rules, catalog), `AdhanPrefs`, `AdhanPlayer`, `AdhanReminder.kt` (channels, scheduler, receiver),
  `AdhanPlaybackService`, `AdhanSettingsScreen`. DataStore only; no Room change.
- Wired into `NotificationCoordinator`, the prayer screen (city, method and Asr changes re-arm it) and the delivery log.
- Tests: JVM `AdhanTest`; instrumented `AdhanTest` (preferences, player cleanup, missing and damaged files, settings screen).
  `silence.wav` in androidTest is generated silence, not an Adhan.

OWNER AUDIO ASSET REQUIRED. DEVICE NOT VERIFIED.
