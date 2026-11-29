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
Pending recovery audit. Remote snapshot at initial inspection: e4f8de5, schema v8, PD1 domain only.