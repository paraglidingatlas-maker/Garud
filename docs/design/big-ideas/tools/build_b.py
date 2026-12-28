#!/usr/bin/env python3
"""Idea B, Printed By The Wind: writes src/IdeaB.html (the board fragment) from the pieces below.
usage: python3 tools/build_b.py   then   python3 tools/wrap.py IdeaB 1600 1500 "Idea B: Printed By The Wind"
The flight lines come from tools/paths_b.py, the prints from tools/print_b.py.
"""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths_b as P

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
EAGLE = ('M54,30 C55.6,32.5 56.6,35.5 56.8,39 C60,40.5 63,41 67,40 C73,38.5 79,36 85,32 C83,38 79,43.5 73,47.5 '
         'C68,51 62,53.5 58.5,57 L62,67 L58,65 L54,69 L50,65 L46,67 L49.5,57 C46,53.5 40,51 35,47.5 '
         'C29,43.5 25,38 23,32 C29,36 35,38.5 41,40 C45,41 48,40.5 51.2,39 C51.4,35.5 52.4,32.5 54,30 Z')
ORANGE, PALE, GREY, INK = '#FF6A10', '#ECECEC', '#595959', '#140B04'
PANEL = '#141417'
SOS = '#D32F26'
CAPTION = 'font-size: 15px; font-weight: 600; color: #A1A1A6; line-height: 19px'


def r1(v):
    """One decimal, no trailing zero."""
    s = '%.1f' % v
    return s[:-2] if s.endswith('.0') else s


def label(color='#A1A1A6', size=13, spacing=0.14, lh=18):
    return (f'font-size: {r1(size)}px; font-weight: 800; letter-spacing: {spacing}em; text-transform: uppercase; '
            f'color: {color}; line-height: {lh}px')


def tag(color='#FFFFFF', size=13, lh=18):
    return label(color, size, 0.06, lh)


def eagle_svg(px, fill):
    """The icon eagle on its own, px wide."""
    return (f'<svg viewBox="22 29 64 41" style="width: {r1(px)}px; height: {r1(px * 41 / 64)}px; display: block; flex: none" '
            f'aria-hidden="true"><path d="{EAGLE}" fill="{fill}"></path></svg>')


def eagle_at(cx, cy, width_units, casing_units):
    s = width_units / 62.0
    return (f'<g transform="translate({r1(cx)} {r1(cy)}) scale({s:.3f}) translate(-54 -49.5)">'
            f'<path d="{EAGLE}" fill="{ORANGE}" stroke="{INK}" stroke-width="{2 * casing_units / s:.2f}" stroke-linejoin="round" paint-order="stroke"></path></g>')


# ---- the wind arrowhead: one build everywhere -----------------------------------------------------------------
# It sits at the middle of the frame edge the wind came from, base flush on the edge, and leans along the bearing.
# Size is a fixed share of the frame: base 7.7% of the width, height 6.5%. Solid off-white, black keyline, on a
# plain grey wedge so that it never sits on stripes.
def arrow(from_deg, u, key_px=3.0, bottom=1250.0):
    d = (-math.sin(math.radians(from_deg)), math.cos(math.radians(from_deg)))   # the way the wind travels, on screen
    edges = {'right': ((1000.0, 625.0), (-1.0, 0.0)), 'left': ((0.0, 625.0), (1.0, 0.0)),
             'bottom': ((500.0, bottom), (0.0, -1.0)), 'top': ((500.0, 0.0), (0.0, 1.0))}
    name = max(edges, key=lambda e: d[0] * edges[e][1][0] + d[1] * edges[e][1][1])
    (mx, my), (nx, ny) = edges[name]
    half, h = 38.5, 65.0
    dn = d[0] * nx + d[1] * ny
    ax, ay = mx + d[0] * h / dn, my + d[1] * h / dn
    tx, ty = -ny, nx
    pts = f'M{r1(mx + tx * half)},{r1(my + ty * half)} L{r1(ax)},{r1(ay)} L{r1(mx - tx * half)},{r1(my - ty * half)} Z'
    return (f'<circle cx="{r1(mx)}" cy="{r1(my)}" r="{r1(h * 1.7)}" fill="{GREY}"></circle>'
            f'<path d="{pts}" fill="{PALE}" stroke="#000000" stroke-width="{r1(2 * key_px * u)}" stroke-linejoin="round" paint-order="stroke"></path>')


def tick(x, y, line_px, u, key_px=2.5):
    """The ground tick: a short level bar where the line leaves or meets the ground."""
    w, t = (line_px * 2.4 + 5) * u, max(3.0, line_px * 0.5) * u
    return (f'<rect x="{r1(x - w / 2)}" y="{r1(y - t / 2)}" width="{r1(w)}" height="{r1(t)}" fill="{PALE}" stroke="#000000" '
            f'stroke-width="{r1(2 * key_px * u)}" stroke-linejoin="round" paint-order="stroke"></rect>')


