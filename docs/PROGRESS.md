# Progress

Updated every time a task completes or materially changes. DONE = acceptance criteria
met + automated tests + green CI (+ device/emulator check for UI tasks, see backlog).

_Last update: 2026-11-29 — product re-centering (daily ayah + akhirah on Today, Focus first-class) and weekly free-time availability (WAZ-034). Build job green at `4695e2a` (run #19); emulator UI smoke being re-run after the غايتي anchor fix._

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
| WAZ-015 Daily timeline | Implementation Agent | P0 | 5 | IN PROGRESS | Hourly timeline, tap-an-hour to create, current-time line, overlap columns (7 layout tests); device pending |
| WAZ-016 Recurrence + conflicts | Implementation Agent | P1 | 5 | IN PROGRESS | Recurrence + per-day completion + overlap; edit this / this-and-following / whole series (9 SeriesEdit tests); device pending |
| WAZ-032 Progress counts tasks | Implementation Agent | P1 | 3 | IN PROGRESS | Goal progress and "needs next step" include linked tasks (tested); device pending |
| WAZ-034 Free-time availability | Implementation Agent | P0 | 5 | IN PROGRESS | 168-cell weekly selector, own Room table (v8), My Time ranges + outside-availability warning; 7 tests + migration/DAO round-trip; device pending |
| Daily content on Today | Implementation Agent | P0 | — | IN PROGRESS | Mandatory daily ayah (bookmark, read-in-context) + akhirah reflection; DailyContent 6 tests; text awaiting WAZ-033 review |
| Focus vertical (WAZ-018) | Implementation Agent | P1 | 8 | IN PROGRESS | First-class tab: config, timer surviving process death, pause/resume/complete, emergency exit, history (7 tests); app-restriction (WAZ-019) still device-only |
| WAZ-033 Qur'an text review | Implementation Agent | P0 | 3 | READY | Bundled verses transcribed + referenced, marked not-yet-verified |
| WAZ-035 Protected Day core | Implementation Agent | P0 | 5 | IN PROGRESS | Pure commitment/gate/rollover logic + 11 tests; persistence (036) and engine (038) next |
| WAZ-036…044 Protected Day epic | Implementation Agent | — | — | BACKLOG | يومك في أمان — see `PRODUCT_BACKLOG.md`; 038/039/044 need real-device verification |
| WAZ-017 … WAZ-031 (rest) | Implementation Agent | — | — | BACKLOG | see `PRODUCT_BACKLOG.md` |

## Sprint A — Daily content on Today (re-centering)
- Mandatory daily ayah card (real reference + source, bookmark, "اقرأ في السياق") and an
  akhirah reflection card. Content is typed-separate per `CONTENT_ACCURACY`; the ayah text
  awaits scholarly review (WAZ-033). Navigation re-centered to اليوم · غايتي · وقتي · التركيز · المزيد.

## Sprint B — Focus vertical
- Focus is a first-class tab: pick a target, a duration, start; the timer is rebuilt from
  stored timestamps so it survives process death; pause/resume/complete, emergency exit,
  history. App-restriction (WAZ-019) is honestly marked device-only and not faked.

## Sprint — Weekly free-time availability (WAZ-034)
- A 7×24 availability template in its own Room table (schema v8, additive). My Time shows the
  selected day's declared free ranges and warns (never blocks) on activities outside them.
  Unselected hours are unspecified, never "free".

## What changed since the audit snapshot (`2164df8`)
- «وقتي» is a real planner: week view, day agenda, hourly timeline, unscheduled tasks, and declared free-time.
- Timed tasks with date, start/end time, duration, all-day, recurrence (edit this/following/all), category, priority, goal link.
- Today shows the daily ayah, an akhirah reminder, and today's schedule; goal progress counts linked tasks.
- Focus Mode is built and persisted; Worship moved under المزيد as an honest "not built yet" entry.

## Totals
- Backlog: 44 tasks (incl. the Protected Day epic, WAZ-035…044) · DONE: 2 (5 points) · IN PROGRESS: many (implemented, awaiting device verification WAZ-030) · READY: 1 (WAZ-033)
- Unit tests: 131 (all passing in the JVM harness; CI runs the same suite plus real-SQLite migration/Room tests and a Compose UI smoke on an emulator)
- Device testing: **none performed yet** (WAZ-030) — no UI task is DONE until it passes there.
