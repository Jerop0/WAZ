# Product backlog

Owner of every task: **Implementation Agent**. Product decisions: the product owner.
Priority P0–P3. Points are Fibonacci (relative effort, not hours). Statuses:
BACKLOG · READY · IN PROGRESS · BLOCKED · DONE. Live status is in `PROGRESS.md`.

**Definition of DONE:** acceptance criteria met, logic covered by automated tests, CI
build + tests green. UI tasks additionally need device/emulator verification
(WAZ-029/030) before DONE — until then they stay IN PROGRESS with evidence listed.

## Summary
| ID | Task | Pri | Pts | Depends on |
|---|---|---:|---:|---|
| WAZ-001 | Audit actual app and repository | P0 | 3 | — |
| WAZ-002 | Screen inventory and gap matrix | P0 | 2 | 001 |
| WAZ-003 | Navigation and information architecture | P0 | 3 | 002 |
| WAZ-004 | Stabilize foundation and shared components | P0 | 5 | 003 |
| WAZ-005 | Global settings entry point and settings screen | P0 | 5 | 004 |
| WAZ-006 | User preferences persistence | P0 | 3 | 004 |
| WAZ-007 | Complete My Purpose CRUD | P0 | 5 | 004 |
| WAZ-008 | Complete target hierarchy | P0 | 8 | 007 |
| WAZ-009 | Target details, progress and milestones | P1 | 5 | 008 |
| WAZ-010 | Link tasks and activities to targets | P0 | 5 | 008, 011 |
| WAZ-011 | Task creation and editing workflow | P0 | 5 | 004 |
| WAZ-012 | Date and time selection components | P0 | 5 | 004 |
| WAZ-013 | Today connected to real data (tasks + goals) | P0 | 5 | 010, 011 |
| WAZ-014 | Weekly schedule overview | P0 | 8 | 011, 012 |
| WAZ-015 | Daily timeline and schedule editing | P0 | 5 | 014 |
| WAZ-016 | Recurring schedule and conflict handling | P1 | 5 | 015 |
| WAZ-017 | Worship tracking and persistence | P1 | 8 | 004 |
| WAZ-018 | Focus Mode session engine | P1 | 8 | 011 |
| WAZ-019 | App selection and focus restrictions | P1 | 8 | 018 |
| WAZ-020 | Reliable alarms | P1 | 8 | 012 |
| WAZ-021 | Smart notification engine | P1 | 8 | 011, 016 |
| WAZ-022 | Unlock Moment | P2 | 5 | 019, 021 |
| WAZ-023 | Rescue My Day | P2 | 5 | 015 |
| WAZ-024 | Zad content experience | P2 | 5 | 004 |
| WAZ-025 | Personal PDF library and reader | P2 | 8 | 004 |
| WAZ-026 | Data export and backup foundation | P1 | 5 | 011 |
| WAZ-027 | Full application integration testing | P0 | 8 | most |
| **WAZ-028** | Room schema export + migration tests (v1→v2→v3→…) | P0 | 3 | 029 |
| **WAZ-029** | CI emulator job: instrumented DB + Compose UI tests | P0 | 5 | 004 |
| **WAZ-030** | Device verification pass (real phone) | P0 | 2 | 029 |
| **WAZ-031** | Externalize strings (`values-ar` + fallback) | P2 | 3 | 004 |
| **WAZ-032** | Target progress counts linked tasks | P1 | 3 | 010 |
| **WAZ-033** | Scholarly review of bundled Qur'anic text | P0 | 3 | — |
| **WAZ-034** | Weekly free-time availability selector | P0 | 5 | 014 |

### Epic — يومك في أمان / Protected Day (all-day commitment gate)
Reframes Focus Mode: not a 25-minute timer but an all-day protection state that keeps
selected distracting apps restricted until the user's chosen **required** daily commitments
are done, then releases browsing automatically for the rest of the day. Device-dependent
tasks are marked **[device]** — they cannot be proven in CI and need real-phone verification.

