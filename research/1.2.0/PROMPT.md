# WaZaker (Jerop0/WAZ) 1.2.0: the Quran

You are Claude on the owner's VPS. Talk to Mostafa in Egyptian Arabic; code and commits stay in English. Do all of it in one go. Do
not stop at a plan and do not ask between tasks. Finish 1.1.0 first, with its task 18 (the app updates
itself). If 1.1.0 is not released yet, task 1 below still goes into it.

What the owner wants: everything the «سورة» app does with the Quran, in our own calm look, without a bigger app. The Mushaf page is
**our own: خط «حفص», the text, and two PNGs** (page frame and surah title). No page pictures, no printed-page files and no library
that draws pages. A tap on any word, ayah, page or surah opens everything about it, with many voices down to the single word.

## Files

Everything is in `wazaker-1.2.0.zip`; the same files are on GitHub under `research/1.2.0`:

    git fetch origin refs/heads/claude/fervent-darwin-q36etn
    git checkout FETCH_HEAD -- research/1.2.0

`design/screens` are the pictures, `design/source` their exact sizes, colours and texts. Do not commit `research` to main.

## Rules

- No compiling and no Gradle on the VPS. Push to `refs/heads/main` in ONE commit (an old tag is also named `main`: never use it).
  GitHub Actions builds and tests. Fix until all is green.
- Never reset, clean, stash or force-push. Owner's identity on commits, no AI author or trailer. Never print or commit a secret.
- Never write, shorten or change an ayah, a tafsir, a hadith or a scholar's words. Show each text whole, exactly as its source sends it,
  with the name of its book under it. A source that does not answer shows «تعذّر التحميل، حاول مرة أخرى», never another text in its place.
- Database changes only add. Keep the reader's last place, bookmarks, daily plan and notes. No destructive migration.
- **The whole Mushaf is inside the app and works offline from the first second. Sound, tafsir and the rest are live.** No page is ever downloaded.
- The app must stay light: this version adds about 1.5 MB, 3 MB at most. No sound of the Quran inside it. Report the size before and after.
- Create progress/TASK-1.2.0.md with this table and update it after every task.

| No. | Task | Status |
|---|---|---|
| 1 | خط «حفص» for every ayah | TODO |
| 2 | The Mushaf page from font, text and PNGs | TODO |
| 3 | The page screen, two pages when the phone is turned | TODO |
| 4 | Small box, then the full box | TODO |
| 5 | Texts: server, sources, cache | TODO |
| 6 | Voices: word, ayah, page, surah | TODO |
| 7 | Memorising and self-test | TODO |
| 8 | Tajweed colours | TODO |
| 9 | Index and search | TODO |
| 10 | Marks: bookmarks, colours, notes | TODO |
| 11 | الختمة and إنجازي | TODO |
| 12 | Sharing | TODO |
| 13 | Pause signs and المراجع | TODO |
| 14 | Dashboard, privacy page, licences | TODO |
| 15 | Tests, pictures, release (last, after 16) | TODO |
| 16 | Five tabs, the القرآن tab and the new home | TODO |

## 1. خط «حفص» for every ayah

(1.1.0 already has this font and text: check the points below and go on.) The owner chose the King Fahd Complex's font on 28 December. It replaces `madina_quran.ttf` everywhere an ayah is drawn as text: cards,
notification window, names, fasting, search results, shared pictures, and the ayah inside the boxes. Headings, buttons, hadith and
tafsir keep `wazaker_naskh.ttf`.

- `fonts/Hafs_20.ttf` goes in unmodified (its licence allows use and distribution, not changes). Remove `madina_quran.ttf`.
- This font needs its own text: `quran/quran_hafs20.json` (surah -> list of ayat). Never draw the old Tanzil text with it: tanween would
  vanish. I compared both: 6,236 ayat, the same letters in all but 12:39 and 12:41, where the Complex writes «يَٰصَٰحِبَيِ» and our file has one
  letter more. So the new file is also the correct one there.
- Draw by reference (surah, ayah, words from-to), not by copying strings. For a part of an ayah stored in old content, find its words in the
  old text and draw the same words from the new one. If a part cannot be found, keep it in `wazaker_naskh.ttf` through
  `quran/display_rules.py` (new version: it also seats the hamza and the small ya as the Mushaf does) and list it in the report.
