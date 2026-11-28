# EPIC-E09 — High Alarm Engine  (Phase 2)

**Status:** 🧩 epic — split into TASK-0xx before working. **Depends on:** TASK-010/011
patterns.

## Goal
Help the user wake up and START the day — not just a loud notification. A system
separate from ordinary notifications, flowing into the day plan + purpose.

## Scope
- Alarm categories: wake-up, personal daily, scheduled worship, focus-session, custom
  goal. Each: time, days/recurrence, label, target activity, sound, vibration, snooze,
  optional challenge.
- **Pure domain (test first):** next-fire computation, snooze math, recovery after
  boot / `TIME_SET` / `TIMEZONE_CHANGED`. No Android imports.
- **Platform:** `AlarmManager.setAlarmClock()` / `setExactAndAllowWhileIdle`; exact-alarm
  permission handling (`SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM`); `USE_FULL_SCREEN_INTENT`
  for the ringing screen over lock (restricted to alarm-class apps on 14+ — justify);
  `AudioAttributes.USAGE_ALARM`, volume handling, vibration patterns; foreground media
  playback service for the ring; `WAKE_LOCK` for the ring window only; `BOOT_COMPLETED`
  restoration; alarm persistence in Room.
- **Ring screen:** large clock, label, target activity, sound, vibration, snooze,
  dismissal challenge, next alarm.
- **Wake-up challenges (optional, configurable):** math, memory, QR, NFC, movement,
  walk-to-room, typing a phrase, short educational question. Always allow emergency
  dismissal; never unsafe/impossible-to-disable.
- **Post-dismiss:** "صباح الخير" → today's purpose, first activity, schedule, one
  verified reminder, start-day button.
- **Compatibility screen:** explain DND/Total-Silence/OEM limits honestly; a Test Alarm
  button. Never promise bypassing every silent/DND/force-stop state.

## Reference projects (study patterns, respect licenses — see docs/CONTENT_ACCURACY is
for content; for code licenses see below)
malarm (MIT — exact alarms, persistence, reboot/timezone recovery, lock-screen),
Alarmy / Sleep as Android / BarcodeWake (challenge UX, behavior to emulate not copy).
**License rule:** MIT allows reuse with notices; GPL code must NOT be copied into this
project without a license-compatibility decision. GitHub availability ≠ free reuse.

## Suggested task split
E09-a domain + tests · E09-b AlarmManager scheduler + permissions · E09-c ring service
+ full-screen screen · E09-d boot/time recovery · E09-e challenges · E09-f post-dismiss
+ compatibility screen.

## Acceptance (epic-level)
Alarms fire exactly where permitted, survive reboot/timezone, ring over lock with alarm
audio, offer optional challenges + emergency dismiss, and lead into the day plan. All
device-only behavior documented with manual steps; all pure logic unit-tested.