def overlay(px_w, whole, hollow, takeoff, landing, line_px, eagle_px, arrow_svg, aria, casing_px=3.0):
    """The flight line, the ground ticks, the eagle and the wind arrowhead, laid over a print.
    Box 1000 x 1250 = the fixed frame."""
    u = 1000.0 / px_w                                      # box units per shown pixel
    o = [f'<svg viewBox="0 0 1000 1250" preserveAspectRatio="none" role="img" aria-label="{aria}" '
         f'style="position: absolute; left: 0; top: 0; width: 100%; height: 100%; display: block">']
    o.append(arrow_svg)
    line = 'fill="none" stroke-linecap="round" stroke-linejoin="round"'
    o.append(f'<path d="{whole}" {line} stroke="{INK}" stroke-width="{r1((line_px + 2 * casing_px) * u)}"></path>')
    o.append(f'<path d="{whole}" {line} stroke="{ORANGE}" stroke-width="{r1(line_px * u)}"></path>')
    if hollow:                                             # hollow: less than 300 m above lee-side ground
        outer = max(line_px, 9.0)
        butt = 'fill="none" stroke-linecap="butt" stroke-linejoin="round"'
        o.append(f'<path d="{hollow}" {butt} stroke="{INK}" stroke-width="{r1((outer + 2 * casing_px) * u)}"></path>')
        o.append(f'<path d="{hollow}" {butt} stroke="{ORANGE}" stroke-width="{r1(outer * u)}"></path>')
        o.append(f'<path d="{hollow}" {butt} stroke="{INK}" stroke-width="{r1((outer - 6) * u)}"></path>')
    key = 2.5 if px_w >= 300 else 1.5
    o.append(tick(takeoff[0], takeoff[1], line_px, u, key))
    o.append(tick(landing[0], landing[1], line_px, u, key))
    s = eagle_px * u / 62.0                                # the eagle stands on the landing tick
    t = max(3.0, line_px * 0.5) * u
    o.append(eagle_at(landing[0], landing[1] - t / 2 - key * u - 19.5 * s + 1.5 * u, eagle_px * u, casing_px * u))
    o.append('</svg>')
    return ''.join(o)


def stripes(x0, y0, x1, y1, pitch, thick, fill, phase=0.0):
    """Diagonal stripes cut to a rectangle, as plain polygons (no clip path). pitch and thick are measured across the stripe."""
    P2, T2 = pitch * math.sqrt(2), thick * math.sqrt(2)
    out = []
    c = x0 + y0 - P2 + phase
    while c < x1 + y1:
        poly = [(c - y1, y1), (c + T2 - y1, y1), (c + T2 - y0, y0), (c - y0, y0)]
        for lim, keep in ((x0, lambda p: p[0] >= x0), (x1, lambda p: p[0] <= x1)):
            new = []
            for i, a in enumerate(poly):
                bb = poly[(i + 1) % len(poly)]
                if keep(a):
                    new.append(a)
                if keep(a) != keep(bb):
                    f = (lim - a[0]) / (bb[0] - a[0])
                    new.append((lim, a[1] + f * (bb[1] - a[1])))
            poly = new
            if not poly:
                break
        if len(poly) >= 3:
            out.append('<polygon points="%s" fill="%s"></polygon>' % (' '.join(f'{r1(px)},{r1(py)}' for px, py in poly), fill))
        c += P2
    return ''.join(out)


def wordmark(px):
    return (f'<div style="display: flex; align-items: center; gap: {r1(px * 0.3)}px">{eagle_svg(px * 1.7, ORANGE)}'
            f'<div style="font-size: {r1(px)}px; font-weight: 900; letter-spacing: 0.16em; line-height: 1">GARUD</div></div>')


RULE_SHORT = ('Pale: slopes that faced the wind. Black: lee side, 1 in 10 rule. Solid: measured. Striped: model wind. '
              'A drawing rule, not a forecast.')
RULE_LONG = ('Pale: slopes that faced the wind. Black: lee side, 1 in 10 rule. Lee side: not a calm place. '
             'Solid: measured in this flight. Striped: model wind. A drawing rule, not a forecast.')

# ---------------------------------------------------------------------------------------------------------------
# header
header = f'''
<div style="height: 72px; flex: none; display: flex; align-items: flex-end; gap: 30px">
<div style="flex: none; display: flex; flex-direction: column; gap: 6px">
<div style="font-size: 13px; font-weight: 900; letter-spacing: 0.18em; line-height: 16px; color: {PALE}">IDEA B</div>
<h1 style="margin: 0; font-size: 46px; font-weight: 800; line-height: 48px; letter-spacing: -0.01em">Printed By The Wind</h1>
</div>
<div style="flex: 1; font-size: 21px; font-weight: 600; line-height: 27px; color: #C7C7CC; padding-bottom: 1px">When you land, Garud prints the ground you flew over the way the wind you measured met it: pale on the slopes that faced it, black on the lee side, your flight the only colour.</div>
<div style="flex: none; text-align: right; white-space: nowrap; font-size: 13px; font-weight: 700; line-height: 17px; color: #A1A1A6; padding-bottom: 3px">invented flight<br>Kerio Valley, 14 Jan 2027<br>large poster: Bir, second site</div>
</div>'''

