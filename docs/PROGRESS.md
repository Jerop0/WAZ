# Progress

Updated every time a task completes or materially changes. DONE = acceptance criteria
met + automated tests + green CI (+ device/emulator check for UI tasks, see backlog).

_Last update: 2026-11-28 — Sprint 3 milestone commit (tasks, date/time, My Time). CI: see the run for that commit; previous `2164df8` = run #12 green._

| Task | Owner | Pri | Pts | Status | Evidence |
|---|---|---|---:|---|---|
| WAZ-001 Audit | Implementation Agent | P0 | 3 | DONE | `docs/PROJECT_STATUS.md` |
| WAZ-002 Inventory + gap matrix | Implementation Agent | P0 | 2 | DONE | `docs/SCREEN_INVENTORY.md` |
| WAZ-003 Navigation / IA | Implementation Agent | P0 | 3 | IN PROGRESS | 5 tabs + routes, CI #12 green; device check pending (WAZ-030) |
| WAZ-004 Foundation + components | Implementation Agent | P0 | 5 | IN PROGRESS | WaScreen, states, dialogs, date/time pickers, fonts, WaDates (7 tests). Missing: UI tests, strings |
| WAZ-005 Settings screen | Implementation Agent | P0 | 5 | IN PROGRESS | Gear on every tab; theme + first day of week + 12/24h time work. Notifications/focus/alarms/data groups pending their features |
| WAZ-006 Preferences persistence | Implementation Agent | P0 | 3 | IN PROGRESS | DataStore `AppPrefs` (4 settings). No automated test yet |
| WAZ-007 My Purpose CRUD | Implementation Agent | P0 | 5 | IN PROGRESS | 14 repository + 11 logic tests; UI in CI #12 green; device pending |
| WAZ-008 Target hierarchy | Implementation Agent | P0 | 8 | IN PROGRESS | Hub tree, editor, detail, move/reorder/archive; 12 tree tests; device pending |
| WAZ-009 Target details/progress | Implementation Agent | P1 | 5 | IN PROGRESS | Detail, honest progress, target dates, linked tasks list. Missing: history |
| WAZ-011 Tasks | Implementation Agent | P0 | 5 | IN PROGRESS | `task` table (v4 migration), editor (create/edit/complete/reopen/archive/restore), 10 repository tests |
| WAZ-012 Date + time selection | Implementation Agent | P0 | 5 | IN PROGRESS | Date picker, start/end time pickers, duration chips, all-day, validation; 19 schedule tests |
| WAZ-010 Link tasks ↔ targets | Implementation Agent | P0 | 5 | IN PROGRESS | Goal picker in task editor; goal detail lists linked tasks + creates linked task |
| WAZ-013 Today on tasks | Implementation Agent | P0 | 5 | IN PROGRESS | Today's schedule, new task from Today, progress counts tasks + goal steps |
| WAZ-014 Weekly overview | Implementation Agent | P0 | 8 | IN PROGRESS | Week strip, prev/next week, today marker, day agenda, unscheduled list, overlap warning |
| WAZ-015 Daily timeline | Implementation Agent | P0 | 5 | READY | Next: hourly timeline + tap-an-hour to create |
| WAZ-016 Recurrence + conflicts | Implementation Agent | P1 | 5 | IN PROGRESS | Daily / selected-weekday recurrence with per-day completion and overlap detection already built (tested); edge cases + editing a single occurrence remain |
| WAZ-032 Progress counts tasks | Implementation Agent | P1 | 3 | READY | — |
| WAZ-017 … WAZ-031 (rest) | Implementation Agent | — | — | BACKLOG | see `PRODUCT_BACKLOG.md` |

## Sprint 3: Tasks, date/time, Today
- Planned: 20 points (011, 012, 010, 013) · DONE: 0 · IN PROGRESS (implemented, awaiting device verification): 20 · Blocked: 0
- Pulled forward: most of WAZ-014 and part of WAZ-016 (the week view is where tasks are visible).

## What changed since the audit snapshot (`2164df8`)
- «وقتي» is no longer a placeholder: week view + day agenda + unscheduled tasks.
- Timed tasks with date, start/end time, duration, all-day, recurrence, category, priority and goal link.
- Today shows today's schedule; goal detail shows linked tasks.
- Settings gained the scheduling group (first day of week, 12/24-hour).

## Totals
- Backlog: 32 tasks · DONE: 2 (5 points) · IN PROGRESS: 15 · READY: 2
- Unit tests: 80 (all passing locally; CI runs the same suite)
- Device testing: **none performed yet** (WAZ-030).
