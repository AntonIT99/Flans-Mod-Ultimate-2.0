"""Sturmgeschuetz III in metres: x forward, y above the ground, z to the right. The hull is that of the Pz.Kpfw. III of panzer_iii, in the same coordinates.

build(kind) takes hull and running gear of the matching Panzer III and sets a superstructure with its gun on it. superstructure_g, mantlets and the roof fittings are functions
of their own that only need a Model, so that another hull can carry them (shift moves them).
Shapes were measured on reference meshes and checked against published dimensions. Run this file to print the box count and size of every version.
"""
import copy
import functools
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model

KINDS = ("a", "b", "c", "d", "e", "f", "f8", "g", "h42")
# class and item, title, skin, month of the model, definition
NAMES = {
    "a": ("StuG3A", "Sturmgeschuetz III Ausf. A", "stug_iii_ausf_a", "spring 1940", "StuG III Ausf A"),
    "b": ("StuG3B", "Sturmgeschuetz III Ausf. B", "stug_iii_ausf_b", "winter 1940", "StuG III Ausf B"),
    "c": ("StuG3C", "Sturmgeschuetz III Ausf. C", "stug_iii_ausf_c", "spring 1941", "StuG III Ausf C"),
    "d": ("StuG3D", "Sturmgeschuetz III Ausf. D", "stug_iii_ausf_d", "summer 1941", "StuG III Ausf D"),
    "e": ("StuG3E", "Sturmgeschuetz III Ausf. E", "stug_iii_ausf_e", "winter 1941", "StuG III Ausf E"),
    "f": ("StuG3F", "Sturmgeschuetz III Ausf. F", "stug_iii_ausf_f", "spring and summer 1942", "StuG III Ausf F"),
    "f8": ("StuG3F8", "Sturmgeschuetz III Ausf. F/8", "stug_iii_ausf_f8", "autumn 1942", "StuG III Ausf F8"),
    "g": ("StuG3G", "Sturmgeschuetz III Ausf. G", "stug_iii_ausf_g", "spring 1943 and summer 1944", "StuG III Ausf G"),
    "h42": ("StuH42", "Sturmhaubitze 42", "stuh_42", "spring 1943 and summer 1944", "StuH 42"),
}
SLOPED = ("g", "h42")  # with the superstructure of the Ausf. G
SKIRTED = SLOPED
LR = (-1, 1)
EARLY, LATE = "early", "late"  # states of the Ausf. G: box mantlet and hinged MG shield, and the cast mantlet with the remote MG; of the Ausf. F: L/43 and two lamps, L/48 and welded plates
TROPICAL = "tropical"  # state of the Ausf. D with raised covers on the engine deck
PLATES = "plates"
U, G = 16., -10.
TX, TY, GZ = 1.05, 1.52, .12  # pivot of the gun: trunnions, and its place to the right of the middle
SY = 1.548  # height of the short gun
CX, CZ = .03, -.60  # cupola of the Ausf. G
MOUNT = (.34, 2.17, .66)  # where the loader's machine gun turns
CACHE = {}


def script(folder, name="model"):
    """The script of a finished vehicle, loaded once."""
    if folder not in CACHE:
        spec = importlib.util.spec_from_file_location(folder, Path(__file__).resolve().parents[1] / folder / f"{name}.py")
        CACHE[folder] = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(CACHE[folder])
    return CACHE[folder]


III = script("panzer_iii")
panzer = functools.cache(III.build)  # its parts are only copied
PITCH, TZ, HW, SW = III.PITCH, III.TZ, III.HW, III.SW


def borrow(t, parts, skip=(), only=None, shift=(0, 0, 0), state=None):
    """Copies parts of a finished vehicle into the current section. skip and only name groups of parts, a group is the parts after a note."""
    note = None
    for p in parts:
        note = p.note or note
        if note in skip or only is not None and note not in only:
            continue
        p = copy.copy(p)
        p.note = note
        move(p, shift)
        if state:
            p.only = state
        t.add(p)


def move(p, shift):
    shift = np.array(shift, float) * U
    if shift.any():
        p.P = (p.P + shift).round(3)
        if hasattr(p, "cen"):
            p.cen = p.cen + shift


def moved(t, shift, make, *args, **extra):
    """Runs a function that adds parts to t and moves what it added."""
    before = {k: len(v) for k, v in t.sections.items()}
    result = make(t, *args, **extra)
    for k, v in t.sections.items():
        for p in v[before.get(k, 0):]:
            move(p, shift)
    return result


def sbox(t, s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
    """A box of side s, z0 and z1 measured outwards from the middle."""
    return t.box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)


def spare(t, c, along, out, n, width=.40, step=.12, **extra):
    """A row of n spare links with the middle c: along is the direction of the row, out points away from the armour."""
    c, along, out = (np.array(v, float) / (1 if k == 0 else np.linalg.norm(v)) for k, v in enumerate((c, along, out)))
    t.rod(c - along * n * step / 2 + out * .03, c + along * n * step / 2 + out * .03, width, "spare", "Spare links", up=out, h=.045, **extra)
    for i in range(n):
        q = c + along * step * (i - (n - 1) / 2)
        t.rod(q + out * .04, q + out * .11, .06, "sparehorn", up=along, h=.045, **extra)


# ------------------------------------------------------------------ superstructure of the Ausf. G
def roof_g(x, z):
    """Height of the roof: level in the middle, falling to the front and to both sides."""
    top = np.interp(x, (.12, .46), (1.99, 1.91))
    return np.interp(abs(z), (np.interp(x, (.12, .46), (.33, .71)), 1.145), (top, 1.83))