# ---------------------------------------------------------------------------------------------------------------
# in the air: plain on purpose
notches = ' '.join(f'M{24 + 39 * i},0 v32' for i in range(1, 8))
air_phone = f'''
<div style="width: 360px; height: 780px; flex: none; position: relative; overflow: hidden; border-radius: 36px; background: #000000; box-shadow: inset 0 0 0 2px #2C2C31; font-variant-numeric: tabular-nums">
<div style="position: absolute; right: 24px; top: 20px; width: 50px; height: 24px; border-radius: 12px; background: {SOS}; color: #FFFFFF; font-size: 12px; font-weight: 900; letter-spacing: 0.08em; line-height: 24px; text-align: center">SOS</div>
<svg viewBox="0 0 360 32" role="img" aria-label="Wind bar: three cells of eight filled, 15 on a scale that is full at 40 km/h" style="position: absolute; left: 0; top: 56px; width: 360px; height: 32px; display: block">
<rect x="24" y="2" width="117" height="28" fill="{PALE}"></rect>
<rect x="25.5" y="3.5" width="309" height="25" fill="none" stroke="{PALE}" stroke-width="3"></rect>
<path d="{notches}" fill="none" stroke="#000000" stroke-width="3"></path>
</svg>
<div style="position: absolute; left: 24px; top: 96px; font-size: 16px; font-weight: 800; letter-spacing: 0.07em; line-height: 20px; color: {PALE}">MEASURED 2 MIN AGO</div>
<div style="position: absolute; left: 24px; top: 172px; font-size: 16px; font-weight: 800; letter-spacing: 0.12em; line-height: 20px; color: #C7C7CC">CLIMB m/s</div>
<div style="position: absolute; left: 18px; top: 192px; font-size: 148px; font-weight: 800; letter-spacing: -0.035em; line-height: 150px">+2.4</div>
<div style="position: absolute; left: 24px; top: 370px; font-size: 16px; font-weight: 800; letter-spacing: 0.12em; line-height: 20px; color: #C7C7CC">ALTITUDE</div>
<div style="position: absolute; left: 22px; top: 390px; display: flex; align-items: baseline; gap: 8px"><div style="font-size: 80px; font-weight: 800; letter-spacing: -0.02em; line-height: 82px">2,960</div><div style="font-size: 30px; font-weight: 800; color: #C7C7CC">m</div></div>
<div style="position: absolute; left: 24px; top: 496px; font-size: 16px; font-weight: 800; letter-spacing: 0.12em; line-height: 20px; color: #C7C7CC">WIND</div>
<div style="position: absolute; left: 22px; top: 516px; display: flex; align-items: baseline; gap: 10px"><div style="font-size: 80px; font-weight: 800; letter-spacing: -0.02em; line-height: 82px">E 15</div><div style="font-size: 22px; font-weight: 800; letter-spacing: 0.02em; color: #C7C7CC; white-space: nowrap">km/h · 2 MIN</div></div>
<div style="position: absolute; left: 24px; right: 24px; top: 694px; height: 58px; box-sizing: border-box; border: 3px solid {PALE}; border-radius: 29px; font-size: 17px; font-weight: 800; letter-spacing: 0.12em; line-height: 52px; text-align: center; color: {PALE}">HOLD TO LAND</div>
</div>'''

m_air = f'''
<div id="m-air" style="width: 392px; flex: none; box-sizing: border-box; padding: 14px 16px 12px; background: {PANEL}; border-radius: 26px; display: flex; flex-direction: column">
<div style="display: flex; justify-content: space-between; margin-bottom: 8px"><div style="{label('#FFFFFF')}">In the air</div><div style="{label()}">14:21 · climbing</div></div>
{air_phone}
<div style="{CAPTION}; margin-top: 8px">No ground, no map: one wind bar and three numbers.<br>The picture comes when you land.</div>
</div>'''

# ---------------------------------------------------------------------------------------------------------------
# after landing: the print with the facts under it
U360 = 1000.0 / 360
hollow_sample = (f'<svg viewBox="0 0 30 16" aria-hidden="true" style="width: 30px; height: 16px; display: block; flex: none; margin-top: 2px">'
                 f'<rect x="1" y="1" width="28" height="14" rx="7" fill="{INK}"></rect>'
                 f'<rect x="2.5" y="3.5" width="25" height="9" rx="4.5" fill="none" stroke="{ORANGE}" stroke-width="3"></rect></svg>')
