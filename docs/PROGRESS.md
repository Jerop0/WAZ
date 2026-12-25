# Progress

Updated every time a task completes or materially changes. DONE = acceptance criteria
met + automated tests + green CI (+ device/emulator check for UI tasks, see backlog).

_Last update: 2026-11-29 — remote main at e4f8de5 passed CI run #23 (build + API-34 emulator). OpenCode handoff and tracked reminder tasks added. Owner-reported local PD2/reminder work must be reconciled before repeating implementation._

| Task | Owner | Pri | Pts | Status | Evidence |
|---|---|---|---:|---|---|
| WAZ-001 Audit | Implementation Agent | P0 | 3 | DONE | `docs/PROJECT_STATUS.md` |
| WAZ-002 Inventory + gap matrix | Implementation Agent | P0 | 2 | DONE | `docs/SCREEN_INVENTORY.md` |
| WAZ-003 Navigation / IA | Implementation Agent | P0 | 3 | IN PROGRESS | 5 tabs + routes, CI #12 green; device check pending (WAZ-030) |
| WAZ-004 Foundation + components | Implementation Agent | P0 | 5 | IN PROGRESS | WaScreen, states, dialogs, date/time pickers, fonts, WaDates (7 tests). Missing: UI tests, strings |
| WAZ-005 Settings screen | Implementation Agent | P0 | 5 | IN PROGRESS | Gear on every tab; theme + first day of week + 12/24h time work. Notifications/focus/alarms/data groups pending their features |
| WAZ-006 Preferences persistence | Implementation Agent | P0 | 3 | IN PROGRESS | DataStore `AppPrefs` (4 settings). No automated test yet |
| WAZ-007 My Purpose CRUD | Implementation Agent | P0 | 5 | IN PROGRESS | 14 repository + 11 logic tests; UI in CI #12 green; device pending |
| WAZ-008 Target hierarchy | Implementation Agent | P0 | 8 | IN PROGRESS | Hub tree, editor, detail, move/reorder/archive; 12 tree tests; device pending |
| WAZ-009 Target details/progress | Implementation Agent | P1 | 5 | IN PROGRESS | Detail, honest progress, target dates, linked tasks list. Missing: history |
| WAZ-011 Tasks | Implementation Agent | P0 | 5 | IN PROGRESS | `task` table (v4 migration), editor (create/edit/complete/reopen/archive/restore), 10 repository tests |
| WAZ-012 Date + time selection | Implementation Agent | P0 | 5 | IN PROGRESS | Date picker, start/end time pickers, duration chips, all-day, validation; 19 schedule tests |
| WAZ-010 Link tasks ↔ targets | Implementation Agent | P0 | 5 | IN PROGRESS | Goal picker in task editor; goal detail lists linked tasks + creates linked task |
| WAZ-013 Today on tasks | Implementation Agent | P0 | 5 | IN PROGRESS | Today's schedule, new task from Today, progress counts tasks + goal steps |
| WAZ-014 Weekly overview | Implementation Agent | P0 | 8 | IN PROGRESS | Week strip, prev/next week, today marker, day agenda, unscheduled list, overlap warning |
| WAZ-015 Daily timeline | Implementation Agent | P0 | 5 | IN PROGRESS | Hourly timeline, tap-an-hour to create, current-time line, overlap columns (7 layout tests); device pending |
| WAZ-016 Recurrence + conflicts | Implementation Agent | P1 | 5 | IN PROGRESS | Recurrence + per-day completion + overlap; edit this / this-and-following / whole series (9 SeriesEdit tests); device pending |
| WAZ-032 Progress counts tasks | Implementation Agent | P1 | 3 | IN PROGRESS | Goal progress and "needs next step" include linked tasks (tested); device pending |
| WAZ-034 Free-time availability | Implementation Agent | P0 | 5 | IN PROGRESS | 168-cell weekly selector, own Room table (v8), My Time ranges + outside-availability warning; 7 tests + migration/DAO round-trip; device pending |
| Daily content on Today | Implementation Agent | P0 | — | IN PROGRESS | Mandatory daily ayah (bookmark, read-in-context) + akhirah reflection; DailyContent 6 tests; text awaiting WAZ-033 review |
| Focus vertical (WAZ-018) | Implementation Agent | P1 | 8 | IN PROGRESS | First-class tab: config, timer surviving process death, pause/resume/complete, emergency exit, history (7 tests); app-restriction (WAZ-019) still device-only |
| WAZ-033 Qur'an text review | Implementation Agent | P0 | 3 | READY | Bundled verses transcribed + referenced, marked not-yet-verified |
| WAZ-035 Protected Day core | Implementation Agent | P0 | 5 | IN PROGRESS | Pure commitment/gate/rollover logic + 11 tests; persistence (036) and engine (038) next |
| OpenCode skills + handoff | Implementation Agent | P0 | — | IN PROGRESS | WAZ skill + selected Chris Banes cluster discoverable; project instructions configured; pushed to main (b3500c6); CI verification pending |
| TASK-022 PD2 recovery audit | Implementation Agent | P0 | — | IN PROGRESS | Required first by docs/HANDOFF_OPENCODE.md; reconcile reported local PD2 before schema work |
| WAZ-036 Protected Day persistence + lifecycle | Implementation Agent | P0 | 5 | IN PROGRESS | PD2 data layer implemented (entities, DAO, repository, v9 migration). UI + daily lifecycle + app restriction in progress |
| WAZ-037 App selection + allowlist model | Implementation Agent | P0 | 3 | BLOCKED | Depends on recovered/located PD2 work (TASK-022) |
| WAZ-038…044 Protected Day device epic | Implementation Agent | — | — | BACKLOG | App restriction, unlock reminder, prayer/learning integration and OEM verification; see PRODUCT_BACKLOG.md |
| WAZ-017 … WAZ-031 (rest) | Implementation Agent | — | — | BACKLOG | see `PRODUCT_BACKLOG.md` |
| WAZ-045 Reminder sentence catalog | Implementation Agent | P0 | 3 | IN PROGRESS | TASK-023; original reference archive located; rights/content approval pending before exact text reuse; WAZ-native implementation still needed |
| WAZ-046 No-repeat sentence rotation | Implementation Agent | P0 | 3 | IN PROGRESS | TASK-024; reference rotation logic available for mapping; WAZ-native implementation still needed |
| WAZ-047 Reminder schedule and preferences | Implementation Agent | P0 | 5 | IN PROGRESS | TASK-025; reference schedule/recurrence logic available for mapping; WAZ-native implementation still needed |
| WAZ-048 Android notification delivery | Implementation Agent | P0 | 8 | IN PROGRESS | TASK-026; reference Android notifier/receivers/scheduler available for mapping; WAZ-native implementation still needed |
| WAZ-049 Reminder UI and Today integration | Implementation Agent | P1 | 5 | IN PROGRESS | TASK-027; reference screens available for mapping; WAZ-native UI still needed |
| WAZ-050 Protected Day unlock reminder integration | Implementation Agent | P0 | 5 | BLOCKED | TASK-028; depends on PD2 persistence and notification delivery |
| WAZ-051 Reminder + Protected Day verification | Implementation Agent | P0 | 5 | BLOCKED | TASK-029; depends on recovered/built PD2 and Reminder cores |

