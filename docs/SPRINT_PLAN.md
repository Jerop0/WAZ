# Sprint plan

Planning model: two-week sprints, provisional capacity 15–20 points. Work runs in
sessions; a sprint is a dependency-ordered group, not a calendar promise.

| Sprint | Goal | Tasks | Points |
|---|---|---|---:|
| 0 | Audit and foundation | WAZ-001, 002, 003, 004 | 13 |
| 1 | Core experience and settings | WAZ-005, 006 | 8 |
| 2 | My Purpose and Targets | WAZ-007, 008, 009 | 18 |
| **3** | **Tasks, date/time, Today** | WAZ-011, **012**, 010, 013 | 20 |
| 4 | My Time scheduling | WAZ-014, 015, 032 | 16 |
| 5 | Recurrence and worship | WAZ-016, 017 | 13 |
| 6 | Verification | WAZ-029, 028, 030 | 10 |
| 7 | Focus Mode | WAZ-018, 019 | 16 |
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

## Current position
Sprint 3, starting with **WAZ-011 + WAZ-012** (timed tasks with real date and time
pickers), then WAZ-010 (link to targets), then WAZ-013 (Today shows tasks).
