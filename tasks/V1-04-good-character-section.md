# V1-04 — Good Character (حسن الخلق)

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-02, V1-06 · **Est:** M

## Why
A first-class destination (not a Posts sub-category) with its own collection: articles,
videos, dedicated hadith + explanations, sources, topic organization, bookmarks if present.

## Scope (code-level)
- `feature/character/ui/CharacterScreen.kt` + VM, mirroring `PostsScreen` but reading
  `section = CHARACTER`. Its own topic chips from `topics(CHARACTER)`.
- Reuse the same `ContentItemEntity` types + the Post detail screen (pass section) OR a thin
  `CharacterDetailScreen` that reuses the same composables.
- Wire `composable(CHARACTER)` in `AppRoot.kt`.
- Empty states; RTL; tokens only.

## DB
None (reads V1-02).

## Acceptance
- [ ] Separate section with its own topics/content; shares reusable item+detail UI;
      empty states honest. 🔶 Content owner-supplied.

## Work Log
- (empty)
