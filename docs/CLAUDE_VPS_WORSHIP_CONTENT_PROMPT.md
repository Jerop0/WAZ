# WaZaker — Phase 1: researched Islamic content and smarter worship notifications

Claude, you are running on the owner's VPS, where you have full internet access. Implement this
in the existing Jerop0/WAZ repository and its WaZaker deployment. Talk to Mostafa in Egyptian Arabic.
Write code, comments and commit messages in English. A plan or documentation alone does not
complete this task: research the sources, write the content files, build the integrations, test them
and report the results.

The goal is to help the user understand their worship, not to add another app that only announces
prayer times. Each notification should teach something useful even if the user never opens the app.
Keep the first library small and well researched. Quality, authenticity and practical benefit matter
more than quantity.

## 0. Ground rules (non-negotiable)

- Read AGENTS.md, START_HERE.md, CONTRIBUTING.md, `.agents/skills/waz-android-engineering/SKILL.md`,
  docs/CONTENT_ACCURACY.md, docs/CONTENT_AND_NOTIFICATION_POLICY.md, docs/HISN_AL_MUSLIM_AUDIT.md,
  docs/REMINDER_REFERENCE_MAPPING.md, docs/HANDOFF_OPENCODE.md, docs/PROGRESS.md and
  progress/TASK-worship-publishing.md. Verify what they say against the source code.
- Fetch main and check for concurrent work. Preserve every local and remote change. Never use reset,
  clean, stash, force-push or destructive migrations. Claim the task by moving a task file from tasks/
  to progress/, and log scope, files, decisions and actual verification in its Work Log.
- Never invent or misattribute Quran, hadith, tafsir, rulings, rewards, repetition counts or virtues.
  Do not generate religious content from memory. Every religious claim needs a source you opened and
  checked during this session.
- Classify each record as exactly one of: `quran`, `hadith`, `scholarly_explanation`,
  `educational_reflection`, `suggested_intention` or `practical_advice`. Never present a reflection
  as a hadith or as a confirmed ruling.
- Everything you write starts as `review_status: "pending"` and `enabled: false`. You cannot approve
  religious content. Only a named human reviewer can approve it. Unreviewed content must never reach
  real users.

## 1. Audit first (already found in the cloud session; confirm it)

Reuse these. Do not rebuild them.

- **Backend:** migration `006_worship_library.sql` (`worship_library`: kind names/intentions/slots,
  label, detail, reference_text, context_key, post_ids, enabled, version), `src/WorshipLibrary.php`
  (admin save with optimistic version check, published snapshot with schema 1, bulk archive with
  stamp checks), `Dashboard.php`, `ContentService.php`, `Portability.php` and `bin/import.php`/`export.php`.
  Tests live in `backend/tests/run.php`. Check which migrations the VPS has applied and which release
  is running (read-only) before changing anything.
- **Android snapshot:** `feature/worship/data/WorshipCatalog.kt` (atomic cache, ETag,
  `PublishedWorship.intention()`/`name()`, `dailyPick`).
- **Notifications:** `feature/prayer/data/PrayerReminder.kt` (`PrayerNotifier.show`, pre-prayer and
  +20 minute follow-up, BigTextStyle), `feature/prayer/domain/PrayerContextContent.kt` (7 hard-coded
  intentions, post-prayer lines, title/lead), `core/notifications/DivineNames.kt` (8 local names plus
  keyword matching), `AdhanReminder.kt`, `feature/reminder/*` (rotation, history, quiet hours, boot,
  time-zone and exact-alarm receivers), `feature/today/domain/TodayWorship.kt` (sunrise and
  night-time calculations from the last commit), and `feature/worship/ui/WorshipHubScreen.kt` (عبادتي).
  `advanceMinutes` is currently a slider in `PrayerTrackerScreen.kt`.
