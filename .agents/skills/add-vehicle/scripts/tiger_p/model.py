"""The Porsche Tiger and what was made of it, in metres: x forward from the middle of the hull, y above the ground, z to the right.

    vk          Pz.Kpfw. VI (P), VK 45.01 (P), the gun tank of 1942 with the first Krupp turret: low sides and a roof raised in the middle
    command     Panzerbefehlswagen VI (P), the only one, rebuilt in 1944 with 100 mm more in front
    ferdinand   Panzerjaeger Tiger (P) Ferdinand of 1943: the engines moved to the middle, a casemate behind them
    elefant     the same after the rebuilding of early 1944: bow machine gun, cupola, wider tracks

Hull and running gear are the same on all four. The turret is that of the Tiger Ausf. H1, which Krupp had designed for this tank. Run this file to print boxes, size and links.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cat_parts import LR, bow_gun, spare_links, track_path, unit
from vehicle_kit import Model, Part

KINDS = ("vk", "command", "ferdinand", "elefant")
AX = (2.185, 1.43, .528, -.227, -1.14, -1.897)  # road wheels, three bogies of two
WY, WR = .435, .35
SP, ID, SR = (3.02, .83), (-2.70, .71), .435  # toothed idler in front, sprocket at the rear
TZ, PITCH = 1.37, 2.08  # middle of the track; links of 130 mm in units
HW, SW, GW = .985, 1.49, 1.69  # half width of the lower hull, of the superstructure and over the track guards
DECK = 1.78
EARLY, LATE, TY = "EARLY", "LATE", 2.155  # the painter of the Panther asks for these; no vehicle here has more than one state
TURRET = (.97, -.04, 0)  # the H1 turret stands that far forward and lower
BACK = .08  # the casemate vehicles were measured from a point that much further forward
CACHE = {}


def script(folder, name="model"):
    """The script of a finished vehicle, loaded once."""
    if folder not in CACHE:
        spec = importlib.util.spec_from_file_location(f"{folder}_{name}", Path(__file__).resolve().parents[1] / folder / f"{name}.py")
        CACHE[folder] = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(CACHE[folder])
    return CACHE[folder]


def both(t, s, x0, x1, y0, y1, z0, z1, mat="paint", note=None, **extra):
    """A box of side s, z0 and z1 measured outwards from the middle."""
    return t.box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), mat, note, **extra)


def bolt(t, c, n, r=.036, h=.045, note="Conical bolts"):
    """Head of an armour bolt on the point c of a plate with the normal n."""
    c, n = np.array(c, float), unit(n)
    u = unit(np.cross(n, (0, 1, 0) if abs(n[1]) < .9 else (1, 0, 0)))
    v = np.cross(n, u)
    q = [c + n * d + (a * u + b * v) * k for d, k in ((-.01, r), (h, r * .5)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    t.add(t.corners(q, "bolt"), note)


def cable(t, points, z, eye=True, r=.042):
    for a, b in zip(points, points[1:]):
        t.rod((*a, z), (*b, z), r, "cable", "Towing cables")
    if eye:
        a, b = np.array(points[-1]), np.array(points[-2])
        t.rod((*a, z), (*(a + unit(a - b) * .20), z), .10, "eye", up=(0, 0, 1), h=.042)


# ------------------------------------------------------------------ hull
def hull(t, kind):
    """Lower hull, the front with its cut corners and the track guards, the same on all."""
    added = kind != "vk"
    t.section("bodyModel")
    t.side([(-2.82, .52), (2.42, .52), (2.42, 1.39), (-2.82, 1.39)], -HW, HW, note="Lower hull")
    t.side([(2.42, .52), (3.06, .52), (3.06, 1.25), (2.42, 1.39)], -HW, HW, note="Nose")
    t.side([(3.06, .52), (3.34, .765), (3.34, .78), (3.06, 1.25)], -HW, HW)
    t.side([(-2.95, .60), (-2.82, .52), (-2.82, 1.39), (-2.95, 1.33)], -HW, HW, note="Rear plate")
    # superstructure with its cut corners
    b, c = [(1.99, -SW), (2.42, -1.05), (2.42, 1.05), (1.99, SW)], [(1.99, -SW), (2.36, -1.05), (2.36, 1.05), (1.99, SW)]
    q = [(b[0][0], 1.38, b[0][1]), (b[1][0], 1.38, b[1][1]), (c[1][0], DECK, c[1][1]), (c[0][0], DECK, c[0][1])]
    q += [(b[3][0], 1.38, b[3][1]), (b[2][0], 1.38, b[2][1]), (c[2][0], DECK, c[2][1]), (c[3][0], DECK, c[3][1])]
    t.add(t.corners(q, "paint"), "Driver's plate and cut corners")
    if added:
        t.side([(2.42, 1.375), (2.525, 1.355), (2.465, DECK), (2.36, DECK)], -1.0, 1.0, "plate", "Armour bolted on the front")
        t.side([(3.34, .775), (3.415, .82), (3.165, 1.245), (3.06, 1.25)], -HW + .02, HW - .02, "plate")
        for y, zs in ((1.67, (-.85, -.55, -.14, .14, .55, .85)), (1.47, (-.85, .85))):
            for z in zs:
                bolt(t, (2.525 - (y - 1.355) * .141, y, z), (1, .14, 0))
        for y in (1.15, .92):
            for z in (-.82, -.48, -.16, .16, .48, .82):
                bolt(t, (3.415 - (y - .82) * .588, y, z), (1, .59, 0))
    for s in LR:
        n = unit((.44, 0, s * .40))
        c = np.array((2.195, 1.58, s * 1.265))
        if kind != "elefant":
            t.cyl(c - n * .03, c + n * .045, .115, .095, 8, "cast", "Round ports in the cut corners", flat=1)
        # shackles
        x = 3.415 if added else 3.28
        y = 1.05 if added else 1.10
        t.box(x - .28, x + (-.10 if added else .02), y - .05, y + .17, s * .60 - .03, s * .60 + .03, "cast", "Shackles on the nose")
        t.rod((x - .06, y + .14, s * .60), (x + .06, y - .10, s * .60), .15, "steel", up=(0, 0, 1), h=.05)
        both(t, s, -3.10, -2.93, .74, 1.0, .65, .71, "cast", "Towing eyes")
    guards(t, kind)
    bogies(t)


def guards(t, kind):
    """Track guards: a line from the front flap over the sponson floor to the rear."""
    P = [(3.44, 1.05), (3.20, 1.32), (2.38, 1.385), (1.90, 1.115), (-1.80, 1.115), (-2.55, 1.26), (-2.97, 1.30)]
    if kind in ("vk", "command"):
        P.append((-3.27, .99))
    else:
        P[0] = (3.48, 1.08)
        P[-1] = (-3.06, 1.29)
        P.append((-3.16, 1.08))
    k = .025
    for i, ((x, y), (u, v)) in enumerate(zip(P, P[1:])):
        inner = SW if i == 3 else HW
        for s in LR:
            a = [(u, v), (x, y), (x, y + k), (u, v + k)]
            t.side(a, min(s * inner, s * GW), max(s * inner, s * GW), "guard", "Track guards")
            if 0 < i < 6:
                t.side([(u, v - .045), (x, y - .045), (x, y), (u, v)], min(s * (GW - .02), s * GW), max(s * (GW - .02), s * GW), "guard")


def bogies(t):
    """Rockers of the three bogies with the longitudinal torsion bars between the wheels and the hull, and the housings of the front and rear wheels."""
    for s in LR:
        for a, b in ((0, 1), (2, 3), (4, 5)):
            m = (AX[a] + AX[b]) / 2
            t.cyl((m, .60, s * .97), (m, .60, s * 1.20), .13, .12, 8, "cast", "Bogies with torsion bars", up=(0, 1, 0))
            t.cyl((m - .33, .36, s * 1.11), (m + .33, .36, s * 1.11), .085, .085, 6, "cast", flat=1)
            t.side([(m - .17, .27), (m + .17, .27), (m + .07, .60), (m - .07, .60)], min(s * 1.03, s * 1.19), max(s * 1.03, s * 1.19), "cast")
        for c in (SP, ID):
            t.cyl((*c, s * .97), (*c, s * 1.17), .30, .26, 8, "cast", "Housings of the front and rear wheels", up=(0, 1, 0))


def running_gear(t, kind):
    for name, s in zip(("leftTrackWheelModels", "rightTrackWheelModels"), LR):
        t.section(name)

        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            t.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for x in AX:
            c = (x, WY)
            w(c, 1.425, 1.52, WR, WR, 16, "steelwheel", "Steel road wheels", r16=1)
            w(c, 1.215, 1.315, WR, WR, 10, "steelwheel2")
            w(c, 1.52, 1.585, .105, .085, 6, "hub")
        for c, note in ((SP, "Toothed idler in front"), (ID, "Sprocket at the rear")):
            w(c, 1.495, 1.525, SR, SR, 16, "sprocket", note, face=s)
            w(c, 1.215, 1.245, SR, SR, 10, "sprocket")
            w(c, 1.245, 1.495, .25, .25, 8, "dark")
            w(c, 1.525, 1.585, .225 if c is SP else .20, .19, 8, "hub2")
    t.section("fancyTrackModel")
    w = 5.1 if kind in ("command", "elefant") else 4.8

    def link(corners, mat, note=""):
        t.add(Part(corners, mat, 1), note)

    link([(-.95, -.42, -w), (.95, -.42, -w), (.80, .24, -w), (-.80, .24, -w), (-.95, -.42, w), (.95, -.42, w), (.80, .24, w), (-.80, .24, w)], "link", "Track link: plate, bar that grips the ground, guide horn between the wheel discs")
    link([(-.42, .24, -w + .2), (.42, .24, -w + .2), (.26, .66, -w + .4), (-.26, .66, -w + .4), (-.42, .24, w - .2), (.42, .24, w - .2), (.26, .66, w - .4), (-.26, .66, w - .4)], "linkbar")
    link([(-.30, -1.85, -.30), (.30, -1.85, -.30), (.65, -.4, -.42), (-.65, -.4, -.42), (-.30, -1.85, .30), (.30, -1.85, .30), (.65, -.4, .42), (-.65, -.4, .42)], "horn")


TR = track_path(SP, SR, ID, SR, AX, WY + WR + .045, .056, sag=.012)


# ------------------------------------------------------------------ the two tanks with a turret
def visor(t):
    """Driver's visor of the H1 on the left."""
    t.box(2.36, 2.49, 1.44, 1.53, -.86, -.28, note="Driver's visor")
    t.box(2.34, 2.455, 1.53, 1.555, -.74, -.40, "hole")
    t.box(2.34, 2.475, 1.555, 1.66, -.86, -.28)


