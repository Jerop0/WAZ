# WaZaker APK: everything before the release

You are Claude on the owner's VPS. **The owner says: the dashboard is fine now, work only on the APK.** Leave the dashboard and its copy as they are. This is version 1.2.1, versionCode 10. Everything he and his tester Ayman found on their phones is here.

The rules of `research/dashboard/PROMPT.md` hold: no change to an ayah, a hadith or a scholar's words; no secrets in the public repository; older phones keep working; `research` is not committed to `main`. Keep `progress/TASK-APK.md` with this table and what you really tested.
Where there is a picture in `screens/`, the app looks like it. Where there is none, use the same cards, colours and fonts (`research/1.1.0/look`).

| No. | Task | State |
|---|---|---|
| 1 | The meaning of every word | TODO |
| 2 | The Mushaf: hide the strip of colours; night and day in one press | TODO |
| 3 | A new version shows itself when the app opens | TODO |
| 4 | The name WaZaker and the logo | TODO |
| 5 | The notifications | TODO |
| 6 | The adhan and the sounds | TODO |
| 7 | A short video for each feature | TODO |
| 8 | Ready for the release | TODO |

**New on 31 December: read `FIXES.md` first. Where it differs from this file, it wins.**

Do 1 to 6 in this order, 7 when nothing changes in the look any more, 8 last.

## 1. The meaning of every word

Ayman pressed «السفهاء» and got nothing; for him nearly no meaning works. The reason: «السراج» explains only about 10 % of the words. The owner said «سورة» has the meaning of all words, and he was right. I had missed it.

