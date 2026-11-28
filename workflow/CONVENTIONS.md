# Coding & repo conventions

## Language & packages
- Kotlin only. Package root: `com.wadhakkir`.
- Layout: `core/` (shared: designsystem, data/db, di, time, …), `feature/<name>/`
  (each feature has `data/`, `domain/`, `ui/` as needed), `navigation/`.
- One feature = one package under `feature/`. Do not reach into another feature's
  internals; share via `core/` or a repository interface.

## Architecture
- UI (Compose) → ViewModel (StateFlow) → Repository → DAO/Room / platform API.
- ViewModels expose a single immutable `UiState` via `StateFlow`; screens collect
  with `collectAsStateWithLifecycle`.
- Pure logic (timing, scheduling math, conflict detection) lives in `domain/` as
  plain Kotlin with NO Android imports, so it is unit-testable on the JVM. This is
  mandatory for the three engines.
- Manual DI via `core/di/AppContainer` for now. Add dependencies there.

## Naming
- Composable screens: `XxxScreen`. Reusable components: `WaXxx`.
- Room: `XxxEntity`, `XxxDao`, `XxxRepository`.
- Tests: `XxxTest` under `app/src/test/...` (JVM) or `app/src/androidTest/...` (device).

## Strings
- UI strings are Arabic. For the foundation they are inline; a later task
  (EPIC-E20) extracts them to `res/values-ar/strings.xml` with an English
  `res/values/strings.xml` fallback. Until then, keep Arabic inline but grouped.
- Never hardcode religious text in code. It comes from the content data layer
  (EPIC-E17) with sources attached.

## Commits
- Small, focused commits. Message format: `TASK-XXX: <imperative summary>`.
- Reference the task ID. Note any version/dependency changes.
- Co-author/attribution footer lines are added by the session that commits; keep
  model identifiers OUT of code, comments, and commit bodies.

## Dependencies
- Declare in `gradle/libs.versions.toml` only. Reference as `libs.*`. No inline
  coordinates. Keep AGP/Kotlin/KSP/Compose as a matched set.

## Tests
- Every `domain/` class gets JVM unit tests. Engines especially: test recovery,
  edge times, conflicts, quiet hours, dedupe.
- Device-dependent behavior gets instrumented tests where feasible, plus documented
  manual steps.

## Formatting
- Kotlin official style (`kotlin.code.style=official`). 4-space indent, 100-ish col.
- A ktlint/detekt gate is a planned task (TASK-019); until then match surrounding
  style.
