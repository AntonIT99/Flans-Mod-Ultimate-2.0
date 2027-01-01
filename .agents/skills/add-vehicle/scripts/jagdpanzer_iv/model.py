"""Jagdpanzer IV with the 7.5 cm Pak 39 L/48 and Panzer IV/70 (V) and (A), built from the Panzer IV Ausf. H and J.

build(kind) loads a fresh Panzer IV, takes off turret and superstructure and sets the casemate on it. Same coordinates as the Panzer IV: x forward from
the axis its turret had, y above the ground, z to the right. Vomag gave its two vehicles a new sharp bow, Alkett kept the hull of the Ausf. J.
Shapes were measured on reference meshes and checked against published descriptions. Run this file to print the box count and size of every version.

    l48_60  Jagdpanzer IV, 60 mm front: ZERO (0-series with rounded corners), EARLY (January 1944), SPRING (April 1944)
    l48_80  Jagdpanzer IV, 80 mm front: SUMMER (June 1944), AUTUMN (October 1944)
    l70_v   Panzer IV/70 (V): EARLY (August 1944), LATE (December 1944)
    l70_a   Panzer IV/70 (A): EARLY (October 1944), LATE (January 1945)
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))


def load(name, folder):
    """A fresh copy of a Panzer IV, which this file may take apart."""
    spec = importlib.util.spec_from_file_location(name, HERE.parent / folder / "model.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


BASE = load("panzer_iv_h", "panzer_iv_ausf_h")
LR, U, G, TZ, TZ0, CX, CZ, PITCH, TR = (getattr(BASE, k) for k in ("LR", "U", "G", "TZ", "TZ0", "CX", "CZ", "PITCH", "TR"))
TY = BASE.TY
parts = []  # the painter of the Ausf. H expects it; the parts of each version come from build
KINDS = ("l48_60", "l48_80", "l70_v", "l70_a")
ZERO, EARLY, SPRING, SUMMER, AUTUMN, LATE = "zero", "early", "spring", "summer", "autumn", "late"
STATES = {"l48_60": (EARLY, ZERO, SPRING), "l48_80": (SUMMER, AUTUMN), "l70_v": (EARLY, LATE), "l70_a": (EARLY, LATE)}
PLATES, MESH = "plates", "mesh"
HW = .925  # half width of the lower hull
FY = 1.235  # track guards
GZ = .203  # the gun sits right of the middle
# what stays of the Panzer IV: hull below the track guards, engine compartment, running gear
KEPT = {"Lower hull", "Engine compartment", "Air intakes", "Track guards", "Hatches of the engine deck", "Handles", "Silencer", "Cover of the starter crank", "Tow coupling",
        "Track tensioners", "Bogies", "Leaf springs", "Bump stops", "Final drives", "Side plates with towing holes", "Flame-damping exhausts"}
KEPT_BY_ALKETT = {"Nose", "Brake cowls", "Headlight"}


def span(s, a, b):
    """z from a to b, both measured outwards on side s, in rising order."""
    return min(s * a, s * b), max(s * a, s * b)


def strip(h, kind):
    """Takes off turret, superstructure and everything fastened to them."""
    kept = KEPT | (KEPT_BY_ALKETT if kind == "l70_a" else set())
    running = ("leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel")
    for name in list(h.tank.attachments):
        for k in h.tank.attachments.pop(name):
            h.sec.pop(k)
    for k, members in h.sec.items():
        keep, note = [], None
        for p in members:
            note = p.note or note  # later boxes of a group have no note of their own
            p.note = note
            if k in running or k == "bodyModel" and note in kept:
                keep.append(p)
        members[:] = keep
    h.sec["bodyDoorCloseModel"], h.sec["bodyDoorOpenModel"] = [], []
    h.sec.pop("mountModel", None)


def build(kind):
    alkett, long = kind == "l70_a", kind != "l48_60" and kind != "l48_80"
    h = load("panzer_iv_base", "panzer_iv_ausf_j" if alkett else "panzer_iv_ausf_h")
    t, sec = h.tank, h.sec
    add, P8, box, side, plan, rod, cyl = t.add, t.corners, t.box, t.side, t.plan, t.rod, t.cyl
    sbox, spare = (h.h.sbox, h.h.spare) if alkett else (h.sbox, h.spare)
    states = STATES[kind]
    strip(h, kind)
    metres = lambda p: (p.P - (0, G, 0)) / U
    late = {"l48_60": (), "l48_80": (AUTUMN,), "l70_v": (LATE,), "l70_a": (EARLY, LATE)}[kind]  # without Zimmerit, September 1944 on
    three = (AUTUMN,) if kind == "l48_80" else (LATE,)  # three return rollers a side
    dampers = (LATE,) if kind == "l70_v" else (EARLY, LATE) if alkett else ()

    # ------------------------------------------------------------------ running gear
    for k in ("leftTrackWheelModels", "rightTrackWheelModels"):
        for p in sec[k]:
            x = metres(p)[:, 0].mean()
            if p.note == "Return rollers":
                first = not alkett or p.only == h.EARLY  # the Ausf. J already holds both sets
                p.only = None if kind == "l48_60" else tuple(v for v in states if v not in three) if first else three
            elif long and p.note == "Road wheels" and p.mat in ("tyre", "drum") and x > (.2 if alkett else 1.2):
                # steel tyres with hidden rubber on the first stations, as the long gun made the vehicle nose-heavy
                if alkett:
                    p.mat = {"tyre": "steeltyre", "drum": "steeldrum"}[p.mat]
                else:
                    p.only = EARLY
    if not alkett and kind != "l48_60":
        P = np.array(TR[-(4 * 3 + 1):])[::-1]
        for name, s in zip(("leftTrackWheelModels", "rightTrackWheelModels"), LR):
            t.section(name)
            for x in (1.609, .160, -1.289):
                y = np.interp(-x, -P[:, 0], P[:, 1]) - .121 - BASE.TH
                for z0, z1, r, n, mat in ((1.22, 1.285, .121, 8, "roller"), (1.12, 1.185, .121, 6, "roller"), (.92, 1.12, .045, 4, "dark")):
                    cyl((x, y, s * z0), (x, y, s * z1), r, r, n, mat, "Return rollers", up=(0, 1, 0), only=three)
            if long:
                for x in BASE.AX[:2]:
                    cyl((x, BASE.WY, s * 1.225), (x, BASE.WY, s * 1.315), .235, .235, 12, "steeltyre", "Steel-tyred road wheels", up=(0, 1, 0), only=LATE)
                    cyl((x, BASE.WY, s * 1.095), (x, BASE.WY, s * 1.185), .235, .235, 8, "steeldrum", up=(0, 1, 0), only=LATE)

    # ------------------------------------------------------------------ hull
    t.section("bodyModel")
    for p in sec["bodyModel"]:
        q = metres(p)
        if p.note == "Lower hull" and q[:, 0].max() > 2 and not alkett:  # ends below the front plate
            p.P[p.P[:, 0] > 2 * U, 0] = 1.90 * U
        elif p.note == "Engine compartment":  # reaches up to the casemate
            p.P[p.P[:, 0] > -.85 * U, 0] = -.70 * U
        elif p.note in ("Silencer", "Flame-damping exhausts"):
            p.only = tuple(v for v in states if (v in dampers) == (p.note != "Silencer")) or ("none",)
        elif p.note == "Side plates with towing holes":
            p.only = None
        elif alkett and p.only == h.LATE and p.note in KEPT:
            p.only = None
    sec["bodyModel"][:] = [p for p in sec["bodyModel"] if p.only != ("none",) and not (alkett and p.only == h.EARLY)]
    if kind == "l70_v":  # the two upright exhausts of the late Ausf. J
        for p in load("panzer_iv_late", "panzer_iv_ausf_j").sec["bodyModel"]:
            if metres(p)[:, 0].max() < -2.1 and p.mat in ("exhaust", "hole") and p.only == LATE and abs(metres(p)[:, 2].mean()) < .8:
                add(p, "Flame-damping exhausts")
    if alkett:
        front = casemate_a(t)
    else:
        front = casemate_v(t, kind)
        vomag_bow(t, kind, sbox)
    PX, PY, RY = front.pivot[0], front.pivot[1], front.roof
    roof_fittings(t, kind, front, late)
    deck_fittings(t, kind, late, dampers, spare)

    # ------------------------------------------------------------------ housing of the ball: cast, in the front plate and flush with the roof
    t.section("bodyModel")
    HX = PX + .03
    cyl((HX, PY - .20, GZ), (HX, PY + .33, GZ), .415, .415, 12, "cast", "Housing of the ball")
    cyl((HX, PY + .33, GZ), (HX, RY - .005, GZ), .415, .34, 12, "cast")
    side([(front.edge - .02, RY - .30), (HX, RY - .30), (HX, RY - .005), (front.edge - .02, RY - .005)], GZ - .36, GZ + .36, "cast")
    # rim bolted on the front plate around it
    a, b = front.plate
    u = (b - a) / np.linalg.norm(b - a)
    n = np.array((u[1], -u[0], 0)) if u[1] > 0 else np.array((-u[1], u[0], 0))
    length = np.linalg.norm(b - a)
    lo, hi = front.rim
    for s in LR:
        q = [a + u * length * k + (0, 0, GZ + s * w) for k, w in ((lo, .30), (lo, .50), (hi, .52), (hi, .36))]
        add(P8([*(v - n * .01 for v in q), *(v + n * .035 for v in q)], "rim"), "Rim of the housing")
    q = [a + u * length * k + (0, 0, GZ + w) for k, w in ((lo - .07, -.42), (lo - .07, .42), (lo + .05, .50), (lo + .05, -.50))]
    add(P8([*(v - n * .01 for v in q), *(v + n * .035 for v in q)], "rim"))

    # ------------------------------------------------------------------ gun: the whole mantlet turns and pitches with it
    t.section("barrelModel")
    at = lambda dx, dy=0.: (PX + dx, PY + dy, GZ)
    # Saukopf: a pig's head, widest and highest at the back and drawn in to the barrel
    saukopf = [(.36, .33, .34, -.10), (.47, .345, .37, -.12), (.62, .27, .225, -.17), (.80, .165, .145, -.125), (.97, .09, .085, -.082)]
    for (x0, w0, u0, d0), (x1, w1, u1, d1) in zip(saukopf, saukopf[1:]):
        for (k0, f0), (k1, f1) in (((0., .62), (.28, 1.)), ((.28, 1.), (.68, .94)), ((.68, .94), (1., .50))):  # chin, cheeks, rounded top
            y = lambda a, d, k: PY + d + (a - d) * k
            q = [(PX + x0, y(u0, d0, k0), w0 * f0), (PX + x1, y(u1, d1, k0), w1 * f0), (PX + x1, y(u1, d1, k1), w1 * f1), (PX + x0, y(u0, d0, k1), w0 * f1)]
            add(P8([(a, b, GZ - c) for a, b, c in q] + [(a, b, GZ + c) for a, b, c in q], "mantlet"), "Saukopf mantlet")
    t.section("animBarrelModel")
    if long:
        m = 5.567 if kind == "l70_v" else 5.465
        cyl(at(.95), (m - 1.73, PY, GZ), .086, .083, 8, "barrel", "7.5 cm Pak 42 L/70")
        cyl((m - 1.73, PY, GZ), (m, PY, GZ), .083, .073, 8, "barrel")
    else:
        m = 4.02
        cyl(at(.95), (3.15, PY, GZ), .076, .071, 8, "barrel", "7.5 cm Pak 39 L/48")
        cyl((3.15, PY, GZ), (m, PY, GZ), .071, .066, 8, "barrel")
        if kind == "l48_60":  # the muzzle brake of the Panzer IV, given up in April 1944 for the dust it raised
            brake = [p for p in load("panzer_iv_gun", "panzer_iv_ausf_h").sec["animBarrelModel"] if p.mat in ("brake", "hole")]
            move = np.array((4.303 - 4.098, PY - TY, GZ - TZ0)) * U
            for p in brake:
                p.P = p.P + move
                if hasattr(p, "cen"):
                    p.cen = p.cen + move
            add(brake, "Muzzle brake", only=(ZERO, EARLY))

    # ------------------------------------------------------------------ hull machine gun: an MG 42 fired through a port with an armoured cover
    mg = machine_gun(t, kind, front)
    skirts(t, kind)

    def links():
        return t.links(TR, PITCH, TZ)

    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), links=links, mg=mg, trunnion=(PX, PY), pivot=(PX, GZ), muzzle=m, roof=RY, front=front, states=states)


def casemate_v(t, kind):
    """Superstructure of Vomag, sloped on all sides; the 0-series has its front corners bent round out of one plate."""
    add, P8, side = t.add, t.corners, t.side
    RY = 1.83
    X0, X1, B, E, W, V = -.75, -.63, 1.925, 1.26, 1.40, 1.07  # rear below and above, front below and above, half width below and above
    sharp = (EARLY, SPRING) if kind == "l48_60" else None
    q = [(X0, FY, W), (B, FY, W), (E, RY, V), (X1, RY, V)]
    add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Casemate", only=sharp)
    side([(1.40, 1.135), (2.03, 1.135), (B, FY + .004), (1.40, FY + .004)], -HW, HW, note="Casemate")
    if sharp:
        bend = (.42, .34)  # radius of the corners below and above
        cb, ce = B - bend[0], E - bend[1]
        q = [(X0, FY, W), (cb, FY, W), (ce, RY, V), (X1, RY, V)]
        add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Casemate", only=ZERO)
        q = [(cb, FY, W - bend[0]), (B, FY, W - bend[0]), (E, RY, V - bend[1]), (ce, RY, V - bend[1])]
        add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Casemate", only=ZERO)
        for s in LR:
            arc = [[(x + r * np.cos(a), y, s * (z + r * np.sin(a))) for a in np.radians((0, 22.5, 45, 67.5, 90))]
                   for x, y, z, r in ((cb, FY, W - bend[0], bend[0]), (ce, RY, V - bend[1], bend[1]))]
            inner = [(cb, FY, s * (W - bend[0])), (ce, RY, s * (V - bend[1]))]
            for i in (0, 2):
                add(P8([c[j] if j is not None else p for c, p in zip(arc, inner) for j in (None, i, i + 1, i + 2)], "paint"), "Rounded corners", only=ZERO)
            # pistol port in the side plate
            t.cyl((.95, 1.50, s * 1.235), (.95, 1.515, s * 1.285), .07, .06, 8, "cast", "Pistol ports", only=ZERO, flat=1)
    # thin sheets that carry the slope of the sides on over the air intakes
    for s in LR:
        q = [(-2.13, 1.32, 1.345), (-.745, 1.32, 1.345), (-.66, 1.80, 1.085), (-2.07, 1.63, 1.165)]
        i = [(x, y, z - .035) for x, y, z in q]
        add(P8([(x, y, s * z) for x, y, z in q + i], "sheet"), "Sheets over the air intakes")
    a, b = np.array((2.03, 1.135, 0)), np.array((E, RY, 0))
    return SimpleNamespace(pivot=(1.60, 1.383), roof=RY, edge=E, plate=(a, b), rim=(.06, .93), rear=X1, half=V, port=(.88, 1.46))


def casemate_a(t):
    """Superstructure of Alkett: a low upright driver's plate and a tall sloped casemate on the hull of the Ausf. J."""
    add, P8, side, box = t.add, t.corners, t.side, t.box
    RY = 2.225
    X, M, E, W, V, K = -.775, 1.955, 1.15, 1.42, 1.10, 1.56
    w = lambda y: W - (y - FY) * (W - V) / (RY - FY)
    for (x0, y0), (x1, y1) in (((2.0, FY), (M, K)), ((M, K), (E, RY))):
        q = [(X, y0, w(y0)), (x0, y0, w(y0)), (x1, y1, w(y1)), (X, y1, w(y1))]
        add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Casemate")
    side([(1.95, 1.34), (2.09, 1.34), (2.065, 1.49), (1.93, 1.49)], -.63, -.16, note="Driver's visor")
    box(1.95, 2.07, 1.30, 1.34, -.60, -.19)
    return SimpleNamespace(pivot=(1.49, 1.78), roof=RY, edge=E, plate=(np.array((M, K, 0)), np.array((E, RY, 0))), rim=(.02, .90), rear=X, half=V, port=(.88, 1.80))


