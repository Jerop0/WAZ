# WaZaker — brand source artwork

`wazaker_sunrise_road_logo.png` (1254×1254) is the **authoritative WaZaker identity** (Sunrise Road),
supplied by the owner on 2026-12-08. It replaces every earlier logo, symbol and concept.

The supplied PNG has no transparency: a checkerboard is baked into its pixels. `tools/build_brand_assets.py`
removes it (outside the outline and inside the arch), recovers the sun glow's opacity from the checker
itself, writes `wazaker_sunrise_road_master.png` (transparent) and `wazaker_sunrise_road_symbol.png` (the
compact symbol: arch, sun and road without the words), then every app resource listed in `docs/BRAND.md`.

Do not hand-edit the outputs; change the source and run `python3 tools/build_brand_assets.py`
(needs numpy, scipy, Pillow).
