"""Panzerjaeger Tiger Ausf. B (Sd.Kfz. 186 and 185), the Jagdtiger, built from the Tiger Ausf. B.

build(kind) loads a fresh Tiger Ausf. B, takes its turret off, lengthens the hull by 27 cm behind the driver and sets the casemate on it. Same coordinates as the
tank: x forward from the axis its turret had, y above the ground, z to the right. Casemate, mantlet and roof were measured on reference meshes and checked
against published dimensions. Run this file to print the box count, size and links of all.

    h  nine overlapping wheels on torsion bars after Henschel: AUTUMN (September 1944), LATE (from December 1944, without the 20 t jack)
    p  eight smaller wheels in four bogies after Porsche, chassis 305001 and 305003 to 305012: FIRST (early 1944), SUMMER (August 1944, with the outer travel lock)
    8  Sd.Kfz. 185 with the 8.8 cm Pak 43/3 of the Jagdpanther, chassis 305078 to 305081 of April 1945, otherwise as LATE. No photo of it is known and no
       source describes its mount. Here the gun lies in the trunnions of the 12.8 cm gun, whose cast mantlet stays and gets a sleeve that narrows to the barrel
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from cat_parts import LR, spare_links, steel_wheel, track_path, unit
from guns import barrel_pak43, barrel_pak44


def load():
    """A fresh Tiger Ausf. B, which this file may take apart."""
    spec = importlib.util.spec_from_file_location("tiger_b", HERE.parent / "tiger_ausf_b/model.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


tiger = load()
PITCH, TZ, TH, GUARDS, HW, RY, SP, SR, IR = (getattr(tiger, k) for k in ("PITCH", "TZ", "TH", "GUARDS", "HW", "RY", "SP", "SR", "IR"))
BASE = tiger.BASE  # the painter of the tank expects it
AUTUMN, LATE, FIRST, SUMMER = "autumn", "late", "first", "summer"
EARLY, LAST = "early", "last"  # states of the tank, for its painter
STATES = {"h": (AUTUMN, LATE), "p": (FIRST, SUMMER), "8": (LATE,)}
LONGER = .27  # the hull is that much longer than the tank's
ID = (-2.67, .655)
AX = [2.405 - .53 * i for i in range(9)]
WY, WR = .505, .40
PAX = [2.34 - .595 * i for i in range(8)]
PY0, PR = .455, .35  # axles and radius of the 700 mm wheels
TX, TY, GZ = 1.25, 2.20, 0.  # pivot of the gun, which sits in the middle
TR = {"h": track_path(SP, SR, ID, IR + TH, AX, WY + WR + TH, WY - WR - TH), "p": track_path(SP, SR, ID, IR + TH, PAX, PY0 + PR + TH, PY0 - PR - TH)}
TR["8"] = TR["h"]
ROOF = 2.865
B0, B1, F0, F1 = -1.58, -1.47, 1.535, 1.29  # casemate: rear below and above, front below and above
GONE = {"Guards of the turret ring", "Ventilator between the hatches", "Swing arms", "Arm of the idler"}


def stretch(x):
    """Where a point of the tank's hull lies on the longer one. Everything in front of 1.2 m stays, everything behind -1.2 m moves as a whole."""
    return x - LONGER * np.clip((1.2 - np.asarray(x, float)) / 2.4, 0, 1)


X0 = np.linspace(-5, 5, 2001)
X1 = stretch(X0)


def shrink(x):
    """The way back: the point of the tank whose paint belongs here."""
    return np.interp(x, X1, X0)


def casemate_front(y):
    return F0 + (F1 - F0) * (y - RY) / (ROOF - RY)


def casemate_rear(y, z, o=0.):
    n = unit((-(ROOF - RY), B1 - B0, 0))
    return np.array((B0 + (B1 - B0) * (y - RY) / (ROOF - RY), y, z)) + n * o


