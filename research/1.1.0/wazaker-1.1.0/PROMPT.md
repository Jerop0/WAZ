# WaZaker (Jerop0/WAZ) 1.1.0: the full update

You are Claude on the owner's VPS. Talk to Mostafa in Egyptian Arabic; code and commits stay in English. Do all of it in one go. Do
not stop at a plan and do not ask between tasks. This prompt replaces every earlier one that was not done yet.

## Files

Everything is in `wazaker-1.1.0.zip`. The same files are on GitHub:

    git fetch origin claude/fervent-darwin-q36etn
    git checkout FETCH_HEAD -- research

Read research/1.1.0/README.md first. `design/screens` has the pictures of the new screens and `design/source` their exact sizes, colours
and texts. Do not commit the folder `research` to main.

## Rules

- No compiling and no Gradle on the VPS. Push to `refs/heads/main` in ONE commit (GitHub also has an old tag named `main`: never use
  it). GitHub Actions builds and tests. Fix until all is green.
- Never reset, clean, stash or force-push. Owner's identity on commits, no AI author or trailer. Never print or commit a secret.
- Never write or change an ayah, a hadith, a grade or a scholar's words. Database changes only add; archive, do not delete.
- The times, dates and counts in the pictures are examples. Use the real ones.
- Create progress/TASK-1.1.0.md with this table and update it after every task.

| No. | Task | Status |
|---|---|---|
| 1 | Madina font everywhere, no bold | TODO |
| 2 | New look and colours, dark and light | TODO |
| 3 | New logo; remove the old one | TODO |
| 4 | Calm sounds, «بدون صوت» first, a sound from the phone | TODO |
| 5 | Fewer notifications | TODO |
| 6 | «الأذان والإشعارات» settings | TODO |
| 7 | First opening in four steps | TODO |
| 8 | Hadith: remove the old, add the 80 | TODO |
| 9 | Hadith search and «هل يصح؟» | TODO |
| 10 | «أنواع الحديث» | TODO |
| 11 | Review every hadith in the app | TODO |
| 12 | New أذكار screens | TODO |
| 13 | New رمضان screens | TODO |
| 14 | Remove focus mode | TODO |
| 15 | Remove the videos; «كيف أستخدم التطبيق؟» | TODO |
| 16 | Speed | TODO |
| 17 | Tests, Actions green, dashboard, signed build, report (last, after 18) | TODO |
| 18 | The app updates itself; no more installing by hand | TODO |
| 19-24 | The approved look, the ayah numbers, five tabs: read `look/LOOK.md` | TODO |

What the owner and his users complained about, so that you can check the result: the sound is annoying; it is on by default and
cannot be changed; too many notifications; the bold font is ugly; the ayah on the first page is drawn badly; focus mode is not wanted;
the hadiths must be reliable.

## 1. Font

- Ayat, everywhere (reader, card, window, names, fasting page): `madina_quran.ttf`. Apply `for_madina_font` from
  quran/display_rules.py at the moment of drawing only, and never change the stored text. End each ayah with U+06DD and its number in
  Arabic digits: the font draws the ornament.
- All other text in the app (hadith, dhikr, names, intentions, posts, titles, buttons, settings, times, numbers): `wazaker_naskh.ttf`.
- One weight only. Remove every Medium, SemiBold and Bold, and the bold span in Notices.kt. Show importance by size, colour and space.
  This font looks smaller than the old one, so use the sizes in design/source. Nothing below 16 sp.
- «آية اليوم» uses a second copy of the text today. Take it from assets/quran/quran_uthmani.json by surah and ayah.
- Tashkeel must not be cut or touch the next line. Arabic numbers everywhere (١٨, not 18).
- Remove IBM Plex, Inter and Amiri Quran. Bundle the two OFL licence texts and name the fonts on the licences page.
- Android draws notifications in the phone's own font. That cannot be changed.
- 12:39 and 12:41: DigitalKhatt writes «يَٰصَٰحِبَيِ» and our Tanzil copy «يَٰصَىٰحِبَىِ». Do not change it. Report it, to be compared with the printed mushaf.

## 2. Look and colours (replaced by `look/LOOK.md` where they differ)

- Build the screens of design/screens. Colours: design/colors.json, dark and light, as the app's semantic tokens. No colour is written
  inside a screen. The old blue colours go.
- Thin lines instead of boxes, one main action on each screen, touch areas of at least 48 dp, right to left.
- Yellow is only for the prayer that is next (or iftar) and for «صحيح». Never show a meaning by colour alone.
- «اليوم»: next prayer with the time left, the line of the day with the sun, today's intention, the wird, and one place that switches between
  آية اليوم and حديث اليوم. Fasting shows only when it concerns the day. All the rest moves to «المزيد».
