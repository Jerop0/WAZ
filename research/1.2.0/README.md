# WaZaker 1.2.0 pack: the Quran

Give `PROMPT.md` to Claude on the VPS. Everything else is what it needs.

The Mushaf page is our own: خط «حفص», the text and two PNGs. Picture 3 is the approved look. No page pictures, no printed-page files, nothing to download.

| Folder | What | From, and under what terms |
|---|---|---|
| `design/screens` | 13 pictures: the Quran screens, the القرآن tab and the new home | ours |
| `design/source` | the same screens with sizes, colours and texts (`__QURAN__` = Hafs font, `__NASKH__` = our text font, `__ORN__` = `ornaments`) | ours |
| `design/colors_quran.json` | paper, night and home colours | ours |
| `fonts/Hafs_20.ttf` | خط «حفص», version 20, unmodified | King Fahd Complex; free to use and distribute, not to change |
| `quran/quran_hafs20.json` | the Complex's text made for that font, 6,236 ayat | `Quran_text.csv` in https://quranenc.com/downloads/assets/Hafs_20.zip, only put in JSON |
| `quran/mushaf_lines.json` | where every line of the 604 pages starts, 1441 print | the line tables of github.com/quran-ws/quran-engine, data-v0.9.0 |
| `quran/surah_titles.json` | the 114 titles with full tashkeel | github.com/DigitalKhatt/digitalkhatt.org, MIT |
| `quran/check_lines.py` | the size rule, tried on all 8,820 lines | ours |
| `quran/tajweed.json.gz` | tajweed colours for this text | github.com/quran-ws/quran-tajweed, dar-al-maarifa, CC BY 4.0 |
| `quran/roots.json.gz` | root -> places (1,651 roots) | Quranic Arabic Corpus, corrected by github.com/mustafa0x/quran-morphology |
| `quran/surah_works.json`, `surah_api_openapi.json` | the books and calls of the «سورة» public API | dev.surahapp.com |
| `quran/display_rules.py` | only for old text parts that cannot be found in the new text | ours |
| `ornaments` | surah title, page frame and a small repeating strip of المصحف الممتاز, as PNG and WebP | King Fahd Complex, through github.com/quran-ws/quran-assets; all use allowed except printing in Saudi Arabia |
| `voices` | the time of every word for 11 recitations | github.com/cpfair/quran-align, CC BY 4.0, reshaped |

What goes inside the app is about 1.5 MB together (one voice's times, not all eleven).

## A message to مركز تفسير (info@tafsir.net), to send if you like

السلام عليكم ورحمة الله وبركاته،
نحن فريق تطبيق «وَذَكِّر»، تطبيق مجاني للنية والذكر والقرآن. نود عرض المختصر والسعدي وابن كثير والإعراب وغيرها داخل التطبيق من واجهتكم
البرمجية العامة، كما هي دون أي تغيير، مع ذكر اسم الكتاب واسم مركز تفسير مع كل نص، وحفظها على خادمنا حتى لا نثقل على خادمكم.
هل تأذنون لنا بذلك؟ وهل يمكن إتاحة «معاني المفردات» و«مقاصد السور» في الواجهة؟
جزاكم الله خيرًا.