def tank_hull(t, kind):
    """Superstructure, engine deck and fittings of the tanks with the engines at the rear."""
    vk = kind == "vk"
    t.section("bodyModel")
    t.side([(-1.78, 1.11), (1.99, 1.11), (1.99, DECK), (-1.78, DECK)], -SW, SW, note="Superstructure")
    t.add(t.corners([(-1.78, 1.11, -SW), (-1.78, DECK, -SW), (-1.78, DECK, SW), (-1.78, 1.11, SW), (-2.70, 1.28, -1.0), (-2.70, 1.43, -1.0), (-2.70, 1.43, 1.0), (-2.70, 1.28, 1.0)], "paint"), "Engine compartment")
    t.side([(-2.95, 1.33), (-2.70, 1.33), (-2.70, 1.43), (-2.93, 1.36)], -HW, HW)
    for s in LR:
        z0, z1 = min(s * .03, s * .93), max(s * .03, s * .93)
        t.side([(-2.93, 1.34), (-2.16, 1.60), (-2.16, 1.735), (-2.93, 1.465)], z0, z1, "grille", "Air outlets over the rear slope")
        both(t, s, -2.16, -2.12, 1.60, 1.755, .03, .93)
        # armoured air intakes along the sponsons
        a = [(-1.78, DECK, .93), (-.02, DECK, .93), (-.16, 1.89, .98), (-1.64, 1.89, .98), (-1.78, DECK, SW), (-.02, DECK, SW), (-.16, 1.89, SW - .05), (-1.64, 1.89, SW - .05)]
        t.add(t.corners([(x, y, s * z) for x, y, z in a], "paint"), "Armoured air intakes")
        both(t, s, -1.60, -.20, 1.885, 1.895, 1.01, 1.41, "grille")
        both(t, s, -1.63, -1.24, DECK - .01, DECK + .025, .30, .60, "hatch", "Hatches of the engine deck")
        both(t, s, -1.84, -1.63, DECK - .01, DECK + .045, .39, .51, "steel")
    # cables on both sides with the loop at the rear
    for s in LR:
        cable(t, [(1.72, 1.215), (.15, 1.215), (-1.55, 1.20), (-1.80, 1.27), (-1.87, 1.43), (-1.78, 1.57), (-1.62, 1.61), (-1.42, 1.52), (-1.10, 1.32), (-.75, 1.25), (1.30, 1.25)], s * (SW + .03))
        for x in (-.64, .18, 1.0):
            both(t, s, x - .018, x + .018, 1.18, 1.31, SW, SW + .065, "steel", "Holders")
    t.rod((-.35, 1.16, SW + .07), (1.66, 1.16, SW + .07), .05, "wood", "Cleaning rods")
    t.rod((-.03, 1.67, -SW - .03), (.48, 1.67, -SW - .03), .035, "wood", "Tools")
    t.box(.48, .64, 1.625, 1.715, -SW - .065, -SW, "tool")
    t.rod((.70, 1.58, -SW - .03), (1.28, 1.58, -SW - .03), .035, "wood")
    t.box(1.24, 1.48, 1.48, 1.68, -SW - .03, -SW, "tool")
    t.rod((-.05, 1.45, -SW - .025), (1.15, 1.45, -SW - .025), .04, "steel")
    # rear
    t.box(-2.17, -1.98, DECK - .18, 1.96, -1.12, -.98, "tool", "Jack")
    t.rod((-2.08, 1.93, -1.05), (-1.68, 1.93, -1.05), .055, "tool")
    t.cyl((-2.58, 1.37, -1.33), (-2.22, 1.37, -1.47), .07, .07, 6, "tool", "Fire extinguisher")
    t.box(-3.03, -2.94, .66, .84, -.07, .07, "steel", "Towing coupling")
    both(t, -1, -2.99, -2.94, 1.12, 1.20, .78, .90, "lamp2", "Tail light")
    if vk:
        t.cyl((2.36, 1.58, .63), (2.48, 1.585, .63), .20, .155, 10, "cast", "Ball mount of the bow MG")
        visor(t)
        for s in LR:
            lamp(t, (2.74, 1.60, s * 1.36), 1.41)
        for s in LR:
            spare_links(t, (-2.95, 1.10, s * .28), (0, 0, 1), (-1, 0, 0), 4, .34, .135)
            spare_links(t, (-2.95, .76, s * .28), (0, 0, 1), (-1, 0, 0), 4, .26, .135)
        t.box(-3.05, -2.99, .88, .95, -.78, .78, "steel", "Bar that holds the spare links")
        aerial(t, -1.91, DECK, 1.12)
    else:
        # the opening of the bow machine gun is closed with a welded plate
        t.side([(2.49, 1.43), (2.53, 1.425), (2.50, 1.66), (2.46, 1.66)], .46, .84, "plate", "Plate welded over the opening of the bow MG")
        t.side([(2.49, 1.48), (2.515, 1.48), (2.508, 1.53), (2.48, 1.53)], -.78, -.42, "hole", "Driver's visor with a deflector above")
        t.side([(2.47, 1.545), (2.58, 1.535), (2.575, 1.555), (2.47, 1.59)], -.84, -.36, "plate")
        for s in LR:
            lamp(t, (2.32, 1.72, s * 1.40), 1.41)
        # strips that keep splinters from the turret ring
        for s in LR:
            p = [(-.05, .98), (.90, 1.36), (1.85, 1.24), (2.10, .95)]
            for (x, z), (u, v) in zip(p, p[1:]):
                t.rod((x, DECK + .02, s * z), (u, DECK + .02, s * v), .03, "paint", "Strips that protect the turret ring", h=.06)
        aerial(t, -1.91, DECK, 1.20)
        aerial(t, -1.91, DECK, -1.20, star=True)
        spare_links(t, (-2.95, 1.13, -.42), (0, 0, 1), (-1, 0, 0), 3, .30, .135)


