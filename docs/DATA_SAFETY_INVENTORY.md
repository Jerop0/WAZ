# Google Play Data Safety: working inventory

**From the code on 2026-12-17. A preparation aid, not a submitted form.**
Definitions: https://support.google.com/googleplay/android-developer/answer/10787469 (checked 2026-12-17).

## Dependencies and transfers

`app/build.gradle.kts` contains only AndroidX, Compose, Room, DataStore, Media3, WorkManager and coroutines. There
is no analytics, crash-reporting, advertising, Firebase or account SDK.

| Destination | Code | What leaves the device |
|---|---|---|
| `https://wazaker.amporia.net/api/v1/manifest`, `/changes` | `HttpContentApi` | GET with the last content revision / ETag |
| `https://wazaker.amporia.net/api/v1/ramadan` | `RamadanRepository` | GET |
| media URLs from the content feed | `HttpMediaFetcher` | GET |
| `https://wazaker.amporia.net/api/v1/quran-*`, `/app` | `QuranTextsClient`, `UpdateServer` | GET; the address names the surah or the ayah of a long book |
| `https://hdith.com/api/v1` | `HdithApi`, only on a press | the words of the search |
| `https://dev.surahapp.com/api/v1` | `QuranTextsClient`, when a long book is opened | GET; the address names the book, the surah and the ayah |
| `everyayah.com`, `www.mp3quran.net` | `QuranVoice`, only on a press | GET of the recitation |
| external links | `ACTION_VIEW`, on tap | opens another app |

Each request also exposes the IP address and the platform User-Agent (device model, Android version) to the server
and to Cloudflare. No user identifier, location or worship data is sent.

## Data on the device

| Data | Store | Sent | Android backup |
|---|---|---|---|
| Goals, tasks, reflections, focus sessions | Room | no | yes |
| Prayer, adhkar and Quran progress, Ramadan plan | Room, DataStore | no | yes |
| Calculated prayer times and chosen city name | Room `prayer_time` | no | yes |
| Coordinates used for prayer times | DataStore `prayer_location_prefs` | no | **excluded** (cloud and device transfer) |
| Reminder delivery history | Room | no | yes |
| Foreground package name (dormant Protected Day) | memory only | no | no |

## Suggested form answers, for the owner to confirm

| Question | Suggested answer | Why |
|---|---|---|
| Collects or shares required user data types? | Review server logs first | The app sends no listed user data, but IP addresses in logs count if they are kept to identify users or infer location |
| Encrypted in transit? | Yes | HTTPS only; plain HTTP URLs are rejected in code |
| Can users ask for deletion? | On-device data: clear or uninstall | there are no accounts |
| Ads / analytics | No | no such SDK or call site |

## OWNER INPUT REQUIRED

- Legal developer name, contact email and public privacy-policy URL.
- How long nginx and Cloudflare logs are kept, and who can read them.
- Target age group.
- Decision on the Protected Day permissions (`GOOGLE_PLAY_ANDROID_POLICY.md`, section 0).
