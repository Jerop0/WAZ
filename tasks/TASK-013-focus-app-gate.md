# TASK-013 — Focus app gate (AccessibilityService vs UsageStats)

- **Epic:** E08 Focus · **Phase:** 1 · **Priority:** P0 · **Status:** tasks
- **Depends on:** TASK-010, TASK-012
- **Estimate:** L

## Why
When a focus session is ACTIVE and the user opens a restricted app, the app should
intercept and show an intentional "why are you opening this?" gate with the session's
purpose and a way back — the core Focus behavior (and the seed of Unlock Moment).

## Scope — compare two mechanisms, then implement the chosen one
1. **AccessibilityService** — listen for `TYPE_WINDOW_STATE_CHANGED`, read the
   foreground package; if restricted + session active, launch a full-screen gate
   Activity (`SYSTEM_ALERT_WINDOW`/overlay or a normal launch) that offers: return to
   the planned activity, see remaining time + purpose, or user-controlled emergency
   exception.
2. **UsageStatsManager** — poll recent foreground app from a service loop.

Evaluate detection latency, battery, reliability after process kill, and Android 13–15
behavior. **Record the comparison in the Work Log**, pick one (AccessibilityService is
usually faster/more reliable for this), and implement it. Provide a transparent
fallback when the permission is not granted (e.g. a strong reminder notification
instead of a hard gate) — never fake blocking.

## Files to create / change
- `feature/focus/service/FocusAccessibilityService.kt` (new) + `res/xml/focus_accessibility_config.xml`
- `feature/focus/ui/FocusGateScreen.kt` / gate Activity (new)
- `feature/focus/permission/FocusPermissions.kt` (new) — check/request accessibility +
  overlay, with clear Arabic explanations shown BEFORE the system prompt
- `AndroidManifest.xml` (edit) — service with `BIND_ACCESSIBILITY_SERVICE`, overlay perm

## Acceptance criteria
- [ ] Mechanism comparison documented; one implemented.
- [ ] With permission granted, opening a restricted app during an active session shows
      the gate; emergency exception works.
- [ ] Without permission, a documented, honest fallback runs (no fake block).
- [ ] Builds green in CI.

## How to verify
**Device-only** (cannot verify in CI): grant accessibility + overlay, start a session
restricting an app, open it, confirm the gate. Pure logic (is-restricted, should-gate
given session state) must be unit-tested on the JVM.

## Policy note
This is voluntary, user-configured restriction for the user's own device. Do NOT add
DNS/VPN filtering, web monitoring, or keylogging (ADR-008). Google Play restricts
AccessibilityService use — the justification is the user's own focus/wellbeing, which
must be surfaced in-app.

## Work Log
- (empty)