- Bottom bar: اليوم، عبادتي، المنشورات، رمضان.
- Screens without a picture (Quran reader, prayers, posts, fasting, more, the «عرض المنشور» window) take the same font, colours and shapes.
- Large phone text, TalkBack, small phones and landscape must work.

## 3. Logo

- Use the files in logo/: adaptive icon (foreground, background, monochrome), notification icon, splash, widget, about page, Google
  Play icon and feature graphic.
- Remove the old logo from the app, the dashboard, play-store/ and tools/build_brand_assets.py. Update docs/BRAND.md.

## 4. Sounds

- Remove wa_chime: it is about 15 dB louder than the new tones.
- Choices, for the time of prayer and for the reminder before it, for all prayers or each one:
  1. بدون صوت: a quiet notification. THIS IS THE DEFAULT for both. 2. اهتزاز فقط. 3. نغمة هادئة: هدوء، قطرة، نسيم، نور.
  4. الله أكبر الله أكبر (wa_takbir). 5. الأذان كاملًا. 6. صوت من هاتفي.
- «صوت من هاتفي»: the phone's own list of tones, and also a sound file that the user picks with Android's file picker, without a storage
  permission. Keep a private copy, so that it still works if the file moves. If it cannot be played, stay silent and say so in the settings.
- Every sound has a listen button. Android fixes the sound of a channel when it is created: use a new channel id for each choice and
  delete the old one. Keep a notification off if the user turned it off in the phone's settings.
- Full Adhan: the present recording and adhan_general_2.ogg (CC0, not for Fajr). Its own volume in the app, a soft start that rises
  slowly, and a clear stop button. Never use a known muezzin's voice without written permission.

## 5. Fewer notifications

- On at the start: before the prayer, and at its time. Nothing else.
- Off at the start, chosen by the user: after the prayer, the morning post, the evening post, fasting.
- Who updates gets these calm defaults and sees step 2 and 3 of the first opening once.
- The notification follows design/screens/Notification.png: مختصر or كامل, and «عرض المنشور». `setColor` uses the action colour; Android chooses
  the background.

## 6. «الأذان والإشعارات»

As in Settings.png: هادئ (at the time only), معتاد (before and at the time, the default), مخصص (each prayer alone); the sound; before the prayer (off,
5, 10, 15, 20, 30 minutes); a silent phone and Do Not Disturb; مختصر or كامل; the four optional additions; «جرّب الإشعار الآن». One page only:
no setting in two places. What to do when a notification is late stays at the end of the page.

## 7. First opening

Four steps, as in Setup1, Setup2, Setup and Setup4: city; how many and which form; sound, with «بدون صوت» marked; then the summary and only
now the notification permission. The exact alarm and battery help come later, only if something is missing. Theme and time format move to
the settings. «تخطي» and «السابق» always work.

## 8. Hadith

- Remove all 82 (الأربعون النووية and الأربعون القدسية): from the app's files, from phones that have them, with their favourites, and archive
  them on the server.
- Add the 80 of hadith/hadith_80.json: 40 from صحيح البخاري, 15 on حسن الخلق, 13 on الذكر, 12 on الموت. Copy textAr exactly. Show the narrator, the
  book with `number`, and «حديث صحيح». «حديث اليوم» rotates through them. They are in the dashboard too.
- Screen: Hadith.png, with نسخ، مشاركة، الحديث التالي, and the search button at the top.

## 9. Search and «هل يصح؟»

HadithSearch.png and HadithCheck.png. The API is https://hdith.com/api/v1, free, without a key.

- Search: `GET /hadiths/search?q=…&book_id=1` (البخاري) and `book_id=2` (مسلم), joined. «كل كتب السنة» sends no book_id. A tap opens
  `GET /hadiths/{id}`: the full text, the narrators, and `gradings` with each scholar's name.
- «صحيح» is written by the app only for البخاري and مسلم. For any other book show each scholar's own words from `gradings`; if there are none, write «لم نجد
  حكمًا لعالم على هذا الحديث». Never decide a grade yourself.
- «هل يصح؟»: `GET /hadiths/check?q=…` asks الدرر السنية. Show the scholar, the book and the verdict exactly, all in the same colour. No
  result does not mean sahih or fabricated: say so. Never save these answers, on the phone or the server.
- The trap: `number` in the API is the site's own numbering. The well-known number stands at the start of `text` (Bukhari: site number, then
  known number; Muslim: known number, then site number). Show the known one and leave both out of the text.
