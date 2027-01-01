"""Pz.Kpfw. Tiger Ausf. B in metres: x forward from the turret axis, y above the ground, z to the right.

One function builds both tanks on the same hull: build("p") with the turret of the first fifty, which is wrongly called after Porsche, and build("h")
with the production turret. Shape and fittings were measured on reference meshes and checked against published dimensions. Parts of one production state
carry `only` with its name, and the paint of the other state leaves them transparent. The side guards are a vehicle attachment with a class of its own.
What the Panther and the Tiger Ausf. E had as well comes from cat_parts.py. Run this file to print the box count, size and links of both.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cat_parts import LR, aa_mount, aa_ring, ball_mount, bow_gun, cast_cupola, fan, light_brake, spare_links, steel_wheel, track_link, track_path, unit
from vehicle_kit import Model

PITCH = 2.4  # length of a track link in units, 150 mm
EARLY, LATE, LAST = "early", "late", "last"  # LAST: of 1945, with a new sprocket for the track of single links
GUARDS = "guards"
TX, TY = 1.25, 2.30  # trunnions
TZ, TH = 1.385, .030  # middle of the track, half of the height of a link
AX = [2.405 - .516 * i for i in range(9)]
WY, WR = .505, .40
SP, SR = (3.10, .87), .43  # eighteen teeth of 150 mm
ID, IR = (-2.37, .662), .325
TR = track_path(SP, SR, ID, IR + TH, AX, WY + WR + TH, WY - WR - TH)

HW, RY = .965, 1.893  # half width of the lower hull, roof


def front(y):
    return 2.67 + (RY - y) / .85


def rear(y):
    return -3.0 - (y - 1.466) * .5775


def wide(y):
    """Half width of the slanting side."""
    return 1.315 + (RY - y) * .4425


N, M = unit((.85, 1, 0)), unit((-1, -.5775, 0))  # normals of the front and the rear plate


def up(s):
    return unit((0, 1, -.4425 * s))


def out(s):
    return unit((0, .4425, s))


def on(x, y, s, o=0.):
    """A point on the slanting side, o in front of it."""
    return np.array((x, y, s * wide(y))) + out(s) * o


def back(y, z, o=0.):
    return np.array((rear(y), y, z)) + M * o


# the turrets: rings from the rear to the front with x and half width at the lower edge, x, half width and height at the roof
BASE = 2.008
RINGS = {
    "p": [(-1.945, .862, -1.575, .492, 2.752), (-.55, 1.125, -.55, .593, 2.885), (-.05, 1.222, -.05, .70, 2.887), (.30, 1.234, .30, .704, 2.887), (.60, 1.166, .60, .654, 2.858),
          (1.38, .919, 1.38, .528, 2.676)],
    "h": [(-1.905, .80, -1.605, .60, 2.725), (-.55, 1.178, -.55, .841, 2.878), (-.15, 1.263, -.15, .922, 2.887), (.12, 1.260, .12, .917, 2.887), (.50, 1.156, .50, .814, 2.887),
          (1.69, .698, 1.515, .521, 2.640)],
}


def build(kind):
    """The model with one of the turrets and all that the paint and the class need to know of it."""
    old = kind == "p"
    tank = Model(units=16., ground=-10.)
    add, P8, box, side, plan, rod, cyl = tank.add, tank.corners, tank.box, tank.side, tank.plan, tank.rod, tank.cyl

    def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def sside(s, outline, z0, z1, material="paint", note=None, **extra):
        return side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def both(q, material, note=None, **extra):
        """A box across the whole tank from the four corners of its right side."""
        return add(P8([(x, y, -z) for x, y, z in q] + q, material), note, **extra)

    # ------------------------------------------------------------------ hull
    side([(rear(.50), .50), (2.97, .50), (2.97, 1.50), (rear(1.50), 1.50)], -HW, HW, "lower", "Lower hull")
    side([(2.97, .50), (3.638, 1.06), (3.638, 1.08), (2.97, 1.638)], -HW, HW, note="Nose")
    W0, CUT = 1.49, -1.10
    for x0, x1 in ((rear, CUT), (CUT, front)):
        a, b = (x0 if callable(x0) else lambda y: CUT), (x1 if callable(x1) else lambda y: CUT)
        both([(a(W0), W0, wide(W0)), (b(W0), W0, wide(W0)), (b(RY), RY, wide(RY)), (a(RY), RY, wide(RY))], "paint", "Superstructure" if callable(x1) else "Engine compartment")
    # the floor of the sponsons falls towards the rear, the sides run down to it
    both([(rear(1.17), 1.17, wide(1.17)), (3.12, W0 - .006, wide(W0)), (3.12, W0, wide(W0)), (rear(W0), W0, wide(W0))], "paint", "Sponsons")
    for s in LR:
        sside(s, [(3.30, .78), (3.68, 1.03), (3.74, 1.20), (3.36, 1.36)], .925, .985, "paint", "Side plates with the towing eyes")
        rod((3.70, 1.20, s * .88), (3.70, 1.20, s * 1.03), .07, "cast", "Shackles")
        rod((3.73, 1.20, s * .955), (3.80, .98, s * .955), .17, "cast", up=(1, 0, 0), h=.05)
        q = [(rear(1.60) + .02, 1.60), (-3.37, 1.60), (-3.42, 1.80), (rear(1.84) + .02, 1.84)]
        add(P8([(x, y, s * (wide(y) - t)) for t in (.07, 0) for x, y in q], "paint"), "Side plates with the towing eyes")
        rod((-3.36, 1.72, s * 1.28), (-3.36, 1.72, s * 1.44), .07, "cast", "Shackles")
        rod((-3.38, 1.73, s * 1.37), (-3.41, 1.50, s * 1.42), .17, "cast", up=(1, 0, 0), h=.05)
    # guards in front of and behind the tracks; their outer parts belong to the side guards
    FRONT = [(3.03, 1.545), (3.30, 1.515), (3.52, 1.395), (3.715, 1.17)]
    REAR = [(-2.76, 1.30), (-3.06, 1.22), (-3.22, .80)]
    for s in LR:
        for line in (FRONT, REAR):
            for (xa, ya), (xb, yb) in zip(line, line[1:]):
                sside(s, [(xa, ya - .018), (xb, yb - .018), (xb + .006, yb + .006), (xa, ya + .006)], .985, 1.49, "guard", "Track guards")
    # ------------------------------------------------------------------ front plate
    c = np.array((front(1.69), 1.69, .59))
    mg = ball_mount(tank, c, N)
    b = np.array((front(1.66), 1.66, 0))
    add(P8([b + N * t + (dx, -dx * .85, z) for t in (-.01, .012) for dx, z in ((-.06, -.06), (.08, -.10), (.08, .10), (-.06, .06))], "paint"), "Headlight")
    rod(b, b + (.07, .09, 0), .05, "paint")
    cyl(b + (.03, .16, 0), b + (.10, .16, 0), .05, .09, 8, "lamp")
    cyl(b + (.10, .16, 0), b + (.17, .16, 0), .09, .09, 8, "lamp", lens=1)
    # ------------------------------------------------------------------ roof above driver and radio operator
    y = RY
    for s in LR:
        q = [(1.82, .24), (1.82, .78), (1.95, .90), (2.28, .84), (2.28, .28), (2.02, .20)]
        for a in ((0, 1, 2, 5), (5, 2, 3, 4)):
            add(P8([(q[i][0], yy, s * q[i][1]) for yy in (y - .01, y + .035) for i in a], "hatch"), "Hatches of driver and radio operator")
        rod((2.02, y + .055, s * .36), (2.02, y + .055, s * .58), .025, "steel", h=.03)
    cyl((2.02, y - .01, 0), (2.02, y + .06, 0), .175, .17, 8, "cast", "Ventilator between the hatches")
    cyl((2.02, y + .06, 0), (2.02, y + .10, 0), .165, .10, 8, "cast")
    cyl((2.43, y - .01, -.49), (2.43, y + .03, -.49), .145, .14, 8, "cast", "Periscope of the driver, turns", flat=1)
    plan([(2.36, -.60), (2.56, -.62), (2.56, -.36), (2.36, -.38)], y + .03, y + .095, "periscope")
    d = np.array((np.sin(np.radians(-20)), 0, np.cos(np.radians(-20))))
    rod(np.array((2.37, y + .035, .82)) - d * .10, np.array((2.37, y + .035, .82)) + d * .10, .11, "periscope", "Periscopes", h=.08)
    # ------------------------------------------------------------------ engine deck
    FX, FZ = -2.10, .865
    for s in LR:
        for x0, x1 in ((-1.66, -1.24), (-3.01, -2.63)):
            sbox(s, x0, x1, y - .01, y + .014, .56, 1.235, "grille", "Air intakes")
        fan(tank, FX, y, s * FZ)
        # strips that keep splinters out of the gap below the turret
        sbox(s, -1.78, -.17 if old else -.85, y - .01, y + .055, 1.245, 1.30, "paint", "Guards of the turret ring")
    if not old:
        for s in LR:
            plan([(-1.15, s * 1.245), (-.85, s * 1.245), (-.85, s * 1.20), (-1.15, s * .98)] if s < 0 else [(-1.15, .98), (-.85, 1.20), (-.85, 1.245), (-1.15, 1.245)], y - .01, y + .055)
    box(-2.436, -1.412, y - .01, y + .02, -.385, .385, "hatch", "Hatch above the engine")
    for x in (-2.17, -1.68):
        cyl((x, y + .02, 0), (x, y + .05, 0), .195, .19, 10, "cast", "Domes of the air intake", flat=1)
        cyl((x, y + .05, 0), (x, y + .095, 0), .18, .09, 8, "cast", flat=1)
        box(x - .10, x + .10, y + .01, y + .055, .27, .46, "paint", "Brackets")
    for x, z, r in ((-2.82, -.30, .17), (-2.62, .02, .16), (-2.82, .29, .14)):
        cyl((x, y - .01, z), (x, y + .03, z), r, r * .92, 8, "paint", "Filler caps", flat=1)
    rod((-2.42, y + .04, -.13), (-2.31, y + .04, -.35), .025, "steel", "Handles")
    for x, z, t in ((-3.0, .47, 1), (-3.0, -.47, -1), (-1.42, .47, -1), (-1.42, -.47, 1)):
        rod((x - .04, y + .03, z + .02 * t), (x + .04, y + .03, z - .02 * t), .03, "steel", "Eyes for lifting the deck", h=.05)
    cyl((-2.56, y + .065, .68), (-2.56, y + .065, 1.02), .06, .06, 8, "tool", "Fire extinguisher", flat=1)
    rod((-2.56, y + .07, .60), (-2.56, y + .07, .68), .05, "steel")
    for t in LR:
        rod((-2.52 + .07 * t, y + .025, -.68), (-2.52 + .01 * t, y + .025, -1.14), .035, "steel", "Tongs")
    cyl((-2.50, y - .01, 1.16), (-2.50, y + .035, 1.16), .075, .07, 8, "cast", "Aerial", flat=1)
    rod((-2.50, y + .03, 1.16), (-2.50, 2.02, 1.16), .05, "paint")
    rod((-2.50, 2.02, 1.16), (-2.50, 3.95, 1.16), .02, "rod")
    # ------------------------------------------------------------------ rear plate
    cyl(back(.93, 0, -.01), back(.93, 0, .05), .235, .22, 12, "paint", "Cover of the gearbox of the fans", flat=1)
    for s in LR:
        cyl(back(.96, s * .72, -.01), back(.96, s * .72, .04), .125, .115, 8, "paint", "Covers of the track tensioners", flat=1)
        z = s * .39
        cyl(back(1.0, z, .035), back(1.36, z, .035), .175, .175, 8, "exhaust", "Armoured covers of the exhausts")
        cyl(back(1.36, z, .035), back(1.44, z, .035), .175, .10, 8, "exhaust")
        rod(back(1.42, z, .05), back(1.83, z, .05), .095, "pipe", "Exhaust pipes", up=M)
        a = back(1.82, z, .05)
        rod(a + (.02, -.02, 0), a + (-.12, .09, 0), .095, "pipe")
        rod(a + (-.09, .085, 0), a + (-.24, .125, 0), .095, "pipe")
        rod(back(1.02, s * .13, .03), back(1.02, s * .58, .03), .05, "cast", "Coupling", up=M, h=.06)
    cyl(back(.72, -.38, .10), back(.72, .16, .10), .055, .055, 6, "tool", "Jack")
    rod(back(.72, .16, .10), back(.72, .42, .10), .07, "steel", up=M)
    rod(back(.72, .40, .10), back(.72, .46, .10), .18, "steel", up=M, h=.12)
    q = lambda yy, t: [back(yy, z, o) for z, o in ((.80, -.02), (.80, t), (1.17, t), (1.17, -.02))]
    add(P8(q(1.42, .13) + q(1.80, .13), "bin"), "Box of the starter and tools")
    for yy in (1.56, 1.77):
        for s in LR:
            rod(back(yy, -.96 + s * .05, .03), back(yy - .03 * s * s, -.96 + s * .24, .03), .13, "steel", "Spare shackles", up=M, h=.05)
    sbox(-1, rear(1.40) - .08, rear(1.40) + .02, 1.37, 1.43, 1.07, 1.29, "cast", "Convoy light")
    if old:
        for yy in (1.60, 1.76):
            spare_links(tank, back(yy, 0, .0), unit((-.5775, 1, 0)), M, n=1, wide=.56)
    # ------------------------------------------------------------------ tools on the sides and the roof
    for s in LR:
        p = [(.42, 1.735), (-.15, 1.715), (-1.35, 1.665), (-1.95, 1.72), (-2.45, 1.845), (-2.90, 1.84), (-3.06, 1.64), (-2.92, 1.44), (-1.95, 1.45), (-.55, 1.545), (.60, 1.585), (1.14, 1.665)]
        for a, b in zip(p, p[1:]):
            rod(on(*a, s, .035), on(*b, s, .035), .035, "cable", "Towing cable")
        for a, b in (((.38, 1.745), (.62, 1.765)), ((1.10, 1.665), (1.33, 1.70))):
            rod(on(*a, s, .03), on(*b, s, .03), .10, "steel", up=out(s), h=.045)
        for i, yy in enumerate((1.575, 1.615, 1.655)):
            rod(on(-1.50 + .02 * i, yy + .012, s, .045), on(-.25 - .02 * i, yy + .055, s, .045), .028, "wood", "Cleaning rods")
        for x in (-1.28, -.48):
            rod(on(x, 1.53, s, .05), on(x, 1.73, s, .05), .04, "steel", up=out(s), h=.05)
    rod(on(-2.95, 1.735, -1, .03), on(-2.12, 1.745, -1, .03), .03, "steel", "Crowbar")
    rod(on(-2.12, 1.745, -1, .03), on(-1.98, 1.555, -1, .03), .03, "steel")
    rod(on(-1.98, 1.555, -1, .03), on(-1.66, 1.55, -1, .03), .03, "steel")
    rod(on(1.36, 1.81, -1, .03), on(2.24, 1.81, -1, .03), .035, "wood", "Spade")
    rod(on(2.22, 1.81, -1, .03), on(2.46, 1.81, -1, .03), .17, "steel", up=out(-1), h=.025)
    rod(on(-1.85, 1.84, 1, .03), on(2.60, 1.84, 1, .03), .022, "cable", "Cable for pulling on the tracks")
    for t in LR:
        rod(on(1.85, 1.745, 1, .03), on(2.52, 1.745 + t * .03, 1, .03), .022, "steel", "Wire cutter")
    rod(on(1.64, 1.745, 1, .03), on(1.86, 1.745, 1, .03), .07, "steel", up=out(1), h=.03)
    rod((1.55, y + .035, -1.215), (2.30, y + .035, -1.215), .035, "wood", "Axe")
    rod((1.60, y + .035, -1.245), (1.60, y + .035, -1.13), .10, "steel", h=.045)
    rod((1.52, y + .035, 1.20), (2.30, y + .035, 1.20), .035, "wood", "Shovel")
    rod((1.33, y + .03, 1.18), (1.54, y + .03, 1.18), .19, "steel", h=.03)
    # ------------------------------------------------------------------ suspension
    for s in LR:
        cyl((SP[0], SP[1], s * .96), (SP[0], SP[1], s * 1.16), .33, .30, 8, "cast", "Final drives")
        for x in AX:
            rod((x + .28, .62, s * 1.02), (x, WY, s * 1.02), .09, "cast", "Swing arms", h=.13)
        cyl((ID[0], ID[1], s * .95), (ID[0], ID[1], s * 1.20), .10, .09, 6, "cast", "Arm of the idler")

    # ------------------------------------------------------------------ side guards: thin sheets on the strip along the hull
    tank.attachment(GUARDS, {"leftGuards": "leftSkirtModel", "rightGuards": "rightSkirtModel"})
    ZO = 1.877  # half of the published width of 3.755 m
    inner = lambda x: 1.40 + .0535 * x
    outer = lambda x: inner(x) - .085
    gx = (-3.03, -1.81, -.57, .67, 1.97, 3.03)
    for s in LR:
        tank.section("leftGuards" if s < 0 else "rightGuards")

        def sheet(q, t, note, **extra):
            """A sheet from its four corners with z measured outwards, t thick downwards or inwards."""
            add(P8([(px, py, s * pz) for px, py, pz in q] + [(px + t[0], py + t[1], s * (pz + t[2])) for px, py, pz in q], "skirt"), note, **extra)

        for i, (a, b) in enumerate(zip(gx, gx[1:])):
            b -= .008
            sheet([(a, inner(a), wide(inner(a)) - .01), (b, inner(b), wide(inner(b)) - .01), (b, outer(b), ZO), (a, outer(a), ZO)], (0, -.012, 0), "Side guards", plate=i)
            runs = [(a, .99, b, .99)] if i < 4 else [(a, .99, 2.60, 1.19), (2.60, 1.19, b, 1.19)]
            for xa, ya, xb, yb in runs:
                sheet([(xa, ya, ZO), (xb, yb, ZO), (xb, outer(xb), ZO), (xa, outer(xa), ZO)], (0, 0, -.012), "Side guards", plate=i)
        for (xa, ya), (xb, yb) in zip(FRONT, FRONT[1:]):
            sheet([(xa, ya, 1.49), (xb, yb, 1.49), (xb, yb - .02, ZO), (xa, ya - .09, ZO)], (0, -.014, 0), "Outer track guards")
        sheet([(3.03, 1.19, ZO), (3.69, 1.155, ZO), (3.52, 1.35, ZO), (3.03, 1.455, ZO)], (0, 0, -.012), "Outer track guards")
        for (xa, ya), (xb, yb) in zip(REAR, REAR[1:]):
            sheet([(xa, ya, 1.49), (xb, yb, 1.49), (xb, yb, ZO), (xa, ya - .10, ZO)], (0, -.014, 0), "Outer track guards")

    # ------------------------------------------------------------------ turret
    tank.section("turretModel")
    ring = RINGS[kind]
    cyl((0, RY - .01, 0), (0, BASE + .01, 0), .98, .98, 12, "cast", "Turret ring")
    for (x0, w0, u0, v0, t0), (x1, w1, u1, v1, t1) in zip(ring, ring[1:]):
        both([(x0, BASE, w0), (x1, BASE, w1), (u1, t1, v1), (u0, t0, v0)], "paint", "Turret", tw=1)

    def flank(x, yy, s, o=0.):
        """A point on the side of the turret, o in front of it, and the normal there."""
        i = max(k for k in range(len(ring) - 1) if k == 0 or x >= ring[k][0])
        (xa, wa, ua, va, ta), (xb, wb, ub, vb, tb) = ring[i], ring[i + 1]
        f, g = (yy - BASE) / (ta - BASE), (yy - BASE) / (tb - BASE)
        a, b = np.array((xa + (ua - xa) * f, yy, wa + (va - wa) * f)), np.array((xb + (ub - xb) * g, yy, wb + (vb - wb) * g))
        n = unit((-(wb - wa) / (xb - xa), (wa - va) / (ta - BASE), 1))
        return (a + (b - a) * (x - a[0]) / (b[0] - a[0]) + n * o) * (1, 1, s), n * (1, 1, s)

    (ra, _, rb, _, rt) = ring[0]
    Q = unit((-(rt - BASE), rb - ra, 0))
    tail = lambda yy, z, o=0.: np.array((ra + (yy - BASE) * (rb - ra) / (rt - BASE), yy, z)) + Q * o

    def slab(ya, yb, za, zb, t, mat, note, zt=None):
        """A plate on the rear of the turret, zt: half width at its upper edge."""
        zt = zb if zt is None else zt
        q = [(ya, za), (ya, zb), (yb, zt), (yb, -zt if za < 0 else za)]
        return add(P8([tail(a, b, o) for o in (-.01, t) for a, b in q], mat), note)

    if old:
        # the first turret closed its rear with a bolted plate, in which the hatch sits
        slab(2.13, 2.50, -.56, .56, .035, "rearplate", "Bolted plate in the rear")
        slab(2.50, 2.67, -.56, .56, .035, "rearplate", "Bolted plate in the rear", .40)
        slab(2.24, 2.60, -.265, .265, .075, "reardoor", "Hatch in the rear")
        hy, hz, zi = 2.20, .63, .29
    else:
        slab(2.10, 2.665, -.305, .305, .055, "reardoor", "Hatch in the rear")
        hy, hz, zi = 2.11, .715, .34
    for s in LR:
        cyl(tail(hy, s * zi, .06), tail(hy, s * hz, .06), .075, .075, 6, "cast", "Hinges of the rear hatch")
    rod(tail(2.57, -.08, .09), tail(2.57, .08, .09), .025, "steel", h=.03)
    cyl(tail(2.43, 0, .03), tail(2.43, 0, .10), .085, .05, 8, "cast", "Pistol port with its plug")
    # ------------------------------------------------------------------ roof
    R = 2.887
    roof = lambda x: np.interp(x, [r[2] for r in ring], [r[4] for r in ring])
    CX, CZ = -.05, -.52
    if old:
        cyl((CX, 2.42, CZ), (CX, R + .004, CZ), .475, .475, 12, "bulge", "Bulge below the cupola")
    top = cast_cupola(tank, CX, R, CZ, .11, .07)
    aa_ring(tank, CX, top + .02, CZ)
    LX, LZ, lx, lz = (.12, .33, .20, .26) if old else (-.28, .51, .21, .27)  # middle and half size of the loader's hatch
    VX, VZ = (-.34, .12) if old else (.12, .165)
    SX, SZ = (-.25, .43) if old else (.31, .63)
    PX, PZ = (.67, .37) if old else (.76, .46)
    box(LX - lx, LX + lx, R - .01, R + .022, LZ - lz, LZ + lz, "paint", "Loader's hatch")
    cyl((VX, R - .01, VZ), (VX, R + .03, VZ), .16, .15, 8, "cast", "Ventilator over the breech", flat=1)
    cyl((SX, R - .01, SZ), (SX, R + .03, SZ), .09, .085, 8, "cast", "Close defence weapon", flat=1)
    t = roof(-.71)
    cyl((-.71, t - .02, -.01), (-.71, t + .025, -.01), .145, .14, 8, "cast", "Port for empty cartridges", flat=1)
    t = roof(PX)
    plan([(PX - .10, PZ - .13), (PX + .10, PZ - .11), (PX + .10, PZ + .11), (PX - .10, PZ + .13)], t - .03, t + .075, "cast", "Cover of the loader's periscope")
    box(PX + .095, PX + .108, t + .01, t + .055, PZ - .08, PZ + .08, "hole")
    for x, z in ((-1.45, 0), (1.20, -.42), (1.20, .42)) if old else ((-1.52, 0), (1.28, -.45), (1.28, .45)):
        t = roof(x) + .045
        rod((x - .055, t, z), (x + .055, t, z), .035, "steel", "Lifting hooks", h=.11)
    # spare links in their hooks, two pairs in front and two behind on each side: the first tanks had none
    for s in LR:
        for xa, xb in ((1.09, 1.09), (-1.34, -1.29)) if old else ((1.08, 1.08), (-1.50, -1.36)):
            for x, yy in ((xa, 2.21), (xb, 2.53)):
                c, n = flank(x, yy, s)
                spare_links(tank, c, unit(np.array((0, 1, 0)) - n * n[1]), n, n=2, wide=.78, only=LATE if old else None)
    # ------------------------------------------------------------------ front
    if old:
        # one plate bent to a half cylinder
        arc = [(1.38, 2.008), (1.53, 2.06), (1.645, 2.165), (1.70, 2.30), (1.69, 2.43), (1.62, 2.555), (1.50, 2.648), (1.38, 2.676)]
        core = [(1.30, v) for v in (2.01, 2.10, 2.20, 2.30, 2.42, 2.52, 2.62, 2.67)]
        half = lambda px, py: .71 - .31 * (px - 1.5) - .59 * (py - 2.3)
        for p, r in zip(zip(arc, arc[1:]), zip(core, core[1:])):
            both([(px, py, half(px, py)) for px, py in (r[0], p[0], p[1], r[1])], "paint", "Front of the turret", tw=1)
    for z in (-.44, -.37) if old else (-.38,):
        x = 1.70 if old else 1.69 - (2.33 - BASE) * .277
        rod((x - .03, 2.33, z), (x + .012, 2.33, z), .05, "hole", "Gun sight")
        box(x - .03, x + .03, 2.37, 2.39, z - .045, z + .045, "cast", "Rain guard of the sight")
    tank.section("turretDoorCloseModel")
    cyl((CX, top, CZ), (CX, top + .035, CZ), .26, .245, 12, "lid2", "Hatch covers, closed", flat=1)
    rod((CX - .08, top + .05, CZ + .1), (CX + .08, top + .05, CZ + .1), .025, "steel")
    box(LX - lx + .03, LX + lx - .03, R + .022, R + .05, LZ - lz + .03, LZ + lz - .03, "lid")
    rod((LX - lx + .07, R + .075, LZ - .09), (LX - lx + .07, R + .075, LZ + .09), .025, "steel", h=.05)
    tank.section("turretDoorOpenModel")
    cyl((CX - .22, top + .10, CZ + .50), (CX - .22, top + .135, CZ + .50), .26, .245, 12, "lid2", "Hatch covers, open", flat=1)
    rod((CX - .10, top - .02, CZ + .24), (CX - .10, top + .11, CZ + .24), .06, "steel")
    box(CX - .19, CX + .19, top - .004, top + .006, CZ - .19, CZ + .19, "hole")
    box(LX + lx - .03, LX + lx, R + .03, R + .03 + 2 * lx, LZ - lz + .03, LZ + lz - .03, "lid")
    box(LX - lx + .05, LX + lx - .05, R + .022, R + .028, LZ - lz + .05, LZ + lz - .05, "hole")

    # ------------------------------------------------------------------ gun
    tank.section("barrelModel")
    if old:
        # the square foot of the sleeve grows out of the round front
        foot = lambda x, hy, hz: [(x, TY - hy, -hz), (x, TY - hy, hz), (x, TY + hy, hz), (x, TY + hy, -hz)]
        add(P8(foot(1.50, .285, .27) + foot(1.72, .235, .235), "mantlet"), "Sleeve of the gun")
        add(P8(foot(1.72, .235, .235) + foot(1.93, .165, .16), "mantlet"))
        cyl((1.84, TY, 0), (2.60, TY, 0), .185, .172, 10, "cast")
        cyl((2.60, TY, 0), (2.63, TY, 0), .172, .155, 10, "cast")
        rod((1.68, 2.335, .355), (1.72, 2.335, .355), .07, "hole", "Coaxial MG 34")
        rod((1.68, 2.335, .355), (1.78, 2.335, .355), .04, "gun")
    else:
        cyl((1.60, TY, 0), (1.74, TY, 0), .335, .335, 12, "cast", "Cast mantlet, shaped like a bell")
        cyl((1.74, TY, 0), (1.85, TY, 0), .335, .26, 12, "cast")
        cyl((1.85, TY, 0), (2.06, TY, 0), .26, .187, 10, "cast")
        cyl((2.06, TY, 0), (2.46, TY, 0), .184, .180, 10, "cast")
        cyl((2.46, TY, 0), (2.50, TY, 0), .188, .165, 10, "cast")
        rod((1.72, 2.335, .31), (1.86, 2.335, .31), .04, "gun", "Coaxial MG 34")
    tank.section("animBarrelModel")
    gun = "8.8 cm KwK 43 L/71"
    # barrel of one piece with a heavy muzzle brake, from about May 1944 of two with a step and the light brake of the late Tiger Ausf. E, as on every tank with the production turret
    newer = LATE if old else None
    if old:
        cyl((2.48, TY, 0), (4.30, TY, 0), .104, .092, 8, "barrel", gun + ", barrel of one piece", only=EARLY)
        cyl((4.30, TY, 0), (6.14, TY, 0), .092, .066, 8, "barrel", only=EARLY)
        cyl((6.12, TY, 0), (6.27, TY, 0), .082, .084, 8, "brake", "Muzzle brake", only=EARLY)
        cyl((6.27, TY, 0), (6.45, TY, 0), .086, .140, 8, "brake", only=EARLY)
        cyl((6.45, TY, 0), (6.48, TY, 0), .140, .132, 8, "brake", only=EARLY)
        cyl((6.60, TY, 0), (6.66, TY, 0), .120, .120, 8, "brake", only=EARLY)
        cyl((6.66, TY, 0), (6.71, TY, 0), .116, .092, 8, "brake", only=EARLY)
        for t in LR:
            side([(6.47, TY + t * .092 - .02), (6.61, TY + t * .092 - .02), (6.61, TY + t * .092 + .02), (6.47, TY + t * .092 + .02)], -.06, .06, "brake", only=EARLY)
        box(6.46, 6.62, TY - .075, TY + .075, -.012, .012, "hole", only=EARLY)
    cyl((2.48, TY, 0), (3.47, TY, 0), .112, .110, 8, "barrel", gun + ", barrel of two pieces", only=newer)
    cyl((3.47, TY, 0), (4.90, TY, 0), .083, .076, 8, "barrel", only=newer)
    cyl((4.90, TY, 0), (6.18, TY, 0), .076, .065, 8, "barrel", only=newer)
    light_brake(tank, 6.31, TY, newer)
    # ------------------------------------------------------------------ bow machine gun
    tank.section("gunModel")
    bow_gun(tank, mg)
    pintle = aa_mount(tank, CX, top + .02, CZ)

    # ------------------------------------------------------------------ running gear: nine axles, the wheels overlap
    for name, s in zip(("leftTrackWheelModels", "rightTrackWheelModels"), LR):
        tank.section(name)

        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for i, x in enumerate(AX):
            c = (x, WY)
            if i % 2:
                steel_wheel(tank, s, c, 1.27, 1.35, 12, note="Steel wheels, inner pairs")
                steel_wheel(tank, s, c, 1.14, 1.22, 8, "steelwheel2")
            else:
                steel_wheel(tank, s, c, 1.55, 1.63, 16, note="Steel wheels, outer pairs")
                steel_wheel(tank, s, c, 1.42, 1.50, 8, "steelwheel2")
        w(SP, 1.575, 1.615, SR, SR, 16, "sprocket", "Sprocket", face=s)
        w(SP, 1.16, 1.20, SR, SR, 12, "sprocket")
        w(SP, 1.20, 1.575, .30, .30, 8, "dark")
        w(SP, 1.615, 1.665, .15, .11, 8, "hub2")
        w(ID, 1.50, 1.56, IR, IR, 12, "idler", "Idler", face=s)
        w(ID, 1.21, 1.27, IR, IR, 12, "idler")
        w(ID, 1.27, 1.59, .09, .08, 6, "hub")
    tank.section("fancyTrackModel")
    track_link(tank, 6.4, 2.24)  # the horns run between the two discs of a pair

    return SimpleNamespace(kind=kind, tank=tank, parts=tank.parts(), pintle=pintle, mg=mg, cupola=(CX, top, CZ), hull=SimpleNamespace(on=on, out=out, up=up, wide=wide, front=front, rear=rear),
                           flank=flank, ring=ring, states=(EARLY, LATE) if old else (LATE, LAST), links=lambda: tank.links(TR, PITCH, TZ))


if __name__ == "__main__":
    P = np.array(TR + TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m")
    for k in "ph":
        p = build(k)
        print("==", k)
        p.tank.report(ignore=("rod",))
        print("links per side", round(len(p.links()) / len(p.tank.sections["fancyTrackModel"]) / 2, 1), {s: len(p.tank.scene(variant=s)) for s in p.states})
