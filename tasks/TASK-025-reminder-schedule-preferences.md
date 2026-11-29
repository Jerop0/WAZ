# TASK-025 — Reminder schedule, interval plan and preferences

- **Epic:** Reminder + Notifications
- **Phase:** Reminder 2
- **Priority:** P0
- **Status:** tasks (backlog)
- **Depends on:** TASK-023, TASK-024
- **Estimate:** M

## Why
The user wants purposeful reminders without complicated settings or notification spam.

## Scope
Persist reminder preferences using WAZ conventions:
- Enabled/disabled.
- One or more fixed reminder times.
- Active weekdays.
- Pool: intention / Hereafter / both.
- Sequential/shuffled rotation.
- Primary short-interval choices: 1 minute (advanced user-started active session) and 5 minutes.
- The 1-minute option must be explicitly user-started, visibly active and include an honest reliability note.
- Do not expose every reference-app option in the main UI. Additional intervals only by owner request.
- Active-hours window, quiet hours and daily cap.
- Pause for a period, resume and stop.
- Last attempt/status and next reminder.
- Preview/test action.
- Schedule model remains separate from Android delivery.

Fixed-time and repeating active-session modes are different scheduling modes. Prevent accidental overlapping timers.

## Android constraints
- WorkManager periodic minimum is 15 minutes; cannot implement 1/5-minute delivery.
- Fixed times may use AlarmManager exact delivery when permitted and an inexact fallback otherwise.
- Short-interval active mode may need a visible foreground service and ongoing notification; Doze/OEM limits still apply.
- Evaluate quiet hours, selected weekdays, pause and daily cap before scheduling.

## Acceptance criteria
- [ ] Preferences survive restart.
- [ ] Fixed times/weekdays calculate correct next occurrences.
- [ ] Quiet hours/active hours work, including crossing midnight.
- [ ] 1-minute mode is explicit and visibly user-started.
- [ ] 5-minute mode is implemented within Android limits.
- [ ] No duplicate schedulers.
- [ ] Time-zone and wall-clock changes reconcile state.

## Out of scope
No general task/calendar changes, continuous polling or delivery guarantees.

## References
docs/HANDOFF_OPENCODE.md · docs/ANDROID_TOOLING.md · official Android AlarmManager/WorkManager documentation.

## Work Log
Pending recovery audit. Previous agent reported schedule logic locally; inspect and reuse.