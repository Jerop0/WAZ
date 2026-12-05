# WAZ Repository State — inspected 2026-12-05

**Repository:** https://github.com/Jerop0/WAZ  
**Branch:** `main`  
**Inspected head:** `306975537a1c179e7cf3c990e66d57c2c14f6674`  
**Commit:** `feat(content): seed Posts — 3 topics, 6 articles, 5 videos (idempotent ContentSeeder)`  
**GitHub Actions:** Run #59 (`46746982289`) completed with `success` for this commit. This is CI evidence from the pushed commit, not physical-device evidence.

## Current Posts code found

- `app/src/main/java/com/wadhakkir/feature/content/data/ContentLibrary.kt`
  - `ContentTopicEntity`, `ContentItemEntity`, `ContentLibraryDao`, `ContentLibraryRepository`.
  - `ContentSection` includes POSTS, CHARACTER, INTENTION, PRAYER_LEARNING.
  - `ContentItemEntity` distinguishes `videoAssetPath` (local asset) from `videoUrl` (external URL).
- `app/src/main/java/com/wadhakkir/feature/content/data/ContentSeeder.kt`
  - Idempotent seeded content with topics `death_hereafter`, `repentance_istighfar`, `provision_trust`.
  - Six ARTICLE rows, two per topic.
  - Five VIDEO rows: two bundled MP4 entries for death topic, one external YouTube entry per topic.
  - Stable content IDs 1001–1011; item 1011 is the sentinel.
- `app/src/main/java/com/wadhakkir/feature/library/ui/ContentSectionScreen.kt`
  - Renders the topic row as horizontal `FilterChip`s.
  - Renders `state.items` below the topic row.
  - Shows a global empty state when there are no items.
  - It does not render distinct category landing cards/sections with a visible preview under each topic.
- `app/src/main/java/com/wadhakkir/feature/library/ui/ContentDetailScreen.kt`
  - Local `videoAssetPath` uses `VideoPlayer`.
  - External `videoUrl` opens outside the app in a browser/YouTube; it is not embedded/offline.
- `app/src/main/java/com/wadhakkir/core/media/VideoPlayer.kt`
  - Media3/ExoPlayer player for bundled assets; it releases player on dispose.
- `app/src/main/java/com/wadhakkir/WaDhakkirApp.kt`
  - Runs Quran, Hadith and Content seeding asynchronously on IO.
  - Each seeder call is wrapped in `runCatching` without reporting the failure in this inspected version. This can conceal a seeding failure. Add safe logging/diagnostics and do not swallow the exception silently.
- `app/src/main/java/com/wadhakkir/navigation/AppRoot.kt`
  - Posts route creates `ContentSectionViewModel(..., ContentSection.POSTS)` and opens ContentDetail by ID.
  - Character and Intention use separate content sections.

## Current actual video files

Present in the `main` tree:

- `app/src/main/assets/videos/death_hereafter/death.mp4` — 1,758,279 bytes.
- `app/src/main/assets/videos/death_hereafter/ready_for_death.mp4` — 960,129 bytes.

No MP4 file was listed under:

- `app/src/main/assets/videos/provision_trust/` (README only).
- `app/src/main/assets/videos/repentance_istighfar/` (README only).

The current seeder references three external YouTube URLs. These are online links opened outside the app, not locally bundled playable clips. Verify that the supplied links are valid and that the owner approves using them. Do not download/re-host third-party material without permission.

## Why the supplied screenshot showed no posts

The supplied image filename/time indicates 2026-12-01 21:01 Cairo local time. The content-seeder commit timestamp is 2026-12-01 21:16 UTC, which is 23:16 Cairo local time. Therefore the screenshot predates that commit by about 2 hours and 15 minutes. The automatic CI Run #59 then succeeded at 21:23 UTC (23:23 Cairo). This strongly suggests the screenshot came from an APK built before the seeder landed, not the current seeded build.

