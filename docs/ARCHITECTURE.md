# Architecture

## Layers
```
Compose UI  ──>  ViewModel (StateFlow UiState)  ──>  Repository  ──>  Room DAO / Platform APIs
                                   │
                                   └──>  domain/ (pure Kotlin: engines' math, JVM-tested)
```

## Package map (`app/src/main/java/com/wadhakkir/`)
```
WaDhakkirApp.kt              Application; builds AppContainer
MainActivity.kt             Single activity; sets theme + RTL; hosts Compose
core/
  designsystem/
    theme/                  Atlantic Fresh: Color, ExtendedColors, Theme, Type, Shape, Spacing
    component/              WaCard, WaPrimaryButton, WaSecondaryButton, SectionHeader, ComingSoonScreen
  data/db/                  WaDhakkirDatabase, Converters
  di/                       AppContainer (manual DI)
feature/
  purpose/                  MY PURPOSE: data (entity/dao/repo), ui (ViewModel, screens)
  today/                    TODAY dashboard
  focus/
    domain/                 FocusSession math + state machine (pure, tested)
    (data/ service/ ui/)    TO BUILD: persistence, foreground service, app gate, screens
navigation/                 TopDestination, Routes, AppRoot (NavHost + bottom bar)
```

## The three engines (target design)

### 1. Focus Engine  (`feature/focus/`)
- `domain/` (DONE): `FocusSession`, `FocusSessionState`, `CompletionCondition`,
  `FocusSessionMath` — progress + recovery from stored timestamps.
- `data/` (TODO TASK-010): Room `FocusSessionEntity` + DAO + repository; persist id,
  start, planned duration, state, completion condition, restricted/allowed packages.
- `service/` (TODO TASK-011): a foreground `Service` showing the ongoing session;
  `AlarmManager` to fire start/end; `BOOT_COMPLETED` receiver to restore; recompute
  state via `FocusSessionMath.recoverState` on app open.
- app gate (TODO TASK-013): detect foreground app (AccessibilityService vs
  UsageStatsManager — compare) and show the "why are you opening this?" gate for
  user-selected restricted apps. Honest fallback where the OS won't allow it.
- `ui/` (TODO TASK-014): timer screen, config, gate screen.

### 2. High Alarm Engine  (`feature/alarm/`, EPIC-E09)
- Pure domain: next-fire computation, snooze, recovery after boot/time-change.
- Platform: `setAlarmClock`, `USE_FULL_SCREEN_INTENT`, `USAGE_ALARM` audio,
  vibration, wake lock (ring window only), `BOOT_COMPLETED`, `TIME_SET`/`TIMEZONE_CHANGED`.
- Wake-up challenges (math/QR/typing/movement) — optional, configurable.
- Separate from notifications; only true alarms use alarm priority.

### 3. Intelligent Notification Engine  (`feature/notifications/`, EPIC-E10)
- Central scheduler reading availability + activities; groups simultaneous reminders,
  dedupes, respects quiet hours, summarizes missed, reschedules eligible.
- Channels per category with correct importance. Reminders must not imitate alarms.

## Central concept wiring: MY PURPOSE
`feature/purpose/` holds the life→daily hierarchy. Activities (EPIC-E07), focus
sessions, alarms, and unlock/reminder content all reference a `purposeId`, so the app
can always answer "why am I doing this?" See `ROADMAP.md` for how the engines connect
through one activity/schedule service.

## Data model (current + planned)
- `purpose` (DONE): id, level, text, parentId, isPrimaryDaily, timestamps.
- `focus_session` (TODO): mirrors `FocusSession`.
- `activity`, `availability_cell`, `alarm`, `notification_log`, `content_item`,
  `hadith`, `goal`, `pdf_doc` … added as their epics are built. Each schema change =
  Room version bump + migration (TASK-018).
