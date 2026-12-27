# Release 1.0.2: signing secrets, copy and share, and the signed build

Source request: the owner's prompt of 2026-12-27 and its addition of the same day (task 4b).

| No. | Task | Status |
|---|---|---|
| 1 | Privacy page and Google Play texts match 1.0.2 | DONE; deployed 2026-12-27, release `20261227132334` |
| 2 | Release check on an emulator | DONE; passed in run 52123612288 |
| 3 | Signing key | DONE |
| 4 | Four secrets in GitHub | DONE |
| 4b | «نسخ» and «مشاركة» for every post, text and notification | CI VERIFIED (run 52112840805) |
| 4c | Short and long notifications (`TASK-short-long-share.md`) | CI VERIFIED, dashboard deployed |
| 5 | Signed build | DONE; final run 52168643517 on `cd5c741` |
| 6 | Check the files | DONE |
| 7 | Backup and report | DONE; the owner has his copy of the key, `github-secrets` deleted from the VPS |

## Decisions

- **Privacy page.** Wrong for 1.0.2 and corrected: the approximate location is read again when the app is opened (at most every
  six hours), not once; the floating card permission and the YouTube links no longer exist; the goals screens are not reachable;
  the city name, unlike the coordinates, is in the daily rows that Android may back up.
- **Log time.** nginx writes this site to the shared `access.log`: daily rotation, 14 kept, so at most 15 days.
- **Release check.** `tools/device/open_release.sh` opens the signed APK, visits the main pages, opens it a second time from
  cold, and fails on a crash, an ANR, a lost process or an error in the app's own log. It was tried here with a stand-in for
  `adb` (one good run and four kinds of failure). The job has no secrets.
- `gh` on the VPS is another program, so the official one is in `/opt/github-cli` (checksum verified).
- **Copy and share.** `ShareText` is the only place that writes a shared text. `Notices.builder` alone decides the buttons of a
  notification: «عرض المنشور», then its own buttons, then «مشاركة» if fewer than three. So there is no «مشاركة» in the tray
  after Fajr and Asr and on the fasting question; it is in the window.
- Two gaps in the stored posts, filled in the shared text: 80 names of Allah have a post without their ayah (it now also stands
  in the post inside the reading window), and library posts in المنشورات are stored without their sources.
- A web address inside a dashboard post is the only thing left out of a shared text. The app's own simple explanation of a
  dhikr («المعنى») is not shared: it is marked as not reviewed. A dhikr or hadith without a verified grade says so.
- No button on goals, tasks, «حاسب نفسك», the user's own dhikr list, the Quran plan, or the Ramadan checklist and notes.

## Work log

- 2026-12-27: no `*.jks` or `wadhakkir-signing` under /root, /home, /srv/wadhakkir, /WAZ, /etc or /opt, except Android debug keys.
- The in-app settings text says the approximate location «لا يدخل في النسخ الاحتياطي». True for the coordinates; the city name can be.
- GitHub sign-in by the owner; no Actions secret, environment or earlier release run existed. The key was then created with
  `play-store/create-upload-key.sh` in `~/wadhakkir-signing` (mode 700) and the four secrets were set from their files.
- `60cb670` (tasks 1 and 2): Android CI run 52112161898 and Backend tests run 52112161885 passed.
- The owner gave the publisher name and the contact email for the privacy page.
- First Android Release run 52120749848 on `a8689d4`: the bundle and the APK were built and signed. The signed APK opened twice and
  showed 15 pages without a crash, but the job failed: the check took the tag `WakeLock` of Google's services for the app's own.
  It now reads only the log of the app's processes (tried on that same log, with and without a real error in it).
- The pictures of that run showed the Hijri year as «١٬٤٤٨»; fixed, with two sentences about the location that did not match the policy.
- Android CI run on `59e2994` passed, then Android Release run 52123612288 on the same commit: signed build and emulator check green.

## The files of run 52123612288 (replaced, see the end)

| File | Bytes | SHA-256 |
|---|---|---|
| wadhakkir-1.0.2.aab | 17393822 | 80c5cce69e2ccf305a5c820aa23220c8bbe8adaa4f2f53b2e67f2fba09a497ff |
| wadhakkir-1.0.2.apk | 13198110 | c07a366029b406db9f0a0d9831afd3381533dc3c4032fe2b12f781724c517d34 |
| mapping-1.0.2.txt | 64638114 | 0f9594bc25dffcdc30866e981551507d1abd30709bbe6884db616fa4e433f81a |

Checked: package `com.wadhakkir`, 1.0.2 (5), target 36, not debuggable; both signed with the key in `~/wadhakkir-signing`; the API
address is https://wazaker.amporia.net; the permissions are those of the manifest plus AndroidX's own
`com.wadhakkir.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, without `SYSTEM_ALERT_WINDOW`.

## Not verified

Any real phone. The emulator check opens the pages; it does not send a notification, play the Adhan or restart the phone.

## The final build: Android Release run 52168643517 on `cd5c741`

| File | SHA-256 |
|---|---|
| wadhakkir-1.0.2.aab | baae59d42d45b7208805bd894266929230d68022d8af90f897e9ad69c0678ff6 |
| wadhakkir-1.0.2.apk | f2ec38a0eec514fb5afb91a3981febf4a5cb9cc1694566fcb3c0d411d47c0ea6 |
| mapping-1.0.2.txt | 097a19df64f87294f59a7d6699af27c07e79c9401d4bc4b27310f3824a8b3db2 |

It replaces the builds of 59e2994 and 800d12c, which must not be uploaded:

- **An ayah was cut** at the end of a full notification. Android leaves 202 dp for the text (161 before Android 12), adds 20 % between the
  lines and drops smaller letter sizes; the app had reckoned with more room. Now the lines are set closer, each text is
  measured with the phone's font, and a text without room gets its names beside the texts, then fewer lines, then the short
  form. `androidShowsEveryNotificationToItsLastWord` draws 272 notifications with Android's own layout on API 34 and API 29.
- 37 large cities had no English name ("Cairo" found only New Cairo).
- `store-screenshots.yml` took the Play pictures and the two service videos from this APK, and saw its real reminder before Asr, the
  alert at Asr, the reading window, the full Adhan with its stop button and a focus session.
- Run 52166918720 failed because Maven answered 429 for a test library; the downloads are now tried again.
- Dashboard: release `20261227210349` (the preview's room follows the app), backup `20261227T210348Z-before-preview-room`.