- Send a request only when the user presses search, not at each letter. Limits: 120 a minute, 30 for check; obey 429 and Retry-After.
  Clear messages for no internet, no result and a busy site. The rest of the app never needs the site.
- The site asks to be named with a link. So its name and الدرر السنية appear at the foot of this page and on the licences page. This is the
  owner's one exception to «no outside websites».
- Copy and share always carry the book, the number and the grade.
- Privacy: the search words and the IP address go to hdith.com. Say it in one line on the page, and correct the privacy page,
  LISTING.md and the data safety answers in CONSOLE_ANSWERS.md.

## 10. «أنواع الحديث»

A short page opened from the hadith: الصحيح، الحسن، الضعيف، المرفوع والموقوف والمقطوع، المرسل، الآحاد. For each: one simple sentence, then the quote of
hadith/types.json with its book. Add المتواتر، الموضوع and الحديث القدسي only with a clear definition from book 70 or 71 of the API. Mark the simple
sentences as the app's own words, for review.

## 11. Review of every hadith in the app

- hadith/app_references.json: 177 references, 156 match.
- Three wrong numbers of صحيح البخاري: 1166 is 1162, 1163 is 1169, 1165 is 1171. Correct them everywhere, also in the dashboard.
- Read by hand the 7 without a quoted text and the 11 that are close.
- Five are from جامع الترمذي (212, 747, 761, 3388, 3426). Replace each with a hadith on the same subject from البخاري or مسلم, checked on the
  site. If there is none, turn the line off and tell the owner. The fasting days must keep a source.

## 12. الأذكار

Azkar.png and AzkarRead.png.

- First the adhkar whose time it is now, with «أكمل» where the user stopped. Then الصباح، المساء، النوم، بعد الصلاة، المفضلة, then the chapters, and search.
- Reading: one dhikr on the page, large. A tap anywhere counts; the ring fills; at the end a short vibration and the next one comes. The
  count is kept until the end of the day. Text size, السابق, مشاركة, and an undo for a wrong tap.
- Clean the display only: no «((», «))» or «*» on the screen, no «(مائة مرة)» in the text when the counter shows it, and ayat inside a dhikr in the
  Quran font from the Quran file. The words themselves do not change.
- The virtue and its source stand under the dhikr when we have them.

## 13. رمضان

RamadanBefore.png and RamadanDuring.png. Keep all the present functions and the user's saved plan and notes.

- Before: the days left, «موعد متوقع» until it is announced, «خطتي» with check boxes and «أضف خطوة», then أسرار الصيام, قواعد الصيام, منشورات رمضان.
- During: the day of the month on a line of 30, the time left to iftar (after Maghrib: to the end of suhur), the times of suhur, iftar and
  Isha, «يومي» with check boxes that start again each day, and today's intention. The last ten nights get a quiet heading of their own.
- After: a short closing with what was done, then the countdown to the next one when its date exists.
- No new notifications, no scores and no comparison. Any text on virtue comes only from guide.json or a published post.

## 14. Focus mode

Remove it fully: screens, menu, service, channel, permission FOREGROUND_SERVICE_SPECIAL_USE, texts, tests. Room: raise the version with a
migration that leaves the old table in place. Remove its declaration from CONSOLE_ANSWERS.md.

## 15. Videos and guide

- Remove death.mp4, ready_for_death.mp4 and howto.mp4 with their posts and buttons, also on phones that have them. Hide the video settings
  while there is no video.
- «كيف أستخدم التطبيق؟» in the settings: 7 short cards, each with a picture of the real new screen and a button that opens it: مدينتك، عدد
  التنبيهات، الصوت، عرض المنشور، الأذكار، البحث في الأحاديث، ماذا تفعل إن تأخر إشعار.

## 16. Speed

Measure the start time and the app size before and after, on the same emulator. Load only what the first screen needs and add a
baseline profile. Report both numbers.

## 17. Tests, release, report

- Tests: one font weight only; all 6,236 ayat pass display_rules without a letter changed; both fonts have every sign the app shows; the
  default is «بدون صوت»; each choice, a phone sound included, uses its own channel; only two kinds of notification on at the start; the 80
  hadiths equal the file letter by letter and none of the old 82 is left; search shows the known number, never «صحيح» outside the two Sahihs, and
  saves no answer of الدرر السنية; the adhkar counter; the Ramadan pages before, during, in the last ten nights and after; no focus and no video
  code; the update from 1.0.2 keeps the user's data. Do not weaken a test.