def lamp(t, c, foot):
    x, y, z = c
    t.rod((x - .03, foot, z), (x - .03, y - .06, z), .035, "steel", "Headlights")
    t.cyl((x - .09, y, z), (x - .02, y, z), .045, .085, 8, "lamp")
    t.cyl((x - .02, y, z), (x + .04, y, z), .085, .085, 8, "lamp", lens=1)


def aerial(t, x, y, z, star=False, high=None):
    t.cyl((x, y - .01, z), (x, y + .07, z), .085, .055, 6, "cast", "Aerials")
    t.rod((x, y + .07, z), (x, y + .20, z), .05, "dark")
    top = high or (1.55 if star else 2.0)
    t.rod((x, y + .20, z), (x, y + top, z), .02, "rod")
    if star:
        for a in range(5):
            d = np.array((np.cos(a * 1.2566), 0, np.sin(a * 1.2566)))
            p = np.array((x, y + top - .30, z))
            t.rod(p, p + d * .26 + (0, .20, 0), .016, "rod")


def turret(t, kind):
    """The H1 turret; the gun tank has lower sides and the roof raised in the middle over the gun."""
    h1, stug = script("tiger_ausf_h1"), script("stug_iii")
    vk, sec = kind == "vk", h1.tank.sections
    t.section("turretModel")
    X0, base, roof = TURRET[0], h1.B + TURRET[1], h1.R + TURRET[1]
    skip = ["Smoke candle dischargers", "Baggage bin", "Pistol port", "Vision slits"] + (["Turret, one bent plate", "Escape hatch", "Lifting lugs"] if vk else [])
    stug.borrow(t, sec["turretModel"], skip=skip, shift=TURRET)
    if vk:
        low, zr = 2.465, .46
        walls = list(h1.cuts) + [(1.23, *h1.f(1.23))]
        drop = {len(walls) - 1: (low - .055, roof - .11)}
        for i, ((x0, a0, b0), (x1, a1, b1)) in enumerate(zip(walls, walls[1:])):
            l0, r0 = low, roof
            l1, r1 = drop.get(i + 1, (low, roof))
            x0, x1 = x0 + X0, x1 + X0
            t.plan([(x0, a0), (x1, a1), (x1, b1), (x0, b0)], base, l0, note="Turret, one bent plate", y1f=l1, tw=1)
            # the raised middle of the roof and its slopes to the sides
            m0, m1 = min(zr, -a0 * .55, b0 * .55), min(zr, -a1 * .55, b1 * .55)
            for s, e0, e1 in ((-1, -a0, -a1), (1, b0, b1)):
                q = [(x0, l0 - .01, s * m0), (x1, l1 - .01, s * m1), (x1, r1, s * m1), (x0, r0, s * m0), (x0, l0 - .01, s * e0), (x1, l1 - .01, s * e1), (x1, l1, s * e1), (x0, l0, s * e0)]
                t.add(t.corners(q, "paint"), "Roof raised in the middle")
            t.add(t.corners([(x0, l0 - .01, -m0), (x1, l1 - .01, -m1), (x1, r1, -m1), (x0, r0, -m0), (x0, l0 - .01, m0), (x1, l1 - .01, m1), (x1, r1, m1), (x0, r0, m0)], "paint"))
        # front edge over the mantlet
        (a, b), (c, d) = h1.f(1.23), h1.f(1.335)
        x0, x1 = 1.23 + X0, 1.335 + X0
        l1, r1 = drop[len(walls) - 1]
        t.add(t.corners([(x0, base, a), (x0 + .02, base + .03, c), (x1, 2.16, c), (x0, l1, a), (x0, base, b), (x0 + .02, base + .03, d), (x1, 2.16, d), (x0, l1, b)], "paint"), "Turret, one bent plate", tw=1)
        # the hatch stands level on the slope
        t.box(.54, 1.04, low - .02, roof + .005, .38, .92, note="Loader's hatch")
        t.cyl((h1.CX + X0, low - .03, h1.CZ), (h1.CX + X0, roof, h1.CZ), .44, .435, 12, "cupola", "Commander's drum cupola")
    for a, y, r, n in ((-45, 2.15, .175, 10), (45, 2.15, .175, 10)):
        if not vk and a > 0:
            continue
        v = np.array((-np.cos(np.radians(a)), 0, np.sin(np.radians(a))))
        p = v * (h1.rr - .02) + (X0, y, 0)
        t.cyl(p, p + v * .07, r, r * .94, n, "cast", "Round ports")
    for s in LR:
        z = h1.f(.55)[0 if s < 0 else 1]
        t.cyl((.53 + X0, 2.23, z - s * .03), (.53 + X0, 2.23, z + s * .04), .10, .08, 8, "cast", "Side ports with slits", up=(0, 1, 0), flat=1)
    # baggage bin of the Panzer IV with spare links in front of it
    p = [(-.99, .22), (-.93, .42), (-.80, .53)]
    for s in LR:
        for (x0, z0), (x1, z1) in zip(p, p[1:]):
            q = [(x0, s * z0), (-.37, s * z0), (-.37, s * z1), (x1, s * z1)]
            q = q if s > 0 else q[::-1]
            if s < 0:
                q = [(x1, -z1), (-.37, -z1), (-.37, -z0), (x0, -z0)]
            t.plan(q, 1.98, 2.42, "bin", "Baggage bin", y1f=2.48)
    t.plan([(-.99, -.22), (-.37, -.22), (-.37, .22), (-.99, .22)], 1.98, 2.42, "bin", y1f=2.48)
    t.plan([(-1.01, -.24), (-.35, -.55), (-.35, .55), (-1.01, .24)], 2.42, 2.45, "binlid", y1f=2.51)
    t.plan([(-.82, -.55), (-.35, -.55), (-.35, .55), (-.82, .55)], 2.43, 2.455, "binlid", y1f=2.505)
    for a in (-22, 0, 22):
        v = np.array((-np.cos(np.radians(a)), 0, np.sin(np.radians(a))))
        spare_links(t, v * 1.17 + (X0, 2.17, 0), np.cross(v, (0, 1, 0)), v, 3, .52, .13)
    if not vk:
        x, y, z = -.11, roof, -.42
        t.cyl((x, y - .02, z), (x, y + .03, z), .05, .05, 6, "steel", "Basket for smoke signals")
        for a in range(4):
            d = np.array((np.cos(a * np.pi / 2 + .785), 0, np.sin(a * np.pi / 2 + .785)))
            t.rod(np.array((x, y + .03, z)) + d * .04, np.array((x, y + .25, z)) + d * .11, .02, "steel")
            e = np.array((np.cos(a * np.pi / 2 + 2.356), 0, np.sin(a * np.pi / 2 + 2.356)))
            t.rod(np.array((x, y + .25, z)) + d * .11, np.array((x, y + .25, z)) + e * .11, .02, "steel")
    for name in ("turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel"):
        t.section(name)
        stug.borrow(t, sec[name], shift=TURRET)


