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

**Content is offline in V1.** Articles, hadith, adhkar, prayer lessons and the two bundled Posts
videos live in Room/assets — no network fetch to display static content. The Quran (the official
Madinah Mushaf pages) needs one verified download, then reads fully offline (see below). The
app never fabricates Quran, hadith, grading or scholarly attribution; sources and types are
kept distinct (see `docs/CONTENT_ACCURACY.md` and `docs/CONTENT_AND_NOTIFICATION_POLICY.md`).

**Videos** are of two honest kinds: bundled `.mp4` assets that play in-app offline, and
external links (e.g. YouTube) that are clearly labelled as external and open outside the app.
A link is never presented as offline/bundled.

**Notifications** are user-controlled and separately typed/scheduled: prayer advance
reminders, adhkar reminders, and general editorial reminders (the preserved 100-sentence
catalog). The app never promises exact per-minute delivery while idle or in Doze, and a
general reminder never cancels a prayer or adhkar alarm.

## Notification Experience — Real User Testing Feedback

**Status legend:** ✅ implemented and committed · 🧪 covered by tests (and where they have run) ·
🚀 deployed · ⏳ pending. Nothing below is claimed for a real phone unless it says so.

### 1. User feedback (from a real tester — recorded as given)

1. Top heads-up notification pop-ups are uncomfortable; a floating side card is preferred when the user enables overlay.
2. Intention messages were overrepresented.
3. Adhkar should be the primary recurring reminder.
4. Standalone intention messages should be no more than 5% by default.
5. Rotate between Dhikr, prayer, death/Hereafter, work/Rizq and useful posts.
6. Avoid repeated posts and topics for the same user.
7. Defer excess evergreen content.
8. Recycle only after unseen content is exhausted.

### 2. Implementation decisions

| Feedback | Decision |
|---|---|
| 1 | Optional floating card (`SYSTEM_ALERT_WINDOW`, user-approved). Off by default; falls back to the ordinary notification whenever it is unavailable. |
| 2–4 | The general stream is a weighted rotation: **adhkar 60% · prayer 15% · death/Hereafter 10% · work/rizq 10% · standalone intention ≤ 5%** over a rolling window of the last 50 deliveries. The 5% is a hard cap, not a target. |
| 5 | Five categories feed one stream; each can be switched off in the Notifications screen. Adhkar are bundled حصن المسلم text, shown verbatim (never shortened). |
| 6 | Local, per-installation history (post id, revision, topic, category, time, repost event). It never leaves the device. |
| 7 | A persistent deferred queue releases newly synced evergreen content a few items per day; time-sensitive items are never deferred past their expiry. |
| 8 | Recycling only after no enabled category has anything unseen, only items older than 14 days, randomized, never the same topic back to back; a last-resort fallback repeats from the *older half* (≥ 12 h gap) instead of going silent. |

Fixed prayer alerts and morning/evening/sleep adhkar are **separate alarms** and are never displaced.

### 3. Verified implementation status (honest)

| Area | State |
|---|---|
| Android code for everything in this README | ✅ committed on `main` |
| Android build / JVM tests / emulator tests | ⏳ run by GitHub Actions only (no JDK/SDK on the dev server, and the owner asked not to run Gradle locally). Result not yet reviewed. |
| JVM tests written | 🧪 rotation, queue, codec, presentation policy, change planner, sync engine (rollback/offline), media cache, JSON parser |
| Floating card on a real phone | ⏳ **not tested on a device** — needs the physical-phone check below |
| Notifications-screen crash | see "Crash investigation" |
| PHP backend + 27 API tests | ✅ 🧪 27/27 pass locally (PHP 7.4, MariaDB 10.3) |
| Backend on the VPS | 🚀 **live at `https://wazaker.amporia.net`** (Cloudflare proxied, Full (strict) via a hostname-scoped rule, origin certificate, dedicated nginx site). Isolated `/srv/wadhakkir`, own database + user, migrated. No editor account yet. |
| Content sync in the app | ✅ `ContentApiConfig.BASE_URL` = `https://wazaker.amporia.net/api/v1`; ⏳ not yet run on a device (content is empty until the first post is published) |

