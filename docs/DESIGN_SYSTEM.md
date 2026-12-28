# Design system (since 1.1.0)

Calm, right to left, dark and light. Thin lines instead of boxes, one main action on a page. The code is in
`app/src/main/java/com/wadhakkir/core/designsystem/`.

## Colours

Raw values stand only in `theme/Color.kt`. A screen reads `WaTheme.colors` or `MaterialTheme.colorScheme` (`FontTest` checks it).

| Name | Dark | Light | Use |
|---|---|---|---|
| background | `#0B1A22` | `#FBFCFA` | the page |
| surfaceSecondary | `#12262F` | `#EFF5F3` | a quiet filled area |
| border | `#1E3540` | `#DAE5E2` | the thin lines |
| strong | `#6D8B96` | `#6B858C` | the edge of a control |
| textPrimary | `#E9F1F2` | `#0B2A36` | |
| textSecondary | `#A9BEC4` | `#48636D` | |
| accent | `#7FD1C1` | `#0F6F64` | actions, what is chosen or done |
| next | `#FFC96B` | `#8A5A00` | only the next prayer, iftar and «صحيح» |
| sun | `#FFC145` | `#F2A900` | only the drawn sun and crescent |
| ring | `#D6B25E` | `#B08A3C` | only the number of an ayah |
| error | `#FF9B8A` | `#B3261E` | |

A meaning is never shown by colour alone: a word, a sign or a mark goes with it.

## Letters

Two fonts, one weight. No bold anywhere: importance is size, colour and space. Nothing is smaller than 16 sp.

- **Ayat:** `hafs_20.ttf` of the King Fahd Complex, unmodified, only with its own text `assets/quran/quran_hafs20.json` (`QuranFile`).
  `WaAyah` draws a whole ayah, `WaReadingText` a text that quotes ayat between ﴿ and ﴾: it finds the place and takes the words from
  the file. A quotation that is not found stays in the text font (`AyahText.forTextFont`). The font draws the ring around the number.
- **Everything else:** `wazaker_naskh.ttf`. `Type.kt` has the sizes; the height of a line grows with the phone's text size.
- Android draws notifications in the phone's own font.
- Numbers are written with Arabic digits through `WaDates`.

## Parts

`WaScreen`, `WaLinkRow`, `WaValueRow`, `WaSwitchRow`, `WaRadioRow`, `WaCheckRow`, `WaSegments`, `WaTabs`, `WaChip`, `WaSearchField`, `WaRing`,
`WaHint`, `SectionHeader`, `WaCard` (a part of a page with a line under it, not a box). A touch area is at least 48 dp. The icons are
the thin lines of `WaIcons`. The side of a page is 24 dp (`WaTheme.spacing.screenGutter`).
