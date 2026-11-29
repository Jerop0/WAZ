# TASK-022 — Recover and verify Protected Day PD2 persistence

- **Epic:** Protected Day / WAZ-036 and WAZ-037
- **Phase:** PD2
- **Priority:** P0
- **Status:** tasks (reconciliation required)
- **Depends on:** WAZ-035
- **Estimate:** L

## Why
The owner reports PD2 was implemented in the previous Claude working session. The remote main snapshot inspected on 2026-11-29 is schema v8 and contains only the pure WAZ-035 domain core, so recover local work before new schema work begins.

## Scope
1. Inspect local Git status, branch, recent commits and unpushed commits.
2. Search for Protected Day entities, DAOs, repositories, template/snapshot code, AppContainer bindings and migration 8→9.
3. If PD2 exists locally, review and test it. Do not create duplicate entities or a second migration.
4. Verify the approved template + daily snapshot model:
   - one reusable daily template;
   - one independent snapshot per local date;
   - copied title/target/requirement/unit;
   - template edits do not rewrite history;
   - applying changes to today's snapshot requires an explicit merge;
   - one-off commitments are day-only;
   - task/goal references do not duplicate tasks;
   - carry-forward is explicit, preserves partial progress and source lineage, and is deduplicated;
   - yesterday's unfinished work does not automatically block today;
   - release persists for the rest of the day after completion.
5. Verify additive migration and real-SQLite preservation tests.
6. If code is unpushed, run tests and push safely to main. If genuinely absent locally, report the discrepancy and confirm the correct checkout before rebuilding.

## Inspect
app/src/main/java/com/wadhakkir/feature/protectedday/
app/src/main/java/com/wadhakkir/core/data/db/Migrations.kt
app/src/main/java/com/wadhakkir/core/data/db/WaDhakkirDatabase.kt
app/src/main/java/com/wadhakkir/core/di/AppContainer.kt
app/src/androidTest/
docs/PROGRESS.md
docs/PRODUCT_BACKLOG.md

## Acceptance criteria
- [ ] Local worktree and remote main compared; no work discarded.
- [ ] PD2 source files and schema version identified.
- [ ] Template/snapshot behavior meets the approved rules.
- [ ] Migration preserves existing user data.
- [ ] Room/SQLite migration and repository tests pass.
- [ ] Progress/sprint docs match actual code.
- [ ] No duplicate entities/migration.
- [ ] Build and CI green.

## Out of scope
No app blocking, reminder UI or new repository/branch/PR. Never use destructive reset/cleanup.

## References
docs/HANDOFF_OPENCODE.md · docs/PRODUCT_BACKLOG.md · docs/SPRINT_PLAN.md · workflow/WORKFLOW.md

## Work Log

### 2026-11-29 — recovery audit blocked pending the previous checkout

- Inspected `/WAZ`: clean application baseline before the OpenCode setup work, Room
  schema v8, no PD2 entities/DAOs/repository, no Reminder source or tests, and no
  migration 8→9.
- Inspected Git history/reflogs/dangling objects: only the cloned `e4f8de5` baseline
  and later remote handoff documentation commits were present. No unpushed PD2 or
  Reminder commit was found.
- Searched the filesystem for Protected Day/Reminder Kotlin files and alternate
  checkouts. `/home/www` is the unrelated Amporia repository; `/var/www/html` is not
  a WAZ checkout. OpenCode's project/session records listed no previous WAZ project,
  and its snapshot/repository stores contained no WAZ source.
- Fetched remote `main` at `e02f52a`. Its new commits add handoff/task documentation
  only; application source remains at `e4f8de5` with 131 documented JVM tests.
- Owner selected **“Locate it first”**. Implementation is paused until the previous
  checkout, unpushed commit, or file archive is supplied. Do not recreate PD2 or the
  reported 143-test Reminder core before that recovery happens.
- OpenCode skill/configuration changes are separate setup work and do not alter the
  Android schema or implementation.

### 2026-11-29 — Reminder reference archive located; PD2 still missing

- The original Reminder Android project archive has been inspected by the owner and a
  focused reference package (`WADHAKKIR-REMINDER-SOURCE-REFERENCE.zip`) was created.
- It is **not** the missing Claude-generated WAZ implementation. It is the original
  reference application, containing the actual 100 Arabic reflection strings, scheduling
  logic, notification code, screens and 86 test annotations across selected test files.
- The archive's source has **no root project LICENSE**. Reuse rights and exact sentence
  publication rights are **not confirmed**. Treat it as a private engineering reference
  only; do not copy Kotlin code verbatim or publish the exact 100 sentences.
- The archive does **not** contain Protected Day PD2 persistence, daily commitment
  snapshots or WAZ Room schema v9.
- Its documented intervals are 5/10/15/30/60 minutes. WAZ still needs its separately
  specified 1-minute active mode.
- Next: extract the reference under `local-references/` (untracked), read
  `REFERENCE_ONLY_DO_NOT_COPY_VERBATIM.md`, and produce a source-to-WAZ feature mapping.
  PD2 recovery remains blocked until its own archive/checkout is found.

### 2026-11-29 — implementation begins (PD2 rebuild approved by owner scope)

- Owner instructed OpenCode to stop testing/planning and finish the product implementation.
- PD2 is being rebuilt WAZ-native because its archive was not recovered.
- Implemented: Room v9 schema with template + snapshot + commitment entities,
  ProtectedDayRepository, daily lifecycle domain logic, and UI subagent started on
  template editor / today's commitments / carry-forward screens.