# EPIC-E10 — Intelligent Notification Engine  (Phase 3)

**Status:** 🧩 epic. **Depends on:** EPIC-E06, EPIC-E07 (reads availability + activities).

## Goal
One central scheduler — not many independent timers. Helpful, never annoying.

## Scope
- Channels per category (correct importance): wake/alarm (high; owned by E09), focus
  active (ongoing), activity times (default), quran/adhkar (user choice), daily video
  (low), new content (optional/low), daily review (low).
- Central scheduler reads weekly availability + scheduled activities and:
  groups simultaneous reminders into one, dedupes, respects quiet hours, reschedules
  eligible missed activities, builds a missed-activity summary, avoids reminder floods
  after the user returns.
- Intensity modes: quiet / balanced / frequent / custom; per-category settings; quiet
  hours; snooze; notification history; notification center screen.
- Reminder content selectable: life purpose, daily goal, verified verse, verified
  hadith, editorial advice, learning reminder, task, next activity (content via E17;
  accuracy rules apply).
- Ordinary reminders must NOT imitate alarms; only true alarms use alarm priority.

## Android tech
`NotificationManager`/channels, `POST_NOTIFICATIONS` (33+), `WorkManager` for
scheduling/rescheduling + missed summaries, `AlarmManager` only where exact timing
matters. Dedup/group keys.

## Pure domain (test first)
grouping, dedupe, quiet-hours suppression, missed-summary building, reschedule
eligibility — all JVM-tested.

## Suggested split
E10-a channels + permission · E10-b domain (group/dedupe/quiet/missed) + tests ·
E10-c WorkManager scheduler · E10-d settings + notification center · E10-e content
selection hook.

## Acceptance
Multiple simultaneous activities → one grouped notification; no duplicates; quiet hours
honored; missed items summarized (not an endless chain); intensity modes work; tested.
