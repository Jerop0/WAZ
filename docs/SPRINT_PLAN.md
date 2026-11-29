# Sprint plan

Planning model: two-week sprints, provisional capacity 15–20 points. Work runs in
sessions; a sprint is a dependency-ordered group, not a calendar promise.

| Sprint | Goal | Tasks | Points |
|---|---|---|---:|
| 0 | Audit and foundation | WAZ-001, 002, 003, 004 | 13 |
| 1 | Core experience and settings | WAZ-005, 006 | 8 |
| 2 | My Purpose and Targets | WAZ-007, 008, 009 | 18 |
| **3** | **Tasks, date/time, Today** | WAZ-011, **012**, 010, 013 | 20 |
| 4 | My Time scheduling | WAZ-014, 015, 032, **034** | 21 |
| 5 | Recurrence | WAZ-016 | 5 |
| 6 | Verification | WAZ-029, 028, 030 | 10 |
| A | Re-centering: daily content on Today | daily ayah + akhirah, nav, **033** | 8 |
| B | Focus Mode | WAZ-018, 019 | 16 |
| C | Reminder Mode (short-interval foreground service) | reminder engine | 8 |
| 7 | Worship | WAZ-017 | 8 |
| 8 | Alarms and notifications | WAZ-020, 021 | 16 |
| 9 | Personal support | WAZ-022, 023 | 10 |
| 10 | Content and library | WAZ-024, 025 | 13 |
| 11 | Data and final integration | WAZ-026, 027, 031 | 16 |

## Adjustments and reasons
1. **WAZ-012 moved from Sprint 4 to Sprint 3.** A task with a date and time cannot be
   built without the pickers; building tasks first and pickers later would ship a task
   form that can't schedule anything.
2. **Sprints 0–2 were largely executed before this plan existed** (foundation,
   settings entry + theme, the full target hierarchy). Their remaining items are
   listed in `PROGRESS.md`, not re-done.
3. **Verification sprint (6) added.** Without an emulator/device job nothing UI-level
   can honestly be marked DONE; it is placed after the core scheduling features so
   it tests real workflows, and can move earlier if the owner prefers.
4. Sprint 1's remaining settings groups ship *with* their features (no dead switches).
5. **Product re-centering (Sprint A) inserted** after a direction correction: the daily
   ayah and akhirah reflection on Today are mandatory, Focus became a first-class tab, and
   Worship moved under المزيد. This re-ordered Focus (B) ahead of Worship.
6. **WAZ-034 (weekly free-time availability) added to Sprint 4.** The weekly planner needs
   the user's declared free time, distinct from tasks, to plan against.
7. **Reminder Mode is its own sprint (C)**: a user-started short-interval (1/5-min)
   foreground service — deliberately **not** WorkManager periodic (15-min floor).

## Current position
Sprints 4 and A–B are implemented and awaiting device verification (WAZ-030); WAZ-034
(free-time availability) just landed. Next: **Sprint C — Reminder Mode**, then WAZ-033
(Qur'an text review) and the worship vertical.
