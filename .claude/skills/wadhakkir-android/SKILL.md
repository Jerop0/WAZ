---
name: wadhakkir-android
description: Focused engineering guidance for the WADHAKKIR Android app. Use for Kotlin, Jetpack Compose, Room, content seeding, Quran/adhkar, notifications, media, app architecture, performance, bugs, or Google Play readiness in the Jerop0/WAZ repository.
---

# WADHAKKIR Android Engineering Skill

## Goal

Implement the requested change correctly in the existing WADHAKKIR codebase with minimum wasted context and no unnecessary architecture. The app is Arabic-first, RTL, offline-first and built with Kotlin, Jetpack Compose Material 3, Room, DataStore, Coroutines, Navigation Compose and Media3.

## Fast execution protocol

1. Resolve the repository's actual `HEAD` and working tree. Read only the files, declarations, call sites, schema and workflow relevant to the task.
2. Read `references/repository-state.md` for current verified facts, but treat the live repository as authoritative if it has moved.
3. Identify the complete data path: source/asset → seeder/repository → database/Flow → ViewModel → route → Composable → user action.
4. Fix the root cause, not only the visible symptom. Search all call sites before changing a signature, entity, route or dependency.
5. Keep changes small and cohesive. Reuse current dependencies and architecture. Do not upgrade libraries without a demonstrated need.
6. Preserve offline behavior, existing user data and the approved visual identity.
7. Provide a concise completion report: changed paths, actual behavior, unresolved blockers, commit SHA if pushed, and verification status.

## Token and time discipline

- Do not narrate every inspection step.
- Do not write a long audit or implementation plan unless requested.
- Do not create extra docs, TODO files, progress logs or duplicate policies unless requested.
- Do not ask for confirmation when the user has already supplied the needed detail.
- Do not stop at an explanation if the task asks for implementation.
- Do not say "done" when only scaffolding or placeholders exist.
- Prefer focused file reads, targeted searches and direct fixes over dumping entire repositories into context.

## Project invariants

- Package: `com.wadhakkir`; repository codename: WAZ; user-facing identity: وَذَكِّر / WaZaker.
- Arabic-first RTL. Preserve existing light/dark themes, current color tokens, logo and typography.
- Bottom navigation: اليوم، المنشورات، حسن الخلق، النية.
- المزيد: الإعدادات، الصلاة، القرآن، الأحاديث، الأذكار، التركيز.
- Shared purpose: الاستعداد للآخرة والسعي لدخول الجنة; there is no personal-purpose editor.
- Posts topics initially: الموت والآخرة، التوبة والاستغفار، الرزق والتوكل. New topics must be data-driven.
- Good Character and Intention are independent destinations, not Posts categories.
- Quran must be read locally/offline. Hadith must retain source/collection/reference/grade provenance.
- Daily self-accountability has five prayers plus adhkar and Quran markers; completion is user-marked, never inferred.
- The 100 editorial reminder sentences are a separate source from post/video/hadith/Quran notification content. Preserve their text, categories, preferences and rotation.
- Notifications are user-controlled. Never promise exact delivery every minute on all Android devices.
- Do not remove working features or Room data because their screen was removed.

## Religious content rules

- Never fabricate Quran wording, hadith wording, attribution, grading, scholar quotations, tafsir or fiqh rulings.
- Keep Quran, hadith, sourced scholarly explanation and editorial reflection visibly distinct.
- Store exact source and reference metadata. If grade is unknown, leave it unknown; do not infer it.
- For new educational text, write only when the owner explicitly authorizes it. Use primary/recognized sources and make the source visible.
- Intentions: one small notification-worthy item per individual intention; title plus one or two lines. Do not pack five intentions into one notification post.
- Good character: keep its hadith and article collection distinct. Verify exact narration and grade before inserting.

## Data and Room rules

- Room is the local source of truth for app-owned structured content and user progress.
- Every seeder must be idempotent, safe for fresh installs and upgrades, and recoverable after partial failure.
- Do not rely only on a single sentinel if it can hide incomplete/failed seeding. Validate/upsert required topics and rows or use a transaction with a versioned seed marker.
- Never swallow seed errors silently. Log a sanitized error and expose a clear diagnostic without leaking user data.
- Do not start a screen before required seed state is understood. Room Flow should update UI after inserts, but test actual cold-start/upgrade paths when allowed.
- Every schema change needs a non-destructive migration and schema continuity. Never use destructive fallback.
- Use stable IDs/slugs for topics and content. Use unique constraints or deterministic IDs to avoid duplicates.
- Keep network access out of the UI layer. Use repository boundaries and cached local data.

