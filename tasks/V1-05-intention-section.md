# V1-05 — Intention (النية)

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-02 · **Est:** M

## Why
Teaches "حوّل العادات إلى عبادات بالنية الصالحة" — turning permissible everyday actions
into worship through sincere, lawful intention. NOT a personal-purpose editor.

## Scope (code-level)
- `feature/intention/ui/IntentionScreen.kt` + VM reading `section = INTENTION`.
- Permanent concept header card: the concept line (owner may refine wording later) +
  example themes (eating/working/marriage/sleep/learning) rendered as static, neutral
  copy — these are the *concept*, not fabricated religious articles.
- Content collections/categories from `topics(INTENTION)`; items render via the shared
  content item composables; empty states where no items.
- **No** personal-purpose creation/editing. **No** fabricated tafsir/lessons.
- Wire `composable(INTENTION)` in `AppRoot.kt`.

## DB
None (reads V1-02).

## Acceptance
- [ ] Concept + examples shown; content area ready + empty-state; no purpose editor;
      nothing fabricated. 🔶 Real wording/content owner-supplied.

## Work Log
- (empty)
