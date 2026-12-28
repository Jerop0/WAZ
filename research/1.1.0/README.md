# WaZaker 1.1.0: files

| Folder | What it is |
|---|---|
| `PROMPT.md` | the full instructions |
| `fonts/madina_quran.ttf` | for ayat only. DigitalKhatt "New Madina", untouched, SIL OFL 1.1 |
| `fonts/wazaker_naskh.ttf` | for all other text. Made by `make_naskh.py` from the Madina font: a wider word space, and numbers, punctuation and Latin letters from Scheherazade New (SIL OFL 1.1). The final ya has no dots, as in the mushaf |
| `quran/display_rules.py` | how to write our Quran text for the Madina font; checks all 6,236 ayat |
| `logo/` | the new logo: SVG, PNG, Android drawables, Google Play icon and feature graphic |
| `design/screens`, `design/source`, `design/colors.json` | the new screens, their HTML with exact sizes, and the colours. The API answers in HadithCheck are placeholders on purpose |
| `hadith/hadith_80.json` | the 80 hadiths, cut without a change from hdith.com. `number` is the well-known number; `url` is for checking and never shown |
| `hadith/types.json` | definitions of the kinds of hadith, from Ibn Hajar and Ibn al-Salah |
| `hadith/app_references.json` | the check of the 177 references in version 1.0.2 |
| `sounds/wa_hudoo, wa_qatra, wa_naseem, wa_noor` | four calm tones, original, no licence needed (`make_tones.py`) |
| `sounds/wa_takbir.ogg` | first two takbirs of the app's Malmö Adhan, CC BY 3.0, same credit |
| `sounds/adhan_general_2.ogg` | full Adhan for the four prayers other than Fajr. CC0 1.0, by Adam-synagda, https://commons.wikimedia.org/wiki/File:Beautiful_adhan.ogg, brought to -20 LUFS |

Not heard by a person yet: every sound. They were checked by measurement and speech recognition only.

hdith.com: https://hdith.com/api/v1/openapi.json. Books: 1 Bukhari, 2 Muslim, 3 Abu Dawud, 4 Tirmidhi, 5 Nasa'i, 6 Ibn Majah, 70 Ibn al-Salah,
71 Ibn Hajar. Free, no key, 120 requests a minute, 10,000 a day, 30 a minute for `/hadiths/check`.
