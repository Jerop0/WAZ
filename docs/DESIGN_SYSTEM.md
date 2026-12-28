# Design system (since 1.1.0)

Calm, right to left, dark and light: cards on a quiet background, one main action on a page. The owner approved it on 2026-12-28. The code is in
`app/src/main/java/com/wadhakkir/core/designsystem/`.

## Colours

Raw values stand only in `theme/Color.kt`. A screen reads `WaTheme.colors` or `MaterialTheme.colorScheme` (`FontTest` checks it).

| Name | Dark | Light | Use |
|---|---|---|---|
| page | `#0F171E` | `#F6F5F1` | behind the cards |
| card | `#172231` | `#FFFFFF` | cards and the bottom bar |
| border | `#2A3A4E` | `#E3E0D8` | the edge of a card, the lines between rows |
| textPrimary | `#EEF2F6` | `#1D2528` | |
| textSecondary, strong, ring | `#9FB0C2` | `#5E686B` | second text, the edge of a control, the number of an ayah |
| accent | `#6AA9E9` | `#0E6B5E` | buttons, links, the chosen tab, progress: the only accent |
| onAccent | `#0B1622` | `#FFFFFF` | |
| label | `#4CC3A2` | `#0E6B5E` | the small title of a card |
| soft | `#1E3044` | `#E9EFEC` | behind an icon, a chosen chip, the chosen tab |
| sun | `#F2B544` | `#D9930B` | only the drawn sun and moon |
| error | `#FF9B8A` | `#B3261E` | |

A meaning is never shown by colour alone: a word, a sign or a mark goes with it.

## Letters

Three fonts. Nothing is bolder than weight 500 or smaller than 14 sp (`FontTest`). `Type.kt` has the sizes; lines grow with the phone's text size.

- **Titles, buttons, lists, posts, explanations:** IBM Plex Sans Arabic, regular; titles and buttons medium.
- **Ayat:** `hafs_20.ttf` of the King Fahd Complex, unmodified, only with its own text `assets/quran/quran_hafs20.json` (`QuranFile`). `WaAyah` draws an
  ayah, `WaReadingText` a text that quotes ayat between ﴿ and ﴾: it finds the place, helped by the reference beside it, and takes the words from the file.
  The font draws the ring; `AyahText.numbered` fixes the direction of its digits, for drawing only.
- **Hadith, adhkar, the name on a page of أسماء الله:** `wazaker_naskh.ttf` (`WaNaskhStyle` and its sisters).
- Android draws notifications in the phone's own font. Numbers are written with Arabic digits through `WaDates`.

## Parts

`WaCards` (a page of cards, 18 dp at the sides and 12 dp between), `WaCard`, `WaRows` and `WaLines` (rows with lines), `waCardPart` (the same for a long list), `WaLinkCard`,
`WaTile`, `WaSmallTile`, `WaPrimaryButton`, `WaSecondaryButton`, `WaTextAction`, `CopyShareRow`, `WaChip`, `WaTabs`, `WaSegments`, `WaSearchField`, `WaRing`, `WaHint`.
No shadow, gradient, ornament or coloured tile; the gold and the ornament belong to the Mushaf page. A touch area is at least 44 dp.
