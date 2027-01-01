# Play Console answers

Checked against the code and the manifest of version 1.2.3 (versionCode 12, the `play` bundle) on 2027-01-01. The owner confirms each one before sending.

| Page | Answer |
|---|---|
| Privacy policy | `https://wazaker.amporia.net/privacy` |
| Ads | No |
| App access | All functionality is available without special access |
| Content rating | Reference/education type. No violence, sexual content, gambling, purchases or chat between users |
| Target audience | The owner decides. Choosing ages under 13 brings in the Families policy |
| Data safety | See below |
| Account deletion | The app has no accounts |
| Advertising ID | Not used. No advertising SDK |
| News app | No |
| Government app / financial features / health | No |
| Sensitive permission: exact alarm | Uses `SCHEDULE_EXACT_ALARM`, granted by the user. `USE_EXACT_ALARM` is not declared |
| Location | `ACCESS_COARSE_LOCATION` only, while the app is open. No precise and no background location |
| Updates | The `play` bundle is updated by Google only (In-App Updates). `REQUEST_INSTALL_PACKAGES` and `UPDATE_PACKAGES_WITHOUT_USER_ACTION` are only in the APK that we give out ourselves; the build fails if either is in the bundle |
| Not in this version | `SYSTEM_ALERT_WINDOW`, full-screen intents, accessibility service, usage access, photo or video access |

## Data safety

- No account, no ads, no analytics or crash-reporting SDK. Encrypted in transit: **Yes** (HTTPS only).
- Approximate location: optional, used on the phone only and never sent, so it is not "collected".
- **Search in hadiths:** when the user presses «ابحث» or «هل يصح؟», the words they typed go to hdith.com. Declare: App activity > In-app search history: *shared: yes*, *collected: no by us*, processed only to answer, optional, purpose: App functionality.
- **Recitations:** the sound is streamed straight from everyayah.com, or from mp3quran.net for a reciter of the longer list, only when the user presses. These sites see an IP address and the file asked for, like any website. No data type of the form fits it; it is written in the privacy policy.
- **Long books of tafsir:** when the user opens one, the phone asks surahapp.com (Tafsir Center) for that ayah. The site sees an IP address and the address asked for, like any website; no data type of the form fits it; it is written in the privacy policy.
- Our own server log keeps the IP address, time and address requested for no more than 15 days, for security and operation only. Cloudflare carries our traffic.
- «انسخ تقرير المشكلة»: the last error stays on the phone and is only copied by the user. Nothing is sent, so it is not "collected".

## Foreground services (App content > Foreground service permissions)

One type, **mediaPlayback**, for two services. Google asks for a description and a short video. `FOREGROUND_SERVICE_SPECIAL_USE` is gone since 1.1.0: remove its declaration if it was ever sent.

> **Adhan** (`AdhanPlaybackService`): plays the full Adhan at the prayer time, only for a user who chose the whole Adhan as the sound (the default is no sound at all) and only for the prayers that are switched on. It runs only for the length of the recording and shows a notification with a Stop button; the volume keys stop it too. It does not play while the phone is silent or in Do Not Disturb. If playback cannot start, a normal notification is shown.
>
> **Quran recitation** (`QuranVoiceService`): plays the recitation that the user started in the app and keeps it playing with the screen off, with the usual media controls on the lock screen. It ends when the user stops it.

Video: `4-adhan-video/adhan.mp4`, recorded from the signed 1.2.3 on an emulator: the choice of «الأذان كاملًا», the prayer time, the notification, and «إيقاف الأذان».

Risk: Google may say that the Adhan was not started by the user. If it is refused, set the whole Adhan aside for the first release and use «الله أكبر الله أكبر».
