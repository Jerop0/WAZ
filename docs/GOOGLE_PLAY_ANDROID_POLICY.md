# WADHAKKIR — Google Play / Android Policy Checklist

**Policy snapshot checked:** 2026-12-05  
**Package:** `com.wadhakkir`

This is an engineering and release-readiness checklist, not legal advice and not a completed privacy policy. The Play Console declarations must match the final shipped code, manifest, SDKs, backend and actual data flows.

## 1. Target API requirement

The Android app uses `compileSdk = 36` and `targetSdk = 36`. Both CI and the tag workflow install platform 36. The tag workflow still builds a debug APK.

Google's current target API level page says that starting **2026-08-31**, new apps and app updates submitted to Google Play must target **Android 16 / API level 36** (with specified platform exceptions). Therefore, before a normal Play submission/update, plan and complete:

- `compileSdk` 36 (or the current supported SDK required by the toolchain).
- `targetSdk` 36.
- Review Android 16 behavior changes and permission changes.
- Update Gradle/AGP/Kotlin only as required by the selected compile SDK; avoid unrelated upgrades.
- Check release build, target API policy and Play Console declarations before release.

Official source: https://developer.android.com/google/play/requirements/target-sdk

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

The manifest currently declares both:
- `SCHEDULE_EXACT_ALARM`
- `USE_EXACT_ALARM`

Review this before Play release.

`USE_EXACT_ALARM` is highly restricted. Google Play describes acceptable cases such as dedicated alarm/timer apps or calendar apps with event notifications. It should not be kept merely because the app sends general reminders. For other eligible user-facing use cases, evaluate `SCHEDULE_EXACT_ALARM`, which requires user-granted special app access on supported Android versions.

Do not request exact-alarm special access immediately on first launch without explaining the precise user-facing feature. If the user denies it, provide an inexact fallback and explain timing limits.

Official sources:
- https://support.google.com/googleplay/android-developer/answer/16558241
- https://developer.android.com/about/versions/14/changes/schedule-exact-alarms
- https://developer.android.com/develop/background-work/services/alarms

## 6. Accessibility, UsageStats, overlay and app restrictions

The inspected manifest declares or configures:
- `PACKAGE_USAGE_STATS`
- `SYSTEM_ALERT_WINDOW`
- an `AccessibilityService`
- `FOREGROUND_SERVICE_SPECIAL_USE`
- `specialUse` foreground services for restriction/focus behavior

The user removed Protected Day from the V1 visible experience. The app must review whether these components still run or are necessary.

Before shipping:
- Remove permissions/services that are not needed by the approved V1.
- Do not leave background app monitoring running solely because the service exists.
- If a future feature needs Usage Access, overlay or Accessibility, provide a dedicated clear disclosure, user action and opt-out.
- Accessibility API is not a general automation or app-control shortcut. It is restricted and requires declaration/review; uses must comply with Play's Accessibility policy.
- A foreground service must serve a valid, user-beneficial, core use case, be user-perceptible, stoppable and use the correct declared type. `specialUse` needs careful policy justification and declaration.
- Do not use Accessibility or UsageStats data for advertising, profiling or undisclosed tracking.

Official sources:
- https://support.google.com/googleplay/android-developer/answer/10964491
- https://support.google.com/googleplay/android-developer/answer/18265346
- https://support.google.com/googleplay/android-developer/answer/16558241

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

- [ ] Target API at least 36 for new app/update submissions after 2026-08-31.
- [ ] App title, short description, full description and screenshots match actual V1 features.
- [ ] Privacy policy public URL works and reflects actual behavior.
- [ ] Data safety form matches code, SDKs and all release variants.
- [ ] All runtime/special permissions have a core purpose and in-app explanation.
- [ ] `USE_EXACT_ALARM` reviewed and removed unless the app genuinely qualifies.
- [ ] Accessibility/UsageStats/overlay/special-use FGS reviewed and declared only if still necessary.
- [ ] Notification prompt is contextual; app remains usable if denied.
- [ ] No fake/unsupported religious attribution or claims.
- [ ] Quran/hadith/adhkar sources and licenses are documented.
- [ ] Third-party media rights verified.
- [ ] Release signing, versionCode, versionName and GitHub Release artifacts are correct.
- [ ] Data deletion/contact/support details are available where required.

## 11. Do not treat this file as a generated privacy policy

A privacy policy must be written only after inspecting the exact shipped app behavior and SDK list. It needs the actual developer/controller contact, categories of data, purposes, processors, retention, security, deletion and jurisdiction-specific notices. Do not invent a developer legal entity, address or contact email.