def superstructure_g(t, floor=1.25, front=True):
    """Fighting compartment of the Ausf. G with sloping sides, from its rear wall at x = -.44 to the front plates at x = 1.82, without roof fittings and gun.

    floor: height to which the boxes reach down inside the track guards. front: with the low part beside the gun that covers the driver. The opening for the gun lies between
    z = -.32 and z = .56.
    """
    X = (-.44, .12, .46, .98)
    for x0, x1 in zip(X, X[1:]):
        a, b = ((.33, .33) if x1 < .2 else (.33, .71) if x1 < .5 else (.71, .71))
        t.add(t.corners([(x0, floor, -a), (x1, floor, -b), (x1, roof_g(x1, 0), -b), (x0, roof_g(x0, 0), -a), (x0, floor, a), (x1, floor, b), (x1, roof_g(x1, 0), b), (x0, roof_g(x0, 0), a)], "paint"), "Superstructure", rims=(X[0], X[-1]))
        for s in LR:
            t.add(t.corners([(x0, floor, s * a), (x1, floor, s * b), (x1, roof_g(x1, 0), s * b), (x0, roof_g(x0, 0), s * a),
                             (x0, 1.30, s * 1.235), (x1, 1.30, s * 1.235), (x1, 1.83, s * 1.145), (x0, 1.83, s * 1.145)], "paint"), "Superstructure", rims=(X[0], X[-1]))
    for s in LR:
        sbox(t, s, -.44, .98, 1.31, 1.345, 1.20, 1.262, "steel", "Flange of the superstructure")
        # the sides run out in front as a wedge on the track guards
        t.add(t.corners([(.98, 1.28, s * .94), (1.58, 1.28, s * .94), (1.58, 1.315, s * .94), (.98, 1.80, s * .94),
                         (.98, 1.28, s * 1.235), (1.58, 1.28, s * 1.235), (1.58, 1.315, s * 1.23), (.98, 1.80, s * 1.15)], "paint"), "Side armour in front")
    if front:
        for z0, z1 in ((-SW, -.335), (.575, SW)):
            t.side([(.98, 1.19), (1.82, 1.19), (1.725, 1.54), (.98, 1.83)], z0, z1, note="Front plates")
    # cheeks beside the gun
    for z0, z1 in ((-.345, -.31), (.55, .585)):
        t.side([(.98, 1.19), (1.76, 1.19), (1.70, 1.54), (.98, 1.60)], z0, z1, "paint", "Cheeks beside the gun")
        t.side([(.98, 1.59), (1.67, 1.54), (1.46, 1.915), (.98, 1.915)], z0, z1, "paint")


def front_plates(t, mat="plate", note="Armour bolted on the front", **extra):
    """30 mm plates bolted on the 50 mm of the superstructure front."""
    face = lambda y: 1.82 - (y - 1.21) * .28
    for z0, z1, y0, y1 in ((.60, .93, 1.235, 1.55), (-.93, -.36, 1.43, 1.55), (-.36, -.345, 1.235, 1.43), (-.93, -.84, 1.235, 1.43)):
        t.side([(face(y0), y0), (face(y0) + .03, y0), (face(y1) + .03, y1), (face(y1), y1)], z0, z1, mat, note, **extra)


def driver_visor(t, **extra):
    t.side([(1.78, 1.25), (1.885, 1.25), (1.865, 1.335), (1.77, 1.335)], -.80, -.38, "visor", "Driver's visor", **extra)
    t.side([(1.77, 1.335), (1.93, 1.335), (1.865, 1.42), (1.75, 1.42)], -.82, -.36, "visor", **extra)


def cupola_g(t, deflector=LATE):
    """Commander's cupola with eight periscopes, its hatch, and the cast shot deflector of October 1943."""
    c = lambda y: (CX, y, CZ)
    t.cyl(c(1.80), c(2.02), .385, .385, 16, "cast", "Commander's cupola", flat=1)
    t.cyl(c(2.02), c(2.08), .29, .29, 10, "dark")
    t.cyl(c(2.08), c(2.105), .345, .335, 12, "cast", flat=1)
    for i in range(8):
        a = np.radians(i * 45)
        d = np.array((np.cos(a), 0, np.sin(a)))
        t.rod(np.array(c(2.05)) + d * .27, np.array(c(2.05)) + d * .345, .15, "periscope", "Vision blocks", h=.075)
    if deflector:
        for s in LR:
            t.add(t.corners([(.06, 1.82, CZ + s * .46), (.80, 1.88, CZ + s * .03), (.74, 1.945, CZ + s * .02), (.06, 2.015, CZ + s * .42),
                             (.06, 1.82, CZ), (.80, 1.88, CZ), (.74, 1.945, CZ), (.06, 2.015, CZ)], "cast"), "Shot deflector", only=deflector)
    t.section("bodyDoorCloseModel")
    t.cyl(c(2.10), c(2.128), .275, .26, 12, "lid", "Commander's hatch, closed", flat=1)
    t.section("bodyDoorOpenModel")
    t.cyl((CX - .30, 2.38, CZ), (CX - .33, 2.38, CZ), .26, .275, 12, "lid", "Commander's hatch, open", flat=1)
    t.box(CX - .20, CX + .20, 2.10, 2.11, CZ - .20, CZ + .20, "hole")
    t.section("bodyModel")


def loader_hatch_g(t):
    """Two flaps across the vehicle on the sloping right of the roof."""
    def flap(x0, x1, mat):
        q = [(x, z, roof_g(x, z)) for z in (.35, .97) for x in (x0, x1)]
        low, high = [(x, y - .01, z) for x, z, y in q], [(x, y + .022, z) for x, z, y in q]
        t.add(t.corners([low[0], low[1], high[1], high[0], low[2], low[3], high[3], high[2]], mat))

    t.section("bodyDoorCloseModel")
    flap(-.41, -.145, "hatch")
    flap(-.135, .13, "hatch")
    t.sections["bodyDoorCloseModel"][-2].note = "Loader's hatch, closed"
    t.section("bodyDoorOpenModel")
    for x0, x1 in ((-.415, -.44), (.135, .16)):
        y0, y1 = roof_g(x0, .35), roof_g(x0, .97)
        e = np.sign(x1 - x0) * .05
        t.add(t.corners([(x0, y0, .35), (x1, y0, .35), (x1 + e, y0 + .27, .35), (x0 + e, y0 + .27, .35), (x0, y1, .97), (x1, y1, .97), (x1 + e, y1 + .27, .97), (x0 + e, y1 + .27, .97)], "hatch"), "Loader's hatch, open")
    flap(-.40, .12, "hole")
    t.section("bodyModel")


