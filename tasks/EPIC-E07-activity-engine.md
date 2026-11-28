# EPIC-E07 — Daily activity engine  (Phase 3)

**Status:** 🧩 epic. **Depends on:** EPIC-E06, TASK-007 (purpose linking).

## Goal
Separate from availability: create schedulable activities across categories and run the
user's day.

## Scope
- Categories: Worship (quran, morning/evening adhkar, prayer, memorization, revision,
  reflection), Learning, Personal goals, App content (daily video/article/reminder/
  verse/hadith/advice).
- Activity fields: title, category, start time, duration, recurrence (daily/weekly/
  selected weekdays/custom), selected days, linked content/task, reminder settings,
  focus settings, completion condition, rescheduling preference, optional `purposeId`.
- **Multiple activities per hour** (e.g. 7pm: 5-min video + 10-min quran + 25-min goal).
- Prevent real overlapping durations unless user allows parallel; clear conflict
  warning (uses E06 availability + other activities).
- Completion + reschedule + missed handling. Explain the link small-task → big goal.

## Pure domain (test)
recurrence expansion, overlap/conflict detection, multi-per-hour packing, missed
detection, reschedule suggestion.

## Suggested split
E07-a data + domain + tests · E07-b create/edit activity UI · E07-c recurrence +
conflict UI · E07-d completion/missed/reschedule · E07-e Today integration (next action).

## Acceptance
Create one-time + recurring activities, multiple per hour, conflicts warned, completion
+ reschedule + missed all work and feed Today + E10; tested.
