# TASK-023 — Reminder sentence catalog and typed content model

- **Epic:** Reminder + Notifications
- **Phase:** Reminder 1
- **Priority:** P0
- **Status:** tasks (backlog)
- **Depends on:** TASK-022 recovery audit
- **Estimate:** M

## Why
WADHAKKIR needs a focused sentence/reflection library. The supplied reference contains 100 Arabic prompts: 50 intention + 50 death/Hereafter. They are editorial reflections, not scripture.

## Scope
- Create a pure Kotlin typed content model under the reminder feature.
- Categories: INTENTION and HEREAFTER.
- Each item has stable ID, category, text, type EDITORIAL_REFLECTION, active/hidden state, optional favorite, source/editorial note and sort order.
- Support built-in and user-created prompts without overwriting built-in text.
- Preserve original category and order.
- Keep Quran, hadith and transmitted adhkar in separate typed content systems.
- Inspect WADHAKKIR-REMINDER-EXTRACT as a behavior/content reference. The archive had no declared root LICENSE. Do not copy its Kotlin source verbatim. Before publishing exact prompts in this public repo, verify the owner's rights. If not confirmed, request an owner-approved set; do not silently rewrite and call it original.
- Keep user-added prompts local.

## Files
app/src/main/java/com/wadhakkir/feature/reminder/domain/
app/src/main/java/com/wadhakkir/feature/reminder/data/ (only if persistence is needed)
app/src/test/java/com/wadhakkir/reminder/

## Acceptance criteria
- [ ] Categories and content types are strongly typed.
- [ ] Editorial reflections cannot be rendered as scripture.
- [ ] Built-in and user-created prompts are distinguishable.
- [ ] Stable IDs and category order preserved.
- [ ] Rights decision recorded before publishing exact text.
- [ ] Tests cover filtering, hidden items and custom prompts.
- [ ] Pure model has no Android imports.

## Out of scope
No notification delivery, receivers, AlarmManager, UI, app blocking or media feed.

## References
docs/HANDOFF_OPENCODE.md · docs/CONTENT_ACCURACY.md · WADHAKKIR-REMINDER-EXTRACT/CONTENTS.md · SENTENCES_100_AR.md

## Work Log
Pending recovery audit. Previous agent reported a local catalog; inspect and reuse it if present.