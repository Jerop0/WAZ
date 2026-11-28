# EPIC-E06 — 168-hour weekly availability scheduler  (Phase 3)

**Status:** 🧩 epic. **Depends on:** TASK-004.

## Goal
During onboarding (and editable anytime) the user paints a weekly availability grid:
7 days × 24 hours = 168 cells.

## Scope
- States: Available, Busy, Partially available, Sleep/Rest, Unspecified. Unspecified
  must NOT auto-become Busy.
- Interactions: tap a cell; drag to paint a range; apply one state to many cells; copy
  one day to another; select a time range across multiple days; quick-select working
  hours / sleeping hours; undo; reset a day; edit a single hour.
- Partial hours support 15/30/45-minute availability within the hour.
- Presets: office worker, university student, school student, work-from-home, variable,
  custom.
- Mobile UX: responsive grid, horizontal scroll if needed, readable day labels, large
  touch targets, clear legend. Persist to Room; editable anytime.

## Data
`availability_cell` (dayOfWeek, hour, state, partialMinutes?) or a compact weekly blob
— pick one, document it. Feeds E07 conflict detection and E10 scheduling.

## Pure domain (test)
range-paint, copy-day, preset application, partial-hour math, undo stack.

## Suggested split
E06-a data + domain + tests · E06-b grid UI + paint/drag · E06-c presets + copy/quick
select · E06-d legend/responsive/edit-later.

## Acceptance
All 168 cells editable efficiently (no tapping each one), presets + copy + drag +
partial hours + undo work, persists, re-editable; tested.
