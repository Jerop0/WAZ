# Product backlog

Owner of every task: **Implementation Agent**. Product decisions: the product owner.
Priority P0–P3. Points are Fibonacci (relative effort, not hours). Statuses:
BACKLOG · READY · IN PROGRESS · BLOCKED · DONE. Live status is in `PROGRESS.md`.

**Definition of DONE:** acceptance criteria met, logic covered by automated tests, CI
build + tests green. UI tasks additionally need device/emulator verification
(WAZ-029/030) before DONE — until then they stay IN PROGRESS with evidence listed.

## Summary
| ID | Task | Pri | Pts | Depends on |
|---|---|---:|---:|---|
| WAZ-001 | Audit actual app and repository | P0 | 3 | — |
| WAZ-002 | Screen inventory and gap matrix | P0 | 2 | 001 |
| WAZ-003 | Navigation and information architecture | P0 | 3 | 002 |
| WAZ-004 | Stabilize foundation and shared components | P0 | 5 | 003 |
| WAZ-005 | Global settings entry point and settings screen | P0 | 5 | 004 |
| WAZ-006 | User preferences persistence | P0 | 3 | 004 |
| WAZ-007 | Complete My Purpose CRUD | P0 | 5 | 004 |
| WAZ-008 | Complete target hierarchy | P0 | 8 | 007 |
| WAZ-009 | Target details, progress and milestones | P1 | 5 | 008 |
| WAZ-010 | Link tasks and activities to targets | P0 | 5 | 008, 011 |
| WAZ-011 | Task creation and editing workflow | P0 | 5 | 004 |
| WAZ-012 | Date and time selection components | P0 | 5 | 004 |
| WAZ-013 | Today connected to real data (tasks + goals) | P0 | 5 | 010, 011 |
| WAZ-014 | Weekly schedule overview | P0 | 8 | 011, 012 |
| WAZ-015 | Daily timeline and schedule editing | P0 | 5 | 014 |
| WAZ-016 | Recurring schedule and conflict handling | P1 | 5 | 015 |
| WAZ-017 | Worship tracking and persistence | P1 | 8 | 004 |
| WAZ-018 | Focus Mode session engine | P1 | 8 | 011 |
| WAZ-019 | App selection and focus restrictions | P1 | 8 | 018 |
| WAZ-020 | Reliable alarms | P1 | 8 | 012 |
| WAZ-021 | Smart notification engine | P1 | 8 | 011, 016 |
| WAZ-022 | Unlock Moment | P2 | 5 | 019, 021 |
| WAZ-023 | Rescue My Day | P2 | 5 | 015 |
| WAZ-024 | Zad content experience | P2 | 5 | 004 |
| WAZ-025 | Personal PDF library and reader | P2 | 8 | 004 |
| WAZ-026 | Data export and backup foundation | P1 | 5 | 011 |
| WAZ-027 | Full application integration testing | P0 | 8 | most |
| **WAZ-028** | Room schema export + migration tests (v1→v2→v3→…) | P0 | 3 | 029 |
| **WAZ-029** | CI emulator job: instrumented DB + Compose UI tests | P0 | 5 | 004 |
| **WAZ-030** | Device verification pass (real phone) | P0 | 2 | 029 |
| **WAZ-031** | Externalize strings (`values-ar` + fallback) | P2 | 3 | 004 |
| **WAZ-032** | Target progress counts linked tasks | P1 | 3 | 010 |
| **WAZ-033** | Scholarly review of bundled Qur'anic text | P0 | 3 | — |
| **WAZ-034** | Weekly free-time availability selector | P0 | 5 | 014 |

Bold IDs were added by the audit. Estimate changes: WAZ-012 is implemented together with
WAZ-011 (a task cannot be scheduled without the pickers), so they share one sprint.

## Detailed acceptance criteria — next sprints

### WAZ-011 — Task creation and editing workflow (P0, 5)
Tasks are a new table `task`, separate from goals, linked to any goal by id.
- [ ] Fields: title, notes (optional), category, linked goal/target (optional, via `PurposePickerDialog`), priority, planned date (optional), start time (optional), end time or duration (optional), all-day flag, recurrence (never / daily / selected weekdays), completion.
- [ ] Create from Today, from a goal's detail, and from My Time.
- [ ] Save waits for success; validation errors are shown in Arabic; Save is idempotent (no duplicates on repeat taps).
- [ ] Edit, reschedule, complete, reopen, archive; restore archived.
- [ ] No date/time is invented: a task without them stays **unscheduled**.
- [ ] Schema migration v3→v4 is additive; existing goals untouched.
- [ ] Unit tests: validation, duration math, idempotent save, archive/restore.

### WAZ-012 — Date and time selection (P0, 5)
- [ ] Date picker, start-time picker, end-time picker (Material 3 `TimePicker`), duration shown and kept consistent.
- [ ] End before start is rejected with a clear message; all-day hides times.
- [ ] Stored as local calendar day + minutes-of-day (wall-clock, DST-safe).
- [ ] Editing an existing task pre-fills its values; values persist after restart.
- [ ] Unit tests: duration, validation, DST days, picker bridge.

