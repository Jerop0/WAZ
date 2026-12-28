# TASK 1.2.0: the Quran

Source request: `research/1.2.0/PROMPT.md` (not committed), the version of 2026-12-28 evening: the page is drawn from the Hafs font, the
text and two ornaments; nothing is printed or downloaded.

| No. | Task | Status |
|---|---|---|
| 1 | خط «حفص» for every ayah | DONE in 1.1.0 |
| 2 | The Mushaf page from font, text and PNGs | WRITTEN, not built |
| 3 | The page screen, two pages when the phone is turned | WRITTEN, not built |
| 4 | Small box, then the full box | WRITTEN, not built |
| 5 | Texts: server, sources, cache | WRITTEN, not built |
| 6 | Voices: word, ayah, page, surah | WRITTEN, not built |
| 7 | Memorising and self-test | WRITTEN, waits for CI |
| 8 | Tajweed colours | WRITTEN, not built |
| 9 | Index and search | WRITTEN, waits for CI |
| 10 | Marks: bookmarks, colours, notes | WRITTEN, waits for CI |
| 11 | الختمة and إنجازي | WRITTEN, waits for CI |
| 12 | Sharing | WRITTEN, waits for CI |
| 13 | Pause signs and المراجع | WRITTEN, not built; the meanings wait for the words of the Complex |
| 14 | Dashboard, privacy page, licences | WRITTEN, waits for CI |
| 15 | Tests, pictures, release | TODO |
| 16 | The approved look; the القرآن tab grows | WRITTEN, waits for CI |

## Work log

- 2026-12-28: the page engine (`MushafLayout`, `MushafFit`, `MushafPlanner`), its drawing, the first screen with the small box, and the
  server's store of texts are written and not yet built. The table of rows was checked: 8,820 rows, 114 titles, 112 basmalas, and the six
  ayat that split differently are the ones of the prompt.
- 2026-12-29: everything is wired: Room v30 (`quran_mark`, filled from `quran_bookmark`, which stays), `MushafRoute`, the voices service, the reminder, the dashboard page.
  The 240 quarters were compared with api.alquran.cloud: 239 agree; it puts the one of الحجر at 15:50, the sign of the Complex's text stands at 15:49, and the text rules.
- Open: the meanings of the pause signs are the words of the design and are not yet confirmed from the Complex's printed Mushaf; the terms of the Quranic Arabic Corpus
  are not yet read; 15,566 of 62,488 tajweed rules stand on a mark alone and are named on a touch, not coloured; no English names; the four mark colours need the owner's word.
