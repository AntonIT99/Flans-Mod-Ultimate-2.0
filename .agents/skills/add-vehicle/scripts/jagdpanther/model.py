"""Jagdpanther Ausf. G1 and G2, built from the Panther Ausf. G and A.

build(kind) loads a fresh Panther Ausf. G, whose straight sides the Jagdpanther shares, takes off turret and front superstructure and sets the casemate
on it. Same coordinates as the Panther: x forward from the axis its turret had, y above the ground, z to the right. Casemate, mantlet and fittings were
measured on reference meshes and checked against published dimensions. Run this file to print the box count and size of both versions.

    g1  engine deck of the Panther Ausf. A
        EARLY (spring 1944)   barrel of one piece, heavy muzzle brake, smooth collar, two periscopes for the driver, two exhaust pipes
        SUMMER (1944)         barrel of two pieces, light muzzle brake, one periscope, two more pipes at the left exhaust
        AUTUMN (1944)         collar fixed from outside with bolts, sockets for the jib on the roof
    g2  engine deck of the Panther Ausf. G, from December 1944: flame reducers, fan tower, collar thicker at the foot, tools at the rear
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from cat_parts import ball_mount, bow_gun, fan, light_brake, unit


def load(name, folder, file="model"):
    """A fresh copy of a module of another vehicle, as all of them have the same names."""
    spec = importlib.util.spec_from_file_location(name, HERE.parent / folder / f"{file}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


BASE = load("panther_model", "panther")
LR, PITCH, TR, TZ, AX, WY, PLATES, LATE = (getattr(BASE, k) for k in ("LR", "PITCH", "TR", "TZ", "AX", "WY", "PLATES", "LATE"))
EARLY, SUMMER, AUTUMN = "early", "summer", "autumn"
STATES = {"g1": (EARLY, SUMMER, AUTUMN), "g2": (LATE,)}
TX, TY, GZ = 1.50, 1.94, .05  # trunnions; the gun sits a little right of the middle
MUZZLE = 6.40
DECK = 1.87
# roof of the casemate: front edge, rear edge; foot of the rear wall
FX, FY, BX, BY, WX = 1.335, 2.375, -.97, 2.525, -1.37
DROPPED = {"Superstructure", "Ball mount of the bow MG", "Hatches of driver and radio operator", "Periscopes", "Periscope of the driver, turns", "Travel lock", "Aerial"}
SIDE_TOOLS = {"Cleaning rods", "Tool box", "Coil of cable", "Fire extinguisher", "Crank", "Crowbar", "Bolt cutter", "Spade, axe and hammer"}
RUNNING = ("leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel", "leftPlates", "rightPlates")


def metres(p):
    return (p.P - (0, -10, 0)) / 16


def strip(t, dropped):
    """Takes off turret, gun and the front of the superstructure."""
    for k, members in t.sections.items():
        keep, note = [], None
        for p in members:
            note = p.note or note  # later boxes of a group have no note of their own
            p.note = note
            if k in RUNNING or k == "bodyModel" and note not in dropped:
                keep.append(p)
        members[:] = keep
    t.sections["bodyDoorCloseModel"], t.sections["bodyDoorOpenModel"] = [], []
    t.sections.pop("mountModel", None)


def build(kind):
    old = kind == "g1"
    h = BASE.build("g")
    t, hull = h.tank, h.hull
    add, P8, box, side, plan, rod, cyl = t.add, t.corners, t.box, t.side, t.plan, t.rod, t.cyl
    body = t.sections["bodyModel"]
    strip(t, DROPPED if old else DROPPED | SIDE_TOOLS)
    exhausts = {"Armoured covers of the exhausts", "Exhaust pipes", "Flame reducers", "Pipes of the cooling air"}
    fans = {"Fan with the tower of the crew heater", "Fans"}
    body[:] = [p for p in body if not (p.note in exhausts if old else p.only == BASE.EARLY) and not (old and p.note in fans)]
    for p in body:
        p.only = None
    if old:  # rear of the Panther Ausf. A: pipes without flame reducers, at the left one two more for the cooling air, and two equal fans
        a = BASE.build("a").tank
        strip(a, DROPPED)
        for p in a.sections["bodyModel"]:
            if p.note in exhausts:
                p.only = (SUMMER, AUTUMN) if p.note == "Pipes of the cooling air" else None
                body.append(p)
        t.section("bodyModel")
        for s in LR:
            fan(t, -2.16, DECK, s * .88)
    for p in body:
        q = metres(p)
        if p.note == "Engine compartment":  # ends at the rear wall of the casemate
            front = np.isclose(q[:, 0], -1.20)
            p.P[front, 0] = [16 * (WX - (DECK - y) * (BX - WX) / (BY - DECK)) for y in q[front, 1]]
        elif p.note == "Air intakes" and q[:, 0].max() > -1.5:
            p.P[:, 0] = np.interp(p.P[:, 0], (-1.606 * 16, -1.245 * 16), (-1.64 * 16, -1.395 * 16))

    front = casemate(t, h, kind)
    roof(t, kind, front)
    rear_wall(t, hull)
    gun(t, kind, front)
    cables(t, hull, old)
    states = STATES[kind]
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), links=h.links, mg=front.mg, trunnion=(TX, TY), muzzle=MUZZLE, hull=hull, front=front, states=states, base=h)


def casemate(t, h, kind):
    """One sloped plate in front, the sides of the hull drawn up to the roof, a rear wall with a hatch."""
    t.section("bodyModel")
    add, P8, rod, cyl, side = t.add, t.corners, t.rod, t.cyl, t.side
    wide = h.hull.wide
    glacis = lambda y: 2.04 + (1.87 - y) / .712
    foot = lambda y: WX - (DECK - y) * (BX - WX) / (BY - DECK)
    q = [(foot(1.43), 1.43), (glacis(1.43), 1.43), (FX, FY), (BX, BY)]
    add(P8([(x, y, -wide(y)) for x, y in q] + [(x, y, wide(y)) for x, y in q], "paint"), "Casemate")
    N = unit((.712, 1, 0))
    top = lambda x: FY + (x - FX) * (BY - FY) / (BX - FX)
    at = lambda y, z, o=0.: np.array((glacis(y), y, z)) + N * o
    mg = ball_mount(t, at(1.915, .89, -.03), N)
    t.section("gunModel")
    bow_gun(t, mg)
    t.section("bodyModel")
    # driver's periscope: a slit in the front plate; the second one of the first tanks was given up
    for z, only in ((-.63, None), (-.90, EARLY)) if kind == "g1" else ((-.63, None),):
        q = [at(1.875, z - .125), at(1.875, z + .125), at(1.965, z + .125), at(1.965, z - .125)]
        add(P8([p - N * .02 for p in q] + [p + N * .022 for p in q], "slit"), "Driver's periscopes", only=only)
    return SimpleNamespace(at=at, N=N, top=top, glacis=glacis, mg=mg, wide=wide, foot=foot)


def roof(t, kind, f):
    """Periscopes, hatches, fan and the slot of the gun sight. All heights follow the slope of the roof."""
    old = kind == "g1"
    add, P8, box, rod, cyl, plan = t.add, t.corners, t.box, t.rod, t.cyl, t.plan
    K = unit((-(BY - FY) / (BX - FX), 1, 0))  # normal of the roof
    at = lambda x, z, o=0.: np.array((x, f.top(x), z)) + K * o
    disc = lambda x, z, r0, r1, a, b, n, mat, note=None, **e: cyl(at(x, z, a), at(x, z, b), r0, r1, n, mat, note, **e)

    def block(x0, x1, z0, z1, h, mat, note=None, **e):
        q = [(x0, z0), (x1, z0), (x1, z1), (x0, z1)]
        return add(P8([at(x, z, -.01) for x, z in q] + [at(x, z, h) for x, z in q], mat), note, **e)

    t.section("bodyModel")
    disc(.98, .62, .305, .27, -.01, .045, 12, "cast", "Turning periscope of the commander")
    block(.905, .995, .51, .73, .15, "periscope")
    block(1.03, 1.17, .56, .70, .065, "cast")
    disc(-.71, .60, .215, .205, -.01, .02, 12, "cast", "Turning periscope of the loader")
    block(-.735, -.64, .49, .71, .125, "periscope")
    block(.51, .735, .81, .905, .09, "sidescope", "Fixed periscopes")
    block(-.15, .08, -.875, -.78, .09, "sidescope")
    disc(-.29, .05, .195, .17, -.01, .07, 12, "cast", "Fan")
    disc(-.29, .05, .175, .175, .085, .115, 12, "paint", flat=1)
    disc(-.29, .05, .10, .10, .06, .09, 6, "dark")
    disc(.43, -.64, .15, .06, -.01, .05, 8, "cast", "Cover of the spare port")
    d = (1.14, .09) if old else (-.08, .77)
    disc(*d, .165, .155, -.01, .025, 10, "cast", "Close defence weapon", flat=1)
    if old:
        block(.27, .33, -.30, -.24, .03, "steel", "Sockets of the jib", only=AUTUMN)
    for x, z in ((-.50, -.02), (-.19, -.30), (-.19, -.75)) if old else ((-.65, .24), (-.50, -.02), (.57, -.76)):
        disc(x, z, .035, .035, -.01, .03, 6, "steel", "Sockets of the jib", only=AUTUMN if old else None)
    # slot of the gun sight, curved about the axis of the gun, under its sliding cover
    ring = lambda r, a: (TX - r * np.cos(np.radians(a)), GZ - r * np.sin(np.radians(a)))
    C = lambda r, a: at(*ring(r, a), 0)
    for a, b in zip((-16, 8, 32), (8, 32, 56)):
        for r0, r1, h0, h1, mat in ((.60, .92, -.01, .020, "slide"), (.545, .60, -.01, .045, "rail")):
            q = [C(r0, a), C(r0, b), C(r1, b), C(r1, a)]
            add(P8([p + K * h0 for p in q] + [p + K * h1 for p in q], mat), "Sliding cover of the gun sight")
    box(.755, .86, f.top(.8), f.top(.8) + .10, -.52, -.43, "cast", "Head of the gun sight")
    box(.855, .865, f.top(.8) + .05, f.top(.8) + .085, -.505, -.445, "hole")
    # hatches: round with two leaves each
    lids = ((.38, .52, 65), (-.63, -.50, -28))
    for x, z, _ in lids:
        disc(x, z, .305, .30, -.01, .012, 12, "ringseam", "Rims of the hatches")
    t.section("bodyDoorCloseModel")
    for x, z, a in lids:
        disc(x, z, .285, .28, .008, .035, 12, "roundhatch", "Hatch covers, closed", flat=1, turn=a)
        e = np.array((np.cos(np.radians(a)), 0, np.sin(np.radians(a))))
        for s in LR:
            rod(at(x, z, .045) + e * s * .16, at(x, z, .035) + e * s * .36, .11, "cast", "Hinges of the hatches", h=.035)
    t.section("bodyDoorOpenModel")
    for x, z, a in lids:
        disc(x, z, .285, .285, .008, .016, 12, "hole", "Open hatches")
        e, c = np.array((np.cos(np.radians(a)), 0, np.sin(np.radians(a)))), np.array((-np.sin(np.radians(a)), 0, np.cos(np.radians(a))))
        for s in LR:  # the leaves stand on their hinges
            q = [at(x, z, 0) + e * s * (.30 + o) + c * w for o, w in ((0, -.27), (0, .27), (.03, .27), (.03, -.27))]
            add(P8([p + K * .02 for p in q] + [p + K * .27 - c * np.sign((p - at(x, z, 0)) @ c) * .09 for p in q], "leafhatch"), "Hatch covers, open")
    t.section("bodyModel")


def rear_wall(t, hull):
    """Large hatch through which the gun was loaded and removed, port for spent cases, aerial."""
    add, P8, box, rod, cyl = t.add, t.corners, t.box, t.rod, t.cyl
    W = unit((-(BY - DECK), BX - WX, 0))  # normal of the rear wall
    at = lambda y, z, o=0.: np.array((WX + (y - DECK) * (BX - WX) / (BY - DECK), y, z)) + W * o
    up = unit((BX - WX, BY - DECK, 0))

    def plate(y0, y1, z0, z1, a, b, mat, note=None, cut=0., **e):
        q = [at(y0, z0), at(y0, z1), at(y1, z1 - cut), at(y1, z0 + cut)]
        return add(P8([p + W * a for p in q] + [p + W * b for p in q], mat), note, **e)

    t.section("bodyModel")
    plate(1.90, 2.40, -.35, .35, -.01, .010, "ringseam", "Frame of the rear hatch")
    plate(2.40, 2.48, -.35, .35, -.01, .010, "ringseam", cut=.05)
    rod(at(1.93, -.46, .035), at(1.93, .48, .035), .05, "steel", "Hinge of the rear hatch")
    cyl(at(2.06, .66, -.01), at(2.06, .66, .03), .135, .13, 10, "cast", "Port for spent cases", flat=1)
    rod(at(2.06, .78, .03), at(2.06, .88, .03), .07, "steel", up=W, h=.04)
    box(-1.10, -1.0, 2.31, 2.46, .73, .87, "cast", "Aerial")
    cyl((-1.06, 2.46, .80), (-1.06, 2.53, .80), .04, .03, 6, "steel")
    rod((-1.06, 2.52, .80), (-1.06, 4.52, .80), .02, "rod")
    t.section("bodyDoorCloseModel")
    plate(1.93, 2.38, -.32, .32, .005, .035, "reardoor", "Rear hatch, closed")
    plate(2.38, 2.46, -.32, .32, .005, .035, "reardoor", cut=.05)
    plate(1.90, 2.06, -.19, .19, .03, .055, "cast", "Hinge plate")
    rod(at(2.28, .0, .05), at(2.42, .0, .05), .03, "steel", "Handle", h=.03)
    t.section("bodyDoorOpenModel")  # falls back on the engine deck
    plate(1.93, 2.46, -.32, .32, .004, .012, "hole", "Opening in the rear wall")
    box(-1.97, -1.42, DECK + .06, DECK + .09, -.32, .32, "reardoor", "Rear hatch, folded down")
    t.section("bodyModel")
    for s in LR:  # lifting eyes on the sides
        for x, y in ((-1.10, 2.0), (-.2, 2.0), (.7, 2.0)):
            p = hull.on(x, y, s, .02)
            rod(p - (.035, 0, 0), p + (.035, 0, 0), .025, "steel", "Eyes on the sides", h=.05)


def cables(t, hull, old):
    """Towing cables with their eyes, and on the last vehicles the tools, which moved from the sides to the rear."""
    rod, box, on, out = t.rod, t.box, hull.on, hull.out
    t.section("bodyModel")

    def cable(points, note):
        for a, b in zip(points, points[1:]):
            rod(a, b, .035, "cable", note)

    if old:
        for s, p in ((1, [(-1.05, 1.925, .035), (.3, 1.905, .035), (1.3, 1.90, .035), (1.95, 1.79, .035)]),
                     (-1, [(-3.14, 1.80, .10), (-1.75, 1.82, .11), (-1.10, 1.90, .06), (.3, 1.905, .035), (1.15, 1.90, .035)])):
            cable([on(x, y, s, o) for x, y, o in p], "Towing cables")
            (x, y, o), (a, b, c) = p[-1], p[0]
            rod(on(x, y, s, o), on(x + .16, y - .02, s, o), .09, "steel", up=out(s), h=.04)
            rod(on(a - .14, b - .01, s, c), on(a, b, s, c), .09, "steel", up=out(s), h=.04)
        return
    cable([(-2.55, DECK + .03, z) for z in (-1.10, 1.10)], "Towing cables")
    for s in LR:
        rod((-2.55, DECK + .03, s * 1.10), (-2.57, DECK + .03, s * 1.24), .09, "steel", h=.04)
    rod((-3.11, DECK + .03, -.58), (-3.11, DECK + .03, .46), .035, "steel", "Crowbar")
    for z in (-.33, .30):
        rod((-3.13, DECK, z), (-3.09, DECK, z), .06, "steel", h=.09)
    q = lambda x, y, o: on(x, y, 1, o)  # jack block on the right side
    t.add(t.corners([q(x, y, .005) for x, y in ((-1.08, 1.56), (-.58, 1.56), (-.58, 1.84), (-1.08, 1.84))] + [q(x, y, .14) for x, y in ((-1.08, 1.56), (-.58, 1.56), (-.58, 1.84), (-1.08, 1.84))], "wood"), "Jack block")
    for x in (-.98, -.68):
        rod(q(x, 1.53, .15), q(x, 1.87, .15), .04, "steel", up=out(1), h=.02)
    # on the rear wall: spade, fire extinguisher, axe
    wall = lambda y, z, o: np.array((WX + (y - DECK) * (BX - WX) / (BY - DECK) - o, y, z))
    rod(wall(1.95, -1.12, .05), wall(2.28, -.62, .05), .035, "wood", "Spade and axe")
    rod(wall(1.93, -1.15, .05), wall(1.90, -1.19, .05), .16, "steel", h=.03)
    rod(wall(1.95, -.78, .05), wall(2.20, -.42, .05), .035, "wood")
    rod(wall(2.16, -.50, .06), wall(2.24, -.40, .06), .10, "steel", h=.04)
    t.cyl(wall(1.99, .50, .09), wall(2.27, .50, .09), .065, .065, 8, "tool", "Fire extinguisher", flat=1)


def gun(t, kind, f):
    """8.8 cm Pak 43/3 in the front plate: collar, pig's head mantlet and barrel."""
    old = kind == "g1"
    add, P8, cyl, rod = t.add, t.corners, t.cyl, t.rod
    N, at = f.N, f.at
    U = unit((-1, .712, 0))  # up the front plate
    later = (SUMMER, AUTUMN) if old else None
    t.section("bodyModel")
    o = at(TY, GZ)  # where the axis of the gun leaves the plate
    P = lambda u, w, h: o + U * u + (0, 0, w) + N * h

    def ring(outer, inner, heights, mat, note, only):
        """Frame of four blocks around the opening. outer, inner: lower end, upper end, half width; heights: at the foot, at the head."""
        (a0, a1, aw), (b0, b1, bw) = outer, inner
        lo, hi = heights
        for (u0, w0), (u1, w1), (u2, w2), (u3, w3), h0, h1 in (
                ((a0, -aw), (a0, aw), (b0, bw), (b0, -bw), lo, lo), ((b1, -bw), (b1, bw), (a1, aw), (a1, -aw), hi, hi),
                ((a0, aw), (a1, aw), (b1, bw), (b0, bw), lo, hi), ((a0, -aw), (b0, -bw), (b1, -bw), (a1, -aw), lo, hi)):
            us = (u0, u1, u2, u3)
            h = [h0 if u < 0 else h1 for u in us]
            # the outer edge is bevelled, the inner one stands upright
            q = [(u0, w0), (u1, w1), (u2, w2), (u3, w3)]
            edge = lambda u, w: np.array((u, w)) * (1 if abs(u) < max(abs(a0), a1) - .001 and abs(w) < aw - .001 else .93)
            add(P8([P(u, w, -.03) for u, w in q] + [P(*edge(u, w), k) for (u, w), k in zip(q, h)], mat), note, only=only, tw=1)

    if old:
        ring((-.60, .59, .53), (-.44, .46, .42), (.055, .055), "collar", "Smooth collar of the gun", (EARLY, SUMMER))
        ring((-.71, .66, .565), (-.47, .46, .42), (.085, .075), "collar", "Bolted collar of the gun", AUTUMN)
    else:
        ring((-.74, .66, .565), (-.47, .46, .42), (.135, .080), "collar", "Bolted collar of the gun, thicker at the foot", None)
    for w in (-.37, -.13, .11, .35):
        for u, h in ((-.585, .080) if old else (-.60, .130), (.56, .070)):
            p = P(u, w, h)
            rod(p - N * .01, p + N * .032, .07, "steel", "Bolts of the collar", up=U, only=AUTUMN if old else None)
    q = [P(u, w, .004) for u, w in ((-.47, -.42), (-.47, .42), (.46, .42), (.46, -.42))]
    add(P8([p - N * .02 for p in q] + q, "recess"), "Opening of the gun")

    t.section("barrelModel")
    # pig's head: widest at the back, drawn in to the sleeve; x, half width, top and foot against the axis of the gun
    head = [(1.62, .345, .385, -.24), (1.71, .35, .395, -.285), (1.86, .315, .31, -.285), (2.06, .215, .215, -.215), (2.29, .135, .16, -.13)]
    for (x0, w0, u0, d0), (x1, w1, u1, d1) in zip(head, head[1:]):
        for (k0, f0), (k1, f1) in (((0., .84), (.24, 1.)), ((.24, 1.), (.72, .97)), ((.72, .97), (1., .66))):  # chin, cheeks, rounded top
            y = lambda a, d, k: TY + d + (a - d) * k
            q = [(x0, y(u0, d0, k0), w0 * f0), (x1, y(u1, d1, k0), w1 * f0), (x1, y(u1, d1, k1), w1 * f1), (x0, y(u0, d0, k1), w0 * f1)]
            add(P8([(a, b, GZ - c) for a, b, c in q] + [(a, b, GZ + c) for a, b, c in q], "mantlet"), "Saukopf mantlet", tw=1)
    t.section("animBarrelModel")
    c = lambda a, b, r0, r1, mat="barrel", note=None, **e: cyl((a, TY, GZ), (b, TY, GZ), r0, r1, 8, mat, note, **e)
    m = MUZZLE
    if old:
        c(2.27, 3.05, .104, .100, note="8.8 cm Pak 43/3 L/71, barrel of one piece", only=EARLY)
        c(3.05, m - .57, .100, .066, only=EARLY)
        for a, b, r0, r1 in ((.59, .44, .082, .084), (.44, .26, .086, .140), (.26, .23, .140, .132), (.11, .05, .120, .120), (.05, 0, .116, .092)):
            c(m - a, m - b, r0, r1, "brake", "Muzzle brake", only=EARLY)
        for s in LR:
            y = TY + s * .092
            t.side([(m - .24, y - .02), (m - .10, y - .02), (m - .10, y + .02), (m - .24, y + .02)], GZ - .06, GZ + .06, "brake", only=EARLY)
        t.box(m - .25, m - .09, TY - .075, TY + .075, GZ - .012, GZ + .012, "hole", only=EARLY)
    c(2.27, 3.03, .112, .110, note="8.8 cm Pak 43/3 L/71, barrel of two pieces", only=later)
    c(3.03, 4.60, .083, .076, only=later)
    c(4.60, m - .53, .076, .065, only=later)
    before = len(t.sections["animBarrelModel"])
    light_brake(t, m - .40, TY, later)
    for p in t.sections["animBarrelModel"][before:]:  # the brake is drawn in the middle plane
        p.P = p.P + (0, 0, GZ * 16)
        if hasattr(p, "cen"):
            p.cen = p.cen + (0, 0, GZ * 16)


if __name__ == "__main__":
    for k in STATES:
        v = build(k)
        print("==", k)
        v.tank.report(ignore=("rod",))
        print({s: len(v.tank.scene(variant=s)) for s in v.states})
