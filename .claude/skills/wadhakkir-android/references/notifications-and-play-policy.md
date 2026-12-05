# WADHAKKIR Notifications and Play Policy — Engineering Notes

## Three independent notification families

1. **Prayer reminders:** local event schedule based on selected city and prayer calculation method.
2. **Adhkar reminders:** morning after Fajr, evening after Asr, sleep at chosen local time; mosque-related dhikr is shown as a contextual action/content, not fabricated location tracking.
3. **General reminders/content:** existing 100 sentences plus Posts, Intention, Good Character and approved Quran/hadith items.

Use distinct channels, stable notification IDs and independent schedulers/preferences. A general reminder must not replace or cancel prayer/adhkar alarms.

## General content notifications

- A notification includes a short title and one/two-line body.
- Provide a clear action such as `مشاهدة المنشور`.
- Deep-link to the actual item ID/route.
- Keep the content source type and attribution.
- Avoid immediate repeats; maintain bounded recent history.
- User can pause all or one category, choose frequency, and define quiet hours.
- Do not send an empty or placeholder item.

## Do not auto-detect activities without a feature and consent

The intention system may remind the user about prayer, adhkar, eating or work. Do not silently inspect apps, microphone, camera, location or device usage to infer that the user is eating/working. Use user-configured schedules, explicit in-app actions, or contextual reminders the user has enabled.

## Timing reality

- WorkManager periodic interval minimum is 15 minutes; runtime is not exact.
- Inexact alarms may be delivered later due to Doze, battery saver and OEM policies.
- Exact alarms are more precise but consume more resources and require permission/access depending on API/target; Android and Play restrict misuse.
- A one-minute user setting cannot be represented as a guarantee for an idle phone.
- FCM is a transport for server-originated notifications, not an exact local clock and not a bypass for Android background execution policies.
- Avoid permanent foreground service just to produce frequent reminders. FGS must have a valid visible core feature and be user stoppable.

## Permission UX

- `POST_NOTIFICATIONS`: explain the reminder benefit and request in context on Android 13+.
- `SCHEDULE_EXACT_ALARM`: request special access only when the user enables a feature needing precision; give a fallback.
- `USE_EXACT_ALARM`: do not declare unless the app qualifies under Google's restricted use cases (typically alarm/timer/calendar core category).
- UsageStats / overlay / Accessibility: don't request just because they could be useful; verify feature necessity and Play policies. Current V1 has removed Protected Day from the visible product scope, so audit legacy services/manifest declarations.

## Official sources

- Notification permission: https://developer.android.com/develop/ui/compose/notifications/notification-permission
- Time-sensitive notifications: https://developer.android.com/develop/ui/views/notifications/time-sensitive
- WorkManager periodic work: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work
- AlarmManager: https://developer.android.com/develop/background-work/services/alarms
- Exact alarm policy: https://support.google.com/googleplay/android-developer/answer/16558241
- Accessibility API policy: https://support.google.com/googleplay/android-developer/answer/10964491
- User data/prominent disclosure: https://support.google.com/googleplay/android-developer/answer/18265346
