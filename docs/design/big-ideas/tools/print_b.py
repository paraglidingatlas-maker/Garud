#!/usr/bin/env python3
"""Idea B, Printed By The Wind: render the print from real elevation tiles.

usage: python3 tools/print_b.py            # writes every print into photos/ and registers them in photos/photos.json
       python3 tools/print_b.py --debug    # also writes shots/_dbg_*.png with a kilometre grid (for placing flight lines)

The drawing rule (docs/research/edge/15-ideas.md, Idea B):
  FACING (off-white): ground steeper than 8 degrees that faces within 70 degrees of the wind's bearing, not in the lee.
  LEE SIDE (black):   a line traced upwind, rising 1 m in every 10 m, meets higher ground within 3 km
                      (Winstral's maximum upwind slope index at about 5.7 degrees).
  PLAIN (grey):       everything else.
  SOLID tone:         ground within 300 m in height of where the flight measured wind.
  COARSE STRIPES:     in place of the off-white and the black where the tone comes from the model wind.
  A plain grey disc 300 m across covers every take-off and landing.
Three flat tones only, hard but smooth edges, no patch narrower than about one sixtieth of the frame.
No flight line, arrowhead or words are drawn here: the board lays them over the PNG.
"""
import json, math, os, sys
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
LEAD = os.path.join(os.path.dirname(ROOT), 'lead')
PHOTOS = os.path.join(ROOT, 'photos')
SHOTS = os.path.join(ROOT, 'shots')

OFFWHITE, GREY, BLACK = (236, 236, 236), (89, 89, 89), (0, 0, 0)
Z = 12
N = 2 ** Z
EARTH = 40075016.686


def load_tiles(tdir, x0, y0, nx, ny):
    rows = []
    for y in range(y0, y0 + ny):
        row = []
        for x in range(x0, x0 + nx):
            a = np.asarray(Image.open(os.path.join(tdir, f'{Z}_{x}_{y}.png')).convert('RGB')).astype(np.float64)
            row.append(a[:, :, 0] * 256 + a[:, :, 1] + a[:, :, 2] / 256 - 32768)
        rows.append(np.hstack(row))
    return np.vstack(rows)


