# WaZaker: the notifications the owner approved on 29 December

You are Claude on the owner's VPS. Repository `Jerop0/WAZ`. This goes into 1.2.1 (code 10); 1.2.0 (code 9) is on his phone. The owner sent pictures of his phone: he wants the long notification of 1.0.1 back (five linked sentences), the look of
`screens/`, and no shortened words. **He said it himself: «الموضوع ليس في المحتوى ولكن في الكم، استخدم الحالي».** So write no new sentence. Only the number of sentences, their order, their look and their times change.

The rules at the top of `research/dashboard/PROMPT.md` hold here too: no change to an ayah, a hadith, a grade or a scholar's words; nobody but a person approves; no secrets; older phones keep working; `research` is not committed to
`main`. Keep `progress/TASK-NOTIFICATIONS.md` with this table and what you really tested.

| No. | Task | State |
|---|---|---|
| 1 | The long one: five linked sentences | TODO |
| 2 | The short one: three whole sentences | TODO |
| 3 | No titles; the important words in colour | TODO |
| 4 | One line first, never cut | TODO |
| 5 | Sunrise, or 7 in the morning | TODO |
| 6 | The day of fasting | TODO |
| 7 | The night: 9, or the time of القيام | TODO |
| 8 | The settings page | TODO |
| 9 | The dashboard builds the same | TODO |
| 10 | Tests, pictures, a build for the owner's phone | TODO |

## 1. The long one: five linked sentences (picture 1)

| Notification | 1 | 2 | 3 | 4 | 5 |
|---|---|---|---|---|---|
| Before a prayer | an intention for the prayer | getting ready (`prayer_preparation`) | a name and its meaning | its ayah | the name's own line |
| When the time comes | an intention for the prayer | a name and its meaning | its ayah | the name's own line | a meaning to keep in mind (`prayer_meanings`) |
| After a prayer | `after_prayer_intentions` | a dhikr after the prayer | a name and its meaning | its ayah | the name's own line |
| Sunrise | `work_intentions` | eating | a name and its meaning | its ayah | the name's line for the day (`life`) |
| Maghrib on a fasting day | an intention for the prayer | eating | a name and its meaning | its ayah | the name's own line |
| Night | القيام (`night_prayer`, `witr`) | death and the reckoning | a dhikr | a name and its meaning | its ayah |

- **Linked.** Choose the name first, by the turns of today. Then take the other sentences from those linked to it: `relatedItems`, read in both directions. Every intention, meaning, work and night text names at least one name there. If nothing linked fits this
  moment and prayer, take the next one of the same group. At sunrise and at night start from the first sentence and take a name linked to it.
- A name and its ayah are never parted. A name that is switched off, or has no ayah, does not appear.
- **The name's own line:** `prayer` when its moments include this one, otherwise `life`. 46 names have no `prayer`; every name has one of the two.
- All five always. If the group is small, a sentence comes back earlier; the place is never left empty.
- **Links first, with a rest of 7 days** (decided on 29 December; it replaces the old rule of turns for these sentences). The names keep their equal turns. For the other sentences take a text that is linked to the name and was not used at this same notification in the last 7 days; among several the one used longest ago. If there is none, the one of the group used longest
  ago. I tried it for 365 days at Maghrib: all five linked on about 35 days, four on about 68, and nothing came back before 7 days. A group with fewer than 7 texts simply goes round.
