# TASK 1.2.3 (versionCode 12)

Source request: the owner's message of 1 January 2027. No compiling on the VPS (the owner confirmed it again on that day): GitHub Actions compiles and tests.

## State

| No. | Part | State |
|---|---|---|
| 1 | The meaning of the word inside the app | IMPLEMENTED; the files were compared with 68,360 answers that the source had given word by word |
| 1b | The long books | The phone asks surahapp.com itself (the owner, 1 January 2027, evening); our server is the second way. Filling it from the files is ready and tried on a copy; NOT DEPLOYED |
| 2 | Widgets and lock screen | IMPLEMENTED |
| 3 | Crashes, and the report of a problem | IMPLEMENTED; the search for crashes runs in the workflow «Look» |
| 4 | «عبادتي» | IMPLEMENTED |
| 5 | Settings | IMPLEMENTED |
| 6 | Release and the folder for Google Play | TODO after green runs |

## Decisions

- The four books of words, `wordrasm`, the places, «المختصر» and «مقاصد السور» are packed by `tools/build_word_books.py`: each different text once, 2.07 MB.
  The originals lie in `/srv/quran-books/originals`, outside git, with their hashes in `downloads.tsv`.
- «مَا لِيَ» (27:20, 36:22) is one word of our text and two of the source: both texts stay, each under its own name. The old way asked with our numbers,
  so all the words after it in these two ayat had the text of their neighbour: 15 words.
- The files of the source hold only the names of the pictures, and its address for pictures answers «Word not found» today. The tab «صورة» therefore appears
  only if a picture really comes.
- «السراج» (QuranEnc) is no longer mixed into the meaning of a word. It stands on the tab «الآية» as «غريب القرآن».
- Fonts of an app cannot be loaded by a launcher (the context of a widget is restricted), so the widgets use the phone's own font.
- `meaning-word-oldv` is marked unpublished by its source, like `tawjih-qiraat`; the owner asked for the first and left out the second.

- The owner's answer to the question about the live server was that the app asks surahapp.com directly and the server collects in its own time. This replaces the
  older rule that no outside site learns what a person reads; the privacy page, the settings and the answers for Google Play name the site. The site allows 60
  questions a minute, so the box asks only for the book that is open and for the rare ones.

## Old place -> new place

| What | Before | Now |
|---|---|---|
| الصلاة، الأذكار، الأحاديث، الصيام | «عبادتي», and again in «الإعدادات والمزيد» | «عبادتي» |
| أذكاري الخاصة (ولعبة الذكر) | «الإعدادات والمزيد» | «عبادتي» |
| التقويم الهجري | «الإعدادات والمزيد» | «عبادتي»; the date on «اليوم» leads there too |
| زادي اليوم | «الإعدادات والمزيد» | «عبادتي»; the short card on «اليوم» stays |
| صلوات اليوم | only inside «زادي اليوم» | also on «عبادتي», the same marks |
| مكتبة العبادة | «عبادتي» | «عبادتي», under the cards |
| القرآن | its tab, and «الإعدادات والمزيد» | its tab |
| ورد القرآن | «الإعدادات والمزيد» | the tab القرآن, «الورد» |
| الختمة، الحفظ، علاماتي، الاستماع | the tab القرآن | the same |
| الأذان والإشعارات، على شاشة هاتفك، كيف أستخدم التطبيق | twice: «الإعدادات والمزيد» and «الإعدادات» | «الإعدادات», once |
| السراج في غريب القرآن | the box of a word | the box of the ayah, «غريب القرآن» |
| «الإعدادات والمزيد» | the wheel | gone: the wheel opens «الإعدادات» |

## Found on the way

- Paths that closed the app: a round of the widgets with any error but three; the receivers of the Adhan, the fasting, the wird, the exact alarms, the start of
  the phone and the change of the clock; the service of the Adhan; leaving the app while a recitation was loading; a settings file that was damaged, which
  closed the app at every start; a share of a text that is too long.
- The privacy policy did not name everyayah.com and mp3quran.net, where the recitations come from.
- The feature graphic for the store had the old logo and name.

## Work log
