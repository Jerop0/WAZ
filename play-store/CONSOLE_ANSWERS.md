# Play Console answers

These come from the code of version 1.0.1. The owner confirms each one before sending.

| Page | Answer |
|---|---|
| Privacy policy | `https://wazaker.amporia.net/privacy` (must open publicly first) |
| Ads | No |
| App access | All functionality is available without special access |
| Content rating | Reference/education type. No violence, sexual content, gambling, purchases or chat between users |
| Target audience | The owner decides. Choosing ages under 13 brings in the Families policy |
| Data safety | No account, ads or analytics SDK. Coordinates are used on the phone only and never sent. Data is encrypted in transit. Check server and Cloudflare IP logs before answering "no data collected" |
| Government app / financial features / health | No |
| Sensitive permission: exact alarm | Uses `SCHEDULE_EXACT_ALARM`, granted by the user. `USE_EXACT_ALARM` is not declared |

## Foreground services (App content > Foreground service permissions)

Google asks for a description and a short video for each type.

**mediaPlayback** (`AdhanPlaybackService`)
> Plays the full Adhan at the prayer time that the user turned on in the Adhan settings. It runs only for the length of the recording, shows a notification with a Stop button, and never starts for a prayer that is off. If playback cannot start, a normal notification is shown.

Video: turn the Adhan on, choose the full Adhan, wait for the prayer time, show the notification, press Stop.

Risk: Google may say that this playback was not started by the user. If it is refused, set the full Adhan aside for the first release and use the short tone.

**specialUse, subtype focus_session** (`FocusForegroundService`)
> Shows a running countdown for a focus session that the user starts with a button, with Pause and Finish actions. It stops when the session ends.

Video: More > Focus > start a session, show the notification, press Finish.
