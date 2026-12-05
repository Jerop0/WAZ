# WaZaker — approved brand source artwork

`wazaker_android_launcher_512.png` (512×512) is the **approved WaZaker identity**, the
single source of truth for every brand surface in the app:

- Deep navy field · turquoise rising arch · golden sunlight + glow · teal horizon ·
  white path · Arabic **وَذَكِّر** · Latin **WaZaker**.

## What is generated from it (do not hand-edit the outputs — regenerate)

| Surface | Resource | Derived as |
| --- | --- | --- |
| Launcher (adaptive, API 26+) | `res/mipmap-*/ic_launcher_foreground.png` + `@color/ic_launcher_background` (`#013956`) | symbol-only emblem (navy soft-keyed to transparent), centred in the safe zone |
| Launcher (legacy / Play) | `res/mipmap-*/ic_launcher.png`, `ic_launcher_round.png` | full approved artwork, square + circle-masked |
| Launcher (monochrome / themed) | `res/drawable/ic_launcher_monochrome.xml` | single-colour emblem silhouette (vector, tintable) |
| Splash screen | `res/mipmap-*/ic_splash_symbol.png` + `@color/splash_background` (`#013956`) | symbol-only emblem on the navy splash field |
| Notification small icon | `res/drawable/ic_notification.xml` | white emblem silhouette (status-bar tintable) |
| Onboarding / About lockup | `res/drawable-nodpi/wazaker_logo_full.png` | the full approved artwork, shown via `WaBrandLockup` |

The wordmark is **never** forced into launcher/notification sizes — those use symbol-only
derivatives. Gold lives only inside the artwork, never in the app palette/theme tokens.
