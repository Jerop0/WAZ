#!/usr/bin/env python3
"""WaZaker brand assets from the ONE authoritative source: design/brand/source/wazaker_sunrise_road_logo.png.

The supplied PNG has no alpha: a transparency checkerboard is baked into its pixels. Step 1 removes it
(outside the outline, inside the arch) and recovers the sun glow's opacity from the checker itself.
Step 2 derives every app asset from that master: the full logo for large surfaces and the compact symbol
(arch, sun and road, without the words) for icon-sized ones. Nothing is redrawn or invented.

Needs numpy, scipy and Pillow:  python3 tools/build_brand_assets.py
"""
import sys, numpy as np
from PIL import Image
from scipy import ndimage as nd
ROOT = __import__("os").path.join(__import__("os").path.dirname(__import__("os").path.abspath(__file__)), "..")
src = ROOT + "/design/brand/source/wazaker_sunrise_road_logo.png"
out = ROOT + "/design/brand/source/wazaker_sunrise_road_master.png"
a = np.asarray(Image.open(src).convert('RGB')).astype(np.float64)
H, W, _ = a.shape
R, G, B = a[..., 0], a[..., 1], a[..., 2]
mx, mn, L = a.max(-1), a.min(-1), a.mean(-1)

# Checkerboard model: ~19.5 px cells, white (254) / grey (225), white at the top-left.
yy, xx = np.mgrid[0:H, 0:W]
cx = np.floor((xx - 20) / 19.55).astype(int) + 1
cy = np.floor((yy - 18) / 19.45).astype(int) + 1
T = np.where((cx + cy) % 2 == 0, 254.0, 225.0)

F0 = (mx - mn > 16) | (L < 180)
filled = nd.binary_fill_holes(F0)
holes = filled & ~F0
lab, n = nd.label(holes)
d = np.zeros((H, W), bool); d[:, :-10] = np.abs(L[:, :-10] - L[:, 10:]) > 18
both = np.zeros((H, W), bool); both[:, :-10] = holes[:, :-10] & holes[:, 10:]
bg = ~filled
for i in range(1, n + 1):
    m = lab == i
    mb = m & both
    if m.sum() >= 2000 and mb.any() and d[mb].mean() > 0.12:
        bg |= m                                    # an enclosed checkerboard area (inside the arch)

# Local tone map: each pixel's background value = the nearest solid background pixel of the same cell colour.
parity = (cx + cy) % 2
core = bg & ~nd.binary_dilation(~bg, iterations=2)
for p_ in (0, 1):
    sel = core & (parity == p_)
    # keep only pixels well inside a cell (away from the blurred cell borders)
    fx = ((xx - 20) / 19.55) % 1; fy = ((yy - 18) / 19.45) % 1
    sel &= (fx > 0.2) & (fx < 0.8) & (fy > 0.2) & (fy < 0.8)
    _, (iy, ix) = nd.distance_transform_edt(~sel, return_indices=True)
    T = np.where(parity == p_, L[iy, ix], T)
alpha = np.where(bg, 0.0, 1.0)
rgb = a.copy()

# Sun and glow. Opacity from the checker itself: pixels ~half a cell apart lie on opposite background
# tones, so (difference seen) / (difference of the background) = how much background shows through.
warm = (R - B > 25) & ~bg
zone = nd.binary_dilation(warm, iterations=45)
hat_top = np.full(W, H)                               # per column: first hat/arch pixel below the sun
for x in np.nonzero(zone.any(0))[0]:
    col = np.nonzero(((L[:, x] < 90) | (B[:, x] > R[:, x] + 15)) & (yy[:, x] > 380))[0]
    if len(col): hat_top[x] = col[0]
zone &= yy < hat_top[None, :]
zone &= ~((B > R + 15) | (L < 90))                    # never the arch or outlines
est = np.zeros((H, W))
for dy, dx in ((0, 10), (0, -10), (10, 0), (-10, 0)):
    Cs = np.roll(np.roll(a, -dy, 0), -dx, 1); Ts = np.roll(np.roll(T, -dy, 0), -dx, 1)
    tdiff = np.abs(T - Ts)
    cdiff = np.abs(a - Cs).max(-1)
    e = np.where(tdiff > 10, 1 - cdiff / np.maximum(tdiff, 1), 0)
    est = np.maximum(est, np.clip(e, 0, 1))
