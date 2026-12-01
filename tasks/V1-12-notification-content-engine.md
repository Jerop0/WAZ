# V1-12 — Notification content-selection engine (highest priority)

- **Epic:** V1 · **Priority:** P0 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-02, V1-09, V1-10 · **Est:** L
- See HANDOFF §6 (AlarmManager, not WorkManager-15min).

## Why
Frequent, meaningful reminders even when the app is closed, drawn from ALL approved content
— not only the 100 sentences. Those 100 stay the Today "تذكير اليوم" source.

## Scope (code-level)
- `feature/reminder/domain/NotificationContentSelector.kt` (pure, tested): choose next item
  from a pool spanning: 100 sentences, posts, short reminders, videos, Quran verses, verified
  hadith, character/intention items. Track recently-shown (ids + type), avoid immediate
  repeats, diversify topic + type, graceful fallback when a type is empty. Never fabricate to
  fill a slot.
- Persist recently-shown history (DataStore or a small Room table) separate from the Today
  rotation state.
- Deep links: tapping a notification opens its content in-app (post/video/ayah/hadith). Add
  intent extras (contentType,id) handled in `MainActivity` → navigate to the right screen
  (extend the existing `EXTRA_OPEN_SCREEN` pattern in `ReminderNotifier`).
- Cadence: reuse `ReminderAlarmScheduler` (AlarmManager) for ~30–60 min default, user
  configurable higher; reuse existing quiet-hours/active-hours/daily-cap/pause controls in
  `ReminderSettings`. Prevent duplicate scheduling; stable channels/IDs; reschedule on
  boot/time/zone (receivers exist).
- Keep the 100-sentence rotation for Today's تذكير اليوم untouched.

## DB
Optional small "shown history" table → next sequential version, additive.

## Acceptance
- [ ] Notifications select across content types with no immediate repeats + topic diversity;
      tapping deep-links to in-app content; cadence configurable; reuses AlarmManager; honest
      about OEM/Doze delays; 100 sentences remain the Today source.

## Work Log
- (empty)
