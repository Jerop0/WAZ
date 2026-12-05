# وَذَكِّر — Wa-Dhakkir (WADHAKKIR)

> وقتك أمانة. اجعله يعني شيئاً. · *Your time is an amanah. Make it count.*

An Arabic-first, RTL, offline-first Android app for purposeful daily planning, worship
tracking and remembrance. Built with Kotlin, Jetpack Compose (Material 3), Room and
DataStore. Repository codename: **WAZ**; approved product identity: **وَذَكِّر /
WADHAKKIR**.

The shared purpose is **الاستعداد للآخرة والسعي لدخول الجنة** — there is no personal-purpose
editor. The app helps the user plan their day, keep up their prayers, adhkar and Quran, and
renew their intention, connecting daily actions to that purpose.

## V1 product

**Bottom navigation (four tabs):**

- **اليوم** — the day dashboard (prayers, adhkar and Quran markers, self-accountability).
- **المنشورات** — Posts: owner-approved articles and videos, organized into visible category
  sections (الموت والآخرة · التوبة والاستغفار · الرزق والتوكل).
- **حسن الخلق** — Good Character: its own collection of posts and sourced narrations.
- **النية** — Intention: the concept of turning habits into worship by renewing intention,
  plus one short, standalone record per intention (prayer, adhkar, eating, work, marriage,
  learning, sleep).

**المزيد (from each tab's top-bar action):** الإعدادات · الصلاة · القرآن · الأحاديث ·
الأذكار · التركيز.

**Content is offline in V1.** Articles, Quran, hadith, adhkar, prayer lessons and the two
bundled Posts videos live in Room/assets — no network fetch to display static content. The
app never fabricates Quran, hadith, grading or scholarly attribution; sources and types are
kept distinct (see `docs/CONTENT_ACCURACY.md` and `docs/CONTENT_AND_NOTIFICATION_POLICY.md`).

**Videos** are of two honest kinds: bundled `.mp4` assets that play in-app offline, and
external links (e.g. YouTube) that are clearly labelled as external and open outside the app.
A link is never presented as offline/bundled.

**Notifications** are user-controlled and separately typed/scheduled: prayer advance
reminders, adhkar reminders, and general editorial reminders (the preserved 100-sentence
catalog). The app never promises exact per-minute delivery while idle or in Doze, and a
general reminder never cancels a prayer or adhkar alarm.

## For contributors

Read **`START_HERE.md`**, then **`CONTRIBUTING.md`** and
`.agents/skills/waz-android-engineering/SKILL.md`. Current execution order is in
`docs/HANDOFF_OPENCODE.md`; status in `docs/PRODUCT_BACKLOG.md`, `docs/SPRINT_PLAN.md` and
`docs/PROGRESS.md`. Inspect source and tests rather than trusting stale summaries.

**Branch model:** `main` is the canonical branch — commit ordinary changes directly to
`main` and push; CI runs there. No temporary branches, and no pull requests for routine
owner-directed changes.

## Tech

Kotlin · Jetpack Compose · Material 3 · Room · DataStore · Coroutines · Navigation Compose ·
Media3 (ExoPlayer). Versions are centralized in `gradle/libs.versions.toml`.

- `minSdk 26`, `compileSdk 35`, `targetSdk 35`, `versionCode 2`, `versionName 0.2.0` (at the
  time of writing).

## Build

```bash
# The dev container has no Android SDK; the real build runs in CI.
# With a local Android SDK + JDK 17:
./gradlew assembleDebug            # -> app/build/outputs/apk/debug/*.apk
./gradlew testDebugUnitTest        # JVM unit tests
```

In GitHub Actions, every push runs lint (non-blocking) + unit tests + `assembleDebug` and
uploads the APK artifact **`wadhakkir-debug-apk`**. Emulator tests run under
`.github/workflows/android-ci.yml`.

## Release readiness (Play Console)

Use `docs/GOOGLE_PLAY_ANDROID_POLICY.md` as the starting technical checklist (it is **not** a
legal privacy policy). Known items to resolve before a public release:

- **Target API level.** Google Play requires new apps and updates submitted after 2026-08-31
  to target **Android 16 / API 36**. The current `targetSdk`/`compileSdk 35` must be raised to
  36, with an Android 16 behavior review, before submission. This is a planned upgrade, not a
  done item — treat it separately from any unrelated toolchain bumps.
- **Legacy Protected Day permissions.** `AndroidManifest.xml` still declares
  `PACKAGE_USAGE_STATS`, an `AccessibilityService`, `SYSTEM_ALERT_WINDOW`, and two
  `specialUse` foreground services (Protected Day + Focus). Protected Day is no longer in the
  V1 navigation, yet `WaDhakkirApp.onCreate()` still initializes its monitoring. Each of these
  is sensitive/special-access under Play policy and must be justified for V1 or removed after
  tracing dependencies and product scope — do not ship them as "approved" without that review.
- **Data safety.** The final Data safety form and public privacy policy must reflect the
  actually shipped SDKs, permissions, collection, sharing, retention and deletion behavior.

## Religious content

Quran, hadith, sourced scholarly explanation and editorial reflection are kept strictly
separate and sourced. See `docs/CONTENT_ACCURACY.md`. No hadith ships without a verified
source; nothing is invented.
