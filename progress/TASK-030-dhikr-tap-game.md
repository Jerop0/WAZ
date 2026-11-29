# TASK-030 — Dhikr Tap (interactive dhikr game mode)

- **Epic:** E13/E14 Adhkar · **Phase:** 2 · **Priority:** P1 · **Status:** tasks
- **Depends on:** adhkar feature already on `main` (DhikrEntity/Dao/Repository/Counter + MyWirdScreen)
- **Estimate:** M

## Why
Turn the traditional dhikr counter into a light, engaging interaction: the user taps a
single glowing orb that carries the selected dhikr, the orb vanishes with a subtle
animation, and the next one appears after 100 ms. Encourages continued remembrance
without turning it into an arcade score chase — the counter records interactions, not
verified spoken remembrance.

## Scope — build exactly this
Integrate Dhikr Tap INTO the existing adhkar feature. Do not create a new app, module,
package root, navigation graph or database. Reuse the existing dhikr table, DAO,
repository and design system.

Game rules (from the brief):
- One collectible orb at a time, random position within a safe-margined play area.
- Tap → animate collect → `DhikrRepository.increment(id)` → spawn next after **100 ms**.
- Never spawn a new orb on top of the uncollected one; never auto-remove an un-tapped orb.
- Modes: **Free** (no target, pause/resume, no losing condition) and **Target** (33 / 100 /
  500 / custom; session completes at target with a quiet completion state).
- Internal timing config (`100 ms`) lives in code, not UI; no user-facing speed selector.
- Persist the session count on pause/exit via the existing repository. Protect against
  duplicate counting from rapid repeated taps / race conditions (monotonic tap id).

Supported initial dhikr (seeded only if a dhikr with the same name is NOT already in the
table — never duplicate):
- استغفر الله
- الحمد لله
- الله أكبر
- لا إله إلا الله
- سبحان الله
- لا حول ولا قوة إلا بالله
- اللهم صل وسلم على نبينا محمد

## Files to create / change
- `feature/adhkar/domain/DhikrTap.kt` (new) — pure logic: `DhikrTapConfig`, `OrbSpawn`,
  `DhikrTapMode`, `DhikrTapSession` (with `onTap(tapId)` returning `(session, completed?)`).
- `feature/adhkar/ui/dhikrtap/DhikrTapEntryScreen.kt` (new) — pick dhikr + mode.
- `feature/adhkar/ui/dhikrtap/DhikrTapGameScreen.kt` (new) — play area, orb, counter, pause,
  exit, completion dialog.
- `feature/adhkar/ui/dhikrtap/DhikrTapViewModel.kt` (new) — holds session, delegates
  increment, handles pause/resume, saves on exit.
- `feature/adhkar/data/DhikrRepository.kt` (edit) — add `ensureSeeds(names: List<String>)`
  that `upsert`s each name only if absent (reuses existing `add(...)` logic). No schema change.
- `navigation/Destinations.kt` (edit) — add `DHIKR_TAP` and `DHIKR_TAP_GAME` routes.
- `navigation/AppRoot.kt` (edit) — compose the two new screens.
- `feature/adhkar/ui/MyWirdScreen.kt` (edit) — add a "لعبة الذكر" entry button.
- `app/src/test/java/com/wadhakkir/adhkar/DhikrTapTest.kt` (new) — pure unit tests.

Explicitly DO NOT:
- Change `DhikrEntity`, `DhikrDao`, or the Room schema.
- Add lives, health, obstacles, snake mechanics, leaderboards, competitive scoring.
- Add a user-facing speed selector.

## Acceptance criteria
- [ ] One orb at a time; next spawn after **100 ms** following a successful tap.
- [ ] Rapid-tap guard: 2 taps in the same frame produce exactly 1 increment.
- [ ] Orb position stays within the play area with a safe margin from edges.
- [ ] Free mode never completes; Target mode completes exactly at target.
- [ ] Counter updates survive pause/resume; the per-dhikr `DhikrEntity.progress` is updated
      via the existing repository (no duplicate rows, no schema change).
- [ ] 7 seed names are present after first entry; re-entering does NOT duplicate them.
- [ ] `./gradlew testDebugUnitTest assembleDebug` passes in CI.
- [ ] No new hardcoded colors/dimens (use design tokens); RTL correct; large touch target.