class Site:
    def __init__(self, name, tdir, x0, y0, nx, ny, lat, lon):
        self.name = name
        self.D = load_tiles(os.path.join(LEAD, tdir), x0, y0, nx, ny)
        self.mpp = EARTH * math.cos(math.radians(lat)) / N / 256      # metres per cell at this latitude
        self.tx = ((lon + 180) / 360 * N - x0) * 256                  # take-off, in cells
        self.ty = ((1 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2 * N - y0) * 256

    def height(self, east_m, north_m):
        return float(self.D[int(round(self.ty - north_m / self.mpp)), int(round(self.tx + east_m / self.mpp))])


def gauss(a, sigma):
    """Gaussian blur of a float array (separable, edges repeated)."""
    if sigma <= 0:
        return a.astype(np.float32)
    r = max(1, int(math.ceil(sigma * 3)))
    k = np.exp(-0.5 * (np.arange(-r, r + 1) / sigma) ** 2)
    k = (k / k.sum()).astype(np.float32)
    a = a.astype(np.float32)
    for axis in (0, 1):
        padw = [(0, 0), (0, 0)]
        padw[axis] = (r, r)
        p = np.pad(a, padw, mode='edge')
        out = np.zeros_like(a)
        n = a.shape[axis]
        for i, w in enumerate(k):
            out += w * (p[i:i + n, :] if axis == 0 else p[:, i:i + n])
        a = out
    return a


def classify(site, wind_from_deg, slope_min=8.0, facing=70.0, reach_m=3000.0, rise=0.1):
    """Returns two boolean grids on the elevation cells: facing the wind, and lee side."""
    D, mpp = site.D, site.mpp
    S = gauss(D, 1.2).astype(np.float64)                  # take the tile noise off before slopes are measured
    gy, gx = np.gradient(S, mpp)                          # gy grows to the south (image down), gx to the east
    slope = np.degrees(np.arctan(np.hypot(gx, gy)))
    aspect = (np.degrees(np.arctan2(-gx, gy)) + 360) % 360   # compass bearing the slope faces (downhill)
    diff = np.abs((aspect - wind_from_deg + 180) % 360 - 180)
    faces = (slope > slope_min) & (diff < facing)
    ux, un = math.sin(math.radians(wind_from_deg)), math.cos(math.radians(wind_from_deg))
    H, W = D.shape
    yy, xx = np.mgrid[0:H, 0:W]
    lee = np.zeros(D.shape, bool)
    for i in range(1, int(reach_m / mpp) + 1):            # walk upwind, one cell at a time
        sx = np.clip(np.rint(xx + ux * i).astype(int), 0, W - 1)
        sy = np.clip(np.rint(yy - un * i).astype(int), 0, H - 1)
        lee |= S[sy, sx] > S + i * mpp * rise
    return faces & ~lee, lee, S


def drop_specks(cls, min_cells):
    """Give every connected patch smaller than min_cells the tone that surrounds it most. cls: small ints."""
    H, W = cls.shape
    out = cls.copy()
    for _ in range(3):                                     # a few passes: filling one speck can free another
        seen = np.zeros((H, W), bool)
        changed = False
        for y0 in range(H):
            for x0 in range(W):
                if seen[y0, x0]:
                    continue
                c = out[y0, x0]
                stack = [(y0, x0)]
                seen[y0, x0] = True
                cells, border = [], {}
                big = False
                while stack:
                    y, x = stack.pop()
                    if not big:
                        cells.append((y, x))
                        if len(cells) >= min_cells:
                            big = True
                    for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        v, u = y + dy, x + dx
                        if 0 <= v < H and 0 <= u < W:
                            if out[v, u] == c:
                                if not seen[v, u]:
                                    seen[v, u] = True
                                    stack.append((v, u))
                            elif not big:
                                border[int(out[v, u])] = border.get(int(out[v, u]), 0) + 1
                if not big and border:
                    to = max(border, key=border.get)
                    for y, x in cells:
                        out[y, x] = to
                    changed = True
        if not changed:
            break
    return out


def components(mask):
    """Connected patches (4-neighbour) of a boolean grid, as lists of (y, x). Plain Python: the grids are small."""
    H, W = mask.shape
    m = mask.tolist()
    seen = [[False] * W for _ in range(H)]
    out = []
    for y0 in range(H):
        row = m[y0]
        for x0 in range(W):
            if not row[x0] or seen[y0][x0]:
                continue
            seen[y0][x0] = True
            stack = [(y0, x0)]
            cells = []
            while stack:
                y, x = stack.pop()
                cells.append((y, x))
                if y + 1 < H and m[y + 1][x] and not seen[y + 1][x]:
                    seen[y + 1][x] = True; stack.append((y + 1, x))
                if y > 0 and m[y - 1][x] and not seen[y - 1][x]:
                    seen[y - 1][x] = True; stack.append((y - 1, x))
                if x + 1 < W and m[y][x + 1] and not seen[y][x + 1]:
                    seen[y][x + 1] = True; stack.append((y, x + 1))
                if x > 0 and m[y][x - 1] and not seen[y][x - 1]:
                    seen[y][x - 1] = True; stack.append((y, x - 1))
            out.append(cells)
    return out


def drop_thin_striped(cls, inband, period_cells):
    """A striped patch that cannot hold two full stripes says nothing: it becomes plain grey.
    cls: 0 lee, 1 plain, 2 facing, on the cell grid. inband: cells drawn solid. period_cells: stripe period along x."""
    out = cls.copy()
    for k in (0, 2):
        for cells in components((cls == k) & ~inband):
            a = np.array(cells)
            d = a[:, 0] + a[:, 1]                           # the stripes run along x + y = constant
            if (d.max() - d.min() + 1) < 2.0 * period_cells or len(cells) < 1.6 * period_cells ** 2:
                out[a[:, 0], a[:, 1]] = 1
    return out


def pooled_components(mask, q=4):
    """Patches of a big boolean mask, found on a grid q times coarser. Yields (cells as an array, the coarse shape)."""
    H, W = mask.shape
    h, w = H // q, W // q
    small = mask[:h * q, :w * q].reshape(h, q, w, q).any(axis=(1, 3))
    return [np.array(c) for c in components(small)], (h, w)


def clean_stripes(tone, solid_tone, period, q=4):
    """Tidy one tone's mask (big pixels; solid shapes and stripes together): take the slivers off the stripe ends,
    drop the crumbs, and drop stripes that stand alone (a lone dash is noise, not a shape). Solid shapes stay."""
    H, W = tone.shape
    s = period * 0.075
    opened = (gauss(gauss(tone.astype(np.float32), s) > 0.70, s) > 0.30) | solid_tone

    def erase(mask, kill_cells, shape):
        k = np.zeros(shape, bool)
        for a in kill_cells:
            k[a[:, 0], a[:, 1]] = True
        if k.any():
            big = np.zeros((H, W), bool)
            big[:shape[0] * q, :shape[1] * q] = np.repeat(np.repeat(k, q, axis=0), q, axis=1)
            mask &= ~big | solid_tone
        return mask

    comps, shape = pooled_components(opened & ~solid_tone, q)            # crumbs: stripe pieces under 0.85 of a period
    opened = erase(opened, [a for a in comps if len(a) * q * q < CRUMB * period ** 2], shape)
    near = gauss(opened.astype(np.float32), period * 0.20) > 0.10       # stripes of one patch join; lone ones do not
    comps, shape = pooled_components(near, q)
    h, w = shape
    pool = lambda m: m[:h * q, :w * q].reshape(h, q, w, q).sum(axis=(1, 3))
    area, has_solid = pool(opened), pool(solid_tone)
    lone = [a for a in comps if area[a[:, 0], a[:, 1]].sum() < LONE * period ** 2 and not has_solid[a[:, 0], a[:, 1]].any()]
    return erase(opened, lone, shape)


CRUMB, LONE = 0.30, 0.9                                     # in units of the stripe period squared


def render(site, wind_from_deg, frame_km, takeoff_at, out_px, solid_band=None, discs_m=(), stripe_div=16.0,
           all_striped=False, classes=None, min_patch=1 / 60.0):
    """One print.
    frame_km   (width, height) of the fixed frame in km
    takeoff_at (share of width from the left, share of height from the top) where the take-off sits
    out_px     (width, height) of the PNG
    solid_band (low, high) ground heights in m drawn solid; None = nothing solid
    discs_m    [(east_m, north_m)] centres of the 300 m plain discs
    stripe_div the stripe period is the output width divided by this
    """
    faces, lee, S = classes if classes else classify(site, wind_from_deg)
    mpp = site.mpp
    wk, hk = frame_km
    cw, ch = wk * 1000 / mpp, hk * 1000 / mpp               # frame size in cells
    left, top = site.tx - takeoff_at[0] * cw, site.ty - takeoff_at[1] * ch
    pad = 24
    x0, y0 = int(math.floor(left)) - pad, int(math.floor(top)) - pad
    x1, y1 = int(math.ceil(left + cw)) + pad, int(math.ceil(top + ch)) + pad
    cls = np.ones((y1 - y0, x1 - x0), np.uint8)             # 1 plain
    cls[faces[y0:y1, x0:x1]] = 2                            # 2 facing
    cls[lee[y0:y1, x0:x1]] = 0                              # 0 lee side (wins)

    # 1. few large shapes: smooth each tone on the grid to the patch width, then drop what is still a speck
    width_cells = cw * min_patch                            # narrowest patch allowed, in cells
    sig = width_cells / 2.6
    ind = np.stack([gauss((cls == k).astype(np.float32), sig) for k in (0, 1, 2)])
    cls = ind.argmax(0).astype(np.uint8)
    cls = drop_specks(cls, int(round(1.6 * width_cells ** 2)))

    # 2. solid where the ground is within 300 m in height of where wind was measured, stripes elsewhere
    W, Hh = out_px
    SS = 2                                                  # the PNG is cut at twice its own size, then averaged
    big = (W * SS, Hh * SS)
    box = (left - x0, top - y0, left - x0 + cw, top - y0 + ch)
    scale = big[0] / cw                                     # big pixels per cell
    period = big[0] / stripe_div
    if solid_band and not all_striped:
        g = S[y0:y1, x0:x1]
        inband = ((g >= solid_band[0]) & (g <= solid_band[1])).astype(np.float32)
        inband = (gauss(inband, sig) > 0.5)
        inband = drop_specks(inband.astype(np.uint8), int(round(4 * width_cells ** 2))).astype(bool)
    else:
        inband = np.zeros(cls.shape, bool)
    cls = drop_thin_striped(cls, inband, period / scale)    # no striped patch with fewer than two full stripes

    # 3. smooth edges: upscale each tone's mask as a soft field to four times the shown size, then cut again
    def up(mask, sig_cells):
        im = Image.fromarray(gauss(mask.astype(np.float32), sig_cells), mode='F')
        im = im.resize(big, Image.BICUBIC, box=box)
        return gauss(np.asarray(im, dtype=np.float32), scale * 0.6)

    fields = np.stack([up(cls == k, 1.4) for k in (0, 1, 2)])
    hi = fields.argmax(0)
    solid = up(inband, 1.4) > 0.5 if inband.any() else np.zeros((big[1], big[0]), bool)
    yy, xx = np.mgrid[0:big[1], 0:big[0]]
    stripe = ((xx + yy) % period) < (period * 0.5)          # coarse diagonal, half on and half off

    img = np.empty((big[1], big[0], 3), np.uint8)
    img[:] = GREY
    for k, tone in ((2, OFFWHITE), (0, BLACK)):
        m = hi == k
        img[clean_stripes(m & (solid | stripe), m & solid, period) & m] = tone   # solid, or stripes on the plain grey
    # 4. the plain disc, 300 m across, on every take-off and landing
    im = Image.fromarray(img)
    d = ImageDraw.Draw(im)
    for e, n in discs_m:
        cx = (site.tx + e / mpp - left) * scale
        cy = (site.ty - n / mpp - top) * scale
        r = 150 / mpp * scale
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=GREY)
    im = im.resize((W, Hh), Image.BOX)                      # average down: hard edges without staircase pixels

    a = hi
    shares = {
        'lee': float((a == 0).mean()), 'plain': float((a == 1).mean()), 'facing': float((a == 2).mean()),
        'solid_of_toned': float((solid & (a != 1)).sum() / max(1, (a != 1).sum())),
    }

    def to_share(e, n):                                     # metres east/north of take-off -> shares of the frame
        return ((site.tx + e / mpp - left) / cw, (site.ty - n / mpp - top) / ch)

    return im, shares, to_share, hi, solid


