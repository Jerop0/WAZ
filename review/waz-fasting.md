# Voluntary fasting (2026-12-17)

## Work Log
- Pure rules: `feature/fasting/domain` (calendar with regional Ramadan dates, Hijri adjustment, Eid, Tashreeq, the two days before
  Ramadan; reminder plan; Egyptian-Arabic messages, tips and intentions).
- 19 narrations in `assets/fasting/sources.json`, built by `tools/build_fasting_sources.py`: verbatim from Bukhari, Muslim or
  al-Tirmidhi and confirmed by a HadeethEnc entry. Muslim 1162 «ذاك يوم ولدت فيه» left out: no second source found.
- Reminders: the evening before (after Isha, or 21:30), with «ناوي أصوم» and «ليس الآن» actions; and, only for a day the user
  said they will fast, before Fajr (optional), after Dhuhr and before Maghrib. Own channel; delivery log family `FASTING`.
- The Isha follow-up no longer appends a fasting line (it duplicated the new reminder and ignored regional Ramadan dates).
- Today card with «ناوي أصوم / ذكّرني / فوائد الصيام / ليس الآن»; guide screen «الصيام» with the three settings.
- Tests: `FastingTest`.

DEVICE NOT VERIFIED. Scholar review of the selection and wording pending.
