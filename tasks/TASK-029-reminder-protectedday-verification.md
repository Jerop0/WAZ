# TASK-029 — Reminder and Protected Day end-to-end reliability verification

- **Epic:** Core product quality
- **Phase:** Verification
- **Priority:** P0
- **Status:** tasks (backlog)
- **Depends on:** TASK-022 through TASK-028 as applicable
- **Estimate:** L

## Why
Notification timing, channel behavior, lock/unlock events and app restrictions cannot be proven with pure JVM tests alone.

## Scope
- Domain tests: full sentence cycles, random boundary no-repeat, categories, favorites fallback, quiet hours, selected days, daily cap, pause/resume and stale schedules.
- Room tests: template/snapshot revisions, one snapshot per local date, atomic progress, carry-forward dedupe, partial progress and history immutability.
- Instrumented tests: notification channels, actions, denied permission and scheduling recovery where possible.
- Maestro flows if available:
  - Enable reminders and choose a pool.
  - Preview a reminder.
  - Pause/resume.
  - Deny notification permission and confirm honest UI.
  - Start Protected Day and complete a required commitment.
  - Lock/unlock and verify a single reminder.
- Run emulator CI and keep reports.
- Document physical-device steps for Doze/battery, reboot, time/time-zone change, revoked permission and blocked channels.
- Verify APK provenance and commit SHA.

## Acceptance criteria
- [ ] JVM tests pass.
- [ ] Room/migration tests pass.
- [ ] Emulator UI tests pass.
- [ ] Debug APK built from the same commit being reported.
- [ ] No notification pile-up.
- [ ] Short-interval limitations documented.
- [ ] Physical-device results separated from emulator results.
- [ ] Progress/status/work logs updated with evidence.

## Out of scope
Do not mark device-only behavior DONE without physical-device evidence. Do not hide flaky tests by disabling them or accept screenshots without review.

## References
docs/ANDROID_TOOLING.md · docs/HANDOFF_OPENCODE.md · Android Studio/Maestro/Firebase Test Lab docs.

## Work Log
Pending.