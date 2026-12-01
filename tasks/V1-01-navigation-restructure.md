# V1-01 — Bottom navigation restructure (4 destinations + More)

- **Epic:** V1 · **Priority:** P0 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** — · **Est:** M
- See `docs/HANDOFF_V1_RESTRUCTURE.md` §1, §3, §6.

## Why
The approved V1 IA has exactly four primary destinations. غايتي (Purpose) and وقتي
(MyTime) leave the bottom bar; Focus moves to More. No dead routes.

## Scope (code-level)
- `navigation/Destinations.kt` — change `TopDestination` to exactly:
  `TODAY("today","اليوم",Home)`, `POSTS("posts","المنشورات",MenuBook)`,
  `CHARACTER("character","حسن الخلق",Favorite)`, `INTENTION("intention","النية",Spa)`.
  Remove PURPOSE, MY_TIME, FOCUS, MORE from the enum. Keep their route **constants** in
  `Routes` (PURPOSE/MY_TIME/FOCUS now reached as secondary routes, not tabs).
- Add `const val POSTS/CHARACTER/INTENTION/MORE` routes as needed. Keep MORE reachable via
  a top-bar action on each tab (gear already opens Settings; add a grid/more action, or keep
  a MORE route opened from Today's app-bar). المزيد is NOT one of the four tabs.
- `navigation/AppRoot.kt`:
  - `tabRoutes` now = the 4 new routes. Add `composable(POSTS/CHARACTER/INTENTION)` wiring
    (screens from V1-03/04/05; until built, use `ComingSoonScreen` placeholders that say
    which V1 task builds them — honest, not fake).
  - Keep every existing secondary `composable(...)` (purpose, mytime, focus, prayer, quran,
    reminder, wird, settings, …). Focus is now reached from More, not a tab.
  - Fix `openTab()` anchor: `popUpTo(TopDestination.TODAY.route){saveState=true}` stays valid
    since TODAY remains the home/start.
- Provide a المزيد (More) entry point: add an app-bar action (icon `GridView`) on each of the
  four tab screens, or a single More action on Today, navigating to `Routes.MORE`.

## Files
`navigation/Destinations.kt`, `navigation/AppRoot.kt`, `feature/more/MoreScreen.kt` (V1-13).

## DB
None.

## Acceptance
- [ ] Bottom bar shows exactly اليوم/المنشورات/حسن الخلق/النية.
- [ ] Focus/Prayer/Quran/Hadith/Settings all still reachable (via More).
- [ ] No route references a removed destination; no crash on any tab; back-stack collapses
      to Today. `git grep` finds no dangling `TopDestination.PURPOSE/MY_TIME/FOCUS/MORE`.

## Work Log
- (empty)
