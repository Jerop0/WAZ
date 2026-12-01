# Bundled videos

Each subfolder matches a Posts topic slug. Place `.mp4` files here and reference them from a
`content_item` row via `videoAssetPath` = `videos/<topic>/<file>.mp4` (ContentType.VIDEO).
The in-app player (`core/media/VideoPlayer.kt`) plays them offline — no external site.

- `death_hereafter/`        — الموت والآخرة
- `repentance_istighfar/`   — التوبة والاستغفار
- `provision_trust/`        — الرزق والتوكل

Keep clips small; if total asset size grows too large for the APK, switch to a documented
hosting approach (do not invent URLs). Current clips: death.mp4, ready_for_death.mp4.