after_phone = f'''
<div style="width: 360px; height: 780px; flex: none; position: relative; overflow: hidden; border-radius: 36px; background: #000000; box-shadow: inset 0 0 0 2px #2C2C31; font-variant-numeric: tabular-nums">
<div style="position: absolute; left: 26px; right: 26px; top: 20px; display: flex; justify-content: space-between; align-items: baseline"><div style="font-size: 15px; font-weight: 900; letter-spacing: 0.06em; line-height: 18px">KERIO VIEW, ITEN</div><div style="font-size: 13px; font-weight: 800; letter-spacing: 0.04em; color: #A1A1A6">14 JAN 2027 · 2 h 12</div></div>
<div style="position: absolute; left: 0; top: 50px; width: 360px; height: 450px; overflow: hidden; background: {GREY}">
<img src="@@photo:print_kerio_phone@@" alt="The ground at Kerio printed in three flat tones for wind from the east" style="position: absolute; left: 0; top: 0; width: 360px; height: 450px; display: block">
{overlay(360, P.KERIO_WHOLE, P.KERIO_NORTH, P.KERIO_TO, P.KERIO_LAND, 7, 32, arrow(90, U360), 'The flight in orange, the eagle at the landing, an arrowhead on the east edge')}
<div style="position: absolute; right: 4px; top: 194px; font-size: 11px; font-weight: 900; line-height: 12px; color: {PALE}">E</div>
</div>
<div style="position: absolute; left: 0; top: 500px; width: 360px; height: 280px; box-sizing: border-box; padding: 13px 24px 0; background: #000000">
<div style="font-size: 34px; font-weight: 900; letter-spacing: -0.005em; line-height: 36px">WIND FROM E</div>
<div style="font-size: 18px; font-weight: 800; letter-spacing: 0.02em; line-height: 22px; margin-top: 2px">MEASURED 2,400 TO 3,150 m</div>
<div style="font-size: 13px; font-weight: 800; letter-spacing: 0.03em; line-height: 20px; color: #A1A1A6; margin-top: 3px">IN 6 CIRCLES · MODEL SAID E AT 3,100 m<br>E 15 AT 2,400 TO 2,800 m, E 20 ABOVE</div>
<div style="display: flex; gap: 9px; margin-top: 13px">{hollow_sample}<div style="font-size: 15px; font-weight: 700; line-height: 19px">Within 300 m of lee-side ground<br>for 4 of 132 minutes.</div></div>
<svg viewBox="0 0 312 24" role="img" aria-label="Replay bar" style="width: 312px; height: 24px; display: block; margin-top: 9px">
<path d="M2,4 L16,12 L2,20 Z" fill="{PALE}"></path>
<rect x="30" y="9" width="282" height="6" rx="3" fill="#3A3A3F"></rect>
<rect x="30" y="9" width="96" height="6" rx="3" fill="{PALE}"></rect>
<circle cx="126" cy="12" r="11" fill="{ORANGE}"></circle>
</svg>
<div style="font-size: 10.5px; font-weight: 600; line-height: 14px; color: #A1A1A6; margin-top: 8px">{RULE_LONG}</div>
</div>
</div>'''

m_after = f'''
<div id="m-after" style="width: 392px; flex: none; box-sizing: border-box; padding: 14px 16px 12px; background: {PANEL}; border-radius: 26px; display: flex; flex-direction: column">
<div style="display: flex; justify-content: space-between; margin-bottom: 8px"><div style="{label('#FFFFFF')}">After landing</div><div style="{label()}">15:48 · the debrief</div></div>
{after_phone}
<div style="{CAPTION}; margin-top: 8px">Real ground, toned by the wind you measured.<br>Solid: measured. Stripes: the model's wind.</div>
</div>'''


# ---------------------------------------------------------------------------------------------------------------
# what gets posted: two finished posters, one family
def poster(w, h, band, photo, alt, ov, title, title_px, wind, wind_px, line2, line2_px, small_px, mark_px, pad):
    return f'''
<div style="width: {w}px; height: {h}px; flex: none; position: relative; overflow: hidden; border-radius: 4px; background: {GREY}">
<img src="@@photo:{photo}@@" alt="{alt}" style="position: absolute; left: 0; top: 0; width: {w}px; height: {h}px; display: block">
{ov}
<div style="position: absolute; left: 0; right: 0; bottom: 0; height: {band}px; box-sizing: border-box; padding: {pad}px {pad + 4}px 0; background: #000000; color: #FFFFFF">
<div style="display: flex; justify-content: space-between; align-items: baseline"><div style="font-size: {title_px}px; font-weight: 900; letter-spacing: -0.01em; line-height: {title_px}px; white-space: nowrap">{title}</div><div style="font-size: {wind_px}px; font-weight: 900; letter-spacing: 0.02em; white-space: nowrap; color: {PALE}">{wind}</div></div>
<div style="font-size: {line2_px}px; font-weight: 800; letter-spacing: 0.035em; line-height: {r1(line2_px * 1.3)}px; margin-top: {r1(pad * 0.5)}px; white-space: nowrap">{line2}</div>
<div style="display: flex; justify-content: space-between; align-items: flex-end; gap: 16px; margin-top: {r1(pad * 0.42)}px">
<div style="font-size: {small_px}px; font-weight: 600; line-height: {r1(small_px * 1.3)}px; color: #B4B4B9">{RULE_SHORT}</div>
<div style="flex: none; padding-bottom: 1px">{wordmark(mark_px)}</div>
</div>
</div>
</div>'''


