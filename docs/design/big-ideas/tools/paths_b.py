#!/usr/bin/env python3
"""Idea B: flight lines as SVG path data, in a 1000 x 1250 box laid over the fixed frame (north up).
Kerio end points are the frame shares of the record; the Bir lines are invented, along the main ridge.
usage: python3 tools/paths_b.py
"""


def segments(pts):
    """Catmull-Rom through the points, as cubic Bezier segments (c1, c2, end)."""
    out = []
    for i in range(len(pts) - 1):
        p0 = pts[max(i - 1, 0)]; p1 = pts[i]; p2 = pts[i + 1]; p3 = pts[min(i + 2, len(pts) - 1)]
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
        out.append((c1, c2, p2))
    return out


def path(pts, i0=0, i1=None):
    """The smooth line through pts, or only its stretch from point i0 to point i1 (the same curve, cut)."""
    segs = segments(pts)
    i1 = len(pts) - 1 if i1 is None else i1
    d = 'M%.1f,%.1f' % pts[i0]
    for c1, c2, p in segs[i0:i1]:
        d += ' C%.1f,%.1f %.1f,%.1f %.1f,%.1f' % (c1 + c2 + p)
    return d


# Kerio: 10 by 12.5 km, take-off at 30% W, 50% H; landing at 86% W, 53% H; north end at about 29% W, 6% H.
# Kilometres east and north of take-off -> box units.
def k(e, n): return (300 + e * 100, 625 - n * 100)


# Out along the back edge of the rim, a rounded turn by the lee-side patches at the north end, back along the
# face of the rim a few hundred metres further out, then one long glide east with a slight bow.
KERIO_PTS = [k(0, 0), k(0.04, 1.0), k(0.14, 2.0), k(0.30, 3.0), k(0.34, 4.0), k(0.12, 4.9),      # 0..5 out
             k(-0.08, 5.40), k(0.14, 5.72), k(0.52, 5.45),                                      # 6..8 the turn
             k(0.82, 4.8), k(1.00, 4.0), k(0.95, 3.0), k(0.76, 2.0), k(0.56, 1.0), k(0.46, 0.38),  # 9..14 back
             k(0.95, -0.02), k(2.5, -0.26), k(4.2, -0.36), k(5.6, -0.375)]                       # 15..18 the glide
KERIO_WHOLE = path(KERIO_PTS)
KERIO_NORTH = path(KERIO_PTS, 5, 9)                         # the stretch near lee-side ground, drawn hollow
KERIO_TO, KERIO_LAND = k(0, 0), k(5.6, -0.375)
KERIO_GLIDE = path([k(0, 0), k(1.6, -0.20), k(3.6, -0.36), k(5.6, -0.375)])    # the plain day: one slope down


# Bir Billing: 20 by 25 km, take-off at 50% W, 60% H. Kilometres east and north of take-off -> box units.
def b(e, n): return (500 + e * 50, 750 - n * 50)


# Invented: out south-east low along the faces, back north-west along the crest, then the glide home out in front.
leg1 = [b(0, 0), b(1.3, -1.1), b(3.0, -2.2), b(4.7, -3.2), b(6.2, -3.9), b(7.3, -3.9)]
leg2 = [b(7.4, -3.0), b(6.2, -2.2), b(4.9, -1.2), b(3.6, 0.0), b(2.2, 1.3), b(0.6, 2.4), b(-1.1, 3.5),
        b(-2.7, 4.9), b(-4.2, 6.2), b(-5.6, 7.5), b(-6.5, 8.6)]
turn2 = [b(-7.3, 9.0), b(-7.8, 8.2), b(-7.3, 7.0)]
leg3 = [b(-6.3, 4.9), b(-5.2, 2.7), b(-4.1, 0.6), b(-3.1, -1.1), b(-2.3, -2.3)]
BIR_PTS = leg1 + leg2 + turn2 + leg3
BIR_WHOLE = path(BIR_PTS)
BIR_PASS = path(BIR_PTS, 15, 20)                            # the turn at the north-west end, drawn hollow
BIR_TO, BIR_LAND = b(0, 0), b(-2.3, -2.3)

# The tour set: one short invented line per flying day, all from the same take-off to the same landing field.
TOUR = {
    1: BIR_WHOLE,
    2: path([b(0, 0), b(-1.2, 1.6), b(-2.9, 3.4), b(-4.6, 5.0), b(-5.6, 5.4), b(-5.4, 4.0), b(-4.2, 1.6), b(-3.1, -0.6), b(-2.3, -2.3)]),
    3: path([b(0, 0), b(1.4, -1.2), b(3.2, -2.3), b(5.0, -3.3), b(5.9, -4.3), b(4.6, -4.4), b(2.4, -3.4), b(0.0, -2.6), b(-2.3, -2.3)]),
    4: path([b(0, 0), b(1.2, -1.0), b(2.4, -1.4), b(2.6, -2.4), b(1.2, -2.7), b(-0.6, -2.4), b(-2.3, -2.3)]),
}

if __name__ == '__main__':
    for name in ('KERIO_WHOLE', 'KERIO_NORTH', 'KERIO_GLIDE', 'BIR_WHOLE', 'BIR_PASS'):
        print(name, globals()[name])