def vomag_bow(t, kind, sbox):
    """Sharp bow of two sloped plates, with the hatches of the brakes in its deck."""
    side, box, rod, cyl = t.side, t.box, t.rod, t.cyl
    t.section("bodyModel")
    side([(1.90, .395), (2.69, .39), (3.135, .70), (1.90, .70)], -HW, HW, note="Nose")
    side([(1.90, .70), (3.135, .70), (2.74, 1.09), (1.90, 1.146)], -HW, HW, note="Nose")
    top = lambda x: 1.09 + (2.74 - x) * .0667
    for s in LR:
        z = s * .67
        side([(2.24, top(2.24) - .02), (2.45, top(2.45) - .02), (2.43, top(2.43) + .035), (2.24, top(2.24) + .075)], z - .085, z + .085, "cast", "Brake cowls")
        side([(2.50, top(2.50) - .02), (2.62, top(2.62) - .02), (2.62, top(2.62) + .022), (2.50, top(2.50) + .022)], z - .12, z + .12)
        # side plates drawn out to a towing eye
        z0, z1 = span(s, .88, .925)
        side([(2.80, .50), (3.14, .56), (3.20, .74), (2.98, .86)], z0, z1, note="Side plates with towing holes")
        cyl((3.115, .68, s * .875), (3.115, .68, s * .93), .042, .042, 6, "hole")
        cyl((2.33, .775, s * .92), (2.33, .775, s * .96), .25, .24, 8, "cast", "Final drives")
    # driver's visor: two slots under a hood in the front plate
    side([(1.72, 1.245), (1.965, 1.245), (1.90, 1.33), (1.72, 1.33)], -.87, -.45, "visor", "Driver's visor")
    side([(1.70, 1.33), (1.935, 1.33), (1.87, 1.375), (1.68, 1.375)], -.89, -.43)
    # headlight on the left track guard
    rod((2.30, FY, -1.06), (2.30, 1.36, -1.06), .045, "paint", "Headlight")
    cyl((2.22, 1.41, -1.06), (2.29, 1.41, -1.06), .05, .085, 8, "lamp")
    cyl((2.29, 1.41, -1.06), (2.37, 1.41, -1.06), .085, .085, 8, "lamp", lens=1)
    # extinguisher across the right track guard
    cyl((2.20, 1.31, 1.03), (2.20, 1.31, 1.33), .055, .055, 6, "tool", "Fire extinguisher", flat=1)
    for z in (1.08, 1.27):
        box(2.15, 2.25, FY, 1.31, z - .015, z + .015, "steel")
    if kind == "l70_v":  # support of the long barrel for the march, folded down on the bow
        for s in LR:
            rod((2.72, 1.125, GZ + s * .27), (3.02, .84, GZ + s * .07), .045, "paint", "Travel lock", up=(.7, .7, 0), h=.03)
        rod((2.715, 1.125, GZ - .31), (2.715, 1.125, GZ + .31), .055, "paint")
        rod((3.03, .835, GZ - .10), (3.03, .835, GZ + .10), .05, "steel", up=(.7, .7, 0), h=.035)