| ID | Task | Pri | Pts | Depends on |
|---|---|---:|---:|---|
| **WAZ-035** | Daily commitment model + protected state + release/rollover logic (pure) | P0 | 5 | — |
| **WAZ-036** | Protected Day persistence + daily lifecycle (auto-activate, restore, midnight review) | P0 | 5 | 035 |
| **WAZ-037** | App selection + allowlist/blocklist model and review UI | P0 | 3 | 036 |
| **WAZ-038** | App-restriction engine (UsageStats/AccessibilityService) + blocking screen **[device]** | P0 | 8 | 037 |
| **WAZ-039** | Unlock reminder on lock→unlock (`ACTION_USER_PRESENT` + notification) **[device]** | P0 | 5 | 036 |
| **WAZ-040** | Prayer timetable (method + location) + overdue reminders | P1 | 8 | 036 |
| **WAZ-041** | Learning resource attached to a target (video/course/book/PDF/link) | P1 | 5 | 010 |
| **WAZ-042** | Study-session timer + progress (extends Focus session) | P1 | 3 | 041, 018 |
| **WAZ-043** | Automatic release integrated into Today + Focus | P0 | 3 | 036, 038 |
| **WAZ-044** | Device / OEM compatibility pass (Doze, reboot, permission-denied) **[device]** | P0 | 5 | 038, 039 |
| **WAZ-045** | Typed 100-sentence editorial catalog (rights review) | P0 | 3 | — |
| **WAZ-046** | Sentence rotation engine (full-cycle no-repeat) | P0 | 3 | 045 |
| **WAZ-047** | Reminder schedule/preferences (fixed times + 1/5-minute modes) | P0 | 5 | 045, 046 |
| **WAZ-048** | Android notification delivery, channels and recovery | P0 | 8 | 047 |
| **WAZ-049** | Reminder screen + Today integration | P1 | 5 | 045–048 |
| **WAZ-050** | Protected Day unlock reminder integration | P0 | 5 | 036, 039, 048 |
| **WAZ-051** | Reminder/Protected Day end-to-end reliability verification | P0 | 5 | 045–050 |

Bold IDs were added by the audit. Estimate changes: WAZ-012 is implemented together with
WAZ-011 (a task cannot be scheduled without the pickers), so they share one sprint.

## Detailed acceptance criteria — next sprints

### WAZ-011 — Task creation and editing workflow (P0, 5)
Tasks are a new table `task`, separate from goals, linked to any goal by id.
- [ ] Fields: title, notes (optional), category, linked goal/target (optional, via `PurposePickerDialog`), priority, planned date (optional), start time (optional), end time or duration (optional), all-day flag, recurrence (never / daily / selected weekdays), completion.
- [ ] Create from Today, from a goal's detail, and from My Time.
- [ ] Save waits for success; validation errors are shown in Arabic; Save is idempotent (no duplicates on repeat taps).
- [ ] Edit, reschedule, complete, reopen, archive; restore archived.
- [ ] No date/time is invented: a task without them stays **unscheduled**.
- [ ] Schema migration v3→v4 is additive; existing goals untouched.
- [ ] Unit tests: validation, duration math, idempotent save, archive/restore.

### WAZ-012 — Date and time selection (P0, 5)
- [ ] Date picker, start-time picker, end-time picker (Material 3 `TimePicker`), duration shown and kept consistent.
- [ ] End before start is rejected with a clear message; all-day hides times.
- [ ] Stored as local calendar day + minutes-of-day (wall-clock, DST-safe).
- [ ] Editing an existing task pre-fills its values; values persist after restart.
- [ ] Unit tests: duration, validation, DST days, picker bridge.

### WAZ-010 — Link tasks and activities to targets (P0, 5)
- [ ] A task's linked goal is shown on the task and the task appears on the goal's detail.
- [ ] Archiving a goal never deletes its tasks; they show as unlinked-to-active-goal.
- [ ] WAZ-032 follows: goal progress includes linked tasks.

