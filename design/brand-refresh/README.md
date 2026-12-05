# WaZaker — Brand refresh concepts

**Status: concept phase for owner approval. Not applied to the Android app.**

Arabic primary name: **وَذَكِّر**  
Latin supporting name: **WaZaker**

Arabic tagline: **ذَكِّر قلبك بالله، وجدِّد نيتك، واستعد للآخرة.**  
English: **Remember Allah. Renew your intention. Prepare for the Hereafter.**

Mission: Help Muslims live with remembrance, sincere intention, good character, and awareness of the Hereafter.  
Vision: A more mindful Muslim community whose everyday actions are guided by faith and sincere intentions.

Core values: الذكر · الإخلاص · تجديد النية · حسن الخلق · التقوى · الاستعداد للآخرة.

## Three directions

- **A — Refined Horizon (recommended):** Closest evolution of the existing symbol: open arch, visible sunrise, simplified horizon and path.
- **B — Light & Remembrance:** Makes the light the central anchor; a quiet halo suggests awareness and returning to remembrance.
- **C — The Journey:** Gives the path a stronger rising gesture, suggesting direction and preparation without literal cemetery imagery.

A is recommended for continuity, familiarity and small-size clarity. B and C remain alternatives for owner comparison.

## Approved palette (unchanged)

| Token | Hex |
|---|---|
| Atlantic Blue | `#245B91` |
| Aqua | `#19A98F` |
| Deep Text | `#14263D` |
| Ice Blue | `#EAF1F7` |
| White | `#FFFFFF` |

Warm sunrise `#F3D68D` is restricted to a small logo detail; it is not a new app theme token or application-wide accent.

Typography remains IBM Plex Sans Arabic + Inter. Arabic is primary; WaZaker is supporting.

## Usage

- Clear space: at least 1/8 symbol width on every side.
- Standalone symbol: minimum 24 px; 32 px preferred.
- Horizontal lockup: use at 280 px wide or larger.
- Never place the wordmark inside launcher or notification icons.
- Use full color on white/ice surfaces; use reversed lockup on deep/navy surfaces.
- Use the monochrome glyph for Android notification/system UI.
- Do not stretch, rotate, crop, bevel, add shadows, or recolor outside the approved palette.
- Avoid generic crescent, mosque, minaret and decorative geometry.

## Current V1 product language

The board reflects the actual four primary destinations: **اليوم، المنشورات، حسن الخلق، النية**. **المزيد** remains a secondary top-bar entry. Posts examples: **الموت والآخرة، التوبة والاستغفار، الرزق والتوكل**. Intention examples: **الصلاة، الأذكار، الطعام، العمل، التعلم**.

Legacy productivity modules **غايتي، وقتي، حماية يومي** are intentionally absent.

## Deliverables

```text
design/brand-refresh/
├── concepts/
│   ├── direction-a/
│   ├── direction-b/
│   └── direction-c/
├── recommended/
├── exports/
├── brand-board/
└── README.md
```

SVG masters are editable vector geometry with live text; no raster image is embedded inside the logo masters. Raster exports and high-resolution brand-board previews are in the companion ZIP.

## Approval boundary

Everything here is a concept. Production `brand/` SVGs, Android drawable/mipmap resources, typography, themes, app colors, UI and business logic remain untouched. No Gradle/build/test/emulator work is included. Select A, B or C before integration.
