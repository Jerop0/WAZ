# Permissions, foreground services and privacy review (2026-12-17)

Scope: workstream 1 of the temporary execution brief. Overlay grouping not touched.

## Work Log
- Inventory and owner decision on the dormant Protected Day stack: `docs/GOOGLE_PLAY_ANDROID_POLICY.md`, section 0.
- Drafts: `docs/PRIVACY_POLICY_DRAFT.md`, `docs/DATA_SAFETY_INVENTORY.md`.
- Code: contextual notification prompt; non-exported receivers; `ServiceCompat.startForeground` in both services;
  detector service gated and self-stopping; one shared `ProtectedDayRestrictionManager`; no coordinates in
  `prayer_time`; clearer location, accessibility and privacy text.
- Tests: `ManifestPolicyTest`, `ProtectedDayTest.detectorRunsOnlyWhileItCanActuallyHelp`.

## Needs a phone
Notification prompt flow on Android 13+, location denial and revocation, focus session on Android 8-9,
reminders after reboot (receivers are now non-exported).