BIR_BAND, KERIO_BAND = 130, 94
bir_ov = overlay(520, P.BIR_WHOLE, P.BIR_PASS, P.BIR_TO, P.BIR_LAND, 10, 56, arrow(200, 1000.0 / 520, bottom=1250.0 * (650 - BIR_BAND) / 650),
                 'An invented flight in orange along the main ridge, an arrowhead on the edge the wind came from')
bir_poster = poster(520, 650, BIR_BAND, 'print_bir', 'The ground at Bir Billing printed in three flat tones for wind from the south-south-west',
                    bir_ov, 'BIR BILLING', 50, 'WIND FROM SSW', 24, 'MEASURED IN FLIGHT, 2,300 TO 3,200 m', 13, 9.5, 11, 14)
kerio_ov = overlay(400, P.KERIO_WHOLE, P.KERIO_NORTH, P.KERIO_TO, P.KERIO_LAND, 8, 38, arrow(90, 1000.0 / 400),
                   'The example flight in orange, the eagle at the landing, an arrowhead on the east edge')
kerio_poster = poster(400, 500, KERIO_BAND, 'print_kerio', 'The ground at Kerio printed in three flat tones for wind from the east',
                      kerio_ov, 'KERIO VALLEY', 30, 'WIND FROM E', 18, '14 JAN 2027 · MEASURED IN FLIGHT, 2,400 TO 3,150 m', 10.5, 8.5, 9, 10)


def chip(inner, border=''):
    return (f'<svg viewBox="0 0 22 22" aria-hidden="true" style="width: 22px; height: 22px; display: block; flex: none{border}">{inner}</svg>')


def key_row(chip_svg, text):
    return (f'<div style="display: flex; align-items: center; gap: 7px">{chip_svg}'
            f'<div style="{label("#C7C7CC", 10.5, 0.04, 13)}">{text}</div></div>')


flight_chip = (f'<rect width="22" height="22" fill="{GREY}"></rect><path d="M-2,15 L24,7" fill="none" stroke="{INK}" stroke-width="11"></path>'
               f'<path d="M-2,15 L24,7" fill="none" stroke="{ORANGE}" stroke-width="6"></path>')
hollow_chip = (f'<rect width="22" height="22" fill="{GREY}"></rect><path d="M-2,15 L24,7" fill="none" stroke="{INK}" stroke-width="15"></path>'
               f'<path d="M-2,15 L24,7" fill="none" stroke="{ORANGE}" stroke-width="10"></path>'
               f'<path d="M-2,15 L24,7" fill="none" stroke="{INK}" stroke-width="4"></path>')
key = f'''
<div role="img" aria-label="Key: pale faced the wind, black is the lee side, grey is neither, stripes are the model wind, orange is your flight" style="width: 104px; height: {500 - KERIO_BAND}px; flex: none; display: flex; flex-direction: column; justify-content: space-between">
{key_row(chip(f'<rect width="22" height="22" fill="{PALE}"></rect>'), 'Faced the<br>wind')}
{key_row(chip('<rect width="22" height="22" fill="#000000"></rect><rect x="1" y="1" width="20" height="20" fill="none" stroke="#4A4A50" stroke-width="2"></rect>'), 'Lee side')}
{key_row(chip(f'<rect width="22" height="22" fill="{GREY}"></rect>'), 'Neither')}
{key_row(chip(f'<rect width="22" height="22" fill="{PALE}"></rect><path d="M0,22 L22,0 L22,22 Z" fill="#000000"></path>'), 'Solid:<br>measured')}
{key_row(chip(f'<rect width="22" height="22" fill="{GREY}"></rect>' + stripes(0, 0, 22, 22, 7.4, 3.7, PALE, 2.0)), 'Stripes:<br>model wind')}
{key_row(chip(flight_chip), 'Your flight')}
{key_row(chip(hollow_chip), 'Hollow:<br>by lee-side<br>ground')}
</div>'''

# Which poster comes first. The art director asked for Bir Billing (the striking one) on top; the rules checker
# asked for the example flight first. Run with --kerio-first to get the second order; nothing else changes.
KERIO_FIRST = '--kerio-first' in sys.argv


def poster_block(first, left, right, body):
    top = '' if first else ' margin-top: 14px;'
    right = f'<div style="{tag("#A1A1A6")}">{right}</div>' if right else ''
    return (f'<div style="display: flex; justify-content: space-between;{top} margin-bottom: 6px"><div style="{tag("#FFFFFF")}">{left}</div>{right}</div>\n{body}')


bir_block = lambda first: poster_block(first, 'Second site: Bir Billing · complicated ground', 'invented flight', bir_poster)
kerio_block = lambda first: poster_block(first, 'The example flight: Kerio Valley · plain ground', '',
                                         f'<div style="display: flex; gap: 16px">{kerio_poster}{key}</div>')