def sight_g(t):
    """Periscope sight of the gunner in its opening of the roof."""
    t.box(.50, .92, 1.90, 1.925, -.56, -.30, "steel", "Cover of the sight")
    t.box(.58, .67, 1.92, 2.03, -.47, -.38, "periscope", "Sight", head=1)


def ventilator_rear(t):
    t.cyl((-.43, 1.755, 0), (-.50, 1.755, 0), .135, .125, 10, "cast", "Ventilator", flat=1)


def mg_shield(t, state=EARLY):
    """Hinged shield in front of the loader's hatch with an opening for the machine gun."""
    x = lambda y: .44 - (y - 1.92) * .34
    z0, z1, m = .30, 1.04, MOUNT[2]
    lower, upper = MOUNT[1] - .05, MOUNT[1] + .10
    for ya, yb, za, zb in ((1.89, lower, z0 + .03, z1 - .03), (lower, upper, z0, m - .06), (lower, upper, m + .06, z1), (upper, 2.41, z0 + .03, z1 - .03)):
        t.side([(x(ya) - .012, ya), (x(ya), ya), (x(yb), yb), (x(yb) - .012, yb)], za, zb, "shield", "Shield of the loader's machine gun", only=state)
    for z in (.42, .92):
        t.rod((x(2.2), 2.2, z), (.16, roof_g(.16, z) + .01, z), .025, "steel", "Stays of the shield", only=state)


def remote_mg(t, state=LATE):
    """Mount of the machine gun that turns all round and is fired from below, with two bent shields. The base stands on the roof."""
    x, y, z = MOUNT
    t.section("bodyModel")
    t.cyl((x, 1.86, z), (x, 1.985, z), .125, .125, 10, "cast", "Base of the remote MG", only=state, flat=1)
    t.section("mountModel")
    t.cyl((x, 1.985, z), (x, 2.01, z), .11, .11, 8, "steel", "Mount of the remote MG", only=state)
    t.rod((x, 2.0, z), (x, y - .03, z), .05, "steel", only=state)
    for s in LR:
        for xa, za, xb, zb in ((.15, .045, .11, .085), (.11, .085, -.34, .28)):
            q = [(x + xa, z + s * za), (x + xb, z + s * zb)]
            t.add(t.corners([(q[0][0], 2.03, q[0][1]), (q[1][0], 2.03, q[1][1]), (q[1][0], 2.29, q[1][1]), (q[0][0], 2.29, q[0][1]),
                             (q[0][0] + .006, 2.03, q[0][1] + s * .014), (q[1][0] + .006, 2.03, q[1][1] + s * .014), (q[1][0] + .006, 2.29, q[1][1] + s * .014), (q[0][0] + .006, 2.29, q[0][1] + s * .014)], "shield"),
                  "Shields of the remote MG", only=state)
    t.section("bodyModel")


def close_defence(t, state=LATE):
    t.cyl((.70, 1.90, .52), (.70, 1.94, .52), .12, .11, 10, "cast", "Close defence weapon", only=state, flat=1)


def dischargers(t, state=EARLY):
    """Three smoke dischargers on each side of the front."""
    for s in LR:
        for i in range(3):
            c = np.array((1.30 + .10 * i, 1.64 - .065 * i, s * (1.055 + .012 * i)))
            t.cyl(c, c + (.17, .09, s * .04), .046, .046, 6, "launcher", "Smoke dischargers", only=state)


# ------------------------------------------------------------------ gun
def collar(t, **extra):
    """Plate that closes the opening behind the mantlet, and the cradle."""
    t.side([(1.31, TY - .18), (1.36, TY - .18), (1.245, TY + .45), (1.19, TY + .45)], GZ - .37, GZ + .37, "cast", "Plate behind the mantlet", **extra)
    t.box(.96, 1.27, TY - .15, TY + .32, GZ - .16, GZ + .16, "dark", "Cradle", **extra)


def box_mantlet(t, state=EARLY):
    """Welded mantlet of 50 mm plates, wider above, with the sleeve of the barrel."""
    t.add(t.corners([(1.27, TY - .165, GZ - .125), (1.76, TY - .165, GZ - .125), (1.76, TY + .35, GZ - .245), (1.24, TY + .35, GZ - .245),
                     (1.27, TY - .165, GZ + .125), (1.76, TY - .165, GZ + .125), (1.76, TY + .35, GZ + .245), (1.24, TY + .35, GZ + .245)], "mantlet"), "Box mantlet", only=state)
    t.add(t.corners([(1.755, TY - .175, GZ - .13), (1.79, TY - .175, GZ - .13), (1.79, TY + .36, GZ - .255), (1.755, TY + .36, GZ - .255),
                     (1.755, TY - .175, GZ + .13), (1.79, TY - .175, GZ + .13), (1.79, TY + .36, GZ + .255), (1.755, TY + .36, GZ + .255)], "mantlet"), "Front plate of the mantlet", only=state)
    t.cyl((1.78, TY, GZ), (2.35, TY, GZ), .115, .115, 8, "paint", "Sleeve", only=state)
    t.cyl((2.35, TY, GZ), (2.385, TY, GZ), .115, .09, 8, "paint", only=state)


def cast_mantlet(t, state=LATE):
    """Topfblende, by the troops called Saukopf: one casting around cradle and barrel."""
    rings = [(1.24, .20, -.16, .33), (1.34, .237, -.18, .368), (1.60, .237, -.175, .368), (1.90, .165, -.155, .19), (2.25, .142, -.125, .165), (2.35, .095, -.085, .10)]
    for (xa, wa, la, ha), (xb, wb, lb, hb) in zip(rings, rings[1:]):
        for z0, z1, c0, c1 in ((-1, -.5, .34, 0), (-.5, .5, 0, 0), (.5, 1, 0, .34)):
            q = [(x, TY + (l if k == 0 else h) + (1 if k == 0 else -1) * c * w, GZ + z * w) for z, c in ((z0, c0), (z1, c1))
                 for x, w, l, h, k in ((xa, wa, la, ha, 0), (xb, wb, lb, hb, 0), (xb, wb, lb, hb, 1), (xa, wa, la, ha, 1))]
            t.add(t.corners(q, "saukopf"), "Cast mantlet", only=state)