def debug_sheet(key, im, site, frame, to, size):
    """The print with a kilometre grid from the take-off and height contours, for placing a flight line."""
    g = im.convert('RGB').copy()
    d = ImageDraw.Draw(g)
    W, Hh = size
    mpp = site.mpp
    cw, ch = frame[0] * 1000 / mpp, frame[1] * 1000 / mpp
    left, top = site.tx - to[0] * cw, site.ty - to[1] * ch
    el = Image.fromarray(site.D.astype(np.float32), mode='F').resize((W, Hh), Image.BICUBIC, box=(left, top, left + cw, top + ch))
    el = np.asarray(el)
    cols = {1400: (0, 160, 255), 2000: (0, 220, 120), 2600: (255, 220, 0), 3200: (255, 120, 0), 3800: (255, 0, 200), 4400: (160, 0, 255)}
    px = g.load()
    for lv, c in cols.items():
        m = el > lv
        edge = (m[1:, 1:] != m[:-1, 1:]) | (m[1:, 1:] != m[1:, :-1])
        ys, xs = np.nonzero(edge)
        for y, x in zip(ys, xs):
            px[int(x) + 1, int(y) + 1] = c
    for km in range(-12, 16):
        x = (to[0] + km / frame[0]) * W
        y = (to[1] - km / frame[1]) * Hh
        if 0 < x < W:
            d.line([(x, 0), (x, Hh)], fill=(255, 106, 16), width=1)
            d.text((x + 2, 2), f'{km}E', fill=(255, 106, 16))
        if 0 < y < Hh:
            d.line([(0, y), (W, y)], fill=(255, 106, 16), width=1)
            d.text((2, y + 2), f'{km}N', fill=(255, 106, 16))
    g.save(os.path.join(SHOTS, f'_dbg_{key}.png'))


