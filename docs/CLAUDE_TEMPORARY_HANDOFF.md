# Temporary development handoff

## Session 2 (2026-12-17, from `e9eb5e3`)

| Area | What happened | State |
|---|---|---|
| Backend | Deployed release `20261217105525` after a fresh backup; migration 005 applied; PHP-FPM reloaded. `/ramadan` live and identical to the app's copy | **DEPLOYED** (`BACKEND_COMPATIBILITY_REPORT.md`) |
| Backend CI | FFmpeg installed, a skipped media check now fails the build, every file parsed on PHP 7.4 (`7d4466f`) | green, Backend #17 |
| Reminders | Each alarm carries its kind (a post moved by quiet hours stays a post); hourly intentions give way to the 7:00/21:00 slots; blocked reminders no longer use the daily cap; one post per local day, editor resends included and never in quiet hours (`deb9b69`) | CI green |
| Adhan | One notification per prayer per day (2101 only for the playing service); a 0-minute advance reminder merges into the Adhan with its intention (`deb9b69`). Licensed Fajr recording bundled with checksum (`05499ca`) | Fajr: bundled. Other prayers: **OWNER AUDIO ASSET REQUIRED** |
| Fasting | New feature: calendar with regional Ramadan dates, Eid, Tashreeq, the days before Ramadan; evening question with actions, daytime reminders only for days the user intends; Today card; guide screen; 19 two-source narrations (`9de62d0`) | CI green; DEVICE NOT VERIFIED |
| Play | Protected Day moved to the debug manifest; signed AAB from secrets in `android-release.yml`; unsigned release bundle built in every CI run; setup reminder only for the essential permission (`62b780c`) | CI green; signing secrets not added |
| Content | Technical wording removed from screens; meaning note once per section; `docs/content-review/hadith_evidence.csv`: 59 of 82 hadith matched to an encyclopedia entry with grade, 12 partial, 11 not found (`d07bf1c`) | Evidence only; 0 hadith marked verified |

Remaining after session 2: an Adhan recording for the other prayers; signing secrets and the Play Console forms; phone tests;
scholar review; reuse permission for حصن المسلم; the Monday virtue (Muslim 1162) needs a second source.

---


Work of 2026-12-17 on `main`, from `e9f61b4`. Written so the next session can continue without repeating anything.

## Status

| # | Workstream | Code | CI | Still open |
|---|---|---|---|---|
| 1 | Permissions, services, privacy | done, `898c1d7` | green, #116 | owner decision on Protected Day; owner facts for the privacy policy; phone check |
| 2 | Production backend | done, `23c6626` | green, #117 and backend #15 | **not deployed**, see "Deployment" |
| 3 | Reminder reliability | done, `0ca3892` | green in #119 | **real phone test pending** |
| 4 | Adhan | done, `61c360a` | green, #119 | **licensed recording needed**; phone check |
| 5 | Hadith and dhikr evidence | done, `8c41860` | green in #123 | scholar review; reuse permission for the book text |
| 6 | Today screen | done, `bff12af` | green in #123 | phone check |

Item 4 of the owner's list (overlay grouping) was excluded and not touched.

## What changed

**1. Permissions and privacy**
- The notification prompt opens only when the user taps the button under its explanation.
- The restriction service runs only when it can help and stops itself. It had no stop path before.
- Focus and restriction services no longer use a call that does not exist on Android 8 and 9.
- System receivers are not exported, so other apps cannot trigger reminders.
- Coordinates are no longer copied into the daily prayer rows.
- `ManifestPolicyTest` fails if the manifest and the permission table stop matching.
- Documents: `GOOGLE_PLAY_ANDROID_POLICY.md`, `PRIVACY_POLICY_DRAFT.md`, `DATA_SAFETY_INVENTORY.md`.

**2. Backend**
- Export now includes attachments, and import accepts exports that contain media. Both were broken.
- The app prefers the newer of the cached and bundled Ramadan dates.
- Details and evidence: `BACKEND_COMPATIBILITY_REPORT.md`.

**3. Reminders**
- Reminders held back for hours, repeated, or landing in quiet hours are skipped. Limits: `DEVICE_TEST_REMINDERS.md`.
- Granting exact alarms re-arms every family, not only the general reminders.
- A local log of the last 200 alarms, without text, can be shared by the user from the notifications screen.
- `tools/device/reminder_reliability.sh` sets up the test conditions over adb.

