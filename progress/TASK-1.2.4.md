# TASK 1.2.4 (versionCode 13)

Source request: the owner, 2 January 2027: the game of the adhkar has to go, and a normal counter comes instead.

| Old place | New place |
|---|---|
| «أذكاري الخاصة» ← «لعبة الذكر» ← choose, «ابدأ» ← the circle that jumps | «أذكاري الخاصة» ← «العدّاد»: the counter itself |

- Kept: the numbers of today in «أذكاري الخاصة», and the adhkar that the game had added to that list. The game kept nothing else.
- Gone: the circle, the pause, the window at the end of a round and a number of one's own for the round; 33, 100, 500 and none stay.
- Two quick presses could be counted as one, because both read the same number first. They are written one after the other now.
- The pictures for Google Play: the script waited for a reminder ten minutes before the prayer, which is five now, and older notifications hid the button that stops the Adhan.

## Work log

- `2c0d0d7`: Android CI 53222791908 green; the signed build 53222794807 opens, and the updates from 1.0.2, 1.1.0, 1.2.0 and 1.2.3 keep the data. The updates from 1.2.1 and 1.2.2
  were red: 1.2.3 is out, so these two showed «نسخة جديدة جاهزة» over the page where the test fills in its data. The test has no internet now.
- Sent to everyone on 2 January 2027, 00:51 UTC, as the owner asked, before the last two jobs of Look 53222791990 had ended. He also asked to leave only 1.2.3 in the update tests.
- The privacy page on the live server has the text of the repository since 00:36 UTC; the old one is in `/srv/wadhakkir/backups`. Nothing else of the live server was changed.
