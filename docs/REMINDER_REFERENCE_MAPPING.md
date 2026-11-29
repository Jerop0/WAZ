# Reminder reference — source-to-WAZ mapping

> **Reference only. Do not copy verbatim.**

## What this is

The focused archive `WADHAKKIR-REMINDER-SOURCE-REFERENCE.zip` is a subset of the
original Reminder Android project, extracted by the owner to help WAZ understand the
reference behavior without importing unrelated features.

Local (untracked) location:

```text
local-references/WADHAKKIR-REMINDER-SOURCE-REFERENCE/
```

It is **not** the missing Claude-generated WAZ implementation. It is the original
reference application.

## Licensing / content status

- The original archive has **no root project LICENSE**.
- Reuse rights are **not confirmed**. Treat this as a private engineering reference.
- Do **not** copy Kotlin source verbatim into WAZ.
- Do **not** publish the exact 100 Arabic sentences until content/publication rights
  are approved.
- The 100 prompts are editorial reflections, not Quran, hadith or transmitted adhkar.
  They must be typed separately per `docs/CONTENT_ACCURACY.md`.

## Known contents (from owner inspection)

### Strings / catalog

- 100 Arabic reflection sentences:
  - 50 intention prompts
  - 50 death / Hereafter prompts

### Source files

- `ReminderEngine.kt`
- `IntervalReflections.kt`
- `ReflectionSchedule.kt`
- `AndroidReminderNotifier.kt`
- `Receivers.kt`
- `AlarmScheduler.kt`
- `SentenceRepository.kt`
- Reminder screens
- Sentence library screen

### Tests

- 86 test annotations across nine selected reminder-related test files covering:
  - sentence rotation
  - scheduling
  - notification behavior
  - persistence

### Intervals documented in the reference

- 5 / 10 / 15 / 30 / 60 minutes

**WAZ-specific gap:** the reference does **not** implement the separately requested
1-minute active mode. WAZ must design that independently with honest reliability
messaging.

## What is explicitly NOT in the archive

- Protected Day PD2 persistence
- Daily commitment snapshots
- WAZ Room schema v9
- Unrelated Reminder features: vault, backup system, task manager, navigation,
  database schema, visual identity

## Feature mapping (to be completed after local inspection)

| Reference concept | Reference file(s) | WAZ target | Reuse approach |
|---|---|---|---|
| 100-sentence catalog | *sentence data* | `feature/reminder/data/SentenceCatalog.kt` or Room seed | Rewrite with approved/owner-authored text; keep editorial type |
| Sequential rotation | `SentenceRepository.kt`, rotation tests | `feature/reminder/domain/SentenceRotation.kt` | Reproduce algorithm; do not copy code |
| Random no-repeat | rotation tests | `feature/reminder/domain/SentenceRotation.kt` | Reproduce full-cycle no-repeat behavior |
| Interval scheduling | `ReminderEngine.kt`, `IntervalReflections.kt`, `ReflectionSchedule.kt` | `feature/reminder/domain/ReminderSchedule.kt` | Reproduce using WAZ time/preferences conventions |
| Weekday filter | `ReflectionSchedule.kt` | `feature/reminder/domain/ReminderSchedule.kt` | Reproduce |
| Quiet hours / active hours | schedule code | `feature/reminder/domain/QuietHours.kt` | Pure Kotlin, JVM-tested |
| Daily cap | schedule/notifier code | `feature/reminder/domain/DailyCap.kt` | Pure Kotlin, JVM-tested |
| Pause/resume | `ReminderEngine.kt` | preference + schedule gate | Reproduce state model |
| Alarm scheduling | `AlarmScheduler.kt`, `Receivers.kt` | `feature/reminder/data/AlarmScheduler.kt` | WAZ-native adapter using AlarmManager exact/inexact |
| Notification delivery | `AndroidReminderNotifier.kt` | `feature/reminder/data/ReminderNotifier.kt` | WAZ channels, stable ID, privacy preview |
| Reminder screens | Reminder screens | `feature/reminder/ui/` | Reuse WAZ design-system components; rewrite composables |
| Sentence library | Sentence library screen | `feature/reminder/ui/library/` | Rewrite with WAZ components |

## Test mapping (to be completed after local inspection)

| Reference test area | WAZ target test |
|---|---|
| Rotation | `app/src/test/java/com/wadhakkir/feature/reminder/domain/SentenceRotationTest.kt` |
| Schedule / recurrence | `app/src/test/java/com/wadhakkir/feature/reminder/domain/ReminderScheduleTest.kt` |
| Quiet hours + cap | `app/src/test/java/com/wadhakkir/feature/reminder/domain/QuietHoursTest.kt` |
| Notification state | `app/src/test/java/com/wadhakkir/feature/reminder/data/ReminderNotifierStateTest.kt` |
| Room persistence | `app/src/androidTest/.../ReminderRepositoryTest.kt` |
| Compose UI | `app/src/androidTest/.../ReminderScreenTest.kt` |

## Implementation rules

1. Keep all timing/schedule/rotation logic in `feature/reminder/domain/` as pure
   Kotlin with no Android imports.
2. Put platform adapters (`AlarmScheduler`, `ReminderNotifier`, receivers) in
   `feature/reminder/data/`.
3. Use WAZ's existing design-system tokens and `Wa*` components.
4. Add Room entities only if persistence is required; register them in
   `WaDhakkirDatabase`, bump the version, and add a non-destructive migration.
5. Do not import the reference app's database, navigation, task system, vault or
   backups.
6. Do not publish the exact 100 reference sentences until rights are confirmed.
   Use placeholder or owner-approved text during development.

## PD2 boundary

Protected Day persistence (WAZ-036/037) is a separate concern. This reference does
not contain it. Continue PD2 recovery as a separate workstream (TASK-022).

## Next steps

1. Extract `WADHAKKIR-REMINDER-SOURCE-REFERENCE.zip` under `local-references/`.
2. Read `REFERENCE_ONLY_DO_NOT_COPY_VERBATIM.md`.
3. Inspect each reference file and fill the mapping tables above with exact
   function/class names and behavioral notes.
4. Decide whether to use owner-approved exact text or author an independent
   editorial catalog.
5. Implement WAZ-native domain, data and UI layers following the architecture
   decisions.
