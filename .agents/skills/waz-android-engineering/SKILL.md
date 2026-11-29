---
name: WAZ Android Engineering
description: Engineering and QA rules for the WADHAKKIR Android application in this repository.
---

# WAZ Android Engineering Skill

Before every task:
1. Read docs/HANDOFF_OPENCODE.md and docs/PROGRESS.md.
2. Read workflow/WORKFLOW.md, workflow/CONVENTIONS.md and workflow/TASK_TEMPLATE.md.
3. Read the single task file currently in progress.
4. Inspect the actual Git state and source; agent narration is not evidence.

## Project constraints
- Kotlin + Jetpack Compose + Material 3 + Room + DataStore + Coroutines.
- Package root com.wadhakkir.
- Manual DI through core/di/AppContainer.kt unless a change is justified.
- Local-first and privacy-conscious.
- Arabic RTL, IBM Plex Sans Arabic and existing design tokens.
- Approved logo: blue path toward light/horizon, aqua accent, وَذَكِّر wordmark.
- Colors: #245B91, #19A98F, #14263D, #EAF1F7, #FFFFFF.
- Direct routine work on main; no branches, forks, PRs or new repositories.
- Never use destructive Room migration or erase user data.
- Avoid unnecessary dependencies and broad refactors.

## Architecture
- Compose screen → ViewModel (StateFlow) → repository → DAO/platform API.
- Pure Kotlin rules in feature/<name>/domain with JVM tests.
- Android APIs in data/platform adapters, not pure domain.
- Room transactions for multi-record changes.
- Stable IDs and idempotent operations.
- Centralize notification scheduling; do not make independent timers per screen.

## Protected Day
- Template + daily snapshots; historical snapshots immutable by default.
- Carry-forward is an explicit per-item user decision; preserve partial progress and lineage.
- Only today's incomplete REQUIRED commitments block browsing.
- OPTIONAL, long-term and annual goals never block.
- Empty required list is released. Never infer completion.
- Emergency exit and phone/camera/essential system functions remain available.
- Never prevent disable/uninstall or bypass Android security.
- UsageStats first; Accessibility is optional, disclosed and explicitly consented.

## Reminder
- 100 prompts are editorial reflections, not Quran/hadith/transmitted adhkar.
- Do not copy source-app Kotlin code verbatim; its archive had no declared root license.
- Confirm rights before publishing the exact texts in the public repo.
- No-repeat rotation until the eligible pool completes; random mode avoids immediate cycle-boundary repeat.
- Stable notification ID; update/replace, do not pile up.
- Check notification permission and per-channel blocked state.
- Generic lock-screen preview by default.
- Respect quiet hours, selected days, pause and daily cap.
- Never use periodic WorkManager for 1/5-minute delivery.
- One reminder per genuine unlock cycle; no per-second polling.

## Verification
- Run tests and assembleDebug per task.
- Run connectedDebugAndroidTest for database/UI tasks when emulator is available.
- Use Android Studio Compose UI Check, previews and Layout Inspector.
- Use Maestro for journeys when configured.
- Device-only behavior requires physical-device evidence.
- Record commands, outputs, CI URLs, APK commit and limitations.
- Never mark DONE solely because UI or code exists.