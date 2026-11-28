# TASK-015 — First-run onboarding flow wiring

- **Epic:** E03 · **Phase:** 1 · **Priority:** P1 · **Status:** tasks · **Depends on:** TASK-006 · **Est:** M

## Why
The brief's onboarding order: welcome → basic prefs → worship goals → 168h schedule →
notification prefs → focus prefs → initial goals → start day. Permissions explained
just before each request, never all up front.

## Scope (Phase-1 subset — wire what exists, stub the rest honestly)
- First-run detection via DataStore (`onboarding_completed`).
- Steps that exist now: Welcome → "Why am I here?" (purpose) → finish. Later steps
  (schedule E06, notifications E10, focus prefs E08) are added as those land — show a
  short "coming soon" step or skip, don't fake.
- A simple stepper UI with skip/next; mark complete on finish.
- Route: if not completed → onboarding; else → Today.

## Files
- `feature/onboarding/OnboardingScreen.kt`, `OnboardingViewModel.kt` (new);
  `core/data/prefs/OnboardingPrefs.kt` (DataStore); wire start destination in `AppRoot`.

## Acceptance criteria
- [ ] First launch shows onboarding; completing it persists and routes to Today.
- [ ] No permission requested without a preceding Arabic explanation.
- [ ] CI green.

## Work Log
- (empty)