# ------------------------------------------------------------------ Ferdinand and Elefant, x from the point where they were measured
ROOF = lambda x: 2.74 - x * .0594
FRONT = unit((.99, .28, 0))
REAR = unit((-1.19, .40, 0))
front_x = lambda y: .28 - (y - 1.73) * .2772
rear_x = lambda y: -3.43 + (y - 1.73) * .3361


def side_z(x, y):
    """Half width of the casemate at the height y."""
    return 1.53 + ((1.0 + x * .0231) - 1.53) * (y - 1.73) / (ROOF(x) - 1.73)


def roof_plate(t, x0, x1, z0, z1, h=.03, mat="hatch", note=None):
    q = [(x0, ROOF(x0) - .01, z0), (x1, ROOF(x1) - .01, z0), (x1, ROOF(x1) + h, z0), (x0, ROOF(x0) + h, z0)]
    return t.add(t.corners(q + [(x, y, z1) for x, y, _ in q], mat), note)


def casemate_hull(t, kind):
    """Superstructure below the casemate, the engine deck in the middle and the outlet at the rear."""
    late = kind == "elefant"
    t.section("bodyModel")
    t.side([(-1.90, 1.12), (1.91, 1.12), (1.91, DECK), (-1.90, DECK)], -SW, SW, note="Superstructure")
    t.side([(-3.05, 1.30), (-1.90, 1.12), (-1.90, 1.74), (-3.37, 1.74)], -SW, SW)
    t.box(.20, .62, DECK - .02, 1.82, -1.44, 1.44, note="Engine deck")
    t.box(.62, 1.66, DECK - .02, 1.845, -1.42, 1.42)
    t.box(.68, 1.57, 1.84, 1.865, -.38, .38, "grille", "Grilles of the engine deck")
    for s in LR:
        both(t, s, .68, 1.57, 1.84, 1.858, .90, 1.30, "grille")
        q = [(.30, 1.81, .33), (.58, 1.81, .33), (.53, 1.93, .36), (.30, 1.91, .36), (.30, 1.81, .97), (.58, 1.81, .97), (.53, 1.93, .94), (.30, 1.91, .94)]
        t.add(t.corners([(x, y, s * z) for x, y, z in q], "paint"), "Covers in front of the casemate")
        both(t, s, 0, .285, 1.53, 1.90, SW, SW + .045, "plate", "Plates on the joint of hull and casemate")
        for x, y in ((.07, 1.60), (.20, 1.60), (.07, 1.82)):
            bolt(t, (x, y, s * (SW + .045)), (0, 0, s), .025, .03)
        # hull bolts under the casemate
        for x in (-2.68, -1.70, -.90):
            bolt(t, (x, 1.66, s * SW), (0, 0, s))
            bolt(t, (x - .12, 1.585, s * SW), (0, 0, s))
        both(t, s, 1.68, 1.74, DECK, 1.90, .78, .90, "steel", "Hinges of the front hatches")
        both(t, s, 1.68, 1.74, DECK, 1.90, .16, .28, "steel")
    # periscopes of the driver
    for z, a in ((-.52, 0), (-.72, -.35), (-.32, .35)):
        t.rod((2.10, 1.845, z - .07), (2.10 - abs(a) * .15, 1.845, z + .07), .07, "periscope", "Periscopes of the driver", h=.09)
    if late:
        t.side([(2.10, 1.90), (2.30, 1.87), (2.30, 1.885), (2.10, 1.915)], -.84, -.20, "plate", "Sunshade over the periscopes")
    # travel lock, folded forwards
    t.box(2.24, 2.34, DECK, 1.84, -.20, .20, "steel", "Travel lock")
    for s in LR:
        t.rod((2.30, 1.84, s * .17), (2.78, 1.80, s * .07), .05, "steel")
    t.box(2.74, 2.90, 1.69, 1.84, -.11, .11, "steel")
    t.rod((2.16, 1.96, 0), (2.34, 1.82, 0), .035, "steel")
    aerial(t, 1.97, DECK, 1.03)
    # outlet of the cooling air, a hood that opens downwards
    d = .10 if late else 0
    Q = [(-3.36, 1.68), (-3.45 - d, 1.50), (-3.47 - d, 1.30), (-3.34 - d, 1.08)]
    for (x, y), (u, v) in zip(Q, Q[1:]):
        w0, w1 = .62 + (1.68 - y) * .2, .62 + (1.68 - v) * .2
        q = [(u, v, -w1), (u + .07, v + .01, -w1), (x + .07, y + .01, -w0), (x, y, -w0), (u, v, w1), (u + .07, v + .01, w1), (x + .07, y + .01, w0), (x, y, w0)]
        t.add(t.corners(q, "paint"), "Hood of the air outlet")
    for s in LR:
        t.side([(-3.32 - d, 1.12), (-3.0, 1.30), (-3.30, 1.68), (-3.42 - d, 1.48)], min(s * .62, s * .70), max(s * .62, s * .70))
    t.box(-3.36, -3.02, 1.24, 1.60, -.61, .61, "dark")
    t.box(-3.08, -3.0, .58, .82, -.06, .06, "steel", "Towing coupling")
    # cables, each with its eye towards the front
    for s in LR:
        cable(t, [(3.16, 1.40), (2.50, 1.43), (2.05, 1.38), (1.74, 1.20), (-1.80, 1.20), (-2.40, 1.25), (-2.62, 1.36), (-2.68, 1.50), (-2.56, 1.66), (-2.40, 1.69), (-1.85, 1.61), (-1.33, 1.53)], s * (SW + .03))
        both(t, s, -1.85, -1.81, 1.17, 1.24, SW, SW + .065, "steel", "Holders")
    t.rod((-.33, 1.16, SW + .07), (1.74, 1.16, SW + .07), .055, "wood", "Cleaning rods")
    if not late:
        t.box(.43, 1.58, 1.28, 1.65, SW, SW + .13, "bin", "Tool box")
        t.box(.41, 1.60, 1.65, 1.675, SW, SW + .145, "binlid")
    else:
        t.box(-3.40, -3.20, 1.30, 1.64, .94, 1.22, "bin", "Tool box, moved to the rear")
        t.box(-3.42, -3.18, 1.64, 1.665, .92, 1.24, "binlid")
        t.rod((-3.10, .92, -.36), (-3.10, .92, .34), .075, "tool", "Jack")
        t.box(-3.14, -3.03, .74, 1.0, .34, .42, "tool")
    both(t, -1, -3.30, -3.24, 1.50, 1.60, 1.05, 1.20, "lamp2", "Tail light")


