# TASK APK: version 1.2.2 (versionCode 11)

The owner has a 1.2.1 (code 10) on a phone since 1 January 2027, and a phone takes only a higher number: everything of 1.2.1 goes out as 1.2.2.

Source request: `research/apk/PROMPT.md` (not committed), 29 December 2026. The dashboard stays as it is.
«Device» means the emulator of GitHub Actions. No real phone is attached to the VPS.

## Audit before any change (29 December, on commit 276bf50 = 1.2.0)

How it was looked at: the pictures of Look run 52472340225 (commit 64dff9b, Android 14) beside the approved pictures, the code, the live API,
the results of Actions, the live database (read only) and the newest backup. States: DONE = done and tested; UNTESTED = done, not tested;
HALF; MISSING; DIFFERENT = differs from the picture.

| No. | Point | State | How it was checked |
|---|---|---|---|
| 1.1 | `maani` (meaning-word-oldv) on our server | MISSING | not in `QuranTexts::WORKS`; the source itself answers for 2:142 and 36:1 |
| 1.2 | All ayat brought ahead of time | MISSING | live table: 395 texts of السراج, 34 of الإعراب, 6 of التصريف; range addresses work for all three books |
| 1.3 | The bar المعنى، الإعراب، التصريف، القراءات | DIFFERENT | picture box-word: a drop-down list |
| 1.4 | The word on top, arrows to the next and previous word | MISSING | picture box-word; arrows only in the full box |
| 1.5 | «معنى الآية» and «كلمات لها شرح» when nothing explains the word | MISSING | code: the box jumps to الإعراب |
| 1.6 | القراءات without `@`, `/`, `---` | MISSING | `SourceText` does not know them |
| 1.7 | «افتح الإنترنت مرة واحدة…» as a message of its own | MISSING | code: one message for every failure |
| 1.8 | The box with a real text in it | UNTESTED | on every picture the texts say «تعذّر التحميل»: the server had no such address yet at that hour |
| 2.1 | Strip of colours floats, «أخفِ», «الألوان» in the bar | MISSING | code: the strip stands in the column and shrinks the page |
| 2.2 | Moon or sun beside the search | MISSING | picture mushaf-colours: only the search |
| 3.1 | Finds, checks and installs a new version | DONE | job «The app updates itself», green on 276bf50 |
| 3.2 | The sheet on opening, «حدّث الآن», «لاحقًا», the card on اليوم | MISSING | code: only the page «التحديث» |
| 3.3 | Ordinary digits in version numbers | DIFFERENT | picture updates: «١٫٢٫٠» style digits |
| 3.4 | Google Play asks on each opening | HALF | asks once per start (`asked`) |
| 4.1 | Name WaZaker everywhere | MISSING | «وَذَكِّر» in 9 source files; `app_name` too |
| 4.2 | The owner's logo | MISSING | the old mark in the launcher, splash and setup |
| 5.1 | Long form: five linked sentences | MISSING | code: 3 to 5 sections with titles |
| 5.2 | Short form: three whole sentences | DIFFERENT | code: three shortened rows |
| 5.3 | No titles, words in colour | MISSING | code |
| 5.4 | Never cut | HALF | whole sections and `AlertHeight` exist; to be redone for the new form |
| 5.5 | Sunrise, or 7 | MISSING | «منشور الصباح» at a fixed 7 |
| 5.6 | Day of fasting | MISSING | the notifications do not know it |
| 5.7 | Night, 9 or القيام | MISSING | «منشور المساء» at a fixed 9 |
| 5.8 | Settings page of the notifications | DIFFERENT | picture alerts beside 3_settings |
| 5.9 | The dashboard builds the same | HALF | `NoticeBuilder` is written in the working tree, not committed, not live |
| 6.1 | No sound, vibration, four tones, the whole adhan, a sound of the phone | DONE | `AdhanTest`, `AlertChannelsTest` green; not heard by anybody |
| 6.2 | `wood`; drop beside «قطرة»; two voices of the takbir; four takbirs; short adhan; new files | MISSING | assets of the app; one takbir of one voice |
| 6.3 | Each prayer alone: sound | DONE | «مخصص», `AdhanTest` |
| 6.4 | Each prayer alone: voice, minutes; الشروق and الليل | MISSING | one recording and one number for all |
| 6.5 | Button to stop on the notification; stops for a call | UNTESTED | code: stop action and audio focus; no test with a call |
| 6.6 | Stop with the volume keys | MISSING | code |
| 6.7 | Loudness -20 LUFS | DIFFERENT | measured: fajr -17.9, general -17.8, takbir_malmo -16.9, wood -27.0, drop -24.9 |
| 6.8 | More muezzins, brought from our server | MISSING | |
| 7.1 | A short video for each of the 17 features, from our server | MISSING | one film inside the app |
| 7.2 | Search and «؟» on each page | MISSING | code of `GuideScreen` |
| 8.1 | 1.2.1, code 10, signed, only for his phone | MISSING | live: 1.1.0 (7) and 1.2.0 (9), both only TEST |
| 8.2 | Papers for Google Play with the new name, pictures, reasons | MISSING | the old ones have the old name |
| L | The look of LOOK.md: ten screens, dark and light | DONE | each beside its picture; what is left is in the next two rows |
| L.1 | الرَّحْمَٰنُ with vowels on the page of a name | DIFFERENT | the app writes «الرحمن»; our data has no vowels for the names |
| L.2 | A post shows its topic as the small title | DIFFERENT | the first post shows «مقال» |

