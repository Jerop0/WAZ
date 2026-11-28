# TASK-003 — App shell + 5-section navigation (RTL)

- **Epic:** E02 · **Phase:** 1 · **Priority:** P0 · **Status:** review
- **Depends on:** TASK-002

## What was built
- `navigation/Destinations.kt` — `TopDestination` (TODAY/WORSHIP/MY_TIME/ZAD/LIBRARY)
  with Arabic labels + icons; `Routes.PURPOSE_SETUP`.
- `navigation/AppRoot.kt` — `Scaffold` + `NavigationBar` + `NavHost`. Today is the
  start; Worship/My Time/Zad/Library render `ComingSoonScreen` (honest placeholders);
  purpose setup is a full-screen route (bottom bar hidden).
- `MainActivity.kt` — single activity, `enableEdgeToEdge`, forces
  `LayoutDirection.Rtl`, wraps content in `WaDhakkirTheme`.
- `WaDhakkirApp.kt` — Application building `AppContainer`.

## Acceptance criteria
- [x] 5 bottom-nav sections, Arabic labels, RTL.
- [x] Navigation state preserved across tab switches (saveState/restoreState).
- [ ] Compiles + renders in CI build.

## Out of scope
Real content for Worship/My Time/Zad/Library (their epics). Per-user locale toggle
(EPIC-E20).

## Work Log
- RTL is forced globally for now via CompositionLocal; revisit when locale settings
  land.