### WAZ-013 — Today on real data (P0, 5)
- [ ] Today lists today's tasks (scheduled by time, then unscheduled due today) plus today's goal steps.
- [ ] Complete/reopen in place; next item is obvious; first-use state is useful.

### WAZ-014 — Weekly schedule overview (P0, 8)
- [ ] Current week shown; previous/next week navigation; day selection; today marked.
- [ ] Scheduled tasks load from Room and appear on the right day/time; unscheduled tasks listed separately.
- [ ] Create from a chosen day; edit and move to another day/time.
- [ ] Changes survive restart; useful empty state; unit tests for week math (first day of week, DST).

### WAZ-015 — Daily timeline and editing (P0, 5)
- [ ] Vertical hourly timeline for the selected day; tap an empty hour to create at that time; tap a task to edit.
- [ ] Current-time indicator on today; overlapping tasks shown side by side or flagged.

### WAZ-016 — Recurrence and conflicts (P1, 5)
- [ ] Recurring tasks expand into occurrences per day; per-occurrence completion.
- [ ] Conflict warning when timed tasks overlap (user may still save).

### WAZ-034 — Weekly free-time availability selector (P0, 5)
Distinct from tasks: the user declares which hours they are usually free, and the
scheduler reads that declaration. Absence of a selection is **unspecified**, never "free".
- [x] 7 days × 24 hourly cells; tap to select, tap again to deselect.
- [x] Contiguous selections read back as ranges; multiple periods per day; each day independent.
- [x] Stored in its own Room table (`availability`), separate from tasks; schema v7→v8 additive; existing tasks untouched.
- [x] Survives restart; clear-day and clear-all with confirmation.
- [x] My Time shows the selected day's declared free ranges and an entry to edit them.
- [x] Scheduling an activity outside declared free time shows a warning but never blocks or auto-moves it; a day with no declaration raises no warning.
- [x] Unit tests (range merge, per-day independence, outside-availability, free-minus-busy) + migration/DAO round-trip on real SQLite.
- [ ] Device/emulator verification (WAZ-030) before DONE.

### WAZ-035 — Protected Day core logic (P0, 5)
Pure, JVM-tested decision core (`feature/protectedday/domain`). No Android, no persistence.
- [x] Commitment model: kind, REQUIRED/OPTIONAL, target quota, progress; completion is `progress >= target`, never inferred.
- [x] Release depends ONLY on the day's required commitments — never on long-term/annual goals; a day with no required items is already released.
- [x] Optional commitments never keep the phone restricted.
- [x] `isRestricting` respects active flag, daily start time, and the always-available emergency exit.
- [x] Progress updates are pure (set/add/done), clamp to `0..target`, and stamp/clear completion time.
- [x] Midnight rollover: unresolved required items are surfaced for review, never auto-completed; `nextDay` de-duplicates carry-forward by id and preserves partial progress — no endless accumulating lock.
- [x] Unit tests: release gating, optional-ignored, start-time/emergency gating, no-inferred-completion, rollover/carry-forward (11 tests).
- [ ] Device verification follows once the engine (038) is wired (WAZ-044).

### WAZ-036 — Protected Day persistence + lifecycle (P0, 5)
- [ ] Room tables for the day plan and its commitments; schema migration additive (v8→v9).
- [ ] Auto-activate at the chosen start; restore state after app restart / reboot (within Android limits).
- [ ] At the day boundary, show the carry-forward review (carry / reschedule / remove); never silently roll over or duplicate.
- [ ] Emergency exit and "disable feature" always available; never gates calls, camera, or Settings.

### WAZ-038 — App-restriction engine (P0, 8) **[device]**
- [ ] User selects installed apps; opening a blocked app is detected and a Wa-Dhakkir blocking screen shows what remains + a direct action + emergency exit.
- [ ] Narrowest suitable API (UsageStats / AccessibilityService) with explicit disclosure, consent, onboarding, visible status, and a way to disable; no screen/keystroke/message/browser-history collection; all local.
- [ ] Never prevents disabling or uninstalling the app; never bypasses Android security. Play policy review before release.
- [ ] Honest: nothing claims an app is blocked if the mechanism is not actually running.

