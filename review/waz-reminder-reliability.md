# Reminder reliability (2026-12-17)

Scope: workstream 3. Overlay grouping not touched.

## Work Log
- `ReminderDeliveryLog`, `DeliveryPolicy`, `ReminderDiagnostics`: local log of the last 200 alarms, no text, not backed up.
- Late, duplicate and quiet-hours skips in the general and adhkar receivers; duplicates and logging in the prayer receiver.
- `ExactAlarmPermissionReceiver` re-arms every family. Before this only general reminders became exact.
- Notifications screen: last five results and a user-started share.
- Harness `tools/device/reminder_reliability.sh`; test sheet `docs/DEVICE_TEST_REMINDERS.md`.
- Tests: `ReminderDeliveryLogTest`.

REAL DEVICE TEST PENDING — OWNER DEVICE REQUIRED.