- The ayah number is a no-break space and the Arabic digits after the text; the font draws the ring itself. In gold, everywhere.
- The basmala is not inside ayah 1 in the new file, except al-Fatiha. The old file has it in front of ayah 1.

Word numbers everywhere (lines, times, roots, tajweed): the words of `quran_hafs20.json` split at spaces; the lone sign ۞ is not counted and stays in front of
the next word. Only six ayat split differently from the old text: 2:181, 8:6, 13:37 (one word more now), 15:7, 27:20, 36:22 (one less).

## 2. The Mushaf page from font, text and PNGs

`quran/mushaf_lines.json` says, for each of the 604 pages, where every line starts: `["s",surah]` a title, `["b"]` the basmala, `["t",surah,ayah,word,width]` a
line of text. It is the 1441 Madinah print, the same as «سورة» and as our page index: I compared all 604 first ayat, and page 350 line by line with the
owner's phone. Every page has 15 rows, pages 1 and 2 have 8.

- Draw each word by itself with `Hafs_20.ttf`, so that a touch knows its word. Rows share the free height equally (never under 40 dp).
- Size: the rule is in `quran/check_lines.py` (`page_size`, `row`); write the same in Kotlin. One letter size for the page, a little more or less for a row, always
  more air between words than the font's own space, the rest equally between the words, and a very short row is centred. I tried it on all 8,820 rows: none is cut and no two words touch. Never add a
  kashida, never break a row differently.
- Pages 1 and 2: rows centred inside `page_frame`, title on top (picture 1).
- **Picture 3 is the look the owner approved. Numbers, titles and spacing must look like it on every page.**
- Ayah numbers: the ring that is inside خط «حفص» itself (a space, then the Arabic digits), in gold: `ring` in `design/colors_quran.json`. No other ring and no picture.
- Surah titles: with full tashkeel, from `quran/surah_titles.json`, in `wazaker_naskh.ttf`, over `ornaments/surah_header`.
- `ornaments/`: `surah_header` and `page_frame` (WebP copies). They are real ornaments of the King Fahd Complex. Never use the pictures of the «سورة» website: they
  carry that app's own name.
- Bigger text for weak eyes: in «الخط» a second way of showing, «نص متصل», the same page's text flowing at any size, with scrolling.
- A page opens in under 100 ms; prepare the next and the one before in the background. TalkBack reads ayah by ayah.
- The old text reader goes away when this one passes its tests.

## 3. The page screen (pictures 1, 2, 3 and 7)

- One full page. A thin line on top: surah number and name; page number; juz, hizb and the page inside the juz. Touching an empty place hides or shows
  the bars. Turn pages like a book, right to left.
- A tablet or an open fold: two pages side by side, the odd page on the right. A turned phone: the same, and both scroll down together.
- Paper: كريمي (first choice), أبيض, ليلي. Colours in `design/colors_quran.json`. At night the header picture is drawn a little darker (82 %).
- While a page is open the five main tabs are hidden and one bar of reading buttons takes their place: استمع، فاصل، الفهرس، الخط، المزيد. On top: back to القرآن,
  the place, search. Never two bars at the bottom; while a voice plays, the player (picture 7) takes the place of this bar. The screen stays on while reading. The last place is saved by itself.

## 4. The boxes (pictures 4, 5 and 6)

- Touch a word: its ayah gets a soft colour, the word a stronger one, and a small box opens: «المعنى» (the list changes it to الإعراب، التصريف، القراءات),
  the text, its book, then استمع، فاصل، تلوين، تعليق، المزيد. Touch the ayah number: the full box on «الآية».
- «المزيد» opens the full box with four tabs. A tab or line without content for this place is not shown.

| Tab | What it shows |
|---|---|
| السورة | names, مكية or مدنية, count of ayat |
| الصفحة | فوائد الصفحة, surahs on it, listen to the page |
| الآية | المختصر، الميسر، السعدي، ابن كثير، سبب النزول، التجويد، إعراب الآية، الترجمة |
| الكلمة | المعنى، الإعراب، التصريف، القراءات، صورة، مكانها على الخريطة، مرات تكرارها، الترجمة |

- Under them: close, share, copy, previous, next, full screen; then استمع، كرّر، فاصل، تلوين، تعليق. The box remembers the last tab.
- مرات تكرارها: from `quran/roots.json.gz` (root -> places): «وردت مادة (نظر) في ١٢٩ كلمة», then the list; each place opens its page. Count the same
  written word from our own text too.