### WAZ-010 — Link tasks and activities to targets (P0, 5)
- [ ] A task's linked goal is shown on the task and the task appears on the goal's detail.
- [ ] Archiving a goal never deletes its tasks; they show as unlinked-to-active-goal.
- [ ] WAZ-032 follows: goal progress includes linked tasks.

### WAZ-013 — Today on real data (P0, 5)
- [ ] Today lists today's tasks (scheduled by time, then unscheduled due today) plus today's goal steps.
- [ ] Complete/reopen in place; next item is obvious; first-use state is useful.

### WAZ-014 — Weekly schedule overview (P0, 8)
- [ ] Current week shown; previous/next week navigation; day selection; today marked.
- [ ] Scheduled tasks load from Room and appear on the right day/time; unscheduled tasks listed separately.
- [ ] Create from a chosen day; edit and move to another day/time.
- [ ] Changes survive restart; useful empty state; unit tests for week math (first day of week, DST).

### WAZ-015 — Daily timeline and editing (P0, 5)
- [ ] Vertical hourly timeline for the selected day; tap an empty hour to create at that time; tap a task to edit.
- [ ] Current-time indicator on today; overlapping tasks shown side by side or flagged.

### WAZ-016 — Recurrence and conflicts (P1, 5)
- [ ] Recurring tasks expand into occurrences per day; per-occurrence completion.
- [ ] Conflict warning when timed tasks overlap (user may still save).

### WAZ-034 — Weekly free-time availability selector (P0, 5)
Distinct from tasks: the user declares which hours they are usually free, and the
scheduler reads that declaration. Absence of a selection is **unspecified**, never "free".
- [x] 7 days × 24 hourly cells; tap to select, tap again to deselect.
- [x] Contiguous selections read back as ranges; multiple periods per day; each day independent.
- [x] Stored in its own Room table (`availability`), separate from tasks; schema v7→v8 additive; existing tasks untouched.
- [x] Survives restart; clear-day and clear-all with confirmation.
- [x] My Time shows the selected day's declared free ranges and an entry to edit them.
- [x] Scheduling an activity outside declared free time shows a warning but never blocks or auto-moves it; a day with no declaration raises no warning.
- [x] Unit tests (range merge, per-day independence, outside-availability, free-minus-busy) + migration/DAO round-trip on real SQLite.
- [ ] Device/emulator verification (WAZ-030) before DONE.

### WAZ-033 — Scholarly review of bundled Qur'anic text (P0, 3)
- [ ] Every bundled āyah's Arabic (Hafs) and surah/āyah reference verified against a
      trusted muṣḥaf source; currently transcribed and marked **not yet verified**.
- [ ] No AI-generated Qur'anic text; editorial reflections stay typed-separate and unattributed.

### WAZ-005 / WAZ-006 — Settings (P0, 5 + 3)
- [x] Gear on every tab + entry in المزيد; theme persisted and applied.
- [ ] Scheduling group (first day of week, 12/24-hour time) — added with WAZ-014.
- [ ] Notifications / focus / alarms / data groups — added with those features.

### WAZ-029 — CI emulator job (P0, 5)
- [ ] A CI job boots an emulator and runs `connectedDebugAndroidTest`.
- [ ] Instrumented tests: Room DAO round-trips, migration 1→2→3(→4), key Compose flows (create goal, create task, settings theme).

## Later sprints (summary criteria)
- **WAZ-017 Worship:** prayer log per day (5 prayers, user-controlled), Quran plan + daily portion + progress, adhkar with sourced texts only, history; no gamified shaming.
- **WAZ-018/019 Focus:** session start/pause/resume/end that survives process death (uses existing math), history, foreground service, user-selected apps, honest permission flow (Accessibility/UsageStats), emergency exit; no DNS/VPN/keylogging/browser monitoring.
- **WAZ-020 Alarms:** create/edit, one-time + weekly, sound, vibration, snooze, exact-alarm permission flow, reboot rescheduling, optional math challenge; honest DND/OEM limits.
- **WAZ-021 Notifications:** channels per category, task/worship reminders, grouping, de-duplication, quiet hours, permission-denied path.
- **WAZ-022/023:** Unlock Moment (configurable, never unavoidable); Rescue My Day (remaining time, 5–30 min suggestions linked to goals, reschedule, no shaming).
- **WAZ-024/025:** Zad with source metadata for every religious item; PDF library via SAF with persisted URI permission, reader, progress, bookmarks.
- **WAZ-026:** local export/import of all user data without duplicates.

## Mapping from the earlier task files
The earlier `tasks/` files remain as history; this backlog supersedes them.
TASK-007 → WAZ-008/009 · TASK-010–014 → WAZ-018/019 · TASK-015 → WAZ-004 ·
TASK-016 → WAZ-004 (fonts done) · TASK-017 → WAZ-029 · TASK-018 → WAZ-028 ·
TASK-019 → WAZ-004 · EPIC-E06/E07 → WAZ-011–016 · E09 → 020 · E10 → 021 · E11 → 022 ·
E12 → 023 · E13–E15 → 017 · E16/E17 → 024 · E18 → 025 · E19 → 008/009 · E20 → 005/006 ·
E23 → 004.
