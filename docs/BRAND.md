# WaZaker brand — authoritative guide for the Android app

> This doc is the single source of truth for brand use inside the app. It supersedes any
> earlier design notes that use the historical transliteration "Wa-Dhakkir / WADHAKKIR".
> Code identifiers (package, applicationId, class names) are intentionally not renamed —
> they are not shown to the user. See the "Code identifiers" section below.

## Names

- **Arabic (primary):** وَذَكِّر — always with shadda and kasra.
  Never write: ذاكر, وذاكر, وَذَاكِر.
- **Latin:** WaZaker — one word, two capitals (W and Z).

## Taglines

- Arabic: **تذكّر غايتك، واحفظ وقتك.**
- English: **Remember your purpose, and protect your time.**

## Palette (from `brand/wazaker.tokens.json`)

| Role | Hex | Token reference |
|---|---|---|
| Primary | `#245B91` Atlantic Blue | `MaterialTheme.colorScheme.primary` |
| Accent | `#19A98F` Aqua | `WaTheme.colors.accent` |
| Deep text | `#14263D` | `WaTheme.colors.textPrimary` |
| Ice blue | `#EAF1F7` surface | `WaTheme.colors.surfaceSecondary` |
| White | `#FFFFFF` | `MaterialTheme.colorScheme.background` |
| Success | `#22C55E` | `WaTheme.colors.success` |
| Info | `#3B82F6` | `WaTheme.colors.info` |
| Warning | `#F59E0B` | `WaTheme.colors.warning` |
| Error | `#EF4444` | `WaTheme.colors.error` |

Dark theme is a designed scheme, not a naive inversion; see `theme/Theme.kt`.
**Never hardcode a hex in feature code.** Reach for the token above.

## Spacing scale (dp)

`4 / 8 / 12 / 16 / 24 / 32 / 48 / 64` → `WaTheme.spacing.{xs, sm, smd, md, lg, xl, xxl, xxxl}`.
Always use the token, never raw `.dp` for layout gaps.

## Radius ladder (dp)

`8 / 12 / 16 / 24` → `MaterialTheme.shapes.{extraSmall, small, medium, large}`.
`extraLarge=28` is kept for Material3 bottom sheets / large-container defaults.

## Typography

- **Arabic (UI):** `WaUiFontFamily` — IBM Plex Sans Arabic (SIL OFL 1.1). Every UI text
  style routes through this family via `WaTypography`.
- **Latin (brand surfaces only):** `WaLatinFontFamily` — Inter (SIL OFL 1.1 + Apache-2.0).
  Scoped to the Latin wordmark + tagline (`WaLatinWordmark`, `WaLatinTagline`). Not a
  global typography swap; feature screens keep using the Material3 text styles.

## Logo use

The **WaZaker Sunrise Road logo** is the only identity (`design/brand/source/wazaker_sunrise_road_logo.png`,
supplied 2026-12-08). Nothing is redrawn: every asset is cut from it by `tools/build_brand_assets.py`.

- **Compact symbol** (arch, sun and road, without the words) at icon sizes: launcher, splash,
  themed icon, notification. The words are never squeezed into a small icon.
- **Full logo** (with وَذَكِّر and WaZaker) on large surfaces through `WaBrandLockup`: intro and
  Settings → «عن التطبيق».
- Do not stretch, rotate, recolor or decorate it; regenerate instead of hand-editing outputs.

## Platform assets (all generated)

| Resource | What |
|---|---|
| `design/brand/source/wazaker_sunrise_road_logo.png` | the supplied artwork (has a baked-in checkerboard, no alpha) |
| `design/brand/source/wazaker_sunrise_road_master.png` | the same artwork with real transparency |
| `design/brand/source/wazaker_sunrise_road_symbol.png` | the compact symbol |
| `res/mipmap-*/ic_launcher_foreground.png` + `@color/ic_launcher_background` (white) | adaptive launcher, symbol in the 66dp safe circle |
| `res/drawable-*/ic_launcher_monochrome.png` | themed-icon silhouette (outline strokes cut out) |
| `res/mipmap-*/ic_launcher.png`, `ic_launcher_round.png` | legacy launcher icons |
| `res/mipmap-*/ic_splash_symbol.png` + `@color/splash_background` (white; navy in `values-night`) | splash |
| `res/drawable-*/ic_notification.png` | 24dp white notification small icon |
| `res/drawable-nodpi/wazaker_logo_full.png` | full logo for `WaBrandLockup` |

## Code identifiers (NOT renamed)

The following keep the historical `WaDhakkir` / `com.wadhakkir` form because they are
invisible to the user and renaming them would churn history and the package for no
user-visible benefit. This matches the brief's rule "Do not rename the application,
repository, package, or product":

- Application ID / namespace: `com.wadhakkir`
- `WaDhakkirApp`, `WaDhakkirTheme`, `Theme.WaDhakkir`, `WaDhakkirDatabase`
- Gradle `rootProject.name = "WaDhakkir"`, repo codename `WAZ`
- Internal docs / comments that use `Wa-Dhakkir` are historical and not user-facing.

## Where the brand is visible to the user

| Surface | What shows | Source |
|---|---|---|
| Launcher icon (adaptive, round, legacy, themed) | Sunrise Road symbol on white | `mipmap-anydpi-v26/ic_launcher*.xml` |
| Splash screen | Sunrise Road symbol on white (navy in dark mode) | `Theme.WaDhakkir.Splash` |
| Intro, Settings → عن التطبيق | Full Sunrise Road logo | `WaBrandLockup` |
| Every notification | Sunrise Road silhouette as small icon | `R.drawable.ic_notification` |
| `android:label` | `وَذَكِّر` | `strings.xml/app_name` |