def casemate(t, kind):
    late = kind == "elefant"
    t.section("bodyModel")
    q = [(-3.43, 1.73, 1.53), (.28, 1.73, 1.53), (0, ROOF(0), 1.0), (-3.03, ROOF(-3.03), .93)]
    t.add(t.corners([(x, y, -z) for x, y, z in q] + q, "paint"), "Casemate")
    # octagonal plate of the ball mount
    o = np.array((front_x(2.34), 2.34, 0))
    up = np.cross((0, 0, 1), FRONT)
    up = up if up[1] > 0 else -up
    P = lambda u, v, r: o + up * u + np.array((0, 0, v)) + FRONT * r
    for (u0, a), (u1, b) in zip([(-.41, .27), (-.21, .47), (.21, .47)], [(-.21, .47), (.21, .47), (.41, .27)]):
        t.add(t.corners([P(u0, -a, -.01), P(u0, a, -.01), P(u1, b, -.01), P(u1, -b, -.01), P(u0, -a, .085), P(u0, a, .085), P(u1, b, .085), P(u1, -b, .085)], "plate"), "Bolted plate of the ball mount")
    for s in LR:
        for u, v in ((-.35, .25), (-.13, .41), (.13, .41), (.35, .25)):
            bolt(t, P(u, s * v, .085), FRONT, .034)
        # sides: cone bolts in pairs, pistol plugs, lifting hooks
        for x in (-2.68, -1.70, -.90):
            for a, y in ((x, 1.96), (x - .13, 1.89)):
                bolt(t, (a, y, s * side_z(a, y)), (0, .47, s))
        n = unit((0, .47, s))
        c = np.array((-2.73, 2.27, s * side_z(-2.73, 2.27)))
        t.cyl(c - n * .02, c + n * .03, .08, .065, 8, "cast", "Pistol plugs", flat=1)
        for x in (-.09, -3.0):
            both(t, s, x - .09, x + .09, ROOF(x) - .17, ROOF(x) - .02, side_z(x, ROOF(x)) - .03, side_z(x, ROOF(x)) + .045, "cast", "Lifting hooks")
        for a, y in ((-.68, 1.96), (.80, 1.96)):
            if s > 0:
                bolt(t, (rear_x(y), y, a), REAR)
        # periscopes of the loaders in the rear corners of the roof
        t.cyl((-2.68, ROOF(-2.68) - .02, s * .62), (-2.68, ROOF(-2.68) + .045, s * .62), .20, .18, 8, "cast", "Periscopes of the loaders", flat=1)
    # door in the rear wall
    c = np.array((rear_x(2.32), 2.32, 0))
    t.cyl(c - REAR * .02, c + REAR * .045, .45, .44, 16, "hatch", "Round door in the rear wall", door=1)
    t.cyl(c + REAR * .045, c + REAR * .085, .17, .16, 8, "cast", flat=1)
    t.rod((rear_x(2.60) - .07, 2.60, -.06), (rear_x(2.60) - .07, 2.60, .06), .035, "steel")
    for z in (-.62, .62):
        p = np.array((rear_x(2.27), 2.27, z))
        if late and z < 0:
            continue
        t.cyl(p - REAR * .02, p + REAR * .03, .08, .065, 8, "cast", "Pistol plugs", flat=1)
    # roof: sight, ventilator, hatch of the loaders
    for (x, z), (u, v) in zip([(-.38, -.62), (-.66, -.42), (-.76, -.15)], [(-.66, -.42), (-.76, -.15), (-.60, .14)]):
        t.rod((x, ROOF(x) + .01, z), (u, ROOF(u) + .01, v), .11, "steel", "Curved slide of the sight", h=.03)
    t.box(-.80, -.71, ROOF(-.76), ROOF(-.76) + .13, -.20, -.11, "periscope", "Sight", head=1)
    f = np.array((-1.83, 0))
    r = lambda a, k: f + k * np.array((np.cos(np.radians(a)), np.sin(np.radians(a))))
    k = [r(a, .21) for a in (0, 90, 180, 270)]
    y = ROOF(-1.83)
    t.add(t.corners([(*(p[0], y - .02), p[1]) for p in k] + [(p[0], y + .13, p[1]) for p in k], "cast"), "Ventilator")
    f = np.array((-2.10, -.52))
    k = [r(a, .42) for a in (15, 105, 195, 285)]
    t.add(t.corners([(p[0], ROOF(p[0]) - .01, p[1]) for p in k] + [(p[0], ROOF(p[0]) + .03, p[1]) for p in k], "hatch"), "Hatch of the loaders")
    t.rod((-2.2, ROOF(-2.2) + .045, -.60), (-2.0, ROOF(-2.0) + .045, -.44), .03, "steel")
    if not late:
        for a, x, z in ((.80, -3.10, -.95), (2.02, -3.16, -.80), (2.42, -3.20, -.80)):
            if a > 1:
                t.rod((rear_x(a) - .05, a, -.95), (rear_x(a) - .05, a, -.66), .028, "steel", "Handles")
    doors(t, late)
    if late:
        t.section("bodyModel")
        stug = script("stug_iii")
        stug.moved(t, (-1.26 - stug.CX, .842, .53 - stug.CZ), stug.cupola_g, deflector=None)
        t.section("bodyModel")
        for s in LR:
            a, b = (front_x(2.13) + .05, 2.13, s * .44), (front_x(2.02) + .03, 2.02, s * 1.38)
            t.rod(a, b, .07, "plate", "Rain gutter above the engine deck", h=.02)
        spare_links(t, (rear_x(2.22), 2.22, -.78), unit((.3361, 1, 0)), REAR, 5, .62, .135)
        t.rod((rear_x(1.80) - .06, 1.80, .97), (rear_x(2.55) - .06, 2.55, .97), .045, "tool", "Jack handle")


