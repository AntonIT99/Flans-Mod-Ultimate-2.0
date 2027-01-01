"""Jagdpanzer 38(t) "Hetzer" in metres: x forward, y above the ground, z to the right; the gun stands right of the middle.

Three states share one model: EARLY as built in May 1944, MIDDLE as built in September 1944, LATE as built from the winter of 1944. A part of some states
only has their names in `only`; the skins of the other states leave it transparent. Track links, leaf springs and spare links are those of the
Pz.Kpfw. 38(t), wider and further out; the barrel is that of the Panzer IV Ausf. H, the mount on the roof that of the
StuG III Ausf. G. Run this file to print the box count, size and links.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from czech_parts import LR, arc, leaf_springs, sagging, spare_links, tangent, track_link
from guns import barrel_l48
from vehicle_kit import Model


def finished(folder):
    """The model script of another finished vehicle."""
    spec = importlib.util.spec_from_file_location(folder, Path(__file__).resolve().parents[1] / folder / "model.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


EARLY, MIDDLE, LATE = "early", "middle", "late"
STATES = (EARLY, MIDDLE, LATE)
tank = Model(units=16., ground=-10.)
U, G, sec = tank.U, tank.G, tank.sections
add, P8, box, side, rod, cyl = tank.add, tank.corners, tank.box, tank.side, tank.rod, tank.cyl
PITCH = 1.664  # length of a track link in units, 104 mm
PLATES = "plates"
CX, CZ, TZ0 = 0., 9., 0.  # the painter of the Panzer IV asks for cupola and turret; there are none


def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
    """A box of side s, z0 and z1 measured outwards from the middle."""
    return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)


def sside(s, outline, z0, z1, material="paint", note=None, **extra):
    return side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)


def tapered(low, high, material="paint", note=None, **extra):
    """A box between two levels, each (height, x at the rear, x at the front, half width at the rear, and at the front)."""
    q = []
    for z in LR:
        (y0, a0, b0, v0, w0), (y1, a1, b1, v1, w1) = low, high
        q += [(a0, y0, z * v0), (b0, y0, z * w0), (b1, y1, z * w1), (a1, y1, z * v1)]
    return add(P8(q, material), note, **extra)


# ------------------------------------------------------------------ hull: a tub whose sides lean outwards, and the crew compartment whose sides lean inwards
FX = lambda y: 2.371 - (y - 1.005) * 1.728  # front plate, 60 degrees from the vertical
FN = np.array((.5008, .8655, 0))
RY = 1.888  # roof
GY = 1.20  # lower edge of the upper sides, where the track guards start
BX = -.56  # rear edge of the roof
DY = lambda x: RY + (x - BX) * .3955  # engine deck
DN = np.array((-.3678, .9299, 0))
SZ = lambda y: 1.30 - (y - GY) * .843  # upper sides
tapered((.47, -2.305, 1.931, .69, .69), (1.005, -2.170, 2.371, .831, .831), note="Tub", seam=1)
tapered((1.005, -2.170, 2.371, .831, .831), (GY, -2.120, FX(GY), .884, .884), note="Tub", seam=1)
tapered((GY, BX, FX(GY), 1.30, 1.30), (RY, BX, FX(RY), .72, .72), note="Crew compartment", drift=0)
q = [(BX, GY, 1.30), (BX, RY, .72), (-2.107, 1.276, .888), (-2.120, GY, .946)]
add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Engine compartment", drift=0)
for s in LR:  # the side plates of the tub reach beyond nose and tail as towing eyes
    for outline in ([(1.99, .55), (2.25, .66), (2.415, .86), (2.33, 1.0)], [(-2.385, .80), (-2.20, .60), (-2.10, 1.0), (-2.34, 1.0)]):
        o = [(x, y, .68 + (y - .47) * .262 + d) for d in (0, .024) for x, y in outline]
        add(P8([(x, y, s * z) for x, y, z in o], "paint"), "Side plates with towing holes", eye=1)
# track guards, sloping at both ends
for s in LR:
    sbox(s, -2.135, 1.98, GY - .016, GY, .87, 1.30, "guard", "Track guards")
    sside(s, [(1.98, GY - .016), (2.30, 1.12), (2.30, 1.135), (1.98, GY)], .86, 1.305, "guard")
    sside(s, [(2.30, 1.12), (2.50, 1.01), (2.505, 1.022), (2.30, 1.135)], .72, 1.305, "guard")
    sside(s, [(-2.42, 1.09), (-2.135, GY - .016), (-2.135, GY), (-2.425, 1.106)], .84, 1.295, "guard")
    sside(s, [(-2.425, .96), (-2.41, .96), (-2.41, 1.106), (-2.425, 1.106)], .84, 1.295, "guard")
    rod((-1.355, GY + .008, s * .96), (-1.355, GY + .008, s * 1.30), .05, "guard", h=.014)  # strap of the last skirt

# ------------------------------------------------------------------ housing of the gun, cast, and its collar on the front plate
GZ, TY = .387, 1.434  # barrel
TX = 1.474  # the gun turns about this axis; the slot of the sight in the roof is part of a circle around it


def shell(sections, material, note=None, **extra):
    """Cast part with cut-off upper and lower edges. sections: x, lower and upper edge, half width, and the share of width and height that is straight."""
    for (xa, a0, a1, wa, ka, ha), (xb, b0, b1, wb, kb, hb) in zip(sections, sections[1:]):
        rows = lambda y0, y1, w, k, h: [(y0, w * k), (y0 + (y1 - y0) * (1 - h) / 2, w), (y1 - (y1 - y0) * (1 - h) / 2, w), (y1, w * k)]
        A, B = rows(a0, a1, wa, ka, ha), rows(b0, b1, wb, kb, hb)
        for i in range(3):
            q = [(x, y, GZ + z * w) for z in LR for x, (y, w) in ((xa, A[i]), (xb, B[i]), (xb, B[i + 1]), (xa, A[i + 1]))]
            add(P8(q, material), note, **extra)


# only the upper half stands out of the plate
for xa, xb, top, (wa, wb) in ((.82, 1.50, (RY + .004, RY + .004), (1., 1.)), (1.50, 1.66, (RY + .004, 1.868), (1., .87)), (1.66, 1.752, (1.868, 1.79), (.87, .74))):
    rows = ((1.32, .375, .375), (1.56, .410, .410), (1.71, .385, .385), (1.0, .275, .275))
    for (y0, w0, _), (y1, w1, _) in zip(rows, rows[1:]):
        q = []
        for z in LR:
            for x, k, t in ((xa, wa, top[0]), (xb, wb, top[1])):
                lower, upper = y0 - .0, (t if y1 == 1. else y1 - (RY - t) * .5)
                q.append([(x, lower - (RY - t) * .5 * (y0 > 1.4), GZ + z * w0 * k), (x, upper, GZ + z * w1 * k)])
        add(P8([q[0][0], q[1][0], q[1][1], q[0][1], q[2][0], q[3][0], q[3][1], q[2][1]], "cast"), "Housing of the gun", seam=1, drift=0)
collar = ((1.30, .335), (1.40, .425), (1.54, .500), (1.70, .505), (1.80, .44), (RY, .335))
for (y0, w0), (y1, w1) in zip(collar, collar[1:]):
    q = [(FX(y) + n * FN[0], y + n * FN[1], GZ + z * w) for z, n in ((-1, 0), (1, 0), (1, .03), (-1, .03)) for y, w in ((y0, w0), (y1, w1))]
    add(P8([q[0], q[2], q[3], q[1], q[6], q[4], q[5], q[7]], "cast"), "Collar of the gun housing", seam=1)

cyl((1.50, RY - .01, GZ), (1.50, RY + .04, GZ), .045, .04, 6, "cast", "Boss of the first gun housings", flat=1, only=EARLY)

# ------------------------------------------------------------------ front: driver's periscopes, light, box
# a cowl of sheet keeps the rain off; it betrayed the tank by its glare and was left out later
q = [(1.157, 1.708), (1.305, 1.622), (1.342, 1.622), (1.300, 1.708)]
side(q, -.641, -.286, "cowlh", "Cowl over the driver's periscopes", only=(EARLY, MIDDLE), cowl=1)
for z in (-.55, -.38):
    c = np.array((FX(1.66), 1.66, z))
    rod(c - FN * .01 - (.03 * .8655, -.03 * .5008, 0), c - FN * .01 + (.03 * .8655, -.03 * .5008, 0), .13, "scopeh", "Driver's periscopes", up=FN, h=.05, only=LATE, scope=1)
rod((FX(1.70), 1.712, -.65), (FX(1.70), 1.712, -.28), .03, "paint", "Rain strip", h=.018, only=LATE)
rod((1.88, GY, -1.10), (1.88, 1.37, -1.10), .035, "paint", "Notek light")
cyl((1.90, 1.365, -1.10), (1.90, 1.415, -1.10), .100, .130, 8, "paint")
cyl((1.90, 1.415, -1.10), (1.90, 1.47, -1.10), .130, .080, 8, "paint")
q = [(1.93, GY), (2.27, 1.13), (2.30, 1.255), (1.96, 1.325)]
side(q, .87, 1.245, "hbox", "Box on the right guard")

# ------------------------------------------------------------------ roof
side([(.16, RY - .01), (.80, RY - .01), (.80, RY + .008), (.16, RY + .008)], -.63, .44, "sightplate", "Cover of the slot for the sight")
for x, z in ((-.493, -.567), (.793, -.38), (.057, .645)):
    cyl((x, RY - .005, z), (x, RY + .045, z), .036, .036, 6, "cast", "Sockets of the crane, from June 1944", flat=1, only=(MIDDLE, LATE))


def hoop(x0, x1, y0, h, z, slope=0., across=False, **extra):
    """Bow of steel that guards a periscope."""
    pts = [(x0, y0), (x0 + (x1 - x0) * .22, y0 + h), (x1 - (x1 - x0) * .22, y0 + h), (x1, y0)]
    for (a, ya), (b, yb) in zip(pts, pts[1:]):
        p, q = ((z, ya, a), (z, yb, b)) if across else ((a, ya + (a - x0) * slope, z), (b, yb + (b - x0) * slope, z))
        rod(p, q, .035, "paint", "Bows over the periscopes", h=.012, **extra)


box(-.44, -.22, RY - .01, RY + .05, -.655, -.60, "periscope38", "Periscope of the loader")
hoop(-.46, -.20, RY, .095, -.628)
# hatches: two leaves for loader and gunner, the commander's in two parts over roof and deck
box(-.54, -.095, RY - .01, RY + .010, -.499, -.243, "rhatch", "Hatch of the crew")
box(-.54, -.095, RY - .01, RY + .010, -.235, .018, "rhatch")
box(-.538, -.23, RY - .01, RY + .010, .316, .699, "rhatch", "Hatch of the commander")


def on_deck(x0, x1, z0, z1, h, material, note=None, **extra):
    """A flat box lying on the engine deck."""
    return side([(x0, DY(x0) - .012), (x1, DY(x1) - .012), (x1 + h * DN[0], DY(x1) + h), (x0 + h * DN[0], DY(x0) + h)], z0, z1, material, note, **extra)


on_deck(-.758, -.56, .325, .715, .010, "rhatch", flaps=1)
on_deck(-1.00, -.945, .43, .57, .055, "periscope38", "Periscope of the commander", rear=1)
hoop(.38, .63, DY(-.96), .10, -.965, across=True)
on_deck(-1.72, -1.105, .24, .80, .012, "deckhatch", "Hatches of the engine deck")
on_deck(-1.72, -.74, -.80, -.24, .012, "deckhatch")
for s in LR:
    for x in (-1.43, -.89, -1.97):
        z = .735 + (BX - x) * .100
        hoop(x - .075, x + .075, DY(x - .075), .045, s * z, slope=.3955)
for z in (-.30,):
    rod((-.40, RY + .028, z), (-.26, RY + .028, z), .018, "paint", "Handle", h=.018)
spare_links(tank, (-.985, DY(-.985) + .01, 0), (1, .3955, 0), DN, 7, wide=.35, horns=.10)
# flap over the outlet of the cooling air
side([(-2.11, DY(-2.11)), (-1.73, DY(-1.73)), (-1.80, 1.475), (-2.10, 1.315)], -.59, .215, "flap", "Flap over the outlet of the cooling air")
# eyes along the edges, to tie branches on
for s in LR:
    for x in (.62, .22, -.18):
        y = RY - .10
        rod((x - .035, y, s * (SZ(y) + .012)), (x + .035, y, s * (SZ(y) + .012)), .022, "paint", "Eyes for camouflage", up=(0, .64, s * .76), h=.03, only=LATE)
# aerial on the right side
cyl((-.81, 1.535, .955), (-.81, 1.60, .955), .055, .040, 6, "cast", "Foot of the aerial")
cyl((-.81, 1.60, .955), (-.81, 1.72, .955), .030, .018, 6, "dark")
rod((-.81, 1.72, .955), (-.81, 3.50, .955), .018, "rod", "Aerial")

# ------------------------------------------------------------------ exhaust: a silencer across the tail, later a flame damper that points up and back
side([(-1.72, DY(-1.72)), (-1.43, DY(-1.43)), (-1.45, 1.60), (-1.72, 1.595)], -.095, .095, "cast", "Cowl over the exhaust")
OLD = (EARLY, MIDDLE)
q = [(-2.355, 1.265), (-2.31, 1.37), (-2.225, 1.415), (-2.11, 1.375)]
for (xa, ya), (xb, yb) in zip(q, q[1:]):
    side([(xa, ya - .006), (xb, yb - .006), (xb, yb + .006), (xa, ya + .006)], -.50, .33, "gripbox", "Guard of the silencer, until July 1944", only=EARLY)
rod((-1.66, 1.535, .05), (-2.11, 1.37, .235), .075, "exhaust", "Exhaust pipe", only=OLD)
cyl((-2.225, 1.265, -.55), (-2.225, 1.265, .352), .112, .112, 10, "exhaust", "Silencer", flat=1, only=OLD)
rod((-2.225, 1.265, -.55), (-2.235, 1.265, -.72), .07, "exhaust", only=OLD)
rod((-2.215, 1.265, -.725), (-2.42, 1.27, -.745), .07, "exhaust", only=OLD)
for z in (-.43, .25):
    side([(-2.235, 1.15), (-2.13, 1.17), (-2.13, 1.265), (-2.235, 1.385)], z - .02, z + .02, "paint", "Straps of the silencer", only=OLD)
rod((-1.66, 1.55, .04), (-1.90, 1.50, .16), .07, "exhaust", "Exhaust pipe", only=LATE)
cyl((-1.84, 1.515, .12), (-2.17, 1.375, .335), .115, .115, 8, "exhaust", "Flame damper", up=(0, 1, 0), only=LATE)
cyl((-2.17, 1.375, .335), (-2.255, 1.34, .455), .115, .105, 8, "exhaust", up=(0, 1, 0), only=LATE)
cyl((-2.256, 1.3395, .4565), (-2.260, 1.338, .462), .085, .085, 6, "hole", up=(0, 1, 0), only=LATE)

# ------------------------------------------------------------------ rear plate
RX = lambda y: -2.305 + (y - .47) * .2525
RN = np.array((-.9696, .2448, 0))
at = lambda y, z, n=0.: np.array((RX(y), y, z)) + RN * n
cyl(at(.80, 0), at(.80, 0, .018), .30, .295, 12, "fan38", "Plate over the cooling fan", flat=1)
cyl(at(.80, 0, .018), at(.80, 0, .10), .10, .055, 8, "cast", "Cover of the starter crank")
loop = [(.35, .99), (.37, .72), (.23, .50), (-.22, .50), (-.37, .72), (-.35, .99), (-.14, 1.09), (.16, 1.09), (.35, .99)]
for (za, ya), (zb, yb) in zip(loop, loop[1:]):
    rod(at(ya, za, .045), at(yb, zb, .045), .04, "cable", "Towing cable")
spare_links(tank, at(.72, -.545, .01), (.2525, 1, 0), RN, 4, wide=.35, horns=.10)
spare_links(tank, at(1.00, .585, .01), (.2525, 1, 0), RN, 4, wide=.35, horns=.10)
for s in LR:
    cyl(at(.63, s * .60), at(.63, s * .60, .05), .065, .06, 6, "cast", "Track tensioners", flat=1)
rod((-2.21, 1.15, -.95), (-2.21, 1.275, -.95), .03, "paint", "Convoy light")
cyl((-2.21, 1.295, -1.04), (-2.21, 1.295, -.86), .038, .038, 6, "paint", flat=1)

# ------------------------------------------------------------------ what lies on the sides: box and cleaning rods on the left, tools on the right
q = [(-2.10, GY, 1.03), (-1.63, GY, 1.03), (-1.63, 1.335, 1.03), (-2.10, 1.335, 1.03), (-2.10, GY, 1.275), (-1.63, GY, 1.275), (-1.63, 1.265, 1.275), (-2.10, 1.265, 1.275)]
add(P8([(x, y, -z) for x, y, z in q], "hbox"), "Box on the left guard")


def rear_side(x, y, out=0.):
    """A point on the side of the engine compartment, which narrows towards the tail."""
    f = (BX - x) / (BX + 2.107)
    low, high = 1.30 + (.946 - 1.30) * f, .72 + (.888 - .72) * f
    top = RY + (1.276 - RY) * f
    return np.array((x, y + out * .6, low + (high - low) * (y - GY) / (top - GY) + out * .75))


for a, b in (((-2.02, 1.235), (-.62, 1.40)), ((-2.02, 1.262), (-.62, 1.445))):
    p, q = rear_side(*a, .03), rear_side(*b, .03)
    rod(p * (1, 1, -1), q * (1, 1, -1), .028, "wood", "Cleaning rods")
p, q = rear_side(-1.90, 1.275, .035), rear_side(-.80, 1.44, .035)
rod(p, q, .038, "wood", "Pickaxe")
p = rear_side(-.84, 1.435, .05)
rod(p - (.0, .10, -.07), p + (.0, .10, -.07), .05, "steel")
p, q = rear_side(-1.56, 1.265, .05), rear_side(-.86, 1.335, .05)
rod(p, q, .038, "wood", "Shovel")
rod(q, rear_side(-.64, 1.33, .05), .18, "steel", up=(0, .6, .76), h=.02)
rod((-2.06, 1.25, 1.02), (-1.62, 1.25, 1.10), .085, "tool", "Jack", h=.075)
cyl((-1.86, 1.29, 1.055), (-1.86, 1.37, 1.055), .05, .04, 6, "steel")
rod((-2.10, GY + .018, 1.215), (-1.30, GY + .018, 1.215), .028, "steel", "Crowbar")
box(-1.52, -1.36, GY, 1.285, 1.10, 1.24, "block", "Wooden block for the jack")

# ------------------------------------------------------------------ suspension
AX = (1.397, .4985, -.469, -1.367)  # axles of the road wheels
WY, WR = .44, .4125
SP, ID, ROLLER = (1.991, .748), (-1.993, .6265), (.0155, .897)
RR, IR, TR_ = .33, .31, .018  # sprocket where the links lie on it, idler, and from the wheels to the line through the pins
TZ = 1.084  # middle of the track
for s in LR:
    for m in ((AX[0] + AX[1]) / 2, (AX[2] + AX[3]) / 2):
        leaf_springs(tank, s, m, .70, .085, .02)
    cyl((*SP, s * .74), (*SP, s * .95), .21, .17, 8, "cast", "Final drives")
    cyl((*ROLLER, s * .78), (*ROLLER, s * 1.03), .07, .04, 6, "cast", "Axle of the return roller")
    cyl((*ID, s * .70), (*ID, s * .96), .09, .08, 6, "cast", "Axle of the idler")

# ------------------------------------------------------------------ skirts: 5 mm plates, three a side; later their ends were bent in so that they no longer caught on branches
tank.attachment(PLATES, {"leftPlates": "leftSkirtModel", "rightPlates": "rightSkirtModel"})
for s in LR:
    tank.section("leftPlates" if s < 0 else "rightPlates")
    for i, (x0, x1) in enumerate(((-1.605, -.452), (-.440, .722), (.734, 1.895))):
        z0, z1, t0, b = 1.302, 1.322, 1.290, .855  # out at the top and at the bottom
        for only, bend in ((EARLY, 0.), ((MIDDLE, LATE), .045)):
            first, last = i == 0, i == 2
            if not (first or last):
                if only == EARLY:
                    only = None
                else:
                    continue
            xs = [x0, x0 + .30, x1] if first else [x0, x1 - .30, x1] if last else [x0, x1]
            low = [1.16, b, b] if first else [b, b, 1.16] if last else [b, b]
            dents = [bend, 0, 0] if first else [0, 0, bend] if last else [0, 0]
            for k in range(len(xs) - 1):
                q = []
                for o in (0, .012):
                    for x, y, d in ((xs[k], low[k], dents[k]), (xs[k + 1], low[k + 1], dents[k + 1]), (xs[k + 1], t0, dents[k + 1]), (xs[k], t0, dents[k])):
                        q.append((x, y, s * (z0 + (z1 - z0) * (t0 - y) / (t0 - b) + o - d)))
                add(P8(q, "skirt"), "Skirts", sheet=i, only=only)
    for x in (-.53, -.34, .62, .83, 1.72):
        y = GY + .005
        rod((x, y, s * (SZ(y) + .004)), (x, y + .085, s * (SZ(y + .085) + .01)), .04, "paint", "Holders of the skirts", up=(1, 0, 0), h=.012)

# ------------------------------------------------------------------ turning with the gun: the sight in its slot
tank.section("turretModel")
SX, SZ0 = .41, -.19
cyl((SX, RY - .005, SZ0), (SX, RY + .025, SZ0), .075, .07, 8, "cast", "Periscopic sight of the gunner", flat=1)
cyl((SX, RY + .02, SZ0), (SX, 2.01, SZ0), .045, .045, 8, "paint")
turn = np.array((TX - SX, GZ - SZ0))
turn /= np.linalg.norm(turn)  # the sight looks the way the gun points when it stands straight, its bow stands along the slot
box(SX - .055, SX + .065, 1.985, 2.06, SZ0 - .045, SZ0 + .045, "sighthead", "Head of the sight")
e = np.array((-turn[1], turn[0]))
pts = [(-.155, RY), (-.095, 2.095), (.095, 2.095), (.155, RY)]
for (a, ya), (b, yb) in zip(pts, pts[1:]):
    rod((SX + .03 + e[0] * a, ya, SZ0 + e[1] * a), (SX + .03 + e[0] * b, yb, SZ0 + e[1] * b), .05, "paint", "Bow over the sight", up=(turn[0], 0, turn[1]) if ya != yb else (0, 1, 0),
        h=.014 if ya == yb else .05)

# ------------------------------------------------------------------ gun: cast mantlet, wide at first, slimmer and lighter from the summer of 1944 on
tank.section("barrelModel")
early = [(1.70, 1.245, 1.825, .315, .50, .42), (1.80, 1.235, 1.815, .320, .50, .42), (1.94, 1.235, 1.735, .265, .55, .42), (2.10, 1.255, 1.655, .200, .58, .42), (2.27, 1.290, 1.575, .142, .60, .42)]
later = [(1.69, 1.32, 1.800, .275, .50, .42), (1.78, 1.33, 1.790, .280, .50, .42), (1.92, 1.300, 1.695, .220, .55, .42), (2.08, 1.270, 1.620, .175, .58, .42), (2.28, 1.300, 1.560, .128, .60, .42)]
shell(early, "mantlet38", "Mantlet", seam=1, drift=0, only=EARLY)
shell(later, "mantlet38", "Mantlet", seam=1, drift=0, only=(MIDDLE, LATE))
tank.section("animBarrelModel")
MUZZLE = 3.82
barrel_l48(tank, MUZZLE, TY, GZ, 2.25, "7.5 cm Pak 39 L/48", bore=1)

# ------------------------------------------------------------------ machine gun on the roof, turned and fired from inside: the mount of the StuG III Ausf. G
MX, MZ = .115, -.487
tank.sections["mountModel"] = []
stug = finished("stug_iii")
stug.moved(tank, (MX - stug.MOUNT[0], -.085, MZ - stug.MOUNT[2]), stug.remote_mg, state=None)

# ------------------------------------------------------------------ running gear
def wheels(s):
    def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
        cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

    for x in AX:
        w((x, WY), 1.018, 1.143, WR, WR, 16, "wheelh", "Road wheels")
        w((x, WY), 1.143, 1.163, .335, .155, 12, "dishh")
        w((x, WY), 1.163, 1.182, .125, .10, 8, "hub")
    w(ROLLER, 1.042, 1.122, .112, .112, 8, "roller38", "Return roller")
    for z0, z1 in ((.975, 1.0), (1.168, 1.193)):
        w(SP, z0, z1, RR, RR, 16, "sprocketh", "Sprocket")
    w(SP, 1.0, 1.168, .17, .17, 8, "dark")
    w(SP, 1.193, 1.215, .18, .11, 8, "hub2")
    for z0, z1 in ((.962, .990), (1.178, 1.206)):
        w(ID, z0, z1, IR, IR, 12, "idlerh", "Idler")
    w(ID, .99, 1.178, .14, .14, 8, "dark")
    w(ID, 1.206, 1.226, .10, .07, 8, "hub2")


tank.section("rightTrackWheelModels")
wheels(1)
tank.section("leftTrackWheelModels")
wheels(-1)
tank.section("fancyTrackModel")
track_link(tank, 2.8, 1.62)


def path():
    """Path of the track from front to rear over the ground and back over the return roller; it does not touch the upper side of the road wheels."""
    gy, w = WY - WR - TR_, WR + TR_
    low = lambda x, a: (x + w * np.cos(np.radians(a)), WY + w * np.sin(np.radians(a)))
    front, rear, up = low(AX[0], -50), low(AX[3], -118), (ROLLER[0], ROLLER[1] + .112 + TR_)
    i = IR + TR_
    pts = arc(SP, RR, tangent(SP, RR, up, -1) % 360, (tangent(SP, RR, front, 1) + 180) % 360 - 180, 10)
    pts += [front, low(AX[0], -70), (AX[0], gy), (AX[3], gy), low(AX[3], -104), rear]
    pts += arc(ID, i, tangent(ID, i, rear, -1) % 360 - 360, tangent(ID, i, up, 1) % 360 - 360, 10)
    return pts[:-1] + sagging(pts[-1], up) + sagging(up, pts[0])


TR = path()
parts = tank.parts()


def links():
    return tank.links(TR, PITCH, TZ)


if __name__ == "__main__":
    tank.report(ignore=("rod",))
    for v in STATES:
        print(v, len(tank.scene(variant=v)), "without,", len(tank.scene(variant=v, attached=[PLATES])), "with skirts")
    P = np.array(TR + TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(links()) / len(sec["fancyTrackModel"]) / 2, 1))
