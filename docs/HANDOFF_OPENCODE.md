# WAZ — OpenCode Handoff and Execution Contract

**Read this before changing code.** This is the continuation brief for OpenCode or any lower-capability coding agent taking over WAZ.

- Repository: Jerop0/WAZ
- Canonical branch: main
- Product: وَذَكِّر — WADHAKKIR
- Package: com.wadhakkir
- Remote main inspected: 2026-11-29, commit 38196496a36c0ca953c2aefb1f95f56d5a604740
- Latest inspected CI: run #30, successful build + API-34 emulator job.

## 1. Recover Claude's local work before coding

The product owner reports that PD2 was implemented in the previous Claude working
session. The recovery audit on this machine found no PD2 persistence, no daily
commitment snapshots and no WAZ Room schema v9 in the local checkout or in remote
`main`. PD2 remains unrecovered; do not recreate it without the owner's decision.

A separate Reminder reference archive (`WADHAKKIR-REMINDER-SOURCE-REFERENCE.zip`)
was located. It is the **original Reminder Android project**, not the missing
Claude-generated WAZ implementation. It contains the actual 100 Arabic reflection
sentences, `ReminderEngine`, `ReflectionSchedule`, `AlarmScheduler`, receivers,
`AndroidReminderNotifier`, `SentenceRepository`, reminder screens and 86 test
annotations across selected test files. Its source archive has **no root project
LICENSE**; do not copy code verbatim or publish the exact 100 sentences until reuse
rights are confirmed.

**Remote-main discrepancy:** the WAZ-native Reminder module and PD2 persistence are
not visible in remote `main`. Remote main is at 3819649; Room is still v8; the
tracked Protected Day code is the pure WAZ-035 domain model/tests; no WAZ Reminder
implementation package, 100-sentence catalog, or PD2 persistence entities/DAOs are
visible. The remote progress file reports 131 tests, not 143.

Do not recreate missing work until the correct archive/checkout is supplied or the
owner explicitly decides to rebuild.

Run first:

    git status --short
    git branch --show-current
    git log -12 --oneline --decorate
    git fetch origin
    git log --oneline origin/main..HEAD
    git diff --stat origin/main...HEAD
    git diff --name-status origin/main...HEAD
    find app/src/main/java/com/wadhakkir/feature/protectedday -type f
    find app/src/main/java/com/wadhakkir/feature -iname '*remind*' -o -iname '*sentence*'
    find app/src/test -iname '*remind*' -o -iname '*sentence*'
    find app/src/androidTest -type f

Inspect Migrations.kt, WaDhakkirDatabase.kt, AppContainer.kt, docs/PROGRESS.md and all four task folders.

Recovery rules:
1. Never use git reset --hard, git clean, force-push or destructive checkout.
2. Preserve all uncommitted files and local commits.
3. If PD2 exists locally, review and test it; do not duplicate entities or create a second v8→v9 migration.
4. If reminder files/tests exist locally, inspect and reuse them; verify the reported 143 count from actual test output.
5. If commits are local but not pushed, verify ancestry and push only if the update is a safe fast-forward to main.
6. If changes are uncommitted, preserve them, test them and commit them in focused commits.
7. If the local checkout does not contain the reported work, report the discrepancy and search for the correct local checkout before rebuilding.
8. Do not trust progress narration if source/tests are absent.

## 2. Verified remote baseline

The remote main snapshot contains:
- Kotlin, Jetpack Compose, Material 3, Room, DataStore, Coroutines.
- Single app module, package com.wadhakkir; manual DI in AppContainer.
- My Purpose hierarchy, goal details/editor, reflections and archive.
- Tasks with date/time/duration/recurrence/goal linkage.
- My Time weekly view, daily agenda, hourly timeline and 168-cell declared free-time.
- Today with daily ayah, akhirah reflection, purpose and schedule.
- Focus sessions with persistent timer, pause/resume, completion, emergency exit and history.
- WAZ-035 pure Protected Day gate domain and JVM tests.
- Room schema v8 with migrations 1→8.

Not present in that remote snapshot:
- PD2 Room persistence and daily lifecycle.
- App selection and actual app blocking.
- Reminder sentence catalog/rotation/Android delivery/UI.
- Unlock reminder integration.
- Prayer timetable/overdue reminders and learning-session integration.

