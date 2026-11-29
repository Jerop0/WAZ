# TASK-026 — Android notification channels and delivery engine

- **Epic:** Reminder + Notifications
- **Phase:** Reminder 3
- **Priority:** P0
- **Status:** tasks (backlog)
- **Depends on:** TASK-024, TASK-025
- **Estimate:** L

## Why
A calculated timestamp is not a delivered reminder. WADHAKKIR must deliver useful notifications honestly, privately and without piling up entries.

## Scope
- Audit existing WAZ notification/channel code first; reuse it if present.
- Focused channels: scheduled remembrance, repeating reminder, low-interruption reminder. Alarm channel only for real wake-up alarms.
- Check POST_NOTIFICATIONS/global permission and per-channel state.
- Show blocked/disabled status and direct Android settings route.
- Stable notification ID for repeating sentence stream; update/replace the prior notification.
- Generic lock-screen preview by default; user may opt to show sentence text.
- Tap opens exact reminder; actions limited to open/continue and pause where useful.
- Respect quiet hours, selected days, pause and daily cap.
- Honest delivery records: scheduled/attempted/displayed/blocked only when known.
- Skip stale events; do not replay missed-reminder backlogs.
- Reconcile after reboot, app update, date/time/time-zone change and exact-alarm permission change.
- Ordinary reminders must not imitate alarm priority.

## Acceptance criteria
- [ ] Permission denied is clearly represented.
- [ ] Blocked channel is clearly represented.
- [ ] Stable ID prevents accumulation.
- [ ] Lock-screen privacy preference works.
- [ ] Content tap opens exact reminder.
- [ ] Pause/quiet hours suppress delivery.
- [ ] Reboot/time-zone/exact-alarm changes reconcile.
- [ ] No periodic WorkManager for 1/5-minute delivery.
- [ ] Unit/repository/instrumented tests pass.

## Out of scope
No general notification-center redesign, unrelated alarms or false delivered status.

## References
docs/HANDOFF_OPENCODE.md · docs/ANDROID_TOOLING.md · official Android notification/alarm documentation.

## Work Log
Pending recovery audit.