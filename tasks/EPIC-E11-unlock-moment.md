# EPIC-E11 — Unlock Moment  (Phase 4)

**Status:** 🧩 epic. **Depends on:** TASK-013 (gate patterns), EPIC-E17 (content).

## Goal
Make the user conscious of WHY they opened the phone — without hijacking every unlock.

## Scope
- Controlled triggers (configurable, not every unlock): first unlock of the day; first
  unlock after a long gap; repeated unlocks in a short window; opening a user-selected
  app; focus session start/finish.
- Card: "لماذا فتحت هاتفك الآن؟" with intent options (important task / read something
  useful / contact someone / planned break / opened without thinking) and a useful next
  action; may show daily goal, a VERIFIED verse/hadith (sourced), short editorial
  reminder, or next activity.
- Config: frequency, trigger types, selected apps, quiet periods, which content to show.
  Easy dismiss. Never hijack the lock screen, never endless overlays, never block
  emergency use.

## Android tech
`ACTION_USER_PRESENT`, `KEYGUARD_HIDDEN`, `UsageStatsManager`, foreground app events,
AccessibilityService (only where justified), prefer a quiet notification/widget over a
forced overlay. Document reliability limits; no undocumented behavior as the only path.

## Acceptance
Triggers fire per config (not spammy), card shows purpose/sourced content, fully
configurable + dismissible, no lock-screen hijack. Content obeys CONTENT_ACCURACY.