**4. Adhan**
- Off by default, per prayer: silent, short tone, or a full recording with a stop action and preview.
- A full recording is offered only when a file with complete licence data is bundled. None is. See `ADHAN_AUDIO.md`.

**5. Hadith and adhkar**
- Verified virtues went from 8 to 22 adhkar. Every new one was found word for word under its number and in a second source.
- 194 of 267 adhkar have a short meaning, shown as an editorial explanation that no scholar has reviewed.
- 15 adhkar show the exact ayat they quote.
- «لم يتم التحقق من الدرجة» is visible again; an earlier commit had removed it.
- Hadith: 82 records, 0 verified. Review queues are in `docs/content-review/`.

**6. Today**
- Order: next prayer and the five prayers, one intention, «وردي اليوم», then the earlier cards.
- «وردي» and the daily Quran screen had no link in the app. Today opens both.
- The user's Quran target carries to the next day. It used to reset to zero at midnight.

## Verification

| Kind | Result |
|---|---|
| JVM tests | run in CI only; none were run locally |
| Emulator tests (API 34) | run in CI only |
| Backend tests | 58 of 58 locally on the `_test` database; GitHub backend run #15 green |
| Live server, read only | manifest 200; media checksum, range and 304 correct; Ramadan **404** |
| Physical phone | **none**. No phone was connected |
| Scholar review | **none** |

## CI

| Run | Commit | Result |
|---|---|---|
| [#116](https://github.com/Jerop0/WAZ/actions/runs/49971959130) | `898c1d7` | success |
| [#117](https://github.com/Jerop0/WAZ/actions/runs/49972500025) | `23c6626` | success |
| [Backend #15](https://github.com/Jerop0/WAZ/actions/runs/49972499871) | `23c6626` | success |
| #118 | `0ca3892` | cancelled: a newer push replaced it in the queue |
| [#119](https://github.com/Jerop0/WAZ/actions/runs/49973737750) | `61c360a` (includes `0ca3892`) | success |
| [#120](https://github.com/Jerop0/WAZ/actions/runs/49974781472) | `8c41860` | JVM tests and APK passed. **Emulator job failed** after 136 s without running a test (no report was produced) |
| #121 | `bff12af` | cancelled: a newer push replaced it in the queue |
| [#122](https://github.com/Jerop0/WAZ/actions/runs/49975485671) | `f71deac` | JVM tests and APK passed. **Emulator job failed** the same way after 127 s |
| [Backend #16](https://github.com/Jerop0/WAZ/actions/runs/49975485572) | `f71deac` | success |

| [#123](https://github.com/Jerop0/WAZ/actions/runs/49976955179) | `fca423e` (same app code as `f71deac`) | **success**: build, JVM and emulator tests, test report produced |

The cause of the two earlier emulator failures is not known (the logs need a signed-in GitHub account). Neither produced a test
report, and #123 passed the same code, so they most likely stopped before any test ran.

## Deployment

Production was **not changed**: it runs `e6e74d0` without migration 005. A verified backup exists and 005 was rehearsed on a
restored copy. The deployment itself was refused by the permission check of the tool in use. Commands, checks and rollback are in
`BACKEND_COMPATIBILITY_REPORT.md`. The final step reloads the PHP-FPM pool that the other sites on the server share.

## Needed from the owner

1. Run the backend deployment, or allow it.
2. Test on a phone with `DEVICE_TEST_REMINDERS.md`.
3. Supply an Adhan recording with written permission.
4. Legal name, contact email, policy URL, log retention and age group for the privacy policy.
5. Decide on Protected Day: remove its permissions from the first Play release, or bring the feature back.
6. Find a qualified reviewer for the meanings, virtues and hadith.
7. Permission to reuse the text of حصن المسلم.

## Notes for the next session

- Owner files left as they were, uncommitted: `.claude/skills/wadhakkir-android/` edits, `videos/`, the ZIP, the DOCX and two PNG files in the
  root, and the execution prompt.
- Room is still v28. New settings use DataStore (`adhan_prefs`) and one small file (`reminder_delivery_log.tsv`).
- Pushing while a run is queued cancels the queued run. Check that the newest commit's run is green.
- Changing any adhkar or hadith text fails a fingerprint test on purpose. Review the change, then update the value.
- The app is a debug build for testing. It is not published on Google Play.

## Next task

Deploy the backend with the runbook, confirm that `/api/v1/ramadan` returns `expected`, then attach one image and one audio file to
a test post and check them on a phone.
