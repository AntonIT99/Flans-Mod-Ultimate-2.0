"""Submarine Type VII C as built in 1941: the small tower with one platform, 8.8 cm deck gun and one 2 cm C/30.

Metres: x forward from the middle of the boat, y up from the waterline, z to starboard. Published: 67.10 m long, 6.20 m wide, draught 4.74 m.
The hull is lofted from a table of stations, each with its half breadth at the heights ROWS.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))
import vehicle_kit as kit  # noqa: E402

kit.PIXELS = 2  # docs/vehicle-norms.md, ships of 45-80 m
LR = kit.SIDES


class Boat(kit.Model):
    def rod(self, a, b, w, material, note=None, up=(0, 1, 0), h=None, **extra):
        """Long thin rods lie lengthwise in the texture. Laid along their depth, a wire of 30 m would take a fifth of it."""
        p = super().rod(a, b, w, material, note, up, h, **extra)
        p.P = p.P[[0, 4, 7, 3, 1, 5, 6, 2]]
        if np.dot(np.cross(p.P[1] - p.P[0], p.P[3] - p.P[0]), p.P[4] - p.P[0]) < 0:
            p.P = p.P[[4, 5, 6, 7, 0, 1, 2, 3]]
        p.w, p.h, p.d = p.d, p.h, p.w
        return p


boat = Boat(16., 0.)
SEAT_GUNS = ("deckGunMount", "deckGun", "flakMount", "flakGun")
boat.sections.update({k: [] for k in SEAT_GUNS})
DECK_GUN, FLAK = (8.15, 2.33, 0.), (-.55, 4.33, 0.)  # trunnions, on the axis of the pedestal

ROWS = (-4.20, -3.5, -2.5, -1.5, -.75, 0., .45)  # and the deck
# x: bottom without the keel, deck, half breadth at ROWS and at the deck
HULL = {
    -33.25: (-.25, .70, 0, 0, 0, 0, 0, .05, .04, .03), -31.6: (-.65, .90, 0, 0, 0, 0, .10, .66, .58, .42), -29.6: (-1.50, 1.05, 0, 0, 0, 0, .85, 1.00, .90, .74),
    -27.0: (-1.95, 1.18, 0, 0, 0, .55, 1.28, 1.22, 1.10, .96), -24.0: (-2.65, 1.28, 0, 0, .30, 1.41, 1.54, 1.39, 1.27, 1.06), -20.0: (-3.27, 1.35, 0, 0, 1.44, 1.81, 1.79, 1.57, 1.43, 1.17),
    -16.0: (-3.80, 1.38, 0, .55, 1.72, 1.98, 1.90, 1.63, 1.48, 1.25), -12.0: (-4.10, 1.38, 0, .98, 1.94, 2.12, 2.33, 2.05, 1.56, 1.29), -8.0: (-4.20, 1.38, .30, 1.35, 2.11, 2.54, 2.77, 2.56, 1.92, 1.34),
    -4.0: (-4.20, 1.38, .62, 1.62, 2.26, 2.80, 3.06, 2.84, 2.16, 1.46), 3.0: (-4.20, 1.38, .66, 1.66, 2.29, 2.86, 3.10, 2.88, 2.20, 1.72), 7.0: (-4.20, 1.38, .60, 1.63, 2.25, 2.72, 2.95, 2.70, 2.08, 1.80),
    11.0: (-4.18, 1.38, .40, 1.48, 2.14, 2.34, 2.48, 2.28, 1.70, 1.53), 14.0: (-4.10, 1.43, 0, 1.26, 2.02, 2.13, 1.96, 1.58, 1.40, 1.22), 17.0: (-3.95, 1.45, 0, .92, 1.76, 1.94, 1.66, 1.38, 1.24, 1.05),
    20.0: (-3.75, 1.49, 0, .60, 1.51, 1.76, 1.55, 1.31, 1.16, .97), 24.0: (-3.50, 1.54, 0, 0, 1.17, 1.42, 1.38, 1.18, 1.04, .87), 27.0: (-3.20, 1.62, 0, 0, .84, 1.14, 1.16, 1.00, .88, .80),
    29.4: (-2.80, 1.74, 0, 0, .40, .72, .80, .72, .68, .68), 31.2: (-1.95, 1.83, 0, 0, 0, .22, .36, .36, .38, .46), 32.6: (-.40, 1.88, 0, 0, 0, 0, 0, .12, .16, .24), 33.85: (1.15, 1.90, 0, 0, 0, 0, 0, 0, 0, .05)}
XS = sorted(HULL)
SHOULDER = {-12.0: 1.42, -8.0: 1.42, -4.0: 1.53, 3.0: 1.77, 7.0: 1.77, 11.0: 1.56}  # half breadth at y = .62, where the saddle tanks end at the wall of the casing


def deck(x):
    return float(np.interp(x, XS, [HULL[k][1] for k in XS]))


def half(x):
    """Half breadth of the deck."""
    return float(np.interp(x, XS, [HULL[k][-1] for k in XS]))


def hexa(points, material, note=None, **extra):
    return boat.add(boat.corners(points, material), note, **extra)


def slab(x0, x1, low, high, material, note=None, hidden=True, **extra):
    """Symmetrical piece between two stations. low, high: (y, half breadth) at x0 and at x1. hidden: top and bottom are covered and get no room in the texture."""
    (a, wa), (b, wb), (c, wc), (d, wd) = *low, *high
    q = [(x, y, s * w) for s in LR for x, y, w in ((x0, a, wa), (x1, b, wb), (x1, d, wd), (x0, c, wc))]
    p = hexa(q, material, note, **extra)
    if hidden:
        p.d = 1
    return p


def loft(outline, y0, y1, material, note=None, top=None, **extra):
    """Solid of (x, half breadth) pairs. top: another outline with as many points at y1, for walls that lean."""
    top = top or outline
    for (x0, w0), (x1, w1), (u0, v0), (u1, v1) in zip(outline, outline[1:], top, top[1:]):
        hexa([(x, y, s * w) for s in LR for x, y, w in ((x0, y0, w0), (x1, y0, w1), (u1, y1, v1), (u0, y1, v0))], material, note, **extra)


def wall(outline, y0, y1, material, note=None, t=.06, flare=0., **extra):
    """Upright plates along (x, half breadth) pairs on both sides. flare: how far the top leans outwards."""
    for (x0, w0), (x1, w1) in zip(outline, outline[1:]):
        n = np.array((-(w1 - w0), x1 - x0)) / np.hypot(x1 - x0, w1 - w0)
        for s in LR:
            q = [(x - k * n[0] * t + up * flare * n[0], y, s * (w - k * n[1] * t + up * flare * n[1]))
                 for k in (0, 1) for x, w, y, up in ((x0, w0, y0, 0), (x1, w1, y0, 0), (x1, w1, y1, 1), (x0, w0, y1, 1))]
            hexa(q, material, note, **extra)


def rails(points, height, bars, note, w=.045):
    """Posts at the points (x, y, z) and bars between them, mirrored."""
    for s in LR:
        P = [np.array((x, y, s * z)) for x, y, z in points]
        for p in P:
            boat.rod(p, p + (0, height, 0), w, "rail", note)
        for a, b in zip(P, P[1:]):
            for k in bars:
                boat.rod(a + (0, height * k, 0), b + (0, height * k, 0), w, "rail", note)


# ------------------------------------------------------------------ hull
def hull():
    rows = {}
    for x in XS:
        bottom, top, *w = HULL[x]
        shoulder = SHOULDER.get(x, w[6] + (w[7] - w[6]) * (.62 - .45) / (top - .45))
        points = [(min(max(y, bottom), top), v) for y, v in zip((*ROWS, .62, top), (*w[:7], shoulder, w[7]))]
        rows[x] = points
    for x0, x1 in zip(XS, XS[1:]):
        a, b = rows[x0], rows[x1]
        for k in range(len(a) - 1):
            if max(a[k + 1][0] - a[k][0], b[k + 1][0] - b[k][0]) > .02:
                slab(x0, x1, (a[k], b[k]), (a[k + 1], b[k + 1]), "hull" if k < 7 else "casing", "Hull, from the keel to the casing")
        t = .05
        q = [(x, y, s * w) for s in LR for x, y, w in ((x0, *a[-1]), (x1, *b[-1]), (x1, b[-1][0] + t, b[-1][1]), (x0, a[-1][0] + t, a[-1][1]))]
        hexa(q, "planks", "Wooden deck")
    boat.side([(-16.6, -4.74), (-6.0, -4.74), (-6.0, -4.0), (-17.6, -3.55)], -.50, .50, "hull", "Ballast keel")
    boat.side([(-6.0, -4.74), (4.0, -4.74), (4.0, -4.0), (-6.0, -4.0)], -.50, .50, "hull")
    boat.side([(4.0, -4.74), (14.0, -4.74), (16.5, -4.05), (4.0, -4.0)], -.50, .50, "hull")
    boat.side([(14.0, -4.74), (20.5, -4.05), (20.5, -3.70), (14.0, -4.0)], -.22, .22, "hull")


def stern():
    boat.side([(-29.0, -2.2), (-23.5, -3.0), (-23.5, -2.4), (-29.0, -1.4)], -.09, .09, "hull", "Skeg")
    for s in LR:
        boat.side([(-31.0, -3.10), (-29.55, -3.20), (-29.50, -1.20), (-30.95, -1.25)], s * .63 - .05, s * .63 + .05, "hull", "Rudders")
        boat.cyl((-30.2, -1.25, s * .63), (-30.2, -.60, s * .63), .07, .07, 6, "hull")
        boat.rod((-21.5, -2.15, s * 1.00), (-27.2, -2.30, s * 1.26), .15, "hull", "Propeller shafts")
        boat.rod((-26.9, -1.20, s * .85), (-26.9, -2.30, s * 1.26), .10, "hull", h=.28)
        boat.cyl((-27.95, -2.30, s * 1.26), (-27.2, -2.30, s * 1.26), .07, .15, 8, "bronze", "Propellers")
        for a in np.radians((90, 210, 330)):
            tip = np.array((0, np.sin(a), np.cos(a)))
            side = np.cross(tip, (1, 0, 0)) + (.55, 0, 0)
            boat.rod(np.array((-27.55, -2.30, s * 1.26)) + tip * .10, np.array((-27.55, -2.30, s * 1.26)) + tip * .66, .42, "bronze", up=np.cross(tip, side), h=.05)
        boat.plan([(-29.30, s * .20), (-28.20, s * .20), (-28.25, s * 2.20), (-29.10, s * 2.20)], -2.36, -2.24, "hull", "Aft hydroplanes")
        boat.rod((-25.3, -2.0, s * 1.05), (-28.15, -2.30, s * 2.26), .09, "hull", "Guards of the hydroplanes")
        boat.rod((-28.15, -2.30, s * 2.26), (-29.15, -2.30, s * 2.22), .09, "hull")


def bow():
    for s in LR:
        boat.plan([(23.75, s * 1.05), (25.55, s * .95), (25.25, s * 2.22), (24.05, s * 2.22)], -2.76, -2.62, "hull", "Forward hydroplanes")
        boat.rod((27.9, -2.45, s * .72), (25.3, -2.69, s * 2.28), .09, "hull")
        boat.rod((25.3, -2.69, s * 2.28), (24.0, -2.69, s * 2.28), .09, "hull")
        for y, w, x in ((-.93, .80, 28.8), (-1.80, .62, 28.9)):
            boat.plan([(x, s * (w + .10)), (x + 1.9, s * (w - .24)), (x + 1.9, s * (w - .32)), (x, s * (w + .02))], y - .29, y + .29, "hull", "Doors of the torpedo tubes", door=1)
        boat.rod((33.3, 1.95, s * .10), (32.9, 2.45, 0), .05, "rail", "Mounting of the net wire at the bow")
    boat.box(28.2, 29.5, .55, .68, .74, .84, "gun", "Anchor in its recess on the starboard side")
    for k in (-.28, .28):
        boat.box(28.15, 28.40, .61 + k - .12, .61 + k + .12, .74, .84, "gun")
    boat.cyl((26.6, deck(26.6) + .05, 0), (26.6, deck(26.6) + .42, 0), .16, .16, 8, "gun", "Capstan")
    for x, z in ((30.6, .30), (28.2, .50), (21.5, .72), (13.0, 1.00), (-11.5, 1.05), (-20.5, .95), (-29.2, .50)):
        for s in LR:
            for k in (-.16, .16):
                boat.cyl((x + k, deck(x) + .04, s * z), (x + k, deck(x) + .27, s * z), .06, .06, 6, "gun", "Bollards")
    boat.box(17.2, 17.55, deck(17.4) + .05, deck(17.4) + .32, -.15, .15, "gun", "Underwater listening gear")


def deck_fittings():
    for x, r in ((20.2, .36), (6.05, .34), (-7.9, .36), (-16.6, .34)):
        y = deck(x) + .05
        boat.cyl((x, y, 0), (x, y + .10, 0), r, r, 8, "gun", "Hatches in the deck")
        boat.cyl((x, y + .10, 0), (x, y + .17, 0), r * .9, r * .5, 8, "gun")
    for x0, x1 in ((21.5, 24.5), (-13.2, -10.2)):
        for z in (-.34, .34):
            boat.box(x0, x1, deck(x0) + .045, deck(x0) + .075, z - .03, z + .03, "gun", "Edges of the torpedo hatches")
    for s in LR:
        for i, x in enumerate((-4.2, 7.0, 15.8)):
            boat.box(x, x + 1.6, deck(x) + .05, deck(x) + .10, s * half(x) * .62 - .22, s * half(x) * .62 + .22, "planks", "Lids of the lockers in the deck")


# ------------------------------------------------------------------ tower
BRIDGE = [(1.45, .84), (2.05, 1.04), (2.85, 1.08), (3.55, .93), (4.10, .62), (4.40, .22)]
PLATFORM = [(-2.15, .34), (-1.75, .78), (-1.05, 1.08), (-.10, 1.18), (.80, 1.12), (1.50, .88)]
FAIRING = [(-1.95, .06), (-1.30, .42), (-.50, .68), (.45, .86), (1.50, .92)]


def tower():
    d, floor, top = 1.43, 3.42, 4.80
    loft(BRIDGE, d, floor, "tower", "Lower part of the tower")
    loft(FAIRING, d, 3.24, "tower", "Fairing below the platform")
    hexa([(4.38, d, -.22), (4.50, d, -.10), (4.50, top, -.10), (4.38, top, -.22), (4.38, d, .22), (4.50, d, .10), (4.50, top, .10), (4.38, top, .22)], "tower", "Front of the tower")
    first = len(boat.sections["bodyModel"])
    wall(BRIDGE, floor, top - .10, "tower", "Bulwark of the bridge")
    for p in boat.sections["bodyModel"][first:]:  # the emblems need finer pixels
        p.w, p.h = p.w * 2, p.h * 2
    wall(BRIDGE, top - .10, top, "tower", "Spray deflector at the edge", flare=.16)
    wall([(x, w + .03) for x, w in BRIDGE], 3.10, 3.18, "tower", "Lower spray deflector", flare=.13)
    hexa([(4.44, top - .10, -.20), (4.50, top - .10, .0), (4.72, top, .0), (4.62, top, -.26), (4.38, top - .10, -.20), (4.42, top - .10, .0), (4.60, top, .0), (4.50, top, -.26)], "tower")
    hexa([(4.44, top - .10, .20), (4.50, top - .10, .0), (4.72, top, .0), (4.62, top, .26), (4.38, top - .10, .20), (4.42, top - .10, .0), (4.60, top, .0), (4.50, top, .26)], "tower")
    loft([(x, max(w - .05, .05)) for x, w in BRIDGE], floor, floor + .03, "planks", "Floor of the bridge")
    loft(PLATFORM, 3.24, 3.34, "tower", "Platform of the 2 cm gun")
    loft([(x, w - .05) for x, w in PLATFORM], 3.34, 3.37, "planks")
    loft([(4.30, .40), (4.90, .36), (5.30, .20)], d, 2.02, "tower", "Housing of the magnetic compass", top=[(4.30, .34), (4.85, .28), (5.15, .14)])
    # inside of the bridge
    for x, top_y, r, note in ((2.02, 5.35, .10, "Attack periscope"), (3.05, 5.15, .11, "Sky periscope")):
        boat.cyl((x, floor, 0), (x, 4.62, 0), .20, .18, 8, "tower", "Periscope supports")
        boat.cyl((x, 4.62, 0), (x, top_y, 0), r, r * .7, 8, "gun", note)
        boat.box(x - .07, x + .13, top_y, top_y + .15, -.07, .07, "gun")
    boat.cyl((2.53, floor + .03, 0), (2.53, floor + .17, 0), .31, .31, 8, "gun", "Tower hatch")
    boat.cyl((3.62, floor, 0), (3.62, 4.72, 0), .09, .07, 6, "gun", "Torpedo aiming column with its binoculars")
    for z in (-.06, .06):
        boat.rod((3.47, 4.80, z), (3.84, 4.80, z), .09, "gun")
    for s in LR:
        boat.box(1.75, 2.45, floor + .42, floor + .48, s * .78, s * .98, "planks", "Folding seats")
        boat.cyl((3.35, 2.55, s * .99), (3.35, 2.55, s * 1.07), .14, .14, 8, "lamp", "Navigation lights")
        for k in range(6):
            y = 1.72 + .27 * k
            boat.rod((1.20, y, s * .95), (1.56, y, s * .95), .035, "rail", "Steps to the platform")
        rx, ry, rz = 1.95, 4.22, 1.11
        for a, b in zip(range(-50, 231, 56), range(6, 287, 56)):
            p, q = ((rx + .21 * np.cos(np.radians(t)), ry + .25 * np.sin(np.radians(t)), s * rz) for t in (a, b))
            boat.rod(p, q, .08, "buoy", "Lifebuoys")
    for s in LR:
        boat.box(1.52, 2.00, floor + .03, floor + .33, s * .62 - .12, s * .62 + .12, "gun", "Ready ammunition of the 2 cm gun")
        boat.rod((2.30, 2.45, s * 1.11), (3.20, 2.45, s * 1.05), .035, "rail", "Grab rails on the tower")
        boat.rod((-1.10, 2.35, s * .56), (.90, 2.35, s * .95), .035, "rail")
        boat.rod((-1.10, 2.85, s * .56), (.90, 2.85, s * .95), .035, "rail")
    boat.box(4.00, 4.22, floor + .45, floor + .95, -.16, .16, "gun", "Steering repeater and voice pipes")
    boat.cyl((3.85, floor, .42), (3.85, floor + .75, .42), .05, .05, 6, "gun")
    boat.cyl((3.85, floor + .75, .42), (3.85, floor + .85, .42), .05, .11, 6, "gun")
    boat.cyl((-1.70, d, 0), (-1.70, 3.24, 0), .09, .09, 6, "tower", "Supports of the platform")
    for s in LR:
        boat.rod((-1.20, 2.5, s * .45), (-1.35, 3.24, s * .85), .07, "tower")
        boat.rod((.10, 2.5, s * .78), (.10, 3.24, s * 1.08), .07, "tower")
    points = [(-2.12, 3.34, .32), (-1.72, 3.34, .76), (-1.05, 3.34, 1.05), (-.10, 3.34, 1.15), (.80, 3.34, 1.09)]
    rails(points, 1.0, (.5, 1.), "Railing of the platform")
    for s in LR:
        boat.rod((.80, 4.34, s * 1.09), (1.48, 4.34, s * .90), .045, "rail")
    for k in (.5, 1.):
        boat.rod((-2.12, 3.34 + k, -.32), (-2.12, 3.34 + k, .32), .045, "rail")
    boat.rod((-2.14, 3.34, 0), (-2.62, 6.1, 0), .05, "rail", "Flagstaff")


def wires():
    for s in LR:
        boat.rod((1.60, 4.72, s * .84), (-27.6, 1.75, s * .12), .035, "wire", "Net wires, which are also the aerial")
        for k in (.07, .11, .15):
            a = np.array((1.60, 4.72, s * .84))
            c = a + (np.array((-27.6, 1.75, s * .12)) - a) * k
            boat.box(*(c[0] - .09, c[0] + .09, c[1] - .05, c[1] + .05, c[2] - .05, c[2] + .05), "insulator")
    boat.rod((4.45, 4.62, 0), (32.9, 2.45, 0), .035, "wire")
    for k in (.05, .08, .11):
        boat.box(4.45 + 28.45 * k - .09, 4.45 + 28.45 * k + .09, 4.62 - 2.17 * k - .05, 4.62 - 2.17 * k + .05, -.05, .05, "insulator")
    for s in LR:
        boat.rod((-27.6, 1.15, s * .55), (-27.6, 1.75, s * .10), .05, "rail", "Post of the net wires at the stern")
    for s in LR:
        boat.rod((-2.4, 1.43, s * 1.40), (-2.4, 2.3, s * 1.40), .045, "rail", "Railings on the deck beside tower and gun")
    gun = [(x, 1.43, half(x) - .06) for x in (5.2, 6.7, 8.2, 9.7)]
    rails(gun, .88, (.5, 1.), "Railings on the deck beside tower and gun")
    rails([(x, 1.43, half(x) - .06) for x in (-5.6, -4.0, -2.4, -.8, .8)], .88, (.5, 1.), "Railings on the deck beside tower and gun")


# ------------------------------------------------------------------ weapons, each looks forward and turns about its pedestal
def deck_gun():
    """8.8 cm SK C/35, a naval gun of 3.985 m, not related to the Flak 36."""
    x, y, _ = DECK_GUN
    boat.cyl((x, 1.43, 0), (x, 1.50, 0), .46, .46, 8, "gun", "Base of the 8.8 cm SK C/35")
    boat.cyl((x, 1.50, 0), (x, 1.74, 0), .36, .25, 8, "gun")
    for k in (-1.7, 1.9):
        boat.cyl((x + k, 1.43, .95), (x + k, 1.55, .95), .22, .20, 8, "gun", "Lids of the ready ammunition on the deck")
    boat.section("deckGunMount")
    boat.cyl((x, 1.74, 0), (x, 1.98, 0), .27, .33, 8, "gun", "Carriage of the 8.8 cm gun")
    for s in LR:
        boat.side([(x - .30, 1.95), (x + .30, 1.95), (x + .14, 2.46), (x - .14, 2.46)], s * .20 - .04, s * .20 + .04, "gun")
        boat.rod((x - .05, 2.20, s * .24), (x - .05, 2.20, s * .62), .06, "gun")
        boat.cyl((x - .05, 2.20, s * .62), (x - .05, 2.20, s * .66), .15, .15, 8, "gun", "Handwheels")
        boat.rod((x - .22, 1.95, s * .30), (x - .62, 1.85, s * .58), .05, "gun", "Shoulder rests and platforms of the gunners")
        boat.rod((x - .62, 1.80, s * .58), (x - .62, 2.52, s * .58), .05, "gun")
        boat.rod((x - .62, 2.52, s * .42), (x - .62, 2.52, s * .80), .07, "leather", h=.16)
        boat.rod((x + .02, 2.40, s * .24), (x + .02, 2.70, s * .42), .05, "gun", "Sights")
        boat.rod((x - .22, 2.70, s * .42), (x + .22, 2.70, s * .42), .09, "gun")
    boat.section("deckGun")
    boat.box(x - 1.20, x - .72, y - .17, y + .17, -.16, .16, "gun", "Breech")
    boat.box(x - .72, x + .52, y - .13, y + .13, -.13, .13, "gun", "Cradle")
    boat.cyl((x - .60, y + .21, 0), (x + .62, y + .21, 0), .07, .07, 6, "gun", "Recoil gear")
    boat.cyl((x, y, -.25), (x, y, .25), .07, .07, 6, "gun")
    boat.cyl((x + .52, y, 0), (x + 1.30, y, 0), .115, .100, 10, "gun", "Barrel")
    boat.cyl((x + 1.30, y, 0), (x + 2.68, y, 0), .085, .066, 10, "gun")
    boat.cyl((x + 2.68, y, 0), (x + 2.78, y, 0), .082, .082, 10, "gun", muzzle=1)
    boat.cyl((x - .55, y - .21, 0), (x + .45, y - .21, 0), .06, .06, 6, "gun", "Recoil gear")
    boat.box(x + .40, x + .52, y - .28, y + .28, -.10, .10, "gun")
    boat.rod((x - .95, y, .16), (x - .95, y, .34), .05, "gun", "Breech lever")


def flak():
    """2 cm C/30 on its pedestal: 2.30 m long, barrel of 1.30 m, drum-shaped sight, magazine of 20 rounds on the left."""
    x, y, _ = FLAK
    boat.section("bodyModel")
    boat.cyl((x, 3.37, 0), (x, 3.43, 0), .28, .28, 8, "gun", "Pedestal of the 2 cm C/30")
    boat.cyl((x, 3.43, 0), (x, 4.02, 0), .19, .09, 8, "gun")
    boat.section("flakMount")
    boat.cyl((x, 4.02, 0), (x, 4.14, 0), .09, .09, 6, "gun", "Fork of the 2 cm C/30")
    for s in LR:
        boat.rod((x, 4.12, s * .07), (x, 4.36, s * .09), .04, "gun", h=.10)
    boat.section("flakGun")
    boat.box(x - .55, x + .28, y - .055, y + .055, -.05, .05, "gun", "Gun 2 cm C/30")
    boat.box(x - .30, x + .22, y - .12, y - .055, -.055, .055, "gun")
    boat.cyl((x + .28, y, 0), (x + .62, y, 0), .048, .042, 8, "gun")
    boat.cyl((x + .62, y, 0), (x + 1.50, y, 0), .026, .021, 6, "gun", "Barrel")
    boat.cyl((x + 1.50, y, 0), (x + 1.66, y, 0), .026, .034, 6, "gun", muzzle=1)
    boat.side([(x - .12, y - .03), (x + .10, y - .03), (x + .14, y + .03), (x - .08, y + .03)], -.33, -.05, "gun", "Magazine")
    boat.rod((x - .55, y - .03, 0), (x - .86, y - .05, 0), .05, "gun", "Shoulder rest")
    for s in LR:
        boat.rod((x - .86, y - .05, 0), (x - .88, y - .12, s * .20), .05, "leather")
        boat.rod((x - .88, y - .12, s * .20), (x - 1.02, y - .14, s * .22), .05, "leather")
    boat.rod((x - .10, y + .05, .0), (x - .10, y + .20, .0), .03, "gun", "Ring sight")
    boat.rod((x - .10, y + .20, -.08), (x - .10, y + .20, .08), .03, "gun")
    boat.section("bodyModel")


for build in (hull, stern, bow, deck_fittings, tower, wires, deck_gun, flak):
    build()

if __name__ == "__main__":
    boat.report()
