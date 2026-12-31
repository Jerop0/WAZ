# After the test on real phones (31 December)

From the owner and Ayman. All of this goes into 1.2.1. Pictures: `screens/6` to `11`. Do job 1 first. Add these rows to `progress/TASK-APK.md`.

## 1. The texts of the Quran: why «المعنى بس شغال والباقي وقع»

**The likely cause, measured on 31 December.** The server behind the public API says `x-ratelimit-limit: 60`: sixty requests a minute. After about 60 quick requests every book answered me **500** («Failed to fetch…»); a little later they answered again. Our server asks live for each phone, so a few people can close the door. Confirm it in our own log. A 500 means «too fast», not «no such text».

**The answer: phones read only what our server has already kept.**

1. Collect ahead of time, at most **30 requests a minute** in all, one after the other. After a 500 or 429 wait 70 seconds and ask the **same** thing again; never keep it as «nothing here». Only a 404 or an empty text means nothing. It can be stopped and goes on. `bring-quran-words.php` with a pause of 1 second stands exactly at the limit: change it.
2. Order: meaning, إعراب, تصريف, قراءات; then the tafsirs; then the rest. Words need one request for each ayah and book (about 31,000 with الأماكن: near 17 hours). Books of ayat take a range, `/aya/{slug}/{sura}/{from}/{to}`: 286 ayat came at once. A wide range seems to use up the limit faster, so begin with 20.
3. Build and test it on the copy. **Deploying it and writing to the live database need the owner's own yes, asked and answered in your session.** This file does not give it. Tell him what would be written, where, and that a checked backup exists. The disk is 92 % full: check the room first.
4. While it runs, what a phone asks for comes before the collector's next request.
5. Then give each surah as one small packed file for each kind of text. The app brings the open surah and the next one, and keeps them, so a touch answers at once, also without internet.
6. Report how many texts of each book are kept, of how many.

**The books** (tested slowly in the public API):

| For | Works |
|---|---|
| a word | `meaning-word-oldv`, `eerab-word`, `word-tasreef`, `word-qeraat`; `amaaken-words` for some words |
| an ayah | `tafsir-mokhtasar`, `tafsir-saadi`, `tafsir-katheer`, **`tafsir-tabary`**, **`tafsir-baghawy`**, **`eerab-aya`**, `eerab-word-aya`, `tajweed-aya`, `ayat-nozool` for some |
| a page | `fawaed-page` |
| a surah | `asmaa-sowar`, **`fadael-sowar`**, `adad_ayat-sowar`, **`adad_ayat-sowar_fn`**, `nozool-sowar` and `makiyu_madaniu_Falih` |
| 404 where I asked | `word-pic`, `maqased-sowar`, `w-moyassar`, `meaning-word`, `tawjih-qiraat`, `wordrasm`, `tafsir-tabary-old`, `fwaed_qassim`, `taamolatvideo` |

The bold ones are new for us. The owner wants all of it in the box «المزيد», under السورة، الصفحة، الآية، الكلمة, with nothing to choose or switch on. A text that does not exist for a place is not shown.

**The meaning of the word, not of the ayah** (picture 11). «معاني الكلمات» first, then «السراج» below it if it has the word too. All 2,401 words I tested have a meaning, so «معنى الآية» should almost never stand in its place. If the text has not come, say «جارٍ التحميل» and try again by itself.

**A trap I fell into myself:** the sign ۞ stands alone in our text and is not a word. Counting it moves every word of the ayah by one (in البقرة ١٤٢ «سيقول» got the meaning of «السفهاء»). Always compare `word` with ours.

Test: السفهاء in البقرة ١٣ (both), ١٤٢, النساء ٥, الأعراف ١٥٥; all four parts for 300 words; the whole box for 50 ayat; 20 phones at once without a failure.

## 2. اليوم (picture 6)

- **Sunrise is missing.** Six times: الفجر، الشروق، الظهر، العصر، المغرب، العشاء. After الفجر the next is الشروق, with «الصلاة القادمة: الظهر» under it, because sunrise is not a prayer. Check that its notification really comes on a phone.
- **The next one must be clear:** a soft background, a larger mark, large name and time, «باقٍ ٣٩ دقيقة». The sun stands on the next time, not between two points.
- One kind of digits: the phone shows «2:46» beside «٣٩». Arabic digits everywhere, except version numbers.
- **The ☰ becomes a gear.** Ayman did not know that the settings are there. The page is called «الإعدادات والمزيد», settings first.

## 3. «حاسب نفسك» gets a kinder name and a place on اليوم (picture 6)

**«زادي اليوم»**, with a small plant, as a card under the prayer times. The same private page; nothing that was marked is lost.

## 4. «اضبطها» leads to the right place

It opened the notifications page at its top. It must open the phone's own page for exact alarms; if there is none, our page scrolled to that row, lit for two seconds. The same for every such hint. The card goes by itself when it is allowed.

## 5. Fasting: a Hijri calendar instead of the list (picture 7)

A Hijri month with the small Gregorian day below. Every Monday, Thursday and the three white days are marked by themselves, and the other recommended days; days on which fasting is forbidden, and Ramadan, have their own mark. Pressing a day says why, with «ناوي أصوم» and «ذكّرني مساء قبلها». One switch for all. Use `FastingCalendar` and the user's correction of the Hijri date.

## 6. The evidence in «تعلّم الصلاة» (picture 8)

`prayer_evidence.json` has evidence for 41 of 43 points: ayat, and hadiths of al-Bukhari and Muslim copied from hdith.com. Show it under each point, with book and number, and a way to copy. Ayat come from our own text.

- My script could not read the numbers 1395 and 780 from the page: compare them.
- Open: «التمييز» and «رب اغفر لي بين السجدتين». For «النظر إلى موضع السجود» the hadith speaks only against looking up. Write «الدليل يُراجع» there.
- All of it stands as «لم توافق بعد». The choice of evidence is mine, not a scholar's: a person with knowledge must read it.

## 7. The khatma walks with him (picture 9)

«اقرأ» without a plan opens the page read last anywhere (`onRead(state.lastPage)` in `KhatmaScreen`), so Ayman began at الرعد. A khatma has its **own** place: it begins at الفاتحة and moves only with what is read from the khatma. «آخر ما قرأت» is a card of its own. Whoever has a plan keeps his place.

## 8. One line when the phone is opened (picture 10)

A dhikr, a name of Allah or a short intention, only from our texts that fit whole in one line. Use the quiet notification that shows the Hijri date today, no second one: no sound, no window over the screen. It changes when the screen goes on, if Android lets the app hear it, otherwise once an hour; no service is kept alive only for this. A switch, off at first: «سطر على شاشة القفل».

## 9. The last signed build failed its test

Release run 52531310529 (c8afd01) stopped at «Open the signed APK, and update to it»: city, bookmark, wird and «٢٤ ساعة» were not there after the update from 1.0.2. The first messages come from the pages of 1.0.2, so probably the test did not fill them in. **Prove it.** Nothing goes to a phone until this is green.
