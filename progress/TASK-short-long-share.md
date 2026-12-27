# Short and long notifications, and copy and share

Source request: the owner's prompt of 2026-12-27, before the signed build of `TASK-release-1.0.2.md`.

| No. | Task | Status |
|---|---|---|
| 1 | Short notification: 3 lines | WRITTEN; waiting for CI |
| 2 | Short text for every line | DONE: 173 lines have one, 103 are listed for the owner |
| 3 | Setting «شكل الإشعارات» with the difference shown | WRITTEN; waiting for CI |
| 4 | The same choice at the first opening | WRITTEN; waiting for CI |
| 5 | Dashboard: short text and both previews | WRITTEN; waiting for CI |
| 6 | «نسخ» and «مشاركة» everywhere | CI VERIFIED (`05a999f`, run 52112840805) |
| 7 | Tests, one commit, Actions green, deploy, report | IN PROGRESS |

## Decisions

- **One choice of lines.** `NoticeComposer` chooses as before and also makes the three rows. The short form takes them when the
  chosen lines have a short text; only when one has none does it take the next line that has. The history is shared, so
  changing the form repeats nothing.
- **Third row.** For a prayer: the benefit or the dhikr of the same notification, or its line for the moment when that is about the
  prayer (never the advice for daily life). Morning and evening: the thing to do. Fasting: the question or reminder, whole.
- **Short texts** (`tools/content/short_texts.py`). 46 letters with the row's label, so that it is really one row. By this
  count 54 names have one (56 fit; two of them do not say enough alone), fewer than the 65 of the request. Of a line about an ayah, a hadith or a scholar's words the short
  text is the whole line, or our own title or practical step; the script refuses a piece of it. Quotes are never in the short form.
- **Stored lines of the dashboard** get the short text of the app as long as their text is the app's. Nothing is imported or
  written to the database, and phones that do not know the new field ignore it.
- **Publishing.** A short text follows its line: the owner publishes his own words; the others wait for a named review.

## Lines that can fill each row of the short form

| Notification | النية | الاسم | Third row |
|---|---|---|---|
| Before: Fajr / Dhuhr / Asr / Maghrib / Isha | 15 / 14 / 14 / 13 / 14 | 54 | 32 / 29 / 29 / 28 / 29 |
| At the Adhan: the same order | 15 / 14 / 14 / 13 / 14 | 54 | 29 / 27 / 27 / 26 / 26, and 15 of names |
| After: the same order | 8 each | 54 | 6 / 5 / 5 / 7 / 6, and 1 of a name |
| Morning | 32 | 54 | 2, and 26 of names |
| Evening | 8 | 54 | 15 |

After the prayer is the smallest group: a third row there comes back after about five days.

## Work log

- The only change in the bundled library is the added short texts (compared item by item with the one before).
- Android CI run 52114748964 on `a62fdf8` failed in one test of copying: the test read the clipboard before its window had the
  focus. The test now waits for it; the app's code was the same as in the green run before it.
