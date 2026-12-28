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

- Arabic: **ذَكِّر قلبك بالله، وجدِّد نيتك، واستعد للآخرة.**

## Colours, letters and spaces

`docs/DESIGN_SYSTEM.md` is the only place that describes them.

## The mark (since 1.1.0)

`design/brand/wazaker_icon.svg` is the only source of the mark. The «Sunrise Road» logo of the earlier versions is not used anywhere.

| Where | File |
|---|---|
| Launcher: background, foreground, themed icon | `res/drawable/ic_launcher_{background,foreground,monochrome}.xml` |
| Every notification | `res/drawable/ic_notification.xml` |
| Opening screen, «عن التطبيق» | `res/drawable/ic_brand_mark.xml` |
| Google Play | `play-store/graphics/icon-512.png`, `feature-graphic-1024x500.png` |
| Dashboard | the same SVG, in the page itself (`Dashboard::page`) |
| Large size and the written name | `design/brand/icon_1024.png`, `wordmark.png` |

Do not stretch, turn, recolour or decorate it. Beside it the name is written as text: وَذَكِّر.

## Code identifiers (NOT renamed)

The following keep the historical `WaDhakkir` / `com.wadhakkir` form because they are
invisible to the user and renaming them would churn history and the package for no
user-visible benefit. This matches the brief's rule "Do not rename the application,
repository, package, or product":

- Application ID / namespace: `com.wadhakkir`
- `WaDhakkirApp`, `WaDhakkirTheme`, `Theme.WaDhakkir`, `WaDhakkirDatabase`
- Gradle `rootProject.name = "WaDhakkir"`, repo codename `WAZ`
- Internal docs / comments that use `Wa-Dhakkir` are historical and not user-facing.
