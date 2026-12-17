# Reminder reliability on a real phone

**Status: REAL DEVICE TEST PENDING — OWNER DEVICE REQUIRED.**
No phone was connected on 2026-12-17. Emulator and JVM results do not count for this sheet.

## What the app does (from the code)

| Case | Behaviour |
|---|---|
| Scheduling | One `AlarmManager` alarm per family (general, prayer, adhkar, Adhan), each re-armed after it fires |
| Exact access granted | `setExactAndAllowWhileIdle` |
| Exact access denied | `setAndAllowWhileIdle`: approximate; Doze may hold it back, often by minutes and sometimes longer |
| General reminder at a fixed time, over 2 h late | skipped |
| Adhkar over 3 h late | skipped |
| Prayer advance reminder more than 15 min past the prayer time; follow-up over 60 min late | skipped |
| General reminder arriving inside quiet hours | skipped; prayer and adhkar are independent of quiet hours |
| Same slot again within 6 h (clock set back, times recalculated) | skipped |
| Reboot, app update, time or zone change | alarms re-armed for the next future slot; missed ones are not replayed |
| Exact access granted later | all families re-armed |
| Exact access revoked | Android stops the app and cancels exact alarms; they return as approximate when the app next runs |
| **Force stop** | Android cancels the alarms and blocks receivers **until the user opens the app**. This cannot be worked around |

## Preparation

1. Install the debug APK from the CI run being tested. Note its commit.
2. Open the app, allow notifications, pick a city, enable prayer, adhkar and general reminders.
3. On a computer with `adb`: `tools/device/reminder_reliability.sh info`. The `emulator` line must be empty or 0.
4. After each test: الإشعارات ← سجل وصول التذكيرات ← مشاركة تقرير الوصول. Attach the text to the result.

Without a computer, use the phone's own settings for Battery Saver and restrictions, and the in-app report.

## Matrix

Device: ______ · Android/API: ______ · Commit: ______ · Time zone: ______ · Date: ______

| # | Condition | How | Expected | Scheduled | Received | Late | Notification seen / correct page | Result |
|---|---|---|---|---|---|---|---|---|
| 1 | Screen on, app open | wait for a slot | on time, once | | | | | PENDING |
| 2 | Screen off, locked 30–60 min | leave the phone idle and unplugged | once; lateness recorded | | | | | PENDING |
| 3 | Forced Doze, exact granted | `doze` | close to on time | | | | | PENDING |
| 4 | Forced Doze, exact denied | revoke in settings, open the app, `doze` | late but within limits, or logged as skipped | | | | | PENDING |
| 5 | Battery Saver | `saver` | once; lateness recorded | | | | | PENDING |
| 6 | Background restricted | system settings, or `bucket restricted` | may be held back; no burst when lifted | | | | | PENDING |
| 7 | Notifications denied, then allowed | system settings | BLOCKED in the log, then POSTED | | | | | PENDING |
| 8 | One channel off, then on | system settings | only that family blocked; the app says so | | | | | PENDING |
| 9 | Process killed | `kill` | alarm survives | | | | | PENDING |
| 10 | Reboot | restart; do not open the app | next slot arrives; no replay | | | | | PENDING |
| 11 | App update | install a newer APK over it | next slot arrives | | | | | PENDING |
| 12 | Time zone changed | system settings | prayer times and alarms move | | | | | PENDING |
| 13 | Clock set back 1 h after a reminder | system settings | not shown twice | | | | | PENDING |
| 14 | Daylight-saving day | Cairo: last Friday of April, last Thursday of October | correct local time | | | | | PENDING |
| 15 | Master switch off, then on | in the app | nothing, then resumes | | | | | PENDING |
| 16 | Pause for an hour; quiet hours | in the app | nothing inside the window | | | | | PENDING |
| 17 | Three families in one hour | set close times | all three arrive | | | | | PENDING |
| 18 | Offline during content sync | aeroplane mode | reminders unaffected | | | | | PENDING |
| 19 | Force stop | `force-stop` | nothing until the app is opened, then resumes | | | | | PENDING |
| 20 | Adhan, short tone, per prayer | enable one prayer | only that prayer; correct minute | | | | | PENDING |
| 21 | Adhan in silent mode and in Do Not Disturb | phone settings | no sound; notification present | | | | | PENDING |
| 22 | Full Adhan: stop action, call, headset removal | needs a licensed recording | stops at once | | | | | BLOCKED: audio asset |

Run `tools/device/reminder_reliability.sh reset` when finished.

Result: ☐ passed ☐ failed. Tested by: ______

Platform reference (checked 2026-12-17): https://developer.android.com/develop/background-work/services/alarms