def doors(t, late):
    """Hatches of driver and radio operator, and the commander's square hatch of the Ferdinand."""
    for name, shut in (("bodyDoorCloseModel", True), ("bodyDoorOpenModel", False)):
        t.section(name)
        for s in LR:
            if shut:
                both(t, s, 1.74, 2.22, DECK - .01, DECK + .035, .17, .88, "hatch", "Hatches of driver and radio operator, closed")
                both(t, s, 1.95, 1.98, DECK + .035, DECK + .065, .42, .60, "steel")
            else:
                t.side([(1.64, 1.87), (1.68, 1.87), (1.56, 2.34), (1.52, 2.33)], min(s * .17, s * .88), max(s * .17, s * .88), "hatch", "Hatches of driver and radio operator, open")
                both(t, s, 1.76, 2.04, DECK, DECK + .008, .22, .83, "hole")
        if late:
            continue
        if shut:
            for z0, z1 in ((.35, .62), (.63, .90)):
                roof_plate(t, -1.40, -.76, z0, z1, .035, "hatch", "Commander's hatch, closed")
            roof_plate(t, -1.14, -1.02, .55, .58, .06, "steel")
        else:
            for z, d in ((.34, -.05), (.91, .05)):
                q = [(-1.40, z), (-.76, z)]
                t.add(t.corners([(x, ROOF(x), z + e) for x, z in q for e in (0, .03)][:2] + [(-.76, ROOF(-.76), z + .03), (-.76, ROOF(-.76), z)]
                                + [(-1.40, ROOF(-1.4) + .28, z + d), (-1.40, ROOF(-1.4) + .28, z + d + .03), (-.76, ROOF(-.76) + .28, z + d + .03), (-.76, ROOF(-.76) + .28, z + d)], "hatch"), "Commander's hatch, open")
            roof_plate(t, -1.36, -.80, .39, .86, .004, "hole")