blocks = (kerio_block(True) + bir_block(False)) if KERIO_FIRST else (bir_block(True) + kerio_block(False))
m_share = f'''
<div id="m-share" style="width: 552px; flex: none; box-sizing: border-box; padding: 14px 16px 12px; background: {PANEL}; border-radius: 26px; display: flex; flex-direction: column">
<div style="display: flex; justify-content: space-between; margin-bottom: 10px"><div style="{label('#FFFFFF')}">What gets posted</div><div style="{label()}">real ground · stills only</div></div>
{blocks}
<div style="{CAPTION}; margin-top: 8px; letter-spacing: -0.01em; white-space: nowrap">Striking where the mountains are complicated, plain where the ground is plain.<br>No speed, no distance: the only heights are where wind was measured.</div>
</div>'''


# ---------------------------------------------------------------------------------------------------------------
# beside the posters: the tour set, then the mark at coin size
def tour_day(n, photo, wind, deg):
    u = 1000.0 / 128
    foot = 28
    ov = (f'<svg viewBox="0 0 1000 1250" preserveAspectRatio="none" aria-hidden="true" style="position: absolute; left: 0; top: 0; width: 100%; height: 100%; display: block">'
          f'{arrow(deg, u, 2.0, 1250.0 * (160 - foot) / 160)}'
          f'<path d="{P.TOUR[n]}" fill="none" stroke="{INK}" stroke-width="{r1(7.5 * u)}" stroke-linecap="round" stroke-linejoin="round"></path>'
          f'<path d="{P.TOUR[n]}" fill="none" stroke="{ORANGE}" stroke-width="{r1(3.5 * u)}" stroke-linecap="round" stroke-linejoin="round"></path></svg>')
    return (f'<div style="width: 128px; height: 160px; flex: none; position: relative; overflow: hidden; border-radius: 3px; background: {GREY}">'
            f'<img src="@@photo:{photo}@@" alt="Bir Billing printed for wind from {wind}" style="position: absolute; left: 0; top: 0; width: 128px; height: 160px; display: block">{ov}'
            f'<div style="position: absolute; left: 0; right: 0; bottom: 0; height: {foot}px; box-sizing: border-box; padding: 0 9px; background: #000000; display: flex; justify-content: space-between; align-items: center; '
            f'font-size: 11px; font-weight: 900; letter-spacing: 0.06em; line-height: 14px; color: #FFFFFF"><div>DAY {n}</div><div style="color: {PALE}">{wind}</div></div></div>')


tour_head = f'<div style="{tag("#FFFFFF")}">A tour</div><div style="{tag("#A1A1A6", 11.5, 16)}">one print a day</div>'
tour_set = f'''<div style="height: 650px; flex: none; display: flex; flex-direction: column; justify-content: space-between">
{tour_day(1, 'print_bir_day1', 'SSW', 200)}{tour_day(2, 'print_bir_day2', 'WSW', 250)}{tour_day(3, 'print_bir_day3', 'SSE', 150)}{tour_day(4, 'print_bir_day4', 'WNW', 290)}
</div>'''


def coin(box, eagle_px, arrow_px, bg, fg, radius):
    """The idea's coin mark: the icon eagle with one arrowhead on the edge the wind came from."""
    a = arrow_px
    return (f'<div style="width: {box}px; height: {box}px; flex: none; position: relative; overflow: hidden; border-radius: {radius}px; background: {bg}">'
            f'<svg viewBox="22 29 64 41" aria-hidden="true" style="position: absolute; left: {r1((box - eagle_px) / 2 - a * 0.25)}px; top: {r1((box - eagle_px * 41 / 64) / 2)}px; width: {eagle_px}px; height: {r1(eagle_px * 41 / 64)}px; display: block"><path d="{EAGLE}" fill="{fg}"></path></svg>'
            f'<svg viewBox="0 0 10 12" aria-hidden="true" style="position: absolute; right: 0; top: {r1((box - a * 1.2) / 2)}px; width: {a}px; height: {r1(a * 1.2)}px; display: block"><path d="M0,6 L10,0 L10,12 Z" fill="{PALE if bg != "#000000" else fg}"></path></svg>'
            f'</div>')


def specimen(pic, text):
    return f'<div style="display: flex; flex-direction: column; align-items: center; gap: 6px">{pic}<div style="{label("#A1A1A6", 11, 0.14, 14)}">{text}</div></div>'


