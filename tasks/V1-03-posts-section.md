# V1-03 — Posts (المنشورات)

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** V1-02, V1-06 · **Est:** L

## Why
Major content destination: horizontal topic selector + mixed content types + detail views.

## Scope (code-level)
- `feature/posts/ui/PostsScreen.kt` + `PostsViewModel.kt`:
  - Top: horizontal scrollable topic chips from `ContentLibraryRepository.topics(POSTS)`
    plus an "الكل" chip and an optional `المزيد` overflow if many.
  - List: `ContentItemEntity` rows for the selected topic. Card per `type`:
    ARTICLE (cover+title+author+source), QURAN_EXPLANATION (ref+excerpt),
    HADITH_EXPLANATION (text+source+grade if present), VIDEO (thumb+title+play).
  - Empty state via `WaEmptyState` when a topic has no items.
- `feature/posts/ui/PostDetailScreen.kt` — article/explanation body, author, source,
  reference; related items (same topic). Route `Routes.POST_DETAIL = "post/{id}"`.
- Video items open the shared player (V1-06), not an external site.
- Reuse `WaScreen/WaCard/SectionHeader/WaTheme`. RTL. No palette changes.
- Wire `composable(POSTS)` in `AppRoot.kt` to `PostsScreen`.

## DB
None (reads V1-02).

## Acceptance
- [ ] Topic selector switches lists; all four content types render; empty states honest;
      detail opens; video plays in-app. 🔶 Content itself is owner-supplied.

## Work Log
- (empty)