## 3. Latest verified build

GitHub Actions run #23 for e4f8de5 succeeded:
- Build job: lint, unit tests, assembleDebug and APK upload.
- Emulator job: API-34 emulator, real-SQLite migration/Room tests and Compose UI smoke.
- Artifacts: wadhakkir-debug-apk, instrumented-test-report and build-reports.

Run locally:

    gradlew.bat testDebugUnitTest assembleDebug
    gradlew.bat assembleDebugAndroidTest

Linux/macOS:

    ./gradlew testDebugUnitTest assembleDebug
    ./gradlew assembleDebugAndroidTest

Debug APK output: app/build/outputs/apk/debug/app-debug.apk

A successful Gradle build does not prove that notifications displayed, alarms fired or apps were blocked. Report emulator and physical-device evidence separately.

## 4. Approved brand identity

The owner approved the supplied WADHAKKIR identity board:
- Blue path curving toward a bright horizon/sun.
- Aqua accent, clean geometric symbol.
- Arabic وَذَكِّر wordmark, WADHAKKIR as supporting English wordmark.
- Tagline: تذكّر غايتك، واحفظ وقتك.

Colors:
- Atlantic Blue #245B91
- Aqua #19A98F
- Deep Text #14263D
- Ice Blue #EAF1F7
- White #FFFFFF

Use bundled IBM Plex Sans Arabic, Arabic-first RTL, Atlantic Fresh tokens, light-first UI and a separately designed dark theme. Do not redesign the logo or import the reference Reminder app's visual identity. Use a simplified monochrome glyph for Android status-bar notification icons, not the full-color wordmark.

## 5. Product purpose and priorities

WADHAKKIR is not a generic task manager or notification spam app. It helps a Muslim remember the Hereafter, maintain daily Quran and adhkar, protect time, organize meaningful targets and leave a beneficial legacy.

Core pillars:
1. Daily remembrance of death/Hereafter, without shaming.
2. Daily ayah with verified text/reference/source.
3. My Wird: Quran pages and user-defined adhkar quotas.
4. My Purpose and Targets: life → long-term → annual → monthly → weekly → daily → activity.
5. My Time: tasks plus explicitly declared weekly free-time.
6. Protected Day: all-day commitment gate, not just a 25-minute timer.
7. Focus: protect work time and link to a target/task.
8. Notifications that remind without accumulating or harassing the user.

Posts/videos supplied by the owner belong in a secondary Posts area. Zad and Library are secondary, not primary pillars. Do not add duplicate goal/task systems or unnecessary options.

Never add DNS/DoH/VPN filtering, browser-history collection, keylogging, spyware or hidden monitoring.

## 6. Protected Day decisions already approved

Use these rules; do not reopen the product decision:
- Template + daily snapshot.
- One reusable daily commitment template; each local date gets its own independent snapshot.
- Copy title/target/requirement/unit to the snapshot. Editing the template does not rewrite history.
- Apply template edits to today's snapshot only through an explicit merge action.
- One-off items belong only to that day's snapshot.
- Existing tasks/goals may be linked, but do not duplicate TaskEntity records.
- Only current-day REQUIRED items block browsing. OPTIONAL, long-term and annual goals never block.
- Empty required list means browsing is released.
- Never infer completion.
- At midnight, show unresolved commitments for review. Never auto-carry everything.
- Carry-forward is explicitly selected per item, preserves partial progress and source lineage, and is deduplicated.
- Old snapshots never keep today's gate locked.
- Once released, do not reactivate automatically due to editing the template.
- Emergency exit remains available. Never gate calls, camera, essential system functionality or Settings needed for recovery.
- User selected UsageStatsManager first, with AccessibilityService only as an explicitly disclosed, opt-in enhanced mode. User must always be able to disable it and uninstall the app.

## 7. Reminder + 100-sentence module

The owner wants only reminder, notification and 100-sentence functionality from the uploaded Reminder reference, not the rest of that application.

