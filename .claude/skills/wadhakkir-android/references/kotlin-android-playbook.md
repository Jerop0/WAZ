# Kotlin / Android / Compose Playbook for WADHAKKIR

Use this as a targeted debugging and implementation reference. Do not blindly apply every optimization; verify the real bottleneck when the owner permits tests/profiling.

## Kotlin compile errors and API design

- Read the real declaration before guessing a type/import. A similarly named enum/class is not interchangeable.
- In a `data class`, constructor parameters intended as model properties must be `val` or `var`; otherwise call sites cannot access them as properties.
- Avoid public/protected functions exposing private or internal return types. Narrow the function visibility or widen the type intentionally.
- Give generic Android APIs explicit types where inference is ambiguous, e.g. `getApplication<Application>()`.
- When using Compose delegated state (`by mutableStateOf`, `by collectAsState...`), inspect required `getValue`/`setValue` imports and correct lifecycle APIs.
- Keep `when` expressions exhaustive against the actual enum/sealed hierarchy. Prefer updating branches after reading the declaration rather than adding a dummy `else`.
- Resolve Material3 API calls against the pinned BOM/version; don't fix an API mismatch by upgrading the entire dependency set without evidence.
- Keep Kotlin visibility and nullability honest. Avoid `!!` unless an invariant is truly enforced; use explicit state/error branches.

## Coroutines and Flow

- Use structured scopes owned by Application, ViewModel, lifecycle or WorkManager as appropriate. Do not use `GlobalScope`.
- Never do disk/network/database blocking work on the main thread.
- Avoid `runBlocking` on UI paths. A scheduler may need a synchronous wrapper only at a carefully defined boundary; prefer suspend APIs where possible.
- Keep cancellation cooperative. Don't catch `CancellationException` as a normal failure.
- Use `stateIn(viewModelScope, SharingStarted.WhileSubscribed(...), initial)` for screen state when suitable; use lifecycle-aware collection in Compose.
- Flow is usually cold; understand when a query starts and what happens when a collector appears/disappears.
- Do not silently swallow errors with `runCatching { ... }` around core seed/scheduling operations. Log a sanitized error and retain safe fallback behavior.
- Avoid launching multiple coroutines that seed the same table concurrently without a transaction/idempotent design.

## Room and offline data

- Keep Room migrations additive and ordered. Update the schema/version and migration tests. Never use destructive fallback.
- Use stable topic slugs and stable content IDs. Add uniqueness constraints for logical identity.
- Make seeders transactional where possible. A failed seed must be retryable; a single sentinel must not mask missing rows.
- Seed both fresh-install and upgrade paths. Migrations do not run on a fresh database already created at the latest version.
- Do not block the UI waiting for all remote data. Load bundled content first and sync later if required.
- Keep FTS/search/indexes aligned with real query patterns; avoid indexing every field.
- Treat user records and shared editorial content separately so syncing articles cannot overwrite private progress.

## Jetpack Compose

- Keep composables cheap and side-effect free. Do not access files, network, or perform heavy sorting in composition.
- Use `LazyColumn`/`LazyRow` for larger collections; supply stable `key` and appropriate `contentType` to reuse slots.
- Use `remember` for real expensive calculations or object identity, with correct keys. Don't memoize trivial property reads.
- Use `derivedStateOf` for state that changes frequently but whose derived output changes less frequently; don't wrap simple booleans/size getters by reflex.
- Defer rapidly changing state reads to layout/draw phases where appropriate.
- Keep parameters immutable where practical. Kotlin 2.0.20+ enables Strong Skipping by default, but don't force every model with `@Stable`/`@Immutable`.
- Avoid creating new large lists/lambdas/formatters on each recomposition when they can be derived elsewhere.
- Keep accessibility semantics and tap targets while improving card layouts.

## UI/data-flow debugging checklist

For a list or category page that appears empty, trace this exact chain:

1. Are topic and item rows present in assets/seed source?
2. Is seeder called from the Application/DI startup path?
3. Does it actually run after database initialization and finish before the screen is expected to show data?
4. Are exceptions swallowed or logged?
5. Is there a sentinel that skips repair when the data set is only partly seeded?
6. Does the DAO query use the same section/topic IDs as the seeder?
7. Is Room Flow collected by a lifecycle-aware collector?
8. Does ViewModel filter state start at "all" or a stale topic ID?
9. Is the route wired to the correct repository and section enum?
10. Does UI render topic cards/sections, or only filter chips?
11. Does detail navigation use the actual database row ID?
12. Is empty state shown prematurely while first-run seeding is still running?

For WAZ specifically, inspect `ContentSeeder`, `ContentLibrary.kt`, `ContentSectionScreen`, `ContentDetailScreen`, `AppRoot` and `WaDhakkirApp` first.

## Media3 / local video

- Bundle an owner-supplied small MP4 under app assets only if distribution rights are clear and APK size is acceptable.
- A model should distinguish local `videoAssetPath` from external `videoUrl`.
- Local asset path must match case-sensitive path in APK. Verify actual asset exists.
- Player should show loading and playback errors, release ExoPlayer when screen leaves, and avoid multiple simultaneous player instances.
- An external YouTube URL is not a local file; do not show it as offline or claim playback occurs inside the app if it opens ACTION_VIEW.
- For large video libraries, use a streaming provider/CDN later, not a huge APK.

## Android alarms and notifications

- On Android 13+, request `POST_NOTIFICATIONS` at a meaningful user-triggered point and handle denial gracefully.
- Use channels by category and stable PendingIntent identities.
- Distinguish exact alarm use from periodic background work. WorkManager periodic minimum is 15 minutes and actual execution can be deferred.
- Exact alarm special access can be denied/revoked; check `canScheduleExactAlarms()` and provide fallback.
- Recompute on boot, date/time changes, time-zone changes, city/prayer method changes and app updates.
- Reschedule only relevant alarms, and keep prayer and adhkar alarms separate from editorial reminder alarms.
- A 1-minute interval is not a delivery guarantee in idle/Doze. Do not use permanent FGS to bypass platform policies.

## Memory/performance top tricks

- Paginate long feeds; never load all high-resolution images/videos into one screen.
- Use thumbnails and lazy image loading; store media outside Room blobs unless a small binary use case requires otherwise.
- Use Room queries and indexes that match the filter/sort path.
- Bound notification candidate history and caches.
- Make network APIs conditional/versioned; batch remote requests and use ETags/cache headers.
- Keep parsing/deserialization off main thread.
- Avoid frequent full-database queries from composables.
- Use Baseline Profiles for common user journeys when release optimization is actually being prepared.
- Use R8 and release builds for performance measurement; debug build timing is not representative.
- Measure cold start, scroll jank, memory, DB query latency and battery impact before tuning.

## Official Android references

- Compose performance: https://developer.android.com/develop/ui/compose/performance
- Compose best practices: https://developer.android.com/develop/ui/compose/performance/bestpractices
- Compose stability: https://developer.android.com/develop/ui/compose/performance/stability
- Stability fixes: https://developer.android.com/develop/ui/compose/performance/stability/fix
- WorkManager periodic tasks: https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work
- AlarmManager: https://developer.android.com/develop/background-work/services/alarms
- Notification permission: https://developer.android.com/develop/ui/compose/notifications/notification-permission