**Crash investigation.** The Notifications screen could not be reproduced without a device. Static
analysis found and fixed these concrete hazards: every setting change ran inside a blanket
`runCatching`, which silently dropped failures (including cancellation) and left switches out of
step with the saved state; settings shortcuts and permission reads hid every exception rather than
handling the two real ones (`ActivityNotFoundException` / `SecurityException`); the screen mixed
five unrelated flows with state read once at construction. It now re-reads the real system state on
every resume, logs failures with their stack trace and shows a message instead of swallowing or
crashing. **Not claimed:** that the original crash is gone — that needs the phone check.

## First-launch permission setup

Three **separate** capabilities, each with its real state (re-read on every resume — never inferred
from having opened a settings page):

- **Notifications — essential.** Android 13+: `POST_NOTIFICATIONS` is requested once through the
  Activity Result API, then verified (including the app-level switch). On approval the existing
  schedulers are initialised. On denial the card explains the consequence and offers the app
  notification settings; it never re-prompts automatically.
- **Floating reminders — optional.** `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` for this package;
  the result is read with `Settings.canDrawOverlays()` after returning. Granting during setup
  switches presentation to the floating card; declining changes nothing.
- **Background operation — optional.** `PowerManager.isIgnoringBatteryOptimizations()` status and
  a shortcut to the battery-optimization *list* (the restricted request dialog is deliberately not
  used), plus manual steps for OEMs that add auto-start limits.

Exact-alarm access is separate and shown only as an optional reliability row. Declining any optional
item never blocks reading content.

## Floating overlay

A large RTL card (up to 440dp wide) slides in from the remembered edge: category, title, a 4-line
preview, a poster for a post video, "قراءة المنشور / ▶ مشاهدة", an explicit "فتح في التطبيق" and a
44dp close button. **Expanding stays in the overlay**: the same window grows to ~80% of the screen
with the full text (scrollable) and a Media3 player for the post's cached uploaded video (aspect ratio
kept, no autoplay, user play/pause/progress). Drag the header to move it; on release it snaps to the
nearer left/right edge and the edge/position are remembered. One overlay at a time: a new reminder
replaces only an untouched compact card, never a viewer in use (it then arrives as a notification).
The auto-dismiss duration (6/10/15/30 s) applies to the untouched compact card only.
A reminder is shown by **either** the card **or** the notification — never both — and any failure
(access revoked, window refused) falls back to the notification. Not used: AccessibilityService,
full-screen intents, or a permanent foreground service.

## Background operation and Android limitations

Timing uses **AlarmManager** (`setExactAndAllowWhileIdle` when exact alarms are allowed, otherwise
`setAndAllowWhileIdle`), re-armed after boot, time/zone change and app update. WorkManager is used
only for network-deferrable content sync, never for reminder timing. Selectable frequencies:
1, 3, 5, 10, 15, 30, 60 minutes. **Android may delay or batch reminders** under Doze, battery
restrictions, OEM task killers and background limits; one minute is a *preference*, not a delivery
guarantee, and the app says so. The overlay is shown from the alarm broadcast because holding the
special access with a visible overlay window keeps the process alive; if Android still refuses, the
reminder is delivered as a notification.

## Notification content distribution and post rotation

