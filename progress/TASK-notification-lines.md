# Notifications in sections, a line editor, and the names and intentions back

Source request: the owner's prompt of 2026-12-25 (tasks 1 to 13). It replaces the two earlier prompts.

| No. | Task | Status |
|---|---|---|
| 1 | Bring the app branch into main and finish it | CI VERIFIED |
| 2 | Names and intentions back in the dashboard | CI VERIFIED |
| 3 | Each notification in 3 to 5 sections | CI VERIFIED |
| 4 | The right line at the right prayer | CI VERIFIED |
| 5 | Scholars' words tied to what is written | CI VERIFIED |
| 6 | Line editor in the dashboard | CI VERIFIED |
| 7 | Find a wrong line quickly | CI VERIFIED |
| 8 | Fasting and Ramadan posts in «الاستعداد لرمضان» | CI VERIFIED |
| 9 | Hijri date and Ramadan countdown | CI VERIFIED |
| 10 | Check all existing lines | CI VERIFIED |
| 11 | Tests, one commit, Actions green | CI VERIFIED (one main commit, then four fixes) |
| 12 | Deploy the dashboard and report | DEPLOYED |
| 13 | «عرض المنشور»: the full post over the screen, only when the user taps | CI VERIFIED |

## Decisions

- **Lines instead of layouts.** The 32 notification layouts filled a fixed text from mixed groups. Now every line has a type,
  its moments, its prayers and a fixed number (`tools/content/build_lines.py`), and `NoticeComposer` builds the notification.
  The old layouts and groups stay in the content package for phones on 1.0.1 and are not read by 1.0.2.
- **Room.** Android cuts a notification by height (measured from the platform's layouts: about 222 dp from Android 12, 167 dp
  before). The three main sections are chosen to fit whole. An optional section without room is shown in the window only.
- **`GET /api/v1/lines`** carries only what differs from the bundled lines. `/api/v1/catalog/worship` stays as it was.
- **Publishing.** The owner publishes intentions and plain advice. An ayah, a hadith or a scholar's words need a named review,
  unless the text is the one phones already have and only its times or links changed. Switching off always works at once.
- **Database.** Migration 008 adds `line_state` and `line_layout` and touches nothing else.
- **Removed:** the separate worship and adhkar alarms with their code, the old selector, and the name of Allah that was put
  under every post whatever the post said.
- **Religious text.** No ayah, hadith, grade or scholar's words were written or changed. The words around a narration were:
  «قال رسول الله ﷺ» stood before texts in which a companion describes or speaks. The lines that were switched off, the names
  whose ayah needs a review, and the two posts with a faulty copy of a hadith are in `content/ar/LINES_REVIEW_AR.md`.
- Website addresses of second sources moved from the app to `content/second_sources.json`.

## Needs a real phone (not verified)

How many lines fit on real phones; the speed of the window; a locked phone; the return to the previous app; the tone and the
silent-phone choice; the widget; the lock-screen line on phones that hide silent notifications.

## Work log

- Backend tests: 103 pass, on the VPS (throwaway database, four parts) and in run 51819333676 on `bbda342`.
- The app compiled first in CI. `391f6b1` writes compile errors as annotations, because the logs need a sign-in; `3d2b5ec`,
  `22b39a5` and `c0513a8` fix what CI found. Android CI run 51823723469 on `c0513a8` passed: build, unit tests, API 34 and API 29.
- **Prayer times were wrong in every version up to 1.0.1**, found by the new Cairo test: the second iteration received hours in
  place of a part of the day. Maghrib in Cairo was 10 minutes late in December and 21 minutes early in September. Fixed in
  `c0513a8`; all five times are within a minute of the Survey Authority's printed times for 18 December 2025.
- Deployed on 2026-12-25: release `20261225175542`, previous `20261224210952` kept, backup
  `/srv/wadhakkir/backups/*-before-notification-lines`, rehearsed first on a restored copy. Rows were only added. The answers
  that 1.0.1 reads are byte for byte the same, except `ramadan`, which lost the address of a website.
- Not done: signed release files for 1.0.2, and a check on a real phone.
