# WaZaker 1.0.0: install, push, build

You are Claude on the owner's VPS. Talk to Mostafa in Egyptian Arabic. Keep code, comments and commits in English.
The owner has asked you to do four things with this package: install the content in the database, deploy the
backend, push the code to GitHub over SSH, and build the signed app. Do them; do not stop at a plan.

Repository: `git@github.com:Jerop0/WAZ.git`, branch `main`. Production: `/srv/wadhakkir` (PHP 7.4, MariaDB
`wadhakkir_content`), public address `https://wazaker.amporia.net`.

## What is in the ZIP

| Path | Use |
|---|---|
| `CLAUDE_PROMPT.md` | this file |
| `wadhakkir-1.0.0.bundle` | Git bundle, branch `play-release-1.0`, on top of commit `7dc08ac1606a6fb23593d4d9e0b3c950ba89778e` |
| `wadhakkir-1.0.0.patch` | the same change as a patch, if the bundle cannot be used |
| `source/` | the complete source tree after the change |
| `database/import_additions.json` | import this one: 152 new records, 24 pools, 32 notification texts |
| `database/import_package.json` | the full library (424 records), only for an empty database |
| `database/names99/` | the owner's original 99 Names files, for reference. Do not import them: their 69 names are already in `import_additions.json` with the same ids and with more fields |
| `play-store/` | the owner's guide, store listing, Console answers, icon, feature graphic, upload-key script |

## Rules

- Read `AGENTS.md`, `CONTRIBUTING.md` and the files you touch first.
- Never reset, clean, stash, force-push, or run a destructive migration. Keep every local and remote change.
- Never ask for, print, log or commit a password, key, token, `.env` or keystore. The owner enters secrets himself.
- Do not run Gradle on the production VPS. GitHub Actions builds the app.
- Do not upload anything to Google Play. The owner does that.
- The owner approved the bundled library for the app on 2026-12-22. That is not a scholar's review: import everything to
  the dashboard as drafts, and never write a reviewer's name yourself.
- If something here does not match what you find, stop at that step, keep the rest going, and report it.

## 1. Bring the change into the repository

```bash
cd <your clone of Jerop0/WAZ> && git status && git fetch origin && git log --oneline -5 origin/main
git bundle verify /path/wadhakkir-1.0.0.bundle
git fetch /path/wadhakkir-1.0.0.bundle play-release-1.0:play-release-1.0
```

If `origin/main` is still `7dc08ac`, fast-forward `main` to the branch. If it has moved, merge the branch and resolve
conflicts by keeping both sides' intent; then run section 2 again. Do not push yet.

## 2. Check before pushing

```bash
python3 -I tools/content/validate_content.py                     # expect: 424 records, 0 errors
WADHAKKIR_TEST_ENV=/srv/wadhakkir/.env.test php backend/tests/run.php   # expect: 78 passed, 0 failed
```

The test database must end in `_test`. The runner empties it.

Ask the owner once for the four values in `backend/data/privacy.html`: `[[COMPANY_LEGAL_NAME]]`, `[[CONTACT_EMAIL]]`,
`[[EFFECTIVE_DATE]]`, `[[LOG_RETENTION]]`. Check the real nginx log rotation before he answers the last one. Do not invent
any of them. The rest can go ahead without them, but the page must not be used for Play while a `[[...]]` remains.

## 3. Database and backend

1. Back up first, outside the web root and Git, mode 600: `mysqldump --single-transaction --routines wadhakkir_content`,
   plus the path of the current release (`readlink -f /srv/wadhakkir/app`). Check that the dump is not empty and ends with
   `Dump completed`. Tell the owner where it is.
2. Deploy with `backend/deploy/deploy.sh`, then reload the PHP-FPM service that this site uses. There is no new migration.
   The deploy must come before the import: the new categories and fields are in the new code.
3. Dry run, then import:

```bash
export WADHAKKIR_ENV=/srv/wadhakkir/.env
php /srv/wadhakkir/app/bin/import-worship.php /path/database/import_additions.json            # dry run
php /srv/wadhakkir/app/bin/import-worship.php /path/database/import_additions.json --apply
php /srv/wadhakkir/app/bin/import-worship.php /path/database/import_additions.json            # again
```

On a copy that held the earlier 326 items, this gave: create 156, update 52, errors 0; and the third run gave unchanged 208.
The 52 updates are the pools and notification texts, which became longer. If the dry run lists other updates, or if the
editor changed those pools or texts by hand, show the owner before `--apply`. If the worship library is empty, use
`import_package.json` instead (create 480). Every item arrives as a draft and old versions stay in its history.

4. Check: `/api/v1/manifest` and `/api/v1/catalog/worship` answer 200, `/privacy` opens without signing in, the dashboard
   shows «فوائد الذكر» and «نوايا ما بعد الصلاة», and 99 names are listed.

Rollback: point `/srv/wadhakkir/app` back to the previous release and reload PHP-FPM; restore the dump only if the owner agrees.

## 4. Push and watch the build

Push `main` over SSH. Watch the `Android CI` run on GitHub until it ends and fix what fails, with small commits.

This is important: the change was written where Gradle and the AndroidX libraries could not be downloaded. The Kotlin
compiled against the Android 34 API with hand-written AndroidX signatures, and all 449 unit tests passed there. The real
Compose, Room (KSP), lint, R8 and emulator steps have never run on it. Expect that a few signatures may need fixing. Look first at:

- `feature/setup/SetupScreen.kt`, `feature/prayer/ui/{LocationChooser,PrayerSettingsCards,PrayerTrackerScreen}.kt`
- a `@Composable` rule that a plain compiler does not check
- `CoreFlowsUiTest`: the tag `intro_enter` is now the skip button of the first setup page
- R8: `isMinifyEnabled = true` is new. If the release app crashes, find the missing keep rule rather than turning R8 off

Do not remove a test or weaken an assertion to get a green run.

## 5. The signed AAB and APK

The owner runs `bash play-store/create-upload-key.sh` and adds the four secrets on GitHub himself
(`play-store/OWNER_GUIDE_AR.md`, step 1). Never open those files or ask for their contents.

When he says it is done, start the workflow `Android Release` on `main` (Actions > Android Release > Run workflow). If you
have no GitHub API access, ask him to press the button. It produces `wadhakkir-release` with the AAB, the APK and the
mapping file. If the secrets are missing it stops and names the missing one.

## 6. What only a phone can prove

Give the owner this list and do not mark any item as working yourself:

1. First launch: the video plays, each setup page saves, and السابق / تخطي / التالي work.
2. Automatic location, and manual search (try «طنطا» and «tanta»).
3. The Adhan on time with the screen off for an hour, on short tone and on the full recording; Stop works.
4. The reminder before, at and after a prayer: opened, it shows the intention, the Name, the ayah and the quote.
5. Sunrise and night prayer alerts.
6. Alerts still arrive after a restart, and after a time-zone change.
7. Settings > each prayer: a correction of +2 minutes moves the time and its alert.
8. The app opened from an update over the old build keeps its data (same signing key only).

## 7. Report to the owner, in Egyptian Arabic

The commit on `main`; the CI link and result; backup location; import counts (created, updated, errors); the `/privacy`
status; where to download the AAB and APK; what you had to fix; and what still needs him. Say plainly what was not tested.