m_mark = f'''
<div id="m-mark" style="height: 524px; flex: none; box-sizing: border-box; padding: 14px 12px 12px; background: {PANEL}; border-radius: 16px; display: flex; flex-direction: column; justify-content: space-between">
<div><div style="{label('#FFFFFF')}">The mark</div><div style="{label('#A1A1A6', 11.5, 0.1, 16)}">coin size</div></div>
<div role="img" aria-label="The eagle with one wind arrowhead, as an app icon and at 48 and 24 pixels" style="display: flex; flex-direction: column; align-items: center; gap: 22px">
{specimen(coin(96, 66, 16, '#0A1428', ORANGE, 22), 'icon')}
{specimen(coin(48, 34, 8, '#000000', '#FFFFFF', 0), '48 px')}
{specimen(coin(24, 17, 4, '#000000', '#FFFFFF', 0), '24 px')}
</div>
<div style="{CAPTION}">Eagle plus one<br>arrowhead:<br>weak. Known<br>by its poster.</div>
</div>'''

# The tour set stands beside the Bir poster and the mark beside the Kerio poster, whichever order they are in.
if KERIO_FIRST:
    side_inner = (f'<div style="height: 42px; flex: none"></div>{m_mark}'
                  f'<div style="height: 38px; flex: none; display: flex; flex-direction: column; justify-content: flex-end">{tour_head}</div>{tour_set}')
else:
    side_inner = (f'<div style="height: 66px; flex: none; box-sizing: border-box; padding-top: 14px">{tour_head}</div>{tour_set}'
                  f'<div style="height: 14px; flex: none"></div>{m_mark}')
side = f'''
<div style="width: 128px; flex: none; display: flex; flex-direction: column">
{side_inner}
</div>'''


# ---------------------------------------------------------------------------------------------------------------
# also: the plain day, the armed screen, the day not flown, the stamp
def small_phone(inner):
    return (f'<div style="width: 170px; height: 368px; flex: none; position: relative; overflow: hidden; border-radius: 18px; background: #000000; '
            f'box-shadow: inset 0 0 0 2px #2C2C31; font-variant-numeric: tabular-nums">{inner}</div>')


U170 = 1000.0 / 170
plain_ov = overlay(170, P.KERIO_GLIDE, None, P.KERIO_TO, P.KERIO_LAND, 4, 20, arrow(90, U170, 2.0),
                   'A short flight from the take-off down to the landing', casing_px=2.0)
plain_day = small_phone(f'''
<div style="position: absolute; left: 14px; right: 14px; top: 9px; display: flex; justify-content: space-between; font-size: 10px; font-weight: 800; letter-spacing: 0.05em; line-height: 14px"><div>09:12 TO 09:20</div><div style="color: #A1A1A6">8 MIN</div></div>
<div style="position: absolute; left: 0; top: 30px; width: 170px; height: 212px; overflow: hidden; background: {GREY}">
<img src="@@photo:print_kerio_plain@@" alt="The Kerio print with every tone in stripes" style="position: absolute; left: 0; top: 0; width: 170px; height: 212px; display: block">
{plain_ov}
</div>
<div style="position: absolute; left: 14px; right: 10px; top: 254px">
<div style="font-size: 15px; font-weight: 900; line-height: 17px">NO WIND MEASURED</div>
<div style="font-size: 12px; font-weight: 800; letter-spacing: 0.04em; line-height: 16px; color: #C7C7CC; margin-top: 3px">MODEL WIND SHOWN</div>
<div style="font-size: 10.5px; font-weight: 600; line-height: 14px; color: #A1A1A6; margin-top: 8px">No full circle flown, so every tone is striped.</div>
</div>''')


def dashes():
    d = '<div style="width: 22px; height: 8px; background: #A1A1A6"></div>'
    return d + d


def field(top, text):
    return (f'<div style="position: absolute; left: 12px; top: {top}px; font-size: 10px; font-weight: 800; letter-spacing: 0.12em; line-height: 12px; color: #A1A1A6">{text}</div>'
            f'<div style="position: absolute; left: 12px; top: {top + 26}px; display: flex; gap: 7px">{dashes()}</div>')


armed = small_phone(f'''
<div style="position: absolute; right: 12px; top: 10px; width: 22px; height: 12px; border-radius: 6px; background: {SOS}"></div>
<svg viewBox="0 0 170 18" role="img" aria-label="Wind bar in stripes: model wind 10 on a scale of 40" style="position: absolute; left: 0; top: 30px; width: 170px; height: 18px; display: block">
{stripes(12, 0, 48.5, 18, 12, 6, PALE, 3.0)}
<rect x="13" y="1" width="144" height="16" fill="none" stroke="{PALE}" stroke-width="2"></rect>
</svg>
<div style="position: absolute; left: 12px; top: 54px; font-size: 12px; font-weight: 900; letter-spacing: 0.05em; line-height: 15px; color: {PALE}">MODEL WIND E 10</div>
<div style="position: absolute; left: 12px; top: 70px; font-size: 9px; font-weight: 800; letter-spacing: 0.05em; line-height: 12px; color: #A1A1A6">700 hPa, ABOUT 3,100 m</div>
{field(104, 'CLIMB m/s')}
{field(166, 'ALTITUDE')}
{field(228, 'WIND')}
<div style="position: absolute; left: 12px; right: 12px; top: 300px">
<div style="font-size: 24px; font-weight: 900; letter-spacing: 0.04em; line-height: 26px">ARMED</div>
<div style="font-size: 10.5px; font-weight: 800; letter-spacing: 0.06em; line-height: 14px; color: #C7C7CC; margin-top: 3px">KERIO VIEW, ITEN</div>
</div>''')