est = nd.median_filter(est, size=7)
# Sun disk: the solid core, kept as original pixels. Halo: radial median profile (removes checker noise).
rim = zone & (R > 235) & (G > 90) & (G < 150) & (B < 40)   # the sun's thin dark-orange outline
rl, rn = nd.label(rim); big = np.argmax(nd.sum(rim, rl, range(1, rn + 1))) + 1; rim = rl == big
ys_, xs_ = np.nonzero(rim)
cx0 = (xs_.min() + xs_.max()) / 2; r_sun = (xs_.max() - xs_.min()) / 2; cy0 = ys_.min() + r_sun
rr = np.hypot(xx - cx0, yy - cy0)
disk = zone & (rr <= r_sun + 2)
ring = zone & ~disk & (rr > r_sun + 2)
bins = np.arange(0, int(rr[zone].max()) + 2)
prof_a = np.zeros(len(bins)); prof_f = np.zeros((len(bins), 3))
for i in range(len(bins) - 1):
    m = ring & (rr >= bins[i]) & (rr < bins[i] + 1)
    if m.sum() < 20: continue
    aa = np.median(est[m]); prof_a[i] = aa
    if aa > 0.02:
        prof_f[i] = [np.median(np.clip((a[..., k][m] - (1 - aa) * T[m]) / aa, 0, 255)) for k in range(3)]
prof_a = nd.uniform_filter1d(prof_a, 5); 
for k in range(3): prof_f[:, k] = nd.uniform_filter1d(prof_f[:, k], 5)
ri = np.clip(rr.astype(int), 0, len(bins) - 1)
est = np.where(ring, prof_a[ri], np.where(disk, 1.0, est))
radialF = prof_f[ri]
print('sun centre', round(cx0), round(cy0), 'radius', round(r_sun))
ga = np.where(zone, est, alpha)
glow = zone
for k in range(3):
    rgb[..., k] = np.where(ring, radialF[..., k], rgb[..., k])
alpha = np.where(glow & ~disk & ~ring, 0.0, ga)
alpha = np.where(ring & (ga <= 0.01), 0.0, alpha)

# Anti-aliased outline edges against the checker: unmix towards the dark outline colour.
edge = nd.binary_dilation(bg, iterations=2) & ~bg & ~glow & (mx - mn <= 24)
ea = np.clip((T - L) / (T - 25), 0, 1)
for k, ch in enumerate((R, G, B)):
    f = (ch - (1 - ea) * T) / np.maximum(ea, 1e-3)
    rgb[..., k] = np.where(edge & (ea > 0), np.clip(f, 0, 255), rgb[..., k])
alpha = np.where(edge, ea, alpha)

outimg = np.dstack([rgb, alpha * 255]).round().clip(0, 255).astype(np.uint8)
Image.fromarray(outimg, 'RGBA').save(out)
print('transparent px', int((alpha == 0).sum()), 'partial', int(((alpha > 0) & (alpha < 1)).sum()))

# ---- Step 2: derived assets ---------------------------------------------------------------------------
import os
from PIL import ImageDraw

RES = os.path.join(ROOT, "app", "src", "main", "res")
master = Image.open(out).convert("RGBA")
ma = np.asarray(master)

def trim(img, pad=0):
    box = img.getchannel("A").point(lambda v: 255 if v > 8 else 0).getbbox()
    img = img.crop(box)
    if pad:
        canvas = Image.new("RGBA", (img.width + 2 * pad, img.height + 2 * pad), (0, 0, 0, 0))
        canvas.alpha_composite(img, (pad, pad)); img = canvas
    return img

