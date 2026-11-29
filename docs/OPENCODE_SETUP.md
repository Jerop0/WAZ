# OpenCode engineering setup

Last verified: 2026-11-29 with OpenCode V2.4.1.

## Installed and discoverable skills

The project-local WAZ skill is:

- `waz-android-engineering` — `.agents/skills/waz-android-engineering/SKILL.md`.
  It owns the product identity, repository handoff, one-task lifecycle, architecture
  constraints, verification gates and Git publishing rules.

The selected Chris Banes Kotlin/Compose cluster is installed under
`.agents/skills/` and pinned in `skills-lock.json`:

| Skill | Use in WAZ |
|---|---|
| `using-chrisbanes-skills` | Route overlapping Kotlin/Compose decisions to one focused owner. |
| `compose-state-and-effects` | StateFlow collection, state ownership, screen effects and snackbars. |
| `compose-performance` | Recomposition, stability and frame-time state reads. |
| `compose-component-design` | Shared composable modifiers, slots and caller-placeable APIs. |
| `compose-animations` | Visibility, value and coordinated Compose transitions. |
| `compose-focus-navigation` | Keyboard, D-pad and accessibility focus behavior. |
| `compose-ui-testing-patterns` | Semantics, callback and state-driven Compose tests. |
| `kotlin-concurrency-and-flow` | Coroutine ownership, cancellation, Flow state/events and sharing. |
| `kotlin-control-flow` | Exhaustive branching, sealed types and smart casts. |
| `kotlin-api-design` | Domain types, function ownership and platform boundaries. |
| `gradle-run` | Bounded Gradle execution, failure diagnosis and validation evidence. |
| `simplify-changes` | Explicit review/cleanup of the current diff. |

OpenCode discovered the WAZ skill after its `SKILL.md` was written. The installed
Chris Banes skills are also advertised by the current session. `.agents/skills/` is
an official project compatibility source in OpenCode V2; no plugin is needed.

## Configuration and handoff enforcement

`opencode.jsonc` loads the contribution rules, conventions, ADRs, religious-content
rules and WAZ skill on every session. `START_HERE.md` points agents to the live
`WAZ-xxx` backlog and status documents rather than the superseded roadmap.

The handoff is instructional, not a hard technical sandbox: repository rules and
review/CI gates enforce it. Agents must read `docs/HANDOFF_OPENCODE.md`, preserve and
reconcile local work, claim one active task file (`tasks/` → `progress/`), record
actual evidence, commit directly to `main`, push, and verify Actions. Device-only
behavior remains unverified until a real-phone check is recorded. When reported local
work cannot be located, pause implementation and record the recovery audit rather than
silently rebuilding and losing the original work.

The full Suchobits Android collection is deliberately not installed. Its Hilt,
multi-module and overlapping design-system/workflow guidance conflicts with WAZ's
current ADRs. Add only a specific skill later if a concrete gap appears.

## GitHub publishing

- Repository: `Jerop0/WAZ`
- Remote: `origin` → `git@github.com:Jerop0/WAZ.git`
- Canonical branch: `main`
- Routine workflow: authenticated local Git commit and push; no branch or PR.

`git ls-remote --heads origin main` verifies remote read access. A successful push
of the setup commit verifies write access; record that result in `docs/PROGRESS.md`.
No GitHub token is stored in this repository, and GitHub MCP is not required.
