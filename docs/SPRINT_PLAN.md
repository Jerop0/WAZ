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
| **PD1** | Protected Day — model + state + release logic (pure) | **WAZ-035** | 5 |
| **PD2** | Protected Day — persistence + daily lifecycle | WAZ-036, 037 | 8 |
| **PD3** | App-restriction engine + blocking screen **[device]** | WAZ-038, 043 | 11 |
| **PD4** | Unlock reminder + process recovery **[device]** | WAZ-039 | 5 |
| **PD5** | Prayer times + overdue; learning resources + study timer | WAZ-040, 041, 042 | 16 |
| **PD6** | Device / OEM compatibility pass **[device]** | WAZ-044 | 5 |
| **R1** | Reminder catalog + no-repeat rotation | WAZ-045, WAZ-046 | 6 |
| **R2** | Reminder schedule + Android notifications | WAZ-047, WAZ-048 | 13 |
| **R3** | Reminder UI + Protected Day unlock integration + verification | WAZ-049, WAZ-050, WAZ-051 | 15 |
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

8. **Protected Day epic (يومك في أمان) inserted as PD1–PD6**, a direction correction: Focus
   Mode becomes an all-day commitment gate (required daily commitments release browsing),
   not a 25-minute timer. Built in the owner's stated order — model/logic first (PD1), then
   persistence, then the device-dependent restriction engine, unlock reminder and prayer/learning.
   This supersedes the standalone "Reminder Mode" sprint (the unlock reminder is WAZ-039 here).

## Current position (2026-11-30)
- **Brand Phase 2 (M1–M6) COMPLETE** on main. See `docs/BRAND.md` and the 2026-11-30 entry in `docs/PROGRESS.md`.
- **Focus Mode persistent-session COMPLETE** on main (foreground service + task picker + custom duration). Remaining Focus app-blocking engine queued as `tasks/TASK-031`.
- **Dhikr Tap** merged into the adhkar feature at `c2c6c88`; file sits in `review/`.

## Product order, per owner directive (2026-11-30)
1. Brand integration (M1–M6) — done, in `docs/BRAND.md`.
2. Focus Mode full implementation — persistent-session done; app-restriction integration is TASK-031 (device-verified).
3. Reminder Mode with 1-minute / 5-minute options — Reminder core (catalog + rotation + schedule predicates) is already on main; the short-interval delivery + foreground reminder path is the next build.
4. Daily ayah + Hereafter reminders as permanent Today features — already landed; verify their wiring is still intact after brand refresh.
5. Free-time availability + scheduling completion — WAZ-034 landed; remaining polish per original backlog.
6. Secondary features afterwards.

Owner guidance: work in coherent chunks, no artificial waits between commits, meaningful CI
checkpoints only. Device-only behaviours (foreground service persistence under OEM Doze,
real app-blocking, actual notification delivery) must be marked owner-verification-pending.


## OpenCode continuation — exact next order

1. TASK-022: recover/reconcile owner-reported PD2 local work. Do not redo it if present.
2. Verify reminder catalog/rotation work locally and prove the reported 143 tests from actual output.
3. TASK-023: typed sentence catalog (only after content rights are confirmed).
4. TASK-024: no-repeat rotation.
5. TASK-025: fixed-time/interval preferences.
6. TASK-026: Android notification delivery.
7. TASK-027: focused reminder screen and Today integration.
8. TASK-028: integrate unlock reminder with Protected Day/WAZ-039.
9. TASK-029: end-to-end reliability verification.

Reminder Mode (scheduled/interval sentence reminders) and the Protected Day unlock reminder are distinct triggers. They may share a notification delivery service and sentence catalog; do not create duplicate schedulers or conflate their state.
