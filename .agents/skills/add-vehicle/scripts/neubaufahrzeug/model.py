"""Neubaufahrzeug in metres: x forward from the turret axis, y above the ground, z to the right.

build("k") has the turret of Krupp, whose two guns lie side by side, build("r") the one of Rheinmetall with one gun above the other. Both stand on the same hull
with the two small turrets, which belong to seat guns of their own: a part that only traverses and the machine gun, which also pitches.
The numbers of this file count x from the middle of the hull. build() moves everything to the turret axis at the end.
Run this file to print the box count, size and links of both.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.append(str(Path(__file__).resolve().parents[1] / "panzer_i"))
from parts import LR, Tank, unit

KINDS = "kr"
EARLY, AERIAL, LATER = "early", "aerial", "later"  # states: No. 2 with the Krupp turret, No. 1 with its first aerial, all without these parts
X0 = .51  # turret axis
PITCH = 1.92  # length of a track link in units, 120 mm
TZ, TH = 1.19, .019  # middle of the track, half of the height of a link
HW, DECK = .97, 1.565  # half width of the hull, height of its deck
WR, WY = .185, .223
ROAD = [2.11, 1.60, 1.12, .61, .125, -.38, -.87, -1.38, -1.875, -2.38]
LEAD = (2.63, .536)  # the first wheel, which helps the track over obstacles
IDLER, IR = (2.93, 1.105), .345
SPROCKET, SR = (-3.02, .63), .395
ROLLERS, RR = [(1.622, 1.26), (.50, 1.179), (-.816, 1.087), (-1.864, 1.05)], .132
GUARD = [(-3.42, 1.03), (-3.20, 1.17), (-2.90, 1.25), (-2.0, 1.31), (-.8, 1.385), (.5, 1.48), (1.2, 1.53), (2.2, 1.53), (2.5, 1.49), (3.0, 1.50), (3.20, 1.43), (3.35, 1.28), (3.45, 1.03)]
SMALL = {"frontTurret": (2.05, .50, "FrontTurret", 0), "rearTurret": (-1.03, -.71, "RearTurret", 180)}  # axis, seat gun, where it looks at rest
MGY = 1.785  # height of the machine guns of the small turrets


class Neubaufahrzeug(Tank):
    """Shows the small turrets the way they look at rest. In the class both are written looking forward, as the seat turns them."""

    def scene(self, links=(), open_hatches=False, variant=None, attached=()):
        import copy
        parts = []
        for p in super().scene(links, open_hatches, variant, attached):
            name = next((k for k in SMALL if p.sec in (k + "Model", k + "GunModel")), None)
            if name and SMALL[name][3]:
                axis = np.array((SMALL[name][0] - X0, 0, SMALL[name][1])) * self.U
                p = copy.copy(p)
                p.P = axis + (p.P - axis) * (-1, 1, -1)
            parts.append(p)
        return parts


def belt():
    """The path of the track: from the idler in front over the first wheel and the ground to the drive sprocket, and back over the return rollers."""
    def tangent(a, ra, b, rb):
        """Angle of the normal of the run from wheel a to wheel b, both of which lie to the right of it."""
        d = np.array(b) - a
        return np.arctan2(d[1], d[0]) + np.pi / 2 - np.arcsin((rb - ra) / np.hypot(*d))

    wheels = [(IDLER, IR + TH), (LEAD, WR + TH), ((ROAD[0], WY), WR + TH), ((ROAD[-1], WY), WR + TH), (SPROCKET, SR + TH)]
    top = [(x, y + RR + TH) for x, y in ROLLERS]
    angles = [tangent(*a, *b) for a, b in zip(wheels, wheels[1:])]
    angles = [tangent(top[0], 0, *wheels[0])] + angles + [tangent(*wheels[-1], top[-1], 0)]
    path = []
    for (c, r), a0, a1 in zip(wheels, angles, angles[1:]):
        turn = (a0 - a1) % (2 * np.pi)
        n = max(2, int(np.ceil(np.degrees(turn) / 18)) + 1)
        path += [(c[0] + r * np.cos(a), c[1] + r * np.sin(a)) for a in np.linspace(a0, a0 - turn, n)]
    for a, b in zip(top[::-1], top[-2::-1]):
        path += [a, ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - .012)]
    return path + [top[0]]


def guard(x):
    """Height of the track guard."""
    return float(np.interp(x, *zip(*GUARD)))


def build(kind):
    """The model with one of the turrets and all that the paint and the class need to know of it."""
    tank = Neubaufahrzeug(units=16., ground=-10.)
    for k in SMALL:
        tank.sections[k + "Model"], tank.sections[k + "GunModel"] = [], []
    hull(tank)
    running_gear(tank)
    fittings(tank)
    for k, (x, z, *_) in SMALL.items():
        small_turret(tank, k, x, z, None if kind == "r" else EARLY)
    import turrets
    extra = (turrets.krupp if kind == "k" else turrets.rheinmetall)(tank)
    tank.shift(-X0)
    path = [(x - X0, y) for x, y in belt()]
    extra = {k: (v[0] - X0, *v[1:]) for k, v in extra.items()}
    return SimpleNamespace(kind=kind, tank=tank, parts=tank.parts(), TR=path, PITCH=PITCH, TZ=TZ, **extra, links=lambda: tank.links(path, PITCH, TZ),
                           small={k: (x - X0, MGY, z, gun) for k, (x, z, gun, _) in SMALL.items()})


def hull(tank):
    box, sbox, side, sside, hexa, slab, rod, cyl, plan = (getattr(tank, k) for k in ("box", "sbox", "side", "sside", "hexa", "slab", "rod", "cyl", "plan"))
    box(-2.2, 2.2, .44, 1.36, -HW, HW, "lower", "Lower hull")
    side([(2.2, .44), (2.27, .44), (3.04, 1.11), (2.2, 1.11)], -HW, HW, "paint", "Nose")
    side([(2.2, 1.11), (3.04, 1.11), (2.93, 1.21), (2.2, 1.365)], -HW, HW, "paint", "Nose")
    side([(-3.10, .44), (-2.2, .44), (-2.2, .73), (-3.36, .73)], -HW, HW, "lower", "Tail")
    side([(-3.36, .73), (-2.2, .73), (-2.2, DECK), (-3.27, 1.31)], -HW, HW, "paint", "Tail")
    box(-2.2, 2.0, 1.36, DECK, -HW, HW, "paint", "Deck")
    side([(2.0, 1.36), (2.20, 1.36), (2.16, 1.52), (2.0, DECK)], -HW, .0, "paint", "Deck")
    box(2.0, 2.52, 1.28, DECK, .22, HW, "paint", "Deck")
    plan([(2.0, 0), (2.20, 0), (2.52, .22), (2.0, .22)], 1.33, DECK, "paint", "Deck")
    # the fixed drum below the turret, whose left side runs into the driver's compartment
    cyl((X0, DECK - .01, 0), (X0, 1.895, 0), .965, .965, 16, "paint", "Base of the turret")
    hexa([(.30, DECK, -HW), (1.49, DECK, -HW), (1.49, DECK, -.24), (.30, DECK, -.24)], [(.30, 1.895, -HW), (1.49, 1.895, -HW), (1.49, 1.895, -.335), (.30, 1.895, -.335)], "paint", "Driver's compartment")
    hexa([(1.49, 1.37, -HW), (2.19, 1.37, -HW), (2.19, 1.37, -.185), (1.49, 1.37, -.185)], [(1.49, 1.895, -HW), (2.06, 1.775, -HW), (2.06, 1.775, -.30), (1.49, 1.895, -.335)], "paint", "Driver's compartment")
    N = unit((.12, .57, 0))
    roof = lambda x, z: (x, 1.895 - (x - 1.49) * .2105, z)
    slab([roof(1.55, -.88), roof(1.99, -.88), roof(1.99, -.42), roof(1.55, -.42)], N, -.01, .022, "hatch", "Driver's hatch")
    for z in (-.78, -.52):
        rod(roof(1.56, z - .05) + N * .025, roof(1.56, z + .05) + N * .025, .035, "steel", "Hinges")
    front = [(2.19, 1.37, -.185), (2.19, 1.37, -HW), (2.06, 1.775, -HW), (2.06, 1.775, -.30)]
    tank.flap(front, -.20, .18, .17, .34, .030, "cast", "Driver's visor")
    tank.flap(front, -.17, .15, .20, .31, .050, "visor", "Driver's visor")
    sbox(-1, 1.66, 1.96, 1.63, 1.73, HW - .01, HW + .025, "visor", "Driver's side visor")
    sbox(1, .35, .69, 1.62, 1.86, .93, .99, "hatch", "Hatch in the base of the turret")
    for x in (.43, .61):
        rod((x - .04, 1.855, .99), (x + .04, 1.855, .99), .035, "steel", "Hinges")

    # engine deck
    for i, (x0, x1) in enumerate(((-2.11, -1.835), (-1.745, -1.475), (-1.385, -1.11), (-1.05, -.78))):
        box(x0, x1, DECK - .01, DECK + .065, -.095 if i < 2 else .03, .855, "plate", "Covers of the engine deck")
    slope = lambda x: 1.31 + (x + 3.27) * .2383
    top = lambda x: 1.52 + (x + 3.27) * .13
    hexa([(-3.27, slope(-3.27), -.68), (-2.62, slope(-2.62), -.68), (-2.62, slope(-2.62), .87), (-3.27, slope(-3.27), .87)],
         [(-3.25, top(-3.25), -.60), (-2.68, top(-2.68), -.60), (-2.68, top(-2.68), .79), (-3.25, top(-3.25), .79)], "paint", "Hood of the air outlet")
    hexa([(-2.62, slope(-2.62), -.68), (-2.28, slope(-2.28), .01), (-2.28, slope(-2.28), .18), (-2.62, slope(-2.62), .87)],
         [(-2.68, top(-2.68), -.60), (-2.37, top(-2.37), .05), (-2.37, top(-2.37), .14), (-2.68, top(-2.68), .79)], "paint", "Hood of the air outlet")
    box(-3.285, -3.24, 1.335, 1.49, -.58, .77, "grille", "Air outlet")
    cyl((-3.335, .97, .10), (-3.375, .965, .10), .24, .235, 12, "door", "Hatch in the tail")
    for z in (-.02, .20):
        rod((-3.385, .80, z - .05), (-3.385, .80, z + .05), .035, "steel", "Hinges")

    # track guards, raised where the track runs
    for s in LR:
        for i, ((xa, ya), (xb, yb)) in enumerate(zip(GUARD, GUARD[1:])):
            sside(s, [(xa, ya - .016), (xb, yb - .016), (xb, yb), (xa, ya)], HW, 1.51, "guard", "Track guards")
            if 1 < i < 9:
                sside(s, [(xa, ya - .065), (xb, yb - .065), (xb, yb - .016), (xa, ya - .016)], 1.497, 1.51, "guard")
        # front corner of the guards, pulled down behind the hull
        sside(s, [(2.93, 1.21), (3.06, 1.21), (3.06, 1.48), (2.93, 1.49)], HW, HW + .015, "guard", "Inner sheets of the guards")


def running_gear(tank):
    sbox, sside, hexa, rod, cyl = (getattr(tank, k) for k in ("sbox", "sside", "hexa", "rod", "cyl"))
    # side armour in front of the springs. Its upper edge leans to the hull and leaves room for the return rollers
    spans = [(-2.34, -2.02, .92, 1.02), (-1.71, -.97, .95, 1.08), (-.65, .34, 1.04, 1.175), (.66, 1.46, 1.125, 1.235), (1.785, 2.43, 1.23, 1.35)]
    for s in LR:
        for x0, x1, a, b in spans:
            sbox(s, x0, x1, .445, a, 1.395, 1.42, "skirt", "Side armour")
            q = [(x0 + (.10 if x0 < -2 else 0), a), (x1, a)]
            hexa([(x0, a - .02, s * 1.395), (x1, a - .02, s * 1.395), (x1, a, s * 1.42), (x0, a, s * 1.42)],
                 [(x0, b - .02, s * 1.30), (x1, b - .02, s * 1.30), (x1, b, s * 1.32), (x0, b, s * 1.32)], "skirt", "Side armour")
        for (_, x0, *_), (x1, *_) in zip(spans, spans[1:]):
            sbox(s, x0, x1, .445, .68 if x0 < -1 else .74 if x0 < 0 else .83 if x0 < 1 else .91, 1.395, 1.42, "skirt", "Side armour")
        sbox(s, -2.34, 2.43, .445, .47, HW, 1.395, "dark", "Floor of the spring housing")
        sbox(s, 2.415, 2.43, .47, 1.33, HW, 1.395, "skirt", "Side armour")
        sside(s, [(-2.62, .445), (-2.34, .445), (-2.34, .92), (-2.45, .92)], 1.395, 1.42, "skirt", "Side armour")
        for x, y in ROLLERS:
            sside(s, [(x - .15, y - .20), (x + .15, y - .20), (x + .05, y + .04), (x - .05, y + .04)], 1.315, 1.345, "arm", "Brackets of the return rollers")
        for a, b in zip(ROAD[::2], ROAD[1::2]):  # two wheels on a rocker
            m = (a + b) / 2
            sside(s, [(b - .04, .17), (a + .04, .17), (a - .10, .33), (b + .10, .33)], 1.30, 1.34, "arm", "Rockers of the wheel pairs")
            sbox(s, m - .07, m + .07, .30, .47, 1.05, 1.34, "arm", "Rockers of the wheel pairs")
            sside(s, [(m + .02, .31), (m + .12, .31), (m + .30, .47), (m + .18, .47)], 1.10, 1.28, "arm", "Swing arms")
        sside(s, [(2.36, .60), (2.63, .47), (2.68, .57), (2.43, .75)], 1.30, 1.34, "arm", "Arm of the first wheel")
        sbox(s, 2.84, 3.02, 1.05, 1.16, HW, 1.05, "steel", "Axle of the idler")
    for s, name in ((1, "rightTrackWheelModels"), (-1, "leftTrackWheelModels")):
        tank.section(name)
        w = lambda c, z0, z1, r0, r1, n, mat, note=None: tank.wheel(c, s * z0, s * z1, r0, r1, n, mat, note, face=s)
        for x, y in [(x, WY) for x in ROAD] + [LEAD]:
            w((x, y), 1.075, 1.285, WR, WR, 8, "tyre", "Road wheels")
            w((x, y), 1.285, 1.315, .05, .04, 6, "hub", "Road wheels")
        w(SPROCKET, 1.27, 1.31, .435, .435, 14, "sprocket", "Drive sprocket")
        w(SPROCKET, 1.07, 1.11, .435, .435, 10, "sprocket", "Drive sprocket")
        w(SPROCKET, .96, 1.35, .13, .10, 8, "hub", "Drive sprocket")
        w(IDLER, 1.245, 1.30, IR, IR, 14, "idler", "Idler")
        w(IDLER, 1.08, 1.135, IR, IR, 10, "idler", "Idler")
        w(IDLER, .97, 1.34, .10, .08, 8, "hub", "Idler")
        for c in ROLLERS:
            w(c, 1.10, 1.30, RR, RR, 8, "roller", "Return rollers")
    tank.section("fancyTrackModel")
    tank.link((-.90, -.06, -.28, .18, -2.75, 2.75), "link", "Track link")
    tank.link((.06, .90, -.28, .18, -2.35, 2.35), "link")
    tank.link((-.35, .30, .18, .46, -2.6, 2.6), "linkbar")
    tank.link((-.35, .35, -1.15, -.24, -.22, .22), "horn", "Guide horn")


def fittings(tank):
    """Silencers, lamps, tools and hooks."""
    box, sbox, rod, cyl, plan = (getattr(tank, k) for k in ("box", "sbox", "rod", "cyl", "plan"))
    tank.section("bodyModel")
    for z in (1.14, 1.36):  # two long silencers on the right track guard
        a, b = np.array((-2.66, guard(-2.66) + .135, z)), np.array((-.50, guard(-.50) + .135, z))
        cyl(a, b, .092, .092, 10, "muffler", "Silencers")
        cyl(a + (-.63, -.06, 0), a, .040, .040, 6, "exhaust", "Exhaust pipes", flame=1)
    rod((-.62, 1.60, .95), (-.62, 1.60, 1.30), .09, "exhaust", "Exhaust pipe from the engine")
    rod((-.62, 1.53, .93), (-.62, 1.63, .93), .09, "exhaust")
    rod((-1.10, guard(-1.1) + .245, 1.02), (-1.10, guard(-1.1) + .245, 1.47), .04, "steel", "Strap of the silencers", h=.015)
    # spare links
    for x, n, s in ((.06, 2, 1), (1.19, 4, 1), (-.07, 3, -1)):
        L = n * .13
        rod((x - L / 2, guard(x - L / 2) + .03, s * 1.18), (x + L / 2, guard(x + L / 2) + .03, s * 1.18), .34, "spare", "Spare links", h=.05, row=n)
    # left guard: jack, fire extinguisher, axe, crowbar, block; right guard: spade and crowbar
    on = lambda x, z, h=.03: (x, guard(x) + h, z)
    rod(on(-1.22, -1.28, .07), on(-.48, -1.24, .07), .08, "steel", "Jack")
    rod(on(-1.20, -1.36, .05), on(-1.20, -1.18, .05), .10, "steel", "Jack")
    cyl(on(-1.80, -1.35, .07), on(-1.42, -1.35, .07), .065, .065, 8, "bottle", "Fire extinguisher")
    rod(on(-2.56, -1.05, .10), on(-1.34, -1.05, .10), .032, "wood", "Cleaning rods")
    rod(on(-2.50, -1.10, .06), on(-1.60, -1.10, .06), .045, "wood", "Cleaning rods")
    box(-2.92, -2.60, guard(-2.75) - .01, guard(-2.75) + .11, -1.44, -1.06, "bin", "Tool box")
    rod(on(2.10, -1.40), on(2.72, -1.40), .03, "wood", "Axe")
    rod(on(2.68, -1.44), on(2.68, -1.28), .09, "steel", "Axe", h=.03)
    rod(on(2.22, -1.07), on(2.74, -1.07), .03, "steel", "Crowbar")
    rod(on(.80, -1.37), on(1.50, -1.37), .03, "steel", "Crowbar")
    rod(on(2.10, 1.22), on(2.72, 1.22), .03, "wood", "Spade")
    plan([(1.88, 1.13), (2.10, 1.15), (2.10, 1.29), (1.88, 1.31)], 1.535, 1.56, "steel", "Spade")
    rod(on(1.70, 1.07), on(2.72, 1.07), .028, "steel", "Crowbar")
    for x, z in ((.55, -1.13), (1.02, -1.13), (.43, 1.19)):
        for t in (-.11, .11):
            rod(on(x + t, z - .05, .025), on(x + t, z + .06, .025), .035, "steel", "Shackles")
        rod(on(x - .11, z + .06, .025), on(x + .11, z - .05, .025), .035, "steel")
    # lamps and horn
    rod((2.36, 1.32, -.09), (2.36, 1.40, -.09), .04, "paint", "Headlight")
    cyl((2.27, 1.445, -.09), (2.36, 1.445, -.09), .06, .115, 8, "lamp", "Headlight")
    cyl((2.36, 1.445, -.09), (2.41, 1.445, -.09), .115, .09, 8, "lamp")  # closed cover
    rod((2.38, 1.50, -1.23), (2.38, 1.60, -1.23), .03, "paint", "Driving light")
    cyl((2.28, 1.635, -1.23), (2.48, 1.635, -1.23), .05, .065, 8, "notek", "Driving light")
    cyl((-3.335, 1.24, -.745), (-3.375, 1.235, -.745), .05, .05, 8, "lamp", "Tail lamp")
    for z in LR:
        cyl((.76, 1.74, z * .95), (.76, 1.74, z * 1.06), .03, .04, 6, "lamp", "Side lamps")
        tank.eye((2.53, .66, z * .78 - .08), (2.53, .66, z * .78 + .08), (.05, -.20, 0), .035)
        tank.eye((-3.27, .64, z * .80 - .08), (-3.27, .64, z * .80 + .08), (-.05, -.22, 0), .035)


def small_turret(tank, name, x, z, state):
    """One of the two machine gun turrets, which were made after the one of the Panzer I. It looks forward here.

    state: the paint that shows the second pair of visors, which the two tanks of mild steel had.
    """
    tank.section(name + "Model")
    B, T, tx, tz = DECK + .03, 1.985, x, z
    tank.cyl((x, DECK - .005, z), (x, B, z), .46, .46, 12, "dark", "Ring of the small turret")
    # base: x, half width; roof: x, half width
    half = [(.53, .40, .50, .36), (.18, .478, .16, .39), (-.17, .465, -.15, .365), (-.39, .34, -.33, .265), (-.53, .12, -.45, .09)]
    top = lambda u: T - max(0., u - .16) * .06
    for (x0, w0, u0, v0), (x1, w1, u1, v1) in zip(half, half[1:]):
        q = [(x0, B, w0), (x1, B, w1), (u1, top(u1), v1), (u0, top(u0), v0)]
        tank.hexa([(a + x, b, -c + z) for a, b, c in q], [(a + x, b, c + z) for a, b, c in q], "paint", "Small turret", tw=1)
    for s in LR:  # cheeks that hold the mantlet
        tank.side([(x + .50, B + .01), (x + .58, B + .03), (x + .56, T - .03), (x + .48, T - .01)], *sorted((z + s * .36, z + s * .40)), "paint", "Cheeks")
        y0, y1, w = 1.76, 1.86, lambda y: .478 - (y - B) * .088 / (T - B)
        tank.hexa([(x + a, y, z + s * (w(y) - .02)) for a, y in ((.0, y0), (.24, y0), (.24, y1), (.0, y1))], [(x + a, y, z + s * (w(y) + .025)) for a, y in ((.0, y0), (.24, y0), (.24, y1), (.0, y1))], "visor", "Visors")
        tank.hexa([(x + a, y, z + s * (w(y) - .035)) for a, y in ((-.24, y0), (-.09, y0), (-.09, y1), (-.24, y1))],
                  [(x + a, y, z + s * (w(y) + .018)) for a, y in ((-.24, y0), (-.09, y0), (-.09, y1), (-.24, y1))], "visor", "Visors", only=state)
    tank.box(x - .34, x + .20, T - .01, T + .018, z - .20, z + .20, "hatch", "Hatch of the small turret")
    for t in (-.12, .12):
        tank.rod((x + .21, T + .015, z + t - .04), (x + .21, T + .015, z + t + .04), .03, "steel", "Hinges")
    R, c = .165, (x + .49, MGY)  # the drum stays as it is when the gun pitches: it is round
    arc = [(c[0] + R * np.cos(a), c[1] + R * np.sin(a)) for a in np.radians((-76, -38, 0, 38, 76))]
    for a, b in zip(arc, arc[1:]):
        tank.side([(x + .46, a[1]), a, b, (x + .46, b[1])], z - .36, z + .36, "mantlet", "Mantlet of the small turret")
    for p in tank.sections[name + "Model"]:
        p.small = name
    tank.section(name + "GunModel")
    m = np.array((x + .49 + R, MGY, z + .15))
    tank.cyl(m - (.03, 0, 0), m + (.035, 0, 0), .055, .04, 8, "mantlet", "Ball of the machine gun")
    tank.cyl(m, (x + .90, MGY, z + .15), .021, .021, 6, "jacket", "Machine gun")
    tank.cyl((x + .90, MGY, z + .15), (x + 1.0, MGY, z + .15), .014, .022, 6, "gun", "Machine gun", muzzle=1)


if __name__ == "__main__":
    for k in sys.argv[1] if len(sys.argv) > 1 else KINDS:
        p = build(k)
        P = np.array(p.TR + p.TR[:1])
        print("==", k, "track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m")
        p.tank.report(ignore=("rod",))
        print("links per side", round(len(p.links()) / len(p.tank.sections["fancyTrackModel"]) / 2, 1))