Outside the app: Android CI and Backend tests are green on 276bf50. Everything of the app is on GitHub; task 13 of the dashboard (bar, notices,
links) is only in the working tree. The newest backup is of 29 December 11:14: checksums right, the dump complete. It holds the database only,
lies on the same disk, and nothing makes one by itself. The disk is 92 % full (7.6 GB left).

Still open from before: the photo of the pause signs, the terms of the Quranic Arabic Corpus, pictures of the night paper, the player and the colours,
the update test from 1.1.0, the step of the 80 hadiths on the server (waits for the owner).

## Tasks

| No. | Task | State |
|---|---|---|
| 1 | The meaning of every word | WRITTEN; looked at on Android 14; the server part is not live and the 6,236 ayat are not brought yet |
| 2 | The Mushaf: hide the strip; night and day | DONE on Android 14 |
| 3 | A new version shows itself | DONE on Android 14: a real round, with and without the permission |
| 4 | The name WaZaker and the logo | WRITTEN, pictures to be looked at |
| 5 | The notifications | WRITTEN, device tests and pictures to come |
| 6 | The adhan and the sounds | WRITTEN, device tests to come; nobody has listened |
| 7 | A short video for each feature | TODO, after the owner's yes to the pictures: the films show the final look |
| 8 | Ready for the release | TODO |

## After the test on real phones (`research/apk/FIXES.md`, 1 January 2027)

States: WRITTEN = in the code with tests, not yet green or not yet looked at; DONE = green on GitHub and looked at. Nothing here was checked on a real phone.

| No. | Job | State |
|---|---|---|
| 1 | The texts of the Quran | SERVER WRITTEN and tested (142 tests green, 20 readers at once); NOT LIVE; collecting into a copy since 1 January 12:56; APP WRITTEN |
| 2 | اليوم: sunrise, the next time, رمضان, Arabic digits, the wheel | WRITTEN |
| 3 | «زادي اليوم» | WRITTEN |
| 4 | «اضبطها» opens the phone's own page | WRITTEN |
| 5 | The fasting calendar | WRITTEN |
| 6 | The evidence in «تعلّم الصلاة» | WRITTEN; 42 of 42 quotations agree with hdith.com, also 1395 and 780 |
| 7 | The khatma has its own place | WRITTEN |
| 8 | One line on the lock screen | WRITTEN, together with 14 |
| 9 | The update test | PROVED: the run updated from 1.2.0 with the buttons of 1.0.2, so nothing had been saved. The test now checks that first, and runs from 1.0.2, 1.1.0 and 1.2.0; a signed run is still to come |
| 10 | The small counter and the swipe | WRITTEN |
| 11 | Low cards for titles | WRITTEN |
| 12 | A new name in every notification | WRITTEN; a name after 96 notifications, any other sentence after a whole day (the owner, 1 January: names three days at least, the rest one day) |
| 13 | The calm start | WRITTEN |
| 14 | Three widgets, one press to add them | WRITTEN |

- 1: why «المعنى بس شغال»: the live server was deployed on 29 December at 11:15, before the address for all the words of an ayah was written (15:49). It answered 404 to all 233
  such questions of 29 to 31 December. The limit of the source cost three answers in the same days.
- 1: `tafsir-tabary` and `tafsir-baghawy` answer, but the list of the source (`/projects`) does not name them, as with `meaning-word-oldv`.
- 6: the pages that `prayer_evidence.json` names no longer exist on hdith.com; the texts were compared through its API, one request a second.

## Work log

- 1: 8,542 words find their own entry in «السراج», not 8,600: every entry of the book but one («بصۜطة», 7:69) goes to its words. The count of 8,649 needs matches
  such as «أُمِّيُّونَ» for «أَمَانِيَّ», which would be a wrong meaning. Test over the whole book: `WordMeaningTest`.
- 1: the server asks a whole ayah at once for المعنى، الإعراب، التصريف and القراءات (`/api/v1/quran-words/{work}/{surah}/{ayah}`). `backend/bin/bring-quran-words.php`
  brings all ayat at night; it was not started, because the check of auto mode stopped the write to the live database.
- 1: signs found in the texts of the source: `@`, `/`, `---{}---` in القراءات (once with «﴿»); `{}` around ayat in التصريف and المعنى; none in الإعراب.
- 2: beside a picture without the strip only the strip and its button differ, in 1080 x 2337 pixels.
- 2: found on the way: a screen reader was sent to the mirrored place of an ayah in rows with several ayat. Corrected.
- 3: Android closes an app that it updates and does not open it again, so the sheet says «ثم تفتحه من جديد» and a quiet notification leads back.
- 4: the dashboard keeps its old title and mark: the owner said to leave it as it is. The privacy page has the new name.
- 5: with links first and a rest of 7 days about one sentence in six is linked to the name over a year. The dashboard's `NoticeBuilder` (not committed)
  still has the older rule without the rest of 7 days.
- 5: at 7 o'clock the title stays «منشور الصباح»: the prompt names a title only for sunrise.
- 6: four takbirs and the short adhan are the beginning of the whole recording until a silence, so no file was added for them.
- 6: today's «قطرة» stays: at the same loudness it has more room before it distorts than `drop.ogg`. No further muezzin was added; the eight found are in
  `docs/ADHAN_AUDIO.md` with the reason for each.
- The Android 10 emulator of run 52525628356 gave every app 16 MB and the app ended there; a real phone gives 96 or more. The device scripts now set 192.