## Sprint A — Daily content on Today (re-centering)
- Mandatory daily ayah card (real reference + source, bookmark, "اقرأ في السياق") and an
  akhirah reflection card. Content is typed-separate per `CONTENT_ACCURACY`; the ayah text
  awaits scholarly review (WAZ-033). Navigation re-centered to اليوم · غايتي · وقتي · التركيز · المزيد.

## Sprint B — Focus vertical
- Focus is a first-class tab: pick a target, a duration, start; the timer is rebuilt from
  stored timestamps so it survives process death; pause/resume/complete, emergency exit,
  history. App-restriction (WAZ-019) is honestly marked device-only and not faked.

## Sprint — Weekly free-time availability (WAZ-034)
- A 7×24 availability template in its own Room table (schema v8, additive). My Time shows the
  selected day's declared free ranges and warns (never blocks) on activities outside them.
  Unselected hours are unspecified, never "free".

## What changed since the audit snapshot (`2164df8`)
- «وقتي» is a real planner: week view, day agenda, hourly timeline, unscheduled tasks, and declared free-time.
- Timed tasks with date, start/end time, duration, all-day, recurrence (edit this/following/all), category, priority, goal link.
- Today shows the daily ayah, an akhirah reminder, and today's schedule; goal progress counts linked tasks.
- Focus Mode is built and persisted; Worship moved under المزيد as an honest "not built yet" entry.

## Totals
- Backlog: 51 WAZ tasks + 2 live TASK files (TASK-030 Dhikr Tap in review/, TASK-031 Focus app-restriction in tasks/).
- Owner physical-device testing: **not yet recorded**. Emulator success is not physical-device proof.

## 2026-11-30 — Brand Phase 2 (M1-M6) + Focus Mode persistent-session
Owner-approved execution of the full WaZaker brand integration + the immediate Focus Mode gaps. All commits on main; see `docs/BRAND.md` for the authoritative brand guide.

