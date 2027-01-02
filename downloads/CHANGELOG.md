# Changelog

All notable changes to وَذَكِّر (WADHAKKIR). Dates are ISO (YYYY-MM-DD).

## 1.2.4 (versionCode 13)
- «العدّاد» instead of the game of the adhkar: one page, a press anywhere on the card counts one, with rounds of 33, 100 or 500 or none. Each dhikr keeps its
  own number until the user puts it back to zero; the own adhkar are counted for today too. No number of anyone was touched.

## 1.2.3 (versionCode 12)
- The meaning, i'rab, morphology and readings of each of the 77,430 words lie in the app, with «المختصر» and the aims of the surahs: 2 MB, no server.
  The phone asks surahapp.com itself for a long book when it is opened, and our server only when that is silent.
- The widgets measure their room first: whole parts only, never «…», also when the letters of the phone are made larger.
  Android 16 writes a notification in a wider font: a text is sent only when it is whole in Android's own layout. No sentence comes back before the others of its group; the lock screen has the
  prayer, one whole sentence and the Hijri date.
- No failure of a receiver, a widget, the Adhan or the recitation closes the app; a damaged settings file begins again. The last problem stays on the
  phone, for «انسخ تقرير المشكلة».
- «عبادتي» has every act of worship once: what fits the hour, the prayers of today, and a card for each page. The wheel opens the settings directly, in
  five groups with a search. «الإعدادات والمزيد» is gone.

## 1.2.2 (versionCode 11)
- Sunrise on «اليوم», «زادي اليوم», the fasting calendar, the khatma page, three widgets and the line of the lock screen.

## 1.2.0 (versionCode 9)
- An ayah is never drawn in another font: its place stays empty until the Quran file is read, at the start of the app. The reference of an ayah
  stands once in a post. «لم تبدأ بعد» instead of a zero.
- The Mushaf page of our own: the Hafs font, the text and two ornaments of the King Fahd Complex; 604 pages, inside the app, offline from the first second.
- A touch on a word or an ayah opens its meaning, tafsir, i'rab and more, each with the name of its book. The texts come through our server and are kept.
- Recitation of a word, an ayah, a page or a sura, with repeat, speed and a stop; it goes on with the screen off.
- Search, marks with colours and notes, plans for a khatma, memorising, tajweed colours, sharing an ayah as a picture.
- Room v30.

## 1.1.0 (versionCode 7)
- Calm from the start: one notification before the prayer and one at its time, both without a sound. Everything else is a choice.
- «الأذان والإشعارات» on one page: how many, which sound (four calm tones, the first words of the Adhan, two whole Adhans, or a sound
  from the phone), the silent phone, the form.
- The look the owner approved, dark and light: cards, one accent, IBM Plex Sans Arabic for the interface and nothing bold; hadith and adhkar in
  WaZaker Naskh; ayat in the Hafs font of the King Fahd Complex with its own text. The number of an ayah is one ring on every Android version.
- Five tabs: القرآن has its own, with the search, the bookmarks, the wird and the size of the letters.
- First opening in four steps; whoever updates sees two of them once.
- 80 hadiths of al-Bukhari and Muslim replace الأربعون النووية and الأربعون القدسية. Search in the books of hadith, «هل يصح؟», «أنواع الحديث».
- One dhikr on a page, counted with a tap. Ramadan before, during and after the month.
- The copy from us updates itself (`direct`); the copy from Google Play is updated by Google (`play`).
- Removed: the focus mode with its permission, the bundled videos (a new short film explains the app), the old tone, logo, fonts and colours.
- Room v29.

## 1.0.2 (versionCode 5)
- Prayer times corrected: each time was computed for the sun of a later day (up to 21 minutes late in Cairo).
- Notifications in three to five short sections, and «عرض المنشور»: the full text over the current screen.
- Each notification is measured with the phone's own font before it is sent, so that Android never cuts its last line, the ayah.
- «شكل الإشعارات»: «مختصر», three rows, or «كامل», chosen in the setup or in the settings. The window is always full.
- «نسخ» and «مشاركة» for every post, hadith, dhikr, name, ayah and notification: the whole text with its source.
- Hijri date and Ramadan countdown in the app, as a widget and on the lock screen.
- The reminder before the Adhan can vibrate or sound while the phone is silent.
- Every city is found by its English name too: 37 large ones, Makkah, Riyadh and Cairo among them, were not.
- Removed: the sunrise, night and last-third alerts, the choice of calculation method and the manual corrections.

## 1.0.1 (versionCode 4)
- Fixed: on Android 13 and older the app closed when the setup was finished with the sunrise or night alert on, and
  then on every start. A date call that exists only from Android 14 was used in the worship alerts.
- A failure while alarms are armed is logged and no longer closes the app.
- Automatic location asks every source of the phone at once, waits up to 35 seconds, and falls back to a position from
  the last day. It says what is missing (permission, location switch, no signal) and opens that settings page.
- A position far from every listed city still gets its country's calculation method.
- CI fails on calls that older supported Android versions do not have, and runs setup-then-reopen on Android 10.

## 1.0.0 (versionCode 3)
- First-launch setup with a how-to video: location, calculation, Adhan, permissions, sound, reminders, look.
- Long prayer notifications: intention, preparation, a Name of Allah with its meaning, an ayah, dhikr and its benefit.
- Sunrise, night prayer and last-third alerts beside the Adhan; settings and a manual correction for each prayer.
- 99 Names of Allah, 10 after-prayer intentions and 73 benefits of dhikr, in عبادتي and as posts.
- No post twice within seven days. 2,808 offline cities.
- A manual correction moves every alert of that prayer, the fasting alerts included.
- Removed: preview switch, delivery log, test notification, Protected Day.
- Signed AAB and APK from GitHub Actions, with R8.

## 0.2.0 — V1 restructure (unreleased)
- New navigation: اليوم · المنشورات · حسن الخلق · النية (الصلاة/القرآن/الأحاديث/التركيز under المزيد).
- Today rebuilt: آية اليوم, حديث اليوم, غايتنا كلنا, تذكير اليوم, حاسب نفسك.
- Content library for Posts/Character/Intention (owner-supplied content).
- Hijri date + Umm al-Qura calendar with ±1-day adjustment.
- Prayer times by manual city (no GPS) + pre-prayer reminders.
- Quran reader + Hadith library shells (await owner datasets). In-app video (Media3).

## 0.1.0 — Foundation
- Initial Kotlin/Compose foundation, design system, Room, Focus, editorial reminders.
