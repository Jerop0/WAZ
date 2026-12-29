# WaZaker brand — authoritative guide for the Android app

> This doc is the single source of truth for brand use inside the app. It supersedes any
> earlier design notes that use the historical transliteration "Wa-Dhakkir / WADHAKKIR".
> Code identifiers (package, applicationId, class names) are intentionally not renamed —
> they are not shown to the user. See the "Code identifiers" section below.

## Names

- **WaZaker**, one word with two capitals (W and Z), everywhere a person can read it, also inside Arabic sentences (the owner, 29 December 2026).
- «وَذَكِّر» stands only inside the logo.

## Taglines

- Arabic: **ذَكِّر قلبك بالله، وجدِّد نيتك، واستعد للآخرة.**

## Colours, letters and spaces

`docs/DESIGN_SYSTEM.md` is the only place that describes them.

## The logo (since 1.2.1)

The owner gave the logo on 29 December 2026: an arch, a sun and a road. `design/brand/logo/` holds it as curves; it replaces the mark of 1.1.0.

| Where | File |
|---|---|
| Launcher: background (white), foreground, themed icon | `res/drawable/ic_launcher_{background,foreground,monochrome}.xml` |
| Every notification, in one colour | `res/drawable/ic_notification.xml` |
| The mark alone: the widget, the sheet of an update | `res/drawable/ic_brand_mark.xml` |
| The logo with its name: the setup, «عن التطبيق» | `res/drawable-nodpi/logo_{light,dark}.webp` |
| Google Play | `play-store/graphics/icon-512.png`, `feature-graphic-1024x500.png` |

Do not stretch, turn, recolour or decorate it. Its colours never enter the pages: the app keeps its one accent.

## Code identifiers (NOT renamed)

The following keep the historical `WaDhakkir` / `com.wadhakkir` form because they are
invisible to the user and renaming them would churn history and the package for no
user-visible benefit. Renaming them would lose updates and data:

- Application ID / namespace: `com.wadhakkir`
- `WaDhakkirApp`, `WaDhakkirTheme`, `Theme.WaDhakkir`, `WaDhakkirDatabase`
- Gradle `rootProject.name = "WaDhakkir"`, repo codename `WAZ`
- Internal docs / comments that use `Wa-Dhakkir` are historical and not user-facing.
