# Workflow — how tasks move through this repo

> **Note:** task status now lives in `docs/PROGRESS.md` (backlog IDs `WAZ-xxx`). The folders below hold the earlier task records for history.

## Branch & push model (canonical `main`)
`main` is the one canonical branch. Commit ordinary changes **directly to `main`** and
push to `origin main`; CI runs there. Do **not** create temporary feature branches
and do **not** open pull requests for routine owner-directed changes (PRs remain
available for optional external contributions only). Then verify GitHub Actions and
report the real result.

---


This repo is built **incrementally by one task at a time**. Work is tracked as
Markdown files that physically move between four folders. The folder a file is in
IS its status. Never track status any other way.

```
tasks/        →   progress/      →   review/            →   done/
(backlog,         (being worked      (implementation      (verified: builds
 not started)      right now)         complete, needs      green in CI + tests
                                      verification)        pass + reviewed)
```

## The four folders

| Folder       | Meaning | Who moves it here |
|--------------|---------|-------------------|
| `tasks/`     | Not started. The backlog. | Created by planner. |
| `progress/`  | Exactly one person/model is actively working this. | You, when you start. |
| `review/`    | Code written, acceptance criteria believed met, **CI must confirm**. | You, when you finish. |
| `done/`      | CI is green for this change, tests pass, a reviewer accepted it. | A reviewer / senior pass. |

## Rules (read every time)

1. **Work ONE task at a time.** Pick a single file from `tasks/` whose
   dependencies are already in `done/`. If it has unmet `Depends on`, pick another.
2. **Claim it:** `git mv tasks/TASK-XXX-*.md progress/`. Commit that move alone so
   others see it is taken.
3. **Do the work** described in the task file — only that scope. If you discover
   extra work, add a NEW task file to `tasks/`; do not expand the current one.
4. **Log as you go:** fill in the `## Work Log` section of the task file with what
   you changed, file paths, and any decisions. This is how the next model avoids
   redoing your work.
5. **Finish:** when every acceptance-criteria box is checked and `./gradlew
   assembleDebug testDebugUnitTest` is expected to pass, `git mv progress/TASK-XXX-*.md
   review/` and push. CI runs automatically.
6. **Verify:** if CI is green, a reviewer moves the file to `done/`. If CI is red,
   move it back to `progress/` and fix.
7. **Never** mark a task done because the code "looks right." Done means CI built
   the APK and the unit tests passed. The brief is explicit: do not claim a feature
   works unless it was tested.

## Epics vs tasks

Files named `EPIC-EXX-*.md` in `tasks/` are **not directly workable** — they are
large features that must first be split into individual `TASK-XXX-*.md` files.
Splitting an epic is itself the first task you do for it: read the epic, create the
TASK files it lists (or sensible ones), and leave the epic file in `tasks/` as the
index until all its tasks are `done/`.

## Task IDs

- `TASK-001` … sequential, never reused. Zero-padded to 3 digits.
- When you create new tasks, continue numbering from the highest existing ID
  (check all four folders + `done/`).

## One commit convention for moves

Moving a task file and doing its code in the same push is fine, but make the folder
move visible in the commit message, e.g. `TASK-010: focus persistence → review`.
