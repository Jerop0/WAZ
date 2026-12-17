# حصن المسلم — edition, rights and data-quality audit

Updated 2026-12-17. Specification: `docs/sources/Husn_Al_Muslim_Audit_and_Benefit_Guide_AR.docx`
(owner's research guide: 132 chapter headings, each chapter's occasion and meaning, examples of
independently referenced virtues; it does not contain the individual adhkar texts).

## 1. Current implementation (audited in source)

| Area | Finding |
|---|---|
| Storage | Bundled assets, no Room: `assets/adhkar/hisn_full.json` (132 chapters, 267 adhkar), `adhkar.json` (5 daily sections, 60 items, each with its Hisn `ref`), `benefits.json` (25 virtue records on 22 adhkar), `meanings.json` (194 editorial meanings), `quran_refs.json` (15 adhkar with exact ayat). Fully offline. |
| User state | Per-day counters in DataStore `adhkar_progress`, keyed `sectionId:index`; no favorites; reminder toggles/times in their own prefs. No Room schema touches adhkar, so no migration is needed for this work. |
| Text source | Built by `tools/build_hisn_full.py` from the hisnmuslim.com API (`/api/ar/husn_ar.json` + per-chapter files), cross-checked against the rn0x/Adhkar-json transcription (same text without diacritics, same counts). |
| Order | **Defect, fixed:** chapters were stored in the API index order (27, 28, 1, 6…15, 2…5, 16…). Now 1..132 as in the book (asset + defensive sort in `AzkarRepository.fullChapters`). |
| Search | **Defect, fixed:** titles 47, 84, 85 and 16 adhkar texts contain Arabic presentation-form glyphs from the source (e.g. «اﻟﻤﺠلس»), so typed queries did not match. Search now applies NFKC before comparing; the stored text is unchanged. |
| Explanation | Was missing. Now every chapter (and the 5 daily sections through their book chapter) shows «المعنى والفائدة» with its occasion, labelled as the guide's explanation, not book text or hadith. |
| Grade | Every dhikr without a verified record shows «لم يتم التحقق من الدرجة» in its source line (commit `1a5db52` had removed it; restored 2026-12-17). Quran-only adhkar show their ayat instead, e.g. «نص قرآني (البقرة: 255)». |
| Not yet built | Narrator, grade and grader for the 240 adhkar still in the review queue. Favorites and chapter navigation exist since 2026-12-08. |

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

## 4. Totals on 2026-12-17

Produced by `tools/build_religious_review_queue.py` from the shipped assets.

| Item | Count |
|---|---:|
| Chapters / adhkar | 132 / 267 |
| Chapter explanations («المعنى والفائدة», owner's guide) | 132 |
| Per-dhikr «المعنى» (editorial, **not reviewed by a scholar**) | 194 |
| Adhkar with a verified virtue text | 22 (25 records); 20 of them confirmed in two sources |
| Quran-only adhkar matched to exact ayat | 5, plus 2 that also have a verified virtue |
| Adhkar still unverified | 240 |
| Hadith records: reviewed and verified / unverified | 0 / 82 |
| Hadith with a separately cited parallel narration | 23 |

**What «verified virtue» means here:** the quoted Arabic is found word for word under the stated number in the
collection's text, the narration names this dhikr, its time and its count, and (for 20 of 22) the HadeethEnc
encyclopedia lists the same narration as sahih. It is a text check, **not** a scholar's review. No record names a
reviewer, because nobody has signed one.

**What «المعنى» means here:** a one-sentence paraphrase of the dhikr's words, written for the app. It quotes no hadith,
states no reward and gives no ruling. The app prints «شرح تحريري مبسّط للألفاظ، لم يُراجَع علميًا بعد، وليس من نص الكتاب ولا
حديثًا» under each one. If the dhikr's text changes, its meaning disappears (`textHash`).

## 5. The eight held reward statements

| Chapter | Result |
|---:|---|
| 9 | Not added. Muslim 234 read; a second source is still needed |
| 15 | Added on dhikr 26 (Tirmidhi 212) |
| 28 | Already on dhikr 100 and 101 |
| 50 | Not added. The bundled text is a different narration from Muslim 2568 |
| 81 | Added on dhikr 192 (Bukhari 6388) |
| 88 | Added on dhikr 199 (Muslim 809) |
| 129 | Already on dhikr 79 |
| 130 | Tasbih added on dhikr 254 (Muslim 2691); tahlil already on dhikr 93 |

Also added: dhikr 16, 23, 25, 94, 154, 216, 256, 257, 258 and 261.

## 6. Review queue

- `docs/content-review/adhkar_review_queue.csv`: all 267, daily adhkar first, with what is missing and any finding.
- `docs/content-review/hadith_review_queue.csv`: all 82, with the takhrij printed in the record's own text.

Findings a reviewer should start with: the count of three on dhikr 97, one word in dhikr 224, and the source of
dhikr 149 and 219.

## 7. Remaining actions, in order

1. Owner: reuse permission, or a decision on the text already bundled (section 2). **Still blocked.**
2. A qualified reviewer signs the 194 meanings and the 22 virtues (name and date go into the assets).
3. Word-by-word comparison of the 267 texts with the IslamHouse edition.
4. Work through the queue: source, number, grade and grader for the 240 adhkar and the 82 hadith.