def stuk40(t, length=48, x=2.03, **extra):
    """Barrel of the 7.5 cm StuK 40, the same as the KwK 40 of the Panzer IV, with x as its start. Returns the muzzle."""
    if length == 48:
        source, notes, start, muzzle = script("panzer_iv_ausf_h"), ("7.5 cm KwK 40 L/48", "Muzzle brake"), 1.93, 4.098
        parts, z = source.sec["animBarrelModel"], source.GZ
    else:
        early = script("panzer_iv_early")
        source, notes, start = early.build("g"), ("7.5 cm KwK 40 L/43", "Muzzle brake"), 1.93
        parts, z, muzzle = source.tank.sections["animBarrelModel"], early.GZ if hasattr(early, "GZ") else early.TZ0, source.muzzle
        source = early
    before = len(t.sections[t.current])
    borrow(t, parts, only=notes, shift=(x - start, TY - source.TY, GZ - z))
    for p in t.sections[t.current][before:]:
        p.note = p.note.replace("KwK 40", "StuK 40")
        for key, value in extra.items():
            setattr(p, key, value)
    return muzzle + x - start


def stuh42(t):
    """Barrel of the 10.5 cm StuH 42 L/28 with its two-baffle brake. Returns the muzzle."""
    y, z, name = TY, GZ, "10.5 cm StuH 42 L/28"
    t.cyl((2.05, y, z), (2.40, y, z), .094, .092, 8, "barrel", name)
    t.cyl((2.40, y, z), (3.16, y, z), .092, .082, 8, "barrel")
    brake = "Muzzle brake of the howitzer"
    t.cyl((3.16, y, z), (3.25, y, z), .092, .098, 8, "brake", brake)
    t.cyl((3.25, y, z), (3.29, y, z), .098, .150, 8, "brake")
    t.cyl((3.29, y, z), (3.335, y, z), .150, .146, 8, "brake")
    for s in LR:
        t.box(3.335, 3.43, y + s * .095 - .022, y + s * .095 + .022, z - .075, z + .075, "brake")
    t.box(3.335, 3.43, y - .073, y + .073, z - .014, z + .014, "hole")
    t.cyl((3.43, y, z), (3.475, y, z), .124, .128, 8, "brake")
    t.cyl((3.475, y, z), (3.525, y, z), .128, .124, 8, "brake")
    t.cyl((3.525, y, z), (3.57, y, z), .112, .078, 8, "brake")
    return 3.57


def skirts(t):
    """Four 5 mm plates a side on a rail."""
    t.attachment(PLATES, {"leftPlates": "leftSkirtModel", "rightPlates": "rightSkirtModel"})
    X = ((-1.76, 1.52, .58), (-.78, 1.69, .58), (-.78, 1.82, .58), (.23, 1.82, .58), (1.26, 1.82, .58), (2.23, 1.36, .60))
    for s in LR:
        t.section("leftPlates" if s < 0 else "rightPlates")
        n = 0
        for (x0, t0, b0), (x1, t1, b1) in zip(X, X[1:]):
            if x0 == x1:
                continue
            z = 1.630 + .014 * (n % 2)
            q = [(x0, b0, z), (x1 + .02, b1, z), (x1 + .02, t1, z), (x0, t0, z)]
            t.add(t.corners([(a, b, s * (w + o)) for o in (0, .012) for a, b, w in q], "skirt"), "Skirts of the hull", plate=n)
            n += 1
        t.rod((-1.70, 1.50, s * 1.610), (1.72, 1.50, s * 1.610), .02, "paint", "Rail", h=.04)
        for x in (-1.25, -.28, .68, 1.50):
            inner = 1.15 if x < -.5 else 1.20
            t.rod((x, 1.47, s * inner), (x, 1.50, s * 1.60), .035, "paint", h=.02)


# parts of the Panzer III that the assault guns did not have
PANZER = {"Superstructure", "Flange of the superstructure", "Driver's visor", "Drip rail", "Ball mount of the bow MG", "Spaced armour of the front", "Braces of the spaced armour", "Visors in the sides",
          "Headlights", "Side lights", "Covered driving light", "Brake cowls", "Escape hatches in the hull", "Axe", "Track tool", "Trough of the aerial", "Aerial", "Boxes on the track guards",
          "Wire cutter", "Shackles", "Spare road wheels", "Spare links", "Braces of the track guards"}


# ------------------------------------------------------------------ superstructure of the Ausf. A to F/8
def roof_low(x, z):
    """Height of the roof: level behind the gun, falling to the rear and to both sides."""
    return np.interp(abs(z), (.33, .945), (np.interp(x, (-.56, .14), (1.795, 1.925)), np.interp(x, (-.51, .14), (1.71, 1.82))))


def front_low(steep):
    """Outline of the front beside the gun, from the front plate to the roof: steep in the last Ausf. F and in the F/8."""
    return ((1.82, 1.19), (1.725, 1.54), (1.02, 1.80)) if steep else ((1.82, 1.19), (1.73, 1.565), (1.43, 1.785), (1.02, 1.84))


