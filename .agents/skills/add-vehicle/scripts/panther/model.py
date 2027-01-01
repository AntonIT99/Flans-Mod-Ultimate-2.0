"""Pz.Kpfw. Panther Ausf. D, A, G and F in metres: x forward from the turret axis, y above the ground, z to the right.

The four tanks share running gear, engine deck and gun, so one function builds them all: build("d"), "a", "g" or "f". Shape and fittings were
measured on reference meshes and checked against published dimensions. Parts of one production state carry `only` with its name, and the paint of
the other state leaves them transparent. The skirts are a vehicle attachment with a class of its own.
Run this file to print the box count, size and links of all four.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, Part

LR = (-1, 1)
PITCH = 2.4  # length of a track link in units, 150 mm
EARLY, LATE = "early", "late"
PLATES = "plates"
TX, TY = .90, 2.268  # trunnions
TZ, TH = 1.31, .030  # middle of the track, half of the height of a link
AX = [2.068 - .56 * i for i in range(8)]
WY, WR = .476, .413
SP, ID = (2.816, .80), (-2.492, .731)


def unit(v):
    return np.array(v, float) / np.linalg.norm(v)


def build(kind):
    """The model of one Ausführung and all that the paint and the class need to know of it."""
    old, new = kind in "da", kind in "gf"  # hull with the folded sides of the Ausf. D and A, or with the straight ones of the G and F
    tank = Model(units=16., ground=-10.)
    add, P8, box, side, plan, rod, cyl = tank.add, tank.corners, tank.box, tank.side, tank.plan, tank.rod, tank.cyl

    def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def sside(s, outline, z0, z1, material="paint", note=None, **extra):
        return side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def slab(quad, out, t0, t1, material, note=None, **extra):
        """A plate on a surface: its four corners, moved along the normal by t0 and t1."""
        q = [np.array(p, float) for p in quad]
        return add(P8([p + np.array(out) * t0 for p in q] + [p + np.array(out) * t1 for p in q], material), note, **extra)

    def spare(c, along, out, n=2, wide=.66, step=.15, **extra):
        """n spare links with the middle c: along is the direction of the row, out points away from the armour."""
        c, along, out = np.array(c, float), unit(along), unit(out)
        across = np.cross(along, out)
        m = c + out * .035
        rod(m - along * n * step / 2, m + along * n * step / 2, wide, "spare", "Spare links", up=out, h=.05, row=(m, along, across, n * step), **extra)
        for t in (-.14, .14):
            q = m + across * t
            rod(q - along * (n * step / 2 - .03), q + along * (n * step / 2 - .03), .04, "sparehorn", up=out, h=.17, **extra)

    # ------------------------------------------------------------------ hull
    HW = .90  # half width of the lower hull
    RY = 1.87  # roof
    glacis = lambda y: 2.04 + (RY - y) / .712  # x of the front plate at a height
    front = lambda x: RY - (x - 2.04) * .712
    N = unit((.712, 1, 0))  # its normal
    rear = lambda y: -3.185 + (RY - y) * .543  # x of the rear plate
    M = unit((-1, -.543, 0))
    if old:
        wide = lambda y: 1.64 - (y - 1.43) * .841  # half width of the slanting side at a height
        up, out = (lambda s: unit((0, .77, -.64 * s))), (lambda s: unit((0, .64, .77 * s)))
    else:
        wide = lambda y: 1.535 - (y - 1.43) * .534
        up, out = (lambda s: unit((0, .88, -.47 * s))), (lambda s: unit((0, .47, .88 * s)))
    on = lambda x, y, s, o=0.: np.array((x, y, s * wide(y))) + out(s) * o  # a point on the slanting side, o in front of it
    side([(rear(.47), .47), (2.56, .47), (2.56, 1.45), (rear(1.45), 1.45)], -HW, HW, "lower", note="Lower hull")
    side([(2.56, .47), (3.285, .97), (3.285, .99), (2.56, 1.50)], -.885, .885, note="Nose")
    W0 = 1.43
    for x0, x1, top in ((rear, -1.20, 1.265), (-1.20, glacis, 1.265)):
        a, b = (x0 if callable(x0) else lambda y: -1.20), (x1 if callable(x1) else lambda y: -1.20)
        q = [(a(W0), W0, wide(W0)), (b(W0), W0, wide(W0)), (b(RY), RY, wide(RY)), (a(RY), RY, wide(RY))]
        add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Superstructure" if callable(x1) else "Engine compartment")
    # the floor of the sponsons falls towards the rear; the straight sides of the later hull run down to it
    if old:
        side([(rear(1.19), 1.19), (-.94, 1.29), (-.94, W0), (rear(W0), W0)], -1.64, 1.64, note="Sponsons")
    else:
        q = [(rear(1.19), 1.19, wide(1.19)), (2.60, 1.42, wide(1.42)), (2.60, W0, wide(W0)), (rear(W0), W0, wide(W0))]
        add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Sponsons")
    for s in LR:
        # side plates of the lower hull stand out in front and behind, with holes for the shackles
        sside(s, [(2.56, .47), (2.92, .47), (3.30, .86), (2.56, 1.20)], .875, .925, "paint", "Side plates")
        sside(s, [(2.56, 1.20), (3.30, .86), (3.30, 1.17), (2.66, 1.47)], .875, .925)
        sside(s, [(rear(.60), .50), (-2.40, .50), (-2.60, 1.20), (-2.90, 1.17)], .875, .925)
        rod((-2.83, 1.05, s * .86), (-2.83, .78, s * .86), .15, "cast", "Shackles", up=(1, 0, 0), h=.05)
        if new:
            rod((3.26, 1.10, s * .865), (3.34, .93, s * .865), .16, "cast", up=(1, 0, 0), h=.05)
    # front track guards
    edge = [(2.62, 1.43 if old else 1.495), (2.98, 1.395 if old else 1.445), (3.27, 1.20 if old else 1.23), (3.49, .83) if old else (3.37, .92)]
    for s in LR:
        for (xa, ya), (xb, yb) in zip(edge, edge[1:]):
            sside(s, [(xa, ya - .018), (xb, yb - .018), (xb + .004, yb + .006), (xa, ya + .006)], .925, 1.645, "guard", "Track guards")
        (xa, ya), (xb, yb) = edge[0], edge[1]
        sside(s, [(xa, ya - .11), (xb, yb - .13), (xb, yb - .01), (xa, ya - .01)], 1.632, 1.645, "guard")
        if new:
            sbox(s, -2.95, 2.62, 1.475, 1.495, wide(1.49) - .02, 1.655, "guard", "Strip that carries the skirts")
    # ------------------------------------------------------------------ front plate
    at = lambda x, z, o=0.: np.array((x, front(x), z)) + N * o
    plate = lambda x0, x1, z0, z1, t, mat, note=None, **e: slab([at(x0, z0), at(x1, z0), at(x1, z1), at(x0, z1)], N, -.02, t, mat, note, **e)
    if old:
        plate(2.235, 2.51, -.70, -.28, .045, "cast", "Driver's visor")
        plate(2.27, 2.475, -.665, -.315, .06, "visor")
    mg = np.array((2.50, 1.60, .49))
    if kind == "d":
        plate(2.37, 2.62, .42, .56, .04, "cast", "Flap of the bow MG")
        mg = np.array((2.47, 1.62, .49))
    else:
        c = at(2.44, .50 if kind == "a" else .52)
        cyl(c - N * .03, c + N * .08, .275, .245, 10, "cast", "Ball mount of the bow MG")
        cyl(c + N * .08, c + N * .16, .245, .15, 10, "cast")
        mg = c + N * .11
    lamps = ((-1.20, None), (1.20, EARLY)) if kind == "d" else ((-1.21, None),)
    for z, state in lamps:
        b = at(2.50, z) if old else np.array((2.70, 1.49, z - .04))
        k = b + (0, .17, 0) if old else b + (0, .17, 0)
        rod(b - (0, .03, 0), b + (0, .12, 0), .045, "paint", "Headlights", only=state)
        cyl(k + (-.06, 0, 0), k + (.02, 0, 0), .05, .085, 8, "lamp", only=state)
        cyl(k + (.02, 0, 0), k + (.10, 0, 0), .085, .085, 8, "lamp", only=state, lens=1)
    # ------------------------------------------------------------------ roof above driver and radio operator
    y = RY
    for s in LR:
        if old:
            q = [(1.14, .33), (1.14, .80), (1.38, .925), (1.70, .80), (1.66, .36), (1.44, .215)]
        else:
            q = [(1.215, .215), (1.215, .86), (1.38, .875), (1.63, .84), (1.64, .25), (1.50, .205)]
        h = lambda a, b, c, d: add(P8([(q[i][0], yy, s * q[i][1]) for yy in (y - .01, y + .03) for i in (a, b, c, d)], "hatch"), "Hatches of driver and radio operator")
        h(0, 1, 2, 5)
        h(5, 2, 3, 4)
        rod((1.42, y + .05, s * .40), (1.42, y + .05, s * .62), .025, "steel", h=.03)
    scopes = ((1.93, -.50, 0), (1.93, .50, 0), (1.85, -.84, 38), (1.85, .84, -38)) if kind == "d" else ((1.93, -.50, 0), (1.85, -.84, 38), (1.85, .84, -38)) if kind == "a" else ((1.85, .84, -38),)
    for x, z, a in scopes:
        d = np.array((np.sin(np.radians(a)), 0, np.cos(np.radians(a))))
        rod(np.array((x, y + .025, z)) - d * .09, np.array((x, y + .025, z)) + d * .09, .10, "periscope", "Periscopes", h=.07)
    if new:
        cyl((1.93, y - .01, -.50), (1.93, y + .025, -.50), .13, .13, 8, "cast", "Periscope of the driver, turns", flat=1)
        plan([(1.84, -.61), (2.10, -.64), (2.10, -.36), (1.84, -.39)], y + .03, y + .095, "periscope")
    # travel lock of the gun
    box(1.90, 2.0, y, 1.97, -.23, -.14, "steel", "Travel lock")
    box(1.90, 2.0, y, 1.97, .13, .22, "steel")
    rod((1.93, 1.965, -.22), (1.93, 1.965, .21), .07, "steel", h=.03)
    rod((1.62, y + .02, .0), (1.92, y + .02, -.18), .03, "steel")
    rod((1.62, y + .02, .0), (1.92, y + .02, .17), .03, "steel")
    # ------------------------------------------------------------------ engine deck
    for s in LR:
        for x0, x1 in ((-1.606, -1.245), (-3.035, -2.68)):
            sbox(s, x0, x1, y - .01, y + .012, .59, 1.235, "grille", "Air intakes")
    FX, FZ = -2.16, .88
    for s in LR:
        tower = kind == "f" or kind == "g"
        if tower and s < 0:
            for state, yy in ((EARLY, 1.93), (LATE, 2.03)) if kind == "g" else ((None, 2.03),):
                cyl((FX, y - .01, s * FZ), (FX, yy, s * FZ), .31, .30, 12, "cast", "Fan with the tower of the crew heater", only=state)
                cyl((FX, yy, s * FZ), (FX, yy + .012, s * FZ), .255, .255, 12, "fan", only=state, flat=1)
                box(FX - .29, FX + .29, y, yy - .03, -.72, -.44, "paint", only=state)
        else:
            cyl((FX, y - .01, s * FZ), (FX, y + .045, s * FZ), .31, .295, 12, "cast", "Fans")
            cyl((FX, y + .045, s * FZ), (FX, y + .057, s * FZ), .25, .25, 12, "fan", flat=1)
    box(-2.475, -1.46, y - .01, y + .018, -.385, .385, "hatch", "Hatch above the engine")
    for s in LR:
        cyl((-2.08, y + .018, s * .19), (-2.08, y + .05, s * .19), .16, .155, 10, "cast", "Domes of the air intake", flat=1)
        cyl((-2.08, y + .05, s * .19), (-2.08, y + .085, s * .19), .145, .07, 8, "cast", flat=1)
    for x, z, r in ((-2.77, .30, .14), (-2.77, -.30, .15)):
        cyl((x, y - .01, z), (x, y + .03, z), r, r * .92, 8, "paint", "Filler caps", flat=1)
    for x in (-2.27, -1.79):
        box(x - .07, x + .07, y + .01, y + .04, .33, .47, "paint", "Brackets")
    rod((-2.36, y + .04, -.33), (-2.36, y + .04, -.03), .025, "steel", "Handles")
    for x, z in ((-2.58, .50), (-1.90, .50), (-2.58, -.50), (-1.90, -.50)):
        rod((x - .05, y + .03, z - .03), (x + .05, y + .03, z + .03), .03, "steel", h=.05)
    cyl((-1.755, y - .01, -1.045), (-1.755, y + .035, -1.045), .095, .09, 8, "cast", "Aerial", flat=1)
    rod((-1.755, y + .03, -1.045), (-1.755, 2.0, -1.045), .06, "paint")
    rod((-1.755, 2.0, -1.045), (-1.755, 3.95, -1.045), .02, "rod")
    # ------------------------------------------------------------------ rear plate
    back = lambda yy, z, o=0.: np.array((rear(yy), yy, z)) + M * o
    for s in LR:
        # stowage boxes, their outer edge follows the side of the hull
        zi, zm, zo = (.765, 1.19, 1.595) if old else (.615, 1.14, 1.47)
        o0, o1 = (rear(1.19) + .01, rear(1.80) + .01), (rear(1.19) - .27, rear(1.66) - .285)
        q = lambda z, h: [(o1[0], 1.19, s * z), (o0[0], 1.19, s * z), (o0[1] if h > 1.6 else rear(h) + .01, h, s * z), (o1[1] if h > 1.6 else rear(h) - .275, h - .05, s * z)]
        add(P8(q(zi, 1.80) + q(zm, 1.80), "bin"), "Stowage boxes")
        add(P8(q(zm, 1.80) + q(zo, 1.42), "bin"))
        a = back(1.70, 0, .285)
        rod((a[0] + .02, 1.735, s * (zi + .03)), (a[0] + .02, 1.735, s * (zm - .03)), .05, "binlid", h=.16, up=M)
    cyl(back(.93, 0, -.01), back(.93, 0, .02), .25, .245, 12, "paint", "Cover of the gearbox of the fans", flat=1)
    for s in LR:
        cyl(back(.88, s * .67, -.01), back(.88, s * .67, .015), .10, .10, 8, "paint", "Covers of the track tensioners", flat=1)
    c = back(1.0, 0, 0)
    for s in LR:
        sside(s, [(c[0] - .17, .94), (c[0], .90), (c[0] - .05, 1.05), (c[0] - .19, 1.05)], .07, .11, "cast", "Tow coupling")
    rod((c[0] - .11, 1.0, -.12), (c[0] - .11, 1.0, .12), .045, "steel")
    hexes = 8
    for s in LR:
        z = s * .34
        if kind != "g":
            cyl(back(1.04, z, .07), back(1.36, z, .07), .10, .10, hexes, "exhaust", "Armoured covers of the exhausts")
            cyl(back(1.36, z, .07), back(1.42, z, .07), .10, .055, hexes, "exhaust")
        else:
            # the cast covers of the early tank gave way to welded ones
            cyl(back(1.04, z, .07), back(1.36, z, .07), .10, .10, hexes, "exhaust", "Armoured covers of the exhausts", only=EARLY)
            cyl(back(1.36, z, .07), back(1.42, z, .07), .10, .055, hexes, "exhaust", only=EARLY)
            rod(back(1.05, z, .09), back(1.37, z, .09), .20, "exhaust", up=M, h=.20, only=LATE)
        pipe = None if kind == "d" else EARLY if kind in "ag" else 0
        if pipe != 0 or kind == "a":
            rod(back(1.40, z, .08), back(1.82, z, .10), .085, "pipe", "Exhaust pipes", up=M, only=EARLY if kind == "g" else None)
            a = back(1.82, z, .10)
            rod(a + (.012, -.01, 0), a + (-.15, .075, 0), .085, "pipe", only=EARLY if kind == "g" else None)
        if kind == "g":
            a, b = np.array((-3.30, 1.40, z)), np.array((-3.56, 1.95, z))
            rod(back(1.34, z, .10), a + (.02, .08, 0), .13, "exhaust", up=M, only=LATE)
            cyl(a, b, .115, .115, 8, "flame", "Flame reducers", only=LATE)
            cyl(b - unit(b - a) * .005, b + unit(b - a) * .005, .09, .09, 8, "hole", only=LATE)
        if kind == "f":
            rod(back(1.34, z, .10), (-3.28, 1.47, z), .13, "exhaust", up=M)
            p = [(-3.29, 1.39, z), (-3.57, 1.95, z), (-3.66, 2.06, z), (-3.78, 2.10, z), (-3.90, 2.05, z)]
            for a, b in zip(p, p[1:]):
                cyl(np.array(a), np.array(b) + unit(np.array(b) - a) * .02, .105, .105, 6, "flame", "Exhausts with their flame reducers")
    if kind == "a":
        # two more pipes at the left exhaust lead cooling air over the manifold
        for z in (-.50, -.18):
            rod(back(1.30, -.34, .08), back(1.38, z, .08), .07, "pipe", "Pipes of the cooling air", up=M, only=LATE)
            rod(back(1.37, z, .08), back(1.84, z, .10), .07, "pipe", up=M, only=LATE)
            a = back(1.84, z, .10)
            rod(a + (.01, -.01, 0), a + (-.12, .06, 0), .07, "pipe", only=LATE)
    # jack: across below the exhausts, later upright between them
    if kind == "d":
        cyl(back(.96, -.28, .09), back(.96, .30, .09), .06, .06, 6, "tool", "Jack")
        sbox(1, rear(.96) - .16, rear(.96) - .02, .90, 1.02, .30, .39, "steel")
        sbox(1, rear(.96) - .14, rear(.96) - .02, .87, 1.05, -.39, -.34, "steel")
        rod(back(1.78, -.40, .05), back(1.78, .42, .05), .03, "paint", "Bracket of the pipes")
    else:
        cyl(back(1.20, 0, .10), back(1.72, 0, .10), .055, .05, 6, "tool", "Jack")
        rod(back(1.12, 0, .09), back(1.21, 0, .09), .16, "steel", up=M, h=.14)
        rod(back(1.72, 0, .09), back(1.84, 0, .09), .10, "steel", up=M, h=.12)
        rod(back(1.62, -.10, .05), back(1.62, .10, .05), .06, "paint", up=M, h=.04)
    sbox(-1, rear(1.15) - .09, rear(1.15) + .02, 1.07, 1.15, .55, .74, "cast", "Convoy light")
    # ------------------------------------------------------------------ tools on the sides
    for s in LR:
        for x in (-2.80, -2.13, -1.46):
            spare(on(x, 1.735 if old else 1.70, s), up(s), out(s))
        rod(on(-3.13, 1.53 if new else 1.57, s, .045), on(-1.13, 1.53 if new else 1.57, s, .045), .03, "steel", h=.05)
        rod(on(1.76, 1.68, s, .04), on(2.10, 1.68, s, .04), .09, "steel", "Spare shackles", up=out(s), h=.05)
        rod(on(1.83, 1.615, s, .04), on(2.03, 1.615, s, .04), .06, "steel", up=out(s), h=.05)
    d = -.03 if new else 0.
    # right: cleaning rods, box of tools, fire extinguisher, crowbar, cutter
    rod(on(-1.04, 1.65 + d, 1, .04), on(-.25, 1.65 + d, 1, .04), .035, "wood", "Cleaning rods")
    rod(on(-1.04, 1.755 + d, 1, .04), on(-.10, 1.755 + d, 1, .04), .035, "wood")
    rod(on(-1.0, 1.58, 1, .04), on(-1.0, 1.80, 1, .04), .06, "steel", up=out(1), h=.03)
    x = (.55, .95) if old else (.38, .92)
    slab([on(x[0], 1.55, 1), on(x[1], 1.55, 1), on(x[1], 1.83, 1), on(x[0], 1.83, 1)], out(1), 0, .15, "bin", "Tool box")
    if old:
        c = on(.75, 1.69, 1, .05)
        u = up(1)
        for a, b in (((-.27, -.20), (-.27, .20)), ((.27, -.20), (.27, .20)), ((-.27, .20), (-.16, .25)), ((.27, .20), (.16, .25)), ((-.27, -.20), (-.16, -.25)), ((.27, -.20), (.16, -.25)), ((-.16, -.25), (.16, -.25))):
            rod(c + (a[0], 0, 0) + u * a[1], c + (b[0], 0, 0) + u * b[1], .05, "cable", "Coil of cable", up=out(1), h=.05)
        spare(on(.12, 1.58, 1), up(1), out(1))
    else:
        c, u = on(.12, 1.69, 1, .05), up(1)
        ring = [(np.cos(t) * .15, np.sin(t) * .15) for t in np.linspace(0, 2 * np.pi, 9)]
        for a, b in zip(ring, ring[1:]):
            rod(c + (a[0], 0, 0) + u * a[1], c + (b[0], 0, 0) + u * b[1], .045, "cable", "Coil of cable", up=out(1), h=.045)
    k = 0 if old else -.10
    cyl(on(1.13 + k, 1.745 + d, 1, .08), on(1.48 + k, 1.745 + d, 1, .08), .065, .065, 8, "tool", "Fire extinguisher", flat=1)
    rod(on(1.05 + k, 1.745 + d, 1, .08), on(1.13 + k, 1.745 + d, 1, .08), .05, "steel")
    rod(on(1.48 + k, 1.745 + d, 1, .08), on(1.72 + k, 1.63, 1, .05), .03, "steel", "Crank")
    rod(on(1.14 + k, 1.63, 1, .04), on(1.90 + k, 1.56, 1, .04), .035, "steel", "Crowbar")
    rod(on(1.30 + k, 1.52, 1, .04), on(1.50 + k, 1.53, 1, .04), .10, "steel", "Bolt cutter", up=out(1), h=.03)
    for t in (.03, -.03):
        rod(on(1.50 + k, 1.53 + t * .4, 1, .04), on(1.92 + k, 1.54 + t, 1, .04), .025, "steel")
    # left: tube of the gun brush, spade, axe, hammer
    if kind != "f":
        x0, x1 = (-1.10, .93) if old else (-1.05, .98)
        cyl(on(x0, 1.70, -1, .10), on(x1, 1.70, -1, .10), .088, .088, 8, "tube", "Tube of the gun brush")
        for x in (x0 - .012, x1 + .012):
            cyl(on(x - .012, 1.70, -1, .10), on(x + .012, 1.70, -1, .10), .095, .095, 8, "steel", flat=1)
        for x in (-.75, .55):
            rod(on(x, 1.62, -1, .02), on(x, 1.80, -1, .02), .04, "steel", up=out(-1), h=.05)
    else:
        cyl((-3.09, 2.01, -1.0), (-3.09, 2.01, 1.0), .088, .088, 8, "tube", "Tube of the gun brush on the engine deck")
        for z in (-1.01, 1.01):
            cyl((-3.09, 2.01, z - .015), (-3.09, 2.01, z + .015), .095, .095, 8, "steel", flat=1)
        for z in (-.48, .48):
            rod((-3.09, y, z), (-3.09, 1.94, z), .06, "steel")
    rod(on(.90, 1.52, -1, .04), on(1.72, 1.52, -1, .04), .035, "wood", "Spade, axe and hammer")
    rod(on(1.70, 1.52, -1, .04), on(1.94, 1.52, -1, .04), .16, "steel", up=out(-1), h=.025)
    rod(on(1.02, 1.63, -1, .04), on(1.55, 1.64, -1, .04), .035, "wood")
    rod(on(1.02, 1.56, -1, .04), on(1.02, 1.70, -1, .04), .09, "steel", up=out(-1), h=.04)
    rod(on(1.10, 1.735, -1, .04), on(1.72, 1.735, -1, .04), .035, "wood")
    rod(on(1.66, 1.70, -1, .04), on(1.66, 1.775, -1, .04), .07, "steel", up=out(-1), h=.06)
    # towing cables with their eyes, along the upper edge of the sides
    for s in LR if old else ():
        p = [(-3.22, 1.78, .09), (-2.90, 1.84, .11), (-1.75, 1.82, .11), (-1.05, 1.86, .07), (.25, 1.84, .05), (1.20, 1.855, .05)]
        for a, b in zip(p, p[1:]):
            rod(on(a[0], a[1], s, a[2]), on(b[0], b[1], s, b[2]), .035, "cable", "Towing cables")
        rod(on(1.20, 1.855, s, .05), on(1.56, 1.79, s, .05), .09, "steel", up=out(s), h=.04)
        rod(on(-3.30, 1.76, s, .07), on(-3.18, 1.80, s, .09), .10, "steel", up=out(s), h=.04)
    for s in LR:
        # hooks of the cables at the corners of the rear plate
        sbox(s, -3.27, -3.13, 1.66, 1.86, 1.19, 1.24, "cast", "Hooks")
    # ------------------------------------------------------------------ suspension
    for s in LR:
        cyl((SP[0], SP[1], s * .90), (SP[0], SP[1], s * 1.11), .32, .30, 8, "cast", "Final drives")
        for i, x in enumerate(AX):
            rod((x + .30, .60, s * .965), (x, WY, s * .965), .08, "cast", "Swing arms", h=.13)
        for x in (AX[0] + .05, AX[1] + .05, AX[6] + .1, AX[7] + .1):
            rod((x - .05, .70, s * .93), (x + .17, .92, s * .93), .07, "steel", "Shock absorbers", h=.09)
        cyl((ID[0], ID[1], s * .90), (ID[0], ID[1], s * 1.16), .10, .09, 6, "cast", "Arm of the idler")
        cyl((2.28, 1.03, s * .90), (2.28, 1.03, s * 1.30), .09, .09, 6, "dark", "Roller behind the sprocket")

    # ------------------------------------------------------------------ skirts: 5 mm plates
    tank.attachment(PLATES, {"leftPlates": "leftSkirtModel", "rightPlates": "rightSkirtModel"})
    skx = (-2.86, -1.85, -.90, .07, 1.03, 2.02, 2.99) if old else (-3.14, -1.94, -.74, .46, 1.65, 2.86)
    y0, y1 = (.875, 1.435) if old else (.835, 1.50)
    for s in LR:
        tank.section("leftPlates" if s < 0 else "rightPlates")
        for i, (a, b) in enumerate(zip(skx, skx[1:])):
            z = (1.672 if old else 1.69) + .014 * (i % 2)
            q = [(a, y0, z), (b + .02, y0, z), (b + .02, y1, z), (a, y1, z)]
            add(P8([(px, py, s * (pz + o)) for o in (0, .012) for px, py, pz in q], "skirt"), "Skirts", plate=i)
        for x in skx[1:-1]:
            rod((x, y1 - .12, s * 1.60), (x, y1 - .12, s * 1.72), .05, "paint", "Holders", h=.03)
            if old:
                rod((x, y1 - .29, s * 1.60), (x, y1 - .29, s * 1.72), .05, "paint", h=.03)

    # ------------------------------------------------------------------ turret
    tank.section("turretModel")
    B = 1.885
    cyl((0, RY - .01, 0), (0, B + .01, 0), .80, .80, 12, "hole", "Turret ring")
    if kind != "f":
        R = 2.67
        roof = lambda x: R - max(0, x + .06) * .099
        # x at the lower edge, half width there, x at the upper edge, half width there
        ring = [(-1.49, .78, -1.10, .59), (-.95, 1.16, -.84, .775), (-.80, 1.20, -.72, .815), (-.08, 1.135, -.06, .765), (.85, 1.05, .655, .705)]
    else:
        R = 2.705
        roof = lambda x: R
        ring = [(-1.455, .775, -1.085, .60), (-.82, 1.225, -.73, .865), (-.57, 1.27, -.56, .895), (.92, .805, .635, .525)]
    for (x0, w0, u0, v0), (x1, w1, u1, v1) in zip(ring, ring[1:]):
        q = [(x0, B, w0), (x1, B, w1), (u1, roof(u1), v1), (u0, roof(u0), v0)]
        add(P8([(px, py, -pz) for px, py, pz in q] + q, "paint"), "Turret", tw=1)
    rearplate = lambda yy, z, o=0.: np.array((ring[0][0] + (yy - B) * (ring[0][2] - ring[0][0]) / (R - B), yy, z)) + Q * o
    Q = unit((-(R - B), ring[0][2] - ring[0][0], 0))
    hz = .27 if kind != "f" else 0.
    cyl(rearplate(2.265 if kind != "f" else 2.345, hz, -.02), rearplate(2.265 if kind != "f" else 2.345, hz, .03), .30, .285, 12, "hatch", "Escape hatch in the rear", flat=1)
    rod(rearplate(2.42, hz - .09, .05), rearplate(2.42, hz + .09, .05), .025, "steel", h=.03)
    for dy in (-.08, .08):
        rod(rearplate(2.27 + dy, hz - .31, .03), rearplate(2.27 + dy, hz - .40, .03), .07, "steel", up=Q, h=.05)
    flank = lambda x, yy, s, o=0.: None
    # a point on the long side: between the lower edge and the upper edge
    (xa, wa, ua, va), (xb, wb, ub, vb) = ring[-2], ring[-1]

    def flank(x, yy, s, o=0.):
        t = (yy - B) / (R - B)
        x0, z0, x1, z1 = xa + (ua - xa) * t, wa + (va - wa) * t, xb + (ub - xb) * t, wb + (vb - wb) * t
        n = unit((-(wb - wa) / (xb - xa), (wa - va) / (R - B), 1))
        return np.array((x, yy, s * (z0 + (z1 - z0) * (x - x0) / (x1 - x0)))) + n * (1, 1, s) * o

    if kind != "f":
        CX, CZ = -.62, -.35
    else:
        CX, CZ = -.60, -.36
    if kind == "d":
        cyl((CX, R - .02, CZ), (CX, 2.705, CZ), .435, .43, 16, "cast", "Commander's cupola")
        cyl((CX, 2.705, CZ), (CX, 2.865, CZ), .405, .40, 12, "cupola")
        cyl((CX, 2.865, CZ), (CX, 2.895, CZ), .40, .36, 12, "cast")
        for i in range(6):
            t = np.radians(i * 60)
            e = np.array((np.cos(t), 0, np.sin(t)))
            rod(np.array((CX, 2.775, CZ)) + e * .33, np.array((CX, 2.775, CZ)) + e * .408, .15, "periscope", "Vision blocks", h=.05)
        top = 2.895
    else:
        f = kind == "f"
        y0 = R - .01
        cyl((CX, y0, CZ), (CX, y0 + (.05 if f else .17), CZ), .485 if f else .44, .47 if f else .395, 16, "cast", "Commander's cupola")
        cyl((CX, y0 + (.05 if f else .17), CZ), (CX, y0 + (.15 if f else .25), CZ), .47 if f else .395, .33, 12, "cast")
        top = y0 + (.15 if f else .25)
        for i in range(7):
            t = np.radians(i * 360 / 7)
            e = np.array((np.cos(t), 0, np.sin(t)))
            g = np.array((CX, top - .005, CZ))
            rod(g + e * .25, g + e * (.41 if f else .385), .17, "periscope", "Periscopes of the cupola", h=.09)
        if not f:
            # ring of the anti-aircraft machine gun
            p = [np.array((CX + np.cos(t) * .37, 2.97, CZ + np.sin(t) * .37)) for t in np.linspace(0, 2 * np.pi, 13)]
            for a, b in zip(p, p[1:]):
                rod(a, b, .035, "steel", "Ring of the anti-aircraft machine gun", h=.05)
    # roof: fan, hooks
    if kind != "f":
        t = roof(.19)
        cyl((.19, t - .03, .345), (.20, t + .035, .345), .25, .235, 12, "cast", "Fan", flat=1)
        if kind != "d":
            cyl((-.69, R - .01, .615), (-.69, R + .025, .615), .115, .11, 8, "cast", "Close defence weapon", flat=1)
            rod((-.24, R + .03, .50), (-.16, R + .03, .66), .10, "periscope", "Periscope of the loader", h=.07)
        hooks = ((.55, -.58), (.55, .59), (-1.02, .0))
    else:
        cyl((-.63, R - .01, .635), (-.63, R + .02, .635), .13, .125, 8, "cast", "Fan", flat=1)
        cyl((-.87, R - .01, .205), (-.87, R + .09, .205), .115, .11, 8, "cast", "Close defence weapon", flat=1)
        box(.25, .53, R - .01, 2.815, -.48, -.31, "cast", "Periscope of the gunner")
        box(.51, .535, 2.74, 2.79, -.44, -.35, "hole")
        for z in (-.60, .61):
            rod((.07, R + .03, z), (.23, R + .03, z), .10, "periscope", "Periscopes of the turret", h=.06)
        hooks = ((.43, -.57), (.43, .60), (-1.06, .0))
        for s in LR:
            # the two heads of the stereoscopic rangefinder
            c = np.array((.235, 2.575, s * .70))
            e = unit((.25, .1, s * .8))
            cyl(c - e * .12, c + e * .08, .18, .16, 8, "cast", "Heads of the rangefinder")
            cyl(c + e * .08, c + e * .13, .16, .08, 8, "cast")
            rod(c + (.10, 0, s * .03), c + (.168, .0, s * .03), .07, "hole")
        for s in LR:
            for x, yy in ((-.49, 2.57), (-.44, 2.03), (.0, 2.40), (.07, 2.03), (.62, 2.15)):
                rod(flank(x - .04, yy, s, .02), flank(x + .04, yy, s, .02), .02, "steel", "Eyes for camouflage", h=.03)
    for x, z in hooks:
        t = roof(x) + .045
        rod((x - .05, t, z), (x + .05, t, z), .035, "steel", "Lifting hooks", h=.09)
    if kind == "d":
        for s in LR:
            # smoke dischargers, left out from June 1943 because hits set them off
            c = flank(.50, 2.50, s, .07)
            for i in range(3):
                e = unit((.55, .62, s * .32))
                m = c + np.array((-.09 + .09 * i, .09 - .09 * i, s * .035 * (i - 1)))
                cyl(m - e * .08, m + e * .12, .048, .048, 6, "launcher", "Smoke dischargers", only=EARLY)
            rod(flank(.42, 2.55, s, .02), flank(.56, 2.43, s, .02), .10, "steel", up=(0, .4, s), h=.05, only=EARLY)
        cyl(flank(-.68, 2.21, -1, -.02), flank(-.68, 2.21, -1, .025), .15, .145, 8, "paint", "Communication hatch", flat=1)
        for x, yy, s in ((.30, 2.24, -1), (.30, 2.24, 1), (-.45, 2.24, 1)):
            cyl(flank(x, yy, s, -.02), flank(x, yy, s, .03), .055, .045, 6, "cast", "Pistol ports", flat=1)
    # front of the turret behind the mantlet
    if kind != "f":
        side([(.70, 1.93), (.95, 1.98), (.95, 2.54), (.64, 2.59)], -.745, .745, "paint", "Front of the turret")
        for s in LR:
            add(P8([(px, py, s * pz) for px, py, pz in ((.64, 1.90, .745), (.90, 1.90, .745), (.86, 2.55, .745), (.62, 2.60, .68),
                                                       (.64, 1.90, 1.0), (.845, 1.90, 1.0), (.70, 2.45, .80), (.62, 2.58, .70))], "paint"), "Cheeks of the turret front", tw=1)
    else:
        cyl((.66, 2.285, 0), (.855, 2.285, 0), .385, .38, 12, "cast", "Collar of the mantlet")
    tank.section("turretDoorCloseModel")
    lid = .33 if kind == "d" else .24
    cyl((CX, top, CZ), (CX, top + .035, CZ), lid, lid * .94, 12, "lid", "Hatch cover, closed", flat=1)
    rod((CX - .08, top + .05, CZ + .1), (CX + .08, top + .05, CZ + .1), .025, "steel")
    tank.section("turretDoorOpenModel")
    cyl((CX - .10, top + .10, CZ + lid + .30), (CX - .10, top + .135, CZ + lid + .30), lid, lid * .94, 12, "lid", "Hatch cover, raised and turned aside", flat=1)
    rod((CX - .05, top - .02, CZ + lid), (CX - .05, top + .11, CZ + lid), .06, "steel")
    box(CX - lid * .7, CX + lid * .7, top - .004, top + .006, CZ - lid * .7, CZ + lid * .7, "hole")

    # ------------------------------------------------------------------ gun
    tank.section("barrelModel")
    if kind != "f":
        arc = [(.93, 2.595), (1.045, 2.575), (1.145, 2.475), (1.20, 2.345), (1.205, 2.235), (1.16, 2.09), (1.06, 1.975), (.93, 1.95)]
        core = [(.90, 2.57), (.91, 2.50), (.91, 2.43), (.91, 2.34), (.91, 2.235), (.91, 2.12), (.91, 2.04), (.90, 1.97)]
        for i, (p, r) in enumerate(zip(zip(arc, arc[1:]), zip(core, core[1:]))):
            low = kind == "g" and i >= 4
            side([r[1], p[1], p[0], r[0]], -.775, .775, "mantlet", "Mantlet", only=EARLY if low else None)
        if kind == "g":
            # the lower half stands upright, so that no shot glances down into the roof of the hull
            side([(.95, 1.945), (1.215, 1.945), (1.21, 2.235), (.91, 2.235)], -.775, .775, "mantlet", "Mantlet with a chin", only=LATE)
        cyl((1.10, TY, 0), (1.24, TY, 0), .29, .235, 10, "cast", "Collar of the gun")
        cyl((1.24, TY, 0), (1.405, TY, 0), .20, .165, 10, "cast")
        cyl((1.16, 2.31, .495), (1.215, 2.31, .495), .05, .045, 6, "cast", "Coaxial MG 34", flat=1)
        rod((1.20, 2.31, .495), (1.26, 2.31, .495), .04, "gun")
        for z in (-.34, -.45) if kind == "d" else (-.36,):
            rod((1.17, 2.31, z), (1.213, 2.31, z), .05, "hole", "Gun sight")
        if kind != "d":
            box(1.12, 1.235, 2.335, 2.36, -.41, -.31, "cast", "Rain guard of the sight")
    else:
        cyl((.855, 2.262, 0), (1.18, 2.268, 0), .345, .235, 12, "cast", "Mantlet")
        cyl((1.18, 2.268, 0), (1.415, 2.268, 0), .205, .195, 10, "cast")
        cyl((.80, 2.325, .42), (.86, 2.325, .42), .06, .055, 6, "cast", "Coaxial MG 42", flat=1)
        rod((.85, 2.325, .42), (1.0, 2.325, .42), .045, "gun")
    tank.section("animBarrelModel")
    if kind != "f":
        cyl((1.39, TY, 0), (1.47, TY, 0), .125, .10, 8, "barrel", "7.5 cm KwK 42 L/70")
        cyl((1.47, TY, 0), (3.20, TY, 0), .094, .085, 8, "barrel")
        cyl((3.20, TY, 0), (4.93, TY, 0), .085, .075, 8, "barrel")
        cyl((4.93, TY, 0), (5.05, TY, 0), .088, .088, 8, "brake", "Muzzle brake")
        cyl((5.05, TY, 0), (5.16, TY, 0), .088, .126, 8, "brake")
        cyl((5.16, TY, 0), (5.19, TY, 0), .126, .122, 8, "brake")
        cyl((5.27, TY, 0), (5.34, TY, 0), .112, .112, 8, "brake")
        cyl((5.34, TY, 0), (5.42, TY, 0), .112, .075, 8, "brake")
        for t in LR:
            side([(5.18, TY + t * .082 - .02), (5.28, TY + t * .082 - .02), (5.28, TY + t * .082 + .02), (5.18, TY + t * .082 + .02)], -.055, .055, "brake")
        box(5.17, 5.30, TY - .065, TY + .065, -.011, .011, "hole")
    else:
        cyl((1.40, TY, 0), (1.49, TY, 0), .13, .105, 8, "barrel", "7.5 cm KwK 44/1 L/70")
        cyl((1.49, TY, 0), (3.25, TY, 0), .097, .084, 8, "barrel")
        cyl((3.25, TY, 0), (5.02, TY, 0), .084, .070, 8, "barrel")
        box(5.015, 5.022, TY - .035, TY + .035, -.035, .035, "hole")
    # ------------------------------------------------------------------ bow machine gun
    tank.section("gunModel")
    if kind == "d":
        rod(mg + (.06, 0, 0), mg + (.25, 0, 0), .045, "gun", "MG 34 behind its flap")
    else:
        cyl(mg - (.02, 0, 0), mg + (.10, 0, 0), .12, .075, 8, "cast", "Ball")
        rod(mg + (.09, 0, 0), mg + (.26, 0, 0), .055, "gun", "MG 34")
        rod(mg + (.26, 0, 0), mg + (.33, 0, 0), .035, "gun")
    # ------------------------------------------------------------------ mount of the machine gun on the ring of the cupola
    pintle = None
    if kind in "ag":
        pintle = np.array((.03, 3.12, CZ))  # the fork in which the MG 34 pitches
        tank.sections["mountModel"] = []
        tank.section("mountModel")
        box(CX + .33, CX + .42, 2.94, 3.0, CZ - .08, CZ + .08, "steel", "Mount of the MG 34 on the ring of the cupola")
        for t in LR:
            rod((CX + .40, 2.96, CZ + t * .06), (-.02, 2.96, CZ + t * .03), .03, "steel")
        rod((-.03, 2.95, CZ), (.03, 3.06, CZ), .04, "steel", up=(0, 0, 1))
        box(.005, .055, 3.055, 3.075, CZ - .035, CZ + .035, "steel")
        for t in LR:
            box(.015, .045, 3.07, 3.135, CZ + t * .031 - .005, CZ + t * .031 + .005, "steel")

    # ------------------------------------------------------------------ running gear
    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for i, x in enumerate(AX):
            if i % 2:  # the outer pair of discs, with the inner pair of the neighbours between them
                w((x, WY), 1.49, 1.565, WR, WR, 12, "tyre", "Road wheels", face=s)
                w((x, WY), 1.065, 1.135, WR, WR, 8, "drum")
                w((x, WY), 1.565, 1.60, .085, .06, 6, "hub")
            else:
                w((x, WY), 1.235, 1.39, WR, WR, 12, "tyre", face=s)
                w((x, WY), 1.39, 1.47, .13, .075, 6, "hub")
        w(SP, 1.44, 1.48, .405, .405, 12, "sprocket", "Sprocket", face=s)
        w(SP, 1.14, 1.18, .405, .405, 12, "sprocket")
        w(SP, 1.18, 1.44, .28, .28, 8, "dark")
        w(SP, 1.48, 1.52, .17, .13, 8, "hub2")
        w(ID, 1.42, 1.48, .30, .30, 12, "idler", "Idler", face=s)
        w(ID, 1.17, 1.23, .30, .30, 12, "idler")
        w(ID, 1.23, 1.50, .10, .09, 6, "hub")

    tank.section("rightTrackWheelModels")
    wheels(1)
    tank.section("leftTrackWheelModels")
    wheels(-1)
    # ------------------------------------------------------------------ track link, left side: inwards is +z, the wheels are at -y (see Model.links)
    tank.section("fancyTrackModel")

    def link(corners, mat, note=""):
        add(Part(corners, mat, 1), note)

    w = 5.25
    link([(-1.12, -.42, -w), (1.12, -.42, -w), (.95, .22, -w), (-.95, .22, -w), (-1.12, -.42, w), (1.12, -.42, w), (.95, .22, w), (-.95, .22, w)], "link", "Track link: plate, bar that grips the ground, two guide horns")
    link([(-.45, .22, -w + .3), (.45, .22, -w + .3), (.28, .62, -w + .45), (-.28, .62, -w + .45), (-.45, .22, w - .3), (.45, .22, w - .3), (.28, .62, w - .45), (-.28, .62, w - .45)], "linkbar")
    for z in (-2.2, 2.2):
        link([(-.35, -1.75, z - .2), (.35, -1.75, z - .2), (.75, -.4, z - .3), (-.75, -.4, z - .3), (-.35, -1.75, z + .2), (.35, -1.75, z + .2), (.75, -.4, z + .3), (-.75, -.4, z + .3)], "horn")

    return SimpleNamespace(kind=kind, tank=tank, parts=tank.parts(), pintle=pintle, mg=mg, cupola=(CX, top, CZ), hull=SimpleNamespace(on=on, out=out, up=up, wide=wide, front=front, rear=rear),
                           flank=flank, ring=ring, states=(EARLY, LATE) if kind != "f" else (None,), links=lambda: tank.links(TR, PITCH, TZ))


# ------------------------------------------------------------------ track path, the same for all
def path():
    """From the sprocket round the front, over the ground to the idler and back on top of the road wheels."""
    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    gy = WY - WR - TH
    g0, g1 = (AX[0] + .10, gy), (AX[-1] - .10, gy)
    top = [(x, WY + WR + TH) for x in AX[1:7]]
    r, i = .405, .30 + TH
    pts = arc(SP, r, tan(SP, r, top[0], -1) % 360, (tan(SP, r, g0, 1) + 180) % 360 - 180, 12)
    pts += [g0, g1]
    pts += arc(ID, i, tan(ID, i, g1, -1) % 360 - 360, tan(ID, i, top[-1], 1) % 360 - 360, 11)
    for a, b in zip(top[::-1], top[-2::-1]):
        pts += [a, ((a[0] + b[0]) / 2, a[1] - .006)]
    return pts + [top[0]]


TR = path()

if __name__ == "__main__":
    P = np.array(TR + TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m")
    for k in "dagf":
        p = build(k)
        print("== Ausf.", k.upper())
        p.tank.report(ignore=("rod",))
        print("links per side", round(len(p.links()) / len(p.tank.sections["fancyTrackModel"]) / 2, 1), {s: len(p.tank.scene(variant=s)) for s in p.states if s})