Default rolling shares of the general stream: **published posts 60%** (own `POST` category, whatever
the post's subject), hereafter 12, work/rizq/character 12, chosen ayat 6, prayer 5, standalone
intention 5 (hard cap). These are shares, not quotas: there is **no default daily cap** (0 = unlimited;
an explicitly chosen cap is honoured), so the selected interval drives the cadence. Sources are local
only: Room content items, opt-in ayat, and the 100 legacy sentences only when enabled. Raw adhkar are
never random notifications — the morning/evening/sleep alarms announce the right section with a
labelled suggested intention (a virtue only from a verified, sourced record), and prayer lessons only
accompany the pre-prayer alert of the actual upcoming prayer.
Selection: (1) enabled, released-from-queue, unexpired, not in topic cooldown
(default 6 h); (2) unseen first; (3) category by largest deficit against its target share, intention
hard-capped, runs limited (posts ≤ 3, others 1); (4) if the best category is empty another is used
and the Notifications screen reports the **actual** distribution. An edit keeps the same stable post
id and is **not** re-delivered; only an explicit "notify users" choice or a repost event is.

---

## Content platform (versioned, offline-first)

The APK ships the initial content; additional posts and revisions arrive without an APK release.
**Room is the source of truth** — notifications and screens never call the API.

### VPS PHP/MySQL architecture

`backend/` (PHP 7.4, no framework, no Composer dependencies) · MariaDB/MySQL · local media storage
behind a `MediaStorage` interface. The VPS may host other sites, so everything is isolated:
`/srv/wadhakkir` (code releases, `.env`, media, sessions), database `wadhakkir_content`, user
`wadhakkir_app` limited to that database (and its `_test` twin), MySQL bound to `127.0.0.1`.
Nothing shared is modified; the proposed nginx / PHP-FPM / cron changes are provided as
`backend/deploy/*.example` with their impact described, **not installed**.

### API endpoints (`/api/v1`)

Public, read-only, ETag/`If-None-Match`: `GET /manifest` · `GET /changes?since=&limit=` ·
`GET /posts/{id}` (410 + tombstone when archived) · `GET /media/{id}` (Range, content-addressed ETag) ·
`GET /mushaf/{edition}/manifest` and `GET /mushaf/{edition}/pages/NNN.webp` (offline Mushaf package,
immutable, served from `MUSHAF_DIR`, default `/srv/wadhakkir/mushaf`). Posts publish only uploaded
videos; external video links are refused and never exposed.
Admin (session cookie + `X-CSRF-Token`, HTTPS-only outside local dev): `POST /admin/login|logout`,
`GET /admin/me`, topics and posts create/edit/publish/archive/repost/schedule, `POST /admin/media`,
`POST /admin/posts/{id}/unpublish|restore`, `DELETE /admin/posts/{id}`, `GET /admin/posts/{id}/history`,
`GET /admin/topics/{id}/impact`, `POST /admin/topics/{id}/restore`, `DELETE /admin/topics/{id}`
(body `posts: archive|delete`), `GET /admin/media/{id}/usage`, `DELETE /admin/media/{id}`,
`GET /admin/deletions` (admin role). Every `DELETE` needs `{"confirm": "<same id>"}` in the body.
Manifest example: `{"schemaVersion":1,"revision":105,"updatedAt":"2026-12-06T12:00:00Z"}`.

### Topic and post versioning

Posts have a permanent UUID and a per-post `postRevision`. A topic has an editorial display version
("1.0", "1.1", "2.0") and the whole system has a global manifest `revision`. These are three
independent counters. Death v1.0 (3 posts) → v1.1 (one post edited: same id, revision 2, only that
post shipped) → v2.0 (a 4th post added: only it shipped) is a tested scenario. Archiving writes a
**tombstone** and keeps the row; a repost is a distinct event on the same stable post.

### Archive, restore and permanent deletion

- **Archive / unpublish (reversible):** the post disappears from the app and from notification
  selection at the device's next sync (`tombstone`). Its row, revisions and media are kept on the
  server. **Restore** republishes it with a *higher* revision, so an older copy cached anywhere can
  never revive it.
- **Permanent delete (dashboard "حذف…", confirmation page naming the post):**
  - **Server:** the row and its revision texts are removed, and a `tombstone` with
    `{"reason":"deleted"}` is written. The post's earlier change-log payloads are redacted, so a fresh
    install never downloads deleted text. A minimal record is kept (title, topic, last revision, who,
    when; never the body) and appears in **المحذوف** (admins).
  - **Device:** the app keeps only the id as a `DELETED` tombstone that no later payload can
    overwrite. It drops the post's pending notification-queue entries and deletes its cached video
    unless another post shares the same file. **Local delivery history is kept**, so restored or
    re-uploaded content is not mistaken for new.
  - **Media files:** deleted only when no post or pending draft references them. A replaced or removed
    video is deleted when the edit is published; **الوسائط** shows usage and allows deleting unused
    files only.
- **Topics:** archive / restore / delete. Deletion first shows the number of posts and media affected
  and requires an explicit choice: archive the posts (restorable into another topic) or delete them.
- **History:**
  - **«سجل النشر»** (dashboard, per post) shows *server* facts: revision, first publication, every
    repost event id and time, and pending schedules.
  - **«سجل التذكير على هذا الجهاز»** (app, post screen) shows what *that phone* recorded: number of
    deliveries, last time, whether it is queued, and why each repeat happened (explicit repost,
    recycled after the 14-day cooldown, or last-resort repeat).
  - The server never claims device delivery counts.

### JSON manifest and incremental synchronization

`manifest → compare revisions → request only missing changes → validate (schema, ordering, SHA-256
bound to post id + revision) → apply in ONE Room transaction → advance the local revision in that
same transaction`. Any invalid or tampered payload, or a failure mid-way, leaves local data and the
revision untouched. Triggers: a network-constrained periodic WorkManager job (~6 h), a throttled
app-open check, and a manual "check for updates" button in Notifications.

### Offline Room database and media cache

Room v21 (additive migrations, validated by the emulator migration tests; v21 adds hadith provenance).
Media metadata is part of the change feed; **bytes are not**. After each sync the thumbnails and then
each post's uploaded video are cached (Wi-Fi-only by default — otherwise the video stays *pending* while
the text is readable), verified against the published SHA-256 and stored by hash, so unchanged or
identical bytes are never downloaded twice; a failed download never touches post text.

