# V1-06 — Reusable video playback + asset structure

- **Epic:** V1 · **Priority:** P1 · **Status:** IMPLEMENTED — NOT BUILD-VERIFIED · **Depends on:** — · **Est:** M

## Why
Posts/Character need in-app video (no external site) with correct lifecycle, loading/error
states, and resource release. No media dependency exists yet.

## Scope (code-level)
- Add Media3 (ExoPlayer) to `gradle/libs.versions.toml` + `app/build.gradle.kts`:
  `androidx.media3:media3-exoplayer` + `media3-ui` (pick a version compatible with
  compileSdk 35 / AGP 8.7). Document the version in the catalog (rule: versions live there).
- `core/media/VideoPlayer.kt` — a Composable wrapping `PlayerView`/`ExoPlayer` with:
  play/pause, loading spinner, error state, `DisposableEffect` release on leave, lifecycle
  pause/resume, one active player at a time.
- Play from `assets/videos/...` via `RawResourceDataSource`/`AssetDataSource` or `MediaItem`
  from `file:///android_asset/...`.
- **Asset structure** (create folders + a README each, no binaries unless owner placed them):
  `app/src/main/assets/videos/death_hereafter/`, `.../repentance_istighfar/`,
  `.../provision_trust/`.
- **Move the two committed clips**: repo-root `videos/Death.mp4`,
  `videos/Ready for death.mp4` → `app/src/main/assets/videos/death_hereafter/` and rename to
  lowercase-no-spaces (e.g. `death.mp4`, `ready_for_death.mp4`). Reference them via
  `content_item.videoAssetPath`. (If bundling many large clips later, switch to a documented
  hosting approach — do not invent URLs.)
- Document exact placement + filenames in `docs/HANDOFF_V1_RESTRUCTURE.md` §5 and here.

## DB
None (paths stored in `content_item.videoAssetPath`, V1-02).

## Acceptance
- [ ] One reusable player; loading/error/release handled; plays a bundled asset offline;
      asset folders + READMEs exist; the two death clips wired as death_hereafter videos.

## Work Log
- (empty)
