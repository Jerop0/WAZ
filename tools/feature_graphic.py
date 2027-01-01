#!/usr/bin/env python3
"""Draws play-store/graphics/feature-graphic-1024x500.png from the logo and the fonts of the app. Needs Playwright with Chromium."""
import base64
from pathlib import Path

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"


def data(path, kind):
    return f"data:{kind};base64," + base64.b64encode((RES / path).read_bytes()).decode()


PAGE = f"""<!doctype html><html dir="rtl"><style>
@font-face {{ font-family: plex; src: url({data('font/ibm_plex_sans_arabic_regular.ttf', 'font/ttf')}) }}
* {{ margin: 0; box-sizing: border-box }}
body {{ width: 1024px; height: 500px; background: #0B1A22; color: #E9F1F2; font-family: plex; display: flex; align-items: center; justify-content: center; gap: 76px }}
img {{ height: 404px }}
h1 {{ font-size: 50px; font-weight: 400; line-height: 1.5 }}
p {{ font-size: 27px; color: #7FD1C1; margin-top: 16px }}
</style><img src="{data('drawable-nodpi/logo_dark.webp', 'image/webp')}"><div><h1>أذان وأذكار<br>وقرآن بمعاني كلماته</h1><p>بلا إعلانات، وبلا حساب</p></div></html>"""

with sync_playwright() as p:
    browser = p.chromium.launch()
    page = browser.new_page(viewport={"width": 1024, "height": 500})
    page.set_content(PAGE)
    page.evaluate("document.fonts.ready")
    page.wait_for_timeout(300)
    page.screenshot(path=str(ROOT / "play-store/graphics/feature-graphic-1024x500.png"))
    browser.close()
