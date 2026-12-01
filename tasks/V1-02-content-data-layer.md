# V1-02 — Content data layer (topics + items: articles/videos/explanations)

- **Epic:** V1 · **Priority:** P0 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** — · **Est:** L
- See `docs/HANDOFF_V1_RESTRUCTURE.md` §4. **Backbone for V1-03/04/05/09.**

## Why
One extensible schema powers Posts, Good Character, Intention (and optionally Hadith
browse). Topics are data rows, not enums, so new categories are added without code changes.

## Scope (code-level)
- New entities in `feature/content/data/`: `ContentTopicEntity`, `ContentItemEntity`
  (exact fields in HANDOFF §4). `section` ∈ {POSTS, CHARACTER, INTENTION}; `type` ∈
  {ARTICLE, QURAN_EXPLANATION, HADITH_EXPLANATION, VIDEO}.
- `ContentDao2` (or extend content DAO): observe topics by section; items by section and by
  (section, topicId); item by id; insert/upsert (for owner-side seeding tooling later).
- `ContentLibraryRepository` → register in `core/di/AppContainer.kt`.
- Add both entities to `WaDhakkirDatabase` `entities=[…]`, add DAO accessor, bump
  `version = 11`.
- `Migrations.kt`: add `MIGRATION_10_11` creating `content_topic` + `content_item`
  (CREATE TABLE … matching @Entity columns & types exactly), and INSERT the starter topic
  rows (death_hereafter/repentance_istighfar/provision_trust under POSTS; at least one topic
  each for CHARACTER and INTENTION). **No content_item inserts.** Register in
  `ALL_MIGRATIONS`.
- Extend `app/src/androidTest/.../DatabaseMigrationTest.kt` with a 10→11 case.

## DB
v10 → **v11**. Additive only. Non-destructive. Verify column types match Room's generated
SQL (Long=INTEGER, String=TEXT, Boolean=INTEGER, nullable = no NOT NULL).

## Acceptance
- [ ] Tables created additively; existing data survives; migration test added.
- [ ] Repo exposes section/topic queries; starter topics seeded; zero fabricated content.

## Work Log
- (empty)
