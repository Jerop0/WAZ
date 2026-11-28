# TASK-012 — Focus app-selection (installed apps picker)

- **Epic:** E08 Focus · **Phase:** 1 · **Priority:** P1 · **Status:** tasks
- **Depends on:** TASK-010
- **Estimate:** M

## Why
The user must explicitly choose which apps to restrict (and which to always allow,
e.g. calls/WhatsApp) during a focus session.

## Scope
- Query installed launchable apps (`PackageManager.queryIntentActivities` with a LAUNCHER
  intent) → list of {packageName, label, icon}. Exclude our own package and system
  non-launchable apps.
- A picker screen with search, multi-select for "restricted", and a separate "always
  allowed" list. Persist selections onto the session config (or a reusable default
  profile).
- Cache labels/icons sensibly; this list can be large.

## Files to create / change
- `feature/focus/data/InstalledAppsProvider.kt` (new) — wraps PackageManager
- `feature/focus/ui/AppSelectionScreen.kt` (new)
- `feature/focus/ui/AppSelectionViewModel.kt` (new)
- route wiring in `navigation/` as a focus sub-route

## Acceptance criteria
- [ ] Lists real installed apps with labels + icons; search works.
- [ ] Restricted + allowed selections persist and feed into a session.
- [ ] Design tokens only; large touch targets; RTL correct.
- [ ] CI green.

## How to verify
JVM: filtering/sorting logic can be unit-tested behind an interface. Device: confirm
real apps appear. Android 11+ package visibility: you may need a `<queries>` block in
the manifest for LAUNCHER intents — add it.

## Out of scope
Actually enforcing the block (TASK-013).

## Work Log
- (empty)
