"""Anti-aircraft tanks on the Panzer IV in the metres of our Panzer IV: x forward from the axis of its turret, y above the ground, z to the right.

build("wirbelwind") carries the 2 cm Flakvierling 38 in a turret with nine sides, build("ostwind") the 3.7 cm Flak 43 in one with six sides, build("ostwind2") two of these
guns, build("zerstoerer45") is the Wirbelwind with the 3 cm Flakvierling 103/38 over a sunk floor, build("moebelwagen") has one 3.7 cm gun between four folding walls,
build("vierling") is the prototype of the latter with the Flakvierling. The hulls come from our finished
Panzer IV: most of these vehicles were rebuilt from tanks of different versions, which are the states of one model here. The turrets were measured on reference meshes, the
walls of the Moebelwagen on photographs of the surviving vehicles. Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import flak_guns as F
from at_guns import LR, Mount
from open_parts import clear, strip


def load(name, file):
    spec = importlib.util.spec_from_file_location(name, HERE.parent / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


early = load("panzer_iv_early_model", "panzer_iv_early/model.py")
U, G, SW, TZ0, PITCH, TZ, TR, MG = early.U, early.G, early.SW, early.TZ0, early.PITCH, early.TZ, early.TR, early.BASE.MG
KINDS = ("wirbelwind", "ostwind", "ostwind2", "moebelwagen", "vierling", "zerstoerer45")
TURRETS = KINDS[:3] + KINDS[5:]  # the others stand between folding walls
STATES = {"wirbelwind": ("g", "h"), "ostwind": ("g", "late"), "ostwind2": ("late",), "moebelwagen": ("early", "late"), "vierling": ("h",),
          "zerstoerer45": ("h",)}  # hulls: Ausf. G, Ausf. H, early and late Ausf. J
GUN = {"wirbelwind": (-.012, 2.095), "ostwind": (-.243, 2.144), "ostwind2": (-.27, 2.19), "moebelwagen": (.20, 2.37), "vierling": (.20, 2.42),
       "zerstoerer45": (0., 2.095)}  # trunnions
DECK = 1.56  # roof over the driver of the Moebelwagen, on which its walls are hinged
FLOOR = 1.245  # of its sunk fighting compartment
WELL = 1.285, .80  # floor below the turret of the Zerstoerer 45 and its radius, in which the lower drums swing


# ------------------------------------------------------------------ hulls
def hull(state):
    """One of our tanks without turret, skirts and the gear that stood in the way of the new one."""
    if state == "g":
        t = early.build("g").tank
        strip(t, "Aerial", "Trough of the aerial")
    elif state == "h":
        t = early.load_h().tank
    else:
        t = load("panzer_iv_j_model", "panzer_iv_ausf_j/model.py").tank
        for name, parts in t.sections.items():
            t.sections[name] = [p for p in parts if p.shown(state)]
    for name in list(t.attachments):
        for k in t.attachments.pop(name):
            t.sections.pop(k)
    t.sections.pop("mountModel", None)
    clear(t, "turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel")
    for parts in t.sections.values():
        for p in parts:
            p.only = None
    return t


def merged(states):
    """One model of several hulls: a part that not all of them have names its states in only."""
    tanks = {s: hull(s) for s in states}
    first = tanks[states[0]]
    for name in first.sections:
        known = {}
        for s, t in tanks.items():
            for p in t.sections[name]:
                known.setdefault((p.mat, p.P.round(2).tobytes()), (p, []))[1].append(s)
        first.sections[name] = [p for p, _ in known.values()]
        for p, have in known.values():
            p.only = None if len(have) == len(states) or p.note == "Aerial" else tuple(have)
            if p.mat == "rod" and name == "bodyModel":
                p.only = None
    return first


# ------------------------------------------------------------------ open turrets
def on_row(row, z):
    """x of the front plate of a row of corners at the distance z from the middle."""
    (x0, z0), (x1, z1) = row[-2:]
    return x0 + (x1 - x0) * (z0 - z) / (z0 - z1)


def turret(m, rows, d, slot, handles=True, floor=True):
    """Two rows of plates, d thick, that lean out below and in above. rows: height and corners (x, distance from the middle) from rear to front for lower edge, waist and
    upper edge; slot: inner and outer side of the opening for the barrels, in both front plates, and the height at which it begins; floor: a closed one."""
    m.section("turretModel")
    z0, z1, sill = slot
    plate = lambda q, s: m.plate([(x, y, s * z) for x, y, z in q], d, "armour", "Turret plates", (0., 2.1, 0.))
    for tier, ((ya, a), (yb, b)) in enumerate(zip(rows, rows[1:])):
        if a[0][1] > 0:  # a plate across the rear
            plate([(a[0][0], ya, -a[0][1]), (a[0][0], ya, a[0][1]), (b[0][0], yb, b[0][1]), (b[0][0], yb, -b[0][1])], 1)
        for s in LR:
            for i in range(len(a) - 2):
                q = [(a[i][0], ya, a[i][1]), (a[i + 1][0], ya, a[i + 1][1]), (b[i + 1][0], yb, b[i + 1][1]), (b[i][0], yb, b[i][1])]
                plate(q, s)
                if handles and tier:  # by which the crew climbs in
                    c = np.mean(q, 0)
                    n = np.cross(np.subtract(q[1], q[0]), np.subtract(q[3], q[0]))
                    n *= np.sign(n @ (c - (0, 2.1, 0))) / np.linalg.norm(n)
                    u = np.subtract(q[1], q[0]) / np.linalg.norm(np.subtract(q[1], q[0]))
                    e = [(c + u * k + n * .03) * (1, 1, s) for k in (-.06, .06)]
                    m.rod(*e, .018, "steel", "Handles of the turret")
            # front plate beside the slot
            plate([(a[-2][0], ya, a[-2][1]), (on_row(a, z1), ya, z1), (on_row(b, z1), yb, z1), (b[-2][0], yb, b[-2][1])], s)
            if z0 > 0:
                plate([(on_row(a, z0), ya, z0), (on_row(a, 0), ya, 0), (on_row(b, 0), yb, 0), (on_row(b, z0), yb, z0)], s)
            if not tier:
                k = (sill - ya) / (yb - ya)
                mid = lambda z: on_row(a, z) + (on_row(b, z) - on_row(a, z)) * k
                plate([(on_row(a, z0), ya, z0), (on_row(a, z1), ya, z1), (mid(z1), sill, z1), (mid(z0), sill, z0)], s)
    low, a = rows[0]
    for s in LR:  # the strip under the plates
        for (xa, za), (xb, zb) in zip(a, a[1:]):
            m.hexa([(xa, low - .03, s * za), (xb, low - .03, s * zb), (xb, low, s * zb), (xa, low, s * za), (xa * .93, low - .03, s * za * .93), (xb * .93, low - .03, s * zb * .93),
                    (xb * .93, low, s * zb * .93), (xa * .93, low, s * za * .93)], "paint", "Lower edge of the turret")
    if floor:
        m.cyl((0, 1.60, 0), (0, 1.634, 0), .90, .90, 16, "floor", "Floor of the turret")


WIRBELWIND = ((1.66, [(-1.325, .40), (-.185, 1.03), (.225, 1.03), (.805, .55), (1.015, 0)]),
              (2.14, [(-1.505, .455), (-.225, 1.18), (.275, 1.18), (.925, .645), (1.165, 0)]),
              (2.63, [(-1.385, .24), (-.165, .93), (.195, .93), (.715, .50), (.875, 0)]))
OSTWIND = ((1.66, [(-1.256, 0), (-.656, .95), (.294, .95), (1.204, 0)]), (2.14, [(-1.586, 0), (-.806, 1.23), (.414, 1.23), (1.544, 0)]), (2.62, [(-1.226, 0), (-.636, .92), (.284, .92), (1.144, 0)]))
OSTWIND2 = ((1.66, [(-1.10, 0), (-.62, .96), (.39, .96), (1.17, 0)]), (2.17, [(-1.35, 0), (-.73, 1.255), (.36, 1.255), (1.39, 0)]), (2.68, [(-1.01, 0), (-.56, .905), (.305, .905), (1.03, 0)]))


def wirbelwind(t, m):
    """The turret of the Wirbelwind and the four guns in it. m: frame of the trunnions."""
    r = Mount(t, (0, 0, TZ0))
    turret(r, WIRBELWIND, .022, (.27, .375, 1.79))
    r.side([(1.095, 2.20), (1.115, 2.20), (1.000, 2.52), (.980, 2.52)], -.13, .13, "armour", "Cover in the front of the turret")
    F.vierling_guns(m)
    F.vierling_mount(m, 1.634 - m.at[1], racks=False)
    for s in LR:  # ready magazines along the walls behind the loaders
        r.side([(-.78, 1.69), (-.22, 1.69), (-.22, 1.71), (-.78, 1.71)], min(s * .44, s * .72), max(s * .44, s * .72), "paint", "Racks of the magazines")
        for x, z in ((-.62, .58), (-.36, .70)):
            for i in range(3):
                F.flak38_magazine(r, x, 1.745 + .068 * i, s * z, -s, "turretModel", lying=True)


def well(t, r):
    """Opens the roof under the turret and hangs a round floor with its wall into the hull. r: frame of the turret."""
    strip(t, "Superstructure", where={"Superstructure": lambda a, b: a[0] < -.8 and b[0] < .95 and b[1] - a[1] > .3})
    y0, y1, x0, x1, w = 1.235, 1.625, -.84, .90, 1.215
    b = Mount(t, (0, 0, 0))
    b.section("bodyModel")
    h = WELL[1] + .03
    for a, c in ((-w, TZ0 - h), (TZ0 + h, w)):
        b.box(x0, x1, y0, y1, a, c, "paint", "Superstructure")
    for a, c in ((x0, max(x0 + .005, -h)), (h, x1)):
        b.box(a, c, y0, y1, TZ0 - h, TZ0 + h, "paint")
    k = h * np.tan(np.pi / 8)
    for sx in LR:
        for sz in LR:
            q = [(sx * h, TZ0 + sz * k), (sx * h, TZ0 + sz * (h - .005)), (sx * (h - .005), TZ0 + sz * h), (sx * k, TZ0 + sz * h)]
            b.hexa([(x, 1.58, z) for x, z in q] + [(x, y1, z) for x, z in q], "paint")
    r.section("turretModel")
    low, R = WELL
    r.cyl((0, low, 0), (0, low + .025, 0), R, R, 16, "floor", "Sunk floor of the turret")
    n = 16
    a = np.linspace(0, 2 * np.pi, n + 1) + np.pi / n
    e = lambda p, d: (d / np.cos(np.pi / n) * np.cos(p), d / np.cos(np.pi / n) * np.sin(p))
    for p, q in zip(a, a[1:]):
        ring = lambda y, i, o: [(x, y, z) for x, z in (e(p, i), e(q, i), e(q, o), e(p, o))]
        r.hexa(ring(low, R - .015, R) + ring(1.60, R - .015, R), "paint", "Wall of the sunk floor")
        r.hexa(ring(1.60, R - .015, .92) + ring(1.634, R - .015, .92), "floor", "Ring on which the loaders stand")


def zerstoerer(t, m):
    """The turret of the Wirbelwind with the 3 cm Flakvierling 103/38, whose drums reach below the roof of the hull. m: frame of the trunnions."""
    r = Mount(t, (0, 0, TZ0))
    turret(r, WIRBELWIND, .022, (.235, .390, 1.69), floor=False)
    r.side([(1.095, 2.20), (1.115, 2.20), (1.000, 2.52), (.980, 2.52)], -.13, .13, "armour", "Cover in the front of the turret")
    well(t, r)
    F.mk103_guns(m)
    F.mk103_mount(m, WELL[0] + .025 - m.at[1])
    for s in LR:  # drums ready along the walls behind the loaders
        r.side([(-.98, 1.69), (-.28, 1.69), (-.28, 1.71), (-.98, 1.71)], min(s * .44, s * .72), max(s * .44, s * .72), "paint", "Racks of the drums")
        for x, z in ((-1.02, .50), (-.64, .66)):
            F.mk103_drum(r, x, 1.85, s * z, s, "turretModel", handle=False)


def ostwind(t, m, twin=False):
    """The turret of the Ostwind with one gun or two of them."""
    r = Mount(t, (0, 0, TZ0))
    half = .15 if twin else 0.
    turret(r, OSTWIND2 if twin else OSTWIND, .030, (.095, .205, 1.96) if twin else (0., .060, 1.93))
    for z, side in ((-half, -1), (half, 1)) if twin else ((0., -1),):
        F.flak43_gun(m, z, side, strip=.125 if twin else .15)
    F.flak43_mount(m, 1.634 - m.at[1], half, drum=not twin)
    for i in range(3):  # ready clips in front of the loader
        F.flak43_clip(m, .30, -.30 + .075 * i, -.42 - half, -1)
    m.section("turretModel")
    m.box(.28, .70, -.35, -.335, -.84 - half, -.38 - half, "paint", "Rack of the clips")
    # window of the sight with its flap, folded up
    a, b = (np.array(row[1][-2:]) for row in (OSTWIND2 if twin else OSTWIND)[1:])
    y0, y1 = (row[0] for row in (OSTWIND2 if twin else OSTWIND)[1:])
    w = lambda k, h, o: np.array((*(a[0] + (a[1] - a[0]) * k + (b[0] + (b[1] - b[0]) * k - a[0] - (a[1] - a[0]) * k) * h), y0 + (y1 - y0) * h))[[0, 2, 1]] + np.array((.66, .35, .66)) * o
    r.hexa([w(.38, .25, .0), w(.60, .25, .0), w(.60, .62, .0), w(.38, .62, .0), w(.38, .25, .012), w(.60, .25, .012), w(.60, .62, .012), w(.38, .62, .012)], "window", "Window of the sight")
    r.hexa([w(.36, .64, .01), w(.62, .64, .01), w(.62, .72, .24), w(.36, .72, .24), w(.36, .67, .01), w(.62, .67, .01), w(.62, .75, .24), w(.36, .75, .24)], "paint")


# ------------------------------------------------------------------ Moebelwagen
def platform(t, flat):
    """Box-shaped superstructure in place of the roof and the turret. flat: the gun stands on a closed deck, otherwise in a sunk compartment."""
    strip(t, "Superstructure", "Ball mount of the bow MG", *(("Air pre-cleaner",) if flat else ()), "Spare road wheels", "Box of the spare wheels",
          where={} if flat else {"Spare links": lambda a, b: a[1] > 1.2 and a[0] < 2.1})
    for p in t.sections["bodyModel"]:
        q = (p.P - (0, G, 0)) / U
        if p.mat == "hatch" or q[:, 1].min() > RY_MIN(q) and abs(q[:, 2]).max() < .96 and q[:, 0].min() > 1.1:  # the roof is level here and lies lower
            p.P[:, 1] += ((q[:, 0] - .90) * .0725 + DECK - 1.625) * U
    gone = lambda q: q[:, 0].min() > -.83 and q[:, 0].max() < 1.97 and q[:, 1].min() > 1.22 and abs(q[:, 2]).max() < 1.235 and q[:, 1].max() < 1.72
    left, note = [], None
    for p in t.sections["bodyModel"]:
        note = p.note or note
        if note == "Hatches of driver and radio operator" or not gone((p.P - (0, G, 0)) / U):
            left.append(p)
    t.sections["bodyModel"] = left
    m = Mount(t, (0, 0, 0))
    m.section("bodyModel")
    x0, x1, x2 = -.855, .96 if not flat else -.80, 1.98
    m.box(x1, x2, FLOOR - .01, DECK, -SW, SW, "paint", "Superstructure of the Moebelwagen")
    if flat:
        m.box(x0 + .05, x1, FLOOR - .01, DECK, -SW, SW, "paint")
        m.box(-.78, 1.10, DECK, DECK + .012, -1.19, 1.19, "floor", "Deck for the crew")
        m.cyl((.20, DECK, 0), (.20, 1.72, 0), .66, .60, 12, "cast", "Pedestal of the gun")
    else:
        m.box(x0, x1, FLOOR - .01, FLOOR, -1.19, 1.19, "floor", "Floor of the fighting compartment")
        for s in LR:
            m.box(x0, x1, FLOOR, DECK, min(s * 1.19, s * SW), max(s * 1.19, s * SW), "paint", "Sides of the compartment")
            m.box(x0 + .02, x1, FLOOR, DECK - .05, min(s * .93, s * 1.19), max(s * .93, s * 1.19), "ammobin", "Ammunition bins")
            for a, b in ((x0 + .03, .04), (.06, x1 - .01)):
                m.box(a, b, DECK - .05, DECK - .03, min(s * .92, s * 1.185), max(s * .92, s * 1.185), "ammolid", lid=1)
        # cross of girders under the pedestal
        m.box(-.70, .92, FLOOR, FLOOR + .07, -.07, .07, "paint", "Girders that carry the gun")
        m.box(.13, .27, FLOOR, FLOOR + .07, -.90, .90, "paint")
        m.cyl((.20, FLOOR + .05, 0), (.20, 1.76, 0), .30, .26, 10, "cast", "Pedestal of the gun")
    m.box(x0, x0 + .05, FLOOR, 1.635, -SW, SW, "paint", "Bulkhead to the engine")
    c = (2.0, *MG[1:])
    if flat:
        m.box(1.95, 2.06, 1.255, 1.36, .30, .72, "paint", "Visor of the radio operator")
        m.side([(1.95, 1.36), (2.075, 1.36), (2.03, 1.455), (1.94, 1.455)], .25, .77, "paint")
    else:  # a plain port with a cone in place of the ball mount
        m.cyl((1.97, c[1], c[2]), (2.035, c[1], c[2]), .135, .105, 8, "cast", "Port of the bow machine gun", flat=1)
    for z in () if flat else (-.55, .55):  # the wheels lie on the engine deck
        m.cyl((-1.86, 1.615, z), (-1.86, 1.70, z), .235, .235, 12, "tyre", "Spare road wheels", flat=1)
        m.rod((-1.86, 1.69, z - .17), (-1.86, 1.69, z + .17), .035, "steel")


def RY_MIN(q):
    """Height above which something lies on the sloping roof over the driver."""
    return 1.60 - (q[:, 0].mean() - .90) * .0725


def walls(t, section, height, lean, ends, late, flat=False):
    """The four folding walls. height: of the side walls and of the front and rear ones, measured along the plate; lean: angle from the vertical of both; ends: how far the
    hinged flaps of front and rear reach out at their upper edge; late: the state with a cut-out for the barrel in the front."""
    m = Mount(t, (0, 0, 0))
    m.section(section)
    d = .025
    (hs, hf), (ls, lf) = height, np.radians(lean)
    low = "Walls lowered to the ground fire position" if flat else "Walls half raised against aircraft"

    def sheet(at, out, along, lean_, points, note=low, d=d, **extra):
        """A plate in the plane of a wall. points: distance along the hinge, distance up from it."""
        up = np.array((out[0] * np.sin(lean_), np.cos(lean_), out[2] * np.sin(lean_)))
        q = [np.array(at) + np.array(along) * a + up * b for a, b in points]
        return m.plate(q, d, extra.pop("mat", "armour"), note, tuple(np.mean(q, 0) - np.array(out) * np.cos(lean_) + (0, np.sin(lean_), 0)), **extra)

    def strap(at, out, along, lean_, a, h, w=.06):
        up = np.array((out[0] * np.sin(lean_), np.cos(lean_), out[2] * np.sin(lean_)))
        n = np.array((out[0] * np.cos(lean_), -np.sin(lean_), out[2] * np.cos(lean_)))
        p = np.array(at) + np.array(along) * a
        m.rod(p + n * .012 - up * .03, p + n * .012 + up * h, w, "steel", "Hinges and stays of the walls", h=.022)
        m.rod(p + n * .012 - np.array(along) * .06, p + n * .012 + np.array(along) * .06, .04, "steel")

    for s in LR:
        at, out, along = (0, DECK, s * SW), (0, 0, s), (1, 0, 0)
        sheet(at, out, along, ls, [(-.86, .005), (1.98, .005), (1.98, hs), (-.86, hs)])
        for a in (-.45, .55, 1.55):
            strap(at, out, along, ls, a, hs * .30)
        up = np.array((0, np.cos(ls), s * np.sin(ls)))
        n = np.array((0, -np.sin(ls), s * np.cos(ls)))
        c = np.array((-.55, DECK, s * SW)) + up * hs * .72
        m.t.cyl(c - n * .03, c + n * .02, .09, .085, 8, "cast", "Ports in the walls", flat=1)
        # inside: tubes of cleaning rods and a spare barrel, and the stays down to the superstructure
        for a, b, k, w, mat in ((-.30, 1.30, .45, .055, "paint"), (.05, 1.55, .62, .035, "wood")):
            p = np.array((0, DECK, s * SW)) + up * hs * k - n * .055
            m.rod(p + (a, 0, 0), p + (b, 0, 0), w, mat, "Gear on the walls")
        for x in (-.72, 1.80):
            p = np.array((x, DECK, s * SW)) + up * hs * .55
            m.rod((x, DECK - .28, s * (SW + .03)) if flat else (x, DECK, s * (SW - .22)), p - n * (-.01 if flat else .03), .028, "steel", "Hinges and stays of the walls")
    for s, x, y in ((1, 1.98, DECK), (-1, -.86, 1.64)):
        at, out, along = (x, y, 0), (s, 0, 0), (0, 0, 1)
        h = hf - (y - DECK) / max(np.cos(lf), .3) * (not flat)
        if s > 0 and late:  # the barrel can be lowered through the cut-out
            k = h * .68
            sheet(at, out, along, lf, [(-SW, .005), (SW, .005), (SW, k), (-SW, k)])
            for a, b in ((-SW, -.17), (.17, SW)):
                sheet(at, out, along, lf, [(a, k), (b, k), (b, h), (a, h)])
            sheet(at, out, along, lf, [(-.17, k), (.17, k), (.17, h), (-.17, h)], only="early")
        else:
            sheet(at, out, along, lf, [(-SW, .005), (SW, .005), (SW, h), (-SW, h)])
        for z in LR:
            sheet(at, out, along, lf, [(z * (SW + .006), .02), (z * (SW + .05), .02), (z * (SW + ends), h * .97), (z * (SW + .006), h * .97)], "Flaps at the ends of the walls")
            for b in (.28, .72):
                up = np.array((s * np.sin(lf), np.cos(lf), 0)) * h * b
                n = np.array((s * np.cos(lf), -np.sin(lf), 0)) * .012
                p = np.array(at) + up + n
                m.rod(p + (0, 0, z * (SW - .14)), p + (0, 0, z * (SW + ends * b * .62)), .045, "steel", h=.018)
            strap(at, out, along, lf, z * .75, h * .30)
            up = np.array((s * np.sin(lf), np.cos(lf), 0))
            n = np.array((s * np.cos(lf), -np.sin(lf), 0))
            p = np.array(at) + up * h * .6 + (0, 0, z * .95)
            if not flat:
                m.rod((x - s * .24, y if s > 0 else DECK, z * .95), p - n * .03, .028, "steel")
        if s < 0:
            c = np.array(at) + np.array((s * np.sin(lf), np.cos(lf), 0)) * h * .66
            n = np.array((s * np.cos(lf), -np.sin(lf), 0))
            m.t.cyl(c - n * .03, c + n * .02, .09, .085, 8, "cast", "Ports in the walls", flat=1)


def build(kind):
    t = merged(STATES[kind])
    trunnion = (*GUN[kind], TZ0 if kind in TURRETS else 0.)
    m = Mount(t, trunnion)
    if kind == "wirbelwind":
        wirbelwind(t, m)
    elif kind == "zerstoerer45":
        zerstoerer(t, m)
    elif kind.startswith("ostwind"):
        ostwind(t, m, kind == "ostwind2")
    else:
        proto = kind == "vierling"
        platform(t, proto)
        for name, flat in (("bodyDoorCloseModel", False), ("bodyDoorOpenModel", True)):
            t.sections[name] = []
            lean = (90, 90) if flat else (50, 50) if proto else (37, 7)
            walls(t, name, (1.10, 1.10) if proto else (.90, .715), lean, (.62 if flat or proto else .52), not proto, flat)
        if proto:
            F.vierling(m)
        else:
            F.flak43_gun(m)
            F.flak43_mount(m, 1.76 - m.at[1], sight=.16)
            F.flak43_shield(m)
        gun = t.sections["gunModel"]
        t.sections["gunModel"] = [] if proto else [p for p in gun if p.mat != "cast"]
    for name in [k for k, parts in t.sections.items() if not parts and k not in ("turretDoorCloseModel", "turretDoorOpenModel")]:
        if name not in ("gunModel", "animBarrelModel"):
            t.sections.pop(name)
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), units=U, trunnion=trunnion, bore=trunnion, gunscale=1., rings=0, states=STATES[kind], path=TR, bow=MG if t.sections["gunModel"] else None,
                           links=lambda: t.links(TR, PITCH, TZ))


if __name__ == "__main__":
    for name in sys.argv[1:] or KINDS:
        v = build(name)
        print("----", name)
        v.tank.report(ignore=("rod",))
        for state in v.states:
            print(state, len(v.tank.scene(variant=state)), "boxes")
