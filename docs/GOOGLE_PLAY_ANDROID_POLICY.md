# WADHAKKIR — Google Play / Android Policy Checklist

> 1.0.0: Protected Day is no longer declared in any build, and its screens are not reachable. See `play-store/`.

**Policy pages last checked:** 2026-12-17 · **Code checked:** `main` after `e9f61b4`  
**Package:** `com.wadhakkir`

This is an engineering and release-readiness checklist, not legal advice and not a completed privacy policy. The Play Console declarations must match the final shipped code, manifest, SDKs, backend and actual data flows.

## 0. Permission and component inventory

Taken from `app/src/main/AndroidManifest.xml` and its call sites. `ManifestPolicyTest` fails when the
manifest and this table stop matching.

| Permission / component | Used by | Data or capability | V1 essential? | How it is granted | In-app disclosure | Recommendation |
|---|---|---|---|---|---|---|
| `POST_NOTIFICATIONS` | every notifier | showing notifications | yes (declinable) | runtime, on a tap under the explanation in «لا يفوتك التذكير» or the notifications screen | yes, before the prompt | keep |
| `INTERNET`, `ACCESS_NETWORK_STATE` | `HttpContentApi`, `HttpMediaFetcher`, `RamadanRepository`, WorkManager constraints; `HdithApi` (hdith.com, only when the user presses search); `UpdateServer` (`direct` only) | content download, HTTPS GET only | yes | install time | settings › الخصوصية والبيانات | keep |
| `ACCESS_COARSE_LOCATION` | `DeviceLocation` (setup and prayer screen; `getCurrentLocation` and the last known position, once per tap) | approximate position, kept on the device | no, a city can be picked | runtime, on tap | under the button, before the prompt | keep |
| `SCHEDULE_EXACT_ALARM` | the general, prayer and adhkar schedulers | exact alarm time | no, inexact fallback | special access | notifications screen | keep |
| `RECEIVE_BOOT_COMPLETED` | boot receivers | re-arming alarms | yes | install time | not needed | keep |
| `WAKE_LOCK` | WorkManager, media playback | CPU while a job or playback runs | yes | install time | not needed | keep |
| `VIBRATE` | `AdhanNotifier` | two short pulses for a prayer alert, only for whoever chooses it | yes | none | prayer alert settings | keep |
| `PACKAGE_USAGE_STATS` (debug builds only) | `UsageStatsDetector` (Protected Day) | name of the foreground package, never stored or sent | **no: no V1 screen reaches the feature** | special access; the app never asks for it today | none reachable | **owner decision** |
| `ProtectedDayAccessibilityService` | same feature, optional | package name of `typeWindowStateChanged` only; `canRetrieveWindowContent=false` | **no** | only if the user finds it in system settings | the service description shown there | **owner decision** |
| `RestrictionService` (`specialUse`) | same feature | keeps the detector running | **no** | started by a system receiver, only when `ProtectedDay.shouldRunDetector` holds | persistent notification | **owner decision** |
| `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` (`src/direct` only) | `update/Installer.kt` | installs a newer version of this app, signed with the same certificate | in the copy from us | «السماح من هذا المصدر», once | «التحديث» in the settings | **never in the `play` bundle**: `CheckPlayManifest` stops its build |
| `AdhanPlaybackService` (`mediaPlayback`), `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | full Adhan recording, opt-in, at the exact prayer time | none | no; cannot start until a licensed recording is bundled | install time; needs exact-alarm access | Adhan settings screen | keep; Play declaration and review risk in `ADHAN_AUDIO.md` |
| `<queries>` MAIN/LAUNCHER | `InstalledAppsProvider` | names of launchable apps | **no: no call site** | none | none | **owner decision** |

No component other than the launcher activity and the system-bound accessibility service is exported.

### Protected Day is excluded from the Play build (2026-12-17)

Nothing in the app reaches the feature, so its Usage Access permission, launcher `<queries>`, accessibility service,
restriction service, blocking activity and receivers now live in `app/src/debug/AndroidManifest.xml`. The release (Play)
manifest has none of them; `ManifestPolicyTest` keeps it that way. Code and Room data are kept. To ship the feature,
move the entries back together with an in-app prominent disclosure and the Play declarations.

The rows above marked "owner decision" for Protected Day therefore apply to debug builds only.

### Changed on 2026-12-17

- The notification prompt no longer opens by itself over its own explanation.
- `RestrictionService` runs only when it can help (active gate, chosen apps, Usage Access) and stops itself.
  Before this it had no stop path.
- Both foreground services use `ServiceCompat.startForeground`. The old call does not exist on Android 8-9
  (`minSdk` is 26).
- System receivers are no longer exported, so other apps cannot trigger the reminder actions.
- Coordinates are no longer copied into the daily prayer rows. Rows written earlier for a manually chosen
  city may still hold that city's public coordinates.

## 1. Target API requirement

`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`. Google Play: since 2026-08-31, new apps and updates must
target Android 16 (API 36), with exceptions for Wear OS, Automotive, TV and XR.

Android 15/16 behaviour that matters here:

- Edge-to-edge cannot be opted out of at target 36. `MainActivity` calls `enableEdgeToEdge()`; insets need a phone check.
- A `BOOT_COMPLETED` receiver may not start a `mediaPlayback` service (target 35+). `specialUse` is not on that list.
- Audio focus is granted only to the top app or to an app running a foreground service (target 35+).
- WorkManager jobs get a runtime quota that depends on the standby bucket (Android 16). Content sync is deferrable, so this is acceptable.

Sources: https://developer.android.com/google/play/requirements/target-sdk ·
https://developer.android.com/about/versions/15/behavior-changes-15 ·
https://developer.android.com/about/versions/16/behavior-changes-16 ·
https://developer.android.com/about/versions/16/behavior-changes-all

## 2. Data safety and public privacy policy

Google Play requires developers with apps on public testing/production tracks to complete the Data safety form. Even apps that say they collect no user data must provide a privacy policy link. Internal-testing-only apps are treated differently by the Data safety guidance.

Before submission:
- Inventory app data, SDK collection, local-only data, network requests, analytics, crash reporting, ads, account data and backups.
- Record what data is collected, shared, processed on-device, stored remotely, retained and deleted.
- Ensure the Data safety form matches all shipped app versions and third-party SDKs.
- Publish an accurate privacy policy on a stable public URL.
- Provide a support/contact method and explain retention/deletion where applicable.
- Do not claim "no data collected" until manifest, SDKs, code and network behavior have been checked.

Official source: https://support.google.com/googleplay/android-developer/answer/10787469

## 3. Prominent disclosure and consent

When use/access/collection/sharing of personal or sensitive user data is outside the user's reasonable expectation, especially background use, Google requires an in-app prominent disclosure and affirmative consent before runtime/special permission requests.

The disclosure should be:
- In the app, in normal use.
- Shown before the permission/consent action.
- Specific about what data or capability is accessed.
- Clear about why the feature needs it and how it is used/shared.
- Separate from unrelated notices.

Do not use a privacy-policy link or store description as a substitute for an in-app disclosure.

Official source: https://support.google.com/googleplay/android-developer/answer/18265346

## 4. Notifications

Android 13+ requires runtime `POST_NOTIFICATIONS` permission for normal notifications. The app must wait until permission is granted before expecting notifications to appear. Explain the value before asking; allow the user to decline and continue using the app.

Recommended UX:
1. Let the user enter and understand the app.
2. Explain that reminders can include daily content, intention prompts, prayer/adhkar timings (according to their settings).
3. Ask for notification permission at the point where the user enables reminders or agrees to them.
4. Provide in-app controls for categories, frequency, pause, quiet hours and disable.
5. Keep prayer, adhkar and editorial reminders separate so settings don't cancel each other.

Do not claim 1-minute delivery is guaranteed. Inexact alarms can be delayed by Doze/battery policies. WorkManager periodic work has a 15-minute minimum interval and is not exact. Exact alarms are resource intensive and should be used only when precision is genuinely user-facing and justified.

Official sources:
- https://developer.android.com/develop/ui/views/notifications/time-sensitive
- https://developer.android.com/develop/ui/compose/notifications/notification-permission
- https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work
- https://developer.android.com/develop/background-work/services/alarms

## 5. Exact alarm permissions

Only `SCHEDULE_EXACT_ALARM` is declared. `USE_EXACT_ALARM` is **not** declared and must not be: Play limits it to
alarm, timer and calendar apps. Every scheduler checks `canScheduleExactAlarms()` and otherwise uses
`setAndAllowWhileIdle`. When the user revokes access the system stops the app and cancels its exact alarms;
they are re-armed as inexact alarms the next time the app process starts (opening the app, boot, or update).

Sources: https://support.google.com/googleplay/android-developer/answer/16558241 ·
https://developer.android.com/develop/background-work/services/alarms

## 6. Accessibility, Usage Access, overlay and foreground services

See the inventory in section 0. Rules that apply if the Protected Day stack ships:

- The app is not an accessibility tool, so `isAccessibilityTool` stays off. Play then requires an in-app prominent
  disclosure, affirmative consent and a Permissions Declaration Form.
- `specialUse` is reviewed by Play. `focus_session` and `protected_day_restriction` each need a declaration and
  a short video showing the user starting the feature.
- Foreground services must be user-perceptible, stoppable and started for a user-facing reason.
- Never use Accessibility or Usage Access data for advertising, profiling or tracking.

Sources: https://support.google.com/googleplay/android-developer/answer/10964491 ·
https://support.google.com/googleplay/android-developer/answer/13392821 ·
https://developer.android.com/develop/background-work/services/fgs/service-types ·
https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start

## 7. Media, photos and user-provided videos

For owner-supplied videos:
- Use bundled assets only when the owner has rights to distribute them and APK size is acceptable.
- If the app later accepts videos from the user's device, prefer Android Photo Picker or Storage Access Framework rather than broad media/storage permissions.
- Do not request `READ_MEDIA_VIDEO` or all-files access unless the core feature truly requires broad access and the narrower picker cannot meet it.
- Do not download/re-host YouTube or other third-party videos without permission.
- External URLs must be labeled external/online; bundled assets may be labeled offline.

Official source: https://support.google.com/googleplay/android-developer/answer/18265346

## 8. Prayer and location

Users can choose a city manually or request a one-time approximate fix on the prayer screen. Explain storage before the tap. The app requests ACCESS_COARSE_LOCATION only in the foreground. Manual city entry remains available after denial. Time calculations use the device time zone. No background tracking.

Exclude prayer location preferences from backup and transfer. Do not copy device coordinates into prayer history. Verify denial, revocation, provider timeout, travel and local time changes on a phone. Update Play declarations and the published privacy policy before release. See https://developer.android.com/develop/sensors-and-location/location/permissions and https://developer.android.com/identity/data/autobackup.

## 9. User-generated content and moderation

If future versions allow users to post public content, comments or uploads, add appropriate UGC terms, reporting, blocking, moderation, abuse response and removal workflows before enabling those features. The current owner-supplied editorial catalog is not a public UGC system.

## 10. Store readiness checklist

- [x] Target API 36.
- [ ] App title, short description, full description and screenshots match actual V1 features.
- [ ] Privacy policy public URL works and reflects actual behavior.
- [ ] Data safety form matches code, SDKs and all release variants.
- [ ] All runtime/special permissions have a core purpose and in-app explanation.
- [x] `USE_EXACT_ALARM` is not declared.
- [x] Accessibility and Usage Access are not in the Play build. Remaining declarations: `specialUse` (focus session), `mediaPlayback` (Adhan). `SYSTEM_ALERT_WINDOW` was removed in 1.0.2: «عرض المنشور» is an ordinary see-through activity that only the user's tap on a notification opens.
- [x] Notification prompt is contextual in code; app remains usable if denied (phone check pending).
- [ ] No fake/unsupported religious attribution or claims.
- [ ] Quran/hadith/adhkar sources and licenses are documented.
- [ ] Third-party media rights verified.
- [ ] Release signing: workflow ready (`android-release.yml`, four `WAZ_*` secrets); secrets not yet added. Release bundle builds unsigned in CI. versionCode 2 / versionName 0.2.0.
- [ ] Data deletion/contact/support details are available where required.

## 11. Do not treat this file as a generated privacy policy

A privacy policy must be written only after inspecting the exact shipped app behavior and SDK list. It needs the actual developer/controller contact, categories of data, purposes, processors, retention, security, deletion and jurisdiction-specific notices. Do not invent a developer legal entity, address or contact email.

Drafts prepared for the owner: `docs/PRIVACY_POLICY_DRAFT.md` and `docs/DATA_SAFETY_INVENTORY.md`. Neither is published or legally reviewed.