Required concepts:
- Scheduled sentence reminders at selected times and weekdays.
- Repeating sentence notifications.
- 100 Arabic prompts: 50 intention + 50 death/Hereafter.
- Sequential/random no-repeat rotation.
- Favorites/custom prompts if supported.
- Quiet hours, active hours, daily cap, pause/resume and test preview.
- Notification channels, permission/channel checks, privacy-safe lock-screen preview.
- Stable notification ID to update/replace instead of accumulating.
- Reboot, time/time-zone and permission-state reconciliation.
- WAZ-specific one-per-genuine-unlock reminder while today's required commitments remain incomplete.

The 100 prompts are editorial reflections, NOT Quran, hadith or transmitted adhkar. Keep types separate. The reference archive has no declared root LICENSE; do not copy its Kotlin implementation verbatim. Confirm rights before publishing the exact 100 texts into this public repo. If not confirmed, request owner-approved text or author an independent set with editorial labeling.

The reference offers 5/10/15/30/60-minute intervals. The owner explicitly wants 1-minute and 5-minute reminders. Keep the visible experience simple: 1 minute (advanced, user-started active session only with reliability notice) and 5 minutes. Additional intervals only by owner request.

Android truth:
- WorkManager periodic work has a 15-minute minimum; it cannot implement 1/5-minute delivery.
- Fixed-time alarms may use AlarmManager exact delivery when permitted, with an honest inexact fallback.
- A user-started short-interval session may need a visible foreground service/ongoing notification, but Doze/OEM limits still apply.
- Never claim guaranteed every-minute delivery on every device.
- Skip stale missed notifications instead of replaying a backlog.

## 8. Notification behavior

Channels: scheduled remembrance, repeating reminder, low-interruption reminder. Alarm-style channel only for actual wake-up alarms.

Check POST_NOTIFICATIONS and global/channel state. Show honest blocked/disabled state and a route to Android settings. Stable ID for repeated sentence stream. Generic lock-screen preview by default with opt-in text. Tap opens exact reminder. Minimal actions (open/continue, pause). Respect quiet hours, weekdays, pause and daily cap. Reconcile after reboot, app update, time/time-zone changes and exact-alarm permission changes. Do not poll every second.

Unlock reminder: one relevant reminder per genuine lock→unlock cycle while required work remains; no repeat while continuously unlocked; stable notification identity; stop when today's gate releases; respect private preview and channel state.

## 9. How OpenCode must work

- Work in the existing checkout directly on main. No new repo, branch, fork or PR.
- Read START_HERE.md, CONTRIBUTING.md, workflow/WORKFLOW.md, workflow/CONVENTIONS.md, workflow/TASK_TEMPLATE.md, docs/DECISIONS.md, docs/ARCHITECTURE.md, docs/DESIGN_SYSTEM.md, docs/CONTENT_ACCURACY.md and current backlog/progress before coding.
- One task at a time; follow tasks → progress → review → done.
- Claim task by moving its file tasks/ → progress/ in a visible commit.
- Update task Work Log with exact changed files, commands and tests.
- Move to review only when acceptance criteria/tests are satisfied. Only a reviewer/owner moves to done after CI.
- Keep build green after each task.
- Dependencies only through gradle/libs.versions.toml; don't upgrade AGP/Kotlin/Compose casually.
- Pure rules in pure Kotlin domain; platform APIs in data/platform adapters; UI→ViewModel→repository.
- Use Room transactions, stable IDs, idempotent operations and additive migrations.
- Do not mark device-only behavior verified from JVM tests.
- Never invent progress.

## 10. Required work-session report

For each task report: task ID/status, what works, what's missing, exact files changed, test commands/results, unit test count, CI URL and job results, APK artifact/commit, emulator vs physical-device evidence, blockers and next three tasks.

## 11. Immediate execution order

1. TASK-022: reconcile local PD2 work and current main. Do not redo work if present.
2. Verify actual reminder catalog/rotation local work and reported 143 tests. Reuse if present.
3. Continue TASK-023→TASK-029 in dependency order, skipping/closing tasks whose acceptance criteria are already demonstrably met.
4. Integrate unlock reminders with Protected Day only after PD2/notification state is persistent.
5. Finish with emulator and owner-phone verification.
6. Do not jump to secondary features while these core requirements are incomplete.

The source of truth is code + tests + Git history + CI + Work Logs, not agent narration.