def roof_fittings(t, kind, front, late):
    """Hatches, periscopes and the slot in which the gun sight follows the gun."""
    box, rod, cyl, add, P8, plan = t.box, t.rod, t.cyl, t.add, t.corners, t.plan
    alkett, RY = kind == "l70_a", front.roof
    PX = front.pivot[0]
    o = -.11 if alkett else 0.  # the roof of Alkett carries the same fittings a little further back
    t.section("bodyModel")
    # slot of the sight: two rails about the axis of the gun and the dark gap between them
    ring = lambda r, a: (PX - r * np.cos(np.radians(a)), GZ + r * np.sin(np.radians(a)))
    steps = np.linspace(-58, 36, 6)
    for a, b in zip(steps, steps[1:]):
        for r0, r1, y, mat in ((1.00, 1.17, .006, "hole"), (.965, 1.00, .028, "rail"), (1.17, 1.205, .028, "rail")):
            p0, p1, p2, p3 = ring(r0, a), ring(r0, b), ring(r1, b), ring(r1, a)
            plan([p0, p1, p2, p3], RY - .02, RY + y, mat, "Slot of the gun sight")
    for x, z, w in ((.40, .78, .10), (-.25, -.46, .10), (-.13 if not alkett else -.02, -.88, .10)):
        x += o
        box(x - .045, x + .045, RY - .01, RY + .085, z - w, z + w, "periscope", "Periscopes")
    if alkett:
        cyl((-.37, RY - .01, .02), (-.37, RY + .03, .02), .14, .135, 8, "paint", "Ventilator", flat=1)
        for x, s in ((.98, -1), (.98, 1), (-.64, -1), (-.64, 1)):
            rod((x - .05, RY, s * .98), (x + .05, RY + .05, s * .98), .035, "steel", "Lifting hooks", h=.08)
    else:
        cyl((.49, RY - .01, -.64), (.49, RY + .03, -.64), .125, .12, 8, "paint", "Cover of the ventilator", flat=1)
        cyl((-.30, RY - .01, .06), (-.30, RY + .03, .06), .12, .115, 8, "paint", "Close defence weapon", flat=1)
        if late:
            for s in LR:  # eyes along the edges of the roof, for a canvas and for lifting tackle
                for x in (-.48, .08, .64, 1.14):
                    rod((x - .035, RY - .005, s * (front.half - .03)), (x + .035, RY - .005, s * (front.half - .03)), .025, "steel", "Eyes on the edge of the roof", h=.05, only=late)
    # hatches: the commander's round one with the flap of his scissor telescope, the loader's with two leaves
    hatch = [(-.19 + o, -.47, .25, 0), (-.06 + o, .64, .25, 1)]
    for x, z, r, two in hatch:
        cyl((x, RY - .01, z), (x, RY + .008, z), r + .03, r + .03, 12, "ringseam", "Rims of the hatches")
    t.section("bodyDoorCloseModel")
    for x, z, r, two in hatch:
        cyl((x, RY + .004, z), (x, RY + .030, z), r, r * .96, 12, "roundhatch", "Hatch covers, closed", flat=1, two=two)
        rod((x + .10, RY + .05, z - .08), (x + .10, RY + .05, z + .08), .022, "steel")
    t.section("bodyDoorOpenModel")
    for x, z, r, two in hatch:
        cyl((x, RY + .006, z), (x, RY + .012, z), r, r, 12, "hole", "Open hatches")
        if two:  # leaves folded to front and rear
            for d in (-1, 1):
                plan([(x + d * r - .012, z - r * .8), (x + d * r + .012, z - r * .8), (x + d * r + .012, z + r * .8), (x + d * r - .012, z + r * .8)], RY + .02, RY + .24, "leafhatch", "Hatch covers, open")
        else:
            cyl((x - r - .02, RY + .03 + r, z), (x - r - .045, RY + .03 + r, z), r, r * .96, 12, "roundhatch", "Hatch covers, open", flat=1, up=(0, 1, 0), two=0)
    t.section("bodyModel")
    plan([(.10 + o, -.66), (.36 + o, -.66), (.36 + o, -.32), (.10 + o, -.32)], RY - .01, RY + .018, "hatch", "Flap of the scissor telescope")
    rod((.30 + o, RY + .04, -.56), (.30 + o, RY + .04, -.42), .022, "steel", "Handles")
    # aerial at the left rear corner of the casemate
    cyl((front.rear - .07, RY - .16, -.90), (front.rear - .07, RY + .02, -.90), .035, .03, 6, "steel", "Aerial")
    rod((front.rear - .07, RY + .02, -.90), (front.rear - .07, RY + 1.95, -.90), .02, "rod")
    # gun sight: turns with the gun and closes the slot with its sliding cover
    t.section("turretModel")
    a, b = -36, 2
    for u, v in ((a, (a + b) / 2), ((a + b) / 2, b)):
        plan([ring(1.0, u), ring(1.0, v), ring(1.17, v), ring(1.17, u)], RY - .02, RY + .016, "slide", "Sliding cover of the gun sight")
    x, z = ring(1.085, -29)
    box(x - .045, x + .045, RY, RY + .11, z - .045, z + .045, "sight", "Gun sight Sfl.Z.F. 1a")
    rod((x - .05, RY + .15, z), (x + .07, RY + .15, z), .085, "sight", h=.085)


