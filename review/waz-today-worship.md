# Today: prayer, intention and Wird first (2026-12-17)

Scope: workstream 6. No Room schema change.

## Work Log
- New order on Today: next prayer with the five prayers, one intention, «وردي اليوم», then the ayah, hadith, shared purpose,
  reminder and «حاسب نفسك». Nothing was removed; the five prayer marks moved from «حاسب نفسك» to the prayer card.
- `TodayWorship` (pure), `TodayWorshipViewModel` (reads existing stores only), `TodayWorshipCards`.
- «وردي» and the daily Quran screen had no link anywhere in the app. Today now opens both.
- The user's Quran target was lost every midnight. A new day now starts with the last target the user set, and zero progress.
- Today follows the local day at midnight instead of the day on which the screen was created.
- The reminder card uses the Hereafter half of the 100 sentences, so there is one intention on the page.
- Tests: JVM `TodayWorshipTest`; Compose `TodayWorshipCardsTest` (no city, configured, empty and partial Wird, right to left, 320 dp);
  real SQLite `quranTarget_carriesToTheNextDay_onRealSql`; `CoreFlowsUiTest` follows the new order and one deep link.

The V1 Today has no tasks or schedule section, so there was none to move. DEVICE NOT VERIFIED.
