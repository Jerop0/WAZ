# TASK-027 — Reminder experience and WADHAKKIR integration

- **Epic:** Reminder + Notifications
- **Phase:** Reminder 4
- **Priority:** P1
- **Status:** tasks (backlog)
- **Depends on:** TASK-023 through TASK-026
- **Estimate:** M

## Why
The owner wants reminder and sentence behavior inside WADHAKKIR, not a second application or unrelated dashboard.

## Scope
Build one compact Reminder screen and a small Settings/Today entry:
- Enable/disable.
- Fixed times or short interval mode.
- 1-minute advanced active session and 5-minute short interval.
- Active weekdays.
- Pool: intention / death and Hereafter / both.
- Sequential/shuffled rotation.
- Pause/resume/stop.
- Last reminder and next reminder.
- Permission/channel status.
- Test notification preview.
- Lock-screen content privacy.
- Favorites/user sentence management only if supported by the domain model.
- Use approved WADHAKKIR logo and Atlantic Fresh tokens.
- Arabic-first RTL, IBM Plex Sans Arabic.
- Keep this focused; do not add nested settings pages for minor options.

## Acceptance criteria
- [ ] Every visible control changes persisted state.
- [ ] UI reflects actual scheduler/permission/channel status.
- [ ] Preview sends one reminder without corrupting production rotation/daily cap.
- [ ] Pause/resume/stop survive restart.
- [ ] Large font, RTL, light and dark theme are usable.
- [ ] Compose UI tests or Maestro flow covers the main journey.

## Out of scope
No app-blocking logic, Posts redesign or logo redesign.

## References
docs/DESIGN_SYSTEM.md · docs/HANDOFF_OPENCODE.md · docs/ANDROID_TOOLING.md

## Work Log
Pending recovery audit.