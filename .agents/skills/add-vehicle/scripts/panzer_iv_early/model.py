"""Pz.Kpfw. IV Ausf. A, B, C, D, E, F1, F2 and G, worked back from the Ausf. H of panzer_iv_ausf_h.

build(kind) loads a fresh Ausf. H, takes off what that version did not have yet and adds what it had instead. Same coordinates as the H.
Shapes were measured on reference meshes and checked against published descriptions. Run this file to print the box count and size of every version.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
SPEC = importlib.util.spec_from_file_location("panzer_iv_h", HERE.parent / "panzer_iv_ausf_h/model.py")


def load_h():
    module = importlib.util.module_from_spec(SPEC)
    SPEC.loader.exec_module(module)
    return module


BASE = load_h()
LR, U, G, TX, TY, TZ, TZ0, CX, CZ, PITCH, TR, SW = (getattr(BASE, k) for k in ("LR", "U", "G", "TX", "TY", "TZ", "TZ0", "CX", "CZ", "PITCH", "TR", "SW"))
parts = []  # the painter of the Ausf. H expects it; the parts of each version come from build
KINDS = ("a", "b", "c", "d", "e", "f1", "f2", "g")
EARLY, LATE = "early", "late"  # states of the Ausf. D: as delivered, and with the baggage bin of March 1941
STEPPED = "ade"  # versions with the plate of the radio operator set back behind that of the driver
SHORT = ("a", "b", "c", "d", "e", "f1")  # 7.5 cm KwK 37 L/24

# not there before the Ausf. H
GONE = {"Air pre-cleaner", "Spare links on the rear plate", "Skirts of the turret", "Holders of the skirts", "Wheel chocks", "Crank", "Aerial", "Cover of the signal port",
        "Hatch covers, closed", "Hatch covers, open", "Lifting hooks"}


def build(kind):
    h = load_h()
    t, sec = h.tank, h.sec
    add, P8, box, side, rod, cyl, sbox, spare = t.add, t.corners, t.box, t.side, t.rod, t.cyl, h.sbox, h.spare
    old, before_f, before_e = kind in "abc", kind in "abcde", kind in "abcd"  # "f1", "f2" and "g" are in none of them

    # ------------------------------------------------------------------ what this version did not have
    gone = set(GONE)
    gone |= {"Silencer of the generator", "Silencer"} if before_f else set()
    gone |= {"Spare road wheels", "Box of the spare wheels"} if kind != "g" else set()
    gone |= {"Ventilator", "Turret", "Turret ring", "Commander's cupola", "Vision blocks"} if before_e else set()
    gone |= {"Baggage bin"} if old else set()
    gone |= {"Side doors"} if before_f else set()
    gone |= {"Towing cable"} if before_f else set()
    gone |= {"Mantlet"} if old else set()
    gone |= {"Ball mount of the bow MG"} if before_f else set()
    gone |= {"Driver's visor"} if kind in STEPPED else set()
    gone |= {"Air intakes"} if old else set()
    gone |= {"Sleeve"} if kind in SHORT else set()
    gone |= {"Spare links"}
    note = None
    for k, members in sec.items():
        keep, note = [], None
        for p in members:
            note = p.note or note  # later boxes of a group have no note of their own
            if note in gone or k == "gunModel" and kind in "bc" or k == "animBarrelModel" or k in ("leftPlates", "rightPlates"):
                continue
            if note == "Brake cowls" and p.mat == "cast" and before_f or p.mat == "guard" and note == "Track guards" and kind in "de" and p.P[:, 0].min() / U > 2.2:
                continue
            if kind in STEPPED and note == "Superstructure" and p.P[:, 0].max() / U > 1.5:
                continue
            if p.mat == "grille" and before_f:
                p.mat = "paint"
            if note == "Baggage bin" and kind == "d":
                p.only = LATE
            if note == "Shovel":  # further back, where the guard is still level
                p.P[:, 0] -= .25 * U
            keep.append(p)
        members[:] = keep
    for name in list(t.attachments):
        for k in t.attachments.pop(name):
            sec.pop(k)

    # ------------------------------------------------------------------ hull
    t.section("bodyModel")
    FY, RY = h.FY, h.RY
    edge = lambda x: .94 + (2.01 - x) * .2477  # half width of the superstructure where it narrows
    roof = lambda x: RY - (x - .90) * .0725
    plate = 2.0  # x of the plate the bow MG or the pistol port sits in, at their height
    if kind in STEPPED:
        plate = 1.775
        q = [(.90, FY, SW), (plate + .01, FY, edge(plate + .01)), (plate - .04, roof(plate), edge(plate + .01)), (.90, RY, SW)]
        add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Superstructure")
        # the driver sits further forward; the side between the two plates is cut at an angle
        y1, zi, zo = roof(1.95), .14, .31
        q = [(plate - .05, FY, zo), (2.01, FY, zi), (1.955, y1, zi), (plate - .09, y1, zo)]
        add(P8([(x, y, -edge(x if x > 1.9 else plate)) for x, y, _ in q] + q, "paint"), "Driver's plate")
        if kind == "a":
            rod((1.865, 1.30, .235), (1.865, 1.47, .235), .13, "visor", "Hatch in the angled plate", up=(.60, 0, .80), h=.06)
        else:
            cyl((1.86, 1.36, .20), (1.93, 1.36, .25), .075, .045, 6, "cast", "Pistol port in the angled plate", flat=1)
        box(1.95, 2.055, 1.27, 1.37, -.55, -.10, note="Driver's visor")
        side([(1.95, 1.37), (2.07, 1.37), (2.03, 1.44), (1.94, 1.44)], -.60, -.05)
    if kind == "a":
        cyl((plate - .05, 1.40, .66), (plate + .09, 1.40, .66), .175, .115, 8, "cast", "Ball mount of the bow MG")
    elif kind in "de":
        box(plate - .05, plate + .05, 1.30, 1.49, .51, .81, "cast", "Ball mount of the bow MG")
        if kind == "e":
            side([(plate - .02, 1.245), (plate + .035, 1.245), (plate + .01, 1.525), (plate - .05, 1.525)], .33, .97, "plate", "Armour bolted on the front")
            side([(1.98, 1.245), (2.04, 1.245), (2.035, 1.27), (1.98, 1.27)], -.92, .12, "plate")
            for s in LR:
                sbox(s, -.60, .88, 1.255, 1.595, SW - .01, SW + .02, "plate", "Armour bolted on the sides")
    elif kind in "bc":
        cyl((1.95, 1.345, .66), (2.055, 1.345, .66), .085, .035, 8, "cast", "Pistol port of the radio operator", flat=1)
        side([(1.95, 1.32), (2.045, 1.32), (2.02, 1.48), (1.94, 1.48)], .27, .54, "visor", "Visor of the radio operator")
    # visors in the narrowing sides, drip rail over the one of the driver
    for s in LR:
        q = [(x, y, edge(x) + o) for o in (-.03, .025) for x, y in ((1.32, 1.34), (1.58, 1.34), (1.58, 1.465), (1.32, 1.465))]
        add(P8([(x, y, s * z) for x, y, z in q], "visor"), "Visors in the sides")
    if old:
        for s in LR:
            for x in (-2.10, -1.47, -.87):
                sbox(s, x - .015, x + .015, FY, 1.43, .96, 1.16, note="Air intakes")
            for y in (1.285, 1.335, 1.385):
                sbox(s, -2.10, -.84, y - .012, y + .012, .96, 1.14)
    if kind in "de":  # guards with a flat front that reaches far forward
        x1, y1, x2, y2 = (2.90, 1.13, 3.10, .83) if kind == "d" else (2.98, 1.14, 3.20, .79)
        for s in LR:
            z0, z1 = min(s * .92, s * 1.435), max(s * .92, s * 1.435)
            side([(2.30, FY - .012), (x1, y1 - .012), (x1, y1 + .012), (2.30, FY + .012)], z0, z1, "guard", "Track guards")
            side([(x1 - .015, y1 - .01), (x2 - .015, y2), (x2, y2 + .01), (x1, y1 + .012)], z0, z1, "guard")
    # second headlight, on the right guard; the covered driving light is on the left one
    rod((2.30, FY, 1.02), (2.30, 1.36, 1.02), .045, "paint", "Headlight on the right")
    cyl((2.22, 1.41, 1.02), (2.29, 1.41, 1.02), .05, .085, 8, "lamp")
    cyl((2.29, 1.41, 1.02), (2.37, 1.41, 1.02), .085, .085, 8, "lamp", lens=1)
    if kind not in "abg":
        cyl((2.42, 1.20, -1.28), (2.42, 1.325, -1.28), .11, .085, 6, "paint", "Covered driving light", flat=1)
    # aerial on the right side with the wooden trough into which it folds
    box(-1.40, .58, 1.395, 1.465, 1.235, 1.305, "trough", "Trough of the aerial")
    cyl((.72, 1.34, 1.27), (.72, 1.49, 1.27), .05, .035, 6, "cast", "Aerial")
    rod((.72, 1.49, 1.27), (.72, 3.45, 1.27), .02, "rod")
    rod((-.90, 1.33, 1.27), (.45, 1.33, 1.27), .03, "steel", "Crank")
    if kind != "g":
        rod((-.38, 1.275, -1.33), (.55, 1.275, -1.33), .04, "steel", "Track tool on the left guard")
        cyl((-.40, 1.255, -1.33), (-.40, 1.29, -1.33), .06, .06, 6, "steel", flat=1)
    if kind == "e":
        for s in LR:
            cyl((-1.67, 1.49, s * 1.235), (-1.67, 1.49, s * 1.43), .235, .235, 12, "tyre", "Spare road wheels", flat=1, up=(0, 1, 0))
            rod((-1.67, 1.28, s * 1.455), (-1.67, 1.70, s * 1.455), .035, "steel", "Holders of the spare wheels")
    # spare links on the lower nose
    if kind in "dg":
        lower = lambda v: np.array((2.78 + .125 * v, .545 + .43 * v, 0))
        spare(lower(.52), (0, 0, 1), (.96, -.279, 0), 8 if kind == "d" else 7, wide=.38, step=.133)

    # ------------------------------------------------------------------ rear plate
    if before_f:
        cyl((-2.33, 1.08, -.60), (-2.33, 1.08, .80), .165, .165, 8, "exhaust", "Silencer", flat=1)
        rod((-2.36, 1.22, -.36), (-2.42, 1.31, -.36), .09, "exhaust")
        cyl((-2.255, 1.315, -.50), (-2.255, 1.315, .36), .055, .055, 6, "exhaust", "Silencer of the generator", flat=1)
        rod((-2.25, 1.315, -.50), (-2.22, 1.03, -.71), .05, "exhaust")
        for z in (-.22, .55):
            sbox(1, -2.36, -2.13, .86, .94, z - .07, z + .07, "cast")
    if kind in "bc":  # a rack of five smoke candles above the silencer
        box(-2.44, -2.28, 1.335, 1.36, -.02, .46, "steel", "Smoke candles")
        for i in range(5):
            rod((-2.37, 1.17, .03 + .095 * i), (-2.37, 1.335, .03 + .095 * i), .075, "smoke")
    elif not before_e and kind != "g":  # the same in an armoured box
        x0, x1, y0, y1, z0, z1 = (-2.46, -2.20, 1.29, 1.58, -.18, .34) if kind == "e" else (-2.31, -2.12, 1.28, 1.55, -.88, -.43)
        box(x0, x1, y0, y1, z0, z1, "paint", "Armoured box of the smoke candles")
        for i in range(4):
            z = z0 + (z1 - z0) * (i + .5) / 4
            rod((x0 + .07, y0 - .05, z), (x0 + .07, y0, z), .07, "smoke")
    if old:
        x = lambda y: -2.20 + (y - FY) * .235
        for a, b in (((1.44, -.96), (1.56, 0)), ((1.56, 0), (1.44, .96)), ((1.54, -.96), (1.40, 0)), ((1.40, 0), (1.54, .96))):
            rod((x(a[0]), *a), (x(b[0]), *b), .05, "cable", "Towing cable")

    # ------------------------------------------------------------------ turret
    t.section("turretModel")
    B, R, YT, ring = h.B, h.R, h.YT, list(h.RING)
    cx = -.58 if kind == "a" else CX  # the narrower drum of the Ausf. A stands further back
    if before_e:  # its rear leans further forward, and the drum of the cupola runs down through it
        ring[:3] = [(-1.07 if kind == "a" else -1.005, .17, -.70, .15), (-.94 if kind == "a" else -.875, .48, -.66, .33), (-.685, .83, -.53, .58)]
        for (x0, w0, u0, v0), (x1, w1, u1, v1) in zip(ring, ring[1:]):
            q = [(x0, B, -w0), (x1, B, -w1), (u1, YT(u1), -v1), (u0, YT(u0), -v0), (x0, B, w0), (x1, B, w1), (u1, YT(u1), v1), (u0, YT(u0), v0)]
            add(P8([(x, y, z + TZ0) for x, y, z in q], "paint"), "Turret", tw=1)
        q = [(.64, B, -.945), (.985, B, -.66), (.91, 2.172, -.715), (.62, YT(.62), -.725)]
        add(P8([(x, y, z + TZ0) for x, y, z in q] + [(x, y, -z + TZ0) for x, y, z in q], "paint"), "Turret", tw=1)
        cyl((0, 1.60, TZ0), (0, B + .01, TZ0), .85, .85, 16, "hole", "Turret ring")
        cyl((cx, 1.79, CZ), (cx, 2.30, CZ), .345, .345, 16, "cast", "Commander's cupola")
        if kind == "a":  # a plain drum with slits
            cyl((cx, 2.30, CZ), (cx, 2.585, CZ), .335, .335, 16, "drumcupola", flat=1)
        else:
            cyl((cx, 2.29, CZ), (cx, 2.345, CZ), .345, .385, 12, "cupola")
            cyl((cx, 2.345, CZ), (cx, 2.46, CZ), .385, .355, 12, "cupola")
            cyl((cx, 2.46, CZ), (cx, 2.535, CZ), .335, .33, 12, "cast")
            for i in range(5):
                a = np.radians(i * 72)
                d = np.array((np.cos(a), 0, np.sin(a)))
                rod(np.array((cx, 2.405, CZ)) + d * .30, np.array((cx, 2.405, CZ)) + d * .395, .14, "periscope", "Vision blocks", h=.10)
        box(-.13, .07, R - .01, R + .025, CZ - .27, CZ + .27, "visor", "Hatch in the roof")
        cyl((-.06, R - .01, .42), (-.06, R + .03, .42), .10, .10, 6, "paint", "Cover of the signal port", flat=1)
        if kind == "a":
            cyl((-.06, R - .01, -.53), (-.06, R + .03, -.53), .10, .10, 6, "paint", flat=1)
        else:  # an armoured spout for the flare pistol
            cyl((-.06, R - .01, -.53), (-.06, 2.49, -.53), .085, .05, 6, "cast", "Spout of the signal port", flat=1)
    else:
        cyl((-.05, R - .01, -.53), (-.05, 2.292, -.53), .115, .105, 8, "paint", "Cover of the signal port", flat=1)

    def wall(i, along, up, s):
        """A point of the turret wall between two corners of its outline, the direction along it, the one up it and the one out of it."""
        (x0, w0, u0, v0), (x1, w1, u1, v1) = ring[i], ring[i + 1]
        low, high = (np.array(v) for v in (((x0, B, w0), (x1, B, w1)), ((u0, YT(u0), v0), (u1, YT(u1), v1))))
        p0, p1 = low[0] + (low[1] - low[0]) * along, high[0] + (high[1] - high[0]) * along
        c, a, b = p0 + (p1 - p0) * up, low[1] - low[0], p1 - p0
        a, b = a / np.linalg.norm(a), b / np.linalg.norm(b)
        n = np.cross(b, a)
        n = n if n @ np.array((c[0], 0, c[2])) > 0 else -n
        m = np.array((1, 1, s))
        return c * m + (0, 0, TZ0), a * m, b * m, n * m

    def on_wall(i, along, up, s, w, hh, out, mat, note):
        """A plate on the turret wall, w long and hh high."""
        c, a, b, n = wall(i, along, up, s)
        q = [c + a * u * w / 2 + b * v * hh / 2 + n * o for o in (-.03, out) for u, v in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        add(P8(q, mat), note)

    for s in LR:
        rod((.80, 2.165, s * .70 + TZ0), (.875, 2.19, s * .70 + TZ0), .03, "steel", "Lifting hooks", h=.05)
        if before_f:  # one leaf with a visor
            on_wall(2, .55, .545, s, .52, .42, .03, "door1", "Side doors")
            on_wall(2, .56, .60, s, .20, .12, .065, "visor", "Visors of the doors")
        if kind != "g":  # the visors beside gunner and loader were left out from the Ausf. G on
            on_wall(3, .52, .54, s, .29, .16, .045, "visor", "Visors of the turret sides")
        if kind == "a":
            on_wall(1, .5, .56, s, .15, .26, .025, "visor", "Flaps in the turret rear")
        else:
            c, _, _, n = wall(1, .42 if before_e else .72, .55, s)
            cyl(c - n * .02, c + n * .045, .08, .045, 6, "cast", "Pistol ports in the turret rear", flat=1)
        # front: an observation visor on each side of the gun; the Ausf. G kept the one of the gunner
        x = lambda y: .985 - (y - B) * .1423
        if kind == "a":
            side([(x(1.92) - .02, 1.92), (x(1.92) + .02, 1.92), (x(2.15) + .02, 2.15), (x(2.15) - .02, 2.15)], TZ0 + s * .545 - .085, TZ0 + s * .545 + .085, "visor", "Flaps in the turret front")
        elif kind != "g" or s < 0:
            side([(x(1.90) - .02, 1.90), (x(1.90) + .02, 1.90), (x(2.08) + .055, 2.06), (x(2.08) - .02, 2.08)], TZ0 + s * .595 - .085, TZ0 + s * .595 + .085, "visor", "Visors of the turret front")
        if kind == "g":  # three smoke dischargers a side
            for i in range(3):
                c = np.array((.72, 1.935 + .105 * i, TZ0 + s * (.905 - .06 * i)))
                cyl(c, c + (.17, .09, s * .06), .048, .048, 6, "launcher", "Smoke dischargers")
    # ------------------------------------------------------------------ hatch covers: two leaves
    t.section("turretDoorCloseModel")
    top = 2.585 if kind == "a" else 2.535
    cyl((cx, top, CZ), (cx, top + .03, CZ), .285, .27, 12, "lid", "Hatch covers, closed", flat=1, leaves=1)
    t.section("turretDoorOpenModel")
    for s in LR:
        side([(cx - .27, top), (cx + .27, top), (cx + .17, top + .25), (cx - .17, top + .25)], CZ + s * .30 - .013, CZ + s * .30 + .013, "leaf", "Hatch covers, open")
    box(cx - .22, cx + .22, top - .002, top + .007, CZ - .24, CZ + .24, "hole")

    # ------------------------------------------------------------------ gun
    t.section("barrelModel")
    GZ = TZ0
    if old:  # a mantlet that moves behind the opening of the turret front
        for y0, y1, xa, xb in ((-.215, -.10, .975, 1.075), (-.10, .065, 1.075, 1.075), (.065, .165, 1.075, .96)):
            side([(.90, TY + y0), (xa, TY + y0), (xb, TY + y1), (.90, TY + y1)], GZ - .36, GZ + .40, "mantlet", "Mantlet")
        t.section("turretModel")
        for s in LR:
            side([(.93, 1.73), (1.03, 1.73), (.985, 2.155), (.90, 2.155)], min(GZ + .02 + s * .385, GZ + .02 + s * .425), max(GZ + .02 + s * .385, GZ + .02 + s * .425), "cast", "Frame of the mantlet")
        for y0, y1, xo in ((1.70, 1.735, 1.035), (2.14, 2.175, .99)):
            box(.88, xo, y0, y1, GZ - .405, GZ + .445, "cast")
        t.section("barrelModel")
    if kind not in ("a", "b", "g"):  # bends the aerial aside when the gun is low
        xa, xb = (1.62, 2.03) if kind in SHORT else (1.62, 2.88)
        box(xa, xb, TY - .145, TY - .13, GZ - .035, GZ + .035, "steel", "Deflector of the aerial")
        box(1.20, 1.235, TY - .155, TY - .13, GZ - .24, GZ + .36, "steel")
        for z in (-.23, .35):
            rod((1.22, TY - .14, GZ + z), (1.70, TY - .14, GZ), .022, "steel")
    t.section("animBarrelModel")
    if kind in SHORT:
        cyl((1.40, TY, GZ), (1.755, TY, GZ), .080, .080, 8, "paint", "7.5 cm KwK 37 L/24")
        cyl((1.755, TY, GZ), (1.83, TY, GZ), .080, .058, 8, "paint")
        cyl((1.83, TY, GZ), (2.055, TY, GZ), .058, .056, 8, "barrel")
        muzzle = 2.055
    else:
        cyl((1.93, TY, GZ), (2.70, TY, GZ), .076, .070, 8, "barrel", "7.5 cm KwK 40 L/43")
        cyl((2.70, TY, GZ), (3.40, TY, GZ), .070, .066, 8, "barrel")
        if kind == "f2":  # a globe with one chamber
            cyl((3.40, TY, GZ), (3.46, TY, GZ), .070, .105, 8, "brake", "Muzzle brake")
            cyl((3.46, TY, GZ), (3.57, TY, GZ), .118, .118, 8, "brake")
            cyl((3.57, TY, GZ), (3.626, TY, GZ), .105, .068, 8, "brake")
            for s in LR:
                box(3.475, 3.555, TY - .05, TY + .05, GZ + s * .1095 - .002, GZ + s * .1095 + .002, "hole")
            muzzle = 3.626
        else:  # two chambers
            cyl((3.40, TY, GZ), (3.455, TY, GZ), .073, .125, 8, "brake", "Muzzle brake")
            cyl((3.455, TY, GZ), (3.48, TY, GZ), .125, .120, 8, "brake")
            cyl((3.56, TY, GZ), (3.60, TY, GZ), .112, .108, 8, "brake")
            cyl((3.675, TY, GZ), (3.745, TY, GZ), .105, .102, 8, "brake")
            cyl((3.745, TY, GZ), (3.77, TY, GZ), .102, .06, 8, "brake")
            for s in LR:
                box(3.47, 3.70, TY + s * .085 - .018, TY + s * .085 + .018, GZ - .05, GZ + .05, "brake")
            box(3.47, 3.69, TY - .067, TY + .067, GZ - .012, GZ + .012, "hole")
            muzzle = 3.77
    # ------------------------------------------------------------------ bow machine gun
    mg = None
    if kind not in "bc":
        mg = h.MG.copy()
        if kind in STEPPED:
            mg = np.array((plate + .04, 1.40, .66))
            for p in sec["gunModel"]:
                p.P = (p.P + (mg - h.MG) * U).round(3)
                if hasattr(p, "cen"):
                    p.cen = p.cen + (mg - h.MG) * U
    # ------------------------------------------------------------------ narrower track of the first versions: 380 mm
    if before_f:
        for p in sec["fancyTrackModel"]:
            wide = np.abs(p.P[:, 2]) > 2
            p.P[wide, 2] = (p.P[wide, 2] - np.sign(p.P[wide, 2]) * .16).round(3)
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), mg=mg, muzzle=muzzle, cupola=(cx, CZ), states=(EARLY, LATE) if kind == "d" else (None,), links=lambda: t.links(TR, PITCH, TZ))


if __name__ == "__main__":
    for name in KINDS:
        v = build(name)
        print("Ausf.", name.upper())
        v.tank.report(ignore=("rod",))
