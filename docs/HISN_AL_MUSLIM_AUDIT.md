# حصن المسلم — edition, rights and data-quality audit

Updated 2026-12-08. Specification: `docs/sources/Husn_Al_Muslim_Audit_and_Benefit_Guide_AR.docx`
(owner's research guide: 132 chapter headings, each chapter's occasion and meaning, examples of
independently referenced virtues; it does not contain the individual adhkar texts).

## 1. Current implementation (audited in source)

| Area | Finding |
|---|---|
| Storage | Bundled assets, no Room: `assets/adhkar/hisn_full.json` (132 chapters, 267 adhkar), `adhkar.json` (5 daily sections, 60 items, each with its Hisn `ref`), `benefits.json` (11 verified virtue records on 8 adhkar). Fully offline. |
| User state | Per-day counters in DataStore `adhkar_progress`, keyed `sectionId:index`; no favorites; reminder toggles/times in their own prefs. No Room schema touches adhkar, so no migration is needed for this work. |
| Text source | Built by `tools/build_hisn_full.py` from the hisnmuslim.com API (`/api/ar/husn_ar.json` + per-chapter files), cross-checked against the rn0x/Adhkar-json transcription (same text without diacritics, same counts). |
| Order | **Defect, fixed:** chapters were stored in the API index order (27, 28, 1, 6…15, 2…5, 16…). Now 1..132 as in the book (asset + defensive sort in `AzkarRepository.fullChapters`). |
| Search | **Defect, fixed:** titles 47, 84, 85 and 16 adhkar texts contain Arabic presentation-form glyphs from the source (e.g. «اﻟﻤﺠلس»), so typed queries did not match. Search now applies NFKC before comparing; the stored text is unchanged. |
| Explanation | Was missing. Now every chapter (and the 5 daily sections through their book chapter) shows «المعنى والفائدة» with its occasion, labelled as the guide's explanation, not book text or hadith. |
| Grade | Every dhikr without a verified record now shows «لم يتم التحقق من الدرجة» (Quran-only adhkar, 7, show «نص قرآني — لم تُطابق أرقام الآيات بعد» instead). |
| Not yet built | Favorites, previous/next chapter navigation, per-dhikr (not per-chapter) meaning, per-entry narrator/grade/grader records. |

## 2. Edition and reuse permission

| Item | Status |
|---|---|
| Text actually bundled | hisnmuslim.com API: no edition label, no operator named, no rights statement (checked 2026-12-08). |
| Reference edition named by the guide | IslamHouse book 2522, "الطبعة المعتمدة", author د. سعيد بن علي بن وهف القحطاني; files: 1421هـ PDF, 1436هـ PDF, DOCX `ar_Hisn_Almuslim.docx` (2019-05-02), PDF `ar-hisn-998.pdf` (2022-10-10). No publisher field. |
| Permission evidence | **None found.** Neither IslamHouse book 2522 nor hisnmuslim.com states a licence; no IslamHouse terms page was found. The author's introduction (صفر 1409هـ) asks that the book benefit "مَنْ قَرَأَهُ، أَوْ طَبَعَهُ، أَوْ كَانَ سَبَباً فِي نَشْرِهِ" — a supplication, not a licence. The author's site per IslamHouse is binwahaf.com (not checked). |
| Consequence | **BLOCKED for a rights claim.** The 267 texts were already bundled in the APK by `11cd349`; that predates this audit and is left in place pending the owner's decision. Do not describe the library as licensed. Next action: written permission from the author/rights holder (binwahaf.com), or a source with an explicit licence. |

## 3. Edition inventory (bundled text vs the guide)

- Chapters 132 / 132; individual adhkar 267 (numbered 1–267, as the guide's checkpoint). The 298/134
  transcription is not used.
- Repetition counts: verbatim from the source except refs 83, 130, 148 (source REPEAT 1, the dhikr's own
  text says «سبع مرات» / «ثلاث مرات» / «سبع مرات»); five composite adhkar (66, 67, 106, 114, 138) keep the
  source count with a note. Both documented in `tools/build_hisn_full.py`.
- Not yet checked against the IslamHouse DOCX/PDF word by word: that comparison is the remaining
  source-match step (status `needs_source_match` for all 267).
- Chapter titles that differ from the guide (source title kept, not silently corrected):

| # | Bundled (source) | Guide |
|---:|---|---|
| 15 | أذكار الآذان | أذكار الأذان |
| 40 | دعاء من أصابه وسوسة في الإيمان | دعاء من أصابته وسوسة في الإيمان |
| 47 | ﺗﻬنئة المولود له وجوابه (presentation forms) | تهنئة المولود له وجوابه |
| 64 | الدعاء إذا نزل المطر | الدعاء إذا رأى المطر |
| 84 | ما يقال في اﻟﻤﺠلس (presentation forms) | ما يقال في المجلس |
| 85 | كفارة اﻟﻤﺠلس (presentation forms) | كفارة المجلس |
| 104 | الدعاء إذا نزل مترلا في سفر أو غيره (PDF-extraction error for منزلا) | الدعاء إذا نزل منزلاً في سفر أو غيره |
| 111 | دعاء نباح الكلاب بالليل | الدعاء عند سماع نباح الكلاب بالليل |
| 116 | التكبير إذا أتى الركن الأسود | التكبير إذا أتى الحجر الأسود |

## 4. Benefit and virtue status

| Field | Count | Note |
|---|---:|---|
| «المعنى والفائدة» per chapter | 132 / 132 | From the guide, `tools/build_hisn_guide.py`. Chapter-level, not per dhikr. |
| «المعنى والفائدة» per individual dhikr | 0 / 267 | Not written: the guide is chapter-level. |
| Verified «الفضل الوارد» | 8 adhkar (11 records) | `benefits.json`: refs 69, 79, 86, 91, 93, 100, 101, 106; quoted verbatim with collection, number, grade. |
| Grade/narrator verified | 8 adhkar | Same records. The other 259 show «لم يتم التحقق من الدرجة» or the Quran label. |

Reward statements in the guide's chapter notes, cut from the displayed meaning and held for hadith review
(not shown in the app until matched to the narration and to a specific dhikr):

| Chapter | Statement (guide) | Reference given by the guide |
|---:|---|---|
| 9 | فتح أبواب الجنة الثمانية لمن أتم الوضوء وقال الشهادة | Muslim 234a |
| 15 | الدعاء بين الأذان والإقامة لا يرد | Tirmidhi 212 (حسّنه الترمذي) |
| 28 | آية الكرسي عند النوم: حافظ من الله…؛ آخر آيتين من البقرة: كفتاه | Bukhari 2311; 4008, 5040 (already verified per dhikr: 2311 on ref 100, 5009 on ref 101) |
| 50 | عائد المريض في خرفة الجنة حتى يرجع | Muslim 2568a |
| 81 | حفظ الولد من الشيطان بالدعاء قبل الجماع | Bukhari 6388 |
| 88 | أوائل سورة الكهف عصمة من الدجال | Muslim (no number given) |
| 129 | سيد الاستغفار: من أهل الجنة بشرطه | Bukhari 6306 (already verified on ref 79) |
| 130 | التهليل مئة والتسبيح مئة | Muslim 2691 |

## 5. Remaining actions, in order

1. Owner: obtain reuse permission (or decide how to handle the already bundled text).
2. Word-by-word comparison of the 267 texts with the IslamHouse DOCX; record each difference.
3. Verify the eight held statements against their narrations; add each to `benefits.json` only on the
   specific dhikr, wording, count and time the narration names.
4. Per-dhikr «المعنى والفائدة», favorites, previous/next chapter navigation.