- **Changed on 1 January:** every notification has another name, from one list for the whole app, and the start is the short form: jobs 12 and 13 of `research/apk/FIXES.md`. They win over this file.
- On Friday and Saturday sentence 1 at sunrise comes from `daily_intentions`, as work intentions rest on these days today.
- What no longer stands in the notification (الفائدة, a scholar's words, the line of the hour) stays in the window «عرض المنشور», with the titles, the sources and the posts. The window loses nothing.
- The other notifications (the question on the eve of a fast, midday, before iftar, الختمة) keep their own words and buttons and take the look of task 3.

## 2. The short one: three whole sentences (picture 1, below)

An intention; a benefit (a dhikr after the prayer); a name with its meaning, and its ayah on the next line. At sunrise: work, eating, the name and its ayah. At night: القيام, death and the reckoning, the name and its ayah. On a fasting day at
Maghrib: the intention, eating, the name and its ayah.

The shortened texts (`short`, `prayerShort`, `lifeShort`, «انوِ بصلاتك إصلاح قلبك») are **not used any more**, in either form. Keep them in the data for older phones only.

## 3. No titles; the important words in colour

- Remove «النية:», «من أسماء الله:», «الصلاة:» and all others from the notification. The title of the notification itself stays: «حان وقت صلاة المغرب», «وقت الشروق», «قبل أن تنام».
- Each sentence starts on a new line. No empty lines, no bullets.
- The words in colour are in `marks.json`, by id: `mark` for the sentence, and for a name also `ayah`, `prayer`, `life`. They are exact pieces of our texts: a test must find each of them. One colour, the green of today (`notification_accent`), everything else in
  the phone's own colour. No bold.
- In the ayah only the name is coloured. 16 names do not stand in their ayah as a word (الجميل، الجواد…); there nothing is coloured. The span must never change a letter or a vowel, or part two joined letters: compare a picture with and without it.
- A text without a mark, such as a new one from the dashboard: the name if it stands in it, otherwise its first two words.
- Store it as new fields beside the text (`mark`, `ayahMark`, `prayerMark`, `lifeMark`). I checked the reader of 1.1.0: it passes over fields it does not know. Do not touch `layout`; older phones read it.

## 4. One line first, never cut

- Measure with the phone's own font (`AlertHeight`), not by counting letters. Without titles 17 of the 22 prayer intentions and 69 of the 98 ayat take one line on the owner's phone (360 dp); 29 of the 99 names do.
- The turn comes first. Among sentences with an equal turn take those that need fewer lines. A long sentence goes on in the next line.
- The buttons «عرض المنشور» and «مشاركة» stay when all five fit above them. If they do not fit, leave the buttons out, not a sentence: a tap opens the window, which has نسخ and مشاركة.
- If even that is not enough (very large letters), send the short form; then fewer sentences. Never «…», never half a sentence, never half an ayah.

## 5. Sunrise, or 7 in the morning (picture 2)

- It takes the place of «منشور الصباح». The person chooses «وقت الشروق» (the sunrise of their city, a new time each day) or «٧ صباحًا». Without a city it comes at 7.
- `DailyPosts` knows its notifications by the hour of the alarm; sunrise moves, so carry the kind with the alarm. Set it again after a restart, a new city, a new time zone and at midnight.
- A post chosen in the dashboard for the morning no longer replaces a sentence. It stands first in the window «عرض المنشور». Its own title and video button stay.
- There is one text about eating (`int_daily_eating`); it comes every ordinary day until the dashboard has more.
- The notification does not say that الضحى may be prayed now: at sunrise it may not. Those texts stay in the window.

## 6. The day of fasting (picture 2)

- A fasting day is a day of Ramadan, or a day for which the person pressed «ناوي أصوم».
- On it, eating leaves sunrise, where another of `daily_intentions` takes its place, and comes as sentence 2 at Maghrib.
- On a day that is recommended for fasting (Monday, Thursday, the white days…) without an answer, eating appears in neither: the person may be fasting.
- «ليس الآن» makes it an ordinary day. The two feasts and أيام التشريق are ordinary days.

## 7. The night (picture 2)

- It takes the place of «منشور المساء». The person chooses «٩ مساءً» or «وقت القيام» (the start of the last third, `PrayerTimes.Night.lastThird`). The title is «قبل أن تنام», or «وقت القيام».
- Sentence 2, only from what we have: the hadiths of the section «الموت» in `hadith_80.json` that fit whole (2877, 6507, 1631 and 6514 are the short ones), in « », with book and number; and `pm_015_malik`. The words exactly as in the file. The long ones are in
  the window.
- Sentence 3 at 9: the dhikr before sleep. At القيام: those for waking at night (`np_008_knots`, `np_009_wake_dhikr`).
- A post chosen in the dashboard for the evening stands first in the window.

## 8. The settings page (picture 3)

- «شكل الإشعار»: «الطويل» and «القصير» instead of «كامل» and «مختصر». Whoever chose a form keeps it. The preview on the page shows a real one.
- «إشعار الشروق» and «إشعار الليل», each with its switch and its two times, instead of «منشور الصباح» and «منشور المساء». The rest of the page stays as it is, and so does its order.
- Both are on in «معتاد» and off in «هادئ». Whoever switched them on or off keeps that; who never touched them follows the mode.
- The same in the first opening, the guide and its film where it shows a notification.

## 9. The dashboard builds the same

`LineBook` in PHP builds the example that the owner sees. It must build exactly what the phone builds: write one file of cases (day, history, moment, prayer, fasting or not, width) with the expected ids, and run it in both the Kotlin and the PHP tests. The pages are in
`research/dashboard/PROMPT.md`, task 13.

## 10. Tests, pictures, a build for the owner's phone

- For a whole year, each prayer and moment, sunrise and night: five sentences, no empty place, no name without its ayah, no name that is off, no shortened text, no «…», no title.
- Fasting: Ramadan, a Monday with «ناوي أصوم», one with «ليس الآن», one without an answer, the two feasts.
- Sunrise in Cairo and Aswan in June and December, a changed city, a changed zone, a restarted phone, no city.
- Room: Android 10, 11, 12 and 14; 320, 360 and 412 dp; letters at 100, 130 and 200 %. Light and dark. Nothing cut.
- Reading by TalkBack; the lock screen; a phone that updates from 1.0.2 and from 1.1.0 with each setting.
- Pictures from the test device beside `screens/`: long, short, before, after, sunrise, Maghrib on a fasting day, 9 and القيام. Correct what differs, then send them to the owner.
- After his yes: version 1.2.1, code 10, signed, only to «جرّبها على هاتفي أولًا».
- Report in Egyptian Arabic: what works, what you tested, what is missing.