## How to verify
- Unit tests in `DhikrTapTest`:
  - `OrbSpawn` respects play-area bounds and safe margin; returns a different position than
    the previous one when space allows.
  - `DhikrTapSession.onTap` with the same `tapId` is idempotent (duplicate-tap guard).
  - Free mode never reports completion; Target(100) reports completion exactly on tap 100.
  - Seeds are added once; a second `ensureSeeds` call with the same list leaves counts unchanged.
- CI build + existing emulator smoke.
- **Device-only** (cannot verify in CI): rapid tap feel, haptics, animation smoothness,
  memory / timer behaviour across backgrounding and rotation. Mark these explicitly in the
  Work Log as owner-verification-pending.

## Out of scope
- New schema, new DAO, or any DB migration.
- Modifying unrelated features (Protected Day, Reminder, Prayer, Learning).
- Leaderboards, achievements, external packs.

## References
- `feature/adhkar/data/DhikrEntity.kt`, `DhikrDao.kt`, `DhikrRepository.kt`, `DhikrCounter.kt`.
- `docs/DESIGN_SYSTEM.md` tokens; `WaScreen`, `WaCard`, `WaPrimaryButton`.
- Brief paragraphs 2–10 (feature specification).

## Work Log

### Implementation session (owner-approved)
- **No schema change**: reused the existing `dhikr` table and `DhikrRepository`. Taps call
  `DhikrRepository.increment(id)` and the row's `progress`/`lastResetEpochDay` work as before.
- **Seeding**: added `DhikrRepository.ensureSeeds(names, target)` — upserts each name only if
  absent (trimmed, case-sensitive compare on `getAll()`), reusing the existing `add(...)` logic.
  Re-entering the game screen never duplicates rows.
- **Pure logic**: `feature/adhkar/domain/DhikrTap.kt` holds `DhikrTapConfig` (100 ms interval,
  orb radius, safe margin, min-move), `OrbSpawn` (random position inside the safe area, at
  least `minMoveDistance` from the previous orb when space allows; falls back gracefully in
  tight play areas), `DhikrTapMode.{Free,Target}`, and `DhikrTapSession` (monotonic `lastTapId`
  for duplicate-tap guard; `onTap` returns the next session and a `justCompleted` flag).
- **ViewModel layer**: `DhikrTapEntryViewModel` observes active adhkar and seeds on init;
  `DhikrTapGameViewModel` holds the session, writes the increment via the repository, and
  exposes `tap()/pause()/resume()/restart()/acknowledgeCompletion()`.
- **UI**: `DhikrTapEntryScreen` (pick dhikr + mode: Free/33/100/500/custom; start button
  disabled until a dhikr and a valid target are set) and `DhikrTapGameScreen` (top card with
  dhikr + session progress; `BoxWithConstraints` play area with one `Orb` composable
  positioned by `offset(x,y)`; bottom card with the big counter, pause/resume, exit; a
  completion dialog in Target mode). Spawn timing is a `LaunchedEffect(session.lastTapId)` that
  `delay(100)`s and relocates the orb — one coroutine, scoped, no manual timers. Orb has a
  subtle breathing scale + border (no flashing). Long-press haptic on tap.
- **Entry point**: added a "لعبة الذكر" button on `MyWirdScreen` + nav routes `DHIKR_TAP` and
  `DHIKR_TAP_GAME` (params: dhikrId, mode key, custom target) wired in `AppRoot`.
- **Verification so far**:
  - Pure JVM unit tests (`DhikrTapTest`): free never completes; target completes exactly on
    the target tap; duplicate `tapId` is a no-op; paused taps ignored; orb bounds + safe area;
    minMoveDistance respected when space allows; tight-area fallback.
  - Local JVM harness: BUILD SUCCESSFUL, 138 tests total.
  - KDoc trap scan: clean (no `[x..y]` / `[x, y]` / unbalanced-bracket link syntax).
- **Owner-verification pending (device-only)**:
  - Rapid-tap feel (16 ms frame budget) and animation smoothness.
  - Haptic firing on long-press channel across devices.
  - Memory / timer behaviour across backgrounding and rotation.

### Still open
- Move this file `progress/ → review/` only after the push's CI build job is green.
- Reviewer pass → `done/` once CI stays green.