## 5. Texts

All go through our server: `GET /api/v1/quran-text/{work}/{surah}[/{ayah}[/{word}]]` and `/page/{n}`. The server asks the source once, stores the
answer with its date, book and version, and gives it to every phone. So the phone tells no outside site what a person reads, and a slow
source (I measured 1 to 5 seconds) is slow only once. Ask gently: one request at a time to each source. The app keeps what was opened and
fetches the page's ayat when the page opens.

| Shown | Source |
|---|---|
| المختصر | «سورة» `aya/tafsir-mokhtasar` (I read all: 6,236 ayat, none empty) |
| السعدي، ابن كثير | `aya/tafsir-saadi`, `aya/tafsir-katheer` |
| الميسر | QuranEnc `arabic_moyassar` |
| سبب النزول | `aya/ayat-nozool` (صحيح أسباب النزول; only some ayat, 404 for the rest) |
| التجويد، إعراب الآية | `aya/tajweed-aya`, `aya/eerab-word-aya` |
| فوائد الصفحة | `page/fawaed-page` |
| أسماء السورة، مكية ومدنية، العدد | `sura/asmaa-sowar`; `sura/nozool-sowar` to surah 17 and `sura/makiyu_madaniu_Falih` from 18; `sura/adad_ayat-sowar` |
| المعنى | QuranEnc `arabic_seraj`: lines «word: meaning»; match the touched word, else show the ayah's lines, else open الإعراب |
| الإعراب، التصريف، القراءات | `word/eerab-word`, `word/word-tasreef`, `word/word-qeraat` |
| صورة، مكان | `word/word-pic` (404 when none), `word/amaaken-words` (empty when none) |
| الترجمة | QuranEnc, 79 translations in 59 languages; the reader picks |

- «سورة»: `https://dev.surahapp.com/api/v1/...`, no key; description in `quran/surah_api_openapi.json`, books and editions in `quran/surah_works.json`. A range is
  one call: `/aya/tafsir-mokhtasar/67/1/30`. The base address is a server setting. `meaning-word`, `wordrasm`, `tawjih-qiraat` and
  `maqased-sowar` gave 404 for every place I tried: check them again and add them if they open one day. Use only works that `/projects` lists.
- Every word answer carries its word. Compare it with our word (letters only). No match: show nothing, do not guess the neighbour.
- Signs inside their texts: `{...}` ayah, `_..._` explained word, `*...*` heading, `¬...¥` footnote. Style them; delete nothing.
- QuranEnc: `https://quranenc.com/api/v1/translation/sura/{key}/{n}`. Its terms: no change, name publisher and QuranEnc, show the version, stay up to date.
  Check versions weekly.
- `sura/fadael-sowar` (فضائل السور) stays out: it also lists weak narrations, and the owner allows only Bukhari and Muslim.

## 6. Voices (pictures 7 and 8)

- `voices/voices.json`: 11 recitations from everyayah.com with the time of every word. First choice: محمود خليل الحصري. Ship only his times
  (280 KB); the others come from our server when chosen.
- Play a word (cut from the ayah by its times), an ayah, from-to, a page, a surah, or from here on. «ببطء، للتعلّم» plays the word from
  الحصري، المصحف المعلّم. While reciting, the word and ayah light up and the page turns by itself.
- An ayah missing from the times file, or a last time later than the audio's length: light the whole ayah and offer no word sound. Some
  files were replaced after the times were measured.
- «كل القراء»: https://www.mp3quran.net/api/v3/ayat_timing/reads (291, the time of each ayah). Offer only «حفص عن عاصم» with 114 surahs.
- الحصري المعلّم and any second recitation show their style: مرتل، مجوّد، معلّم.
- كرّر: from-to, times per ayah, times for the whole, a pause of the ayah's length. Speed ×0.75, ×1, ×1.25. توقف بعد: ayah, page, surah, 15, 30, 60 minutes.
- Media3 session: keeps playing with the screen off, buttons on the lock screen, stops for calls and for the Adhan, and does not start again by
  itself after the Adhan. Sound is always live: play it from the internet and keep at most 50 MB of
  what was just heard, cleared by itself. Nothing is saved for offline unless the person presses «احفظ السورة», which shows its size first; delete in one touch.

## 7. Memorising and self-test