def pak43(t, kind):
    """8.8 cm Pak 43/2 in its ball, all of it turns about the middle of the ball."""
    late, y = kind == "elefant", 2.30
    c = lambda x: (x, y, 0)
    t.section("barrelModel")
    t.cyl(c(.06), c(.20), .33, .245, 10, "cast", "Ball and jacket of the gun")
    t.cyl(c(.20), c(.37), .195, .195, 10, "cast")
    t.cyl(c(.35), c(.47), .215, .235, 10, "cast")
    t.cyl(c(.52), c(.70), .235, .155, 10, "cast")
    # the shield has its seam and bolts behind, after the rebuilding in front
    x = .47
    for s in LR:
        for y0, y1, w0, w1 in ((1.99, 2.09, .27, .37), (2.09, 2.60, .37, .37), (2.60, 2.69, .37, .27)):
            q = [(x, y0, .005), (x, y0, w0), (x, y1, w1), (x, y1, .005), (x + .045, y0, .005), (x + .045, y0, w0), (x + .045, y1, w1), (x + .045, y1, .005)]
            t.add(t.corners([(a, b, s * z) for a, b, z in q], "shield"), "Shield in front of the ball")
        a = (x + .045, x + .085) if late else (x - .04, x)
        both(t, s, *a, 2.24, 2.34, .245, .36, "steel", "Flanges of the shield")
    t.section("animBarrelModel")
    k = 2.14  # the barrel of the King Tiger from its early turret starts that much further forward
    t.cyl(c(.68), c(4.30 - k), .096, .092, 8, "barrel", "8.8 cm Pak 43/2 L/71")
    t.cyl(c(4.30 - k), c(6.14 - k), .092, .067, 8, "barrel")
    for a, b, r0, r1 in ((6.12, 6.27, .082, .084), (6.27, 6.45, .086, .140), (6.45, 6.48, .140, .132), (6.60, 6.66, .120, .120), (6.66, 6.71, .116, .092)):
        t.cyl(c(a - k), c(b - k), r0, r1, 8, "brake", "Muzzle brake")
    for s in LR:
        t.side([(6.47 - k, y + s * .092 - .02), (6.61 - k, y + s * .092 - .02), (6.61 - k, y + s * .092 + .02), (6.47 - k, y + s * .092 + .02)], -.06, .06, "brake")
    t.box(6.46 - k, 6.62 - k, y - .075, y + .075, -.012, .012, "hole")


