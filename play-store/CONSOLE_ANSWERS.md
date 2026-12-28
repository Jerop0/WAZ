# Play Console answers

Checked against the code and the manifest of version 1.1.0 (versionCode 6, the `play` bundle) on 2026-12-28. The owner confirms each one before sending.

| Page | Answer |
|---|---|
| Privacy policy | `https://wazaker.amporia.net/privacy` (must open publicly first) |
| Ads | No |
| App access | All functionality is available without special access |
| Content rating | Reference/education type. No violence, sexual content, gambling, purchases or chat between users |
| Target audience | The owner decides. Choosing ages under 13 brings in the Families policy |
| Data safety | No account, ads or analytics SDK. Approximate location is optional, used on the phone only and never sent, so it is not "collected". Data is encrypted in transit (HTTPS only). **Search in hadiths:** when the user presses «ابحث» or «هل يصح؟», the words they typed go to hdith.com, which also sees the IP address like any site. Declare it as: App activity > In-app search history: *shared: yes*, *collected: no by us*, processed only to answer, optional (the rest of the app never needs it), purpose: App functionality. The app and our server keep neither the words nor the answers. Our own server log keeps the IP address, time and address requested for no more than 15 days, for security and operation only. Cloudflare carries our traffic |
| Account deletion | The app has no accounts |
| Advertising ID | Not used. No advertising SDK |
| News app | No |
| Government app / financial features / health | No |
| Sensitive permission: exact alarm | Uses `SCHEDULE_EXACT_ALARM`, granted by the user. `USE_EXACT_ALARM` is not declared |
| Location | `ACCESS_COARSE_LOCATION` only, while the app is open. No precise and no background location |
| Updates | The `play` bundle is updated by Google only (In-App Updates). `REQUEST_INSTALL_PACKAGES` and `UPDATE_PACKAGES_WITHOUT_USER_ACTION` are only in the APK that we give out ourselves; the build fails if either is in the bundle |
| Not in this version | `SYSTEM_ALERT_WINDOW`, full-screen intents, accessibility service, usage access, photo or video access |

## Foreground services (App content > Foreground service permissions)

Google asks for a description and a short video. `FOREGROUND_SERVICE_SPECIAL_USE` is gone since 1.1.0 with the focus mode: remove its declaration if it was sent.

**mediaPlayback** (`AdhanPlaybackService`)
> Plays the full Adhan at the prayer time, only for a user who chose the whole Adhan as the sound (the default is no sound at all) and only for the prayers that are switched on. It runs only for the length of the recording and shows a notification with a Stop button. It does not play while the phone is silent or in Do Not Disturb. If playback cannot start, a normal notification is shown.

Video: Settings (الإعدادات) > الأذان والإشعارات > الصوت عند دخول الوقت, choose «الأذان كاملًا», wait for the prayer time, show the notification, press «إيقاف الأذان».

Risk: Google may say that this playback was not started by the user. If it is refused, set the whole Adhan aside for the first release and use «الله أكبر الله أكبر».
