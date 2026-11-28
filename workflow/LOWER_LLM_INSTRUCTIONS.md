# Instructions for the next AI model (READ THIS FIRST, FULLY)

You are continuing the **وَذَكِّر (Wa-Dhakkir)** Android app. A previous, more
capable model set up the project, the design system, the first features, the CI,
and this whole task system. **Your job is to pick up ONE task and finish it well —
not to redesign anything.** Follow these rules literally.

---

## 0. Golden rules (do not break these)

1. **Do not start from scratch. Do not re-architect.** The stack, design system,
   package layout and conventions are already decided (see `docs/DECISIONS.md`).
   If something seems wrong, write it in the task's Work Log and keep going — do
   not rewrite it.
2. **One task at a time.** Read `workflow/WORKFLOW.md`. Pick a single file from
   `tasks/` whose dependencies are in `done/`. Move it to `progress/` FIRST.
3. **Only do what the task says.** Found more work? Create a new task file in
   `tasks/`. Never silently expand scope.
4. **Never claim something works unless CI proved it.** "Done" = CI built the APK
   and unit tests passed. Not "the code looks correct."
5. **Never fake, stub-and-claim, or delete tests to get green.** A stub is allowed
   ONLY if you clearly label it (`// TODO(TASK-XXX)`) and the task says to stub it.
6. **Never commit secrets** (keystores, API keys, passwords). `.gitignore` already
   blocks the common ones.
7. **Write Arabic UI text** (this is an Arabic-first, RTL app). Keep code, comments,
   identifiers, and commit messages in English.
8. **Respect religious-content rules** in `docs/CONTENT_ACCURACY.md` absolutely. A
   hadith without a verified source does not ship. Never invent Quran or hadith.

---

## 0.5 Branch & push workflow (canonical `main`)

- **`main` is the canonical development branch.** All ordinary development changes are
  committed **directly to `main`**.
- **Do not** create temporary/Claude-named working branches.
- **Do not** open pull requests for routine, owner-directed changes. (PRs stay
  available for optional external contributions only.)
- Workflow: work on `main` → implement the task → run tests → commit → push
  `origin main` → verify GitHub Actions → report the real result.
- Preserve commits and history; follow the task lifecycle in `WORKFLOW.md`.

## 1. What already exists (so you don't rebuild it)

See `done/` for the detailed record of each completed task. In short, these WORK:

- A compiling Kotlin + Jetpack Compose Android project (Gradle, wrapper pinned to
  8.11.1, version catalog in `gradle/libs.versions.toml`).
- **Atlantic Fresh design system** — `app/src/main/java/com/wadhakkir/core/designsystem/`.
  Colors, theme (light + dark), typography, spacing, shapes, and reusable
  components (`WaCard`, `WaPrimaryButton`, `WaSecondaryButton`, `SectionHeader`,
  `ComingSoonScreen`).
- **Navigation shell** — 5 bottom-nav sections (Today, Worship, My Time, Zad,
  Library), RTL forced app-wide. `navigation/AppRoot.kt`.
- **MY PURPOSE feature (partial)** — Room-persisted life purpose + daily purpose,
  a setup screen ("لماذا أنا هنا؟"), shown on the Today dashboard.
- **Focus Engine domain math** — pure, unit-tested session/recovery logic in
  `feature/focus/domain/FocusSession.kt` (+ tests). The Android service/blocking
  layers are NOT built yet — they are tasks.
- **CI** — `.github/workflows/android-ci.yml` builds a debug APK and uploads it.

What is intentionally NOT built: weekly scheduler, activity engine, alarms,
notification engine, unlock moment, rescue my day, Quran reader, adhkar, ZAD, PDF
library, settings. These are tasks/epics in `tasks/`.

---

## 2. Exact loop to follow for every task