def register(entries):
    """Add keys to photos/photos.json without touching the others. Atomic: other builders read it meanwhile."""
    pj = os.path.join(PHOTOS, 'photos.json')
    data = json.load(open(pj, encoding='utf-8'))
    for k, v in entries.items():
        old = data.get(k, {})
        v = dict(v)
        v['blob'] = old.get('blob', 'PENDING') if old.get('blob', 'PENDING') != 'PENDING' else 'PENDING'
        data[k] = v
    tmp = pj + '.tmp_b_%d' % os.getpid()
    with open(tmp, 'w', encoding='utf-8') as f:
        json.dump(data, f, indent=1, ensure_ascii=False)
        f.flush()
        os.fsync(f.fileno())
    os.replace(tmp, pj)


# ---- the two sites -------------------------------------------------------------------------------------------
KERIO = dict(tdir='tiles', x0=2450, y0=2037, nx=7, ny=7, lat=0.6568, lon=35.5112)       # Kerio View, Iten
BIR = dict(tdir='tiles_bir', x0=2919, y0=1660, nx=5, ny=5, lat=32.06, lon=76.743)       # Billing take-off

# Kerio: the fixed frame of the record. 10 km wide by 12.5 km tall, take-off 3 km from the left, half way up.
KERIO_FRAME, KERIO_TO = (10.0, 12.5), (0.30, 0.50)
KERIO_WIND = 90.0                                           # from E
KERIO_SOLID = (2400 - 300, 3150 + 300)                      # wind measured between 2,400 and 3,150 m
KERIO_LANDING = (5600.0, -375.0)                            # about 5.6 km east; 53% of the height in the record