def superstructure_low(t, sight=False, steep=False, flat=False, floor=1.25):
    """Fighting compartment of the Ausf. A to F/8 between the track guards, without its side armour, roof fittings and gun.

    sight: with the open steps in front of the gunner's sight, as on the Ausf. A and B. steep, flat: front beside the gun of the Ausf. F/8 and of the Ausf. F.
    """
    note = "Low superstructure"
    for x0, x1, xf in ((-.56, .14, -.29), (.14, 1.02, .14)):
        for za, zb in ((-.945, -.33), (-.33, .33), (.33, .945)):
            xa, xb = ((-.51, -.56) if za < -.5 else (-.56, -.56) if zb < .5 else (-.56, -.51)) if x0 < 0 else (x0, x0)
            t.add(t.corners([(xf, floor, za), (x1, floor, za), (x1, roof_low(x1, za), za), (xa, roof_low(xa, za), za),
                             (xf, floor, zb), (x1, floor, zb), (x1, roof_low(x1, zb), zb), (xb, roof_low(xb, zb), zb)], "paint"), note, rims=(-.56, 1.02))
    outline = [(1.82, 1.19), (1.73, 1.565), (1.02, 1.74)] if flat else front_low(steep)
    for s in LR:
        z0, z1 = (.315, .945) if s < 0 else (.54, .945)
        if sight and s < 0:
            t.side([(1.02, 1.19), (1.82, 1.19), (1.73, 1.565), (1.02, 1.70)], -z1, -z0, "steps", "Front plates, low")
            for (xa, ya, wa), (xb, yb, wb) in (((1.02, 1.84, .57), (1.43, 1.785, .75)), ((1.43, 1.785, .75), (1.73, 1.57, .92))):
                la, lb = (np.interp(x, (1.02, 1.73), (1.695, 1.56)) for x in (xa, xb))
                t.add(t.corners([(xa, la, -z1), (xb, lb, -z1), (xb, yb, -z1), (xa, ya, -z1), (xa, la, -wa), (xb, lb, -wb), (xb, yb, -wb), (xa, ya + .035, -wa)], "paint"), "Front plates, low")
            continue
        for (xa, ya), (xb, yb) in zip(outline[1:], outline[2:]):
            t.side([(xb, 1.19), (xa, 1.19), (xa, ya), (xb, yb)], min(s * z0, s * z1), max(s * z0, s * z1), "paint", "Front plates, low")
        t.side([(1.70, 1.19), (1.82, 1.19), (1.725, outline[1][1]), (1.70, outline[1][1] + .009)], min(s * z0, s * z1), max(s * z0, s * z1), "paint", "Front plates, low")
        if flat:  # the side plate stands above the front
            t.side([(1.02, 1.70), (1.73, 1.55), (1.66, 1.62), (1.02, 1.80)], min(s * .915, s * .95), max(s * .915, s * .95), "paint", "Front plates, low")
    # cheeks beside the gun
    for z0, z1 in ((-.345, -.31), (.535, .57)):
        t.side([(1.02, 1.19), (1.77, 1.19), (1.72, 1.57), (1.02, 1.70)], z0, z1, "paint", "Cheeks beside the gun")
        t.side([(1.02, 1.70), (1.72, 1.57), (1.46, 1.80), (1.02, 1.895)], z0, z1, "paint")


def spaced_plates(t, left):
    """Thin plates of 9 mm that stand askew in front of the sides. left: where they begin on the left side, behind the pannier."""
    for s, x0 in ((-1, left), (1, .14)):
        t.add(t.corners([(x0, 1.335, s * .94), (1.25, 1.335, s * .94), (1.07, 1.815, s * .94), (x0, 1.815, s * .94),
                         (x0, 1.335, s * 1.195), (1.04, 1.335, s * 1.195), (1.07, 1.815, s * .955), (x0, 1.815, s * .955)], "paint"), "Spaced plates")
        if s > 0:
            t.add(t.corners([(-.34, 1.335, .94), (x0, 1.335, .94), (x0, 1.815, .94), (-.43, 1.71, .94), (-.34, 1.335, 1.14), (x0, 1.335, 1.195), (x0, 1.815, .955), (-.43, 1.715, .955)], "paint"))
        t.rod((.84, 1.50, s * 1.14), (.84, 1.68, s * 1.05), .018, "steel", "Handles")


def pannier(t, s, x1):
    """Armoured box for the radio on a track guard."""
    t.add(t.corners([(-.31, 1.335, s * .94), (x1 + .09, 1.335, s * .94), (x1 + .09, 1.715, s * .94), (-.31, 1.715, s * .94),
                     (-.31, 1.335, s * 1.19), (x1, 1.335, s * 1.19), (x1, 1.70, s * 1.19), (-.31, 1.70, s * 1.19)], "paint"), "Panniers")


def roof_flaps(t, roof, x0, x1, z0, z1, closed, open_):
    """Hatch of two flaps that turn at their front and rear edge."""
    def flap(xa, xb, mat, note):
        q = [(x, z, roof(x, z)) for z in (z0, z1) for x in (xa, xb)]
        low, high = [(x, y - .01, z) for x, z, y in q], [(x, y + .018, z) for x, z, y in q]
        t.add(t.corners([low[0], low[1], high[1], high[0], low[2], low[3], high[3], high[2]], mat), note)

    m = (x0 + x1) / 2
    t.section("bodyDoorCloseModel")
    flap(x0, m - .004, "hatch", closed)
    flap(m + .004, x1, "hatch", closed)
    t.section("bodyDoorOpenModel")
    for x, e in ((x0, -.05), (x1, .05)):
        ya, yb = roof(x, z0), roof(x, z1)
        t.add(t.corners([(x - .012, ya, z0), (x + .012, ya, z0), (x + e + .012, ya + .28, z0), (x + e - .012, ya + .28, z0),
                         (x - .012, yb, z1), (x + .012, yb, z1), (x + e + .012, yb + .28, z1), (x + e - .012, yb + .28, z1)], "hatch"), open_)
    flap(x0 + .02, x1 - .02, "hole", open_)
    t.section("bodyModel")
    for x in (x0, x1):
        for z in (z0 + .09, z1 - .09):
            t.box(x - .035, x + .035, roof(x, z), roof(x, z) + .032, z - .035, z + .035, "steel", "Hinges")


