# TASK 1.1.0: the full update

Source request: the owner's prompt of 2026-12-28 (`research/1.1.0/PROMPT.md`, not committed; task 18 was added the same evening). The files it names were unpacked outside the repository.

| No. | Task | Status |
|---|---|---|
| 1 | Madina font everywhere, no bold | WRITTEN, waits for CI |
| 2 | New look and colours, dark and light | DONE (CI green on f9c54c7) |
| 3 | New logo; remove the old one | DONE (CI green on f9c54c7) |
| 4 | Calm sounds, «بدون صوت» first, a sound from the phone | DONE (CI green on f9c54c7) |
| 5 | Fewer notifications | DONE (CI green on f9c54c7) |
| 6 | «الأذان والإشعارات» settings | DONE (CI green on f9c54c7) |
| 7 | First opening in four steps | DONE (CI green on f9c54c7) |
| 8 | Hadith: remove the old, add the 80 | DONE (CI green on f9c54c7) |
| 9 | Hadith search and «هل يصح؟» | DONE (CI green on f9c54c7) |
| 10 | «أنواع الحديث» | DONE (CI green on f9c54c7) |
| 11 | Review every hadith in the app | DONE (CI green on f9c54c7) |
| 12 | New أذكار screens | DONE (CI green on f9c54c7) |
| 13 | New رمضان screens | DONE (CI green on f9c54c7) |
| 14 | Remove focus mode | DONE (CI green on f9c54c7) |
| 15 | Remove the videos; «كيف أستخدم التطبيق؟» | DONE (CI green on f9c54c7) |
| 16 | Speed | DONE (CI green on f9c54c7) |
| 17 | Tests, Actions green, dashboard, signed build, report (last, after 18) | IN PROGRESS |
| 18 | The app updates itself; no more installing by hand | DONE (round on the test device) |
| 19 | Ayah numbers | DONE, compared with the pictures on Android 14 and 10 |
| 20 | The new look in the shared parts | DONE, compared with the pictures on Android 14 and 10 |
| 21 | Five tabs and the القرآن tab | DONE, compared with the pictures on Android 14 and 10 |
| 22 | Nothing may be missing | DONE, compared with the pictures on Android 14 and 10 |
| 23 | The explaining video | DONE: 80 seconds, 2.8 MB, recorded on the test device |
| 24 | Tests, pictures, a new signed build (versionCode 7) | IN PROGRESS |

## Decisions

- **Font.** The owner's 1.2.0 prompt of 2026-12-28 replaces the Madina font of ayat by the King Fahd Complex's Hafs font and text, still inside
  1.1.0. Every quoted ayah is found in the new text and drawn from it; only «الم» as the name of a sura (dhikr 110) stays in the text font.
- **Who updates** gets the calm start (`CalmDefaults`); what the user had switched off stays off.
- **Adhan before the prayer** is offered as asked, with a line that it is heard before the time.
- **Five Tirmidhi hadiths.** 747 -> Muslim 2565 (and 1162 for Monday), 761 -> Muslim 1162, 3426 -> al-Bukhari 6384. 3388 (dhikr 86) and 212
  (dhikr 26) have no counterpart on the same words in the two Sahihs: their virtue line is off.
- **By hand, 7 + 11 references:** all stand at their numbers on hdith.com. 6311 has «أسلمت نفسي» in the site's print and «وجهي» in ours.
- The quote of Muslim 489 began inside the chain of narrators; it now begins at «كنت أبيت». Four damaged letters in al-Bukhari 834 repaired.

## Work log

- 2026-12-28: tasks 1 to 16 and 18 written, with their tests. Nothing was compiled on the VPS; the first build is the one of GitHub Actions.
- **Guide pictures.** The seven pictures are the pages of the app itself, drawn small (`GuideScreen.SmallPage`), so they never show an old version
  and add nothing to the size.
- **Updater.** `src/direct` holds all of it; `src/play` holds Google's flexible update. `CheckPlayManifest` stops a play build that has one of the two
  install permissions. Android's reference (read 2026-12-28): no tap is needed when the installer updates itself, declares
  `UPDATE_PACKAGES_WITHOUT_USER_ACTION`, was granted the install permission, and the new version targets a recent Android (ours targets 36).