def front_fittings(t, kind):
    """What the two differ in at the front, with x from the middle of the hull."""
    t.section("bodyModel")
    if kind == "ferdinand":
        for s in LR:
            lamp(t, (2.46, 1.68, s * 1.17), 1.41)
        t.side([(2.49, 1.48), (2.515, 1.48), (2.508, 1.53), (2.48, 1.53)], -.78, -.42, "hole", "Slit of the driver")
        t.side([(2.47, 1.545), (2.58, 1.535), (2.575, 1.555), (2.47, 1.59)], -.84, -.36, "plate", "Deflector above the slit")
        t.rod((2.62, 1.40, -.35), (2.62, 1.40, .28), .07, "tool", "Jack on the glacis")
        t.box(2.56, 2.68, 1.36, 1.47, -.35, -.20, "tool")
        return None
    mg = np.array((2.50, 1.58, .57))
    t.side([(2.47, 1.44), (2.60, 1.42), (2.565, 1.73), (2.45, 1.73)], .32, .46, "plate", "Armour around the bow MG")
    t.side([(2.47, 1.44), (2.60, 1.42), (2.565, 1.73), (2.45, 1.73)], .68, .82, "plate")
    t.side([(2.47, 1.44), (2.60, 1.42), (2.59, 1.50), (2.46, 1.51)], .46, .68, "plate")
    t.side([(2.46, 1.65), (2.575, 1.65), (2.565, 1.73), (2.45, 1.73)], .46, .68, "plate")
    t.cyl((2.47, 1.58, .57), (2.505, 1.58, .57), .125, .125, 8, "dark", "Opening of the bow MG")
    for s in LR:
        n = unit((.44, 0, s * .40))
        spare_links(t, (2.20, 1.585, s * 1.27), unit((.40, 0, -s * .44)), n, 4, .34, .13)
    spare_links(t, (2.81, 1.315, -.33), (0, 0, 1), unit((.21, 1, 0)), 4, .42, .135)
    spare_links(t, (2.81, 1.315, .46), (0, 0, 1), unit((.21, 1, 0)), 3, .42, .135)
    t.section("gunModel")
    bow_gun(t, mg)
    return mg


# ------------------------------------------------------------------ the vehicles
def build(kind):
    t = Model(units=16., ground=-10.)
    t.sections.update(bodyDoorCloseModel=[], bodyDoorOpenModel=[])
    hull(t, kind)
    turreted = kind in ("vk", "command")
    if turreted:
        tank_hull(t, kind)
        turret(t, kind)
        h1 = script("tiger_ausf_h1")
        trunnion, axis, muzzle = (h1.TX + TURRET[0], h1.TY + TURRET[1]), TURRET[0], 5.195 + TURRET[0]
        mg = None
        if kind == "vk":
            mg = np.array((2.46, 1.585, .63))
            t.section("gunModel")
            bow_gun(t, mg)
        cupola = (h1.CX + TURRET[0], 0, h1.CZ)
    else:
        shift = (BACK, 0, 0)
        moved = script("stug_iii").moved
        moved(t, shift, casemate_hull, kind)
        moved(t, shift, casemate, kind)
        moved(t, shift, pak43, kind)
        mg = front_fittings(t, kind)
        trunnion, axis, muzzle, cupola = (BACK + .02, 2.30), BACK + .02, 4.57 + BACK, (-1.18, 0, .53 if kind == "elefant" else .62)
    running_gear(t, kind)
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), mg=mg, trunnion=trunnion, axis=axis, muzzle=muzzle, cupola=cupola, hull=SimpleNamespace(wide=SW, rear=-2.95, front=2.42),
                           states=(None,), links=lambda: t.links(TR, PITCH, TZ))


if __name__ == "__main__":
    for name in sys.argv[1:] or KINDS:
        v = build(name)
        print(name)
        v.tank.report(ignore=("rod",))
        print("links per side", round(len(v.links()) / 6), "muzzle", round(v.muzzle, 3))
