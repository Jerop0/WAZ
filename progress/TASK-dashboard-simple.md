# Dashboard for someone who is not a programmer

Source request: the owner's `CLAUDE_VPS_DASHBOARD_PROMPT.md`. Claimed on the VPS on 2026-12-24. Backend only: `app/`,
`content/` and `tools/` belong to the unfinished app branch and were not touched.

## Scope

- Five menu entries. Everything else is on «المزيد» or under «خيارات أخرى». `template`, `intention`, `name` and `benefit`
  are off the menu because `ContentApi.kt` never requests `/api/v1/catalog`; their pages, data and API still work.
- Home: two large buttons, what reaches people today, simple counts, last update.
- `/admin/slots`: two cards, 7 AM and 9 PM. Nothing ticked means the app chooses.
- `EditorialForms`: sources, extra fields, slots and linked items as labelled inputs; `{prayer}` shown as `[اسم الصلاة]`.
  Whatever the editor did not change is written back exactly as stored, with the keys the form does not show.
- `CairoTime`: every dashboard time, and the schedule field, in Cairo time. The admin API still reads a bare time as UTC.
- Technical words, codes and revision numbers removed from every page and message.

## Decisions

- **Scheduled posts never went out.** The cron entry in `deploy/cron.example` was never installed, and the dashboard had
  no schedule form, only its route. The form now exists, and a request to `/api/v1/manifest` publishes what is due
  (`runScheduledOnce`, guarded by a database lock). No system cron was added.
- A post has one pending time: a new one replaces the old one, and it can be cancelled.
- When the numbers in a hadith's «الكتاب والرقم» change, `number_confirmed` becomes false, because the check was made on
  the old number.
- Imported notification combinations have only a code as their label; the dashboard describes them by when they are shown.

## Content on the server

- The three YouTube posts named in the request were already deleted permanently from the dashboard on 2026-12-07. All
  posts and topics were deleted there on 2026-12-21. Production has 0 posts and 0 topics, so nothing was archived.
- No link, site name or test text in the 82 published hadith or in the titles of the editorial items.

## Work log

- Backend tests on the test database: 79 of 79 before, 86 of 86 after. One label changed on purpose: the placeholder list
  shows `[المدة المتبقية]` where it showed `{minutes_phrase}`.
- Rehearsal on a restored copy of production: the six public answers (`manifest`, `changes`, `worship`, `catalog`,
  `catalog/worship`, `ramadan`) are byte for byte those of the live release, and all 529 editorial items keep identical
  data after being opened and saved.
- Eleven pages checked in Chromium at 360 px on that copy with sample posts: no sideways scrolling, no script error.
- Pushed as `8afd72d`. Backend tests run 51657701569 passed. Android CI run 51657701692: the build job passed; both emulator
  jobs stopped before any test because the KSP plugin could not be downloaded at that moment (it answers 200 from Maven Central
  and the Gradle portal). `android-ci.yml` now retries the downloads and caches them.
- Deployed on 2026-12-25 (server time) with the owner's approval: release `20261224210952`, previous `20261222231752` kept, backup
  `/srv/wadhakkir/backups/20261224T210950Z-before-simple-dashboard-deploy`, no pending migration, `php7.4-fpm` reloaded gracefully.
  The six public answers are byte for byte the same as before. Not signed in to on production; the owner's phone check is open.
- Android CI run 51666976322 on `a6191b6` passed: build, API 34 emulator and API 29 reopen job.