**Brand** — committed at `0484e27`:
- M1 (tokens + typography): semantic colors aligned to the brand kit (#22C55E/#3B82F6/#F59E0B/#EF4444 + Info); Inter bundled under OFL alongside IBM Plex; `WaLatinFontFamily`/`WaLatinWordmark`/`WaLatinTagline` added for Latin brand surfaces only. Spacing gains `smd=12.dp`/`xxxl=64.dp`. Shape `large` 20→24 (kit ladder); `extraLarge=28` retained to preserve Material3 defaults.
- M2 (assets): source SVG masters preserved under `brand/`; `drawable/wazaker_symbol.xml` (full-color aapt-gradient vector) + `wazaker_symbol_mono.xml` (notification small-icon) added.
- M3 (launcher): `ic_launcher_foreground.xml` replaces the placeholder disc with the standalone WaZaker symbol scaled into the 72dp safe area of the 108dp canvas; background unchanged (`#245B91`). Symbol only, never the wordmark.
- M4 (splash): `androidx.core:core-splashscreen` 1.0.1 added; `Theme.WaDhakkir.Splash` wires the symbol + brand blue + post-splash theme; `MainActivity.installSplashScreen()` holds the splash until DataStore is ready.
- M5 (onboarding): `WaBrandLockup` composable (symbol + Arabic + Latin + tagline); OnboardingScreen step 1 uses it in place of the bare text.
- M6 (docs): `docs/BRAND.md` codifies names, palette, fonts, logo rules, asset map, and the intentional non-rename of internal identifiers.

Compose-token audit before editing (D8): 0 raw hex, 0 @Preview composables, 3 explicit `shapes.large` usages — token edits propagate cleanly.

**Focus Mode** — committed at `30f1101`:
- Foreground service (`FocusForegroundService`, specialUse, 1s mm:ss refresh, Pause/Resume/Complete notification actions) + `FocusActionReceiver`.
- `FocusServiceController` interface keeps `FocusRepository` Android-free for unit tests; `AndroidFocusServiceController` wires through `AppContainer`.
- Task association: `FocusViewModel` observes `TaskRepository.observeActive()`; new task picker in config UI; picking a task clears the goal and vice versa.
- Custom duration input (overrides the 15/25/45/60 chips when non-empty).
- Manifest registers the service + receiver.
- Remaining Focus work tracked as `tasks/TASK-031-focus-app-restriction-integration.md` (app-picker UI, schema v11 per-session restrictedPackages, integration with the existing Protected Day RestrictionService / AccessibilityService). Marked device-verified-pending.

**Dhikr Tap** — merged into adhkar earlier this session (`c2c6c88`): see `review/TASK-030-dhikr-tap-game.md`.


## OpenCode handoff — 2026-11-29
- Read docs/HANDOFF_OPENCODE.md before coding.
- First action: TASK-022 (recover/reconcile owner-reported PD2 local changes; do not duplicate them).
  Recovery audit completed on this machine: no previous checkout, snapshot, or unpushed commit with PD2/Reminder
  source or the reported 143 tests was found. Owner chose to locate/archive it before rebuilding. TASK-022 remains
  open until the archive is supplied.
- Reminder tasks: TASK-023 through TASK-029, in dependency order, once the core archive is recovered or replaced.
- Reminder reference archive located (original Reminder app, 100 sentences + engine + tests), but it is not the missing Claude-generated WAZ implementation and its source has no confirmed reuse license. PD2 persistence is still not recovered.
- Remote main at inspection: e4f8de5 app source; Room v8; WAZ-035 pure domain core only; no Reminder source files on remote.

## Owner reports and task list — notification / content platform (2026-12-06)

### Reports from the owner (last five, in order, with outcome)
1. **"all old posts must be in the database even the local one"** — bundled posts, intentions, character items and bundled videos must be in the server database. *Outcome:* `tools/extract_legacy_content.py` → `backend/data/*.json`; `backend/bin/import-legacy.php` (idempotent, deterministic ids). IMPLEMENTED, TESTED on the test DB; production import pending deploy.
2. **"also for hadith another page / quran can be as it offline no need to edit"** — hadith get their own dashboard page and table; the Quran stays offline only. *Outcome:* `hadith` table, `/admin/hadith`, 82 hadith imported with grade only where the source has one. IMPLEMENTED, TESTED (test DB). App-side hadith sync is NOT built (backlog H1).
3. **"posts -> there must be a subject like death or the category … in the dashboard"** — posts grouped by subject. *Outcome:* dashboard lists posts under each topic title; topic/section are dropdowns of names. IMPLEMENTED.
4. **"معرّف الموضوع (إنجليزي) what is this" / "make it uuid … users no need of it"** — the internal topic code must not be typed. *Outcome:* generated automatically (`topic_<uuid>`), field removed from the form. IMPLEMENTED.
5. **CI failure** `AppContainer.kt:178 Unexpected token` (KSP). *Root cause:* `val cm = … as ConnectivityManager` followed by a line starting with `!cm…` was parsed as one expression. *Fix:* moved into a private `isUnmeteredNetwork()` function. IMPLEMENTED; CI result NOT VERIFIED until the next run.

### Task list
| ID | Task | Status |
|---|---|---|
| T1 | Fix CI compile error (AppContainer) | IMPLEMENTED — CI NOT VERIFIED |
| T2 | Dashboard: auto topic code, grouped by subject, dropdowns | IMPLEMENTED, TESTED (HTTP e2e earlier; unit tests 30/30) |
| T3 | Import bundled posts + hadith; hadith dashboard page | IMPLEMENTED, TESTED on test DB; production import pending |
| T4 | App adopts imported posts by `legacyLocalId` (no duplicates, history identity kept) | IMPLEMENTED, TESTED (JVM, not run locally) — CI NOT VERIFIED |
| T5 | Record reports + task list | DONE (this section) |
| T6 | Commit, push, deploy release, run production import | PENDING |
| H1 | App-side hadith sync (Room table changes + planner for `hadith` entities) | BACKLOG |
| H2 | Queue key for reposts of adopted posts uses the server id (cosmetic: they are not deferred) | BACKLOG |

## Notification engine, overlay, offline Quran/Adhkar, dashboard (2026-12-07)

### Root cause of the "60 notifications a day" limit (T1)
- `ReminderSchedule.isDailyCapReached` stopped scheduling for the day once `todayShownCount >= dailyMax`.
- `dailyMax` defaulted to **20**, and `ReminderPreferencesRepository.updateSettings` wrote it on *every*
  settings change, so the default became a stored value without the user choosing it.
- The only control (`ReminderScreen.DailyCapCard`) was a slider limited to **1..60**, and the ViewModel
  coerced it to `>= 1`: "unlimited" could not be expressed, so 60 was the highest possible cap.
- Not delivery caps (left as they are, documented): deferred-queue intake budget (3 new items/day released
  per sync batch), delivery-history retention (400 records), overlay display duration (4–60 s), server
  `/changes` page size (500 per page, paginated).

### Fix (T2/T3)
- `dailyMax = 0` means unlimited and is the default. New key `reminder_daily_cap_v2`; `DailyCapMigration`
  maps the legacy key once: absent / 20 / >= 60 → unlimited, any other value (deliberately moved) is kept.
  UI: "بلا حد يومي" switch (default on), optional cap 10–1000.
- New `RotationCategory.POST` for every published post (subject topic kept separately for cooldowns).
  Default shares: posts 60, hereafter 12, work/rizq/character 12, remembrance 6, prayer 5, intention 5
  (intention also hard-capped at 5% of any 50-delivery window).
- General stream sources: Room content items, opt-in preferred ayat, and the legacy 100 sentences only
  when the user enables "جمل التذكير المئة" (default off). Raw adhkar and prayer lessons are removed from it.
  When nothing is deliverable, nothing is shown (no fabricated fallback); the next alarm is still scheduled.
- Morning/evening/sleep alarms now say a labelled "نية مقترحة" (owner wording) and open the exact section;
  a "فضل ثابت بدليل" line appears only from `assets/adhkar/benefits.json` records that are VERIFIED with
  collection, number, grading and grader. The file ships empty pending content review.
- Pre-prayer alerts carry one sourced line from the prayer lessons (school + source), rotating so the
  five alerts of a day never repeat and all lines are used before any repeats.

### Overlay (T4)
- Compact card up to 440dp wide (screen minus margins on phones): title, 4-line preview, video poster,
  "قراءة المنشور / ▶ مشاهدة" (expands in place), "فتح في التطبيق" (explicit), 44dp close button.
- Expanded viewer in the same window (screen width minus margins, 80% height): full title and text in a
  scroll area, Media3 player for the cached uploaded or bundled video (aspect ratio from the video, no
  autoplay, controller with progress/play/pause, poster until the first frame, error message on failure).
- Drag by the header, snap to the nearer left/right edge, edge + y persisted (`wa_overlay_position`).
- Auto-dismiss (user duration 4–60 s) only for an untouched compact card. A new reminder never replaces a
  viewer in use: it falls back to the normal notification (which now carries the full text).
- External video URLs are no longer notification content; posts with an uploaded video that is not yet
  cached show "الفيديو قيد التنزيل".

### Morning/evening adhkar corrections (T6, partial)
Audited all 24+24 bundled records against the source's own wording. The earlier hand-correction of the
evening forms (أمسينا/أمسيت/المصير…) is correct. Remaining verified mismatches, now fixed:
- morning "حسبي الله…" said "(سبع مرات)" but had count 1 → 7 (evening already 7);
- "لا إله إلا الله وحده… (مائة مرة إذا أصبح)", "سبحان الله وبحمده عدد خلقه… (ثلاث مرات إذا أصبح)" and
  "اللهم إني أسألك علما نافعا… (إذا أصبح)" were in the evening list with the qualifier stripped → removed
  from evening (they remain in the morning list exactly as written);
- "… (ثلاث مرات إذا أمسى)" was in the morning list → removed from morning (kept in evening).
`AdhkarAssetTest` guards these rules. The full Hisn al-Muslim corpus is still the 64-record subset.

### Hadith provenance (T7)
- Room v20 → v21 (`MIGRATION_20_21`, non-destructive): `hadithKey`, `isnadAr`, `bookAr`, `chapterAr`, `takhrijAr`,
  `graderAr`, `gradingReferenceAr`, `variantGroupId`, `verificationStatus` (default UNVERIFIED), `verifiedAt`, `reviewer`.
  Bundled Forty-Hadith rows get `nawawi40-N` / `qudsi40-N` keys; nothing is marked verified.
- Detail screen shows an "التوثيق" block: source (collection/book/chapter/number), narrator, isnad or
  "الإسناد الكامل غير متوفر في المصدر المعتمد", takhrij, and "لم يتم التحقق من درجة الحديث" unless the row is
  VERIFIED with a named grader (a source's own grade text is shown separately, labelled as such).
- Current data: 82 hadith (Nawawi 40 + Qudsi 40), all UNVERIFIED, no grades, no isnad. Grading/isnad research
  (Dorar API needs an access request) is content work, not done.

### Dashboard, media and sync (T8, T9)
- Dashboard: topic cards (published/draft counts) → topic page (status tabs, search, post list) → editor with
  exactly title, text, optional video file; "نشر" / "حفظ كمسودة"; floating-card preview; archive/repost under
  "إجراءات أخرى". No ids, revisions, slugs or hashes on normal pages. Topic version is bumped automatically.
- External video links are refused by validation and no longer published (`videoUrl` is only an uploaded video).
  The legacy importer keeps old links internally so the bundled-post import stays idempotent; those posts
  need an uploaded video or archiving (backlog N4).
- Uploads: ffprobe check (undecodable → refused), H.264/AAC MP4 transcode only when needed (bounded by
  1920×1080 and the source, never upscaled), original kept as `SOURCE`, JPEG poster linked as thumbnail,
  width/height/duration/SHA-256 stored. Backend tests 34/34 on the `_test` DB.
- App: after each sync, post videos are downloaded (Wi-Fi-only preference → pending), verified by SHA-256,
  reused by hash. Incremental manifest/changes sync with ETag already existed and is unchanged.

### Task list
| ID | Task | Status |
|---|---|---|
| T1 | Audit notification selection and daily limits | DONE (above) |
| T2 | Cadence + 60% post distribution | IMPLEMENTED, TESTED (JVM tests written, not run locally) — CI NOT VERIFIED |
| T3 | Contextual adhkar and prayer notifications | IMPLEMENTED — verified virtues BLOCKED on content review; CI/DEVICE NOT VERIFIED |
| T4 | Overlay post viewer | IMPLEMENTED (geometry JVM-tested; overlay/video/drag DEVICE NOT VERIFIED) |
| T5 | 604-page Mushaf | IMPLEMENTED — official KFGQPC 1441 Hafs archive SHA-256 verified; 604 pages built and verified (index derived from the page images, PASS); package DEPLOYED and all 604 pages verified over the public URL; text reader + text removed (DB v22). CI pending; DEVICE (download, airplane-mode reading) NOT VERIFIED. See docs/MUSHAF_VERIFICATION.md |
| T6 | Full Hisn al-Muslim | PARTIAL — morning/evening corrections IMPLEMENTED; full corpus BLOCKED (no edition with verified redistribution rights) |
| T7 | Hadith provenance | IMPLEMENTED (schema, migration, UI; JVM + emulator tests written) — data verification BLOCKED on content review / Dorar API access |
| T8 | Dashboard redesign + 3-field editor | IMPLEMENTED, TESTED (backend 34/34, screenshots) — NOT DEPLOYED |
| T9 | Sync/versioning/media cache | IMPLEMENTED (video auto-cache, hash reuse, uploaded-only video) — NOT DEPLOYED / DEVICE NOT VERIFIED |
| T10 | Migrations, tests, docs | IN PROGRESS |

### Backlog added by this task
| ID | Item |
|---|---|
| N1 | Source-verified adhkar virtues for `assets/adhkar/benefits.json` (each with collection, number, grading, grader). |
| N2 | Full Hisn al-Muslim corpus: choose an Arabic edition whose redistribution is explicitly permitted, then import it by chapter with counts, references and instructions; extend the reader to category → chapter → item. |
| N3 | Hadith grading/isnad research (Dorar API access request) and reviewer workflow to mark rows VERIFIED. |
| N4 | Legacy bundled posts that only had an external (YouTube) link: upload the video through the dashboard or archive them. |
| N5 | Activate the dedicated PHP-FPM pool (100 MB uploads, longer timeouts) — shared server config, owner decision. |
| N6 | ~~Deploy the backend release and place the Mushaf package~~ — DONE 2026-12-07 (release 20261207150505 + graceful PHP-FPM reload). |
| N7 | Phone checks: overlay viewer (drag/snap/video/close) on real devices and OEM ROMs, 1-minute cadence under Doze, Mushaf download + reading. |
| N8 | Preferred-ayah notifications ("أولوية التذكير") can no longer be added: choosing an ayah lived in the retired text reader. Existing choices still notify (sura/ayah → official page). Design an ayah picker (sura + ayah number) in the Mushaf. |
| N9 | Quran search by text was removed with the unverified text; sura navigation only. Reintroduce only with a text verified against the KFGQPC edition. |
| N10 | Today's daily-ayah card (ContentCatalog) still shows curated ayah text; verify each against the official Mushaf or show it as a page reference. |
| N11 | Serve the backend with `$realpath_root` in the nginx block (or a dedicated FPM pool) so a symlink switch takes effect without reloading the shared PHP-FPM pool. |
| N12 | Observed (not caused by this work): amporia.net `/` returns HTTP 500 since at least 16:31 on 2026-12-07 and its certificate is expired. |

### Content deletion and media management (CMS-D1–D6)
| ID | Task | Status |
|---|---|---|
| CMS-D1 | Post delete actions (edit/preview/publish/unpublish/archive/restore/permanent delete, confirmation page) | IMPLEMENTED, TESTED (backend 41/41) — NOT DEPLOYED |
| CMS-D2 | Video replace/remove/delete with reference counting; superseded files removed on publish | IMPLEMENTED, TESTED (backend) — NOT DEPLOYED |
| CMS-D3 | Topic archive/restore/delete with impact counts and mandatory posts choice | IMPLEMENTED, TESTED (backend) — NOT DEPLOYED |
| CMS-D4 | Deleted/archived posts leave the device's pending notification queue | IMPLEMENTED (JVM tests written) — CI pending |
| CMS-D5 | Deletion tombstones sync to Android; cached video removed unless shared | IMPLEMENTED (JVM tests written) — CI pending, DEVICE NOT VERIFIED |
| CMS-D6 | Durable tombstones (no revival from replayed/older payloads or the bundled seeder); delivery history kept; server and device history views | IMPLEMENTED (JVM tests written) — CI pending |

### Corrective release: posts-only notifications, prompt deletion, clean text, video controls, bundled Mushaf (2026-12-07)
| ID | Task | Status |
|---|---|---|
| T1 | `MediaCacheAndJsonTest` failure: stale expectation after the tombstone-payload contract change | CI VERIFIED (49447da, unit + emulator green) |
| T2 | General notifications = published posts only; sentence/ayah paths removed; Room delivery history (v23); no 12-h repeat | CI VERIFIED (7ab17c9); DEVICE NOT VERIFIED |
| T3 | Deletion reaches phones: 15-min periodic check, app-open and alarm-triggered refresh, durable tombstones incl. bundled copies | CI VERIFIED (7ab17c9); DEVICE NOT VERIFIED. FCM push invalidation NOT IMPLEMENTED (no Firebase project) |
| T4 | HTML normalization (app ingestion + one-time stored-data cleanup; backend input) | CI VERIFIED (app 7ab17c9, backend 43/43, DEPLOYED); screens DEVICE NOT VERIFIED |
| T5 | Overlay video: real state, in-overlay download, switches to the Media3 player when ready | IMPLEMENTED — DEVICE NOT VERIFIED |
| T6 | Video download controls (auto, Wi-Fi only, pause, stop, resume, download now) | CI VERIFIED (7ab17c9); DEVICE NOT VERIFIED |
| T7 | Official Mushaf packaged in the APK (604 pages, 101.6 MB) | CI VERIFIED (7ab17c9: asset test, APK build, emulator); airplane-mode phone check NOT VERIFIED |
| T8 | Dashboard deployed (release 20261207155125) and verified against the live DB (read-only render) | DEPLOYED |
| T9 | Regression tests and docs | CI VERIFIED (7ab17c9) |

Backlog added:
| ID | Item |
|---|---|
| N13 | FCM content invalidation: needs a Firebase project (app `google-services.json` + a service-account key kept only on the VPS); then a data-only message `{revision}` after publish/delete that triggers the existing sync. |
| N14 | Server hadith table still stores 31 texts with `<br>` (shown cleanly in the dashboard); republish through the editor to store them normalized. |


### Lightweight Quran reader restored (2026-12-07)
| ID | Task | Status |
|---|---|---|
| R1 | Find the page-image change and the crash cause | DONE by inspection (see report); no crash log available |
| R2 | Text reader + Uthmani text restored; Room v24 recreates quran_ayah; seeder refills it | CI VERIFIED (aa2f588) |
| R3 | Duplicate basmala fixed (display-only split, dataset's own basmala, stored text unchanged) | CI VERIFIED (aa2f588); DEVICE NOT VERIFIED |
| R4 | 604 page images (101.7 MB) + manifest removed from the app | CI VERIFIED: debug APK artifact 128.6 MB (7ab17c9) -> 28.3 MB (aa2f588) |
| R5 | Verified Madinah page index kept (6 KB): page numbers, page/juz navigation | CI VERIFIED (aa2f588) |
| R6 | Bookmarks, last read, page-reader bookmarks/last page preserved | IMPLEMENTED — DEVICE NOT VERIFIED |
| R7 | Quran API via backend proxy | NOT IMPLEMENTED — local text is complete; Quran Foundation API needs client credentials (owner) |

### Repost delivery and notification eligibility — phase 1 of the Posts / Hisn al-Muslim request (2026-12-08)
Root cause of the missing death/Hereafter reminders: both live الموت والآخرة posts (video-only, legacy ids 1003/1004) were stored
with `notification_eligible = 0` on the server; the dashboard kept that 0 on every edit; on phones the sync rule "the server never
forces a post on over the user's choice" kept the local 0 forever; and the settings screen listed ARTICLE rows only, so nobody could
switch a video on. Repost itself worked server-side, but it was hidden at the bottom of the editor with no confirmation; the phone
deferred it like a bulk new post and picked it at random inside the cycle.

| ID | Task | Status |
|---|---|---|
| T02 | Repost on every published row and in the editor; sends the post unchanged (no revision, new event); confirmation shown | IMPLEMENTED, backend tests 50/50 — NOT DEPLOYED |
| T03 | Publish / silent edit (`نشر التعديل`) / edit + notify (`نشر التعديل وتنبيه المستخدمين`) / repost are distinct events | IMPLEMENTED, backend tests — NOT DEPLOYED |
| T04 | Diagnosis above | DONE by inspection of the live DB and code |
| T05 | Server: every published post eligible; `bin/enable-notifications.php` republishes old 0-rows through the feed (no re-notify). App: Room v26 (data only) turns published videos on, video posts listed in settings, video-only body text, explicit repost delivered next and never deferred | IMPLEMENTED, tests written — CI pending; repair script NOT RUN on production; DEVICE NOT VERIFIED |

Remaining from the same request (not started): T06–T08/T10 unify Good Character and Intention under Posts (conflicts with the
recorded invariant that they are independent destinations; owner decision needed), T09/T11 new sourced intention and Hereafter
content, T12–T15 complete Hisn al-Muslim with verified per-dhikr benefits, T16 sync check for the new content.

### Complete Hisn al-Muslim — phase 2 (2026-12-08)
| ID | Task | Status |
|---|---|---|
| T12 | All 132 chapters / 267 adhkar from the official hisnmuslim.com API, verbatim, in a searchable «حصن المسلم كاملًا» list | IMPLEMENTED, asset tests — CI pending |
| T13 | Under every dhikr: its Hisn number; a «فضل ثابت بدليل» virtue only where verified (8 adhkar, quoted verbatim from Bukhari 6306/2311/3293/3705/5009, Muslim 2692/597, Tirmidhi 3388 with collection, number, grade) | IMPLEMENTED — the other 259 adhkar show their reference only: no verified per-dhikr virtue source (sunnah.com refuses automated reads; the azkar-db notes have no number or grade) |
| T14 | Official text cross-checked against the community transcription: 267/267 identical (diacritics aside), counts identical; counts 83, 130, 148 corrected to the count stated in their own text; composite counts annotated | DONE (tools/build_hisn_full.py), tests |
| T15 | The five daily sections keep text, order, counts and ids, so counters, progress and reminder settings are untouched; each item gains its Hisn number | IMPLEMENTED, tests — DEVICE NOT VERIFIED |

### One Posts feed, intention and Hereafter collections — phase 3 (2026-12-08)
Decision recorded: the request asked for one Posts system. المنشورات now shows every published post of
every topic (المنشورات, حسن الخلق, النية) with topic filters and per-topic sections; حسن الخلق and النية keep
their own destinations (nothing removed, no data moved, so no migration and no loss).

| ID | Task | Status |
|---|---|---|
| T06/T07 | One المنشورات feed over all educational sections, topic chips + topic cards + favorites; category views unchanged | IMPLEMENTED, JVM tests — CI pending, DEVICE NOT VERIFIED |
| T08 | The four Intention-screen examples not already a post (eating, marriage, sleep, learning) + «جدّد نيتك» published as one post each, eligible for notifications | DEPLOYED via the content backend (stable ids) |
| T09 | 9 more intention posts (family spending, feeding family, planting, good word, walking to prayer, removing harm, helping, smiling, serving others), each quoting its hadith verbatim with number and grade | DEPLOYED via the content backend |
| T10 | Good Character content stays in its rows and topics; it now also appears in the unified feed | IMPLEMENTED (no data moved) |
| T11 | 10 Death/Hereafter posts: 6 Quran passages (bundled Uthmani text) + 4 hadith (Bukhari 6416, 6514, 6507; Muslim 1631) | DEPLOYED via the content backend |
| T16 | New posts reach installed APKs through the existing change feed; owner deletions are never revived (stable ids + deletion records) | backend tested (51/51); DEVICE NOT VERIFIED |

Incident 2026-12-08 13:27–13:28 UTC: `deploy.sh` removed the release it had just created (retention sorted by
mtime; tar restores the checkout's older directory mtime), leaving `/srv/wadhakkir/app` dangling for about a
minute. Rolled back to 20261208131625, fixed retention to sort by the timestamped name and never remove the
live release, redeployed as 20261208132821 (API 200). No data was affected.

### Explicit resend delivered now, one notification per event — phase 4 (2026-12-08)
Root cause of "repost only arrives when something changed": the server already recorded every repost as
a distinct event (unique `event_id`, no new revision), but the phone (1) only learns of it at its next
content sync — there is no FCM push (N13, no Firebase project) — and (2) then held it for the next rotation
slot, shown under the single fixed notification id 1001, so it replaced the previous reminder instead of
appearing as a new notification.

| ID | Task | Status |
|---|---|---|
| R1 | Identities kept apart: post = stable `postId`, content = revision, notification = resend `eventId`; an incremental sync that brings an unseen resend event shows it immediately with a notification id derived from the event (own PendingIntent), honouring reminders off/paused and Android permission | IMPLEMENTED, JVM tests (`ImmediateResendTest`, `ContentSyncTest`) — CI pending, DEVICE NOT VERIFIED |
| R2 | Duplicate sync of the same event is ignored (delivery history = persisted processed-event set); events older than 72 h or for expired posts are left to the normal rotation; a fresh install's first sync never bursts old resends; an unshown event still falls back to "delivered next" | IMPLEMENTED, JVM tests |
| R3 | Dashboard: button «إعادة إرسال الإشعار الآن» on every published row and in the editor; confirmation and history state only what is known: server event created — no FCM, no device receipt/render report | IMPLEMENTED, backend tests 51/51 — NOT DEPLOYED |
| N13 | FCM push for prompt delivery (needs a Firebase project: app `google-services.json` + service-account key on the VPS only) | BLOCKED on owner credentials |

Remaining from the same request (not in this phase): remove the separate حسن الخلق / النية tabs and move
their rows into the POSTS section (Room migration; the owner now asks for this, superseding the phase 3
decision); a sourced «المعنى والفائدة» for each of the 267 adhkar (no verified per-dhikr source yet) and
the hisnmuslim.com redistribution permission; Dhikr screen redesign (reference screenshots not attached).

### Hisn al-Muslim: book order, chapter meanings, grade flags, rights audit — phase 5 (2026-12-08)
Full audit, edition/rights evidence and inventory: `docs/HISN_AL_MUSLIM_AUDIT.md`.

| ID | Task | Status |
|---|---|---|
| H1 | Chapters stored in the book's order 1..132 (were in API order); dhikr texts, counts and titles byte-identical | IMPLEMENTED, asset tests — CI pending |
| H2 | «المعنى والفائدة» + occasion for all 132 chapters (daily sections use their chapter's) from the owner's guide, labelled as explanation; the guide's 8 reward statements held out for hadith review | IMPLEMENTED, asset tests — CI pending, DEVICE NOT VERIFIED |
| H3 | «لم يتم التحقق من الدرجة» under every dhikr without a verified record (Quran-only: own label) | IMPLEMENTED, tests |
| H4 | Search matches source text written with Arabic presentation forms (NFKC) | IMPLEMENTED, test |
| H5 | Reuse permission for the book text | BLOCKED — no licence found on IslamHouse or hisnmuslim.com; text already bundled since 11cd349, owner decision needed |
| H6 | Word-by-word match with the IslamHouse DOCX; per-dhikr meaning; favorites; previous/next chapter | BACKLOG |

### Duplicate posts: audit and fix at the source — phase 6 (2026-12-08)
Audit before any change (`backend/bin/audit-duplicates.php`, read-only, run on production 2026-12-08):
38 posts (38 published), 11 of them adopting a bundled app row; 0 duplicate post ids, 0 duplicate
legacy ids, 0 same-title or same-body groups, 0 duplicate change revisions, 0 duplicate resend event ids.
The server has one `topic_id` per post (no join table), so no API join can repeat a post; the change
feed is keyset-paged on its primary key `revision`.

Root causes, both on the device:
1. `content_item.remoteId` had no unique constraint, and the periodic and one-time sync jobs (different
   unique-work names) could run at the same time: two runs that both saw "no row yet" inserted the same
   server post twice.
2. A bundled post's server copy (11 such posts live) arriving before the background seeder wrote the
   bundled row was inserted as a new row; the seeder then added the bundled row as well. Builds older
   than the legacy adoption (2026-12-06) left the same pair.

| ID | Fix | Status |
|---|---|---|
| D1 | Sync runs serialised (mutex in the single engine instance) | IMPLEMENTED, JVM test |
| D2 | A bundled post's server copy takes the bundled row's id when that row does not exist yet; an occupied id is never overwritten | IMPLEMENTED, JVM tests |
| D3 | Room v27: merges existing duplicates by server identity only (deterministic legacy server id, or equal remoteId; never by text), moves favorites and delivery history (incl. resend keys) to the surviving row, then a unique index on `remoteId` | IMPLEMENTED, real-SQLite migration test — CI pending |
| D4 | Same-title posts with different ids stay separate; resends stay events, not posts; change feed paged with no repeat | backend test 52/52; migration test |
| D5 | Affected rows on phones: not measurable from the server (local data); the v27 migration repairs them on upgrade | DEVICE NOT VERIFIED |

### Sunrise Road identity, one Posts system, Ramadan hub, image/audio posts, Hisn favorites — phase 7 (2026-12-08)
Owner instruction: implement everything in one commit.

| ID | Task | Status |
|---|---|---|
| B1 | Sunrise Road logo is the only identity: checkerboard removed from the supplied PNG (tools/build_brand_assets.py); launcher (adaptive, round, legacy, themed), splash (white / navy at night), notification icon and the full logo all derived from it; every old logo, symbol, SVG master and brand-refresh concept removed | IMPLEMENTED — asset previews checked; DEVICE NOT VERIFIED |
| P1 | One Posts system: Room v28 moves حسن الخلق / النية rows and topics into POSTS (ids, favorites, notification choices kept); server migration 005 and section validation do the same; the two tabs are removed | IMPLEMENTED, JVM + real-SQLite migration tests — CI pending |
| P2 | «كل المنشورات»: one feed with search, topic chips with live counts (empty topics hidden), favorites, clear-filters; one card per post | IMPLEMENTED, JVM tests |
| R1 | Ramadan hub in that tab (route `ramadan`): «الاستعداد لرمضان» before, «رمضان» during; Egypt 1 Ramadan 1448 = 2027-02-08 seeded as `expected` (Dar al-Ifta confirms); dates per region from `/api/v1/ramadan`, cached, bundled fallback; local-calendar countdown in the region's time zone | IMPLEMENTED, JVM tests — server endpoint NOT DEPLOYED |
| R2 | «ماذا أعددت لرمضان؟»: private checklist (add/edit/date/done/reorder/delete, optional suggestions), intention and notes, kept per Hijri year in Room; progress is a count, never a score; no notifications | IMPLEMENTED, migration test — DEVICE NOT VERIFIED |
| M1 | Image and audio attachments: `post_attachments` (order, primary, alt text, caption, transcript), audio upload (MP3/M4A/AAC/OGG, server-probed duration), dashboard card (upload, preview, reorder, cover, edit, remove with confirmation); attachment edits are silent content revisions that never publish a pending draft | IMPLEMENTED, backend tests 54/54 — NOT DEPLOYED |
| M2 | App: attachments synced into Room, images cached after sync (<= 8 MB), audio with the video download rules; feed cover (image / audio / video marker), detail images with full viewer, audio player (local file only, no autoplay, audio focus, transcript) | IMPLEMENTED, JVM tests — DEVICE NOT VERIFIED |
| H7 | Hisn: favorites (by book number), previous/next chapter, edition provenance under every chapter | IMPLEMENTED — per-dhikr meaning and reuse permission still BLOCKED (see HISN_AL_MUSLIM_AUDIT.md) |

### Temporary assignment, six workstreams (2026-12-17)
Full record: `docs/CLAUDE_TEMPORARY_HANDOFF.md`. Overlay grouping was excluded by the owner and not touched.

| ID | Workstream | Status |
|---|---|---|
| T1 | Permissions, foreground services, privacy | IMPLEMENTED, CI VERIFIED (#116). Owner decision on the dormant Protected Day permissions; privacy draft needs owner facts; DEVICE NOT VERIFIED |
| T2 | Production backend for Ramadan and post media | Code and tests CI VERIFIED (#117, backend #15). **NOT DEPLOYED**: production is `e6e74d0` without migration 005; runbook in `docs/BACKEND_COMPATIBILITY_REPORT.md` |
| T3 | Reminder reliability | IMPLEMENTED, CI VERIFIED (#119). **REAL DEVICE TEST PENDING** (`docs/DEVICE_TEST_REMINDERS.md`) |
| T4 | Adhan at the prayer time | IMPLEMENTED, CI VERIFIED (#119). **OWNER AUDIO ASSET REQUIRED** (`docs/ADHAN_AUDIO.md`) |
| T5 | Hadith and dhikr evidence | IMPLEMENTED, CI VERIFIED (#123). 22 of 267 adhkar with a verified virtue, 0 of 82 hadith verified; scholar review and text reuse permission BLOCKED |
| T6 | Today: prayer, intention and Wird first | IMPLEMENTED, CI VERIFIED (#123). DEVICE NOT VERIFIED |

### Release 1.0.0 (2026-12-23)
Owner package `WaZaker-1.0.0-for-VPS-Claude.zip`. Full record: `progress/TASK-release-1.0.0.md`.

| ID | Task | Status |
|---|---|---|
| G1 | Package in `main` (`aaf9e18`) and the review fixes (`d232446`) | IMPLEMENTED, CI VERIFIED (run 51195636845: lint step, unit tests, debug APK, release bundle with R8, emulator tests) |
| G2 | Setup wizard, long prayer notifications, sunrise and night alerts, per-prayer settings and corrections, 2,808 cities | IMPLEMENTED, CI VERIFIED — DEVICE NOT VERIFIED |
| G3 | Backend release `20261222231752` with the public `/privacy` page | DEPLOYED — four owner values still open on the page |
| G4 | 156 new worship items and texts, 52 updated pools and texts | DEPLOYED as drafts, none published — scholar review pending |
| G5 | Signed AAB and APK | BLOCKED: needs the owner's four signing secrets, then a run of `Android Release` |
| G6 | Play Store texts, graphics, Console answers, upload-key script | IMPLEMENTED, limits and script checked — nothing uploaded |


### Fix 1.0.1 (2026-12-23)
On Android 13 and older the app crashed on every start after the setup (`LocalDate.ofInstant` needs API 34). Fixed in
`e8de56b`, with more reliable automatic location. Full record: `progress/TASK-fix-1.0.1.md`.
- CI VERIFIED: Android CI run 51371414775, build, API 34 emulator and the new API 29 reopen job. With the bug put back
  on a temporary branch, the API 29 job failed with the same error.
- NOT VERIFIED: the owner's phone, automatic location on a real device, and the signed R8 build.

### Simple dashboard (2026-12-24)
Owner request `CLAUDE_VPS_DASHBOARD_PROMPT.md`. Full record: `progress/TASK-dashboard-simple.md`.
- Five menu entries, a home page, morning and evening cards, no JSON, codes or UTC times, and a schedule field in Cairo time.
- Scheduled posts now go out: before this, nothing on the server ever published them.

### Notification lines, 1.0.2 (2026-12-25)
Full record: `progress/TASK-notification-lines.md`. Notifications are built from single numbered lines in 3 to 5 sections, with
«عرض المنشور» over the current screen; the dashboard has a line editor and one page each for the names and the intentions.
- CI VERIFIED: Android CI run 51823723469 on `c0513a8`. DEPLOYED: release `20261225175542`.
- Prayer times up to 1.0.1 were wrong by up to 21 minutes (Maghrib in Cairo, September). Fixed in `c0513a8`.
- NOT VERIFIED: a real phone.
