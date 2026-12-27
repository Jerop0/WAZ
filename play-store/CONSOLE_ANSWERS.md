# Play Console answers

Checked against the code and the manifest of version 1.0.2 (versionCode 5) on 2026-12-27. The owner confirms each one before sending.

| Page | Answer |
|---|---|
| Privacy policy | `https://wazaker.amporia.net/privacy` (must open publicly first) |
| Ads | No |
| App access | All functionality is available without special access |
| Content rating | Reference/education type. No violence, sexual content, gambling, purchases or chat between users |
| Target audience | The owner decides. Choosing ages under 13 brings in the Families policy |
| Data safety | No account, ads or analytics SDK. Approximate location is optional, used on the phone only and never sent, so it is not "collected". Data is encrypted in transit (HTTPS only). Our server log keeps the IP address, time, address requested and platform user agent for no more than 15 days, for security and operation only; it is not used to identify users or find their location. Cloudflare is in front of the server. The owner confirms "no data collected" with this in mind |
| Account deletion | The app has no accounts |
| Advertising ID | Not used. No advertising SDK |
| News app | No |
| Government app / financial features / health | No |
| Sensitive permission: exact alarm | Uses `SCHEDULE_EXACT_ALARM`, granted by the user. `USE_EXACT_ALARM` is not declared |
| Location | `ACCESS_COARSE_LOCATION` only, while the app is open. No precise and no background location |
| Not in this version | `SYSTEM_ALERT_WINDOW`, full-screen intents, accessibility service, usage access, photo or video access |

## Foreground services (App content > Foreground service permissions)

Google asks for a description and a short video for each type.

**mediaPlayback** (`AdhanPlaybackService`)
> Plays the full Adhan at the prayer time, only for a user who chose "full Adhan" as the sound (the default is a short tone) and only for the prayers that are switched on. It runs only for the length of the recording and shows a notification with a Stop button. It does not play while the phone is silent or in Do Not Disturb. If playback cannot start, a normal notification is shown.

Video: Settings (الإعدادات) > تنبيهات الصلاة, turn the Adhan on, choose «أذان كامل», wait for the prayer time, show the notification, press «إيقاف الأذان».

Risk: Google may say that this playback was not started by the user. If it is refused, set the full Adhan aside for the first release and use the short tone.

**specialUse, subtype focus_session** (`FocusForegroundService`)
> Shows a running countdown for a focus session that the user starts with a button, with Pause, Resume and Finish actions. It stops when the session ends.

Video: More (المزيد) > التركيز > start a session, show the notification, press «إنهاء».