def deck_fittings(t, kind, late, dampers, spare):
    """Tools, spare wheels and spare links on engine deck and rear plate."""
    box, rod, cyl, side = t.box, t.rod, t.cyl, t.side
    alkett = kind == "l70_a"
    t.section("bodyModel")
    YD = 1.60  # deck
    states = STATES[kind]
    first = (ZERO, EARLY) if kind == "l48_60" else ()
    rest = tuple(v for v in states if v not in first)
    rod((-1.75, YD + .045, .42), (-1.0, YD + .06, .36), .035, "wood", "Shovel")
    box(-1.95, -1.74, YD + .012, YD + .035, .34, .52, "steel")
    rod((-1.50, YD + .05, .94), (-1.02, YD + .05, .90), .035, "wood", "Axe")
    box(-1.60, -1.50, YD + .02, YD + .05, .87, 1.03, "steel")
    rod((-1.86, YD + .045, .20), (-1.42, YD + .05, .17), .05, "steel", "Bolt cutter", h=.03)
    rod((-1.86, YD + .045, .12), (-1.42, YD + .05, .15), .05, "steel", h=.03)
    rod((-1.44, YD + .06, .68), (-1.0, YD + .06, .68), .035, "steel", "Starter crank")
    rod((-1.0, YD + .06, .69), (-1.0, YD + .06, .54), .035, "steel")
    rod((-1.80, YD + .04, 1.03), (-1.30, YD + .045, 1.04), .05, "steel", "Wrench of the tracks", h=.03)
    for z in (.74, .93):
        box(-2.03, -1.90, YD - .02, YD + .05, z - .05, z + .05, "steel", "C-hooks")
    # jack along the left edge
    if not alkett:
        box(-1.92, -1.80, YD - .02, YD + .17, -1.10, -.94, "steel", "Jack")
        rod((-1.80, YD + .09, -1.02), (-1.42, YD + .10, -1.02), .12, "tool")
        rod((-1.42, YD + .10, -1.02), (-1.28, YD + .10, -1.02), .15, "steel")
        # rods for cleaning the barrel, across the front of the deck
        for y in (YD + .06, YD + .105):
            rod((-.80, y, -.62), (-.80, y, .80), .035, "wood", "Cleaning rods")
        rod((-.80, YD + .08, .80), (-.80, YD + .08, .98), .08, "steel")
        for z in (-.45, .62):
            box(-.84, -.755, YD, YD + .14, z - .02, z + .02, "steel")
    else:
        for y, z in ((1.64, 1.315), (1.69, 1.299)):
            rod((-.30, y, z), (.86, y, z), .035, "wood", "Cleaning rods")
        rod((-.52, 1.665, 1.307), (-.30, 1.665, 1.307), .08, "steel")
        for x in (-.20, .70):
            box(x - .02, x + .02, 1.61, 1.72, 1.24, 1.325, "steel")
        cyl((-.93, YD + .08, .18), (-.93, YD + .08, .50), .055, .055, 6, "tool", "Fire extinguisher", flat=1)
        box(-1.90, -1.78, YD - .02, YD + .17, -1.10, -.94, "steel", "Jack")
        rod((-1.78, YD + .09, -1.02), (-1.40, YD + .10, -1.02), .12, "tool")
        rod((-1.40, YD + .10, -1.02), (-1.26, YD + .10, -1.02), .15, "steel")

    def spare_wheel(a, b, up, **extra):
        """One double road wheel from its inner to its outer face."""
        a, b = np.array(a, float), np.array(b, float)
        steel = extra.pop("steel", False)
        d = b - a
        cyl(a, a + d * .42, .235, .235, 8, "steeldrum" if steel else "drum", "Spare road wheels", up=up, flat=1, **extra)
        cyl(a + d * .58, b, .235, .235, 12, "steeltyre" if steel else "tyre", "Spare road wheels", up=up, flat=1, **extra)
        cyl(a + d * .42, a + d * .58, .10, .10, 6, "dark", "Spare road wheels", up=up, **extra)

    if first:  # upright on the rear plate, links in front of the bow
        for z in (-.60, .58):
            spare_wheel((-2.20, 1.52, z), (-2.42, 1.50, z), (0, 1, 0), only=first)
            rod((-2.15, 1.35, z), (-2.25, 1.30, z), .10, "cast", "Brackets of the spare wheels", h=.05, only=first)
        n = np.array((.39, .395, 0))
        spare((2.94, .895, 0), (0, 0, 1), n, 12, wide=.38, step=.135)
        for p in t.sections["bodyModel"]:
            if p.mat in ("spare", "sparehorn"):
                p.only = first
    if rest:
        if alkett:  # upright behind the casemate
            for z in (-.72,):
                spare_wheel((-.80, 1.86, z), (-1.02, 1.86, z), (0, 1, 0), steel=True)
            spare_wheel((-.80, 1.86, -.18), (-1.02, 1.86, -.18), (0, 1, 0))
        else:
            for x, steel in ((-1.70, False), (-1.14, "l70" in kind)):
                only = rest if first or not steel else LATE
                spare_wheel((x, YD + .03, -.68), (x, YD + .22, -.68), (1, 0, 0), only=only, steel=steel)
                if steel:
                    spare_wheel((x, YD + .03, -.68), (x, YD + .22, -.68), (1, 0, 0), only=EARLY)
        # row of links across the rear plate
        if not alkett:
            n0 = len(t.sections["bodyModel"])
            spare((-2.13, 1.44, .05), (0, 0, 1), (-1, .15, 0), 12, wide=.34, step=.135)
            for p in t.sections["bodyModel"][n0:]:
                p.only = rest if first else None
    if alkett:
        rod((-2.26, 1.33, -.62), (-2.24, 1.56, .10), .05, "cable", "Towing cable")
        rod((-2.24, 1.56, .10), (-2.26, 1.33, .95), .05, "cable")
        rod((-2.24, 1.56, -.60), (-2.26, 1.34, .16), .05, "cable")
        rod((-2.26, 1.34, .16), (-2.24, 1.56, .95), .05, "cable")
        for z in (-.90, .90):  # front corners of the casemate
            spare((1.98, 1.40, z), (-.045, .33, 0), (.99, .13, 0), 2, wide=.33, step=.125)
        spare((2.44, 1.10, 0), (0, 0, 1), (.262, .965, 0), 7, wide=.36, step=.13)
        spare((2.835, .74, 0), (0, 0, 1), (.96, -.279, 0), 9, wide=.34, step=.133)
        for x in (.96, .42, -.12):
            n0 = len(t.sections["bodyModel"])
            y = 1.70
            z = -(1.42 - (y - FY) * .3232) - .01
            rod((x - .25, y, z), (x + .25, y, z), .34, "spare", "Spare links on the left side", up=(0, .30, -.95), h=.05)
            for d in (-.09, .09):
                rod((x - .22, y + d, z - .04 + d * .32), (x + .22, y + d, z - .04 + d * .32), .05, "sparehorn", up=(0, .30, -.95), h=.05)
        # bracket that holds the long barrel on the march
        for s in LR:
            rod((2.58, 1.06, GZ + s * .20), (2.92, 1.01, GZ + s * .10), .05, "paint", "Travel lock", h=.035)
        rod((2.58, 1.07, GZ - .25), (2.58, 1.07, GZ + .25), .055, "paint")
        rod((2.93, 1.01, GZ - .13), (2.93, 1.01, GZ + .13), .055, "steel", h=.04)


