# V1-07 — Today (اليوم) restructure

- **Epic:** V1 · **Priority:** P0 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-02, V1-08 · **Est:** L
- See HANDOFF §3, §6 (the 9-flow combine warning).

## Why
Simplify Today to the approved order; drop the productivity dashboard and Protected-Day
banner; keep the daily ayah + Hijri line already present.

## Scope (code-level) — new Today order
1. Greeting + Gregorian + **Hijri line (done, V1-00)**.
2. **آية اليوم** — keep existing `AyahCard` (bookmark + اقرأ في السياق). When the in-app
   Quran reader exists (V1-10), make اقرأ في السياق open it at the verse instead of quran.com.
3. **حديث اليوم** — new `HadithOfDayCard`: Arabic text, source, grade (only if supplied),
   concise explanation (only if an approved one exists), "اقرأ الحديث كاملًا" → Hadith
   screen (V1-09). Honest empty state until a hadith source exists. 🔶
4. **غايتنا كلنا** — permanent static card: «غايتنا كلنا الاستعداد للآخرة والسعي لدخول
   الجنة.» No editor, no rotation, not the old My Purpose.
5. **تذكير اليوم** — rotating editorial reminder from the existing 100 `SentenceCatalog`
   via `SentenceRotation`; persist rotation index (reuse reminder rotation state or a small
   DataStore key) so restart doesn't repeat; label clearly as تذكير (not Quran/hadith).
6. **حاسب نفسك** — self-accountability (V1-08): 5 prayers (هل صليت الصلاة في وقتها؟, explicit
   check, never auto) + ورد الأذكار/أذكار الصباح/أذكار المساء/أذكار النوم/القرآن checkboxes.
   Persist per local day; new day = fresh records; history preserved.
- **Remove from Today:** Protected-Day card/banner, "تذكّر لماذا بدأت" life-purpose card,
  "هدف اليوم"/next-steps/schedule/needs cards (those belong to the removed Purpose/Time IA).
  Delete the corresponding `item{}` blocks in `TodayScreen.kt` and the now-unused state in
  `TodayViewModel.kt` — but keep the underlying repositories/data (V1-14 governs removal).
- `TodayViewModel`: it is a 9-flow `combine`. Remove purpose/task/protectedday inputs you no
  longer render; add daily-accountability (V1-08) + daily-hadith inputs. Re-index the
  `values[n]` casts carefully, or refactor into typed nested combines.

## DB
Uses V1-08 (accountability) + V1-09 (hadith). No new tables here.

## Acceptance
- [ ] Today shows exactly the 6 sections in order; no productivity dashboard; no protected
      banner; prayers/adhkar persist per day and never auto-complete; reminder rotates +
      survives restart. 🔶 Daily hadith shows empty state until a source exists.

## Work Log
- (empty)
