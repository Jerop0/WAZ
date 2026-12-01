# V1-15 — GitHub versioning + releases + downloads/

- **Epic:** V1 · **Priority:** P2 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** — · **Est:** M

## Why
Prepare official tagged releases with APK artifacts and a documented downloads index.

## Scope (code-level)
- **Versioning:** single source of truth in `app/build.gradle.kts` (currently versionCode 1,
  versionName "0.1.0"). Keep versionCode monotonically increasing; semantic versionName.
  Surface the installed version in Settings → عن التطبيق (already reads `versionName`).
  Document the bump procedure (one place only).
- **Release workflow:** add `.github/workflows/android-release.yml` triggered on tag
  `v*.*.*`: build `assembleRelease` (or signed debug if no keystore yet — document the
  unsigned/debug caveat; do NOT commit keystores/secrets), attach the APK to a GitHub Release
  with release notes. Use only GitHub-authored actions (org policy — mirror the existing CI
  workflow's note). Do NOT publish a release without a real built artifact.
- **downloads/**: create `downloads/README.md` (what this is + that GitHub Releases are the
  authoritative APK source), `downloads/CHANGELOG.md`, `downloads/versions/README.md`
  (how to add a future version). No fake/duplicate APK binaries in the repo.
- There is ONE app (`applicationId com.wadhakkir`, debug suffix `.debug`). Do not assume
  multiple apps/variants.

## DB
None.

## Acceptance
- [ ] One versioning source; release workflow builds+attaches a real APK on a valid tag;
      downloads/ docs exist; no secrets/fake binaries committed.

## Work Log
- (empty)
