# TASK 1.1.0: the full update

Source request: the owner's prompt of 2026-12-28 (`research/1.1.0/PROMPT.md`, not committed; task 18 was added the same evening). The files it names were unpacked outside the repository.

| No. | Task | Status |
|---|---|---|
| 1 | Madina font everywhere, no bold | WRITTEN, waits for CI |
| 2 | New look and colours, dark and light | WRITTEN, waits for CI |
| 3 | New logo; remove the old one | WRITTEN, waits for CI |
| 4 | Calm sounds, «بدون صوت» first, a sound from the phone | WRITTEN, waits for CI |
| 5 | Fewer notifications | WRITTEN, waits for CI |
| 6 | «الأذان والإشعارات» settings | WRITTEN, waits for CI |
| 7 | First opening in four steps | WRITTEN, waits for CI |
| 8 | Hadith: remove the old, add the 80 | WRITTEN, waits for CI |
| 9 | Hadith search and «هل يصح؟» | WRITTEN, waits for CI |
| 10 | «أنواع الحديث» | WRITTEN, waits for CI |
| 11 | Review every hadith in the app | WRITTEN, waits for CI |
| 12 | New أذكار screens | WRITTEN, waits for CI |
| 13 | New رمضان screens | WRITTEN, waits for CI |
| 14 | Remove focus mode | WRITTEN, waits for CI |
| 15 | Remove the videos; «كيف أستخدم التطبيق؟» | WRITTEN, waits for CI |
| 16 | Speed | WRITTEN, waits for CI |
| 17 | Tests, Actions green, dashboard, signed build, report (last, after 18) | IN PROGRESS |
| 18 | The app updates itself; no more installing by hand | WRITTEN, waits for CI |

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
