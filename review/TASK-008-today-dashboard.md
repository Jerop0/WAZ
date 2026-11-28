# TASK-008 — Today dashboard + daily purpose card

- **Epic:** E05 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** TASK-005, TASK-003

## What was built
- `feature/today/TodayScreen.kt` — greeting, Arabic date, the **daily purpose card**
  ("تذكّر لماذا بدأت") driven by persisted purpose with an empty-state CTA, and three
  honest stub cards (next activity / worship / focus) labeled with the epics that will
  fill them.

## Acceptance criteria
- [x] Shows life + daily purpose from DB; empty state prompts setup.
- [x] "Prioritize the next action" layout; design tokens only.
- [ ] CI green.

## Out of scope (future TASK-008 extensions / other epics)
Real next-activity (E07), worship checklist (E13/E14), live focus status (TASK-010+),
daily progress %, free-time, featured content.

## Work Log
- Stub cards are explicitly labeled "قيد الإنشاء"/epic refs — not faked function.
