"""Bergepanther, the recovery tank on the hulls of the Panther Ausf. D, A and G.

build(kind) loads a fresh Panther, takes off turret and gun and adds what the recovery tank had. Same coordinates as the Panther: x forward from the axis its
turret had, y above the ground, z to the right. None of the reference games has this vehicle: the shapes follow photos and published dimensions.
Run this file to print the box count and size of all four.

    d       Ausf. D of 1943 without a turret, a flat round cover over the ring: NEW
            REBUILT: damaged tanks rebuilt by Seibert in late 1944 with the superstructure, without winch and spade
    early   Ausf. A of autumn 1943: superstructure, 2 cm gun behind a shield on the edge of the front plate, no winch and no spade yet
    late    Ausf. A of 1944: winch below the platform, spade, light crane at the corner of the superstructure
    g       Ausf. G from October 1944: larger crane on the engine deck, flame reducers turned aside, machine gun in a ball mount
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from cat_parts import ball_mount, bow_gun, unit
from open_parts import seat, strip


def load(name, folder, file="model"):
    """A fresh copy of a module of another vehicle, as all of them have the same names."""
    spec = importlib.util.spec_from_file_location(name, HERE.parent / folder / f"{file}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


BASE = load("panther_model", "panther")
LR, PITCH, TR, TZ, AX, WY, TY, PLATES, EARLY, LATE = (getattr(BASE, k) for k in ("LR", "PITCH", "TR", "TZ", "AX", "WY", "TY", "PLATES", "EARLY", "LATE"))
NEW, REBUILT = "new", "rebuilt"
HULL = {"d": "d", "early": "a", "late": "a", "g": "g"}
STATE = {"d": EARLY, "early": EARLY, "late": EARLY, "g": LATE}  # of the Panther whose hull it is
DECK = 1.87
X0, X1, ZW, YS, YT = -1.10, 1.20, 1.23, 2.27, 2.70  # superstructure: ends, half width, upper edge of the steel, of the planks
FLOOR = 2.02  # wooden platform
CREW = (1.27, 1.88, .92)  # opening above driver and radio operator: rear edge, front edge, half width
WELL = (-1.02, 1.12, .98)  # winch well below the superstructure
POST = (1.93, 1.06)  # posts of the machine guns
GX, GY = 1.84, 2.05  # trunnions of the 2 cm gun
GUN_TIP = 3.20
RUNNING = ("leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel", "leftPlates", "rightPlates", "bodyModel")
DROPPED = ("Travel lock", "Tube of the gun brush", "Cleaning rods")
OPEN = ("Superstructure", "Hatches of driver and radio operator", "Periscopes")


def build(kind):
    h = BASE.build(HULL[kind])
    t, hull = h.tank, h.hull
    for name in list(t.sections):
        if name not in RUNNING:
            t.sections[name] = []
    t.sections.pop("mountModel", None)
    t.sections.update({name: [] for name in ("bodyDoorCloseModel", "bodyDoorOpenModel")})
    body = t.sections["bodyModel"]
    other = LATE if STATE[kind] == EARLY else EARLY
    note = None
    for p in body:
        note = p.note = p.note or note
    body[:] = [p for p in body if p.only != other]
    for p in body:
        p.only = None
    strip(t, *DROPPED)
    mg = None
    if kind == "d":
        hatches(t)
        ring_cover(t)
        superstructure(t, only=REBUILT)
        platform(t, 1.93, "bodyModel", only=REBUILT)
    else:
        strip(t, *OPEN, "Stowage boxes", "Jack", "Hooks", "Tow coupling", *(("Periscope of the driver, turns", "Exhaust pipes", "Flame reducers") if kind == "g" else ()),
              *(("Driver's visor",) if kind == "late" else ()))
        open_hull(t, hull)
        crew(t)
        superstructure(t)
        rear(t, hull, kind)
        mg = h.mg
        if kind == "early":
            strip(t, "Ball mount of the bow MG")
            letterbox(t, hull)
            platform(t, FLOOR, "bodyModel")
            light_gun(t, hull)
            mg = None
        else:
            platform(t, FLOOR, "bodyDoorCloseModel")
            winch(t)
            spade(t)
            t.section("gunModel")
            bow_gun(t, mg)
    beam(t, hull, kind)
    posts(t, kind)
    if kind in ("late", "g"):
        crane(t, hull, kind)
    push_plates(t)
    states = (NEW, REBUILT) if kind == "d" else (None,)
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), links=h.links, mg=mg, trunnion=(GX, GY) if kind == "early" else None, hull=hull, states=states, base=h)


def hatches(t):
    """The lids of driver and radio operator open in this vehicle, whose crew looks out of them."""
    body = t.sections["bodyModel"]
    lids = [p for p in body if p.note == "Hatches of driver and radio operator"]
    body[:] = [p for p in body if all(p is not q for q in lids)]
    t.sections["bodyDoorCloseModel"] = lids
    t.section("bodyDoorOpenModel")
    for s in LR:
        q = [(1.14, .33), (1.14, .80), (1.38, .925), (1.70, .80), (1.66, .36), (1.44, .215)]
        for k in ((0, 1, 2, 5), (5, 2, 3, 4)):
            lid = [(q[i][0] - .02, s * (q[i][1] + .66)) for i in k]
            t.add(t.corners([(x, DECK + o, z) for o in (.09, .12) for x, z in lid], "hatch"), "Hatches, raised and turned aside")
            t.add(t.corners([(q[i][0], DECK + o, s * q[i][1]) for o in (-.005, .006) for i in k], "hole"), "Open hatches")
        t.rod((1.40, DECK, s * .93), (1.40, DECK + .10, s * .93), .05, "steel", "Pivots of the hatches")
    t.section("bodyModel")


def ring_cover(t):
    """Flat round sheet steel cover, 20 cm high, in two halves: the rear one opens forwards."""
    t.section("bodyModel")
    t.cyl((0, DECK - .01, 0), (0, DECK + .19, 0), 1.03, 1.03, 16, "ringcover", "Cover over the turret ring", only=NEW)
    t.cyl((0, DECK + .19, 0), (0, DECK + .205, 0), 1.045, 1.04, 16, "ringcover", flat=1, only=NEW)
    for z in (-.75, -.25, .25, .75):
        t.box(-.06, .06, DECK + .20, DECK + .225, z - .035, z + .035, "steel", "Hinges of the cover", only=NEW)
    t.rod((-.80, DECK + .23, -.10), (-.80, DECK + .23, .10), .03, "steel", "Handle", only=NEW)


def open_hull(t, hull):
    """The hull of the series vehicles had no roof above the crew and below the platform: side walls, front and bars between the openings replace the closed one."""
    t.section("bodyModel")
    add, P8, wide = t.add, t.corners, hull.wide
    glacis = lambda y: 2.04 + (DECK - y) / .712
    low = 1.43
    for s in LR:
        for a, b, z in ((-1.20, WELL[1], WELL[2]), (WELL[1], CREW[1], CREW[2])):
            q = [(a, low, z), (b, low, z), (b, DECK, z), (a, DECK, z)]
            o = [(a, low, wide(low)), (b, low, wide(low)), (b, DECK, wide(DECK)), (a, DECK, wide(DECK))]
            add(P8([(x, y, s * k) for x, y, k in q] + [(x, y, s * k) for x, y, k in o], "paint"), "Superstructure")
    q = [(CREW[1], low), (glacis(low), low), (glacis(DECK), DECK), (CREW[1], DECK)]
    add(P8([(x, y, -wide(y)) for x, y in q] + [(x, y, wide(y)) for x, y in q], "paint"), "Superstructure")
    t.box(-1.20, WELL[0], low, DECK, -WELL[2], WELL[2], "paint", "Superstructure")
    t.box(WELL[1], CREW[0], DECK - .06, DECK, -CREW[2], CREW[2], "paint", "Bar between the openings")
    t.box(-1.05, CREW[1], low + .01, low + .03, -WELL[2], WELL[2], "floor", "Floor of the sponsons")


def crew(t):
    """Seats, levers and the folding canvas above them."""
    t.section("bodyModel")
    for s in LR:
        seat(t, (1.42, 1.60, s * .52), floor=1.45)
    for z in (-.70, -.36):
        t.rod((1.70, 1.46, z), (1.66, 1.76, z), .03, "steel", "Steering levers", up=(0, 0, 1))
    t.box(1.74, 1.87, 1.50, 1.78, -.28, .24, "radio", "Instruments", dials=0)
    a, b, w = CREW
    t.section("bodyDoorCloseModel")
    for x0, x1, y0, y1 in ((a - .05, a + .20, 1.90, 1.965), (a + .20, b - .15, 1.965, 1.96), (b - .15, b + .05, 1.96, 1.885)):
        t.side([(x0, DECK - .005), (x1, DECK - .005), (x1, y1), (x0, y0)], -w - .05, w + .05, "canvas", "Folding canvas above the crew")
    t.section("bodyDoorOpenModel")
    t.rod((a - .02, DECK + .05, -w), (a - .02, DECK + .05, w), .09, "canvas", "Canvas, folded back")
    t.section("bodyModel")


def superstructure(t, only=None):
    """Low steel walls with planks that fold down on all four sides."""
    t.section("bodyModel")
    box, rod = t.box, t.rod
    w, e = .035, dict(only=only)
    for s in LR:
        box(X0, X1, DECK - .01, YS, min(s * ZW, s * (ZW - w)), max(s * ZW, s * (ZW - w)), "steelwall", "Steel walls of the superstructure", **e)
        box(X0, X1, YS, YT, min(s * (ZW - .005), s * (ZW - .055)), max(s * (ZW - .005), s * (ZW - .055)), "planks", "Plank walls, fold down", **e)
        for x in (-.72, .05, .80):
            rod((x, YS - .09, s * (ZW + .008)), (x, YT - .01, s * (ZW + .008)), .065, "strap", "Iron straps and hinges", up=(0, 0, s), h=.02, **e)
        for x in (-.95, -.40, .15, .70, 1.06):
            rod((x, DECK, s * (ZW - .16)), (x, YS - .01, s * (ZW - .05)), .035, "steelwall", "Braces of the steel walls", h=.05, **e)
    for x, d in ((X0, 1), (X1, -1)):
        a, b = sorted((x, x + d * w))
        box(a, b, DECK - .01, YS, -ZW + w, ZW - w, "steelwall", "Steel walls of the superstructure", **e)
        a, b = sorted((x + d * .005, x + d * .055))
        box(a, b, YS, YT, -ZW + .06, ZW - .06, "planks", "Plank walls, fold down", **e)
        for z in (-.62, .62):
            rod((x - d * .008, YS - .09, z), (x - d * .008, YT - .01, z), .065, "strap", "Iron straps and hinges", up=(-d, 0, 0), h=.02, **e)
        for s in LR:  # latches at the corners
            rod((x - d * .01, YT - .07, s * (ZW - .17)), (x - d * .01, YT - .07, s * (ZW + .015)), .04, "steel", "Latches", h=.05, **e)
    rod((X0 + .03, YS - .03, 0), (X1 - .03, YS - .03, 0), .05, "steelwall", "Bar between the walls", h=.06, **e)


def platform(t, y, section, only=None):
    """Wooden floor with what the crew kept on it: snatch blocks and a coil of cable."""
    t.section(section)
    for x0, x1 in ((X0 + .04, .02), (.03, X1 - .04)):
        t.box(x0, x1, y - .04, y, -ZW + .05, ZW - .05, "planks", "Wooden platform", only=only, floor=1)
    for x, z in ((-.72, .74), (-.30, .82)):
        t.cyl((x, y, z), (x, y + .13, z), .17, .17, 8, "block", "Snatch blocks", flat=1, only=only)
        t.cyl((x, y + .13, z), (x, y + .17, z), .06, .05, 6, "steel", only=only)
        t.rod((x + .14, y + .06, z), (x + .32, y + .06, z), .08, "steel", h=.05, only=only)
    c = np.array((.62, y + .035, -.68))
    for r, k in ((.34, 0.), (.25, .065)):
        ring = [c + (np.cos(a) * r, k, np.sin(a) * r) for a in np.linspace(0, 2 * np.pi, 9)]
        for a, b in zip(ring, ring[1:]):
            t.rod(a, b, .07, "cable", "Coil of cable on the platform", only=only)
    t.section("bodyModel")


def winch(t):
    """40 t winch in the well: cable drum, two capstan drums under their bridge, sheave and the batteries beside it."""
    t.section("bodyModel")
    cyl, box, rod = t.cyl, t.box, t.rod
    drum = (.56, 1.86)
    cyl((*drum, .08), (*drum, .80), .33, .33, 12, "drum_cable", "Cable drum of the winch")
    for z in (.04, .80):
        cyl((*drum, z), (*drum, z + .04), .40, .40, 12, "winch", flat=1)
    for z0 in (-.72, .10):
        cyl((-.22, 1.78, z0), (-.22, 1.78, z0 + .52), .30, .30, 12, "drum_cable", "Capstan drums of the winch")
        for z in (z0 - .03, z0 + .52):
            cyl((-.22, 1.78, z), (-.22, 1.78, z + .03), .35, .35, 12, "winch", flat=1)
        box(-.27, -.13, 2.05, 2.15, z0 + .16, z0 + .36, "winch", "Cable guards")
    t.side([(-.95, 1.46), (-.55, 1.46), (-.52, 1.90), (-.66, 2.06), (-.86, 2.06), (-.95, 1.96)][:4], -.74, .78, "winch", "Gear case of the winch")
    t.side([(-.95, 1.46), (-.66, 2.06), (-.86, 2.06), (-.95, 1.96)], -.74, .78, "winch")
    cyl((.50, 1.70, -.42), (.50, 1.76, -.42), .30, .30, 12, "winch", "Cable sheave", flat=1)
    cyl((.50, 1.76, -.42), (.50, 1.82, -.42), .05, .04, 6, "steel")
    rod((.50, 1.75, -.12), (.52, 1.78, .10), .03, "cable", "Cable to the sheave")
    rod((-.22, 2.09, .82), (-1.02, 2.09, .30), .035, "cable", "Cable to the rear")
    for z in (-.80, -.50):
        box(.84, 1.06, 1.46, 1.70, z - .12, z + .12, "battery", "Batteries")
    # the boards of the platform stand against the front wall while the winch is open
    t.section("bodyDoorOpenModel")
    for i in range(2):
        t.side([(1.04 + i * .05, FLOOR - .25), (1.08 + i * .05, FLOOR - .25), (1.13 + i * .03, 2.62 - i * .05), (1.09 + i * .03, 2.62 - i * .05)], -1.10 + i * .12, 1.02 + i * .1, "planks", "Boards of the platform, set aside", floor=1)
    t.section("bodyModel")


def letterbox(t, hull):
    """Flap of the bow machine gun in the front plate, as on the Ausf. D."""
    N = unit((.712, 1, 0))
    at = lambda x, z, o: np.array((x, hull.front(x), z)) + N * o
    q = [(2.37, .42), (2.62, .42), (2.62, .56), (2.37, .56)]
    t.section("bodyModel")
    t.add(t.corners([at(x, z, -.02) for x, z in q] + [at(x, z, .04) for x, z in q], "cast"), "Flap of the bow MG")


def light_gun(t, hull):
    """2 cm gun on the upper edge of the front plate: it looks out of a housing welded to the hull; the shield above turns with it and has a window for the sight."""
    t.section("bodyModel")
    add, P8, rod, cyl = t.add, t.corners, t.rod, t.cyl
    f = hull.front
    for s in LR:  # cheeks of the housing, spread to the rear
        q = [(2.34, f(2.34) - .01, s * .135), (1.90, DECK - .01, s * .33), (1.90, 2.19, s * .27), (2.13, 2.19, s * .125)]
        add(P8(q + [(x, y, z + s * .028) for x, y, z in q], "gunhouse"), "Housing of the 2 cm gun", tw=1)
    add(P8([(1.90, 2.185, -.29), (2.14, 2.185, -.145), (2.14, 2.185, .145), (1.90, 2.185, .29), (1.90, 2.21, -.29), (2.14, 2.21, -.145), (2.14, 2.21, .145), (1.90, 2.21, .29)], "gunhouse"))
    rod((1.80, DECK - .25, 0), (1.80, GY - .10, 0), .12, "steel", "Pedestal of the gun")
    t.section("turretModel")
    lean = lambda y: 2.02 - (y - 2.25) * .55
    for y0, y1, z0, z1 in ((2.25, 2.46, -.31, .31), (2.57, 2.72, -.31, .31), (2.46, 2.57, -.31, -.11), (2.46, 2.57, .11, .31)):  # around the window
        q = [(lean(y0), y0, z0), (lean(y0), y0, z1), (lean(y1), y1, z1), (lean(y1), y1, z0)]
        add(P8([(x - .02, y, z) for x, y, z in q] + q, "gunshield"), "Shield of the 2 cm gun")
    for s in LR:  # sides bent back
        q = [(lean(2.25), 2.25, s * .31), (1.80, 2.22, s * .60), (1.58, 2.64, s * .44), (lean(2.72), 2.72, s * .31)]
        add(P8(q + [(x - .02, y, z) for x, y, z in q], "gunshield"), "Sides of the shield", tw=1)
        rod((1.80, GY - .08, s * .09), (1.84, GY + .10, s * .09), .035, "steel", "Fork of the gun", h=.10)
        rod((1.80, GY + .08, s * .09), (lean(2.36) - .02, 2.36, s * .24), .03, "steel", "Stays of the shield")
    t.section("barrelModel")
    t.box(1.36, 1.97, GY - .055, GY + .065, -.055, .055, "gun", "2 cm KwK 30, receiver")
    t.box(1.55, 1.70, GY + .06, GY + .20, -.03, .03, "gun", "Magazine")
    t.box(1.28, 1.36, GY - .07, GY + .07, -.07, .07, "leather", "Shoulder rest")
    rod((1.72, GY + .05, -.045), (1.72, 2.52, -.045), .035, "steel", "Gun sight", up=(0, 0, 1))
    rod((1.62, 2.52, -.045), (1.88, 2.52, -.045), .055, "steel")
    t.section("animBarrelModel")
    cyl((1.95, GY, 0), (2.20, GY, 0), .040, .034, 8, "barrel2", "2 cm KwK 30")
    cyl((2.20, GY, 0), (GUN_TIP - .16, GY, 0), .026, .022, 6, "barrel2")
    cyl((GUN_TIP - .16, GY, 0), (GUN_TIP, GY, 0), .024, .036, 6, "barrel2")
    t.section("bodyModel")


def posts(t, kind):
    """Posts with a swinging arm for a machine gun beside the hatches; the Ausf. G had only the right one."""
    t.section("bodyModel")
    x, z = POST
    for s in (1,) if kind == "g" else LR:
        t.cyl((x, DECK - .01, s * z), (x, DECK + .05, s * z), .075, .065, 8, "cast", "Posts of the machine gun", flat=1)
        t.rod((x, DECK + .04, s * z), (x, 2.24, s * z), .055, "steel", up=(0, 0, 1))
        tip = gun_post(kind)
        if s > 0:  # the arm is swung in with the gun
            t.rod((x, 2.20, s * z), (tip[0], 2.20, tip[2]), .05, "steel", "Arm of the machine gun")
            t.rod((tip[0], 2.17, tip[2]), (tip[0], tip[1] - .06, tip[2]), .04, "steel", up=(0, 0, 1))
            for a in LR:
                t.rod((tip[0], tip[1] - .07, tip[2] + a * .01), (tip[0], tip[1] + .01, tip[2] + a * .04), .02, "steel", "Fork of the machine gun")
        else:
            t.rod((x, 2.20, s * z), (x - .42, 2.20, s * (z + .02)), .05, "steel", "Arm of the machine gun, turned back")


def gun_post(kind):
    """The point about which the machine gun on the right post turns; beside the 2 cm gun its arm is not swung in as far."""
    return np.array((POST[0], 2.32, .80 if kind == "early" else .52))


def beam(t, hull, kind):
    """Wooden beam to push with: on the right side at first, later on brackets at the left wall."""
    t.section("bodyModel")
    box, rod = t.box, t.rod
    if kind == "d":
        a, b, z0, z1, y0 = -1.95, 1.35, 1.07, 1.40, 1.91
        box(a, b, y0, y0 + .30, z0, z1, "beam", "Beam for pushing", only=NEW)
        for x in (-1.45, .95):
            rod((x, y0 - .03, z0 - .05), (x, y0 - .03, z1 + .05), .05, "steel", "Brackets of the beam", h=.05, only=NEW)
            rod((x, y0 - .05, z1 + .03), (x, y0 + .34, z1 + .03), .03, "steel", up=(0, 0, 1), only=NEW)
            rod((x, y0 + .32, z0 - .05), (x, y0 + .32, z1 + .05), .05, "steel", h=.025, only=NEW)
        return
    s = 1 if kind == "early" else -1  # moved to the left side in December 1943
    a, b, z0, z1, y0 = -1.45, 1.20, 1.265, 1.55, 1.93
    box(a, b, y0, y0 + .29, min(s * z0, s * z1), max(s * z0, s * z1), "beam", "Beam for pushing")
    for x in (-.95, .05, 1.02):
        rod((x, y0 - .025, s * (z0 - .05)), (x, y0 - .025, s * (z1 + .03)), .05, "steel", "Brackets of the beam", h=.05)
        rod((x, y0 - .04, s * (z1 + .025)), (x, y0 + .33, s * (z1 + .025)), .04, "steel", up=(0, 0, 1))
        rod((x, y0 + .32, s * (z1 + .025)), (x, YS + .12, s * (ZW + .02)), .03, "steel")
        rod((x, y0 - .03, s * (z1 - .02)), hull.on(x, 1.72, s, .01), .035, "steel")


def push_plates(t):
    t.section("bodyModel")
    for s in LR:
        c = np.array((3.30, .985, s * .58))
        t.box(c[0] - .02, c[0] + .035, c[1] - .13, c[1] + .13, c[2] - .13, c[2] + .13, "pushplate", "Plates for pushing")


def rear(t, hull, kind):
    """Cable guide on the edge of the deck, cradles for the tow bars, towing bracket, long or turned exhausts."""
    t.section("bodyModel")
    add, P8, box, rod, cyl, side = t.add, t.corners, t.box, t.rod, t.cyl, t.side
    r = hull.rear
    M = unit((-1, -.543, 0))
    back = lambda y, z, o=0.: np.array((r(y), y, z)) + M * o
    if kind != "early":
        q = [back(1.50, -.20), back(1.50, .20), back(1.86, .20), back(1.86, -.20)]
        add(P8([p - M * .01 for p in q] + [p + M * .025 for p in q], "cast"), "Base of the cable guide")
        for s in LR:
            side([(-3.30, 1.80), (-3.05, 1.86), (-3.05, 2.12), (-3.36, 2.16)], *sorted((s * .11, s * .14)), "cast", "Cable guide")
        side([(-3.05, 1.86), (-2.90, 1.86), (-2.90, 1.90), (-3.05, 2.12)], -.14, .14, "cast")
        cyl((-3.27, 1.99, -.105), (-3.27, 1.99, .105), .125, .125, 10, "roller", "Roller of the cable guide", flat=1)
        rod((-3.39, 1.97, 0), (-3.43, 1.52, 0), .035, "cable", "End of the winch cable")
        rod((-3.43, 1.54, 0), (-3.43, 1.36, 0), .10, "steel", h=.07)
    for s in LR:  # cradles on the edge of the deck
        for z in (.75, .91):
            box(-3.17, -3.13, DECK - .12, 2.13, min(s * (z - .03), s * (z + .03)), max(s * (z - .03), s * (z + .03)), "cast", "Cradles for the tow bars")
        box(-3.17, -3.13, DECK - .12, 1.95, min(s * .72, s * .94), max(s * .72, s * .94), "cast")
        # tow bars lie along the deck
        z = s * 1.08
        rod((-2.95, 1.955, z), (-1.18, 1.955, z), .075, "towbar", "Tow bars")
        rod((-3.10, 1.955, z), (-2.93, 1.955, z), .12, "steel", h=.07)
        rod((-1.20, 1.955, z), (-1.12, 1.955, z), .12, "steel", h=.07)
        # towing bracket in the middle of the rear plate
        side([(r(.90) - .0, .87), (r(1.18), 1.18), (-3.27, 1.17), (-3.34, 1.02)], *sorted((s * .085, s * .125)), "cast", "Towing bracket")
    rod((-3.25, 1.10, -.17), (-3.25, 1.10, .17), .06, "steel", "Towing pin")
    if kind == "late":  # the pipes end above the deck, in front of the spade
        for z in (-.34, .34):
            a = back(1.82, z, .10)
            rod(a - (0, .03, 0), (a[0] - .12, 2.12, z), .085, "pipe", "Longer exhaust pipes", up=(1, 0, 0))
    if kind == "g":
        for s in LR:
            z = s * .34
            a, b, c = back(1.36, z, .10), back(1.84, z, .12), np.array((-3.18, 2.05, s * .52))
            rod(a, b, .09, "pipe", "Longer exhaust pipes", up=M)
            rod(b - (0, .02, 0), c, .09, "pipe")
            e = np.array((-3.44, 2.58, s * .56))
            d = unit(e - c)
            cyl(c - d * .03, e, .125, .125, 8, "flame", "Flame reducers, turned aside")
            cyl(e - d * .005, e + d * .005, .10, .10, 8, "hole")


def spade(t):
    """The large spade of 1944, raised: two arms from the lower rear plate, five strips of blade, a folded plate above them."""
    t.section("bodyModel")
    add, P8, box, side, rod = t.add, t.corners, t.box, t.side, t.rod
    H, F = np.array((-2.62, .66)), np.array((-3.62, 1.50))  # hinge, flange at the end of the arms
    along = (F - H) / np.linalg.norm(F - H)
    across = np.array((along[1], -along[0]))  # rearwards
    across *= -np.sign(across[0]) * 1.
    P = lambda a, b: F + along * a + across * b  # from the flange: on along the arms, out to the rear
    for s in LR:
        z = sorted((s * .625, s * .755))
        side([H - across * .13, H + across * .17, F + across * .24, F - across * .22], *z, "spade", "Arms of the spade")
        for o in (.56, .82):
            box(-2.80, -2.46, .50, .84, *sorted((s * (o - .03), s * (o + .03))), "cast", "Hinges of the spade")
        rod((H[0], H[1], s * .52), (H[0], H[1], s * .86), .08, "steel", "Pin of the spade")
    q = [P(-.02, -.24), P(.03, -.24), P(.03, .27), P(-.02, .27)]
    side(q, -.81, .81, "spade", "Flange of the spade")
    for i in range(-2, 3):  # blade: the middle strip is the longest
        z0, z1, short = i * .30 - .147, i * .30 + .147, abs(i) * .07
        knee, tip = P(.30, .02), P(1.42 - short, .62 - short * .4)
        low = P(.03, .25)
        side([P(.03, -.02), low, P(.42, .30), knee], z0, z1, "spade", "Blade of the spade", strip=1)
        side([knee, P(.42, .30), tip + (-.02, -.03), tip], z0, z1, "spade", strip=1)
    for s in LR:  # wings beside the blade
        knee, tip = P(.34, .02), P(.86, .30)
        side([knee, P(.42, .10), tip + (-.02, -.03), tip], *sorted((s * .752, s * 1.06)), "spade", "Wings of the spade")
        # folded plate above, highest in the middle
        a, b = P(.06, -.10), P(.34, -.16)
        ridge, end = P(.80, -.66), P(.66, -.50)
        quad = lambda p, k: (p[0], p[1], s * k)
        add(P8([quad(a, 0), quad(a, .95), quad(b, 1.02), quad(b, 0)] + [quad(p + across * .035, k) for p, k in ((a, 0), (a, .95), (b, 1.02), (b, 0))], "spade"), "Upper plate of the spade", tw=1)
        add(P8([quad(b, 0), quad(b, 1.02), quad(end, 1.12), quad(ridge, 0)] + [quad(p + across * .035, k) for p, k in ((b, 0), (b, 1.02), (end, 1.12), (ridge, 0))], "spade"), tw=1)
        side([P(.06, -.08), P(.30, .02), P(.34, -.14), P(.10, -.12)], *sorted((s * .42, s * .46)), "spade", "Braces of the spade")


def crane(t, hull, kind):
    """Crane as carried along: its boom is swung forwards over the superstructure, so that it stays within the width of the vehicle."""
    t.section("bodyModel")
    rod, cyl, box = t.rod, t.cyl, t.box
    if kind == "late":  # 1.5 t, upright at the right rear corner of the superstructure
        foot, top = np.array((-1.19, 1.90, 1.15)), np.array((-1.19, 3.38, 1.10))
        box(-1.27, -1.11, DECK, 2.12, 1.06, 1.25, "cast", "Foot of the crane")
        cyl(foot, top, .045, .04, 8, "crane", "Upright of the crane")
        rod(top, (-2.90, DECK + .02, .30), .045, "crane", "Stay of the crane")
        boom, tip, r = np.array((-1.13, 2.22, 1.15)), np.array((.86, 3.52, .86)), .045
        rod((-3.0, DECK + .01, .30), (-2.80, DECK + .01, .30), .10, "steel", h=.05)
    else:  # 2 t, tripod in sockets on the right half of the engine deck
        top, r = np.array((-1.62, 3.55, .78)), .05
        for p in ((-1.32, 1.10), (-2.52, 1.12), (-1.62, .46)):
            cyl((p[0], DECK, p[1]), (p[0], DECK + .07, p[1]), .07, .06, 8, "cast", "Sockets of the crane", flat=1)
            rod((p[0], DECK + .05, p[1]), top, .06, "crane", "Tripod of the crane", up=(1, 0, 0) if p[0] < -2 else (0, 1, 0))
        cyl(top - (0, .12, 0), top + (0, .34, 0), .05, .05, 8, "crane")
        boom, tip = np.array((-1.30, 2.02, 1.06)), np.array((.62, 3.55, .84))
    cyl(boom, tip, r, r, 8, "crane", "Boom of the crane")
    d = unit(tip - boom)
    box(boom[0] - .07, boom[0] + .07, boom[1] - .07, boom[1] + .07, boom[2] - .06, boom[2] + .06, "steel", "Hinge of the boom")
    cyl(tip - d * .05 - (0, 0, .07), tip - d * .05 + (0, 0, .07), .09, .09, 8, "roller", "Sheave of the boom", flat=1)
    n = 7
    for i in range(n):  # chain from the head to the tip
        a, b = top + (tip - top) * (i + .08) / n, top + (tip - top) * (i + .92) / n
        rod(a, b, .035 if i % 2 else .02, "chain", "Chain of the boom", h=.02 if i % 2 else .035)
    hook = tip - (0, .10, 0)
    rod(hook, hook - (0, .26, 0), .03, "chain", "Chain hoist", up=(1, 0, 0))
    box(hook[0] - .07, hook[0] + .07, hook[1] - .44, hook[1] - .24, hook[2] - .05, hook[2] + .05, "hoist")
    rod(hook - (0, .43, 0), hook - (0, .58, 0), .05, "steel", "Hook", up=(1, 0, 0), h=.03)


if __name__ == "__main__":
    for k in HULL:
        v = build(k)
        print("==", k)
        v.tank.report(ignore=("rod",))
        print({s: len(v.tank.scene(variant=s)) for s in v.states})
