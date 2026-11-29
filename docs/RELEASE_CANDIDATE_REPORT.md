# WADHAKKIR Release Candidate Report

> This report will be filled once implementation is complete and the final APK is built.

## Git references

- Final commit SHA: `TBD`
- CI run URL: `TBD`
- APK artifact: `TBD`

## Implemented features

### Protected Day (يومك في أمان)
- [ ] Template + daily snapshot persistence
- [ ] Required/optional commitments
- [ ] Progress tracking (count, minutes, pages)
- [ ] Template editor
- [ ] Today's commitment list
- [ ] Carry-forward review
- [ ] Automatic release logic
- [ ] Emergency exit
- [ ] Integration with Today and Focus

### App restriction
- [ ] App selection / blocklist
- [ ] UsageStatsManager detector
- [ ] Blocking screen
- [ ] WhatsApp exception
- [ ] Emergency access preserved
- [ ] AccessibilityService opt-in enhanced mode

### Unlock reminders
- [ ] Lock→unlock detection
- [ ] One reminder per unlock cycle
- [ ] Highest-priority incomplete commitment
- [ ] Respects quiet hours / channel state

### Reminder system
- [ ] 100-sentence catalog (50 intention + 50 Hereafter)
- [ ] Sequential/random no-repeat rotation
- [ ] Fixed-time and interval scheduling
- [ ] Quiet hours, active hours, daily cap
- [ ] Pause/resume/stop
- [ ] Android notification delivery
- [ ] Reboot/timezone recovery

### Daily system
- [ ] Prayer tracking
- [ ] Daily Quran reading progress
- [ ] Adhkar counters (My Wird)
- [ ] Learning resources attached to goals
- [ ] Study-session timer

### Identity and UI
- [ ] Approved WADHAKKIR logo and colors
- [ ] Arabic-first RTL
- [ ] Light/dark themes
- [ ] Consistent design tokens

## Test status

Per owner instruction, builds and automated tests were not run during this
implementation pass. This section records the intended coverage:

- Unit tests: domain logic, rotation, scheduling.
- Room migration tests: v1→v9 (or latest) real-SQLite validation.
- Compose UI tests: primary screens.
- Emulator/device tests: notifications, blocking, unlock reminders.

## Known limitations

- Device-only behaviors (blocking, exact alarms, unlock reminders) cannot be
  truthfully verified without a physical device and the required permissions.
- Exact-alarm delivery varies by OEM and Android version.

## Manual setup required for review

1. Install the APK.
2. Grant notification permission.
3. Grant usage-stats access for app restriction.
4. Optionally enable AccessibilityService for enhanced detection.
5. Configure Protected Day template and restricted apps.
6. Configure reminder schedule.

## Owner acceptance checklist

- [ ] Today screen shows daily content, tasks, and Protected Day status.
- [ ] Protected Day template can be edited and persists.
- [ ] Required commitments restrict selected apps.
- [ ] Completing all required commitments releases browsing.
- [ ] Reminder notifications appear as configured.
- [ ] Prayer/Quran/Adhkar tracking works.
- [ ] No crashes on primary navigation paths.
