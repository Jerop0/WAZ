# EPIC-E12 — Rescue My Day + daily review + usage insights  (Phase 4)

**Status:** 🧩 epic. **Depends on:** EPIC-E07, EPIC-E06.

## Goal
Help someone who lost the day to the phone reclaim what remains — gently, no shame.

## Scope
- **Rescue My Day:** when priorities are incomplete late in the day, show "لم ينتهِ
  يومك بعد — اختر شيئاً واحداً يهم" with options sized to remaining free time
  (5/10/15/20/30 min → verses / short lesson / important task / reading / long-term
  goal). Fit to the user's actual remaining availability (E06).
- **Daily review:** planned vs completed vs incomplete; screen time + unlock count +
  time-in-apps (only with granted `UsageStatsManager` permission); time on meaningful
  activities. User classifies time (work/worship/learning/family/leisure/other). Do NOT
  auto-label social/rest as wasted.
- **Reclaim time:** gentle "you could reclaim 20 min tomorrow" → allocate to an activity.
  Respect rest/sleep/family/permissible recreation. Never shame/anxiety.

## Android tech
`UsageStatsManager` (PACKAGE_USAGE_STATS — special access, explain + send to Settings),
WorkManager for end-of-day summary.

## Acceptance
Remaining-time recommendations are accurate to the schedule; daily summary correct;
no false "wasted time" assumptions; respectful tone; permission-gated stats degrade
gracefully. Pure comparison/recommendation logic unit-tested.