def square(img):
    s = max(img.size)
    c = Image.new("RGBA", (s, s), (0, 0, 0, 0)); c.alpha_composite(img, ((s - img.width) // 2, (s - img.height) // 2))
    return c

# Compact symbol = the artwork above the words (arch, sun, road). The whole logo is one shape joined by its
# outline, so the cut follows the road's lower outline, measured on the source (x, y), plus its stroke.
UNDERSIDE = [(0, 845), (205, 845), (260, 815), (300, 790), (350, 772), (400, 760), (450, 750), (500, 743),
             (550, 737), (600, 732), (650, 728), (700, 729), (745, 733), (770, 727), (800, 715), (850, 690),
             (900, 665), (950, 645), (1000, 620), (1060, 600), (1254, 600)]
ux, uy = zip(*UNDERSIDE)
cut = np.interp(np.arange(ma.shape[1]), ux, uy) + 6
sym_mask = np.arange(ma.shape[0])[:, None] < cut[None, :]
sym = ma.copy(); sym[~sym_mask, 3] = 0
symbol = trim(Image.fromarray(sym, "RGBA"))
full = square(trim(master, pad=12))

DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

def fit(img, box):
    k = box / max(img.size)
    return img.resize((max(1, round(img.width * k)), max(1, round(img.height * k))), Image.LANCZOS)

def centred(img, size, bg=None, shape=None):
    c = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    if bg is not None:
        d = ImageDraw.Draw(c)
        if shape == "circle":
            d.ellipse((0, 0, size - 1, size - 1), fill=bg)
        else:
            d.rounded_rectangle((0, 0, size - 1, size - 1), radius=round(size * 0.18), fill=bg)
    c.alpha_composite(img, ((size - img.width) // 2, (size - img.height) // 2))
    return c

def save(img, *parts):
    path = os.path.join(RES, *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)

# Single-colour silhouette for themed (monochrome) icons and the notification small icon: the symbol's
# shape with its dark outline strokes cut out, so arch, sun and road stay distinct when tinted.
sa = np.asarray(symbol).astype(np.float64)
lum = sa[..., :3].mean(-1); sat = sa[..., :3].max(-1) - sa[..., :3].min(-1)
stroke = (lum < 70) & (sat < 60)
sil_alpha = np.where(stroke, 0, sa[..., 3])
sil_alpha = nd.binary_opening(sil_alpha > 128, iterations=2) * 255
silhouette = Image.fromarray(np.dstack([np.full(sil_alpha.shape + (3,), 255), sil_alpha]).astype(np.uint8), "RGBA")

WHITE = (255, 255, 255, 255)
for name, k in DENS.items():
    # Adaptive icon layers: 108dp canvas, the symbol inside the 66dp safe circle.
    save(centred(fit(symbol, round(62 * k)), round(108 * k)), f"mipmap-{name}", "ic_launcher_foreground.png")
    save(centred(fit(silhouette, round(62 * k)), round(108 * k)), f"drawable-{name}", "ic_launcher_monochrome.png")
    # Legacy launcher icons (API < 26 never runs: minSdk 26, but the manifest still names them).
    save(centred(fit(symbol, round(40 * k)), round(48 * k), WHITE, "rounded"), f"mipmap-{name}", "ic_launcher.png")
    save(centred(fit(symbol, round(36 * k)), round(48 * k), WHITE, "circle"), f"mipmap-{name}", "ic_launcher_round.png")
    # Splash icon: 192dp canvas, the symbol inside the 128dp visible circle.
    save(centred(fit(symbol, round(120 * k)), round(192 * k)), f"mipmap-{name}", "ic_splash_symbol.png")
    # Notification small icon: 24dp, white on transparent (Android tints it by alpha).
    save(centred(fit(silhouette, round(22 * k)), round(24 * k)), f"drawable-{name}", "ic_notification.png")
# Full logo (Arabic and Latin words) for large surfaces: intro, settings "about".
save(fit(full, 768), "drawable-nodpi", "wazaker_logo_full.png")
symbol.save(os.path.join(ROOT, "design", "brand", "source", "wazaker_sunrise_road_symbol.png"), optimize=True)
print("assets written")
