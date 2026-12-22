#!/usr/bin/env python3
"""Render tools/video/howto.html to the first-launch how-to video (4:5, silent, captions in the picture).

Usage: python3 tools/video/render.py      (needs playwright, Google Chrome and ffmpeg)
"""
import subprocess
from pathlib import Path

from playwright.sync_api import sync_playwright

HERE = Path(__file__).resolve().parent
OUT = HERE.parents[1] / "app/src/main/assets/videos/howto/howto.mp4"
FPS = 24

OUT.parent.mkdir(parents=True, exist_ok=True)
with sync_playwright() as p:
    browser = p.chromium.launch(channel="chrome", args=["--allow-file-access-from-files"])
    page = browser.new_page(viewport={"width": 864, "height": 1080})
    page.goto((HERE / "howto.html").as_uri())
    page.evaluate("document.fonts.ready")
    total = page.evaluate("T")
    ff = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "image2pipe", "-c:v", "mjpeg", "-r", str(FPS), "-i", "-",
                           "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "24", "-preset", "medium", "-movflags", "+faststart",
                           str(OUT)], stdin=subprocess.PIPE)
    for i in range(int(total * FPS)):
        page.evaluate("t=>setT(t)", i / FPS)
        ff.stdin.write(page.screenshot(type="jpeg", quality=92))
    ff.stdin.close()
    ff.wait()
    browser.close()
print(OUT, OUT.stat().st_size)