```
1. Read docs/DECISIONS.md, docs/DESIGN_SYSTEM.md, workflow/CONVENTIONS.md (once).
2. Pick a task file from tasks/ (deps satisfied). 
3. git mv tasks/TASK-XXX-*.md progress/   &&  commit "TASK-XXX: start"
4. Implement exactly its Scope. Reuse design-system components. 
5. Add/adjust unit tests. Keep the build compiling.
6. Fill the task's ## Work Log with files changed + decisions.
7. git mv progress/TASK-XXX-*.md review/  && commit "TASK-XXX: <desc> → review"
8. Push to the `main` branch (or your assigned working branch).
9. Watch GitHub Actions. If green → tell a human / move to done/. If red → read the
   log, fix, push again. Do NOT move to done/ while red.
```

If you cannot build locally (no Android SDK in your environment — common), rely on
CI as the previous model did. Read the CI logs via the GitHub tools.

---

## 3. How NOT to break the build (the usual Android failures)

- **Version mismatches.** Never bump AGP, Kotlin, KSP, or Compose versions casually.
  They are a matched set in `libs.versions.toml`. Kotlin and KSP versions must move
  together (KSP = `<kotlin>-<ksp>`). If you must upgrade, upgrade the whole set and
  say so in the Work Log.
- **New dependency?** Add it to `gradle/libs.versions.toml` (a `[versions]` entry +
  a `[libraries]` entry), then reference `libs.xxx` in `app/build.gradle.kts`. Never
  write a hardcoded `"group:name:version"` string.
- **Compose needs the compiler plugin.** It is applied via `alias(libs.plugins.kotlin.compose)`.
  Do not remove it.
- **Room entities** must be registered in `WaDhakkirDatabase` `entities = [...]`,
  and any new enum/complex field needs a `@TypeConverter` in `core/data/db/Converters.kt`.
  When you change a schema, bump `version` and add a Migration (see TASK-018).
- **`collectAsStateWithLifecycle`** comes from `lifecycle-runtime-compose` (already
  a dependency). New composables that collect flows should use it.
- **Icons** like `Icons.Outlined.Timer` need `material-icons-extended` (already a
  dependency).
- **Manifest components** (services, receivers, activities) must be declared in
  `AndroidManifest.xml` or they silently won't run.
- Keep `minSdk = 26`. Many APIs you'll touch (exact alarms, foreground service
  types, notification channels) have behavior that changes by API level — guard with
  `Build.VERSION.SDK_INT` and document the minimum that works.

---

## 4. Design: never freelance the look

- Use ONLY the semantic tokens: `MaterialTheme.colorScheme.*`, `WaTheme.colors.*`,
  `WaTheme.spacing.*`, `MaterialTheme.typography.*`, `MaterialTheme.shapes.*`.
- Never write a raw `Color(0x...)` or a raw `.dp` gap in a screen. If a token is
  missing, add it to the design system (and note it), don't inline a hex.
- Reuse `WaCard`, `WaPrimaryButton`, etc. If you need a new shared component, put it
  in `core/designsystem/component/` so every screen can reuse it.
- White-first (60/30/10). Big readable Arabic text. Generous spacing. See
  `docs/DESIGN_SYSTEM.md`.

---

## 5. When a feature needs a real phone

Some features (live app-blocking, full-screen alarm over the lock screen, usage
stats, boot recovery) CANNOT be verified in CI or a container — they need a physical
device and granted permissions. For those:

- Implement the mechanism correctly using the documented Android APIs.
- Write the parts that CAN be unit-tested (pure logic) and test them.
- In the task's "How to verify", clearly separate "verified in CI" from "requires
  manual device test" and list the exact manual steps.
- NEVER claim device-only behavior works. Say "implemented; needs device verification."
- Be honest about platform limits (DND/Total-Silence can mute alarms; OEMs kill
  background services; exact-alarm and full-screen-intent permissions are restricted
  on Android 13/14+). Provide transparent fallbacks, never fake guarantees.

---

## 6. If you get stuck

- Re-read the task's Scope and the referenced docs.
- Check `done/` records for how similar things were already solved.
- Leave the task in `progress/` with a detailed Work Log of where you stopped and
  what's blocking. A clear blocked task is better than a broken "finished" one.

Welcome. Build one good brick. The wall is already standing.
