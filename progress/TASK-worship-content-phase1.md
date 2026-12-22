# Phase 1 — researched worship content and smarter worship notifications

Source request: `docs/CLAUDE_VPS_WORSHIP_CONTENT_PROMPT.md` (owner's Phase 1 request). Claimed on the VPS
on 2026-12-21.

## Scope

Research and source a small Arabic worship library under `content/ar/` (all records `pending`,
`enabled: false`), a schema and validator wired into CI, the editorial catalog extended to hold it,
a pure Kotlin selection engine, and the عبادتي / prayer-notification integration. Approval of religious
content is out of scope for the agent: only a named human reviewer can approve.

## Owner decision (2026-12-21)

Local `main` carried an unpushed commit `828d31e` (editorial catalog: templates, intentions, names,
benefits, versions, links, review state, `/api/v1/catalog`) while `origin/main` gained the worship
library (`006_worship_library`). Both used migration number 006. The owner chose to **merge both and
build on the editorial catalog**: the editorial migration became `007_editorial_catalog.sql`, and
`worship_library` remains the published snapshot the app already reads. Neither migration was applied
in production (live release `20261217105525` stops at `005`).

## Audit — coverage table

| Content source | Editor | Public payload | Android consumer | Fallback |
|---|---|---|---|---|
| Worship library (names / intentions / slots) | `/admin/<page>` via `WorshipLibrary::PAGES` | `/api/v1/worship` (schema 1, published + enabled) | `WorshipCatalog.kt` (ETag, atomic cache, `dailyPick`) | bundled/hard-coded texts |
| Editorial catalog (template / intention / name / benefit) | `/admin/e/<kind>` (`EditorialDashboard.php`) | `/api/v1/catalog` (published only, ETag) | **none yet** | — |
| Names of Allah (8) | editorial `name` (bundled import) | `/api/v1/catalog` | `core/notifications/DivineNames.kt` (hard-coded, keyword match) | hard-coded 8 |
| Prayer intentions (7) + post-prayer lines | editorial `intention` (bundled import) | `/api/v1/catalog` | `feature/prayer/domain/PrayerContextContent.kt` (hard-coded) | hard-coded |
| Prayer notifications | — | — | `PrayerReminder.kt` (`PrayerNotifier.show`, pre-prayer, +20 min follow-up, BigTextStyle), `AdhanReminder.kt` | — |
| Quran text | none (bundled, verbatim Tanzil Uthmani) | — | `assets/quran/quran_uthmani.json` | bundled |
| Hisn al-Muslim (132 chapters) | none | — | `assets/adhkar/hisn_full.json`, `adhkar.json` | bundled |
| Adhkar benefits / meanings (hadeethenc-checked) | none | — | `assets/adhkar/benefits.json`, `meanings.json` | bundled |
| Hadith (Nawawi 40, Qudsi 40) | `/admin/hadith` | `/api/v1/changes` | `assets/hadith/hadith.json` + sync | bundled |
| Posts | `/admin` | `/api/v1/changes` | Room + sync | bundled seed |

Gaps: no prayer meanings / khushu / preparation / Duha / night / Witr / Rawatib libraries; no
notification pools; editorial catalog not consumed by Android; pre-prayer advance is a slider.

## Source reachability (from this VPS, 2026-12-21)

Reachable: hadeethenc.com, islamqa.info, binbaz.org.sa, shamela.ws, tafsir.app, quran.ksu.edu.sa,
`fawazahmed0/hadith-api` (jsDelivr). Blocked to direct requests (HTTP 403): dorar.net, sunnah.com.

## Work log

- Merged `origin/main` (f3b1be2) into local `main`, resolved Dashboard nav and test reset conflicts,
  renumbered the editorial migration to 007. Backend suite on the test DB: 71 passed, 0 failed.
  Pushed f11aa60.
- Added `tools/content/hadith_source.py`: exact Arabic matn by standard number (Muslim by Abd al-Baqi
  number via hadith-api `arabicnumber`) plus English-edition grades, and diacritic-insensitive search.
  Editions cache in `~/.cache/waz-hadith`, outside the repository. Checked: search for
  «أقرب ما يكون العبد من ربه» returns Muslim 482.
- Content (pending, disabled): 284 records in content/ar built by tools/content/build_worship_content.py
  from tools/content/library; 22 items held in held_for_review.json; 21 pools and 33 notification
  templates (tools/content/build_notifications.py); review package (Excel, Markdown, import JSON,
  SOURCES, CONTENT_REVIEW, RESEARCH_REPORT, IMPORT_GUIDE). Validator in CI (content-validate.yml):
  284 records, 0 errors; a negative run caught all four planted faults.
- Backend: editorial kinds worship/pool/combo (no new table), draft-only import with dry run,
  scholar-review publication gate, GET /api/v1/catalog/worship, dashboard previews/import/bulk.
  Test DB: 75 passed, 0 failed.
- Android: feature/worship/domain (WorshipLibrary, WorshipSelector, WorshipTimes), WorshipLibraryStore
  (catalog cache + debug-only preview asset), PrayerNotifier uses a combination when one exists and
  keeps the old texts otherwise, عبادتي library groups with full feeds and slides, item/bundle screens
  from notifications, preparation options 5/10/15/30 migrating the slider value.
  Local JVM run (kotlinc 2.0.21, outside Gradle): WorshipSelectorTest 11/11. Gradle, lint, emulator and
  device evidence pending CI and a phone.
- CI note: Android CI on 452f837 failed in "Unit tests" on a content-only commit and passed on the
  next commits (67e7525, c4112e5); logs need a token, so the flaky test was not identified.
- GitHub Actions on b0ce283 (run 50894933358): lint, unit tests, assembleDebug, unsigned release bundle
  and emulator tests all passed. Debug APK artifact `wadhakkir-debug-apk` (32 MB) includes the preview
  package. Backend tests (run 50892997753) and content validation passed. Real-device check: not done.
- Production rollout (owner-authorized 2026-12-22): backup /srv/wadhakkir/backups/20261221T211817Z-before-006-007
  (wadhakkir_content dump, SHA256 OK, previous release 20261217105525). First deploy (20261221230002) applied
  006/007 and auto-published 47 bundled items through importBundled; fixed in 36f9c39 (drafts only) and the
  47 were returned to DRAFT (nothing deleted). Second deploy 20261221230710: exit 0, no pending migrations,
  releases kept. php7.4-fpm (socket of the wazaker vhost) reloaded. Worship import: 326 drafts (272 items,
  33 combos, 21 pools), 0 errors. Published editorial items: 0. Public /api/v1/catalog and
  /api/v1/catalog/worship empty. Posts/hadith/topics/manifest identical to the pre-deploy snapshot.
  Dashboard pages and nav verified as admin (read-only). amporia.net 500s predate the rollout (Dec 20-21 logs).
- Worship reminders (owner request 2026-12-22): WorshipReminders (pure: Duha at the middle of its window,
  last third from Maghrib to the next Fajr, night/Witr at the user's time, work on chosen weekdays, quiet
  hours skip), WorshipReminderScheduler/Receiver/Notifier on a new channel `worship_reminders`, family
  WORSHIP in the delivery log, settings screen «تذكيرات العبادات» in عبادتي (all off by default), re-armed by
  NotificationCoordinator and on boot/time/zone changes. Texts from the reviewed catalog (or debug
  preview), otherwise a neutral line with no religious claim. Local JVM run: 18/18. CI and phone pending.
- CI: 61ad567 failed in "Unit tests" (third intermittent failure: 452f837, 61ad567); the same app code
  passed in full on 7e55f37 (run 50929308002: lint, unit tests, assembleDebug, release bundle, emulator).
  CI now names failing unit tests in public annotations, so the next occurrence identifies the test.
  A local Gradle run on the VPS was stopped for low memory (6 GB host shared with production sites);
  Android builds stay in CI.