### WAZ-039 — Unlock reminder (P0, 5) **[device]**
- [ ] On a genuine lock→unlock transition with required work remaining, show one relevant reminder; don't repeat while it stays unlocked; stable notification identity (no pile-up); short anti-duplicate throttle.
- [ ] Content reflects actual incomplete items (Qur'an, adhkār, late prayer, day goal, course, a short akhirah line). Respects notification privacy and channel settings; no guarantee of heads-up; no per-second polling.

### WAZ-040 — Prayer times + overdue (P1, 8)
- [ ] Five prayers from a user-chosen calculation method + city/saved location (no continuous GPS); prayer-entered notice; "I prayed" action; gentle overdue reminder after a user-set grace, not unlimited; completion is user-recorded only — never assumed.

### WAZ-033 — Scholarly review of bundled Qur'anic text (P0, 3)
- [ ] Every bundled āyah's Arabic (Hafs) and surah/āyah reference verified against a
      trusted muṣḥaf source; currently transcribed and marked **not yet verified**.
- [ ] No AI-generated Qur'anic text; editorial reflections stay typed-separate and unattributed.

### WAZ-005 / WAZ-006 — Settings (P0, 5 + 3)
- [x] Gear on every tab + entry in المزيد; theme persisted and applied.
- [ ] Scheduling group (first day of week, 12/24-hour time) — added with WAZ-014.
- [ ] Notifications / focus / alarms / data groups — added with those features.

### WAZ-029 — CI emulator job (P0, 5)
- [ ] A CI job boots an emulator and runs `connectedDebugAndroidTest`.
- [ ] Instrumented tests: Room DAO round-trips, migration 1→2→3(→4), key Compose flows (create goal, create task, settings theme).

### WAZ-045 — Typed 100-sentence editorial catalog (P0, 3)
- [ ] Model INTENTION and HEREAFTER categories and type every prompt as EDITORIAL_REFLECTION, never scripture.
- [ ] Preserve stable IDs, original wording and category order only if owner confirms rights to publish the supplied text; otherwise obtain owner-approved content.
- [ ] Keep user-added prompts local and distinguish built-in from custom.
- [ ] Tests cover category filtering, hidden/disabled items and custom prompts.

### WAZ-046 — No-repeat sentence rotation (P0, 3)
- [ ] Sequential and shuffled rotation.
- [ ] Every eligible prompt appears once before a new cycle.
- [ ] Shuffled mode avoids immediate repeat at the cycle boundary.
- [ ] Favorites mode falls back to selected pool when there are no favorites.
- [ ] Persist cycle/order/cursor across restart.
- [ ] Pool changes reconcile deterministically; test empty pools and boundaries.

### WAZ-047 — Reminder schedule/preferences (P0, 5)
- [ ] Fixed local reminder times, selected weekdays and category pool.
- [ ] Primary short-interval choices: 1 minute (advanced user-started active session) and 5 minutes.
- [ ] Quiet hours, active-hours window, daily cap, pause/resume/stop and last/next status.
- [ ] 1-minute mode must be visibly active and have an honest reliability note.
- [ ] No periodic WorkManager job for 1/5-minute delivery.
- [ ] Time-zone and wall-clock changes reconcile the next schedule.

### WAZ-048 — Android notification delivery (P0, 8)
- [ ] Separate channels for scheduled remembrance, repeating reminder and low-interruption reminder.
- [ ] Check POST_NOTIFICATIONS and channel state; show honest status and Android settings route.
- [ ] Stable notification ID replaces the previous repeating prompt.
- [ ] Generic lock-screen preview by default; opt-in text.
- [ ] Content tap opens exact reminder; minimal useful actions.
- [ ] Reconcile after reboot, update, time/time-zone and exact-alarm permission changes.
- [ ] Skip stale events; never replay a backlog.
- [ ] Unit, repository and instrumented tests.

### WAZ-049 — Reminder UI and Today integration (P1, 5)
- [ ] One focused Arabic-first screen: enable, time/interval, pool, rotation, pause/resume, last/next and test action.
- [ ] Every visible control persists real state and reflects permission/channel status.
- [ ] Approved WADHAKKIR identity and Atlantic Fresh tokens.
- [ ] No redesign of unrelated screens; Compose/Maestro flow tests.

### WAZ-050 — Protected Day unlock reminder integration (P0, 5)
- [ ] Reuse WAZ-039; do not create a second unlock receiver/scheduler.
- [ ] One relevant reminder per genuine lock→unlock while current-day required items remain.
- [ ] No reminder while continuously unlocked or after release.
- [ ] Stable ID, duplicate throttle, private preview and channel/permission checks.
- [ ] Physical-device lock/unlock verification.

### WAZ-051 — Reminder and Protected Day verification (P0, 5)
- [ ] Domain rotation/schedule/quiet-hour/cap/pause tests.
- [ ] Room template/snapshot/progress/carry-forward/recovery tests.
- [ ] Instrumented channel, notification action and permission-denial tests.
- [ ] Emulator CI passes; APK tied to tested commit.
- [ ] Physical-device results separated from emulator.
- [ ] Progress/status/work logs contain evidence.

## Later sprints (summary criteria)
- **WAZ-017 Worship:** prayer log per day (5 prayers, user-controlled), Quran plan + daily portion + progress, adhkar with sourced texts only, history; no gamified shaming.
- **WAZ-018/019 Focus:** session start/pause/resume/end that survives process death (uses existing math), history, foreground service, user-selected apps, honest permission flow (Accessibility/UsageStats), emergency exit; no DNS/VPN/keylogging/browser monitoring.
- **WAZ-020 Alarms:** create/edit, one-time + weekly, sound, vibration, snooze, exact-alarm permission flow, reboot rescheduling, optional math challenge; honest DND/OEM limits.
- **WAZ-021 Notifications:** channels per category, task/worship reminders, grouping, de-duplication, quiet hours, permission-denied path.
- **WAZ-022/023:** Unlock Moment (configurable, never unavoidable); Rescue My Day (remaining time, 5–30 min suggestions linked to goals, reschedule, no shaming).
- **WAZ-024/025:** Zad with source metadata for every religious item; PDF library via SAF with persisted URI permission, reader, progress, bookmarks.
- **WAZ-026:** local export/import of all user data without duplicates.

## Mapping from the earlier task files
The earlier `tasks/` files remain as history; this backlog supersedes them.
TASK-007 → WAZ-008/009 · TASK-010–014 → WAZ-018/019 · TASK-015 → WAZ-004 ·
TASK-016 → WAZ-004 (fonts done) · TASK-017 → WAZ-029 · TASK-018 → WAZ-028 ·
TASK-019 → WAZ-004 · EPIC-E06/E07 → WAZ-011–016 · E09 → 020 · E10 → 021 · E11 → 022 ·
E12 → 023 · E13–E15 → 017 · E16/E17 → 024 · E18 → 025 · E19 → 008/009 · E20 → 005/006 ·
E23 → 004.


## OpenCode continuation rule
TASK-022 through TASK-029 are the physical task files for this handoff. Their status follows tasks → progress → review → done in workflow/WORKFLOW.md. Do not duplicate local PD2 or reminder-core work; reconcile first.

## Notification & content platform follow-ups (added after the overlay / rotation / sync work)
Not started or not verified — do not treat as done:
- **Physical-device checks:** floating card on real devices/OEM ROMs; background delivery after hours in Doze; Android 13–15 permission flow; reproduce and confirm the Notifications-screen crash on the affected phone.
- **Make the backend public (owner decisions):** pick the sub-domain + DNS record, TLS certificate, install the proposed nginx block and (preferably) a dedicated PHP-FPM pool, cron for `publish-scheduled.php`, create the first editor, then set `ContentApiConfig.BASE_URL`.
- **Dashboard:** in-browser media picker (currently pasted media ids), editing the 100-sentence catalog categories, per-editor audit filters.
- **App:** in-app (foreground) presentation of the floating card, explicit "download video" button in the post detail screen (the cache + Wi-Fi-only rule exist), per-category weight sliders, diagnostics screen for the rotation history.
- **Play:** disclose `SYSTEM_ALERT_WINDOW` for the floating reminder in the Data safety / permissions declaration.
- **Retention:** prune old `content_revisions` and `rate_limits` rows on the server by policy.

## Found during the six workstreams (2026-12-17)

- **Protected Day (owner decision):** remove its Accessibility, Usage Access and service from the first Play release, or bring the feature back with disclosures. If it returns: the plan is observed for the start day only, the allowlist knows few phone and camera apps, and `UnlockReminderReceiver` cannot receive screen events from the manifest.
- **Dashboard:** show where each media file is used, and warn when an upload is attached twice.
- **Server:** `publish-scheduled.php` has no cron entry on the VPS, so scheduled posts do not publish by themselves.
- **Server:** decide whether media of an unpublished post should stay reachable by its ID.
- **Adhkar:** 73 adhkar without a meaning and 240 without verified evidence: `docs/content-review/adhkar_review_queue.csv`.
- **Hadith:** 82 records to verify: `docs/content-review/hadith_review_queue.csv`.
- **Wird:** let the user reach «وردي» from the Adhkar screen as well as from Today.

## Found during Phase 1 worship content (2026-12-21)

- **Scholarly review (owner):** name a reviewer for the 424 pending records in `content/ar` and the 22
  held items; approval happens in the dashboard (`/admin/e/worship`), never by import.
- **Production rollout — DONE:** migrations 006/007 and the first 326 drafts on 2026-12-22; release 1.0.0 with 156
  more drafts on 2026-12-23 (see `progress/TASK-release-1.0.0.md`). Nothing from the library is published.
- **Worship reminders (built 2026-12-22, phone check pending):** Duha, night, last third, Witr and work are
  scheduled by `WorshipReminderScheduler` (channel `worship_reminders`, all off by default, quiet hours
  respected). Sunrise was added in 1.0.0. Still open: waking and study reminders; a Duha end-time
  option in the UI; verifying exact delivery, reboot and time-zone changes on a real phone.
- **Old prayer texts:** the fallback in `PrayerContextContent` still shows a hadith reference inside the
  notification («البخاري ٦٤٧»); remove it once the reviewed catalog is live.
- **Hadith second sources:** dorar.net and sunnah.com refuse automated requests; 14 held hadith need a
  manual grade check (see `content/ar/CONTENT_REVIEW.md`).
- **Bukhari numbering:** hadith-api numbers drift from sunnah.com in places; flagged sources link the
  encyclopedia until a reviewer confirms the number.

### After release 1.0.0 (2026-12-23)

- **Privacy page (owner):** `backend/data/privacy.html` still shows four `[[...]]` values. The nginx logs of this site rotate
  daily and keep 14 files, so a line lives 15 days at most. The page is public but must not be given to Google Play yet.
- **Signing (owner):** run `play-store/create-upload-key.sh`, add the four GitHub secrets, then run `Android Release`.
- **Phone checks (owner):** the eight points in `docs/CLAUDE_VPS_RELEASE_PROMPT.md`, section 6. The release build is the
  first one with R8; only a phone shows that it starts and keeps its settings.
- **Two unused texts in the dashboard:** `tpl_dhuhr_specific` and `tpl_maghrib_specific` are no longer in the package. They stay
  as drafts; archive them from the dashboard if they are not wanted.
- **Lint is reported, never blocking** (`abortOnError = false`). Decide after reading the first release report.
- **Time pickers** in the Adhan and worship reminder screens always use 12 hours; the setup follows the user's setting.
- **GitHub Actions versions:** the runs warn that `checkout`, `setup-java` and `upload-artifact` v4 use the deprecated Node.js 20,
  and that `setup-java` v4 gets no more updates. Nothing fails today; move to the next major versions in a change of its own.
