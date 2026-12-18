# Adhan at the prayer time

**Status (2026-12-18) — separate Fajr and general recordings bundled.**

| Prayer | Sound |
|---|---|
| Fajr | `adhan/fajr_malmo.ogg`: Islamic Center Malmö, CC BY 3.0, via Wikimedia Commons (licence reviewed there). Cut at 238.5 s before a supplication the muezzin adds after the Adhan, faded, loudness-normalised. Content checked by speech recognition and pauses: complete, «الصلاة خير من النوم» twice. Checksum in `catalog.json`. |
| Other prayers | Adaptation of the same CC BY 3.0 audio, with Fajr-only phrases removed. |

Candidates rejected for the general Adhan: `Adhan.ogg` and `Adhan in Istanbul` (CC0, 42 s and 50 s, incomplete);
`Adhan, Great Mosque of Mecca 2013` (stops before the closing takbir); `The Adhan - Aaqib Azeez` (uploader is not the
reciter and gives no source); Mecca Maghrib 2012, Hassan II and Shalqar (crowd noise or too quiet to verify).
The general track derives from the checksum-verified Fajr asset. The two Fajr-only lines were previously located at 189 and 200 seconds. Silence detection at −35 dB located pauses at 185.94–188.20 and 207.04–209.50 seconds. Joined the section ending at 186.8 s to the section beginning at 208.2 s with an 80 ms crossfade. Ogg Opus mono, 26 kb/s, decoded duration about 217 seconds. Listen to both tracks before public release. See [source and attribution](https://commons.wikimedia.org/wiki/File:Eid_al-Fitr_Fajr_azan_at_Malm%C3%B6_Mosque_-_19_August_2012.webm) and [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/).

## Behaviour

- Off by default. Set from الصلاة ← الأذان عند دخول الوقت, per prayer.
- Sounds: silent notification, the phone's short notification tone, or a full recording.
- Independent of the advance reminder, the follow-up after the prayer, adhkar and general reminders.
  If the advance reminder is set to 0 minutes, its intention is merged into the Adhan alert.
- A full recording plays only when one is bundled, the phone is not silent or in Do Not Disturb,
  notifications are allowed, and exact alarms are granted. Otherwise the short tone notification is used,
  which Android mutes by itself when it should.
- Playback uses the notification volume. The app never changes volume or Do Not Disturb.
- The stop action, dismissing the notification, a call, another app taking audio focus, or unplugging a headset ends it.
- More than 10 minutes late: skipped. The same prayer is not announced twice within 6 hours.

## Platform limits (official pages checked 2026-12-17)

- Android 12+ lets a background app start a foreground service from an **exact** alarm that completes an action the
  user asked for, so a full recording needs exact-alarm access.
  https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
- Android 15+ does not allow `mediaPlayback` services to start from `BOOT_COMPLETED`. Boot only re-arms the alarm here.
  Audio focus also needs a running foreground service, which is why playback starts after `startForeground`.
  https://developer.android.com/about/versions/15/behavior-changes-15
- **Play review risk:** Google describes `mediaPlayback` as user-initiated playback. Here the user opts in beforehand
  and an alarm starts it. Explain this in the declaration. If Play refuses, keep the silent and tone options and
  remove `AdhanPlaybackService` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`.
  https://support.google.com/googleplay/android-developer/answer/13392821

## Adding a recording

1. Get a file the owner recorded, or one whose licence allows redistribution inside an app. Keep the written permission.
2. Put it in `app/src/main/assets/adhan/`, as OGG, MP3 or M4A.
3. Add a row to `app/src/main/assets/adhan/catalog.json`. Every field is required:

```json
{
  "id": "stable_id",
  "titleAr": "الاسم الظاهر للمستخدم",
  "assetPath": "adhan/file.ogg",
  "fajrOnly": false,
  "creator": "المؤذن أو صاحب التسجيل",
  "source": "where the file and the permission came from",
  "license": "licence name or written permission, with date"
}
```

4. Use `"fajrOnly": true` only for a recording that contains «الصلاة خير من النوم». It is never used for another prayer.
5. `AdhanTest.everyBundledRecordingIsDocumentedAndPresent` fails if a file and its row do not match.

## Needs a phone

Lock-screen playback, the stop action, silent mode and Do Not Disturb, an incoming call, Bluetooth and headset removal,
Doze, and a reboot before the prayer time. Record results in `docs/DEVICE_TEST_REMINDERS.md`.
