# Release 1.0.0: install the content, deploy the backend, push, signed build

Source request: `docs/CLAUDE_VPS_RELEASE_PROMPT.md` (owner's package `WaZaker-1.0.0-for-VPS-Claude.zip`).
Claimed on the VPS on 2026-12-23.

## Scope

Bring the package into `main`, check it, back up and deploy the backend, import the 152 new worship records as
drafts, push, get CI green, then build the signed AAB and APK once the owner has added the signing secrets.
Out of scope: publishing any worship item (needs a named reviewer) and uploading to Google Play (the owner).

## Decisions

- The bundle's single commit carried an AI author and trailer, which the owner does not allow in the history. Its
  exact tree was committed under the owner's identity instead (`aaf9e18`, tree identical to the bundle).
- No local branch was created: the bundle was fetched into `FETCH_HEAD` and squashed onto `main`.
- Not copied into the repository: `database/names99/CLAUDE_TASKS.md` and the 99 Names PDF. They are reference
  files; the 69 names are already in `content/ar/import_additions.json`.

## Work log

- Package check: `source/` is identical to the bundle tree; the database and Play Store files are identical to their
  copies in the tree.
- Content validator: 424 records, 0 errors, 70 length warnings. Backend tests on the test database: 78 passed, 0 failed.
- Review of the Kotlin change before the first push, fixed in a second commit:
  - fasting alerts ignored the manual time correction. Every caller had to apply it by itself; the corrected times of
    a day now come from one function, `PrayerLocation.timesOn`;
  - leaving the setup by back or skip did not arm the alarms, and finishing armed them in a scope that leaving
    cancels. They are now armed whenever the setup is left;
  - the prayer screen drew the "choose your place" card from default values before the saved place was read;
  - 2,808 cities were parsed on the main thread and folded again on every letter typed;
  - a doubled bottom inset in the setup, a fallback text after the prayer that asked for wudu, and a composable call
    used as a return value;
  - `downloads/versions/README.md` and the lint comment described behaviour the build does not have.
- New tests: corrected times (JVM), fasting times (JVM), and `SetupScreenTest` on the emulator, which opens every setup
  page, finds a city by its English name, and changes one prayer.
- `play-store/create-upload-key.sh` was tried on a throwaway folder: it creates the key and the four values, prints
  none of them, and refuses to overwrite.
- Pushed `aaf9e18` (the package) and `d232446` (the fixes) to `main`. On GitHub: content validation (run 51195637152)
  and backend tests (run 51195637078) passed.
- Production, 2026-12-23 (server time):
  - backup `/srv/wadhakkir/backups/20261222T231711Z-before-release-1.0.0` (mode 600; 21 of 21 tables, ends with
    `Dump completed`, checksum verified); previous release `20261221230710`;
  - the live code differed from the repository only in the package's files, and no editor had changed any item;
  - deployed release `20261222231752`, no pending migration, old releases kept, `php7.4-fpm` reloaded gracefully;
  - import of `import_additions.json`: dry run create 156, update 52, errors 0. The 52 were checked to be 21 pools and
    31 notification texts, no older record. Applied; the third run gave unchanged 208. Now 424 worship items (99 names,
    73 benefits, 10 after-prayer intentions), 24 pools, 34 texts: all drafts, none published;
  - posts, topics, hadith, media, editor accounts and the public snapshot are identical to before (table checksums);
    `/api/v1/manifest`, `/catalog`, `/catalog/worship`, `/worship` and `/ramadan` answer 200 with the same bytes;
    `/privacy` opens without signing in and still shows its four open values.
- The dashboard sections and counts were checked with a new backend test on the test database, not by signing in to production.
- All 32 notification texts can be filled from the bundled library for 99 turns, none with an empty title or body; the
  longest is 653 characters.
- Store texts and graphics are inside Google's limits.
- Backend tests with the new dashboard test: 79 passed, 0 failed.
- GitHub Actions on `d232446`: Android CI (run 51195636845) passed on the first run: lint step, unit tests, debug APK,
  unsigned release bundle (first build with R8) and the emulator tests, `SetupScreenTest` included. This is the first time
  the package was compiled against the real Compose, Room and AndroidX libraries.

## Open

- Owner: the four values of the privacy page, the signing secrets, then the `Android Release` run.
- Owner's phone: the eight checks in section 6 of the source request. None of them has been done.