def roof_plate(t, x0, x1, z0, z1, note, mat="hatch"):
    q = [(x, z, roof_low(x, z)) for z in (z0, z1) for x in (x0, x1)]
    t.add(t.corners([(q[0][0], q[0][2] - .01, z0), (q[1][0], q[1][2] - .01, z0), (q[1][0], q[1][2] + .016, z0), (q[0][0], q[0][2] + .016, z0),
                     (q[2][0], q[2][2] - .01, z1), (q[3][0], q[3][2] - .01, z1), (q[3][0], q[3][2] + .016, z1), (q[2][0], q[2][2] + .016, z1)], mat), note)


def sight_low(t, open_front):
    """Head of the periscope sight: behind the steps of the front, or above its hatch in the roof with a bent guard in front."""
    if open_front:
        t.box(1.01, 1.028, 1.72, 1.865, -.55, -.38, "hole", "Opening for the sight")
        t.box(.98, 1.07, 1.735, 1.85, -.505, -.425, "periscope", "Sight", head=1)
        roof_plate(t, .36, .92, -.86, -.46, "Gunner's hatch")
        return
    roof_plate(t, .34, .94, -.86, -.40, "Gunner's hatch")
    t.box(.58, .67, 1.88, 1.985, -.56, -.47, "periscope", "Sight", head=1)
    y = lambda x, z: roof_low(x, z) + .045
    for (xa, za), (xb, zb) in (((.38, -.50), (.70, -.82)), ((.70, -.82), (.93, -.68))):
        t.rod((xa, y(xa, za), za), (xb, y(xb, zb), zb), .02, "steel", "Guard of the sight", h=.08)


def ventilator_low(t):
    """Raised plate of the Ausf. F on the rear of the roof with the ventilator under its armoured cap."""
    t.side([(-.56, 1.77), (.30, 1.90), (.28, 1.985), (-.12, 1.985)], -.325, .325, "paint", "Raised roof plate")
    t.cyl((.07, 1.98, .125), (.07, 2.045, .125), .125, .125, 10, "dark", "Ventilator")
    t.cyl((.07, 2.03, .125), (.07, 2.085, .125), .143, .135, 12, "cast", "Cap of the ventilator", flat=1)


def short_mantlet(t):
    """Mantlet of the short gun: a box with rounded edges around the cradle, its front flange, and the plate that closes the opening behind it."""
    y, z = SY, GZ
    t.side([(1.235, y - .17), (1.27, y - .17), (1.13, y + .31), (1.095, y + .31)], z - .37, z + .345, "cast", "Plate behind the mantlet")
    for ya, yb, w in ((-.13, -.085, .215), (-.085, .09, .257), (.09, .135, .215)):
        t.box(1.14, 1.755, y + ya, y + yb, z - w, z + w, "cast", "Short mantlet")
    for ya, yb, w in ((-.138, -.09, .222), (-.09, .095, .264), (.095, .143, .222)):
        t.box(1.70, 1.79, y + ya, y + yb, z - w, z + w, "cast", "Flange of the mantlet")
    t.cyl((1.79, y, z), (1.825, y, z), .125, .095, 8, "cast")


def stuk37(t):
    """Barrel of the 7.5 cm StuK 37 L/24, the same as the KwK 37 of the Panzer IV. Returns the muzzle."""
    source = script("panzer_iv_early").build("d")
    notes = {"7.5 cm KwK 37 L/24"}
    parts = source.tank.sections["animBarrelModel"]
    before = len(t.sections[t.current])
    c = parts[0].cen / U
    borrow(t, parts, only=notes, shift=(2.338 - source.muzzle, SY - (c[1] - G / U), GZ - c[2]))
    for p in t.sections[t.current][before:]:
        p.note = "7.5 cm StuK 37 L/24"
    return 2.338


def headlamps(t, **extra):
    """Two lamps in armoured covers on the slope of the nose."""
    for s in LR:
        z = s * .78
        t.rod((2.60, 1.00, z), (2.60, 1.17, z), .05, "steel", "Armoured headlamps", **extra)
        t.cyl((2.545, 1.20, z), (2.62, 1.20, z), .06, .105, 8, "cast", "Armoured headlamps", **extra)
        t.cyl((2.62, 1.20, z), (2.725, 1.20, z), .105, .115, 8, "cast", "Armoured headlamps", slit=1, flat=1, **extra)


def notek(t, hull, **extra):
    """The covered driving light of the Panzer III, moved to the middle of the glacis."""
    borrow(t, hull, only=("Covered driving light",), shift=(.30, -.13, 1.17), **extra)


def spare_wheels(t, x=-1.93):
    for s in LR:
        y = float(np.interp(x, (-2.25, -1.55), (1.262, 1.305)))
        for o in (.02, .135):
            t.cyl((x, y + o, s * 1.20), (x, y + o + .09, s * 1.20), .26, .26, 12, "tyre", "Spare road wheels", flat=1)
        t.cyl((x, y + .20, s * 1.20), (x, y + .25, s * 1.20), .06, .05, 6, "steel", flat=1)


def aerials(t, sides):
    """Aerial at the rear of the pannier and the wooden trough along the engine deck in which it lay."""
    for s in sides:
        sbox(t, s, -.42, -.31, 1.56, 1.67, .99, 1.09, "cast", "Aerials")
        t.rod((-.37, 1.67, s * 1.04), (-.37, 1.78, s * 1.04), .05, "cast")
        t.rod((-.37, 1.78, s * 1.04), (-.37, 3.35, s * 1.04), .02, "rod")
        t.rod((-.50, 1.685, s * .965), (-2.40, 1.655, s * .965), .055, "trough", "Trough of the aerial", h=.045)
        for x, yb in ((-.95, 1.50), (-2.10, 1.28)):
            t.rod((x, yb, s * .955), (x, 1.66, s * .965), .035, "steel", "Holders of the trough")


STEEL_HULL = {"a": "f", "b": "f", "c": "f", "d": "g", "e": "f", "f": "g", "f8": "l"}  # Panzer III whose hull the vehicle has


