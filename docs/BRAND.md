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

- **Standalone symbol only** at icon sizes (launcher, status bar, notification). Never
  squeeze the wordmark into a square mark.
- **Brand lockup** (symbol + Arabic + Latin + tagline) on splash, onboarding step 1, and
  future "about" surfaces, via the `WaBrandLockup` composable.
- Do not stretch, rotate, recolor, or decorate the logo. Preserve the SVG masters under
  `brand/` as the source of truth; Android vector drawables are generated from them.

## Vector / platform assets

- `brand/wazaker-{symbol,wordmark,horizontal,app-icon}.svg` — SVG masters, source of truth.
- `app/src/main/res/drawable/wazaker_symbol.xml` — full-color 48dp brand mark.
- `app/src/main/res/drawable/wazaker_symbol_mono.xml` — single-color 24dp notification mark.
- `app/src/main/res/drawable/ic_launcher_foreground.xml` — launcher foreground
  (white-tone art scaled into the 72dp safe area of the 108dp adaptive canvas).
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` — adaptive icon: bg = `#245B91`,
  fg = the brand symbol.
- `app/src/main/res/values/themes.xml` — `Theme.WaDhakkir.Splash` wires the splash screen
  via `androidx.core:core-splashscreen` (background `@color/splash_background`, animated
  icon `@drawable/ic_launcher_foreground`, post-splash theme `Theme.WaDhakkir`).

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
| Launcher icon | Standalone symbol on Atlantic-Blue background | adaptive icon XMLs |
| Splash screen | Standalone symbol on Atlantic-Blue background | `Theme.WaDhakkir.Splash` |
| Onboarding step 1 | Full `WaBrandLockup` (symbol + وَذَكِّر + WaZaker + tagline) | `OnboardingScreen` |
| App bar titles | Per-screen titles (Arabic) | existing screens |
| `android:label` | `وَذَكِّر` | `strings.xml/app_name` |
| Notifications (future) | `wazaker_symbol_mono` as small icon | to be wired with Reminder |
