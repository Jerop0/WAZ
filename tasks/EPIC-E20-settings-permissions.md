# EPIC-E20 — Settings / profile / permissions / locale  (Phase 5)

**Status:** 🧩 epic.

## Scope
- User profile; app settings; theme (light/dark/system); locale + layout direction
  (replace the forced-RTL hack with a real setting; extract strings to
  `res/values-ar/` + English fallback).
- Central permissions screen: explain each permission (notifications, exact alarm,
  accessibility, overlay, usage access) with rationale, request just-in-time, show
  current grant status, deep-link to system settings.
- Notification intensity + per-category settings live here or in E10.

## Acceptance
Settings persist; theme + locale switch cleanly; permissions screen explains + routes +
reflects status; strings externalized.
