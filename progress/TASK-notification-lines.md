# Notifications in sections, a line editor, and the names and intentions back

Source request: the owner's prompt of 2026-12-25 (tasks 1 to 13). It replaces the two earlier prompts.

| No. | Task | Status |
|---|---|---|
| 1 | Bring the app branch into main and finish it | IMPLEMENTED |
| 2 | Names and intentions back in the dashboard | IMPLEMENTED |
| 3 | Each notification in 3 to 5 sections | IMPLEMENTED |
| 4 | The right line at the right prayer | IMPLEMENTED |
| 5 | Scholars' words tied to what is written | IMPLEMENTED |
| 6 | Line editor in the dashboard | IMPLEMENTED |
| 7 | Find a wrong line quickly | IMPLEMENTED |
| 8 | Fasting and Ramadan posts in «الاستعداد لرمضان» | IMPLEMENTED |
| 9 | Hijri date and Ramadan countdown | IMPLEMENTED |
| 10 | Check all existing lines | IMPLEMENTED |
| 11 | Tests, one commit, Actions green | IN PROGRESS |
| 12 | Deploy the dashboard and report | TODO |
| 13 | «عرض المنشور»: the full post over the screen, only when the user taps | IMPLEMENTED |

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

- Backend tests: every test passes locally on a throwaway database, run in four parts.