### Offline Quran Mushaf (604 pages)

The Quran is read **only** from the official digital Madinah Mushaf (مصحف المدينة النبوية), Hafs 'an
'Asim, published by the King Fahd Glorious Quran Printing Complex. There is no other Quran reader, font
or bundled Quran text in the app. Full source and verification report: `docs/MUSHAF_VERIFICATION.md`.

- **Source:** https://qurancomplex.gov.sa/mushaf-printing → `1441-mushaf-hafs-ai.zip` (604 AI vector
  pages, `NNN___Hafs39__DM.ai`, 443,825,492 bytes). Archive SHA-256
  `C2FA8D93A7C4F689B58EB32756E1AE56CD1B7CE4826F63E09723BE8B092224FB`, matching the value published
  beside the download.
- **Usage and attribution:** free use in computer programs per the Complex's published usage rights;
  the Quran text is never modified. Credit shown in the app: «مصحف المدينة النبوية — مجمع الملك فهد
  لطباعة المصحف الشريف، المدينة المنورة، رواية حفص عن عاصم.» The app is not affiliated with the Complex.
- **Package `kfgqpc-madinah-hafs-1441-v1`:** 604 whole official pages as WebP, 1440 px wide
  (rasterised from the vectors; no crop, no edit, no upscaling), 101.6 MB in total. The page index
  (page → first ayah, sura and juz starts) is derived from and verified against the official page
  images. It deliberately does not use Tanzil's page index, which differs from this edition on 25 pages.
