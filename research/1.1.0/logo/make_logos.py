"""Six flat logo ideas for WaZaker as plain SVG. Glyph shapes come from Cairo / Scheherazade New (SIL OFL)."""
import math
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.boundsPen import BoundsPen
F='../fonts/'
cairo=instantiateVariableFont(TTFont(F+'Cairo-VF.ttf'),{'wght':300,'slnt':0}); sch=TTFont(F+'ScheherazadeNew.ttf')
def glyph(font,ch,x,y,h,fill):
    gs=font.getGlyphSet(); n=font.getBestCmap()[ord(ch)]; b=BoundsPen(gs); gs[n].draw(b); x0,y0,x1,y1=b.bounds; k=h/(y1-y0)
    p=SVGPathPen(gs); gs[n].draw(p)
    return f'<path transform="translate({x-(x0+x1)/2*k:.1f} {y+(y0+y1)/2*k:.1f}) scale({k:.4f} {-k:.4f})" d="{p.getCommands()}" fill="{fill}"/>'
N,T,G,W,D='#013956','#7FD1C1','#FFC145','#F7FBFA','#04222F'
bg=lambda c1=N,c2=D:f'<defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{c1}"/><stop offset="1" stop-color="{c2}"/></linearGradient></defs><rect width="512" height="512" fill="url(#g)"/>'
L={}
# 1: dal, and its dot is a rising sun = dhal, the letter of dhikr
rays=''.join(f'<path d="M{262+62*math.cos(a):.1f} {128+62*math.sin(a):.1f}L{262+80*math.cos(a):.1f} {128+80*math.sin(a):.1f}" stroke="{G}" stroke-width="9" stroke-linecap="round"/>' for a in [math.radians(-180+30*i) for i in range(7)])
L['1_dhal']=bg()+glyph(sch,'د',256,318,210,W)+f'<circle cx="262" cy="128" r="42" fill="{G}"/>'+rays
# 2: mihrab, horizon, sun and path
L['2_mihrab']=bg()+f'<path d="M128 420V250C128 170 190 130 256 84C322 130 384 170 384 250V420" fill="none" stroke="{T}" stroke-width="16" stroke-linecap="round"/><path d="M196 330a60 60 0 0 1 120 0Z" fill="{G}"/><path d="M150 330H362" stroke="{W}" stroke-width="10" stroke-linecap="round"/><path d="M240 352h32l44 68h-120Z" fill="{W}"/>'
# 3: ring of beads, one is lit
beads=''.join(f'<circle cx="{256+150*math.cos(a):.1f}" cy="{256+150*math.sin(a):.1f}" r="{24 if i==0 else 14}" fill="{G if i==0 else T}"/>' for i,a in ((i,math.radians(-90+360/20*i)) for i in range(20)))
L['3_tasbih']=bg()+beads+glyph(sch,'ذ',256,262,128,W)
# 4: crescent that holds the sun
L['4_crescent']=bg()+f'<path d="M330 118A160 160 0 1 0 330 394A138 138 0 1 1 330 118Z" fill="{W}"/><circle cx="318" cy="256" r="54" fill="{G}"/>'
# 5: today's symbol, drawn flat with three shapes
L['5_road']=bg()+f'<path d="M112 270a144 144 0 0 1 288 0" fill="none" stroke="{T}" stroke-width="18" stroke-linecap="round"/><path d="M196 288a60 60 0 0 1 120 0Z" fill="{G}"/><path d="M84 306H428C392 340 330 346 300 372C286 386 300 402 326 424H164C164 392 196 372 214 352C222 340 206 330 84 306Z" fill="{W}"/>'
# 6: a drop of light: the heart that wakes up
L['6_light']=bg('#0A5A6B',N)+f'<path d="M256 92C318 176 366 232 366 302A110 110 0 0 1 146 302C146 232 194 176 256 92Z" fill="none" stroke="{W}" stroke-width="15" stroke-linejoin="round"/><circle cx="256" cy="308" r="46" fill="{G}"/><path d="M256 222v20M182 308h14M316 308h14M205 256l10 10M307 256l-10 10" stroke="{G}" stroke-width="9" stroke-linecap="round"/>'
for k,b in L.items(): open(k+'.svg','w').write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">{b}</svg>')
cells=''.join(f'<div class=c><img class=b src="{k}.svg"><div class=s><img src="{k}.svg" style="width:72px"><img src="{k}.svg" style="width:48px"><img src="{k}.svg" style="width:30px"></div><div class=n>{n}</div></div>' for k,n in zip(L,['١ · ذال «الذِّكر» ونقطتها شمس','٢ · محراب وطريق وشروق','٣ · مسبحة وحبة مضيئة','٤ · هلال يحتضن الشمس','٥ · الشعار الحالي مبسّطًا','٦ · قلب يستيقظ بالنور']))
open('sheet.html','w').write(f'''<html dir=rtl><meta charset=utf-8><style>@font-face{{font-family:C;src:url({F}Cairo-VF.ttf);font-weight:200 1000}}body{{margin:0;width:1500px;background:#fff;font:300 30px C;color:#013956;padding:40px;box-sizing:border-box}}.g{{display:grid;grid-template-columns:repeat(3,1fr);gap:46px 40px}}.c{{text-align:center}}.b{{width:300px;border-radius:68px}}.s{{height:90px;display:flex;gap:18px;justify-content:center;align-items:center}}.s img{{border-radius:24%}}</style><div class=g>{cells}</div></html>''')