- Compare pictures from the emulator with design/screens, dark and light, and correct what differs.
- versionName 1.1.0, versionCode 6. Update LISTING.md, CONSOLE_ANSWERS.md, OWNER_GUIDE_AR.md and the privacy page.
- Back up the database, deploy the dashboard after Backend tests are green, then run `Android Release` on `refs/heads/main`.
- Report in Egyptian Arabic: the finished table; pictures of every new screen; start time and size before and after; the lines turned off;
  the APK and AAB link; and what needs a real phone, above all the sounds and a sound from the phone.

## 18. The app updates itself

The owner should install the app by hand for the last time with 1.1.0. From then on every new version reaches the phone by itself, with all
its data. Finish this before the signed build of 1.1.0, so that 1.2.0 is the first version that arrives this way.

**Two builds from one code.** Product flavours `direct` and `play`, same applicationId, same key, same version numbers.

| Build | File | How it updates |
|---|---|---|
| `direct` | APK, for the owner and anyone who gets it from us | from our server, below |
| `play` | AAB, for Google Play | Play In-App Updates, flexible mode |

Google does not allow an app from Google Play to update itself in any other way. So the updater code and the permissions
`REQUEST_INSTALL_PACKAGES` and `UPDATE_PACKAGES_WITHOUT_USER_ACTION` live only in `src/direct`. A test opens the merged manifest of `play` and
fails if either is there. The flavours rename the Gradle tasks and the output folders: correct android-ci.yml, android-release.yml, store-screenshots.yml
and tools/device/open_release.sh. The release run gives the `direct` APK and the `play` AAB.

**Server.** `GET https://wazaker.amporia.net/api/v1/app/latest?channel=all|test` returns versionCode, versionName, minSdk, size, sha256, url and
«ما الجديد» in Arabic. The phone sends nothing about itself. APK files stay outside the web root and are never overwritten.
`tools/publish_app_update.sh <run id>` runs on the VPS: it takes the APK from the `Android Release` run, checks that it is
`com.wadhakkir`, that its certificate is our release certificate, that its versionCode is higher than the last one, writes the sha256, copies the file and only
then changes `latest`. No key or password is needed or sent to the server's web side.

**In the app (`direct`).**

- Look once a day with WorkManager, and when the person presses «ابحث عن تحديث». Download on Wi-Fi, continue a broken download.
- Install only when all are true: HTTPS; the sha256 is right; the package is ours; the versionCode is higher; the signing certificate is the same as the
  installed app's. Anything else: delete the file, keep the present version, write it in the local log.
- Install with a PackageInstaller session. On Android 12 and later ask for no user action (`setRequireUserAction`); read the present
  conditions in Android's own reference. When Android still wants the person, show one quiet notification «نسخة جديدة جاهزة» that
  opens Android's own window. On Android 8 to 11 this one tap is always needed.
- The first time, Android asks to allow installing from this app. Explain it in one sentence, open the right settings page, and come back.
- Never install while the app is open, while the Adhan, a reminder or a recitation plays, or from 30 minutes before a prayer to 30 minutes after. Night is best.
- After the update the prayer alarms, notifications, widgets and Ramadan times must be set again without opening the app (the MY_PACKAGE_REPLACED receivers exist:
  prove it). On the next opening show «ما الجديد» once, three lines at most.
- Settings → «التحديث»: «تحديث تلقائي» (on), «على الواي فاي فقط» (on), «استقبل النسخ التجريبية» (off), the present version, «ابحث عن تحديث».

**Dashboard, card «نسخة التطبيق».** The version people have now, «ما الجديد» to edit, and three buttons: «جرّبها على هاتفي أولًا» (channel test), «أرسلها
للجميع» (channel all), «أوقف هذه النسخة». Say beside the last one that it stops new phones only; a phone that has it needs a newer version. Ask before each.

**Tests.** The release run installs the last signed APK (1.0.2) on the test device, saves a city, a bookmark, a wird and a setting, installs the new one over it, and finds
them all, with the alarms set. Unit tests: wrong hash, wrong certificate, lower version, other package, broken download, no internet, prayer time near.
Then a real round on the test device: a build with a higher versionCode published on a test server reaches the app and replaces it.

**Tell the owner in the report**, in simple words:

- 1.1.0 is installed by hand over the present app, without removing it. If the phone refuses because the installed copy has another signature (an old test
  copy), remove it once and install 1.1.0. Then allow «تثبيت التطبيقات» for وَذَكِّر once.
- Before the first upload to Google Play: in Play Console → App signing, choose to use our own release key, through Google's own tool. Otherwise a phone
  with the direct copy cannot move to the Play copy without removing the app. He does this himself; never ask him for the key.
- Google is starting to ask that apps installed outside Google Play belong to a registered developer (from 2027 in more countries; the exact date for Egypt was not
  clear to me). Check https://developer.android.com/developer-verification and tell him if `com.wadhakkir` must be registered.