**The address, in their public API** (https://dev.surahapp.com/api/docs/, no key):

- one word: `https://dev.surahapp.com/api/v1/word/meaning-word-oldv/2/142/2`
- a whole ayah in one request: `https://dev.surahapp.com/api/v1/word/meaning-word-oldv/{sura}/{ayah}/1/{number of words}`. It answers a list; for an ayah of one word a single object, not a list.
- Each answer has `word_number`, `word` and `content`. Checked on 29 December: 2,401 of 2,401 words in 175 random ayat have a meaning, and every word stands at the same number as in our text (three differ only in how «الليل» is spelled). السفهاء in البقرة ١٤٢، النساء ٥ and الأعراف ١٥٥ is there.
- `meaning-word`, without `-oldv`, is the second edition. It is still being written and is closed: do not use it.

**What to do**

1. A new work on our server, `maani` => `word/meaning-word-oldv`. Ask for a whole ayah and keep each word. The answer belongs to the touched word only if `word` agrees with ours (compare as in `WORD_BOX.md`).
2. **Bring all 6,236 ayat ahead of time**, at night, at most 30 requests a minute (see `FIXES.md`), so that a phone never waits and the app does not stop if their server does. Do the same for الإعراب and التصريف if their range address works too. It can be stopped and goes on where it was. Report how many are kept.
3. In the box: if «السراج» explains the word, it stands first, and «معاني الكلمات» below it. Otherwise «معاني الكلمات» alone. Under each text its book: «معاني الكلمات، الفريق العلمي بمركز تفسير، الإصدار الأول». Add it to المصادر والمراجع.
4. «معنى الآية» from `WORD_BOX.md` is only for the case that a word is missing in both.
5. The text as it comes, with nothing added or shortened. The app keeps what was opened, and brings the words of the open page ahead, on Wi-Fi.
6. A test with السفهاء at its three places, a one-word ayah (يس ١), and 300 words over the whole Quran.

**The owner should know:** the center itself calls this book «إصدار 1 - غير منشور» and notes that a newer edition is coming. So the switch for it in the dashboard stays, the reviewer can report a mistake in it, and the owner writes to the center: «نستخدم في تطبيقنا المجاني كتاب معاني الكلمات (meaning-word-oldv) من واجهتكم البرمجية مع ذكر اسم المركز. هل
تسمحون بعرضه، وهل ننتظر الإصدار الثاني؟». If they say no, switch it off; the box still works.

The bar المعنى، الإعراب، التصريف، القراءات instead of the list, and القراءات without the signs of the source, stay as in `WORD_BOX.md`. The owner asked for the bar himself.

## 2. The Mushaf (pictures 3 and 4)

**The strip of the tajweed colours.** It takes room and changes the page. Now:

- It floats above the bar. The page never moves, shrinks or scrolls when it comes or goes. Compare a picture of the page before and after: not one pixel of the text differs.
- «أخفِ» on the strip hides it. In the bar below stands «الألوان», only while the colours are on: one press shows or hides the strip. The choice is remembered. The letters keep their colours when the strip is hidden.
- The first time the colours are switched on, the strip is open.

**Night and day.** They were hidden inside «الخط». Now a moon (a sun at night) on top, beside the search: one press changes between the night paper and the light paper he used last. «الخط» keeps the size, the kind of paper and the flowing text.

The touch targets are 48 dp, each with a name for TalkBack. Six buttons in the bar must fit at 320 dp.

## 3. A new version shows itself (picture 2)

The owner and Ayman both looked for the update and did not find it: «انت مخبّي التحديث». Ayman closes the app, opens it, and expects to see it.

- Each time the app comes to the front, ask our server in the background (at most once an hour, never holding up the start). If there is a newer version for this phone's channel, show the sheet: old and new number, three lines of what is new, the size, «حدّث الآن», «لاحقًا».
- «حدّث الآن» brings it with a line of progress, checks it as today, and installs it at once: he asked for it, so do not wait for the night. If Android needs the permission, explain it in one sentence in the same sheet, open the page, and go on by itself when he comes back.
- «لاحقًا»: not again for this version until the next day. Until then a small card stands on top of اليوم: «نسخة جديدة جاهزة · حدّث».
- Never over the Mushaf, during the adhan, within ten minutes before a prayer, or when he came from a notification. Then only the card.
- After the update «ما الجديد» opens once.
- On mobile data with «على الواي فاي فقط»: say the size and let him decide in the sheet.
- The copy from Google Play does the same with Google's own update question, on each opening, not once per start.
- On the page «التحديث» write version numbers in ordinary digits (1.2.1): «١.١.٠» reads like dots.

## 4. The name and the logo (picture 1)

The owner gave this logo and the name: **WaZaker, everywhere.** This replaces the older name rule: change it in AGENTS.md, README and the docs too.

- The name under the icon, in the head of notifications, the settings of the phone, widgets, the setup, the guide, the licences, shared texts («من تطبيق WaZaker»), the image of a shared ayah, the pages of help for each phone brand (the phone's own lists show WaZaker, so the text must say the same), the dashboard's title and the privacy
  page, the Play texts. «وَذَكِّر» stays only as part of the logo.
- **What must not change**, or updates and data are lost: the package `com.wadhakkir`, the signing key, the names of channels, files, tables, preferences, addresses and server folders.
- `logo/` holds the logo drawn again as curves from the owner's picture: `logo_light` and `logo_dark` (the name in white for the night), the symbol, the launcher in front (`ic_launcher_foreground.xml`, on white), the one-coloured one for themed icons, the small one for notifications, the Play icon. Check at 24 dp that the small one is clear;
  if not, leave out the hills and keep the arch and the sun.
- The splash, the first page of the setup, «عن التطبيق» and the dashboard's sign-in show the logo. Remove the old icon and the old drawings.
- Colours of the app stay as approved: one accent. The colours of the logo do not enter the pages.
- Test: an update from 1.0.2, 1.1.0 and 1.2.0 keeps everything; the old icon is gone from the home screen; no visible «وذكر» or «Wadhakkir» left (search the whole app and all notifications).

## 5. The notifications

`research/notifications/PROMPT.md`, all tasks, with the decision that is now in it: links first, with a rest of 7 days.

## 6. The adhan and the sounds

The owner sent seven recordings (`sounds/`, with sources and licences) and a plan. Much of it exists. What is new:

| Choice, for each prayer | Today | To do |
|---|---|---|
| بدون صوت، اهتزاز | there | keep |
| نغمة هادئة | four | add `wood.ogg` as «نقرة»; compare `drop.ogg` with today's «قطرة» and keep the clearer one |
| الله أكبر مرتين | one | two voices: `takbir_malmo` (4 s) and `takbir_adam` (16 s), never cut at a fixed time |
| الله أكبر أربع مرات | – | cut from the same two recordings at a pause |
| أذان مختصر | – | the takbir and the two testimonies, cut at a pause |
| الأذان كاملًا | there | the new files without the silence at the start; Fajr only with the Fajr recording |
| صوت من هاتفي | there | keep |

- **For each prayer alone:** the sound, the voice, and the minutes before (today one number for all). Simple first: one choice for all prayers; «لكل صلاة وحدها» opens the five, and الشروق and الليل with quiet sounds only.
- Listen before choosing, from the same file; one sound at a time. A button to stop, also on the lock screen and with the volume keys.
- It stops for a call, is silent with الصامت and عدم الإزعاج as chosen, and never sounds together with a dhikr, a recitation or another reminder. It may rise slowly if chosen.
- **The start stays «بدون صوت».** The owner decided this on 28 December. The first opening offers «الله أكبر، الله أكبر» right below it, with a button to listen.
- **More muezzins:** only recordings with a clear free licence, brought once from our server when chosen, not inside the app. Two are here. Look for more, up to ten, and send the owner a list with the source and licence of each. Take none from a site without a licence.
- Same loudness for all (-20 LUFS), no click at start or end. Cuts are checked by the words, not by the clock. You cannot hear them: the owner listens to every file before the release. Give him one private page with all of them.
- Keep the credits (CC BY 3.0 for Malmö) in the app's licences, with the changes named.

## 7. A short video for each feature (picture 5)

In «كيف أستخدم التطبيق؟». Each 20 to 45 seconds, the real app on the test device, a clear mark where the finger presses, large Arabic captions, no voice, no music.

1. أول مرة: المدينة والإعداد
2. الصلاة والمواقيت
3. الأذان والأصوات
4. الإشعارات: الطويل والقصير، الشروق والليل
5. الأذكار: العدّ والتنقل
6. حصن المسلم: الأبواب والبحث
7. الأحاديث: حديث اليوم، النسخ والمشاركة
8. البحث، و«هل يصح هذا الحديث؟»
9. المصحف: الصفحات، الفهرس، الليل والنهار، ألوان التجويد
10. الاستماع: صفحة، آية، كلمة، والقارئ والتكرار
11. اضغط على الكلمة: المعنى، الإعراب، التصريف، الصورة
12. اضغط على رقم الآية: التفسير وسبب النزول والترجمة
13. الختمة والحفظ والعلامات
14. أسماء الله والنوايا
15. الصيام ورمضان
16. المنشورات والمشاركة
17. التحديث

- **The app stays light:** the videos lie on our server and play from there, under 3 MB each. What was played stays on the phone; «امسح الفيديوهات المحفوظة» removes them. The film that is inside the app today goes to the server too. Without internet each entry shows its steps in text, with one picture.
- A search on top. A small «؟» on each of these pages opens its own video.
- Record them by script, so that they can be made again after each change. A test fails if a page that a video shows is gone.

## 8. Ready for the release

Everything above done, all Actions green, nothing open that a user would see. Then, and only with the owner's yes at each step:

**A. His phone.** Signed 1.2.1 to «جرّبها على هاتفي أولًا». He and Ayman use it for a day or more. Their list of mistakes is done first.

**B. For everyone who has the app from us.** «أرسلها للجميع» is pressed by the owner, not by you. Before it: a backup of the server; the 80 hadiths step after his yes; the way back written down.

**C. Google Play.** You prepare, **the owner uploads**. Never upload, and never ask for his password.

- The `play` bundle, signed with the same key as now; without the installer permissions; the newest `targetSdk` Google asks for; the 16 KB check.
- The listing in Arabic and English with the name WaZaker, the new icon (512), the picture (1024 × 500) and new screenshots, all from 1.2.1.
- The privacy page and the answers on data safety, corrected for all that is new: our server, hdith.com for the search, the texts and voices of the Quran and their sources, the videos.
- The reason for each permission (exact alarms, notifications, location, foreground sound). The answers on content and age.
- A list for the owner: what to press in the Play Console, step by step, in simple Arabic, with a picture where it helps.

**Before A, check on Android 10, 11, 12, 14 and the newest:** a fresh start; updates from 1.0.2, 1.1.0 and 1.2.0; no internet; aeroplane mode at the time of a prayer; a restarted phone; another city and time zone; summer time; letters at 200 %; light and dark; TalkBack; a small phone and a tablet; a call during the adhan; three days
without opening the app: did every notification come? Size and speed beside 1.2.0.

**Still open from before:** the photo of the pause signs (the owner sends it), the terms of the Quranic Arabic Corpus (if they do not allow our use, the search by root goes), pictures of the night paper, the player and the colours, the update from 1.1.0.

Report after each task in Egyptian Arabic: what is done, what you tested, what is missing. Pictures go on a private page, with the link: the owner cannot open files on the VPS.