def strip(b):
    """Takes off the turret and what its axis held, and lengthens the rest."""
    t = b.tank
    U = t.U
    for k, members in t.sections.items():
        note, keep = None, []
        for p in members:
            note = p.note = p.note or note  # later boxes of a group have no note of their own
            wheel = k.endswith("WheelModels")
            if k == "bodyModel" and note in GONE or wheel and note != "Sprocket" or k not in ("bodyModel", "gunModel", "fancyTrackModel", "leftGuards", "rightGuards") and not wheel:
                continue
            if k in ("bodyModel", "leftGuards", "rightGuards"):
                p.P[:, 0] = (stretch(p.P[:, 0] / U) * U).round(3)
                if hasattr(p, "cen"):
                    p.cen = np.array((stretch(p.cen[0] / U) * U, *p.cen[1:]))
            keep.append(p)
        members[:] = keep
    t.sections.update({"bodyDoorCloseModel": [], "bodyDoorOpenModel": []})
    t.sections.pop("mountModel", None)


def bell(t, rings, material, note, floor=None, n=12):
    """Cast part between oval rings (x, height of the middle, half height, half width), in flat slabs across the vehicle."""
    cuts = sorted(round(-np.cos(np.pi / n + 2 * np.pi * i / n), 6) for i in range(n // 2))
    for a, b in zip(rings, rings[1:]):
        for c0, c1 in zip(cuts, cuts[1:]):
            q = [(x, max(y + c * h, floor or -9), w * np.sqrt(1 - c * c)) for (x, y, h, w), c in ((a, c0), (b, c0), (b, c1), (a, c1))]
            t.add(t.corners([(x, y, -w) for x, y, w in q] + [(x, y, w) for x, y, w in q], material), note)


def build(kind):
    b = load().build("h")
    strip(b)
    t, hull, states = b.tank, b.hull, STATES[kind]
    add, P8, box, plan, rod, cyl = t.add, t.corners, t.box, t.plan, t.rod, t.cyl
    wide, old = hull.wide, kind == "p"
    lock = SUMMER if old else None
    for p in t.sections["bodyModel"]:
        if p.note == "Jack" and not old:
            p.only = AUTUMN

    # ------------------------------------------------------------------ casemate: its sides run on from those of the hull
    t.section("bodyModel")
    q = [(B0, RY - .01, wide(RY)), (F0, RY - .01, wide(RY)), (F1, ROOF, wide(ROOF)), (B1, ROOF, wide(ROOF))]
    add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Casemate")
    bell(t, [(1.36, 2.30, .46, .76), (1.57, 2.285, .41, .67), (1.67, 2.28, .37, .56)], "cast", "Cast collar of the gun", floor=RY + .005)
    # two doors in the rear, hung at their outer edges, with a rain strip above
    for s in LR:
        d = [casemate_rear(y, s * z, o) for o in (-.01, .05) for y, z in ((2.00, .008), (2.00, .50), (2.68, .50), (2.68, .008))]
        add(P8(d, "reardoor"), "Doors in the rear of the casemate")
        for y in (2.12, 2.56):
            cyl(casemate_rear(y - .06, s * .55, .05), casemate_rear(y + .06, s * .55, .05), .05, .05, 6, "cast", "Hinges of the doors")
        rod(casemate_rear(2.24, s * .11, .09), casemate_rear(2.46, s * .11, .09), .025, "steel", "Handles of the doors", up=(1, 0, 0))
    a = casemate_rear(2.725, 0, .03)
    rod(a + (0, 0, -.56), a + (0, 0, .56), .07, "paint", "Rain strip", h=.025)
    # spare links, three pairs in two rows a side
    for s in LR:
        for x in (-.99, .01, 1.01):
            for y in (2.09, 2.43):
                spare_links(t, hull.on(x, y, s), hull.up(s), hull.out(s), n=2, wide=.80)
        rod((-.05, 2.76, s * (wide(2.76) + .02)), (.03, 2.76, s * (wide(2.76) + .02)), .05, "steel", "Lifting eyes", h=.09)
    # ------------------------------------------------------------------ its roof
    y = ROOF
    for x, z, r, h, mat, note in ((-.46, -.04, .17, .03, "paint", "Ventilator over the breech"), (-.25, -.61, .135, .035, "cast", "Close defence weapon"), (.08, -.57, .12, .03, "cast", "Periscope of the loader"),
                                  (.05, .32, .43, .03, "turntable", "Ring of the commander's hatch"), (.79, .46, .28, .03, "turntable", "Turntable of the commander's periscope")):
        cyl((x, y - .01, z), (x, y + h, z), r, r * .96, 12 if r > .2 else 8, mat, note, flat=1)
    for x, z, a in ((.08, -.57, 20), (.05 - .20, .32 + .31, 120), (-1.10, -.66, 200), (-1.10, .66, 160)):
        d = np.array((np.cos(np.radians(a)), 0, np.sin(np.radians(a))))
        c = np.array((x, y + .055, z))
        rod(c - d * .05, c + d * .05, .15, "periscope", "Periscopes", h=.07)
    box(.80, .98, y + .025, y + .05, .15, .33, "hatch", "Flap for the scissors telescope")
    box(.72, .84, y + .02, y + .115, .40, .52, "periscope", "Periscope of the commander")
    # slide over the slot in which the sight follows the gun
    c = np.array((TX - .45, y + .012, -.10))
    for a0, a1 in zip(np.radians((-132, -112, -92, -72)), np.radians((-112, -92, -72, -52))):
        rod(c + (np.cos(a0) * .34, 0, np.sin(a0) * .34), c + (np.cos(a1) * .34, 0, np.sin(a1) * .34), .10, "paint", "Slide over the slot of the gun sight", h=.03)
    for x, z in ((-1.20, -.76), (-1.20, .76), (1.18, -.72), (1.18, .72)):
        rod((x - .05, y + .045, z), (x + .05, y + .045, z), .035, "steel", "Lifting hooks", h=.11)
    t.section("bodyDoorCloseModel")
    cyl((.13, y + .03, .39), (.13, y + .06, .39), .285, .275, 12, "lid2", "Hatch cover of the commander, closed", flat=1)
    rod((.06, y + .08, .30), (.20, y + .08, .30), .025, "steel")
    t.section("bodyDoorOpenModel")
    cyl((-.20, y + .31, .39), (-.23, y + .30, .39), .285, .275, 12, "lid2", "Hatch cover of the commander, open", flat=1)
    rod((-.17, y + .01, .39), (-.17, y + .12, .39), .06, "steel")
    cyl((.13, y + .03, .39), (.13, y + .034, .39), .26, .26, 12, "hole", flat=1)

    # ------------------------------------------------------------------ front plate and deck
    t.section("bodyModel")
    cyl((2.47, RY - .01, 1.06), (2.47, RY + .035, 1.06), .19, .165, 8, "cast", "Ventilator of the driver's compartment")
    cyl((2.47, RY + .035, 1.06), (2.47, RY + .07, 1.06), .165, .09, 8, "cast")
    N = unit((.85, 1, 0))
    at = lambda yy, z, o=0.: np.array((hull.front(yy), yy, z)) + N * o
    for s in LR:  # folded down on the front plate
        rod(at(1.30, s * .50, .05), at(1.83, s * .09, .05), .055, "paint", "Travel lock of the gun", up=N, only=lock)
        rod(at(1.24, s * .50, .035), at(1.32, s * .50, .035), .13, "cast", "Travel lock of the gun", up=N, h=.08, only=lock)
    rod(at(1.33, -.48, .05), at(1.33, .48, .05), .04, "paint", "Travel lock of the gun", up=N, only=lock)
    for s in LR:
        rod(at(1.79, s * .055, .05), at(1.90, s * .15, .05), .05, "cast", "Travel lock of the gun", up=N, h=.09, only=lock)
    aa = None
    if not old:  # post for a machine gun against aircraft on the engine deck
        x, z = -2.80, -.42
        box(x - .09, x + .09, RY - .01, RY + .05, z - .09, z + .09, "cast", "Post of the anti-aircraft machine gun")
        rod((x, RY + .05, z), (x, RY + .93, z), .05, "steel", "Post of the anti-aircraft machine gun")
        for s in LR:
            rod((x, RY + .05, z + s * .07), (x, RY + .22, z + s * .02), .025, "steel")
        t.sections["mountModel"] = []
        t.section("mountModel")
        box(x - .035, x + .035, RY + .92, RY + .97, z - .04, z + .04, "steel", "Fork of the anti-aircraft machine gun, turns on its post")
        for s in LR:
            box(x - .016, x + .016, RY + .96, RY + 1.03, z + s * .031 - .005, z + s * .031 + .005, "steel")
        aa = np.array((x, RY + 1.015, z))

    # ------------------------------------------------------------------ gun sight, turns with the gun
    t.section("turretModel")
    x, z = c[0] + np.cos(np.radians(-92)) * .34, c[2] + np.sin(np.radians(-92)) * .34
    cyl((x, y + .02, z), (x, y + .06, z), .07, .065, 8, "cast", "Head of the gun sight")
    box(x - .05, x + .06, y + .06, y + .13, z - .05, z + .05, "periscope", "Head of the gun sight")
    # ------------------------------------------------------------------ mantlet and gun
    t.section("barrelModel")
    bell(t, [(1.645, 2.315, .39, .59), (1.90, 2.27, .345, .46), (2.16, 2.225, .265, .295)], "mantlet", "Mantlet, shaped like a bell")
    cyl((2.16, TY, 0), (2.21, TY, 0), .285, .285, 10, "cast", "Collar of the sleeve")
    light = kind == "8"
    for x0, x1, r0, r1 in ((2.21, 2.42, .245, .232), (2.42, 2.52, .232, .150), (2.52, 2.74, .150, .135)) if light else ((2.21, 2.63, .245, .212),):
        cyl((x0, TY, 0), (x1, TY, 0), r0, r1, 10, "cast", "Sleeve of the gun")
    rod((2.00, TY + .36, 0), (2.17, TY + .31, 0), .03, "steel", "Lifting eye of the mantlet", h=.09)
    t.section("animBarrelModel")
    muzzle = 6.15 if light else 6.67  # both guns with their trunnions at the same place
    (barrel_pak43 if light else barrel_pak44)(t, muzzle, TY, 0, 2.60)

    # ------------------------------------------------------------------ running gear
    t.section("bodyModel")
    for s in LR:
        cyl((ID[0], ID[1], s * .95), (ID[0], ID[1], s * 1.20), .10, .09, 6, "cast", "Arm of the idler")
        if old:
            for x0, x1 in zip(PAX[::2], PAX[1::2]):
                m = (x0 + x1) / 2
                box(m - .17, m + .17, .46, .70, min(s * .955, s * 1.08), max(s * .955, s * 1.08), "cast", "Bogies, each with a torsion bar along the hull")
                rod((x0 + .05, .49, s * 1.10), (x1 - .05, .49, s * 1.10), .07, "cast", h=.13)
                cyl((m - .30, .62, s * 1.03), (m + .30, .62, s * 1.03), .06, .06, 6, "cast")
        else:
            for x in AX:
                rod((x + .28, .62, s * 1.02), (x, WY, s * 1.02), .09, "cast", "Swing arms", h=.13)
    for name, s in zip(("leftTrackWheelModels", "rightTrackWheelModels"), LR):
        t.section(name)
        for i, x in enumerate(PAX if old else AX):
            c, r = (x, PY0 if old else WY), PR if old else WR
            outer = i % 2 == 0
            steel_wheel(t, s, c, *((1.55, 1.63) if outer else (1.27, 1.35)), 16 if outer else 12, note=f"Steel wheels, {'outer' if outer else 'inner'} pairs", r=r)
            steel_wheel(t, s, c, *((1.42, 1.50) if outer else (1.14, 1.22)), 8, "steelwheel2", r=r)

        def w(z0, z1, r0, r1, n, mat, note=None, **extra):
            cyl((*ID, s * z0), (*ID, s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        w(1.50, 1.56, IR, IR, 12, "idler", "Idler", face=s)
        w(1.21, 1.27, IR, IR, 12, "idler")
        w(1.27, 1.59, .09, .08, 6, "hub")

    if kind == "8":  # a single state: what belongs to others is left out, not hidden by the skin
        for members in t.sections.values():
            members[:] = [p for p in members if getattr(p, "only", None) is None or LATE in np.atleast_1d(p.only)]
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), mg=b.mg, aa=aa, hull=hull, trunnion=(TX, TY), muzzle=muzzle, states=states, cupola=(.05, ROOF, .32), ring=b.ring,
                           links=lambda: t.links(TR[kind], PITCH, TZ))


if __name__ == "__main__":
    for k in "hp8":
        v = build(k)
        P = np.array(TR[k] + TR[k][:1])
        print("==", k, "track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m")
        v.tank.report(ignore=("rod",))
        print("links per side", round(len(v.links()) / len(v.tank.sections["fancyTrackModel"]) / 2, 1), {s: len(v.tank.scene(variant=s)) for s in v.states})
