# Religious content accuracy — non-negotiable rules

The app shows Quran, hadith, and editorial advice. Mixing them up is the worst
failure this product can make. These rules are mandatory for every content task
(EPIC-E16, EPIC-E17) and anywhere content is displayed (Unlock Moment, reminders,
Today, ZAD).

## Separate these types explicitly — never blur them
1. Quranic verses
2. Hadith
3. Tafsir
4. Scholarly explanation
5. Editorial advice / reminder
6. General motivational quotation

Each must be visually and structurally labeled as what it is. **Never present
editorial advice as a hadith. Never attribute motivational text to the Prophet ﷺ.
Never invent a verse or a hadith. No AI-generated hadith or rulings are ever shown
without human review.**

## Data model requirements

### Hadith record (required fields)
- `arabicText` (exact)
- `narrator` (when available)
- `collection` (e.g. Sahih al-Bukhari)
- `bookNumber` / `hadithNumber`
- `grading` (authenticity)
- `sourceUrl`
- `reviewedBy`
- `reviewedAt`
A hadith missing a verified source does **not** ship.

### Quran record
- `surah`, `ayahRange`, exact Arabic text from a reliable source, and the source
  identity. Use a reliable Quran text source + proper Quran typography (TASK-016).

### Editorial item
- Clearly typed as "تذكير/advice". Never styled to look like scripture.

## Seed examples (verified references to structure the content layer)
- Sahih al-Bukhari 6412 — health & free time — https://sunnah.com/bukhari:6412
- Sahih Muslim 2664 — pursue what benefits you — https://sunnah.com/muslim:2664
- Sahih al-Bukhari 6464 — consistency in deeds — https://sunnah.com/bukhari:6464
- Sahih al-Bukhari 5027 — learning & teaching the Quran — https://sunnah.com/bukhari:5027
- Sahih al-Bukhari 69 — making matters easy — https://sunnah.com/bukhari:69

> Verify each text against the cited source before storing it. Do not paste from
> memory. Popularity/votes never determine authenticity.

## ZAD voting
Upvote/downvote/save/share/report only. No public comments or open posting in this
phase. Voting is for discovery/feedback, never a signal of religious authenticity.

## Owner decision, 2026-12-22: the worship library ships in the app

The owner read the prepared library and decided that it ships without waiting for a scholar's review. From 1.0.0
`app/src/main/assets/worship/library.json` is bundled in every build. This is the owner's approval, not a scholarly one:

- repository records and dashboard drafts stay `review_status: pending`, and the dashboard still refuses to publish a
  worship item without a named reviewer;
- a published dashboard item replaces the bundled one with the same id;
- the 73 benefits of dhikr were compared with their source pages on 2026-12-22 and 2026-12-23 (69 with the Shamela pages,
  letter by letter without diacritics; 4 with islamqa.com, usul.ai and islamweb.net);
- the ayah shown with a name is a contiguous cut of the bundled Tanzil text.
