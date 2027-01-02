# TASK 1.2.3 (versionCode 12)

Source request: the owner's message of 1 January 2027. No compiling on the VPS (the owner confirmed it again on that day): GitHub Actions compiles and tests.

## State

| No. | Part | State |
|---|---|---|
| 1 | The meaning of the word inside the app | IMPLEMENTED; the files were compared with 68,360 answers that the source had given word by word |
| 1b | The long books | The phone asks surahapp.com itself (the owner, 1 January 2027, evening); our server is the second way. Filling it from the files is ready and tried on a copy; NOT DEPLOYED |
| 2 | Widgets and lock screen | CI VERIFIED on Android 10, 11, 12, 14 and 16; not seen on a real phone |
| 3 | Crashes, and the report of a problem | CI VERIFIED: 0 crashes, 0 ANR |
| 4 | «عبادتي» | CI VERIFIED |
| 5 | Settings | CI VERIFIED |
| 6 | Release and the folder for Google Play | Sent to everyone on 2 January 2027 from `bd455d1`; the folder is `/WAZ/google-play-1.2.3`, outside git |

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

- `c052f97`, `995349a`: the whole of 1.2.3, and a smart cast that stopped the build. Release run 53199140347: green. Look 53199137567: 0 crashes and 0 ANR in all
  pages (Android 10 and 14), 500 rounds of the widgets, midnight, a restart, and 30 minutes of random touches (Android 14).
- `17ec6d8`: a word of a widget could be broken, and Android 16 cut the last line of a long notification. CI found both.
- `50183c7`: the reason on Android 16 was its own, wider font, and not larger letters. Two dp of a widget stay free for what the phone rounds. Release run
  53205710583: green, with the updates from 1.0.2, 1.1.0, 1.2.0, 1.2.1 and 1.2.2.
- `aa2f6d3`: seen in the pictures and by no test: when the letters of the phone are made larger, the home screen draws the old widget again with them before the app
  measures anew, and a dhikr lost its last words. The letters of the widgets are now fixed at the size that was measured, and a test draws every widget with letters
  of 1.3 and 2.0. The sentence of the lock screen was cut on Android 12, whose notifications have their own font too.
- `1fdc856`, `bd455d1`: that sentence was one pixel too wide, because Android writes the letters of a notification in whole pixels (39 and not 38.5). It is measured so now, and
  6 % of the row stays free. The tests that Gradle runs get 192 MB for the app when an emulator starts with 16.
- `bd455d1` is the version that people have. Android CI 53211004600, Look 53211003273 and Android Release 53211005896: green. The updates from 1.0.2, 1.1.0, 1.2.0, 1.2.1 and
  1.2.2 keep the data. Random touches: 41,400 in 30 minutes, 0 crashes, 0 ANR.
- Published at 23:17 UTC, when the owner asked not to wait for the last two jobs. One of them, «The app updates itself», was red a minute later: the emulator showed «Pixel Launcher isn't
  responding» over the first page. It was run again and is green; the touches were green at the first run.
- «Live update» 53215103385: signed 1.1.0, 1.2.0 and 1.2.2 asked the real server, installed 1.2.3 and kept the city. 1.0.2 has no updater: 1.2.3 is installed over it by hand.
- Two runs of the touches on earlier commits ended because the emulator stopped answering, after 29,700 and 39,600 touches without a crash.

## Open

- The live server was not touched: filling the long books from the files is ready and tried on a copy. The privacy page that is live still has the old name and does not name surahapp.com,
  everyayah.com and mp3quran.net; the new text is in the repository. Both wait for the owner's yes.
- Nothing was seen on a real phone. «معاني الكلمات، الإصدار الأول» is marked unpublished by its source: a written permission is advised.
