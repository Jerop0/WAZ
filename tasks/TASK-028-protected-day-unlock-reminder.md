# TASK-028 — Protected Day lock/unlock reminder integration

- **Epic:** Protected Day / Reminder
- **Phase:** PD4 integration
- **Priority:** P0
- **Status:** tasks (backlog)
- **Depends on:** WAZ-036, WAZ-038, TASK-026
- **Estimate:** M

## Why
The owner wants one relevant reminder when the phone is genuinely unlocked while required daily commitments remain incomplete.

## Scope
- Audit existing WAZ-039 implementation first. Reuse it; do not create a second unlock receiver/scheduler.
- Detect a genuine lock→unlock transition with supported Android mechanisms.
- No per-second polling.
- At most one reminder per unlock cycle; no repeated alert while continuously unlocked.
- Stable notification identity and anti-duplicate throttle.
- Show the highest-priority incomplete REQUIRED commitment or a relevant editorial reflection.
- No unlock reminder if today's required commitments are complete, protection is inactive or the emergency-stop policy suppresses it.
- Respect permission/channel state and lock-screen privacy.
- Recover registration after process death/reboot within Android limits.
- Never mark an item complete because a notification was shown or tapped.

## Acceptance criteria
- [ ] One event produces one reminder.
- [ ] A later unlock can update the relevant reminder.
- [ ] No reminder while continuously unlocked.
- [ ] No reminder after daily Protected Day release.
- [ ] Permission/channel-blocked state is honest.
- [ ] Emergency exit/disabled protection behaves correctly.
- [ ] Physical-device test covers lock/unlock, process death and reboot.

## Out of scope
No new blocking engine, duplicate scheduler, hidden monitoring or screen-content inspection.

## References
WAZ-039 in docs/PRODUCT_BACKLOG.md · docs/HANDOFF_OPENCODE.md · docs/ANDROID_TOOLING.md

## Work Log
Pending recovery audit.