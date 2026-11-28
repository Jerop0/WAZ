# TASK-014 — Focus UI (timer / config / gate screens)

- **Epic:** E08 Focus · **Phase:** 1 · **Priority:** P1 · **Status:** tasks
- **Depends on:** TASK-010, TASK-011
- **Estimate:** M

## Why
A calm, premium focus experience: large timer, the activity + purpose, progress, and
clear controls — the screen the brief wants to be "visually excellent."

## Scope
- **Config screen:** choose activity/title, duration, completion condition, restricted
  apps (links TASK-012), start now or schedule.
- **Active session screen:** large readable timer (remaining, from domain math),
  title, purpose line, progress indicator (accent color), completed subtasks placeholder,
  pause/resume (where supported), complete, emergency exit.
- **Completion screen:** progress + next scheduled action (stub next action until E07).
- A `FocusViewModel` observing `focusSessionRepository.observeCurrent()` and a display
  ticker for the countdown only.

## Files to create / change
- `feature/focus/ui/FocusConfigScreen.kt`, `FocusSessionScreen.kt`,
  `FocusCompleteScreen.kt`, `FocusViewModel.kt` (new)
- entry points from Today + My Time; routes in `navigation/`

## Acceptance criteria
- [ ] Timer counts down from domain-derived remaining time; pause/resume/complete work.
- [ ] Design tokens only; focusActive/focusCompleted colors used; RTL correct.
- [ ] Reopening mid-session shows the correct remaining time (recovery).
- [ ] CI green; add a Compose UI test for the active screen rendering.

## Out of scope
The actual blocking (TASK-013), alarms (E09).

## Work Log
- (empty)
