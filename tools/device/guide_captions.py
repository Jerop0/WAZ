#!/usr/bin/env python3
"""Makes assets/guide/guide.mp4 from the recording of guide_video.py: the waiting between two taps is shortened, and the words
stand under the picture. A browser draws them, because it joins the Arabic letters of Plex correctly. No voice, 60 to 90 seconds,
under 3 MB.   usage: guide_captions.py <folder with raw.mp4 and captions.json> <out.mp4>
"""
import base64
import json
import subprocess
import sys
from pathlib import Path

from playwright.sync_api import sync_playwright

src, out = Path(sys.argv[1]), Path(sys.argv[2])
font = Path(__file__).resolve().parents[2] / "app/src/main/res/font/ibm_plex_sans_arabic_medium.ttf"
data = json.loads((src / "captions.json").read_text(encoding="utf-8"))
end, captions = data["end"], data["captions"]
pace = max(1.0, end / 80)
face = base64.b64encode(font.read_bytes()).decode()
with sync_playwright() as p:
    page = p.chromium.launch().new_page(viewport={"width": 540, "height": 120})
    for i, (_, text) in enumerate(captions):
        page.set_content(f"<style>@font-face{{font-family:P;src:url(data:font/ttf;base64,{face})}}body{{margin:0;height:120px;display:grid;place-items:center;"
                         f"background:#0F171E;color:#EEF2F6;font:500 27px P;text-align:center;direction:rtl;padding:0 18px}}</style>{text}")
        page.evaluate("document.fonts.ready")
        page.screenshot(path=str(src / f"c{i}.png"))
inputs, chain, last = ["-i", str(src / "raw.mp4")], [f"[0:v]trim=0:{end},setpts=(PTS-STARTPTS)/{pace},fps=20,scale=540:1080,pad=540:1200:0:0:color=0x0F171E[v]"], "v"
for i, (at, _) in enumerate(captions):
    until = captions[i + 1][0] if i + 1 < len(captions) else end + 5
    inputs += ["-i", str(src / f"c{i}.png")]
    chain.append(f"[{last}][{i + 1}:v]overlay=0:1080:enable='between(t,{at / pace:.2f},{until / pace:.2f})'[v{i}]")
    last = f"v{i}"
rate = int(2_500_000 * 8 / (end / pace) / 1000)
base = ["ffmpeg", "-y", "-loglevel", "error", "-threads", "2", *inputs, "-filter_complex", ";".join(chain), "-map", f"[{last}]", "-an", "-t", f"{end / pace:.2f}", "-c:v", "libx264", "-preset", "medium",
        "-pix_fmt", "yuv420p", "-b:v", f"{rate}k", "-passlogfile", str(src / "pass")]
subprocess.run([*base, "-pass", "1", "-f", "null", "/dev/null"], check=True)
subprocess.run([*base, "-pass", "2", "-movflags", "+faststart", str(out)], check=True)
seconds, size = end / pace, out.stat().st_size
print(f"{seconds:.0f} seconds, {size / 1e6:.2f} MB")
sys.exit(0 if 60 <= seconds <= 90 and size < 3_000_000 else 1)