- **Verified bundled assets:** `assets/quran/quran_uthmani.json` (Tanzil Uthmani/Hafs, verbatim, see
  NOTICE.txt), `assets/adhkar/hisn_full.json` (132 Hisn al-Muslim chapters, including 16–25 prayer
  stages, 27 morning/evening, 28 sleep, 32–33 Witr), `adhkar.json`, `meanings.json` and `benefits.json`
  (hadith already cross-checked against hadeethenc, `verification: VERIFIED`), `hadith/hadith.json`
  (Nawawi 40 and the 40 Qudsi hadith), `prayer_learning/lessons.json` (Hanbali conditions and pillars),
  and docs/content-review/*.csv.
- Produce a short coverage table that maps each content source to its editor, public payload,
  Android consumer and fallback. Then fill the gaps.

## 2. Research (use your browser and web tools)

Open and check each source yourself. Preferred order:

1. Quran: take the text **only** from the bundled `quran_uthmani.json`, by surah:ayah. Never type
   verses by hand. Cross-check against quran.com when needed.
2. Hadith: dorar.net (الموسوعة الحديثية, with the grade and the grader), sunnah.com and
   hadeethenc.com. For exact Arabic matn by number you may use the public-domain
   `github.com/fawazahmed0/hadith-api` editions (ara-bukhari, ara-muslim, ara-abudawud,
   ara-tirmidhi, ara-nasai, ara-ibnmajah; the English editions carry Albani/Arnaut grades). Record the
   collection, number, narrator, grade, grader and URL. Accept only sahih or hasan hadith. Put weak or
   disputed reports in the report and never in content.
3. Tafsir: al-Sa'di, Ibn Kathir and al-Tabari (for example from quran.ksu.edu.sa/tafseer or
   tafsir.app). Quote briefly and cite the surah:ayah being explained.
4. Ibn al-Qayyim (الوابل الصيب، أسرار الصلاة، مدارج السالكين) and recognized commentaries on the names
   of Allah (such as al-Sa'di's تفسير أسماء الله الحسنى, شرح الأسماء الحسنى للقحطاني/الرضواني, and
   al-Uthaymeen's القواعد المثلى). Verify every attribution: book, chapter or section, and a URL to
   an edition such as shamela.ws or islamweb. If you cannot verify a quote, paraphrase it as an
   `educational_reflection` with no attribution.
5. Rulings on Duha, the prohibited time at sunrise, Witr, the Rawatib and night prayer: islamqa.info
   and binbaz.org.sa / binothaimeen.net fatwas. Document any differences between scholars and do not
   pick one silently.

## 3. Content library (`content/ar/`)

Create these files: `allah_names.json`, `allah_names_posts.json`, `prayer_intentions.json`,
`prayer_preparation.json`, `prayer_meanings.json`, `prayer_khushu.json`, `prayer_benefits.json`,
`prayer_adhkar.json`, `morning_adhkar.json`, `evening_adhkar.json`, `sleep_adhkar.json`,
`work_intentions.json`, `daily_intentions.json`, `sunrise_duha.json`, `night_prayer.json`, `witr.json`,
`sunnah_prayers.json`, `general_posts.json`, `notification_templates.json` and `notification_pools.json`.
Also write `SOURCES.md`, `CONTENT_REVIEW.md`, `IMPORT_GUIDE.md` and `RESEARCH_REPORT.md`, plus a JSON
Schema and a validator script (wired into CI) that rejects missing sources, an unknown `content_type`,
broken `related_*` IDs, a Quran text that differs from the bundled Tanzil text, and any
`enabled: true` without `review_status: "approved"`.

Each record should have at least: `id`, `language`, `category`, `content_type`, `title`,
`notification_short` (about 90 Arabic characters or fewer, so it is useful collapsed),
`notification_expanded`, `full_post`, `practical_action`, `related_intentions`,
`related_allah_names`, `related_posts`, `related_prayer_stages`, `eligible_notification_events`
(fajr, dhuhr, asr, maghrib, isha, before_prayer, after_prayer, sunrise, duha, night, last_third,
witr, sleep, wake, work, study, daily…), `sources[]` (type, title, ref, url, grade, grader, accessed),
`authenticity`, `review_status`, `reviewer`, `reviewed_at` and `enabled`. Adhkar also need
`arabic_text`, `meaning`, `count` (only where established; otherwise null with a note), `occasion`
and `narration_note` when wordings differ. Do not merge different narrations into one text. Build
adhkar from the existing Hisn assets and reuse their IDs.

These targets are ceilings, not quotas. Do not pad with weak or repetitive content:

- Names of Allah: 30 names with evidence and 60 posts. Each name gets: simple meaning, detailed meaning,
  Quran or sahih Sunnah evidence, how to worship Allah through it, its effect on our lives, and its
  link to prayer, supplication and daily work. Add a supplication marked `ma'thur` with its source, or
  `content_authored`. Add at least two posts and several short variations. Do not treat any popular
  list of 99 names as authenticated. Candidates: الرحمن الرحيم الملك القدوس السلام العزيز الخالق
  الغفار الغفور الوهاب الرزاق الفتاح العليم السميع البصير اللطيف الخبير الحليم العظيم الشكور الكريم
  الرقيب المجيب الودود الحكيم الحي القيوم التواب العفو النصير. Upgrade the 8 names in DivineNames.kt
  through this library and keep them as the offline fallback.
- Prayer: 25 intentions, 25 preparation items, 40 meanings, 25 on khushu and 20 on its virtues.
  Cover every stage: wudu, facing the qibla, intention and sincerity, takbirat al-ihram, the opening
  supplication, isti'adha and basmala, al-Fatiha verse by verse, ruku' and سبحان ربي العظيم, سمع الله
  لمن حمده, sujud and سبحان ربي الأعلى, supplication in sujud, sitting between the two prostrations,
  the tashahhud, salawat, the supplication before taslim, taslim, istighfar afterwards, keeping
  focus, handling a wandering mind, and the difference between performing the prayer and being
  present in it. "أسرار الصلاة" means established meanings and lessons, never hidden or mystical
  claims.
- Adhkar: verified collections after prayer, morning, evening, sleep and waking, plus entering and
  leaving home, food, travel, istighfar and tasbih/tahmid/tahlil/takbir.
- Intentions: 20 for work and 30 for daily habits (eating, sleeping, waking, study, work, sport, rest,
  visiting parents, helping others, raising children, family needs, travel, cleaning, learning a
  skill, using time, colleagues). Explain that intention lives in the heart, and never require saying
  a formula aloud. Do not promise a specific reward without evidence.
- Sunrise and Duha: 20. Night prayer: 30. Witr and the Rawatib: 15. General faith posts: 15.

Also produce: a consolidated Excel workbook (one sheet per category plus a review sheet) for
reviewing and editing, a readable Arabic Markdown file of all content, a single importable JSON package
for the dashboard, and a report of what is verified, pending, disputed and rejected.

## 4. Notification design

- Collapsed: title plus one short, standalone line. Expanded (BigTextStyle): up to about 4 coherent
  lines. **Never** show grades, URLs, book or page numbers, or "open the app" in a notification.
  Sources appear only in the full post and the dashboard.
- A prayer notification can combine: the announcement, an intention, preparation, a benefit, a related
  name of Allah, a meaning of a prayer stage, and a practical action. It must not show all of them
  when collapsed. Prefer predefined editorial combinations (`notification_templates.json`: slots
  such as {prayer} {minutes} {intention} {name} {meaning} {action}, with safe Arabic number and
  plural handling; never execute template code) over random concatenation. Only combine items that
  share a topic or event.
- Use the editorial style of the owner's examples. For Fajr: «حان وقت صلاة الفجر», a line about
  starting the day in obedience, «تذكر أن الله هو الرزاق…», and in the expanded view «استشعر عند قول
  الله أكبر…». Dhuhr, Asr, Maghrib and Isha follow the same style. Verify every claim before approval.
- Pre-prayer preparation: options of 5, 10, 15 or 30 minutes, or disabled. Not everything is enabled
  by default. Replace or adapt the slider without breaking the saved preference: migrate it to the
  nearest option.
- Sunrise and Duha: never announce Duha at sunrise. Use the existing prayer-time calculation, with a
  documented and configurable start after sunrise (default about 15 minutes, with the reasoning and
  sources recorded) and an end before Dhuhr (default about 10 minutes before zawal). Document the
  scholarly differences.
- Night: compute the last third from the actual Maghrib-to-next-Fajr interval, not a fixed midnight.
  Support reminders before sleep, for Witr, for night prayer, for the last third and at a custom time.
  Respect quiet hours and user preferences.
- Work and study: configurable times and weekdays. Each notification combines an intention, a reminder,
  a name of Allah and practical advice, with a different coherent combination each day.

## 5. Selection engine (pure Kotlin under `feature/*/domain`, JVM tests)

Requirements: the content is relevant to the event; nothing repeats until the eligible pool is used up;
there is a cooldown per name and per intention; manually selected items and editorial combinations
come first, then a random pick from approved pools; disabled or unapproved content is never selected;
local history is bounded; scheduling works offline from cached or bundled content; and the result is
deterministic and testable. Show the user approved content only. If the library is not yet approved,
fall back safely to the current behavior.

## 6. Dashboard and backend

Extend the existing Arabic RTL dashboard instead of starting a new one. Manage names, intentions, posts,
hadith, adhkar, preparation, meanings, virtues, Duha, night prayer, Witr, templates, pools and links.
Support create, edit, rewrite, delete (soft), bulk select and select-all, bulk enable/disable,
import/export with dry run, sources and grades, review status and reviewer, and collapsed, expanded and
full-post previews. Support assigning content to categories and events, and both manual and random
selection: the admin can choose exactly which item appears in a given notification. Imported content
never publishes automatically. Add a new numbered, non-destructive migration (007+). The public snapshot
returns approved, enabled content only, in a separately versioned endpoint or schema so older clients
do not break. Enforce roles and CSRF, with tests in `backend/tests/run.php`.

## 7. Android (عبادتي)

Organize عبادتي around: the five prayers, morning and evening adhkar, sunrise and Duha, the Rawatib,
night prayer, Witr, intentions and the names of Allah. Show full-content feeds by category, with optional
slides. Tapping a notification opens the matching full post with its explanation, sources and grade.
When a notification combines several items, give access to all of them. Follow the Atlantic Fresh tokens
and the `Wa*` components. Respect notification permission, exact-alarm limits, battery optimization,
time-zone changes, reboot and user preferences. Do not break the Adhan, the post-prayer follow-up,
fasting or the existing reminder IDs and channels. Any Room change needs exported schemas, a version
bump, a non-destructive migration and a real-SQLite migration test.

## 8. Verification and delivery

Run: the content validator, backend tests, lint, JVM tests (selection, rotation, last third, Duha window,
preparation options), emulator tests and assembleDebug, using the repository's Gradle wrapper. Push
focused commits to main and monitor GitHub Actions through the final SHA. Report build, unit, emulator
and real-device evidence separately, and never claim a device-only behavior works without testing it on
a phone. Before any production change on the VPS: take a fresh backup, keep a rollback path, and do not
publish unreviewed content to real users.

Send Mostafa an Arabic report with: actual counts per category, the sources researched, the content
awaiting human review (verified, pending, disputed, rejected), database, dashboard and Android changes,
a notification example for each event (the five prayers, preparation, after prayer, sunrise, Duha, night,
last third, Witr, sleep, work), test results, a link to the debug APK and its build status, and the
remaining limitations. If you lack access, credentials or a reviewer, finish the work that does not
depend on them and report the exact blocker. Do not stop at a plan.
