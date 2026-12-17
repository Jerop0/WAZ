# Hadith and dhikr evidence (2026-12-17)

Scope: workstream 5. Totals, rules and findings: `docs/HISN_AL_MUSLIM_AUDIT.md`, sections 4 to 7.

## Work Log
- 14 virtues added, each with a second source; tool `tools/build_adhkar_benefits.py` refuses a record without one.
- 194 editorial meanings (`tools/build_adhkar_meanings.py`), tied to the text by hash and labelled as not reviewed.
- Exact ayat for 15 adhkar (`tools/build_adhkar_quran_refs.py`), matched with the bundled Tanzil text.
- «لم يتم التحقق من الدرجة» restored, inside the one-line source note.
- `HadithProvenance.missingEvidence`: VERIFIED now needs number, grade, grader, reference, reviewer and date.
- Tests: text fingerprints, hashes, references, second sources, and the stricter hadith gate.
- Counters, favorites, reminders, order and ids unchanged. No Room change.

BLOCKED: scholar review; reuse permission for the book text.