def running_gear(t, kind):
    """Wheels and track link. The Ausf. A has the 360 mm track, the B still the older idler."""
    wide = panzer("l" if kind == "f8" else "h")
    base = panzer("f") if kind == "a" else wide
    for k in ("leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel"):
        t.section(k)
        if kind == "b":
            borrow(t, base.tank.sections[k], skip=("Idler",))
            borrow(t, panzer("f").tank.sections[k], only=("Idler",))
        else:
            borrow(t, base.tank.sections[k])
    return base.path


def build_low(kind):
    t = Model(units=U, ground=G)
    t.sections.update(bodyDoorCloseModel=[], bodyDoorOpenModel=[])
    hull = panzer(STEEL_HULL[kind]).tank.sections["bodyModel"]
    gy = lambda x: np.interp(x, (-2.25, -1.55, .95, 1.80, 2.62), (1.262, 1.305, 1.318, 1.285, 1.21))
    short, two = kind in "abcde", kind == "f"
    first, last = (EARLY, LATE) if two else (None, None)
    t.section("bodyModel")
    skip = (PANZER - {"Flange of the superstructure", "Side lights"}) | {"Cover of the smoke candles", "Smoke candles", "Cowls on the engine deck"}
    borrow(t, hull, skip=skip)
    if kind in "ef":  # four small hinges instead of the large cast ones
        t.sections["bodyModel"][:] = [p for p in t.sections["bodyModel"] if not (p.note in ("Hinges", "Hatches over the brakes") and p.P[:, 0].min() > 1.8 * U)]
    if kind in ("d", "f", "f8"):  # raised covers over the openings of the engine deck: on the Ausf. D only for hot areas
        borrow(t, hull, only=("Cowls on the engine deck",), state=TROPICAL if kind == "d" else None)
    if kind in "abcdef":
        borrow(t, hull, only=("Smoke candles",) if kind == "a" else ("Smoke candles", "Cover of the smoke candles"), state=first)
    if kind in "ef":
        glacis = lambda x: 1.19 - (x - 1.80) * .105
        for s in LR:
            t.add(t.corners([(1.97, glacis(1.97) - .01, s * .20), (2.37, glacis(2.37) - .01, s * .20), (2.37, glacis(2.37) + .014, s * .20), (1.97, glacis(1.97) + .014, s * .20),
                             (1.97, glacis(1.97) - .01, s * .72), (2.37, glacis(2.37) - .01, s * .72), (2.37, glacis(2.37) + .014, s * .72), (1.97, glacis(1.97) + .014, s * .72)], "glacishatch"), "Hatches over the brakes")
            for x in (2.07, 2.27):
                for z in (.19, .73):
                    sbox(t, s, x - .035, x + .035, glacis(x), glacis(x) + .04, z - .03, z + .03, "steel", "Hinges")
    for s in LR:
        for x in (-1.58, .95, 1.70) if short else (-1.58, 1.70):
            sbox(t, s, x - .018, x + .018, gy(x), gy(x) + .028, 1.0, 1.45, "steel", "Braces of the track guards")
    # ------------------------------------------------------------------ superstructure
    superstructure_low(t, sight=kind in "ab", steep=kind == "f8", flat=two)
    driver_visor(t)
    t.add(t.corners([(1.87, 1.17, -.86), (1.97, 1.16, -.86), (1.94, 1.225, -.86), (1.90, 1.23, -.86), (1.87, 1.17, -.32), (1.97, 1.16, -.32), (1.94, 1.225, -.32), (1.90, 1.23, -.32)], "paint"), "Splash strip")
    t.side([(1.42, 1.35), (1.63, 1.35), (1.61, 1.49), (1.44, 1.49)], -.985, -.94, "visor", "Visor in the left side")
    for s in LR:
        t.rod((1.50, 1.60, s * .945), (1.50, 1.60, s * 1.0), .07, "steel", "Lifting hooks", h=.05)
    if kind in "abcd":
        spaced_plates(t, .47)
        pannier(t, -1, .47)
    else:
        for s in LR:
            pannier(t, s, .78)
    for s in LR:
        roof_flaps(t, roof_low, -.49, .11, min(s * .40, s * .88), max(s * .40, s * .88), ("Commander's" if s < 0 else "Loader's") + " roof hatch, closed", ("Commander's" if s < 0 else "Loader's") + " roof hatch, open")
    sight_low(t, kind in "ab")
    if not short:
        ventilator_low(t)
    # ------------------------------------------------------------------ fittings
    if kind != "f8":
        headlamps(t, only=first)
    if not short:
        notek(t, panzer("g").tank.sections["bodyModel"], state=last)
    if kind in "ab":  # boxes on the rear of the track guards
        for s in LR:
            sbox(t, s, -2.08, -1.64, gy(-1.8), 1.64, 1.02, 1.44, "box", "Boxes on the track guards")
    elif kind in "cd":
        t.rod((-1.55, 1.64, .52), (-.62, 1.66, .52), .22, "canvas", "Rolled canvas", h=.17)
        for x in (-1.35, -.85):
            t.rod((x, 1.65, .395), (x, 1.65, .645), .035, "strap", "Straps", h=.19)
        sbox(t, -1, -1.98, -1.64, gy(-1.8), 1.43, 1.04, 1.42, "box", "Boxes on the track guards")
    elif kind != "f8":
        spare_wheels(t)
    sbox(t, 1, 1.10, 1.56, gy(1.3), 1.50, 1.08, 1.41, "box", "Boxes on the track guards")
    if kind == "f8":  # fixed aerials on the rear wall, spare links below them
        for s in LR:
            t.box(-.58, -.47, 1.64, 1.73, min(s * .84, s * .93), max(s * .84, s * .93), "cast", "Aerials")
            t.rod((-.535, 1.73, s * .885), (-.535, 1.84, s * .885), .05, "cast")
            t.rod((-.535, 1.84, s * .885), (-.535, 3.35, s * .885), .02, "rod")
        spare_wheels(t, -1.86)
    else:
        aerials(t, LR if kind in "ef" else (-1,))
    if kind in ("e", "f", "f8"):
        spare(t, (2.655, .71, 0), (0, 0, 1), (.932, -.361, 0), 11, width=.38, step=.133, **({"only": first} if two else {}))
    if kind == "f8":
        front_plates(t)
    elif two:  # 30 mm more, welded on from June 1942
        t.add(t.corners([(2.752, .945, -.90), (2.535, .48, -.90), (2.563, .467, -.90), (2.782, .938, -.90), (2.752, .945, .90), (2.535, .48, .90), (2.563, .467, .90), (2.782, .938, .90)], "welded"), "Armour welded on the nose", only=last)
        front_plates(t, mat="welded", note="Armour welded on the front", only=last)
    # ------------------------------------------------------------------ gun
    t.section("barrelModel")
    if short:
        short_mantlet(t)
        t.section("animBarrelModel")
        muzzle = stuk37(t)
    else:
        collar(t)
        box_mantlet(t, None)
        t.section("animBarrelModel")
        muzzle = stuk40(t, 48, **({"only": last} if two else {}))
        if two:
            stuk40(t, 43, 1.976, only=first)
    path = running_gear(t, kind)
    states = (EARLY, LATE) if two else (None, TROPICAL) if kind == "d" else (None,)
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), muzzle=muzzle, gun_z=GZ, trunnion=(TX, SY if short else TY), cupola=None, states=states, path=path, links=lambda: t.links(path, PITCH, TZ))