# Bir Billing: 20 by 25 km, take-off half way across and 60% down, wind from SSW. The flight on it is invented.
BIR_FRAME, BIR_TO = (20.0, 25.0), (0.50, 0.60)
BIR_WIND = 200.0
BIR_SOLID = (2300 - 300, 3200 + 300)                        # an invented flight: wind measured 2,300 to 3,200 m
BIR_LANDING = (-2300.0, -2300.0)                            # the landing field at Bir, below the take-off

# Stripes: the period is one sixteenth of the frame width on the phone and the posters, one twelfth on the small
# prints (170 px wide and less), half on and half off, so the family is one at every size.
BIG, SMALL = 16.0, 12.0


def main():
    debug = '--debug' in sys.argv
    kerio = Site('kerio', **KERIO)
    bir = Site('bir', **BIR)
    kc = classify(kerio, KERIO_WIND)
    bc = classify(bir, BIR_WIND)
    kd = [(0, 0), KERIO_LANDING]
    bd = [(0, 0), BIR_LANDING]
    K = dict(site=kerio, classes=kc, wind=KERIO_WIND, frame=KERIO_FRAME, to=KERIO_TO, discs=kd)
    B = dict(site=bir, classes=bc, wind=BIR_WIND, frame=BIR_FRAME, to=BIR_TO, discs=bd)
    jobs = [
        dict(K, key='print_kerio', size=(800, 1000), band=KERIO_SOLID, sdiv=BIG,
             shows='Idea B print, Kerio Valley, wind from E, poster size: real ground in three flat tones, solid within 300 m in height of the measured wind (2,400 to 3,150 m), coarse stripes where the tone comes from the model wind'),
        dict(K, key='print_kerio_phone', size=(720, 900), band=KERIO_SOLID, sdiv=BIG,
             shows='Idea B print, Kerio Valley, wind from E, for the debrief phone (360 x 450 shown)'),
        # shown 170 px wide: the narrowest patch is one fortieth of the frame, so it stays a print
        dict(K, key='print_kerio_plain', size=(340, 424), band=None, sdiv=SMALL, allst=True, min_patch=1 / 40.0,
             shows='Idea B print, Kerio Valley, the plain day: no wind measured, so every tone is striped from the model wind (from E)'),
        dict(K, key='print_kerio_west', wind=270.0, classes=classify(kerio, 270.0), size=(340, 424), band=None, sdiv=SMALL,
             allst=True, min_patch=1 / 40.0, discs=[(0, 0)],
             shows='Idea B print, Kerio Valley, a day not flown: the same frame all in stripes for a model wind from W, so the escarpment face prints dark'),
        dict(B, key='print_bir', size=(1040, 1300), band=BIR_SOLID, sdiv=BIG,
             shows='Idea B print, Bir Billing, wind from SSW (200 degrees), 20 by 25 km: the second site, complicated ground; solid within 300 m in height of an invented measured band, 2,300 to 3,200 m'),
    ]
    # the tour set: the same ground at Bir on four flying days, four winds (shown 128 px wide)
    for key, wind, name in (('print_bir_day1', 200.0, 'SSW'), ('print_bir_day2', 250.0, 'WSW'), ('print_bir_day3', 150.0, 'SSE'),
                            ('print_bir_day4', 290.0, 'WNW')):
        jobs.append(dict(B, key=key, wind=wind, classes=bc if wind == BIR_WIND else classify(bir, wind), size=(256, 320),
                         band=BIR_SOLID, sdiv=SMALL, min_patch=1 / 32.0,
                         shows=f'Idea B print, Bir Billing, wind from {name}, small (128 x 160 shown), for the tour set of one print per flying day'))
    entries = {}
    for j in jobs:
        key, size = j['key'], j['size']
        im, shares, to_share, hi, solid = render(j['site'], j['wind'], j['frame'], j['to'], size, j['band'], j['discs'], j['sdiv'],
                                                 j.get('allst', False), j['classes'], j.get('min_patch', 1 / 60.0))
        path = os.path.join(PHOTOS, key + '.png')
        tmp = path + '.tmp'
        im.save(tmp, format='PNG', optimize=True)
        os.replace(tmp, path)
        entries[key] = {'local': f'../photos/{key}.png', 'blob': 'PENDING', 'size': f'{size[0]}x{size[1]}', 'shows': j['shows']}
        print(key, size, 'lee %.0f%% plain %.0f%% facing %.0f%% | solid share of the toned ground %.0f%%' % (
            100 * shares['lee'], 100 * shares['plain'], 100 * shares['facing'], 100 * shares['solid_of_toned']))
        if debug:
            debug_sheet(key, im, j['site'], j['frame'], j['to'], size)
    register(entries)
    print('registered', ', '.join(entries))


if __name__ == '__main__':
    main()
