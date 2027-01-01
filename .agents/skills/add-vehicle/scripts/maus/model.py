"""Panzerkampfwagen Maus in metres: x forward from the turret axis, y above the ground, z to the right.

The armed tank as it was planned in November 1943 (drawing K3632): both guns, a periscope in front of each hatch and open grilles on both sides. The only armed one that
was built, the second prototype, had no periscope for the loader and a partly closed left grille. Run this file to print the box count, size and links.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.append(str(Path(__file__).resolve().parents[1] / "panzer_i"))
from guns import barrel_kwk44_l36, barrel_pak44
from parts import LR, Tank, track, unit

PITCH = 2.61  # length of a track link in units, which gives the 112 links of each side
TZ, HALF, INNER = 1.1675, .55, .10  # middle and half width of the track, height of the side on which the wheels run
W, SIDE, TUB, DECK, FLOOR = 1.835, 1.735, .585, 2.13, .558  # half widths of the hull, of the room between the side plates and of the tub between the tracks
NOSE, TOE, BROW = (5.719, 1.37), (5.804, .89), (4.654, DECK)  # upper and lower edge of the guards in front of the tracks, front edge of the deck
TAIL, STERN = (-3.23, 1.205), (-2.556, DECK)
AXLES, WY, WR = [round(4.096 - .5345 * i, 4) for i in range(12)], .365, .265
IDLER, IR = (5.141, .82), .40
SPROCKET, SR = (-2.54, .79), .42
ROOF, LOW = 3.42, 2.28  # height of the turret roof and of the edge where the slanted sides begin
FRONT, FY, FR = 1.524, 2.79, .64  # middle and radius of the round turret front, about which the guns pitch too
GUN, GUN75, MG = (6.855, FY, 0.), (3.494, 2.745, .436), (2.10, 2.745, -.645)  # muzzles, pivot of the machine gun


def half_width(y):
    """Of the turret, whose sides lean in by 30 degrees."""
    return 1.54 - max(0., y - LOW) * np.tan(np.radians(30))


def on_front(u):
    """Height of the upper front plate at x."""
    return DECK - (u - BROW[0]) * (DECK - NOSE[1]) / (NOSE[0] - BROW[0])


def on_rear(u):
    return DECK - (STERN[0] - u) * (DECK - TAIL[1]) / (STERN[0] - TAIL[0])


def build():
    tank = Tank(units=16., ground=-10.)
    hull(tank)
    deck(tank)
    fittings(tank)
    running_gear(tank)
    turret(tank)
    guns(tank)
    path = track(IDLER, IR + .05, SPROCKET, SR, (4.25, -1.95), INNER - .05, [(4.15, 1.0), (2.2, .985), (.2, .985), (-1.75, 1.0)])
    return SimpleNamespace(tank=tank, parts=tank.parts(), TR=path, trunnion=(FRONT, FY), mg=MG, muzzle=GUN, muzzle75=GUN75, links=lambda: tank.links(path, PITCH, TZ))


def hull(tank):
    box, side, sside, hexa = tank.box, tank.side, tank.sside, tank.hexa
    box(-2.60, 4.70, FLOOR, 1.37, -TUB, TUB, "lower", "Lower hull")
    side([(4.70, FLOOR), (5.16, FLOOR), NOSE, (4.70, 1.37)], -TUB, TUB, "paint", "Lower front plate")
    side([(-2.88, FLOOR), (-2.60, FLOOR), (-2.60, TAIL[1]), TAIL], -TUB, TUB, "paint", "Lower rear plate")
    box(-1.5, 3.6, 1.13, 1.37, -SIDE, SIDE, "lower", "Hull above the tracks")
    box(STERN[0], BROW[0], 1.37, DECK, -SIDE, SIDE, "paint", "Deck")
    mid = lambda a, b: ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
    side([(BROW[0], 1.37), NOSE, mid(NOSE, BROW), BROW], -SIDE, SIDE, "paint", "Upper front plate")
    side([TAIL, (STERN[0], TAIL[1]), STERN, mid(TAIL, STERN)], -SIDE, SIDE, "paint", "Upper rear plate")
    # side plates from the deck down to the skirt in front of the running gear. Their upper edges are bevelled
    n, back, b = unit((.581, .814, 0))[:2], unit((-.808, .589, 0))[:2], .10
    brow, stern = (4.623, DECK - b), (-2.530, DECK - b)
    nose = (5.744, 1.23)
    rear = (TAIL[0] + .02, TAIL[1] - .07)
    for s in LR:
        def plate(inner, outer, note="Side plates"):
            hexa([(x, y, s * SIDE) for x, y in inner], [(x, y, s * W) for x, y in outer], "paint", note)

        q = [(STERN[0], FLOOR), (BROW[0], FLOOR), BROW, STERN]
        plate(q, [*q[:2], brow, stern])
        q = [(BROW[0], .89), TOE, NOSE, BROW]
        plate(q, [*q[:2], nose, brow])
        q = [TAIL, (STERN[0], TAIL[1] - .2), STERN, mid(TAIL, STERN)]
        m = np.array(mid(TAIL, STERN)) - back * b
        plate(q, [rear, q[1], stern, tuple(m)])
        sside(s, [(BROW[0], FLOOR), (5.144, FLOOR), TOE, (BROW[0], .89)], SIDE, W, "paint", "Side plates")
        sside(s, [(-2.866, FLOOR), (STERN[0], FLOOR), (STERN[0], 1.005), (-3.15, 1.005)], SIDE, W, "paint", "Side plates")
        sside(s, [(-3.15, 1.005), (STERN[0], 1.005), TAIL, (-3.215, 1.135)], SIDE, W - .002, "paint")
        sside(s, [(4.93, .435), (5.35, .435), (5.50, .72), (4.78, .60)], SIDE + .01, W - .01, "bearing", "Bearing of the idler")
        sside(s, [(-3.28, .78), (-2.92, .60), (-2.95, .98), (-3.25, .95)], SIDE + .02, W - .02, "lug", "Towing lugs")
        # thick plates in front of the tracks and behind them
        sside(s, [(5.62, .85), TOE, NOSE, (5.62, 1.37)], .50, SIDE + .002, "paint", "Guards in front of the tracks")
        sside(s, [(-3.20, 1.02), (-3.11, 1.02), (-3.13, 1.205), TAIL], .50, SIDE + .002, "paint", "Guards behind the tracks")
        for z in (.72, 1.0, 1.335, 1.615):
            sside(s, [(-3.19, .93), (-3.14, .93), (-3.13, 1.10), (-3.22, 1.14)], z - .02, z + .02, "steel", "Scrapers of the tracks")


def deck(tank):
    box, sbox, rod, cyl, hexa, slab = tank.box, tank.sbox, tank.rod, tank.cyl, tank.hexa, tank.slab
    Y = DECK
    # hatch of driver and radio operator with the periscopes in front of it
    for s in LR:
        sbox(s, 3.844, 4.244, Y - .01, Y + .035, .005, .47, "hatch", "Hatch of the driver and the radio operator")
        for x in (3.93, 4.16):
            rod((x - .04, Y + .03, s * .48), (x + .04, Y + .03, s * .48), .045, "steel", "Hinges")
        rod((4.0, Y + .05, s * .07), (4.09, Y + .05, s * .07), .02, "steel", "Handles")
    hexa([(4.37, Y - .01, -.25), (4.53, Y - .01, -.25), (4.53, Y - .01, -.05), (4.37, Y - .01, -.05)], [(4.39, Y + .10, -.235), (4.49, Y + .10, -.235), (4.49, Y + .10, -.065), (4.39, Y + .10, -.065)],
         "periscope", "Periscope of the driver")
    cyl((4.42, Y - .01, .41), (4.42, Y + .05, .41), .11, .09, 8, "cast", "Periscope of the radio operator")
    box(4.39, 4.45, Y + .04, Y + .10, .36, .46, "periscope")
    # bullet deflector in front of the turret: a pointed middle and two wings that grow lower to the rear
    a, t, lean, H = .535, .03, .25, .28
    for s in LR:
        for q in ([(3.67, Y, 0), (3.38, Y, s * a), (3.38 - lean, Y + H, s * a), (3.67 - lean, Y + H, 0)], [(3.38, Y, s * a), (2.42, Y, s * 1.115), (2.40, Y + .03, s * 1.10), (3.38 - lean, Y + H, s * a)]):
            hexa(q, [(x - t, y, z - s * t * (z != 0)) for x, y, z in q], "paint", "Bullet deflector")
        for x0, x1, z0, z1 in ((3.53, 3.53, .97, 1.30), (3.53, 3.30, 1.30, 1.56)):  # small ones in front of the round covers at the sides
            q = [(x0, Y, s * z0), (x1, Y, s * z1), (x1 - .13, Y + .17, s * (z1 - .02)), (x0 - .13, Y + .17, s * z0)]
            hexa(q, [(x - t, y, z) for x, y, z in q], "paint", "Side deflectors")
    # cooling air of the engine: louvres in the middle, grilles at both sides and in the rear corners
    box(2.05, 3.44, Y - .01, Y + .012, -.53, .53, "dark", "Louvres of the engine deck")
    for i in range(9):
        rod((2.32 + i * .125, Y + .035, -.52), (2.32 + i * .125, Y + .035, .52), .075, "slat", "Louvres of the engine deck", up=(.6, .8, 0), h=.018)
    for z in (-.35, 0, .35):
        box(2.22, 3.40, Y + .005, Y + .055, z - .018, z + .018, "slat")
    for s in LR:
        sbox(s, 1.564, 3.004, Y - .01, Y + .018, 1.02, 1.60, "grille", "Side grilles")
        sbox(s, -2.53, -1.556, Y - .01, Y + .018, .95, 1.55, "grille", "Rear grilles")
        # exhaust: a low hood whose mouth lies above the side plate
        hexa([(2.20, Y, s * 1.42), (2.42, Y, s * 1.42), (2.42, Y, s * 1.80), (2.20, Y, s * 1.80)], [(2.25, Y + .11, s * 1.48), (2.37, Y + .11, s * 1.48), (2.39, Y + .11, s * 1.82), (2.23, Y + .11, s * 1.82)],
             "exhaust", "Exhaust hoods")
        sbox(s, 2.235, 2.385, Y + .015, Y + .09, 1.79, 1.822, "hole")
        cyl((3.27, Y - .01, s * 1.20), (3.27, Y + .025, s * 1.20), .15, .14, 10, "lid", "Round covers of the deck")
        cyl((2.40, Y - .01, s * .80), (2.40, Y + .012, s * .80), .075, .075, 8, "lid", "Fillers")
    box(-2.53, -2.38, Y - .01, Y + .018, -.27, .27, "grille", "Rear grilles")
    cyl((3.44, Y - .01, -.82), (3.44, Y + .022, -.82), .19, .18, 10, "lid", "Round covers of the deck")


def fittings(tank):
    rod, cyl, hexa = tank.rod, tank.cyl, tank.hexa
    # external fuel drum on the rear plate
    c, R = np.array((-3.246, 1.99, 0)), .435
    cyl(c - (0, 0, .93), c + (0, 0, .93), R, R, 14, "drum", "External fuel drum")
    for s in LR:
        cyl(c + (0, 0, s * .93), c + (0, 0, s * .995), R * .985, R * .80, 14, "drum", "External fuel drum")
        cyl(c + (0, 0, s * .30 - .018), c + (0, 0, s * .30 + .018), R + .014, R + .014, 14, "drum", "Hoops of the fuel drum")
        # straps that hold it, and the brackets on the rear plate
        rod((-2.62, on_rear(-2.62) + .01, s * .55), (-2.98, 2.36, s * .55), .05, "steel", "Straps of the fuel drum", h=.02)
        rod((-3.13, on_rear(-3.13), s * .55), (-3.34, 1.555, s * .55), .05, "steel", "Straps of the fuel drum", h=.02)
        rod((-2.80, on_rear(-2.80) - .02, s * .55), (-2.93, on_rear(-2.93) + .13, s * .55), .09, "steel", "Brackets of the fuel drum")
    hexa([(-2.58, DECK - .03, -.15), (-2.58, DECK - .03, .15), (-2.58, DECK + .05, .15), (-2.58, DECK + .05, -.15)],
         [(-2.84, DECK - .02, -.06), (-2.84, DECK - .02, .06), (-2.84, DECK + .05, .06), (-2.84, DECK + .05, -.06)], "steel", "Brackets of the fuel drum")
    cyl(c + (0, R - .01, -.15), c + (0, R + .05, -.15), .06, .05, 8, "steel", "Filler of the fuel drum")
    cyl(c + (.20, .36, .62), c + (.22, .42, .62), .035, .035, 6, "steel", "Tap of the fuel drum")
    tank.rope([c + (.22, .42, .62), (-2.72, 2.33, .74), (-2.58, 2.20, .86), (-2.45, 2.145, .88)], .03, "steel", "Fuel pipe")
    # lamps on the front plate, whose cables run up over its edge
    N = np.array((.581, .814, 0))
    for s in LR:
        x, z = 5.02, s * 1.42
        b = np.array((x, on_front(x), z))
        rod(b - N * .01, b + N * .05, .07, "steel", "Headlights")
        rod(b + (0, .02, 0), b + (.02, .17, 0), .03, "steel", "Headlights")
        cyl(b + (-.07, .21, 0), b + (.03, .21, 0), .05, .085, 8, "lamp", "Headlights")
        cyl(b + (.03, .21, 0), b + (.09, .21, 0), .085, .085, 8, "lamp", "Headlights", lens=1)
        tank.rope([b + (-.02, .03, s * .03), np.array((4.70, on_front(4.70), z + s * .10)) + N * .012, (4.58, DECK + .012, z + s * .10), (4.52, DECK + .012, s * .45)], .022, "cable", "Cables of the headlights")
        tank.eye((5.49, 1.04, s * .33 - .07), (5.49, 1.04, s * .33 + .07), (.16, -.14, 0), .065, "Towing eyes")
    M = np.array((-.808, .589, 0))
    b = np.array((-2.98, on_rear(-2.98), -1.43))
    hexa([b + (.06, .08, -.10), b + (-.04, -.055, -.10), b + (-.04, -.055, .10), b + (.06, .08, .10)], [b + (.06, .08, -.10) + M * .05, b + (-.04, -.055, -.10) + M * .09, b + (-.04, -.055, .10) + M * .09, b + (.06, .08, .10) + M * .05], "steel", "Tail lamp")
    cyl(b + M * .07, b + M * .09, .03, .03, 6, "lamp", "Tail lamp")
    tank.eye((-3.07, .90, -.08), (-3.07, .90, .08), (-.17, -.08, 0), .06, "Towing eyes")
    rod((-3.0, .88, 0), (-3.16, .86, 0), .05, "steel", "Towing eyes")
    for z in (-1.60, 1.60):  # aerials behind the turret
        cyl((-2.47, DECK - .01, z), (-2.47, DECK + .09, z), .05, .03, 6, "steel", "Aerials")
        rod((-2.47, DECK + .08, z), (-2.47, DECK + 1.55, z), .018, "rod", "Aerials")


def running_gear(tank):
    sbox, sside = tank.sbox, tank.sside
    for s in LR:
        tank.section("bodyModel")
        for a, b in zip(AXLES[::2], AXLES[1::2]):  # a bogie carries four pairs of wheels, half of them seen from outside
            m = (a + b) / 2
            sside(s, [(b + .02, .26), (a - .02, .26), (m + .12, .66), (m - .12, .66)], 1.33, 1.43, "arm", "Bogies")
            sbox(s, m - .13, m + .13, .62, 1.14, .88, 1.43, "arm", "Springs of the bogies")
        tank.section(("leftTrackWheelModels", "rightTrackWheelModels")[s > 0])
        w = lambda c, z0, z1, r0, r1, n, mat, note: tank.wheel(c, s * z0, s * z1, r0, r1, n, mat, note, face=s)
        for i, x in enumerate(AXLES):
            inner, outer = ((.67, .843), (1.118, 1.315)) if i % 2 == 0 else ((.994, 1.191), (1.453, 1.651))
            w((x, WY), *inner, WR, WR, 8, "roadwheel", "Inner road wheels")
            w((x, WY), *outer, WR, WR, 12, "roadwheel", "Road wheels")
            w((x, WY), outer[1], outer[1] + .025, .075, .06, 8, "hub", "Road wheels")
        for z in (.90, 1.38):
            w(IDLER, z, z + .11, IR, IR, 14, "idler", "Idler")
            w(SPROCKET, z, z + .07, SR + .04, SR + .04, 14, "sprocket", "Drive sprocket")
        w(IDLER, .75, 1.60, .24, .24, 8, "hub", "Idler")
        w(SPROCKET, .75, 1.60, .22, .22, 8, "hub", "Drive sprocket")
    tank.section("fancyTrackModel")
    w = HALF * 16
    tank.link((-1.22, 1.22, -.76, .10, -w, w), "link", "Track link")
    tank.link((-.95, -.35, .10, .76, -w + .25, w - .25), "linkbar", "Ribs that grip the ground")
    tank.link((.35, .95, .10, .76, -w + .25, w - .25), "linkbar")
    for z in (-2.35, 2.35):  # the guide horns run between the wheels
        tank.link((-.55, .55, -2.15, -.76, z - .30, z + .30), "horn", "Guide horns")


def turret(tank):
    box, rod, cyl, hexa, slab = tank.box, tank.rod, tank.cyl, tank.hexa, tank.slab
    tank.section("turretModel")
    rear, back = -2.386, lambda y: -2.386 + (y - LOW) * np.tan(np.radians(15))
    top = half_width(ROOF)
    hexa([(rear, LOW, -1.54), (FRONT, LOW, -1.54), (FRONT, LOW, 1.54), (rear, LOW, 1.54)], [(back(ROOF), ROOF, -top), (FRONT, ROOF, -top), (FRONT, ROOF, top), (back(ROOF), ROOF, top)], "paint", "Turret")
    box(rear, FRONT, 2.19, LOW, -1.54, 1.54, "paint", "Lower edge of the turret")
    box(-1.55, FRONT, DECK + .004, 2.19, -1.49, 1.49, "paint", "Base of the turret")
    # the front is one plate that is bent round and cut by the slanted sides
    angles = np.radians([90, 66, 44, 22, 0, -22, -44, -68])
    at = lambda a: (FRONT + FR * np.cos(a), FY + FR * np.sin(a))
    for a, b in zip(angles, angles[1:]):
        (x1, y1), (x0, y0) = at(a), at(b)
        if y0 < LOW < y1:  # the sides bend here
            m = np.arcsin((LOW - FY) / FR)
            (x0, y0), low = at(m), at(b)
            hexa([(FRONT - .01, low[1], -1.54), (low[0], low[1], -1.54), (x0, y0, -1.54), (FRONT - .01, y0, -1.54)], [(FRONT - .01, low[1], 1.54), (low[0], low[1], 1.54), (x0, y0, 1.54), (FRONT - .01, y0, 1.54)], "paint", "Round turret front", tw=1)
        if y1 <= LOW:
            continue
        v, w = half_width(y0), half_width(y1)
        q = [(FRONT - .01, y0, v), (x0, y0, v), (x1, y1, w), (FRONT - .01, y1, w)]
        hexa([(x, y, -z) for x, y, z in q], q, "paint", "Round turret front", tw=1)

    # roof: optical sight on a tall dome, periscope, fans, lifting eyes
    x, z = .96, -.495
    cyl((x, ROOF - .01, z), (x, ROOF + .22, z), .205, .105, 12, "cast", "Dome of the gun sight")
    box(x + .03, x + .115, ROOF + .09, ROOF + .19, z - .055, z + .055, "periscope", "Dome of the gun sight")
    for x, z in ((.25, .625), (.25, -.625)):
        cyl((x, ROOF - .01, z), (x, ROOF + .075, z), .20, .145, 12, "cast", "Periscopes of commander and loader")
        box(x - .05, x + .06, ROOF + .06, ROOF + .145, z - .075, z + .075, "periscope", "Periscopes of commander and loader")
    for s in LR:
        cyl((-.18, ROOF - .01, s * .445), (-.18, ROOF + .004, s * .445), .235, .235, 10, "hole", "Openings below the hatches", flat=1)
    for x in (.12, -1.19):
        cyl((x, ROOF - .01, 0), (x, ROOF + .022, 0), .205, .195, 12, "lid", "Fans in the roof")
        cyl((x, ROOF + .022, 0), (x, ROOF + .065, 0), .145, .075, 10, "cast", "Fans in the roof")
    cyl((-1.58, ROOF - .01, 0), (-1.58, ROOF + .018, 0), .17, .165, 10, "lid", "Close-defence weapon in the roof")
    cyl((-1.55, ROOF + .01, 0), (-1.52, ROOF + .045, 0), .075, .065, 8, "cast", "Close-defence weapon in the roof")
    cyl((-1.525, ROOF + .04, 0), (-1.517, ROOF + .05, 0), .042, .042, 8, "hole", "Close-defence weapon in the roof", flat=1)
    for x, z in ((1.40, .60), (1.40, -.72), (-1.85, .44), (-1.85, -.44)):
        cyl((x, ROOF - .01, z), (x, ROOF + .035, z), .045, .035, 6, "steel", "Lifting eyes")
    # openings for pistols in the sides, hatch with its plug in the rear
    for s in LR:
        y, x = 2.98, .0
        n = unit((0, np.tan(np.radians(30)), s))
        c = np.array((x, y, s * half_width(y)))
        cyl(c - n * .01, c + n * .03, .095, .075, 10, "cast", "Ball mounts of the pistol ports")
        cyl(c + n * .025, c + n * .034, .04, .04, 8, "hole", "Ball mounts of the pistol ports", flat=1)
    N = unit((-1, np.tan(np.radians(15)), 0))
    c = np.array((back(2.81), 2.81, 0))
    cyl(c - N * .01, c + N * .045, .21, .20, 12, "lid", "Hatch in the rear of the turret")
    cyl(c + N * .045, c + N * .11, .14, .07, 10, "cast", "Plug of the hatch in the rear")
    for s in LR:
        tank.rope([c + (.03, .12, s * .10) + N * .03, c + (.06, .25, s * .22) + N * .03, c + (.02, .10, s * .25) + N * .03], .024, "steel", "Handles of the plug")
    tank.rope([c + N * .11, c + N * .05 - (0, .20, 0), np.array((back(2.42), 2.42, .03)) + N * .03], .024, "steel", "Chain of the plug")

    for name, lift in (("turretDoorCloseModel", 0.), ("turretDoorOpenModel", np.radians(95))):  # two round hatches that open to the rear
        tank.section(name)
        for s in LR:
            R, hinge = .265, (-.18 - .265, ROOF + .012)
            at = lambda u, h: np.array((hinge[0] + u * np.cos(lift) - h * np.sin(lift), hinge[1] + u * np.sin(lift) + h * np.cos(lift), s * .445))
            cyl(at(R, -.005), at(R, .030), R, R * .96, 12, "lid", "Hatches of the turret", up=(0, 0, 1))
            rod(at(R + .12, .045) - (0, 0, .06), at(R + .12, .045) + (0, 0, .06), .022, "steel", "Handles")
            rod(at(-.005, .012) - (0, 0, .08), at(-.005, .012) + (0, 0, .08), .05, "steel", "Hinges")


def guns(tank):
    rod, cyl, hexa = tank.rod, tank.cyl, tank.hexa
    tank.section("barrelModel")
    Z = .08  # the mantlet lies to the right of the middle
    back = lambda v: (FRONT + np.sqrt(.650 ** 2 - v ** 2), FY + v)  # follows the round front of the turret
    for s in LR:
        q = [back(s * .60), (2.15, FY + s * .60), (2.22, FY + s * .42), back(s * .42)]
        tank.side(q if s < 0 else q[::-1], Z - .54, Z + .54, "mantlet", "Mantlet")
    tank.side([(2.02, FY - .42), (2.22, FY - .42), (2.22, FY + .42), (2.02, FY + .42)], Z - .65, Z + .65, "mantlet", "Mantlet")

    def ring(x, h, w, k):
        """Octagon at x: half height, half width, size of the cut corner."""
        return [(x, FY + v, Z * min(1, max(0, (2.62 - x) / .4)) + u) for u, v in ((-w + k, -h), (w - k, -h), (w, -h + k), (w, h - k), (w - k, h), (-w + k, h), (-w, h - k), (-w, -h + k))]

    def loft(a, b, note):
        for i, j, k, m in ((0, 1, 2, 7), (7, 2, 3, 6), (6, 3, 4, 5)):
            hexa([a[i], a[j], a[k], a[m]], [b[i], b[j], b[k], b[m]], "mantlet", note, tw=1)

    loft(ring(2.20, .56, .65, .15), ring(2.42, .45, .50, .16), "Mantlet")
    cyl((2.38, FY, 0), (2.60, FY, 0), .40, .325, 12, "mantlet", "Collar of the 12.8 cm gun")
    cyl((2.60, FY, 0), (2.915, FY, 0), .325, .235, 12, "mantlet", "Collar of the 12.8 cm gun")
    y, z = GUN75[1:]
    cyl((2.36, y, z), (2.60, y, z), .155, .115, 10, "mantlet", "Collar of the 7.5 cm gun")
    for u, v in ((-.42, .02), (-.30, .33), (.06, .41), (.40, .33), (.40, -.36), (.06, -.41), (-.30, -.33)):
        cyl((2.32, FY + v, u + .03), (2.455, FY + v, u + .03), .062, .050, 6, "steel", "Bolts of the mantlet")
    barrel_kwk44_l36(tank, GUN75[0], y, z, 2.56)
    tank.section("animBarrelModel")
    barrel_pak44(tank, GUN[0], FY, 0., 2.86, "12.8 cm KwK 44 L/55")
    tank.section("gunModel")
    m = np.array(MG)
    cyl(m - (.05, 0, 0), m + (.10, 0, 0), .105, .085, 10, "cast", "Ball of the turret machine gun")
    cyl(m + (.10, 0, 0), m + (.14, 0, 0), .085, .04, 10, "cast", "Ball of the turret machine gun")
    cyl(m + (.12, 0, 0), m + (.30, 0, 0), .021, .021, 6, "jacket", "Machine gun")
    cyl(m + (.30, 0, 0), m + (.38, 0, 0), .014, .022, 6, "gun", "Machine gun", muzzle=1)


if __name__ == "__main__":
    p = build()
    P = np.array(p.TR + p.TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m")
    p.tank.report(ignore=("rod",))
    print("links per side", round(len(p.links()) / len(p.tank.sections["fancyTrackModel"]) / 2, 1))