def machine_gun(t, kind, front):
    """Returns the pivot of the MG 42 behind its port, which only its barrel leaves."""
    add, cyl, rod = t.add, t.cyl, t.rod
    a, b = front.plate
    u = (b - a) / np.linalg.norm(b - a)
    n = np.array((u[1], -u[0], 0))
    on = lambda y: a + u * ((y - a[1]) / u[1])  # point of the front plate at height y
    z, y = front.port
    large = kind != "l48_60"  # the cover grew with the thicker front
    r, k = (.165, .16) if large else (.15, .14)
    t.section("bodyModel")

    def cover(z, only=None):
        p = on(y) + (0, 0, z)
        cyl(p - n * .02, p + n * .035, r + .02, r + .02, 10, "cast", "Ports of the machine gun", only=only)
        cyl(p + n * .035, p + n * (.035 + k * .55), r, r * .62, 10, "cone", "Armoured cover of the port", only=only)
        cyl(p + n * (.035 + k * .55), p + n * (.035 + k), r * .62, r * .30, 8, "cone", only=only)

    cover(z)
    if kind == "l48_60":
        cover(-z + .08, (ZERO, EARLY))
        p = on(y) + (0, 0, -z + .08)
        cyl(p - n * .02, p + n * .014, .135, .13, 10, "plug", "Port welded shut", only=SPRING, flat=1)
    p = on(y) + (0, 0, z - .22)
    cyl(p - n * .02, p + n * .012, .035, .035, 6, "hole", "Sight of the machine gun")
    t.section("gunModel")
    m = on(y) + (0, 0, z)
    m = m + (.0, .012, 0)
    tip = float(m[0]) + .20
    rod((tip - .06, m[1], z), (tip + .13, m[1], z), .05, "gun", "MG 42")
    return np.array((m[0], m[1], z))


