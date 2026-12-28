# WaZaker 1.1.0: the look the owner approved on 28 December

You are Claude on the owner's VPS. The owner opened 1.1.0 on his phone and rejected how it looks: the cards, backgrounds and borders of the old app were gone and
everything was thin lines on white. He then rejected a version with many colours. He approved this one: **cards with a thin border, one accent colour, a
clear font. Dark as in `*_dark.png`, light as in `*_light.png`.** Do all of this before 1.1.0 goes to anyone. It replaces task 2 («New look and colours») and the pictures in
`design/screens` wherever they differ. The rules at the top of PROMPT.md stay.

Add these rows to progress/TASK-1.1.0.md and do them in this order.

| No. | Task |
|---|---|
| 19 | Ayah numbers |
| 20 | The new look in the shared parts |
| 21 | Five tabs and the القرآن tab |
| 22 | Nothing may be missing |
| 23 | The explaining video |
| 24 | Tests, pictures, a new signed build |

## 19. Ayah numbers

On the owner's phone 103 shows as two rings (30 and 1), 109 as 90 and 1, 112 as 211. The font has ready rings for whole numbers; some Android versions hand it the digits
turned round. I proved it with the font: digits in the right order give one ring, turned round they give exactly what his phone shows.

- For drawing only: U+202E, the digits, U+202C. Never in copied, shared or notification text.
- Test 3, 18, 103, 109, 110, 112, 113 and 286 with pictures on Android 10, 11, 12 and 14. If one Android version still fails, draw the number as our own text in a ring there.
- «الرحمن» shows ring 1 while its reference says ayah 3. The ring follows the reference. Check every quoted ayah of the 502 items the same way.
- Digits are Arabic everywhere (٣, not 3), also inside references such as [سورة الفاتحة، الآية 3].

## 20. The new look in the shared parts

Change the shared files (`Color`, `ExtendedColors`, `Shape`, `Type`, `Components`, `WaRows`, `WaScreen`), so every screen follows. Then open each screen and compare it with its picture.

**Colours:** `look/colors.json`. One accent. No second accent, no coloured tiles, no gradient, no ornament. The gold and the ornament stay inside the Mushaf page only.

**Fonts.** `fonts/` has IBM Plex Sans Arabic, regular and medium (OFL; it was in the app until 1.0.2).

| Text | Font |
|---|---|
| Titles, buttons, tabs, lists, settings, posts, explanations, tafsir | Plex, regular; titles and buttons medium (500) |
| Ayat | خط «حفص» |
| Hadith, adhkar, the name on a page of أسماء الله | `wazaker_naskh` |

No weight above 500: the owner does not want bold. No text under 14 sp. Everything grows with the phone's letter size.

**Shapes**

- Card: `card` on `background`, 1 dp `border`, corners 20 dp, 16 dp inside, 12 dp between cards. A small title in `label` first, then the content, then the buttons.
- A row that opens something in عبادتي: its own card, corners 18 dp, an icon on a `soft` square (42 dp, corners 13 dp), title, one line about it, the count at the end.
- Rows of settings or short lists: together in one card, a 1 dp line between them.
- Main button: filled `accent`. Second button: 1 dp `accent` border. Both 44 dp high or more, corners 22 dp.
- Chips: border; the chosen one `soft` with `accent` border and text. Search field: a card with corners 16 dp.
- Bottom bar: `card`, a line above it, a `soft` pill behind the chosen icon.
- No shadows. Icons: the app's own line icons, one colour.

**Screens** (pictures 1 to 10): اليوم، عبادتي، المنشورات، القرآن، الأذكار، reading a dhikr, الأحاديث، رمضان، الأذان والإشعارات، a name of أسماء الله. Every other screen (الصيام، المزيد،
الإعدادات، التقويم، حاسب نفسك، ورد القرآن، البحث، first opening, guide, prayer, empty pages, dialogs) uses the same parts. The dates, times and counts in the pictures are examples.

**اليوم**, from top to bottom, each its own card: the next prayer with the straight line (`LineOfTheDay`, the owner likes it); ورد اليوم with four small bars for the four parts of `WirdPart` and one
button for what fits the hour; نيتك اليوم; the fasting card on its days; آية اليوم with المصحف، نسخ، مشاركة and the bookmark; حديث اليوم with نسخ، مشاركة and the bookmark. آية اليوم and حديث اليوم are two
cards again, not two tabs. The hint about blocked notifications stays under the prayer card.

**المنشورات:** the topic as the small title, then the title, the ayah with a line at its side, **the whole text**, then نسخ، مشاركة and the bookmark.

## 21. Five tabs and the القرآن tab

اليوم، القرآن، عبادتي، المنشورات، رمضان. The القرآن tab (picture 4): تابع القراءة with today's pages, then وردي، ابحث، علاماتي، الخط, then السور، الأجزاء، الصفحات. It opens the reader of today.
The listen buttons in the picture come with the voices in 1.2.0: leave them out now. Do not show a button that does nothing. القرآن also stays in «المزيد».

## 22. Nothing may be missing

The owner feels that things disappeared. Compare the whole app with 1.0.2 (commit 2632c97), screen by screen: every section, button, filter, label and setting, in a table in the task file with «kept»,
«moved to …» or «brought back». Only these may be gone, because he asked for it: focus mode, the 82 old hadiths, the two videos about death, the old fonts and logo. I already found these; bring them back:

- عبادتي: the cards; الإعدادات reachable from it (☰ is enough if «الإعدادات» is its first page's row).
- المنشورات: the cards; the kind of post (مقال، تفسير آية، شرح حديث، فيديو); «مسح الفلاتر» with the number of results; playing a dashboard video inside the list.
- اليوم: آية اليوم and حديث اليوم as cards with «اقرأ في السياق», copy, share, bookmark; a short way to الإعدادات.

If you find something else gone, bring it back without asking.

## 23. The explaining video

The owner asked to remove the videos; the one that explains the settings should have stayed. The old one shows old screens, so record a new one on the test device after the look is done: first opening, the city,
«الأذان والإشعارات», how to change the sound, how to stop a reminder, القرآن tab. 60 to 90 seconds, no voice, short Arabic captions in Plex, under 3 MB. It is the first row of «كيف أستخدم التطبيق؟», above the
written guide, and never plays by itself.

## 24. Tests, pictures, a new signed build

- versionName 1.1.0, versionCode 7: the signed build with 6 must not be used.
- A test that no screen uses a colour outside the theme, and that no text style is above weight 500 or under 14 sp.
- Pictures of all ten screens, dark and light, next to the pictures of this folder. Correct what differs. Also at 200 % letters, on a small phone (320 dp), and on Android 10 and 14.
- The update test from 1.0.2 again. Then the signed build. Send the owner the APK link and the pictures, in Egyptian Arabic. He opens it first; only when he approves it goes to others, and the hadith step runs on the server.