- «للحفظ»: hide the page's words, touch to show the next word or ayah, hide again (draw them transparent, keep their place).
- «اختبر حفظك»: from a surah, juz or pages the person picks: complete the ayah, what comes next, which surah. Questions come only from our own text and the
  answer is checked against it. Show the result calmly and mark the ayat to repeat. No listening to the person and no judging of recitation.

## 8. Tajweed colours (picture 11)

Off at first. `quran/tajweed.json.gz`: for each ayah, which characters of which word take which class. It is Dar al-Ma'rifa's scheme (CC BY 4.0) and I
matched it to our text. Use colour-only spans, so the letters stay joined: compare a page with and without colours, only the colour may differ. If a phone's Android
breaks a letter, colour the whole word's part up to the next joint or leave it black. Lighter colours at night. The legend under the page; touching a coloured letter says its rule.

## 9. Index and search (picture 9)

- The index is the القرآن tab itself (task 16): السور، الأجزاء with أحزاب and أرباع، الصفحات, each surah with a listen button. فواصلي، تعليقاتي and coloured words
  are together in «علاماتي».
- One field finds: a word with or without tashkeel, a surah, «٢:٢٥٥», a page, a root, Arabic written in English letters («alhamd»), and English
  words through the English translation. A microphone uses the phone's own voice typing (RecognizerIntent), so no new permission.
- Results: the ayah in Hafs with the word coloured, and the count. All of it offline except English.

## 10. Marks

Many bookmarks with names and colours; colouring a word or ayah in four soft colours; notes on a word, ayah, page or surah, listed by surah and
shareable. All stay on the phone. Add «احفظ نسخة» and «استرجع نسخة» (one file the person keeps). No account.

## 11. الختمة and إنجازي

- Join it with today's daily plan; do not make a second one. Plans: ٣٠ جزءًا; ختمة السلف in seven days «فمي بشوق» (starts at الفاتحة، المائدة، يونس،
  الإسراء، الشعراء، الصافات، ق); any number of days; free reading that also counts. One to five sittings a day.
- When the day's part ends, the reader says so quietly, offers «أكمل» or «يكفي اليوم», and keeps the place. A missed day only moves the plan: no blame words.
- إنجازي: pages read, ختمات, memorised pages. One reminder a day at most, off until chosen, inside the 1.1.0 notification rules.

## 12. Sharing

Ayah as a picture (paper or night, the green frame, surah and number, a small «وَذَكِّر»), as text with tashkeel, or without. Tafsir always with its book's name.

## 13. Pause signs and المراجع (picture 10)

- The new text has six signs: م، قلى، ج، صلى، ∴، س. It has no «لا», which our old text had. Touching one shows its meaning. The meanings in the
  picture are mine: compare them with «علامات الوقف» at the end of the Complex's printed Mushaf, use its words, and write the page number in the report.
- المراجع: every book with author, publisher and edition from `surah_works.json`; the text, font and ornaments (مجمع الملك فهد), quran-ws (line places and ornaments),
  QuranEnc with version, everyayah.com, mp3quran.net, quran-align (Colin Fair, CC BY 4.0), Quranic Arabic Corpus (corpus.quran.com; read its terms first and
  follow them), the tajweed scheme. A line: «هذا التطبيق مستقل ولا يمثل مجمع الملك فهد ولا مركز تفسير».

## 14. Dashboard and pages

- Dashboard «القرآن», in simple words: turn a book, voice or language on and off, see which source is not answering, empty one book's
  saved texts, change a source address.
- Privacy page and Play data form: recitations come from everyayah.com and mp3quran.net, which see the phone's internet address and the file
  asked for. Tafsir comes from our server. The Mushaf is inside the app. Notes and marks stay on the phone.
- The names in the Quran section (tabs and buttons) also in English for people who read translations. Urdu and Bengali only after a native reader checks them.

## 15. Tests, pictures, release

- Unit tests: the six ayat above; all 6,236 ayat in the new text; 604 pages, 8,820 rows, every word of the Quran drawn once and in order; every root place exists; time files fit their word counts; plans;
  search; the server's cache and its matching of words.
- On the test device: page 350 has 13 lines of text, the first ends «تَذَكَّرُونَ ١» and the last starts «ٱلصَّٰدِقِينَ ٩». Walk all 604 pages at three screen
  widths and fail if one word is cut or two words touch. Look at pages 1, 2, 69, 110, 187, 350, 507 and 604; night; a tablet; no internet; a source that is down.