Important: this likely means the user saw an APK built before the seeder was added. Install the APK artifact from Run #59 (or a later build) before diagnosing the new seeder as broken. If categories/posts still do not appear on the latest APK, investigate the following:

1. Confirm the installed APK came from commit `3069755` or later; do not assume the device auto-updated.
2. Inspect whether `ContentSeeder.seedIfNeeded()` ran and whether its exception was swallowed by `runCatching`.
3. Check `getItem(1011L)` sentinel behavior. A sentinel should not cause missing topics/items to be skipped; make seeding repair incomplete state, preferably in a Room transaction with a versioned seed marker.
4. Confirm a fresh install and an upgrade from the previous database version both get topic rows. The seeder currently comments on the fresh-install vs migration difference and upserts topics.
5. Confirm DAO Flow emits updated topic and item lists after insertion.
6. Inspect category IDs and filter state after tapping each chip.
7. Make a true Posts landing page with visible topic cards/sections and one/two preview posts per topic; don't rely only on small horizontal chips.
8. Add safe error logging around seed operations so a database/asset/parse failure is observable without leaking user data.
9. Confirm `ContentSeeder` runs before or concurrently in a way that does not leave the first screen permanently empty. A loading/refresh state may be more honest than immediate empty-state output during initial seeding.

## Important mismatch: user requirement vs current UI

The user says there are no sections and wants a post in each. The current implementation has topic chips, but that may not feel like real visible sections. Update it to a page that presents the three topic sections as prominent cards/headers with content previews, each opening its own category feed. Keep category selection but do not make it the only discoverability path.

## Existing content / offline assets

- Quran: `app/src/main/assets/quran/quran_uthmani.json`, `surahs.json`, `NOTICE.txt`.
- Hadith: `app/src/main/assets/hadith/hadith.json`.
- Adhkar: `app/src/main/assets/adhkar/adhkar.json`.
- Prayer lessons: `app/src/main/assets/prayer_learning/lessons.json`.
- Video player: Media3 `VideoPlayer` local asset path.
- `ContentSeeder` is called on application startup with QuranSeeder and HadithSeeder.

## Current launch and policy items to audit

- `app/build.gradle.kts`: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`, versionCode 2, versionName 0.2.0 at the inspected head.
- As of 2026-12-05, Google Play's published target API requirement says new apps and app updates submitted from 2026-08-31 must target Android 16 / API 36. Therefore the inspected targetSdk 35 is not ready for a new Play submission/update; plan the upgrade to API 36 and compileSdk 36.
- `AndroidManifest.xml` currently declares POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM, USE_EXACT_ALARM, WAKE_LOCK, RECEIVE_BOOT_COMPLETED, PACKAGE_USAGE_STATS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, SYSTEM_ALERT_WINDOW, and an AccessibilityService plus two `specialUse` FGS services.
- Protected Day/Focus legacy components still exist. User removed Protected Day from V1 UI. Audit whether background monitoring, UsageStats, overlay, Accessibility and special-use services are still necessary and active. Remove unused declarations/initialization only after tracing dependencies and product scope; don't claim Play approval.
- `WaDhakkirApp.onCreate()` currently initializes `ProtectedDayRestrictionManager.startMonitoring(...)` on startup. This is a V1 product-scope and Play policy review item even if the screen is no longer in More.
- `README.md` at the inspected head still describes the old `MY PURPOSE` product and an old five-section navigation. It is stale and must be rewritten to the approved V1 scope before release.

## Source files to inspect first for Posts bugs

- `ContentSeeder.kt`
- `ContentLibrary.kt`
- `ContentSectionScreen.kt`
- `ContentDetailScreen.kt`
- `AppRoot.kt`
- `WaDhakkirApp.kt`
- `WaDhakkirDatabase.kt` and all migrations
- `AppContainer.kt`
- `app/src/main/assets/videos/README.md`

Do not rewrite the whole content architecture. Fix the visible page structure and seed lifecycle at the narrowest correct seam.
