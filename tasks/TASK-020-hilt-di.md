# TASK-020 — (optional) Hilt DI migration

- **Epic:** E00 · **Phase:** 1 · **Priority:** P3 (optional) · **Status:** tasks · **Depends on:** several features landed · **Est:** M

## Why
`AppContainer` (manual DI) is fine now. Once the graph grows (repos, engines,
ViewModels), Hilt reduces boilerplate.

## Scope (only if/when the manual container becomes painful)
- Add Hilt (match KSP/Kotlin versions carefully — common CI breakage), `@HiltAndroidApp`,
  `@HiltViewModel`, modules providing DB/DAOs/repos. Migrate incrementally.

## Acceptance criteria
- [ ] DI via Hilt; all ViewModels injected; CI green.
- [ ] Version set stays consistent (ADR-002).

## Note
Do NOT do this early. It is optional and easy to get wrong on versions. Prefer shipping
features first.

## Work Log
- (empty)