def build(kind):
    return build_g(kind) if kind in SLOPED else build_low(kind)


def build_g(kind):
    t = Model(units=U, ground=G)
    t.sections.update(bodyDoorCloseModel=[], bodyDoorOpenModel=[], mountModel=[])
    base = panzer("l")
    gy = lambda x: np.interp(x, (-2.25, -1.55, .95, 1.80, 2.62), (1.262, 1.305, 1.318, 1.285, 1.21))
    glacis = lambda x: 1.19 - (x - 1.80) * .105 if x < 2.42 else 1.125 - (x - 2.42) * .53
    deck = lambda x: 1.55 - (-1.50 - x) * (1.55 - 1.365) / .85 if x < -1.50 else 1.575 - (-.43 - x) * .0234
    t.section("bodyModel")
    borrow(t, base.tank.sections["bodyModel"], skip=PANZER)
    borrow(t, panzer("h").tank.sections["bodyModel"], only=("Armour bolted on the nose",), state=EARLY)
    for s in LR:
        for x in (-1.58, 1.70):
            sbox(t, s, x - .018, x + .018, gy(x), gy(x) + .028, 1.0, 1.45, "steel", "Braces of the track guards")
    spare(t, (2.655, .71, 0), (0, 0, 1), (.932, -.361, 0), 11, width=.38, step=.133)
    # one covered light in the middle of the glacis
    t.rod((2.56, glacis(2.56), 0), (2.56, 1.17, 0), .045, "steel", "Driving light")
    t.cyl((2.50, 1.20, 0), (2.57, 1.20, 0), .05, .085, 8, "lamp")
    t.cyl((2.57, 1.20, 0), (2.66, 1.20, 0), .085, .085, 8, "lamp", lens=1)
    superstructure_g(t)
    front_plates(t, only=EARLY)
    driver_visor(t)
    cupola_g(t)
    loader_hatch_g(t)
    sight_g(t)
    ventilator_rear(t)
    mg_shield(t)
    remote_mg(t)
    close_defence(t)
    dischargers(t)
    for s in LR:
        spare(t, (-.44, 1.72, s * .56), (0, 0, 1), (-1, 0, 0), 6, width=.34, step=.125)
        # aerials on the rear wall
        t.box(-.53, -.44, 1.70, 1.80, min(s * 1.0, s * 1.08), max(s * 1.0, s * 1.08), "cast", "Aerials")
        t.rod((-.485, 1.80, s * 1.04), (-.485, 1.90, s * 1.04), .05, "cast")
        t.rod((-.485, 1.90, s * 1.04), (-.485, 3.45, s * 1.04), .02, "rod")
        spare(t, (1.33, 1.69, s * .74), (.932, -.363, 0), (.363, .932, 0), 5, width=.36, step=.125, only=LATE)
        # spare road wheels on the rear hatches of the engine deck
        slope = np.array((-.2125, .977, 0))
        c = np.array((-2.02, deck(-2.02), s * .50)) + slope * .05
        t.rod(c - slope * .06, c + slope * .24, .07, "steel", "Holders of the spare wheels", up=(0, 0, 1))
        for o in (.0, .115):
            t.cyl(c + slope * o, c + slope * (o + .09), .26, .26, 12, "tyre", "Spare road wheels", flat=1)
        t.cyl(c + slope * .205, c + slope * .235, .07, .05, 6, "steel", flat=1)
    # lock for the barrel on the march, from the summer of 1944
    for s in LR:
        t.rod((2.43, glacis(2.43), GZ + s * .13), (2.22, 1.30, GZ + s * .07), .035, "steel", "Travel lock", only=LATE, h=.03)
    t.rod((2.22, 1.30, GZ - .09), (2.22, 1.30, GZ + .09), .04, "steel", "Travel lock", only=LATE)
    # ------------------------------------------------------------------ gun
    t.section("barrelModel")
    collar(t)
    box_mantlet(t)
    cast_mantlet(t)
    t.section("animBarrelModel")
    muzzle = stuk40(t, 48) if kind == "g" else stuh42(t)
    for k in ("leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel"):
        t.section(k)
        borrow(t, base.tank.sections[k])
    skirts(t)
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), muzzle=muzzle, gun_z=GZ, trunnion=(TX, TY), cupola=(CX, CZ), states=(EARLY, LATE), path=base.path, links=lambda: t.links(base.path, PITCH, TZ))


if __name__ == "__main__":
    for name in sys.argv[1:] or KINDS:
        v = build(name)
        print("Ausf.", name.upper())
        v.tank.report(ignore=("rod",))
        for state in v.states:
            print(state, "boxes", len([p for p in v.tank.scene(variant=state)]), "muzzle", round(v.muzzle, 3))
