# Bundled videos

Each subfolder matches a Posts topic slug. Place `.mp4` files here and reference them from a
`content_item` row via `videoAssetPath` = `videos/<topic>/<file>.mp4` (ContentType.VIDEO).
The in-app player (`core/media/VideoPlayer.kt`) plays them offline — no external site.

- `death_hereafter/`        — الموت والآخرة
- `repentance_istighfar/`   — التوبة والاستغفار
- `provision_trust/`        — الرزق والتوكل

For an EXTERNAL video (e.g. YouTube) that has no bundled `.mp4`, leave `videoAssetPath` null and
set `content_item.videoUrl` instead (added in schema v18). The detail screen opens it outside the
app and clearly marks it as external/online — it is never embedded or claimed as bundled/offline,
and copyrighted videos are never downloaded or re-hosted.

Seeding: `feature/content/data/ContentSeeder.kt` inserts the owner-approved Posts content once on
first launch (idempotent). `death.mp4` and `ready_for_death.mp4` are seeded as bundled videos under
`death_hereafter`; the other categories' videos are external `videoUrl` references.

Keep clips small; if total asset size grows too large for the APK, switch to a documented
hosting approach (do not invent URLs). Current clips: death.mp4, ready_for_death.mp4.
