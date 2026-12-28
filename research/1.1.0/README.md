# Research pack for version 1.1.0

Made outside the app on 2026-12-28 for Claude on the VPS. Nothing here is code of the app.

## hadith/

- `hadith_80.json`: 40 from Sahih al-Bukhari, and 40 on good character (15), dhikr (13) and death (12), from Bukhari and Muslim.
  The Arabic text was cut without a change from the text of hdith.com. `number` is the well-known number (Fath al-Bari for
  Bukhari, Abd al-Baqi for Muslim). `chainNote` is empty in all 80: no narrator there is graded weak by Ibn Hajar on that site.
  `url` is for checking only and never appears in the app.
- `types.json`: definitions of the kinds of hadith, quoted from Ibn Hajar and Ibn al-Salah, with the chapter they come from.
- `app_references.json`: the check of the hadith references that version 1.0.2 already shows.

hdith.com API: https://hdith.com/api/v1 (OpenAPI: https://hdith.com/api/v1/openapi.json, MCP: https://hdith.com/mcp). No key.
120 requests a minute and 10,000 a day; 30 a minute for `/hadiths/check`. Books: 1 Bukhari, 2 Muslim, 3 Abu Dawud, 4 Tirmidhi,
5 Nasa'i, 6 Ibn Majah, 70 Ibn al-Salah, 71 Ibn Hajar. It asks to be named with a link, and forbids storing the Dorar gradings.

**The trap:** the field `number` is the site's own numbering. The well-known number stands at the start of `text`:
Bukhari is "site number, well-known number", Muslim is "well-known number, site number".

## sounds/

- `wa_hudoo`, `wa_qatra`, `wa_naseem`, `wa_noor`: four calm tones, original, made by `make_tones.py`. No licence needed. Loudest
  moment about -22 to -25 LUFS; the present `wa_chime.ogg` reaches about -6.5 LUFS, which is why it disturbs people.
- `wa_takbir.ogg`: the first two takbirs of the app's own general Adhan (Islamic Center Malmö, CC BY 3.0; 0 to 9.9 s, quieter,
  faded). It needs the same credit as that recording. Cut by measuring the pauses; a person must listen before release.

## logo/

Six ideas as SVG, `all_six.png` side by side with small sizes, and `make_logos.py`. Letter shapes come from Scheherazade New (SIL OFL).

## Fonts (checked with the app's own Quran text on 2026-12-28)

| Font | Address | SHA-256 | Quran signs missing |
|---|---|---|---|
| Cairo (SIL OFL) | https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/Cairo%5Bslnt,wght%5D.ttf | 667c987182391c91f4e57a2f455b1794fb5e3ee6ca4ef3383e86bb690fa9c964 | 20: never for ayat |
| Scheherazade New (SIL OFL) | https://raw.githubusercontent.com/google/fonts/main/ofl/scheherazadenew/ScheherazadeNew-Regular.ttf | 794bac8dc9e83d1d620bc471ea694f5f31d0965ce8006490a79dfc51a2d283b3 | 0 |
| Amiri Quran, used now (SIL OFL) | https://raw.githubusercontent.com/google/fonts/main/ofl/amiriquran/AmiriQuran-Regular.ttf | e2a47644762d16bdfb6d33e0d8db8c6ff30beae84150ef5a705316bbd829455c | 0 |

The licence texts are `OFL.txt` in the same folders. The King Fahd Complex font is not free to redistribute, so it was left out.