def skirts(t, kind):
    """Plates on a rail for the vehicles of Vomag, wire mesh on a tube for that of Alkett."""
    add, P8, rod = t.add, t.corners, t.rod
    if kind == "l70_a":
        t.attachment(MESH, {"leftMesh": "leftSkirtModel", "rightMesh": "rightSkirtModel"})
        X = (-2.10, -.96, .18, 1.32, 2.46)
        for s in LR:
            t.section("leftMesh" if s < 0 else "rightMesh")
            for i, (x0, x1) in enumerate(zip(X, X[1:])):
                t0, t1 = (1.62, 1.74) if i == 0 else (1.74, 1.60) if i == 3 else (1.74, 1.74)
                b0, b1 = (.72, .58) if i == 0 else (.58, .78) if i == 3 else (.58, .58)
                q = [(x0 + .012, b0), (x1 - .012, b1), (x1 - .012, t1), (x0 + .012, t0)]
                add(P8([(x, y, s * z) for z in (1.645, 1.657) for x, y in q], "mesh"), "Wire mesh skirts", plate=i)
                if i:
                    rod((x0, 1.72, s * 1.62), (x0, .60, s * 1.62), .03, "paint", up=(0, 0, 1), h=.02)
                    rod((x0, 1.58, s * 1.29), (x0, 1.72, s * 1.63), .035, "paint", h=.02)
                    rod((x0, 1.25, s * 1.42), (x0, 1.13, s * 1.62), .035, "paint", h=.02)
            for (xa, ya), (xb, yb) in zip(((-2.10, 1.63), (-.96, 1.75), (1.32, 1.75)), ((-.96, 1.75), (1.32, 1.75), (2.46, 1.61))):
                rod((xa, ya, s * 1.63), (xb, yb, s * 1.63), .04, "paint", "Tube that carries the mesh", h=.04)
        return
    t.attachment(PLATES, {"leftPlates": "leftSkirtModel", "rightPlates": "rightSkirtModel"})
    # x, top and bottom of the borders between the plates
    X = ((-2.10, 1.43, .68), (-.94, 1.455, .62), (.24, 1.30, .62), (1.42, 1.30, .62), (2.42, 1.30, .76), (2.68, 1.24, 1.0))
    for s in LR:
        t.section("leftPlates" if s < 0 else "rightPlates")
        for i, ((x0, t0, b0), (x1, t1, b1)) in enumerate(zip(X, X[1:])):
            z = 1.620 + .016 * (i % 2)
            lap, bent = (0, .075) if i == 4 else (.02, 0)
            t0, t1 = (1.30, 1.30) if i in (1, 2) else (t0, t1)
            q = [(x0, b0, z), (x1 + lap, b1, z - bent), (x1 + lap, t1, z - bent), (x0, t0, z)]
            add(P8([(x, y, s * (w + o)) for o in (0, .012) for x, y, w in q], "skirt"), "Skirts of the hull", plate=i)
        rod((-2.06, FY - .015, s * 1.60), (2.40, FY - .015, s * 1.60), .025, "paint", "Rail", h=.045)
        for x in (-1.80, -1.10, -.55, .55, 1.10, 1.95):
            rod((x, FY - .015, s * 1.42), (x, FY - .015, s * 1.625), .05, "paint", "Holders of the skirts", h=.025)


if __name__ == "__main__":
    for kind in KINDS:
        v = build(kind)
        print("==", kind)
        v.tank.report(ignore=("rod",))
        for state in v.states:
            print("  ", state, len(v.tank.scene(variant=state, attached=v.tank.attachments)))
