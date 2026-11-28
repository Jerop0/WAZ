# TASK-007 — Purpose hierarchy editor + activity linking

- **Epic:** E04 · **Phase:** 1 · **Priority:** P1 · **Status:** tasks · **Depends on:** TASK-006 · **Est:** M

## Why
MY PURPOSE is the app's differentiator. Beyond life + daily (done), users should be
able to express the full hierarchy and connect daily actions to big goals.

## Scope
- Editor for all `PurposeLevel`s (LIFE, LONG_TERM, ANNUAL, MONTHLY, WEEKLY, DAILY),
  parent/child links (`parentId` already exists), add/edit/delete, reorder.
- The expanded "Why am I here?" prompt set (most important life goal, who I want to
  become, what to be remembered for, relationship with Allah to improve, knowledge to
  gain, habit to drop, most important thing this year) — all optional, one sentence ok.
- A read-only "purpose chain" view showing life → … → today's action.
- Expose a way for other features to pick a `purposeId` (reused by E07/E08/E09/E11).

## Files
- `feature/purpose/ui/PurposeHierarchyScreen.kt`, `PurposePickerScreen.kt` (new);
  extend `PurposeViewModel`.

## Acceptance criteria
- [ ] All levels editable + linkable; persists; design tokens only; CI green.
- [ ] A reusable purpose picker returns a `purposeId`.

## Work Log
- (empty)
