"""WaZaker Naskh: DigitalKhatt New Madina (SIL OFL 1.1) made usable for ordinary text.

The mushaf font has almost no word space, only tiny ayah numbers and no punctuation. This widens the space and takes
numbers, punctuation and Latin letters from Scheherazade New (SIL OFL 1.1). The result stays under the OFL, with a new name
because "Scheherazade" and "SIL" are reserved. Ayat keep the untouched original font.
  python3 make_naskh.py DigitalKhattV2.ttf ScheherazadeNew-Regular.ttf wazaker_naskh.ttf
"""
import sys
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.boundsPen import BoundsPen

base, donor = TTFont(sys.argv[1]), TTFont(sys.argv[2])
WORD_SPACE = 270                                   # of 1000; the original leaves this to mushaf justification
k = base["head"].unitsPerEm / donor["head"].unitsPerEm
want = "،؛؟.:!«»()[]{}\"'-–—·/%*+=_@&#…﴿﴾ﷺ٫٬٪" + "٠١٢٣٤٥٦٧٨٩0123456789" + "".join(map(chr, list(range(65, 91)) + list(range(97, 123))))
dg, dc = donor.getGlyphSet(), donor.getBestCmap()
order, added = list(base.getGlyphOrder()), 0
for ch in want:
    src = dc.get(ord(ch))
    if not src:
        print("not in the donor:", ch); continue
    rec = DecomposingRecordingPen(dg); dg[src].draw(rec)
    pen = TTGlyphPen(None); rec.replay(TransformPen(pen, (k, 0, 0, k, 0, 0)))
    name = "wz.uni%04X" % ord(ch)
    g = pen.glyph(); order.append(name); base["glyf"].glyphs[name] = g; g.recalcBounds(base["glyf"])
    base["hmtx"].metrics[name] = (round(dg[src].width * k), getattr(g, "xMin", 0) or 0)
    for t in base["cmap"].tables:
        if t.isUnicode(): t.cmap[ord(ch)] = name
    added += 1
base.setGlyphOrder(order); base["glyf"].glyphOrder = order; base["maxp"].numGlyphs = len(order)
sp = base.getBestCmap()[32]; print("word space was", base["hmtx"].metrics[sp]); base["hmtx"].metrics[sp] = (WORD_SPACE, 0)
if 0xA0 in base.getBestCmap(): base["hmtx"].metrics[base.getBestCmap()[0xA0]] = (WORD_SPACE, 0)
for t in ("DSIG", "VDMX", "hdmx", "LTSH"):
    if t in base: del base[t]
for n in list(base["name"].names):
    new = {1: "WaZaker Naskh", 3: "WaZaker Naskh 1.0", 4: "WaZaker Naskh", 6: "WaZakerNaskh-Regular", 16: "WaZaker Naskh"}.get(n.nameID)
    if n.nameID == 0: n.string = "Copyright (c) 2020-2024 DigitalKhatt contributors. Numbers, punctuation and Latin: Copyright (c) 1994-2026 SIL Global."
    elif new: n.string = new
base.save(sys.argv[3]); print("added", added)