notflown_ov = (f'<svg viewBox="0 0 1000 1250" preserveAspectRatio="none" aria-hidden="true" style="position: absolute; left: 0; top: 0; width: 100%; height: 100%; display: block">'
               f'{arrow(270, U170, 2.0)}</svg>')
not_flown = small_phone(f'''
<div style="position: absolute; left: 14px; right: 14px; top: 9px; font-size: 10px; font-weight: 800; letter-spacing: 0.05em; line-height: 14px">KERIO VIEW, ITEN</div>
<div style="position: absolute; left: 0; top: 30px; width: 170px; height: 212px; overflow: hidden; background: {GREY}">
<img src="@@photo:print_kerio_west@@" alt="The Kerio print in stripes for a model wind from the west, with no flight on it" style="position: absolute; left: 0; top: 0; width: 170px; height: 212px; display: block">
{notflown_ov}
</div>
<div style="position: absolute; left: 14px; right: 10px; top: 251px">
<div style="font-size: 25px; font-weight: 900; letter-spacing: -0.01em; line-height: 27px">Not today.</div>
<div style="font-size: 12px; font-weight: 700; line-height: 15px; color: #C7C7CC; margin-top: 4px">You said: too windy on launch.</div>
<div style="font-size: 12px; font-weight: 800; letter-spacing: 0.04em; line-height: 15px; color: {PALE}; margin-top: 7px">MODEL WIND W 30</div>
<div style="font-size: 10.5px; font-weight: 600; line-height: 14px; color: #A1A1A6; margin-top: 2px">Model wind shown, in stripes.</div>
</div>''')

stamp = f'''
<div style="width: 207px; height: 368px; flex: none; position: relative; overflow: hidden; border-radius: 4px; background: #000000">
<img src="@@photo:legs@@" alt="The pilot's own photo in flight, boots over the escarpment" style="position: absolute; left: 0; top: 0; width: 207px; height: 368px; object-fit: cover; object-position: 52% 50%; display: block">
<div role="img" aria-label="Stamp: the eagle, wind from E, measured, with an arrowhead on its east edge" style="position: absolute; left: 10px; bottom: 10px; width: 74px; height: 62px; background: {PALE}">
<div style="position: absolute; left: 20px; top: 9px">{eagle_svg(30, ORANGE)}</div>
<div style="position: absolute; left: 0; width: 70px; top: 33px; text-align: center; font-size: 8.5px; font-weight: 900; letter-spacing: 0.04em; line-height: 10.5px; color: #000000">WIND FROM E<br>MEASURED</div>
<svg viewBox="0 0 10 12" aria-hidden="true" style="position: absolute; right: 0; top: 12px; width: 10px; height: 12px; display: block"><path d="M0,6 L10,0 L10,12 Z" fill="#000000"></path></svg>
</div>
</div>'''


def item(pic, text):
    return (f'<div style="display: flex; flex-direction: column; align-items: flex-start; gap: 5px">{pic}'
            f'<div style="{tag("#FFFFFF", 12.5, 16)}">{text}</div></div>')


m_more = f'''
<div id="m-more" style="width: 800px; flex: 1; min-height: 0; box-sizing: border-box; padding: 11px 16px 8px; background: {PANEL}; border-radius: 26px; display: flex; flex-direction: column">
<div style="{label('#FFFFFF')}; margin-bottom: 6px">Also</div>
<div style="display: flex; justify-content: space-between; align-items: flex-start">
{item(plain_day, 'The plain day')}
{item(armed, 'Before take-off')}
{item(not_flown, 'A day not flown')}
{item(stamp, 'Stamp on your photo')}
</div>
</div>'''

board = f'''<helmet>
<link href="https://fonts.googleapis.com/css2?family=Inter+Tight:wght@600;700;800;900&amp;display=swap" rel="stylesheet">
<style>
body{{margin:0}}
</style>
</helmet>
<div style="width: 1600px; height: 1500px; box-sizing: border-box; padding: 44px; background: #0B0B0D; color: #FFFFFF; font-family: 'Inter Tight', sans-serif; display: flex; flex-direction: column; gap: 14px; overflow: hidden">
{header}
<div style="flex: 1; min-height: 0; display: flex; gap: 16px">
<div style="width: 800px; flex: none; display: flex; flex-direction: column; gap: 14px">
<div style="display: flex; gap: 16px; flex: none">
{m_air}
{m_after}
</div>
{m_more}
</div>
{m_share}
{side}
</div>
</div>
'''
assert '{{' not in board and '}}' not in board
open(os.path.join(ROOT, 'src', 'IdeaB.html'), 'w', encoding='utf-8').write(board)
print('wrote src/IdeaB.html', len(board), 'chars')
