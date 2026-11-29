# TASK-024 — No-repeat sentence rotation engine

- **Epic:** Reminder + Notifications
- **Phase:** Reminder 1
- **Priority:** P0
- **Status:** tasks (backlog)
- **Depends on:** TASK-023
- **Estimate:** M

## Why
Reminders must rotate through the eligible prompts without showing the same sentence repeatedly or looping immediately at a cycle boundary.

## Scope
Implement pure Kotlin rotation:
- Sequential and shuffled rotation.
- Pool filter: intention, Hereafter or both.
- Favorites mode if favorites exist; otherwise fallback to the user's selected eligible pool.
- Every eligible prompt appears once before a pool repeats.
- Random mode avoids the previous cycle's final item becoming the next cycle's first.
- Persist current cycle/order/cursor/last-displayed ID or equivalent deterministic state.
- Hidden/deactivated prompts leave future selection but remain in historical delivery logs.
- Reconcile pool changes deterministically.
- A preview action must not corrupt production rotation or daily caps.

## Acceptance criteria
- [ ] Full-cycle no-repeat tests.
- [ ] Random boundary no-repeat tests.
- [ ] Empty pool safe state.
- [ ] Favorites empty fallback tested.
- [ ] Category filtering and pool edits preserve state.
- [ ] Process restart does not restart the cycle unexpectedly.
- [ ] Pure JVM Kotlin; injected randomness for deterministic tests.

## Out of scope
No Android notification delivery, Quran/hadith content or app blocking.

## References
docs/HANDOFF_OPENCODE.md · supplied Reminder extraction tests as behavior references only.

## Work Log
Pending recovery audit. Previous agent reported rotation core locally; inspect and reuse.