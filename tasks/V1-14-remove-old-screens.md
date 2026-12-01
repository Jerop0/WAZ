# V1-14 — Remove old screens/concepts (safely, no data loss)

- **Epic:** V1 · **Priority:** P1 · **Status:** PARTIAL — removed from nav+Today; code+data preserved · **Depends on:** V1-01, V1-07 · **Est:** M

## Why
Retire غايتي/وقتي/Protected-Day banner/old dashboards/zad/old library from the UI without
destructive DB changes or deleting user data.

## Scope (code-level)
- Remove navigation entry points + bottom-nav items for: غايتي (Purpose), وقتي (MyTime),
  يومك في أمان / Protected-Day banner on Today, old daily-goal/schedule/next-step/
  task-progress cards, standalone My Wird (if folded into Today), old primary Focus tab
  (Focus now in More).
- Keep the underlying code + Room tables + data (purpose/tasks/availability/protectedday).
  **Do NOT** drop tables, **do NOT** destructive-migrate. Inspect dependencies before
  deleting any file; if a screen's VM/repo is still referenced, leave it.
- Delete only now-orphaned `composable(...)` routes whose entry points are gone AND which
  nothing else navigates to. Verify with `git grep` that no route string is dangling.
- Remove obsolete `ComingSoonScreen` placeholders for retired concepts.

## DB
None. (Explicitly non-destructive. Data retained.)

## Acceptance
- [ ] Old IA no longer reachable from the UI; no dangling routes/imports; all retained data
      intact; prayer/Quran/Focus/reminder still work; build has no unresolved references
      (verify by inspection).

## Work Log
- (empty)