- Attach screenshots of the 13 screens to the run, so the owner can compare them with `design/screens`.
- Version 1.2.0, the next versionCode. Signed build through the existing workflow. Never upload to Google Play.
- This is the first version that reaches phones by itself, through the updater of 1.1.0 (task 18 of its prompt; build it now if 1.1.0 went out without it).
  Publish it to the channel «جرّبها على هاتفي أولًا» only. Tell the owner it is on his phone and what to try. He presses «أرسلها للجميع» in the dashboard
  himself when he is happy. The update from 1.1.0 keeps his last page, bookmarks, wird, city and settings: test it.
- Report in Egyptian Arabic, short: what is done, what is not, app size before and after, the screenshots, and what needs a real phone: sound with the
  screen off, a call during recitation, the Adhan during recitation, turning pages on an old phone.

## 16. Five tabs, the القرآن tab and the new home (pictures 9, 12 and 13)

The owner approved these pictures on 28 December.

**The main bar.** اليوم، القرآن، عبادتي، المنشورات، رمضان. Add `QURAN` second in `TopDestination`; five is the most Android advises, so nothing more goes there. The
chosen tab has a soft pill behind its icon. Old links into the reader and the wird keep working. القرآن leaves عبادتي only as a list row, not its place in the wird.

**The القرآن tab.** Title, search, reading settings. The card «تابع القراءة» with a ring for today's wird and one button «اقرأ». Four buttons: الختمة، الاستماع، الحفظ، علاماتي.
Then the index. Someone who never read sees «ابدأ من الفاتحة». The tab uses the paper colours; at night the night ones.

**The home**, from top to bottom:

1. *The prayer panel.* Keep `NextPrayer`, `LineOfTheDay` and `DayPath` of 1.1.0: the owner prefers the straight line, each dot above its prayer. New: a coloured panel
   behind them with round lower corners; after Maghrib until Fajr a moon in place of the sun and the night colour (`home` in `colors_quran.json`); the city beside ☰.
   The date still opens the Hijri calendar, ☰ still opens «المزيد», the panel the prayer times. Without a city: today's «أين تصلي؟».
2. *The hint about blocked notifications*, only when there is one, as today.
3. *One card with what fits the hour*, with `ornament_strip` repeated along its top (18 dp high): the wird part of this hour if it is not finished («وقتها الآن: أذكار المساء»,
   «ابدأ» or «أكمل»), else «تابع القراءة». The minutes («نحو ٧ دقائق») only if you measure them from the text's length; otherwise leave them out. Never two cards.
4. *«يومك»*: the four real parts of `WirdPart` as circles that fill: أذكار الصباح، ورد القرآن، أذكار المساء، أذكار النوم. The adhkar fill from their counters, the Quran from today's
   pages. A finished one is full with «تمّت». A touch opens it. It replaces the line «وردك اليوم». No streaks, no blame, no red.
5. *نيتك اليوم*, the fasting card on its days, then آية اليوم / حديث اليوم, as today.

In Ramadan the rest of 1.1.0's Ramadan home rules stay. Only drawing, no pictures, except the strip (a few KB). With very large letters the circles go two by two.
TalkBack reads each circle as one sentence: «ورد القرآن، صفحتان من أربع».

Tests: the card's choice at each hour with each part done or not; all four done; no city; the last minute before midnight; five tabs at a 320 dp width and 200 % letters with no name cut;
the back button from a page to القرآن, then to اليوم.

## Where each «سورة» feature went

| Their feature | Task |
|---|---|
| Touch any word: meaning, picture, place, صرف، إعراب، how often | 4, 5 |
| Full page with surah, page, juz, hizb | 2, 3 |
| Index and all kinds of search, voice too | 9 |
| Tafsirs, سبب النزول, page benefits, surah knowledge | 5 |
| Reciters, repeat | 6 |
| Memorising test | 7 |
| Tajweed colours, night | 3, 8 |
| Bookmarks with names, word colours, notes | 10 |
| ختمة plans, reminder, إنجازي | 11 |
| Share as picture or text | 12 |

Not in this version, because no open source exists: a written meaning for every single word (we have the uncommon words), مركز تفسير's own thirty-day division,
and التفسير الموضوعي. Accounts and a website are left out on purpose.
