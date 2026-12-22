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
