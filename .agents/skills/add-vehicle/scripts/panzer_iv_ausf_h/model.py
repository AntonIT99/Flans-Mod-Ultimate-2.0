"""Pz.Kpfw. IV Ausf. H as built in November 1943, in metres: x forward from the turret axis, y above the ground, z to the right.

Shape and fittings were measured on a reference mesh and checked against published dimensions. The skirts of the hull are a vehicle attachment
with a class of its own. Run this file to print the box count, size and links.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, Part

tank = Model(units=16., ground=-10.)
U, G, sec = tank.U, tank.G, tank.sections
add, P8, box, side, plan, rod, cyl = tank.add, tank.corners, tank.box, tank.side, tank.plan, tank.rod, tank.cyl
LR = (-1, 1)
PITCH = 1.92  # length of a track link in units, 120 mm
PLATES = "plates"


def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
    """A box of side s, z0 and z1 measured outwards from the middle."""
    return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)


# ------------------------------------------------------------------ hull
HW = .925  # half width of the lower hull
SW = 1.215  # and of the superstructure
FY = 1.235  # track guards
RY = 1.625  # roof
side([(-2.135, .49), (-1.66, .395), (-1.66, FY), (-2.175, FY)], -HW, HW, note="Lower hull")
box(-1.66, 2.02, .395, FY, -HW, HW, note="Lower hull")
side([(2.02, .395), (2.48, .395), (2.78, .545), (2.02, .90)], -HW, HW, note="Nose")
side([(2.02, .90), (2.78, .545), (2.905, .975), (2.02, 1.215)], -HW, HW, note="Nose")
# superstructure: straight beside the turret, drawn in towards the driver's plate
box(-.84, .90, FY, RY, -SW, SW, note="Superstructure")
add(P8([(.90, FY, -SW), (2.01, FY, -.94), (1.935, 1.55, -.94), (.90, RY, -SW), (.90, FY, SW), (2.01, FY, .94), (1.935, 1.55, .94), (.90, RY, SW)], "paint"), "Superstructure")
# engine compartment: the air intakes lie in the shadow under its upper part
side([(-2.115, 1.43), (-.84, 1.43), (-.84, 1.62), (-2.07, 1.60)], -1.185, 1.185, note="Engine compartment")
side([(-2.17, FY), (-.84, FY), (-.84, 1.43), (-2.125, 1.43)], -.97, .97, note="Engine compartment")
for s in LR:
    for x in (-2.10, -1.75, -1.42, -1.09, -.87):
        sbox(s, x - .015, x + .015, FY, 1.43, .96, 1.16, note="Air intakes")
    sbox(s, -2.10, -.84, 1.325, 1.345, .96, 1.13)
# track guards: straight run, rounded front, flaps
for s in LR:
    z0, z1 = min(s * .92, s * 1.435), max(s * .92, s * 1.435)
    box(-2.18, 2.30, FY - .012, FY + .012, z0, z1, "guard", "Track guards")
    sbox(s, -2.18, 2.30, FY - .055, FY - .012, 1.425, 1.435, "guard")
    side([(2.30, FY - .012), (2.62, 1.185), (2.62, 1.21), (2.30, FY + .012)], z0, z1, "guard")
    side([(2.62, 1.185), (2.87, 1.075), (2.87, 1.10), (2.62, 1.21)], z0, z1, "guard")
    side([(2.85, 1.08), (3.02, .85), (3.035, .86), (2.87, 1.10)], z0, z1, "guard")
    side([(-2.72, .92), (-2.18, FY - .012), (-2.18, FY + .012), (-2.73, .94)], z0, z1, "guard")
# driver's plate
box(1.95, 2.06, 1.255, 1.36, -.55, -.13, note="Driver's visor")
side([(1.95, 1.36), (2.075, 1.36), (2.03, 1.455), (1.94, 1.455)], -.60, -.08)
cyl((1.95, 1.395, .61), (2.06, 1.395, .61), .165, .125, 8, "cast", "Ball mount of the bow MG")
# roof of the crew compartment
for x0, x1, z0, z1 in ((1.25, 1.75, -.85, -.28), (1.15, 1.66, .38, .95)):
    y = lambda x: RY - (x - .90) * .0725
    side([(x0, y(x0) - .02), (x1, y(x1) - .02), (x1, y(x1) + .025), (x0, y(x0) + .025)], z0, z1, "hatch", "Hatches of driver and radio operator")
    rod((x1 - .07, y(x1) + .035, z0 + .08), (x1 - .07, y(x1) + .035, z1 - .08), .04, "steel")
# engine deck
for x0, x1, z0, z1, mat in ((-1.86, -1.03, -.70, -.26, "grille"), (-1.60, -1.22, -.25, .01, "paint"), (-1.57, -.92, .48, .89, "grille")):
    y = lambda x: 1.62 + (x + .84) * .0163
    side([(x0, y(x0) - .02), (x1, y(x1) - .02), (x1, y(x1) + .022), (x0, y(x0) + .022)], z0, z1, mat, "Hatches of the engine deck")
for x, z in ((-1.70, .72), (-1.70, -.88), (-.55, -1.0)):
    rod((x - .07, 1.655, z), (x + .07, 1.655, z), .03, "steel", "Handles")
# glacis: cowls over the brakes and their hatches, spare links
top = lambda x: .975 + (2.905 - x) * .2712
for s in LR:
    z = s * .68
    side([(2.27, top(2.27) - .02), (2.44, top(2.44) - .02), (2.42, top(2.42) + .04), (2.27, top(2.27) + .075)], z - .075, z + .075, "cast", "Brake cowls")
    side([(2.63, top(2.63) - .02), (2.78, top(2.78) - .02), (2.78, top(2.78) + .02), (2.63, top(2.63) + .02)], z - .115, z + .115, "paint")


def spare(c, along, out, n, wide=.40, step=.12):
    """A row of n spare links with the middle c: along is the direction of the row, out points away from the armour."""
    c, along, out = (np.array(v, float) / (1 if k == 0 else np.linalg.norm(v)) for k, v in enumerate((c, along, out)))
    a, b = c - along * n * step / 2 + out * .03, c + along * n * step / 2 + out * .03
    rod(a, b, wide, "spare", "Spare links", up=out, h=.045)
    for i in range(n):
        q = c + along * step * (i - (n - 1) / 2)
        rod(q + out * .04, q + out * .11, .06, "sparehorn", up=along, h=.045)


spare((2.365, top(2.365), 0), (0, 0, 1), (.262, .965, 0), 7, wide=.36, step=.13)
lower = lambda t: np.array((2.78 + .125 * t, .545 + .43 * t, 0))
spare(lower(.52), (0, 0, 1), (.96, -.279, 0), 9, wide=.38, step=.133)
for s in LR:
    side([(2.78, .60), (2.97, .72), (2.985, .84), (2.87, .93)], min(s * .70, s * .78), max(s * .70, s * .78), "cast", "Towing eyes")
    rod((2.95, .77, s * .66), (2.95, .77, s * .82), .05, "steel")
    rod((2.97, .77, s * .74), (2.93, .58, s * .74), .05, "steel", h=.12)
# headlight on the left track guard, shackles
rod((2.24, FY, -1.06), (2.24, 1.36, -1.06), .045, "paint", "Headlight")
cyl((2.16, 1.41, -1.06), (2.23, 1.41, -1.06), .05, .085, 8, "lamp")
cyl((2.23, 1.41, -1.06), (2.31, 1.41, -1.06), .085, .085, 8, "lamp", lens=1)
box(1.95, 2.27, FY, 1.33, -1.23, -1.12, "tool", "Boxes and shackles")
for z in (-1.33, -1.39):
    rod((1.97, 1.29, z), (2.27, 1.29, z), .035, "steel", h=.10)
# left side: two spare road wheels in their box, axe, cleaning rods, jack handle
box(-.46, .56, FY, 1.42, -1.42, -1.225, "guard", "Box of the spare wheels")
for x in (-.20, .30):
    cyl((x, 1.47, -1.41), (x, 1.47, -1.24), .235, .235, 12, "tyre", "Spare road wheels", flat=1, up=(0, 1, 0))
rod((.85, 1.27, -1.33), (1.32, 1.27, -1.29), .035, "wood", "Axe")
box(.77, .86, FY, 1.29, -1.38, -1.24, "steel")
rod((-1.98, 1.50, -1.215), (-1.03, 1.50, -1.215), .045, "wood", "Rods on the engine compartment")
rod((-1.03, 1.50, -1.215), (-.84, 1.50, -1.215), .08, "steel")
rod((-1.56, 1.265, -1.36), (-.82, 1.265, -1.36), .04, "wood")
rod((1.05, 1.265, -1.20), (1.45, 1.265, -1.12), .04, "steel")
# right side: air pre-cleaner with two pipes to the engine, jack, shovel, tools
cyl((-.38, 1.335, 1.335), (.36, 1.335, 1.335), .095, .095, 8, "filter", "Air pre-cleaner")
cyl((-.38, 1.525, 1.335), (.36, 1.525, 1.335), .095, .095, 8, "filter")
box(-.36, .34, 1.27, 1.59, SW, 1.32, "filter")
for y0, y1 in ((1.31, 1.29), (1.45, 1.36)):
    rod((-.36, y0 + .05, 1.33), (-.58, y1, 1.30), .07, "hose")
    rod((-.56, y1, 1.30), (-.86, y1, 1.27), .07, "hose")
box(.80, .93, FY, 1.44, 1.24, 1.38, "steel", "Jack")
rod((.92, 1.33, 1.31), (1.22, 1.33, 1.31), .12, "tool")
rod((1.22, 1.33, 1.31), (1.34, 1.33, 1.31), .15, "steel")
box(1.40, 1.72, FY, 1.33, 1.03, 1.18, "block", "Jack block")
rod((1.62, 1.27, 1.30), (2.38, 1.27, 1.30), .035, "wood", "Shovel")
box(2.36, 2.58, 1.255, 1.275, 1.21, 1.39, "steel")
rod((1.70, 1.265, 1.40), (2.25, 1.265, 1.40), .035, "steel", "Crowbar")
side([(2.20, FY), (2.58, FY), (2.52, 1.30), (2.26, 1.30)], .97, 1.10, "wood", "Wheel chocks")
rod((-1.98, 1.50, 1.205), (-.90, 1.50, 1.205), .04, "steel", "Crank")
rod((-1.62, 1.265, 1.35), (-1.0, 1.265, 1.35), .04, "steel")
# aerial in its trough on the right side of the engine compartment
rod((-2.02, 1.57, 1.225), (-2.02, 1.66, 1.225), .07, "paint", "Aerial")
rod((-2.02, 1.66, 1.225), (-2.02, 3.55, 1.225), .02, "rod")
# rear plate: silencer of the engine, small one of the generator, spare links, towing cable
XR = lambda y: -2.165 - (FY - y) * .055 * -1
cyl((-2.33, 1.08, -.30), (-2.33, 1.08, .82), .165, .165, 8, "exhaust", "Silencer", flat=1)
rod((-2.36, 1.22, .10), (-2.41, 1.32, .10), .09, "exhaust")
for z in (-.12, .62):
    sbox(1, -2.36, -2.13, .86, .94, z - .07, z + .07, "cast")
cyl((-2.255, .965, -.70), (-2.255, .965, -.35), .085, .085, 8, "exhaust", "Silencer of the generator", flat=1)
for i in range(3):
    c = (-2.155 + .029 * i * 1.0, 1.31 + .125 * i, -.70)
    rod((c[0] - .02, c[1], -.98), (c[0] - .02, c[1], -.43), .105, "spare", "Spare links on the rear plate", up=(-1, 0, 0), h=.05)
    for z in (-.89, -.705, -.52):
        rod((c[0] - .04, c[1], z), (c[0] - .10, c[1], z), .06, "sparehorn", h=.045)
for a, b in (((1.33, -.38), (1.60, .30)), ((1.60, .30), (1.36, 1.02)), ((1.58, -.36), (1.34, .30)), ((1.34, .30), (1.58, 1.02))):
    x = lambda y: -2.20 + (y - FY) * .235
    rod((x(a[0]), a[0], a[1]), (x(b[0]), b[0], b[1]), .05, "cable", "Towing cable")
cyl((-2.14, 1.31, .60), (-2.20, 1.31, .60), .08, .075, 8, "paint", "Cover of the starter crank")
box(-2.32, -2.13, .56, .68, -.09, .09, "cast", "Tow coupling")
rod((-2.29, .60, 0), (-2.29, .44, 0), .06, "steel")
box(-2.20, -2.13, .67, .70, -.37, .37, "steel")
for s in LR:
    cyl((-2.20, .60, s * .62), (-2.20, .60, s * .90), .085, .085, 6, "cast", "Track tensioners")
    side([(-2.14, .52), (-2.05, .52), (-2.05, .82), (-2.14, .82)], min(s * .90, s * .97), max(s * .90, s * .97), "cast")
# suspension: four bogies a side, their stops, brackets of the return rollers
AX = [1.948 - .4886 * i for i in range(8)]
WY = .305
for s in LR:
    for i in range(0, 8, 2):
        m = (AX[i] + AX[i + 1]) / 2
        side([(m - .13, .33), (m + .13, .33), (m + .10, .62), (m - .10, .62)], min(s * HW, s * 1.03), max(s * HW, s * 1.03), "cast", "Bogies")
        rod((AX[i + 1], WY + .005, s * .99), (AX[i], WY + .005, s * .99), .075, "cast", h=.12)
        side([(AX[i + 1] - .02, .39), (m, .37), (m, .46), (AX[i + 1] - .02, .42)], min(s * .95, s * 1.02), max(s * .95, s * 1.02), "steel", "Leaf springs")
        side([(AX[i] - .07, .52), (AX[i] + .07, .52), (AX[i] + .045, .66), (AX[i] - .045, .66)], min(s * HW, s * 1.0), max(s * HW, s * 1.0), "cast", "Bump stops")
    cyl((2.27, .775, s * .92), (2.27, .775, s * 1.0), .255, .22, 8, "cast", "Final drives")
    cyl((2.515, .70, s * .92), (2.515, .70, s * 1.05), .20, .18, 8, "cast")

# ------------------------------------------------------------------ skirts of the hull: 5 mm plates on a rail
SKX = ((-2.32, 1.561, .675), (-1.50, 1.625, .492), (-.51, 1.69, .492), (.52, 1.69, .492), (1.48, 1.63, .492), (2.51, 1.57, .675), (2.84, 1.305, .885))
tank.attachment(PLATES, {"leftPlates": "leftSkirtModel", "rightPlates": "rightSkirtModel"})
for s in LR:
    tank.section("leftPlates" if s < 0 else "rightPlates")
    for i, ((x0, t0, b0), (x1, t1, b1)) in enumerate(zip(SKX, SKX[1:])):
        z = 1.645 + .016 * (i % 2)
        lap, bent = (0, .075) if i == 5 else (.02, 0)  # the first plate is bent in and has its corner cut off
        q = [(x0, b0, z), (x1 + lap, b1, z - bent), (x1 + lap, t1, z - bent), (x0, t0, z)]
        add(P8([(x, y, s * (w + o)) for o in (0, .012) for x, y, w in q], "skirt"), "Skirts of the hull", plate=i)
    for (xa, ya), (xb, yb) in zip(((-2.28, 1.50), (-1.75, 1.555), (2.05, 1.555)), ((-1.75, 1.555), (2.05, 1.555), (2.48, 1.50))):
        rod((xa, ya, s * 1.625), (xb, yb, s * 1.625), .025, "paint", "Rail", h=.045)
    for x in (-1.93, -.86, .22, .69, 1.63):
        w = .94 + max(0, (2.01 - x)) * .24 if x > .9 else SW
        rod((x, 1.57, s * (w - .02)), (x, 1.555, s * 1.62), .035, "paint", h=.02)
        rod((x, 1.25, s * 1.42), (x, 1.13, s * 1.64), .035, "paint", h=.02)

# ------------------------------------------------------------------ turret: its axis lies left of the middle of the tank
tank.section("turretModel")
TZ0 = -.055
B, R = 1.645, 2.272
# x at the lower edge, half width there, x at the upper edge, half width there
RING = [(-1.005, .17, -.885, .14), (-.875, .48, -.80, .28), (-.685, .83, -.625, .53), (.06, 1.02, .07, .725), (.64, .945, .62, .725)]
YT = lambda x: R - max(0, x - .07) * .117
for (x0, w0, u0, v0), (x1, w1, u1, v1) in zip(RING, RING[1:]):
    q = [(x0, B, -w0), (x1, B, -w1), (u1, YT(u1), -v1), (u0, YT(u0), -v0), (x0, B, w0), (x1, B, w1), (u1, YT(u1), v1), (u0, YT(u0), v0)]
    add(P8([(x, y, z + TZ0) for x, y, z in q], "paint"), "Turret", tw=1)
# front: its lower corners are cut off
q = [(.64, B, -.945), (.985, B, -.66), (.91, 2.172, -.715), (.62, YT(.62), -.725)]
add(P8([(x, y, z + TZ0) for x, y, z in q] + [(x, y, -z + TZ0) for x, y, z in q], "paint"), "Turret", tw=1)
cyl((0, 1.60, TZ0), (0, B + .01, TZ0), .85, .85, 16, "hole", "Turret ring")
CX, CZ = -.51, -.065
cyl((CX, R - .02, CZ), (CX, 2.315, CZ), .43, .43, 16, "cast", "Commander's cupola")
cyl((CX, 2.315, CZ), (CX, 2.49, CZ), .385, .345, 12, "cupola")
cyl((CX, 2.49, CZ), (CX, 2.535, CZ), .335, .325, 12, "cast")
for i in range(5):
    t = np.radians(i * 72)
    d = np.array((np.cos(t), 0, np.sin(t)))
    rod(np.array((CX, 2.405, CZ)) + d * .30, np.array((CX, 2.405, CZ)) + d * .395, .14, "periscope", "Vision blocks", h=.10)
cyl((.36, 2.20, .25 + TZ0 + .055), (.36, 2.275, .25), .135, .135, 8, "paint", "Ventilator", flat=1)
cyl((-.05, R - .01, -.53), (-.05, 2.292, -.53), .115, .105, 8, "paint", "Cover of the signal port", flat=1)
for s in LR:
    # doors in both sides, two leaves each
    n = np.array((.23, .43, s * .87))
    n /= np.linalg.norm(n)
    for x0, x1 in ((-.55, -.29), (-.27, .0)):
        w = lambda x, y: (.83 + (x + .685) * .255) - (y - B) * (.48 - (x + .685) * .02)
        q = [(x, y, s * (w(x, y) + o) + TZ0) for o in (-.02, .035) for x, y in ((x0, 1.79), (x1, 1.79), (x1, 2.15), (x0, 2.15))]
        add(P8(q, "door"), "Side doors")
    a = np.array((-.53, 2.285, s * .57 + TZ0))
    rod(a + (.18, .02, s * .035), a + (.42, .02, s * .095), .025, "steel", "Handles")
    # hooks for lifting
    rod((.80, 2.17, s * .70 + TZ0), (.90, 2.21, s * .70 + TZ0), .035, "steel", "Lifting hooks", h=.09)
# baggage bin
for y0, y1, o, mat in ((1.75, 2.255, 0, "bin"), (2.255, 2.28, .012, "binlid")):
    # rounded at the back, where the skirts run around it
    for (xa, wa, ya), (xb, wb, yb) in zip(((-1.45, .20, -.055), (-1.24, .52, -.035)), ((-1.24, .52, -.035), (-.86, .52, 0))):
        xa -= o if xa < -1.3 else 0
        low = 0 if y0 < 2 else 1
        q = [(xa, y0 + ya * low, wa + o), (xb, y0 + yb * low, wb + o), (xb, y1 + yb, wb + o), (xa, y1 + ya, wa + o)]
        add(P8([(x, y, TZ0 - z) for x, y, z in q] + [(x, y, TZ0 + z) for x, y, z in q], mat), "Baggage bin")
# skirts of the turret: 8 mm plates, open at the front
SKT = [(1.03, 1.00), (.015, 1.30), (-.74, 1.085), (-1.04, .89), (-1.29, .60), (-1.44, .30), (-1.495, .0)]
ytop = lambda x: 2.225 - max(0, x - .015) * .098
for s in LR:
    for i, ((xa, wa), (xb, wb)) in enumerate(zip(SKT, SKT[1:])):
        o = [(xb, s * wb + TZ0), (xa, s * wa + TZ0), (xa, s * (wa + .018) + TZ0), (xb - (.018 if i > 3 else 0), s * (wb + (.018 if i < 5 else 0)) + TZ0)]
        o = o if s > 0 else [o[3], o[2], o[1], o[0]]
        add(P8([(o[0][0], 1.74, o[0][1]), (o[1][0], 1.74, o[1][1]), (o[1][0], ytop(xa), o[1][1]), (o[0][0], ytop(xb), o[0][1]),
                (o[3][0], 1.74, o[3][1]), (o[2][0], 1.74, o[2][1]), (o[2][0], ytop(xa), o[2][1]), (o[3][0], ytop(xb), o[3][1])], "tskirt"), "Skirts of the turret", seg=i, side_=s)
    # the plate bent in towards the mantlet
    add(P8([(x, y, s * z + TZ0) for x, y, z in ((1.03, 1.74, 1.0), (1.13, 1.74, .66), (1.05, 2.0, .80), (1.03, 2.125, 1.0),
                                                (1.045, 1.74, 1.005), (1.145, 1.74, .665), (1.065, 2.0, .805), (1.045, 2.125, 1.005))], "tskirt"), seg=9, side_=s)
    for x, z0, z1 in ((-.52, .52, 1.13), (.24, .68, 1.22), (.62, .69, 1.10)):
        k = -.18 if x < 0 else .10 if x < .5 else .16
        rod((x, YT(x) + .012, s * z0 + TZ0), (x + k, 2.17, s * z1 + TZ0), .055, "paint", "Holders of the skirts", h=.02)

tank.section("turretDoorCloseModel")
cyl((CX, 2.535, CZ), (CX, 2.565, CZ), .265, .25, 12, "lid", "Hatch covers, closed", flat=1)
rod((CX - .08, 2.58, CZ + .1), (CX + .08, 2.58, CZ + .1), .025, "steel")
tank.section("turretDoorOpenModel")
cyl((CX - .02, 2.80, CZ - .34), (CX - .02, 2.80, CZ - .37), .25, .265, 12, "lid", "Hatch covers, open", flat=1)
box(CX - .20, CX + .20, 2.531, 2.541, CZ - .20, CZ + .20, "hole")
# ------------------------------------------------------------------ gun
TX, TY = .80, 1.965  # trunnions
tank.section("barrelModel")
GZ = TZ0
# rounded mantlet, wider than the housing of the gun
for y0, y1, xa, xb in ((-.235, -.09, 1.0, 1.055), (-.09, .09, 1.055, 1.055), (.09, .20, 1.055, 1.0)):
    side([(.88, TY + y0), (xa, TY + y0), (xb, TY + y1), (.88, TY + y1)], -.375, .375, "mantlet", "Mantlet")
side([(1.0, TY - .13), (1.42, TY - .13), (1.42, TY + .135), (1.0, TY + .135)], GZ - .16, GZ + .16, "cast", "Housing of the recoil brakes")
for s in LR:
    q = [(1.0, TY + y, GZ + s * z) for y, z in ((-.13, .16), (.135, .16), (.075, .245), (-.07, .245))]
    add(P8(q + [(1.42, y, z) for _, y, z in q], "cast"))
cyl((1.40, TY, GZ), (1.945, TY, GZ), .115, .115, 8, "paint", "Sleeve")
cyl((1.945, TY, GZ), (1.98, TY, GZ), .115, .09, 8, "paint")
cyl((1.0, TY + .005, .25), (1.09, TY + .005, .25), .055, .05, 6, "cast", "Coaxial MG 34")
rod((1.05, TY + .005, .25), (1.28, TY + .005, .25), .055, "gun")
rod((1.28, TY + .005, .25), (1.40, TY + .005, .25), .035, "gun")
tank.section("animBarrelModel")
cyl((1.93, TY, GZ), (2.75, TY, GZ), .076, .071, 8, "barrel", "7.5 cm KwK 40 L/48")
cyl((2.75, TY, GZ), (3.58, TY, GZ), .071, .066, 8, "barrel")
cyl((3.58, TY, GZ), (3.76, TY, GZ), .073, .073, 8, "brake", "Muzzle brake")
cyl((3.76, TY, GZ), (3.86, TY, GZ), .073, .130, 8, "brake")
cyl((3.86, TY, GZ), (3.885, TY, GZ), .130, .125, 8, "brake")
cyl((3.955, TY, GZ), (4.0, TY, GZ), .11, .108, 8, "brake")
cyl((4.0, TY, GZ), (4.075, TY, GZ), .108, .105, 8, "brake")
cyl((4.075, TY, GZ), (4.098, TY, GZ), .105, .06, 8, "brake")
for t in LR:
    side([(3.87, TY + t * .085 - .02), (3.97, TY + t * .085 - .02), (3.97, TY + t * .085 + .02), (3.87, TY + t * .085 + .02)], GZ - .06, GZ + .06, "brake")
box(3.86, 4.0, TY - .07, TY + .07, GZ - .012, GZ + .012, "hole")
# ------------------------------------------------------------------ bow machine gun
tank.section("gunModel")
MG = np.array((2.02, 1.395, .61))
cyl(MG - (.02, 0, 0), MG + (.085, 0, 0), .105, .06, 8, "cast", "Ball")
rod(MG + (.08, 0, 0), MG + (.28, 0, 0), .055, "gun", "MG 34")
rod(MG + (.28, 0, 0), MG + (.36, 0, 0), .035, "gun")
# ------------------------------------------------------------------ running gear
SP, ID = (2.515, .70), (-2.196, .58)
ROLLERS = [(1.64, .92), (.67, .905), (-.31, .895), (-1.29, .865)]


def wheels(s):
    def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
        cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

    for x in AX:
        w((x, WY), 1.225, 1.315, .235, .235, 12, "tyre", "Road wheels")
        w((x, WY), 1.095, 1.185, .235, .235, 8, "drum")
        w((x, WY), 1.315, 1.335, .085, .06, 6, "hub")
    for c in ROLLERS:
        w(c, 1.22, 1.285, .121, .121, 8, "roller", "Return rollers", only=FOUR)
        w(c, 1.12, 1.185, .121, .121, 6, "roller", only=FOUR)
        w(c, .92, 1.12, .045, .045, 4, "dark", only=FOUR)
    w(SP, 1.27, 1.335, .335, .335, 12, "sprocket", "Sprocket")
    w(SP, 1.06, 1.12, .335, .335, 12, "sprocket")
    w(SP, 1.12, 1.27, .23, .23, 8, "dark")
    w(SP, 1.335, 1.36, .17, .12, 8, "hub2")
    w(ID, 1.225, 1.29, .323, .323, 12, "idler", "Idler")
    w(ID, 1.10, 1.165, .323, .323, 12, "idler")
    w(ID, .95, 1.30, .075, .065, 6, "hub")


FOUR = None  # the Ausf. J gives the return rollers to its early state
tank.section("rightTrackWheelModels")
wheels(1)
tank.section("leftTrackWheelModels")
wheels(-1)
# ------------------------------------------------------------------ track link, left side: inwards is +z, the wheels are at -y (see Model.links)
tank.section("fancyTrackModel")


def link(corners, mat, note=""):
    add(Part(corners, mat, 1), note)


w = 3.2
link([(-.90, -.5, -w), (.90, -.5, -w), (.74, .25, -w), (-.74, .25, -w), (-.90, -.5, w), (.90, -.5, w), (.74, .25, w), (-.74, .25, w)], "link", "Track link: plate, bar that grips the ground, guide horn")
link([(-.42, .25, -w + .3), (.42, .25, -w + .3), (.26, .70, -w + .5), (-.26, .70, -w + .5), (-.42, .25, w - .3), (.42, .25, w - .3), (.26, .70, w - .5), (-.26, .70, w - .5)], "linkbar")
link([(-.22, -1.95, -.16), (.22, -1.95, -.16), (.55, -.45, -.32), (-.55, -.45, -.32), (-.22, -1.95, .16), (.22, -1.95, .16), (.55, -.45, .32), (-.55, -.45, .32)], "horn")
# ------------------------------------------------------------------ track path
TZ = 1.206
TH = .031


def path(rollers):
    """Path of the track over the given return rollers, from front to rear."""
    pts = []

    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    gy = WY - .235 - TH
    g0, g1 = (AX[0] + .08, gy), (AX[-1] - .08, gy)
    up = [(x, y + .121 + TH) for x, y in rollers]
    r, i = .355, .323 + TH
    pts += arc(SP, r, tan(SP, r, up[0], -1) % 360, (tan(SP, r, g0, 1) + 180) % 360 - 180, 10)
    pts += [g0, g1]
    pts += arc(ID, i, tan(ID, i, g1, -1) % 360 - 360, tan(ID, i, up[-1], 1) % 360 - 360, 11)
    for a, b in zip(up[::-1], up[-2::-1]):
        sag = .014 * (b[0] - a[0]) ** 2
        pts += [a] + [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t - sag * 4 * t * (1 - t)) for t in (.25, .5, .75)]
    return pts + [up[0]]


TR = path(ROLLERS)
parts = tank.parts()


def links():
    return tank.links(TR, PITCH, TZ)


if __name__ == "__main__":
    tank.report(ignore=("rod",))
    P = np.array(TR + TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(links()) / len(sec["fancyTrackModel"]) / 2, 1))