- **Packaged in the app (no download):** all 604 pages ship in the APK under `assets/mushaf/pages/`
  (101.6 MB of WebP, already compressed; the app's other assets and resources are about 8 MB). The
  Quran opens offline immediately after installation and there is no download prompt. A unit test
  checks every packaged page against the SHA-256 in the bundled manifest
  (`assets/quran/mushaf_manifest.json`); the APK signature protects them on the device. A copy
  downloaded by an earlier build is deleted on first launch. The `/api/v1/mushaf/...` endpoint is no
  longer used by the app.
- **Reader:** full official pages, right-to-left swipe, page/sura/juz display and navigation, page
  bookmarks, last page restored, pinch and double-tap zoom, and controls hidden until tapped.
- **Kept user data:** old ayah bookmarks are shown on their verified page and the old last-read ayah
  is moved to its page. The `quran_ayah` text table is dropped in database v22.
- **Updating the package:** see `docs/MUSHAF_VERIFICATION.md` §8 (build with the published hash →
  verify with `--write-index` → copy `pages/` to `app/src/main/assets/mushaf/pages/` and `manifest.json`
  to `app/src/main/assets/quran/mushaf_manifest.json`).

### Dashboard setup

Arabic RTL, server-rendered, protected: password hashing (`password_hash`), server sessions
(HttpOnly, SameSite=Strict, Secure outside local dev, idle/absolute timeouts, id regeneration),
CSRF tokens, DB-backed login throttling and lockout, strict CSP, escaped output, validated uploads
(content-sniffed type, size limits, generated names, no executables, files outside the web root).
Create the first editor on the server: `php backend/bin/create-editor.php EMAIL NAME admin` (the
password is prompted, never passed on the command line). Editors work from topic cards → a topic page
(status tabs, search) → a post editor with exactly **three fields: title, text, optional video file**,
plus "نشر" / "حفظ كمسودة" and a live floating-card preview. IDs, revisions, section, type, eligibility,
checksums and media metadata are handled by the backend. Uploaded videos are probed with ffprobe,
transcoded to H.264/AAC MP4 only when needed (never upscaled, original kept) and given a poster.
Advanced options (scheduling, categories, expiry) remain in the admin API; the audit log records every
change. Note: the shared PHP-FPM pool currently limits uploads to 2 MB — the dedicated pool in
`backend/deploy/php-fpm-pool.conf.example` (100 MB) must be active for real videos. Details:
`backend/README.md`.

### Secret management

`.env` lives **outside** the repository (`/srv/wadhakkir/.env`, mode 600); `backend/.env.example`
has placeholders only; `.gitignore` blocks env files, uploads, dumps and keys. The APK contains only
the public base URL — no database credential, no admin credential, no API secret. GitHub Actions
needs none of them (the backend workflow uses a throwaway runner database).

### Deployment steps

1. Create DB + user + `/srv/wadhakkir/.env` (done on this VPS; see `backend/README.md`).
2. `backend/deploy/deploy.sh` — stages a release, migrates, switches the `app` symlink atomically. ✅ run
   Then **gracefully reload PHP-FPM** (`systemctl reload php7.4-fpm`): long-lived FPM workers keep the
   old release resolved through the symlink otherwise (found 2026-12-07: the 2026-12-06 release had
   never gone live).
3. Choose a sub-domain and add a DNS record → ⏳ **needs the owner** (public DNS change).
4. Install the nginx block + (preferably) the dedicated PHP-FPM pool, obtain a TLS certificate,
   `nginx -t`, reload → ⏳ **shared-config change, needs the owner's go-ahead**.
5. Create the first editor; add the cron entry for scheduled posts.
6. Set `ContentApiConfig.BASE_URL` to the public HTTPS URL and ship an APK.

### Future Cloudflare migration

The Android contract is only the JSON above, so the app does not change. Mapping: PHP API → Workers,
MariaDB → D1 (plain tables, JSON as TEXT, no vendor features), local media → R2 (`MediaStorage`
implementation + URL rewrite), dashboard → Pages, same API. `bin/export.php` / `bin/import.php`
move topics, posts, revisions, repost events, media metadata and manifest state (never accounts)
into an empty store in one transaction. **Not started; nothing is deployed to Cloudflare.**

### Physical-device verification still required

Floating card on real devices and OEM ROMs (Xiaomi/Huawei/OPPO/vivo/Samsung), background delivery
after hours in Doze, the notification-permission flow on Android 13–15, battery/overlay settings
round trips, and the Notifications-screen crash on the affected phone.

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
  `PACKAGE_USAGE_STATS`, an `AccessibilityService`, and two
  `specialUse` foreground services (Protected Day + Focus). `SYSTEM_ALERT_WINDOW` is now
  owner-approved for the optional floating reminder card (Play disclosure still required). Protected Day is no longer in the
  V1 navigation, yet `WaDhakkirApp.onCreate()` still initializes its monitoring. Each of these
  is sensitive/special-access under Play policy and must be justified for V1 or removed after
  tracing dependencies and product scope — do not ship them as "approved" without that review.
- **Data safety.** The final Data safety form and public privacy policy must reflect the
  actually shipped SDKs, permissions, collection, sharing, retention and deletion behavior.

## Religious content

Quran, hadith, sourced scholarly explanation and editorial reflection are kept strictly
separate and sourced. See `docs/CONTENT_ACCURACY.md`. No hadith ships without a verified
source; nothing is invented.