## Compose and Kotlin rules

- Keep Composables small and side-effect free. Collect Flows with lifecycle-aware APIs.
- Use stable keys and `contentType` in Lazy lists where appropriate.
- Do not sort, parse large data, or perform I/O in a Composable body.
- Use `remember` only for genuinely reusable/expensive calculations and use correct keys.
- Use `derivedStateOf` for a meaningful derived state that avoids frequent invalidation, not for trivial getters.
- Do not annotate everything `@Stable`/`@Immutable`; diagnose actual recomposition cost first.
- Keep UI state immutable and callbacks explicit. Avoid mutable objects shared across layers.
- Use structured concurrency, cancellation-aware suspending functions, and `Dispatchers.IO` for blocking I/O.
- Do not use `GlobalScope` or blocking `runBlocking` on main/UI paths.
- Check visibility leaks: public functions must not expose private/internal return types.
- In Kotlin data classes, every constructor field used as a property must be declared `val` or `var`.
- Trace generic Android types explicitly when inference fails (e.g. `getApplication<Application>()`).
- Match domain enum/type names exactly; inspect source declarations instead of guessing imports.
- Keep `when` exhaustive against the real sealed/enum type.
- Inspect pinned Kotlin, AGP, Compose BOM, Room and Media3 versions before using APIs.

## Media rules

- Distinguish local bundled `videoAssetPath` from external `videoUrl` in the model and UI.
- Never label a YouTube URL as offline or bundled.
- Local Media3 player must show loading/error states, release ExoPlayer in `DisposableEffect`, and avoid multiple simultaneous players.
- Do not download/re-host third-party video without permission. Owner-supplied videos can be bundled for small V1 assets or hosted later.
- A file existing in `assets/` is not enough: it needs a content row, topic association, route, and tested playback URI.

## Notifications and Android policy

- Separate local schedules (prayer/adhkar/user-selected interval) from server push (newly published content, optional).
- Android 13+ requires `POST_NOTIFICATIONS` runtime permission. Explain the value before requesting; user may decline and still use the app.
- Exact alarms are special access, not an automatic promise. Use only for genuinely user-facing precise events and provide inexact fallback.
- Do not use `USE_EXACT_ALARM` unless the app's core category qualifies under Play policy; prefer a justified `SCHEDULE_EXACT_ALARM` flow where necessary.
- WorkManager periodic work has a 15-minute minimum and does not guarantee exact execution time.
- Do not keep an always-on foreground service alive just to force frequent general reminders.
- Accessibility, UsageStats, overlay, special-use foreground service and installed-app inventory require separate policy/privacy review. Request only if the user has an approved feature needing them.
- Read `references/notifications-and-play-policy.md` before changing permissions, alarms or background services.

## Performance and scale

- Do not design for "millions" by immediately adding microservices, sharding or distributed systems to an offline-first Android app.
- Keep V1 content local and cacheable. Add cloud only for a concrete requirement such as remote editorial publishing, account sync or scalable owner-hosted video.
- Measure before optimizing. Prefer stable data flow, indexed queries, bounded memory, pagination, thumbnails and cache policies.
- Use `references/system-design-15.md` when designing a future backend.
- Use `references/firebase-cloudflare.md` before proposing Firebase, R2, Stream or a backend migration.

## User working agreement

The owner generally reviews the app personally and has explicitly asked not to waste agent tokens on Gradle/build/test/emulator runs or manual CI monitoring. Follow that instruction unless the latest task explicitly says otherwise. Work directly on `main`, with no PR/branch, when implementation is requested. Do not push without authorization if the current task only asks for analysis or a prompt.

## Reference index (load only what the task needs)

- `references/repository-state.md` — verified current repo paths, post/video counts, routes, manifest and targetSdk findings.
- `references/kotlin-android-playbook.md` — Kotlin compile issues, Flow/Room, Compose, Media3, alarm debugging and performance tips.
- `references/system-design-15.md` — the reel's 15 backend concepts and how to apply them without premature complexity.
- `references/firebase-cloudflare.md` — when to use no cloud, Firestore/FCM, R2 or Stream.
- `references/notifications-and-play-policy.md` — notification channels, Android scheduling limits and permission UX.