- «ابحث عن تحديث» installs when the person leaves the app, still away from the prayers. Without that button it waits for the night.
- The older Quran text (Tanzil) stays only in `backend/data` for the checks; the app has one text.
- Quran check: in all 6,236 ayat the consonants of the new and the older text are the same.
- 2026-12-29: the owner rejected the thin lines of code 6; tasks 19 to 24 follow `research/1.1.0/look/LOOK.md`. All 240 quotations of the library that have a reference
  stand at that reference; the ring takes its number from it (test).

## Task 22: compared with 1.0.2 (2632c97)

| Screen | Section, button, label or setting | Now |
|---|---|---|
| اليوم | Next prayer, the five times | kept, in one card with the line of the day |
| اليوم | A mark for each prayer | moved to الصلاة and حاسب نفسك |
| اليوم | المواقيت والتنبيهات | kept: a tap on the prayer card |
| اليوم | Hijri date, countdown to Ramadan | kept: the date beside ☰, the countdown and the Gregorian date at the end of the page |
| اليوم | الإعدادات | moved to ☰, first row |
| اليوم | نية اليوم, its post, «تذكير تحريري…» | the note brought back |
| اليوم | وردي: Quran target, adhkar progress | kept as ورد اليوم; the counters are in القرآن ← وردي |
| اليوم | أذكاري الخاصة | moved to المزيد |
| اليوم | آية اليوم: read in its place, copy, share, bookmark | brought back; the saved ones are now listed in علاماتي |
| اليوم | حديث اليوم: whole hadith, grade, copy, share | brought back, with a bookmark |
| القرآن | تابع القراءة, السور, الأجزاء, الصفحات, bookmarks | kept, in a tab of its own; search and the size of the letters are new |
| القرآن | Reader: ayah menu, page numbers, sources | kept |
| رمضان | Countdown, plan, suggestions, notes, region, lessons, posts | kept |
| الأذان والإشعارات | Everything on the page | kept, in cards |
| الإعدادات | All rows | kept, in three cards |
| الأذكار | «متى تقرؤها؟», counts, the note about the edition, the error page | brought back |
| الأذكار | Search in the chapters; المسجد; المفضلة | moved to the search icon and «كل الأبواب»; to «أبواب أخرى»; a tile |
| قراءة الذكر | Repeat note, «لم يتم التحقق من الدرجة», «تصفير هذا الذكر», previous and next chapter, the source of a meaning | brought back |
| قراءة الذكر | Copy, favourite, restart | kept, in «خيارات» |
| الأحاديث | Search in the app's own hadiths without the internet | brought back, while typing |
| الأحاديث | The list of all hadiths; the explanation | moved to one hadith on a page with chips; a row that opens |
| الصيام | Titles, lessons, all cards | brought back / kept; the lessons have pages of their own |
| الصلاة | Country beside the city | brought back |
| الصلاة | Times, marks, the chooser of the city | kept; the chooser is behind the row «المدينة» |
| ورد القرآن، التقويم، أحكام الصلاة، أذكاري الخاصة | Everything | kept |
| حاسب نفسك | غايتنا كلنا، تذكير اليوم, the marks of prayers and adhkar | moved here from اليوم |
| عبادتي | Cards, icons, a line about each, the ten groups of the library | brought back, with counts |
| عبادتي | القرآن; الإعدادات | moved to the القرآن tab and المزيد; to ☰, first row |
| Library groups | Search, slides, section titles, full posts, sources, copy and share, related | kept, with a bookmark |
| أسماء الله | The whole text of each name | moved to a page for each name; «شرائح» still shows it |
| المنشورات | Kinds, «مسح الفلاتر» with the number of results, playing a video in the list, attachments | brought back |
| المنشورات | Search, المفضلة, the counts | kept: two icons in the top line, and the counts beside the results |
| Post | Kind, attribution, related posts, copy and share | brought back / kept; the star is now the bookmark under the text |
| Notification window | Everything | kept |
| أهدافي، وقتي، المهام، يوم محمي، أوقات الفراغ | Everything | kept |
| مصادر التعلم | «بدء جلسة» | gone with the focus mode |
