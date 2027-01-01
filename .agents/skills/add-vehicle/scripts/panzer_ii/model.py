"""Pz.Kpfw. II in metres: x forward from the turret axis, y above the ground, z to the right. One base, the Ausf. C, and what its development changed.

build(kind) makes a version: the hull by family (five large wheels, the La.S.138 of the cavalry tanks, the new type with overlapping wheels), the turret and
the fittings with the differences of the version. Shapes were measured on reference meshes and checked against published dimensions and photographs.
Run this file to print the box count and size of every version.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, Part

LR = (-1, 1)
U, G = 15.44, -10.  # 16 units are a real metre; the reference mesh, whose metres are used here, is 3.5 % larger than the published dimensions
parts = []  # the painter of the Panzer IV expects it; the parts of each version come from build
TZ0 = -.155  # the turret stands left of the middle of the hull
TX, TY = .84, 1.755  # trunnions of the old turret
CX, CZ = .15, -.14  # hatch or cupola of the old turret
FY, RY, HW = 1.15, 1.48, .75  # track guards, roof, half width of the lower hull
OLD = "abcf"  # five large wheels on leaf springs


def shell(units=U):
    """An empty model with short names for its methods."""
    t = Model(units=units, ground=G)

    def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return t.box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def hexa(near, far, material="paint", note=None, **extra):
        """A box from four corners on one end and four on the other."""
        return t.add(t.corners(list(near) + list(far), material), note, **extra)

    return SimpleNamespace(t=t, sec=t.section, add=t.add, P8=t.corners, box=t.box, side=t.side, plan=t.plan, rod=t.rod, cyl=t.cyl, sbox=sbox, hexa=hexa)


def slab(k, c, n, up, w, h, d, material, note=None, **extra):
    """A flat plate with the middle c on a wall with the normal n: w wide, h high, d thick."""
    c, n, up = np.array(c, float), np.array(n, float), np.array(up, float)
    n /= np.linalg.norm(n)
    up -= n * (up @ n)
    up /= np.linalg.norm(up)
    a = np.cross(up, n)
    q = [c + a * i * w / 2 + up * j * h / 2 for i, j in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    return k.hexa([p - n * .01 for p in q], [p + n * d for p in q], material, note, **extra)


def visor(k, c, n, w=.32, h=.17, slit=True, note="Visors"):
    """A hinged visor: the flap and, with a slit, the ridge over it."""
    slab(k, c, n, (0, 1, 0), w, h, .022, "visor", note)
    if slit:
        m = np.array(n, float) / np.linalg.norm(n)
        slab(k, np.array(c) + m * .02, n, (0, 1, 0), w * .62, .045, .022, "slit")


def spare(k, c, along, out, n, wide=.28, step=.095):
    """A row of n spare links with the middle c: along is the direction of the row, out points away from the armour."""
    c, along, out = (np.array(v, float) / (1 if i == 0 else np.linalg.norm(v)) for i, v in enumerate((c, along, out)))
    k.rod(c - along * n * step / 2 + out * .025, c + along * n * step / 2 + out * .025, wide, "spare", "Spare links", up=out, h=.035)
    across = np.cross(along, out)
    for s in LR:  # the horns of all links as one ridge each, cut up by the paint
        q = c + across * s * .095 + out * .065
        k.rod(q - along * n * step / 2, q + along * n * step / 2, .022, "sparehorn", up=out, h=.05)


# ------------------------------------------------------------------ hull with five large wheels
def glacis(kind, x):
    return 1.155 - (x - 1.5) * (.247 if kind == "f" else .27)


def old_hull(k, kind):
    box, side, rod, cyl, sbox, hexa = k.box, k.side, k.rod, k.cyl, k.sbox, k.hexa
    flat = kind == "f"
    k.sec("bodyModel")
    side([(-2.13, .56), (-1.80, .375), (-1.80, FY), (-2.20, FY)], -HW, HW, "hull", "Hull tub")
    box(-1.80, 1.50, .375, FY, -HW, HW, "hull", "Hull tub")
    if flat:  # two flat plates of 35 and 30 mm
        side([(1.50, .375), (2.05, .49), (2.31, .955), (1.50, 1.155)], -HW, HW, "nose", "Bow")
    else:
        side([(1.50, .375), (1.95, .44), (1.95, glacis(kind, 1.95)), (1.50, 1.155)], -HW, HW, "nose", "Bow")
        if kind == "a":  # one plate bent round, 14.5 mm
            side([(1.95, .44), (2.15, .50), (2.21, .935), (1.95, glacis(kind, 1.95))], -HW, HW, "round", "Bow")
            side([(2.15, .50), (2.28, .63), (2.295, .80), (2.21, .935)], -HW, HW, "round")
        else:  # the same with 20 mm plates on it
            side([(1.95, .44), (2.10, .50), (2.37, .92), (1.95, glacis(kind, 1.95))], -HW, HW, "applique", "Bow with added armour")
    # superstructure: its left side stands over the track guard, the right corner of the older tanks is cut off
    box(-.69, .48, FY, RY, -1.03, HW, "super", "Upper hull", join=1)
    if flat:
        hexa([(.48, FY, -1.03), (1.50, FY, -.75), (1.43, RY, -.75), (.48, RY, -1.03)], [(.48, FY, HW), (1.50, FY, HW), (1.43, RY, HW), (.48, RY, HW)], "super", join=1)
        for z, w in ((-.27, .58), (.34, .50)):  # the driver's visor and the dummy beside it
            hexa([(1.47, 1.25, z - w / 2), (1.56, 1.235, z - w / 2), (1.56, 1.325, z - w / 2), (1.45, 1.325, z - w / 2)],
                 [(1.47, 1.25, z + w / 2), (1.56, 1.235, z + w / 2), (1.56, 1.325, z + w / 2), (1.45, 1.325, z + w / 2)], "visor", "Visor of the driver and its dummy")
            hexa([(1.45, 1.325, z - w / 2), (1.55, 1.325, z - w / 2), (1.50, 1.41, z - w / 2), (1.44, 1.41, z - w / 2)],
                 [(1.45, 1.325, z + w / 2), (1.55, 1.325, z + w / 2), (1.50, 1.41, z + w / 2), (1.44, 1.41, z + w / 2)], "slit")
    else:
        hexa([(.48, FY, -1.03), (.97, FY, -.90), (.97, RY, -.90), (.48, RY, -1.03)], [(.48, FY, HW), (.97, FY, HW), (.97, RY, HW), (.48, RY, HW)], "super", join=1)
        hexa([(.97, FY, -.90), (1.50, FY, -.77), (1.465, RY, -.77), (.97, RY, -.90)], [(.97, FY, HW), (1.50, FY, .25), (1.465, RY, .24), (.97, RY, HW)], "super", join=1)
        slab(k, (1.478, 1.285, -.25), (1, .1, 0), (0, 1, 0), .48, .10, .045, "visor", "Visor of the driver")
        slab(k, (1.52, 1.275, -.25), (1, .1, 0), (0, 1, 0), .40, .035, .03, "slit")
        for z in (-.36, -.14):
            slab(k, (1.475, 1.375, z), (1, .1, 0), (0, 1, 0), .11, .06, .035, "bolthead")
        if kind != "a":  # 20 mm plates on the front
            slab(k, (1.486, 1.40, -.26), (1, .1, 0), (0, 1, 0), .96, .13, .02, "addplate", "Added armour of the superstructure")
            slab(k, (1.50, 1.195, -.26), (1, .1, 0), (0, 1, 0), .96, .07, .02, "addplate")
        visor(k, (1.245, 1.31, .50), (.71, 0, .71), .30, .18)
    n = np.array((.255, 0, -1.)) if not flat else np.array((.275, 0, -1.))
    visor(k, (1.17, 1.31, -1.03 + .69 * (.28 / 1.02 if flat else .255)), n, .32, .18)
    if flat:
        visor(k, (1.17, 1.31, HW), (0, 0, 1), .32, .18)
    visor(k, (-.69, 1.29, -.34), (-1, 0, 0), .32, .18)
    if kind != "a":  # deflectors around the ring of the turret
        bars = (((1.33, -.70), (1.36, -.10)), ((1.36, -.10), (1.16, .38)), ((-.60, -.55), (-.34, -.88)), ((.98, -.84), (1.33, -.70)))
        for (xa, za), (xb, zb) in bars:
            rod((xa, RY + .025, za), (xb, RY + .025, zb), .09, "deflector", "Deflectors", h=.06)
        if not flat:
            rod((-.60, RY + .025, .25), (-.34, RY + .025, .58), .09, "deflector", h=.06)
    # engine compartment: its deck rises to the superstructure on the right, the left half is low
    deck = lambda x: 1.22 + (x + 2.2) * .170
    side([(-2.20, FY), (-.69, FY), (-.69, 1.476), (-2.20, 1.22)], -.07, HW, "deck", "Engine deck")
    for x0, x1, mat in ((-1.745, -1.235, "hatch2"), (-1.225, -.725, "hatch2"), (-2.15, -1.83, "grille")):
        side([(x0, deck(x0) - .02), (x1, deck(x1) - .02), (x1, deck(x1) + .022), (x0, deck(x0) + .022)], .0 if mat != "grille" else .24, .63 if mat != "grille" else .71, mat, "Hatches of the engine deck")
    for x in (-1.72, -.76):
        rod((x, deck(x) + .03, .10), (x, deck(x) + .03, .53), .05, "steel", "Hinges", h=.03)
    box(-1.25, -.80, FY - .02, FY + .022, -.68, -.14, "slots", "Hatch over the cooler")
    box(-2.05, -1.60, FY - .02, FY + .016, -.60, -.20, "hatch3", "Hatch of the left deck")
    # glacis: hatch over the brakes and the steering
    y = lambda x: glacis(kind, x)
    side([(1.55, y(1.55) - .02), (1.95, y(1.95) - .02), (1.95, y(1.95) + .018), (1.55, y(1.55) + .018)], -.54, .05, "hatch3", "Hatch over the steering")
    # track guards: straight run, rounded front, flaps at both ends
    for s in LR:
        z0, z1 = sorted((s * (HW - .005), s * 1.165))
        box(-2.05, 1.80, FY - .012, FY + .012, z0, z1, "guard", "Track guards")
        sbox(s, -2.05, 1.80, FY - .05, FY - .012, 1.155, 1.165, "guard")
        for (xa, ya), (xb, yb) in (((1.80, FY), (2.05, 1.095)), ((2.05, 1.095), (2.26, .96)), ((2.26, .96), (2.40, .79))):
            side([(xa, ya - .012), (xb, yb - .012), (xb, yb + .012), (xa, ya + .012)], z0, z1, "guard")
        for (xa, ya), (xb, yb) in (((-2.34, 1.05), (-2.05, FY)), ((-2.62, .78), (-2.34, 1.05))):
            side([(xa, ya - .012), (xb, yb - .012), (xb, yb + .012), (xa, ya + .012)], z0, z1, "guard")
        rod((-2.36, 1.055, s * .78), (-2.36, 1.055, s * 1.15), .035, "steel", "Hinges of the flaps")
    # towing hooks in front
    for s in LR:
        q = (2.31, .93) if flat else (2.32, .91) if kind != "a" else (2.22, .90)
        rod((q[0] - .08, q[1] + .03, s * .62), (q[0] + .06, q[1] + .02, s * .62), .05, "cast", "Towing hooks", h=.07)
        rod((q[0] + .07, q[1] + .06, s * .62), (q[0] + .07, q[1] - .07, s * .62), .05, "cast")
    # rear plate
    cyl((-2.285, .975, -.36), (-2.285, .975, .47), .10, .10, 8, "exhaust", "Silencer", flat=1)
    rod((-2.27, .985, -.34), (-2.20, 1.02, -.48), .07, "exhaust")
    rod((-2.285, .975, .47), (-2.30, 1.0, .60), .06, "exhaust")
    for z in (-.22, .33):
        box(-2.30, -2.15, .86, .90, z - .03, z + .03, "cast")
    rod((-2.14, .53, -.90), (-2.14, .53, .90), .045, "steel", "Rod of the track tensioners")
    for s in LR:
        cyl((-2.04, .56, s * .74), (-2.04, .56, s * .90), .10, .075, 6, "cast", "Track tensioners")
    box(-2.28, -2.12, .56, .68, -.07, .07, "cast", "Tow coupling")
    rod((-2.24, .70, 0), (-2.24, .47, 0), .045, "steel")
    box(-2.25, -2.16, .76, .84, -.57, -.39, "lamp2", "Rear lamp")


def old_suspension(k, kind):
    """Five wheels on leaf springs, four return rollers. Returns the path of the track."""
    AX, WY, WR = (1.243, .607, -.029, -.665, -1.301), .335, .285
    SP, ID = (1.96, .655), (-2.04, .57)
    R1, R2, RI = .385, .36, .30  # sprocket over its teeth, track on it, idler
    ROLL = ((1.14, .905), (.27, .89), (-.44, .875), (-1.175, .86))
    k.sec("bodyModel")
    for s in LR:
        for i, x in enumerate(AX):
            a, b = (x - .31, .80), (x + .31, .63)
            k.cyl((a[0], a[1], s * .74), (a[0], a[1], s * .93), .055, .055, 6, "cast", "Springs")
            k.hexa([(a[0], a[1] - .035, s * .76), (b[0], b[1] - .03, s * .76), (b[0], b[1] + .03, s * .76), (a[0], a[1] + .055, s * .76)],
                   [(a[0], a[1] - .035, s * .86), (b[0], b[1] - .03, s * .86), (b[0], b[1] + .03, s * .86), (a[0], a[1] + .055, s * .86)], "spring")
            k.rod((b[0] - .01, b[1] + .02, s * .84), (x, WY, s * .84), .10, "cast", "Arms of the wheels", h=.09)
        k.cyl((SP[0], SP[1], s * .74), (SP[0], SP[1], s * .92), .25, .20, 8, "cast", "Final drives")

    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            k.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for x in AX:
            w((x, WY), .905, 1.050, WR, WR, 12, "road", "Road wheels")
            w((x, WY), 1.050, 1.085, .105, .07, 6, "roadhub")
        for c in ROLL:
            w(c, .93, 1.03, .11, .11, 8, "return", "Return rollers")
            w(c, .76, .93, .035, .035, 4, "dark")
        w(SP, .945, 1.010, R1, R1, 12, "drive", "Sprocket")
        w(SP, 1.010, 1.075, .19, .12, 8, "drivehub")
        if kind == "f":  # closed cone
            w(ID, .90, 1.055, RI, RI, 12, "cone", "Idler")
            w(ID, 1.055, 1.125, .25, .05, 8, "cone")
        else:
            w(ID, .90, 1.055, RI, RI, 12, "spoked", "Idler")
            w(ID, 1.055, 1.11, .085, .06, 6, "roadhub")

    k.sec("rightTrackWheelModels")
    wheels(1)
    k.sec("leftTrackWheelModels")
    wheels(-1)
    return path(SP, R2, ID, RI, (AX[0] + .05, AX[-1] - .05), WY - WR, [(x, y + .11) for x, y in ROLL]), 1.44, .978


def link(k, half, wheel, f=1., pad=False):
    """One link for the left side: inwards is +z, the wheels are at -y. half: half the width of the track, wheel: of the wheels between the horns, in metres.
    f: its pitch in 1.44 units, pad: a broad block to drive on, as on the half-tracks, instead of a bar."""
    k.sec("fancyTrackModel")

    def part(x0, x1, y0, u0, u1, y1, z0, z1, v0, v1, mat, note=""):
        """Lower face x0 to x1 and z0 to z1 at y0, upper face u0 to u1 and v0 to v1 at y1, in units."""
        k.add(Part([(x * f, y, z) for x, y, z in ((x0, y0, z0), (x1, y0, z0), (u1, y1, z0 if v0 is None else v0), (u0, y1, z0 if v0 is None else v0),
                                                  (x0, y0, z1), (x1, y0, z1), (u1, y1, z1 if v1 is None else v1), (u0, y1, z1 if v1 is None else v1))], mat, 1), note)

    w, h = half * k.t.U, wheel * k.t.U
    part(-.68, .68, -.42, -.56, .56, .10, -w, w, None, None, "link", "Track link: plate, bar that grips the ground, guide horns")
    if pad:
        part(-.44, .44, .10, -.34, .34, .42, -w + .3, w - .3, None, None, "linkbar")
    else:
        part(-.34, .34, .10, -.24, .24, .42, -w + .15, w - .15, None, None, "linkbar")
    for s in LR:
        a, b = sorted((s * (h + .15), s * (h + .55)))
        part(-.36, .36, -1.35, -.45, .45, -.42, a + .1, b - .1, a, b, "horn")


TH = .026  # middle of the links above the face that the wheels run on


def path(sp, rs, idler, ri, ground, low, upper):
    """Path of the track from front to rear: around the sprocket, along the ground, around the idler and back over the given points."""
    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    gy = low - TH
    g0, g1 = (ground[0], gy), (ground[1], gy)
    up = [(x, y + TH) for x, y in upper]
    i = ri + TH
    pts = arc(sp, rs, tan(sp, rs, up[0], -1) % 360, (tan(sp, rs, g0, 1) + 180) % 360 - 180, 10) + [g0, g1]
    pts += arc(idler, i, tan(idler, i, g1, -1) % 360 - 360, tan(idler, i, up[-1], 1) % 360 - 360, 11)
    for a, b in zip(up[::-1], up[-2::-1]):
        sag = .012 * (b[0] - a[0]) ** 2
        pts += [a] + [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t - sag * 4 * t * (1 - t)) for t in (.25, .5, .75)]
    return pts + [up[0]]


# ------------------------------------------------------------------ hull of the cavalry tanks Ausf. D and E (La.S.138) with four large wheels on torsion bars
def la138_glacis(x):
    return 1.165 - (x - 1.40) * .225


def la138_hull(k, kind):
    box, side, rod, cyl, sbox, hexa = k.box, k.side, k.rod, k.cyl, k.sbox, k.hexa
    N, y = .80, la138_glacis
    k.sec("bodyModel")
    box(-1.72, 1.44, .34, FY, -HW, HW, "hull", "Hull tub")
    side([(-2.06, .62), (-1.72, .34), (-1.72, FY), (-2.06, FY)], -HW, HW, "hull")
    side([(1.44, .34), (2.05, .47), (2.11, y(2.11)), (1.44, y(1.44))], -N, N, "nose2", "Bow: one flat plate of 30 mm")
    box(2.06, 2.125, y(2.11) - .05, y(2.11) + .012, -N, N, "paint", "Edge of the bow", join=1)
    # superstructure over the full width, both corners in front drawn in
    box(-.72, .55, FY, RY, -.99, .99, "super", "Upper hull", join=1)
    hexa([(.55, FY, -.99), (1.40, FY, -.82), (1.36, RY, -.82), (.55, RY, -.99)], [(.55, FY, .99), (1.40, FY, .82), (1.36, RY, .82), (.55, RY, .99)], "super", join=1)
    for z in (-.38, .38):  # driver and radio operator sit side by side behind the same visors
        slab(k, (1.385, 1.265, z), (1, .12, 0), (0, 1, 0), .50, .10, .045, "visor", "Visors of driver and radio operator")
        slab(k, (1.375, 1.355, z), (1, .12, 0), (0, 1, 0), .52, .075, .085, "slit")
    for s in LR:
        visor(k, (1.08, 1.31, s * (.99 - .53 * .2)), (.2, 0, s), .32, .18)
    visor(k, (-.72, 1.40, -.34), (-1, 0, 0), .30, .10)
    # engine compartment with slanted sides
    roof = lambda x: 1.27 + (x + 2.06) * .125
    x0, x1 = -2.06, -.72
    box(x0, x1, FY, 1.24, -.86, .86, "deck2", "Engine deck", join=1)
    hexa([(x0, 1.24, -.86), (x1, 1.24, -.86), (x1, roof(x1), -.74), (x0, roof(x0), -.74)], [(x0, 1.24, .86), (x1, 1.24, .86), (x1, roof(x1), .74), (x0, roof(x0), .74)], "deck2", join=1)
    for z0, z1 in ((-.66, -.03), (.03, .66)):
        for x0, x1, mat in ((-1.27, -.78, "hatch2"), (-1.78, -1.31, "hatch2"), (-2.02, -1.83, "grille")):
            side([(x0, roof(x0) - .02), (x1, roof(x1) - .02), (x1, roof(x1) + .018), (x0, roof(x0) + .018)], z0, z1, mat, "Hatches of the engine deck")
    for x in (-1.24, -.83, -1.74, -1.36):
        rod((x, roof(x) + .025, -.07), (x, roof(x) + .025, .07), .05, "steel", "Hinges", h=.03)
    # glacis: two hatches over the steering, the cap of the gearbox between them
    for s in LR:
        z0, z1 = sorted((s * .12, s * .66))
        side([(1.52, y(1.52) - .02), (2.0, y(2.0) - .02), (2.0, y(2.0) + .018), (1.52, y(1.52) + .018)], z0, z1, "hatch3", "Hatches of the bow")
    c, n = np.array((1.78, y(1.78), 0.)), np.array((.22, .975, 0))
    cyl(c - n * .01, c + n * .04, .085, .07, 8, "cast", "Cover of the gearbox", up=(1, 0, 0))
    # track guards: smooth curve at both ends, a lip along the outer edge
    for s in LR:
        z0, z1 = sorted((s * .79, s * 1.175))
        box(-2.0, 1.72, FY - .012, FY + .012, z0, z1, "guard", "Track guards")
        sbox(s, -2.0, 1.72, FY - .075, FY - .012, 1.165, 1.175, "guard")
        for (xa, ya), (xb, yb) in (((1.72, FY), (1.98, 1.105)), ((1.98, 1.105), (2.21, .965)), ((2.21, .965), (2.37, .76))):
            side([(xa, ya - .012), (xb, yb - .012), (xb, yb + .012), (xa, ya + .012)], z0, z1, "guard")
        for (xa, ya), (xb, yb) in (((-2.30, 1.06), (-2.0, FY)), ((-2.50, .80), (-2.30, 1.06))):
            side([(xa, ya - .012), (xb, yb - .012), (xb, yb + .012), (xa, ya + .012)], z0, z1, "guard")
        sbox(s, 1.90, 2.13, .94, 1.0, .74, .80, "cast", "Towing hooks")
        rod((2.14, .99, s * .70), (2.14, .86, s * .70), .05, "cast", h=.06)
    # rear: silencer across the whole plate, fed from above
    cyl((-2.19, .92, -.58), (-2.19, .92, .58), .105, .105, 8, "exhaust", "Silencer", flat=1)
    rod((-2.06, 1.13, -.30), (-2.19, .99, -.30), .07, "exhaust")
    rod((-2.19, .92, .58), (-2.22, .95, .72), .06, "exhaust")
    for z in (-.42, .42):
        box(-2.20, -2.05, .80, .84, z - .03, z + .03, "cast")
    box(-2.20, -1.98, .62, .73, -.08, .08, "cast", "Tow coupling")
    rod((-2.16, .76, 0), (-2.16, .58, 0), .045, "steel")
    box(-2.12, -2.05, 1.06, 1.13, -.72, -.55, "lamp2", "Rear lamp")
    for s in LR:
        cyl((-1.90, .64, s * .74), (-1.90, .64, s * .90), .10, .075, 6, "cast", "Track tensioners")


def la138_suspension(k, kind):
    """Four wheels on swing arms, no return rollers. Returns the path of the track."""
    AX, WY, WR = (1.08, .345, -.39, -1.12), .407, .357
    SP, ID, R1, R2, RI = (1.83, .69), (-1.90, .64), .40, .37, .31
    k.sec("bodyModel")
    for s in LR:
        for x in AX:
            k.cyl((x + .36, .42, s * .74), (x + .36, .42, s * .85), .065, .065, 6, "cast", "Torsion bars")
            k.rod((x + .36, .42, s * .83), (x, WY, s * .83), .09, "cast", "Arms of the wheels", h=.08)
        for x in (AX[0], AX[-1]):
            k.rod((x + .05, WY + .04, s * .80), (x + .30, .92, s * .80), .07, "cast", "Shock absorbers")
        k.cyl((SP[0], SP[1], s * .74), (SP[0], SP[1], s * .93), .25, .20, 8, "cast", "Final drives")

    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            k.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for x in AX:
            w((x, WY), .94, 1.085, WR, WR, 12, "star" if kind == "d" else "disc", "Road wheels")
            w((x, WY), 1.085, 1.125, .10, .065, 6, "roadhub")
            if kind == "d":  # ribs of the dish
                for a in np.radians(np.arange(0, 360, 60) + 30):
                    c = np.array((np.cos(a), np.sin(a), 0))
                    k.rod(c * .08 + (x, WY, s * 1.088), c * .245 + (x, WY, s * 1.088), .045, "rib", "Ribs of the road wheels", up=(0, 0, s), h=.03, pivot=k.t.units([(x, WY, s * 1.0)])[0])
        w(SP, .98, 1.045, R1, R1, 12, "drive2", "Sprocket")
        w(SP, 1.045, 1.095, .15, .11, 8, "drivehub")
        w(ID, .94, 1.085, RI, RI, 12, "spoked", "Idler")
        w(ID, 1.085, 1.13, .085, .06, 6, "roadhub")

    k.sec("rightTrackWheelModels")
    wheels(1)
    k.sec("leftTrackWheelModels")
    wheels(-1)
    upper = [(AX[0] - .1, .825), (AX[1], .785), (AX[2], .775), (AX[3], .80)]
    return path(SP, R2, ID, RI, (AX[0] + .05, AX[-1] - .05), WY - WR, upper), 1.6 if kind == "d" else 2.24, 1.012


def la138_fittings(k, kind):
    box, rod, cyl, side, sbox = k.box, k.rod, k.cyl, k.side, k.sbox
    k.sec("bodyModel")
    for s in LR:
        rod((1.62, FY, s * .95), (1.62, 1.30, s * .95), .035, "paint", "Headlights")
        cyl((1.55, 1.34, s * .95), (1.62, 1.34, s * .95), .05, .085, 8, "lamp")
        cyl((1.62, 1.34, s * .95), (1.69, 1.34, s * .95), .085, .085, 8, "lamp", lens=1)
    # the aerial stands on the right here, its trough runs to the rear
    for z in (1.045, 1.10):
        side([(-1.62, 1.235), (.42, 1.235), (.42, 1.31), (-1.62, 1.31)], z - .012, z + .012, "trough", "Trough of the aerial")
    for x in (-1.5, -.6, .3):
        box(x - .02, x + .02, FY, 1.235, 1.03, 1.115, "steel")
    rod((.54, FY, 1.075), (.54, 1.36, 1.075), .07, "cast", "Aerial")
    rod((.54, 1.36, 1.075), (.54, 3.20, 1.075), .018, "rod")
    cyl((-2.02, 1.235, 1.03), (-1.69, 1.235, 1.03), .055, .055, 6, "extinguisher", "Fire extinguisher")
    cyl((-1.69, 1.235, 1.03), (-1.64, 1.235, 1.03), .055, .02, 6, "extinguisher")
    rod((-1.25, 1.18, .93), (-.80, 1.18, .93), .032, "wood", "Hammer")
    box(-.80, -.74, FY, 1.22, .87, .99, "steel")
    box(.95, 1.30, FY, 1.27, .96, 1.15, "bin2", "Box on the right guard")
    # left guard: jack, its block, boxes, spade
    box(-1.95, -1.25, FY, 1.21, -.97, -.89, "tool", "Jack")
    box(-2.0, -1.86, FY, 1.36, -1.02, -.87, "steel")
    sbox(-1, -1.15, -.80, FY, 1.33, .885, 1.155, "bin2", "Box of the wire cutters")
    sbox(-1, -.60, .22, FY, 1.31, 1.0, 1.155, "bin2", "Tool box")
    sbox(-1, .30, .52, FY, 1.27, 1.0, 1.155, "block", "Jack block")
    rod((.60, 1.18, -1.08), (1.20, 1.18, -1.05), .032, "wood", "Spade")
    side([(1.20, 1.165), (1.42, 1.165), (1.45, 1.185), (1.20, 1.195)], -1.12, -.95, "steel")
    rod((-1.90, 1.235, -1.10), (-1.20, 1.235, -1.10), .045, "gun", "Spare barrel")
    for s in LR:
        for x in (-1.95, -.80):
            rod((x, 1.25, s * .875), (x + .09, 1.25, s * .875), .03, "steel", "Lifting hooks", h=.07)
        for x in (1.56, 1.94):
            rod((x, la138_glacis(x) + .025, s * .64), (x, la138_glacis(x) + .025, s * .73), .05, "steel", "Hinges", h=.03)
        rod((-2.27, 1.085, s * .80), (-2.27, 1.085, s * 1.16), .03, "steel", "Hinges of the flaps")
        rod((1.97, 1.118, s * .80), (1.97, 1.118, s * 1.16), .03, "steel")
    rod((-.95, 1.17, 1.0), (.45, 1.17, 1.0), .035, "cable", "Towing cable")
    rod((.62, 1.18, 1.10), (.92, 1.18, 1.10), .03, "steel", "Crowbar")
    box(-.62, -.58, FY, 1.35, -1.165, -1.0, "steel", "Rack")


# ------------------------------------------------------------------ turret of the Ausf. A to F
def old_turret(k, kind):
    cupola, thick = kind in "cf", kind in "bcf"
    k.sec("turretModel")
    B, M, R = 1.487, 1.65, 2.0
    wide = lambda x: np.interp(x, (-.385, .21, 1.115), (.445, .705, .635))  # half width at the edge between lower and upper plates
    w = lambda x, y: wide(x) - (y - M) * .414  # of the upper plates

    def ring(x0, b0, m0, x1, b1, m1, e0, e1, mat="turret"):
        """A piece of the lower plates: x and half width at the bottom, x at the edge, both ends."""
        q = [(x0, B, -b0), (x1, B, -b1), (e1, M, -m1), (e0, M, -m0)]
        k.hexa([(x, y, z + TZ0) for x, y, z in q], [(x, y, -z + TZ0) for x, y, z in q], mat, "Turret", join=1)

    ring(-.45, .385, wide(-.385), -.08, .665, wide(-.08), -.385, -.08)
    ring(-.08, .665, wide(-.08), .21, .765, wide(.21), -.08, .21)
    ring(.21, .765, wide(.21), .60, .735, wide(.60), .21, .60)
    ring(.60, .735, wide(.60), 1.075, .49, wide(1.06), .60, 1.06)
    # upper plates with the roof, which falls off to the front
    for (x0, u0, y0), (x1, u1, y1) in zip(((-.385, -.235, R), (.21, .21, R), (.50, .50, R), (.90, .90, 1.915), (1.06, 1.03, 1.85)), ((.21, .21, R), (.50, .50, R), (.90, .90, 1.915), (1.06, 1.03, 1.85), (1.085, 1.11, 1.74))):
        q = [(x0, M, -wide(x0)), (x1, M, -wide(x1)), (u1, y1, -w(x1, y1)), (u0, y0, -w(x0, y0))]
        k.hexa([(x, y, z + TZ0) for x, y, z in q], [(x, y, -z + TZ0) for x, y, z in q], "turret", join=1)
    k.cyl((.30, 1.45, TZ0), (.30, B + .01, TZ0), .62, .62, 12, "hole", "Turret ring")
    # visors in both sides and the rear, covers of the pistol ports ahead of them
    for s in LR:
        n = np.array((-.44, .40, s * 1.0))
        x, y = -.02, 1.745
        visor(k, (x, y, s * w(x, y) + TZ0), n, .32, .17)
        x, n = .72, np.array((.08, .41, s * 1.0))
        slab(k, (x, y + .01, s * w(x, y + .01) + TZ0), n, (0, 1, 0), .31, .15, .015, "cover", "Covers of the ports")
    visor(k, (-.385 + .085 * .43, 1.735, TZ0), (-.92, .40, 0), .32, .17)
    for s in LR:
        k.rod((.80, 1.955, s * .46 + TZ0), (.92, 1.935, s * .46 + TZ0), .03, "steel", "Lifting hooks", h=.07)
    k.rod((-.27, 2.03, TZ0), (-.33, 1.95, TZ0), .035, "steel")
    if thick and kind != "f":
        slab(k, (1.085, 1.56, TZ0 + .03), (1, -.10, 0), (0, 1, 0), .92, .12, .02, "addplate", "Added armour of the turret")
    if cupola:
        k.cyl((CX, R - .01, CZ), (CX, 2.02, CZ), .315, .31, 12, "cast", "Commander's cupola")
        k.cyl((CX, 2.02, CZ), (CX, 2.085, CZ), .285, .285, 12, "periscopes")
        k.cyl((CX, 2.085, CZ), (CX, 2.107, CZ), .345, .34, 16, "brim", flat=1)
        k.sec("turretDoorCloseModel")
        k.cyl((CX, 2.107, CZ), (CX, 2.14, CZ), .225, .205, 12, "lid2", "Hatch cover, closed", flat=1)
        k.rod((CX - .05, 2.15, CZ + .11), (CX + .05, 2.15, CZ + .11), .02, "steel")
        k.sec("turretDoorOpenModel")
        k.cyl((CX - .28, 2.33, CZ), (CX - .31, 2.33, CZ), .205, .225, 12, "lid2", "Hatch cover, open", flat=1)
        k.box(CX - .16, CX + .16, 2.10, 2.110, CZ - .16, CZ + .16, "hole")
    else:  # two leaves over the whole roof
        k.box(CX - .31, CX + .30, R - .01, 2.012, CZ - .30, CZ + .30, "frame", "Frame of the hatch")
        k.sec("turretDoorCloseModel")
        for s in LR:
            z0, z1 = sorted((CZ + s * .004, CZ + s * .275))
            k.box(CX - .285, CX + .275, 2.008, 2.03, z0, z1, "leaf2", "Hatch leaves, closed")
        k.rod((CX - .05, 2.04, CZ + .06), (CX + .05, 2.04, CZ + .06), .025, "steel")
        k.sec("turretDoorOpenModel")
        for s in LR:
            z0, z1 = sorted((CZ + s * .285, CZ + s * .31))
            k.box(CX - .285, CX + .275, 2.015, 2.285, z0, z1, "leaf2", "Hatch leaves, open")
        k.box(CX - .27, CX + .26, 2.011, 2.018, CZ - .26, CZ + .26, "hole")
    # ---------------- gun: the cannon stands on the left, the machine gun on the right
    k.sec("barrelModel")
    a, b, out = TZ0 - .40, TZ0 + .415, .018 if thick and kind != "a" else 0
    for (x0, y0), (x1, y1) in zip(((1.075, 1.605), (1.125, 1.66), (1.145, 1.745), (1.12, 1.83), (1.045, 1.90)), ((1.125, 1.66), (1.145, 1.745), (1.12, 1.83), (1.045, 1.90), (.95, 1.935))):
        k.side([(.90, y0), (x0 + out, y0), (x1 + out, y1), (.90, y1)], a, b, "mantlet2", "Mantlet")
    gun(k, 1.14, TZ0 - .285, 1.735, 1.99)
    machine_gun(k, 1.13, TZ0 + .325, 1.70)


def gun(k, x, z, y, end):
    """2 cm KwK from the mantlet at x to its muzzle."""
    k.sec("barrelModel")
    k.cyl((x - .04, y, z), (x + .03, y, z), .062, .055, 8, "cast", "2 cm KwK")
    k.sec("animBarrelModel")
    k.cyl((x, y, z), (x + .36, y, z), .040, .034, 8, "barrel2", "2 cm KwK")
    k.cyl((x + .36, y, z), (end - .12, y, z), .026, .023, 6, "barrel2")
    k.cyl((end - .12, y, z), (end, y, z), .033, .036, 6, "muzzle2")


def machine_gun(k, x, z, y):
    k.sec("barrelModel")
    k.cyl((x - .03, y, z), (x + .03, y, z), .045, .04, 6, "cast", "MG 34")
    k.rod((x + .02, y, z), (x + .26, y, z), .042, "gun")
    k.rod((x + .26, y, z), (x + .34, y, z), .028, "gun")


# ------------------------------------------------------------------ fittings of the older hulls
def lamps(k, kind):
    """Headlights on both track guards, later also the Notek light."""
    for s in LR:
        k.rod((1.86, FY, s * .97), (1.86, 1.29, s * .97), .035, "paint", "Headlights")
        k.cyl((1.80, 1.31, s * .97), (1.86, 1.31, s * .97), .045, .075, 8, "lamp")
        k.cyl((1.86, 1.31, s * .97), (1.92, 1.31, s * .97), .075, .075, 8, "lamp", lens=1)
    if kind in "cf":
        k.rod((1.84, FY - .02, -.80), (1.84, 1.24, -.80), .03, "steel", "Notek light")
        k.side([(1.78, 1.25), (2.02, 1.24), (1.98, 1.285), (1.80, 1.33)], -.86, -.74, "notek")
        k.side([(1.80, 1.215), (1.90, 1.215), (1.94, 1.25), (1.78, 1.25)], -.845, -.755, "notek")
    k.rod((1.70, FY + .02, 1.12), (1.70, 1.62, 1.14), .012, "rod", "Width rods")
    k.rod((1.70, FY + .02, -1.12), (1.70, 1.62, -1.14), .012, "rod")


def old_fittings(k, kind):
    box, rod, cyl, side = k.box, k.rod, k.cyl, k.side
    late = kind in "cf"
    k.sec("bodyModel")
    lamps(k, kind)
    # left guard: trough of the aerial, jack, extinguisher, block, shovel
    for z in (-1.06, -1.115):
        side([(-.30, 1.20), (1.43, 1.165), (1.43, 1.235), (-.30, 1.43)], z - .012, z + .012, "trough", "Trough of the aerial")
    rod((-.42, FY, -1.085), (-.42, 1.37, -1.085), .07, "cast", "Aerial")
    rod((-.42, 1.37, -1.085), (-.42, 3.20, -1.085), .018, "rod")
    box(-2.16, -1.50, FY, 1.21, -.94, -.86, "tool", "Jack")
    box(-2.20, -2.06, FY, 1.36, -1.0, -.84, "steel")
    cyl((-1.60, 1.235, -1.055), (-1.27, 1.235, -1.055), .055, .055, 6, "extinguisher", "Fire extinguisher")
    cyl((-1.60, 1.235, -1.055), (-1.67, 1.235, -1.055), .055, .02, 6, "extinguisher")
    box(-1.12, -.82, FY, 1.29, -1.14, -.84, "block", "Jack block")
    rod((.72, 1.18, -.975), (1.45, 1.18, -.90), .032, "wood", "Shovel")
    side([(1.43, 1.165), (1.66, 1.165), (1.69, 1.185), (1.43, 1.195)], -.98, -.80, "steel")
    # right guard
    rod((-2.10, 1.235, .80), (-1.35, 1.235, .80), .045, "gun", "Spare barrel")
    box(-2.18, -1.25, FY, 1.30, .845, 1.145, "bin2", "Tool box")
    if late:  # the big box came in May 1941
        side([(-.37, FY), (.97, FY), (.93, 1.465), (-.36, 1.465)], .765, 1.15, "bin2", "Stowage box")
        for x0, x1 in ((-.38, .29), (.31, .945)):
            box(x0, x1, 1.465, 1.48, .755, 1.158, "binlid2")
        rod((1.05, 1.18, 1.05), (1.60, 1.18, .93), .03, "steel", "Wire cutters")
        rod((1.05, 1.18, .90), (1.60, 1.18, .93), .03, "steel")
        rod((1.58, 1.18, .93), (1.72, 1.18, .93), .05, "steel", h=.03)
    else:
        rod((-.55, 1.175, .84), (.90, 1.175, .84), .03, "steel", "Crowbar")
        rod((-.30, 1.18, .95), (.62, 1.18, .95), .032, "wood", "Axe")
        box(.60, .78, FY + .01, 1.20, .86, .985, "steel")
        box(-.95, -.62, FY, 1.33, .82, 1.13, "bin2", "Box of the wire cutters")
        rod((-.40, 1.17, 1.07), (1.25, 1.17, 1.07), .035, "cable", "Towing cable")
        rod((1.25, 1.17, 1.07), (1.48, 1.17, .96), .035, "cable")
    if kind in "bc":
        spare(k, (2.235 if kind == "b" else 2.235, .71, 0), (0, 0, 1), (.84, -.54, 0), 11)
    if kind == "f":
        spare(k, (2.18, .725, 0), (0, 0, 1), (.87, -.49, 0), 12)
        for s in LR:  # smoke candles on the rear plate
            box(-2.30, -2.19, 1.03, 1.14, -.62, -.14, "smoke2", "Smoke candles") if s > 0 else None
    if kind == "c":  # a spare road wheel on the glacis
        c, n = np.array((1.83, glacis(kind, 1.83) + .02, .38)), np.array((.26, .965, 0))
        cyl(c, c + n * .13, .285, .285, 12, "road", "Spare road wheel", flat=1, up=(1, 0, 0))
        cyl(c + n * .13, c + n * .15, .10, .07, 6, "roadhub")


FAMILY = {"a": "old", "b": "old", "c": "old", "d": "la138", "e": "la138", "f": "old", "g": "new", "h": "new", "j": "new", "l": "new", "m": "new"}


def build(kind):
    family = FAMILY[kind]
    if family == "new":
        import late  # it builds on the helpers above
        k = shell(late.UNITS)
        TR, pitch, tz = late.build(k, kind)
        gun_at = late.TURRET[kind]["mantlet"][:1] if kind != "j" else (1.745,)
        trunnion = (.62 if kind != "j" else .66, gun_at[0])
    else:
        k, old, trunnion = shell(), family == "old", (TX, TY)
        (old_hull if old else la138_hull)(k, kind)
        TR, pitch, tz = (old_suspension if old else la138_suspension)(k, kind)
        link(k, .145 if old else .155, .075, pitch / 1.44, kind == "e")
        old_turret(k, kind)
        (old_fittings if old else la138_fittings)(k, kind)
    t = k.t
    return SimpleNamespace(kind=kind, tank=t, units=t.U, parts=t.parts(), TR=TR, pitch=pitch, tz=tz, trunnion=trunnion, links=lambda: t.links(TR, pitch, tz))


if __name__ == "__main__":
    for kind in sys.argv[1:] or FAMILY:
        v = build(kind)
        print("Ausf.", kind.upper())
        v.tank.report(ignore=("rod",))
        P = np.array(v.TR + v.TR[:1])
        print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(v.links()) / len(v.tank.sections["fancyTrackModel"]) / 2, 1))
