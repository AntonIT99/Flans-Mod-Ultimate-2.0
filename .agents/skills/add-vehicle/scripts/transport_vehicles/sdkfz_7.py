"""Sd.Kfz. 7, mittlerer Zugkraftwagen 8 t (KM m 11), in metres: x forward, y above the ground, z to the right. 6.85 m long, 2.40 m wide, 2.62 m high with the top up.

The shape was checked against the half-tracks of two games and the published dimensions. Run this file to print the number of boxes, the size and the track.
"""
import numpy as np

from truck_parts import LR, Truck
from truck_paint import A, PX, TruckPainter, bolts, cross, fbm, lines, mix  # noqa: I001
from vehicle_kit import Part

car = Truck(cabin=(.9, 1.5, 0), rear_wheels=False)
box, side, rod, cyl, sbox, both, prism, sheet, sheets, U, G = car.box, car.side, car.rod, car.cyl, car.sbox, car.both, car.prism, car.sheet, car.sheets, car.U, car.G
FX, R = 2.63, .49  # tyres 9.75-20
CLOSED = ("winter",)  # schemes with the top up
OPEN = ("grey", "africa", "tricolour")
FLAT = ("africa",)  # windscreen folded onto the bonnet
UP = ("grey", "tricolour", "winter")
HOOK = (-3.40, .68, 0)

# ------------------------------------------------------------------ frame and what hangs on it
both(-3.20, 3.20, .70, .90, .46, .54, "dark", "Frame")
for x in (-3.18, -1.45, .25, 2.95):
    box(x, x + .08, .72, .88, -.46, .46, "dark")
box(-3.28, -3.18, .52, .90, -.42, .42, "paint", "Rear cross beam")
box(-2.90, -2.20, .48, .72, -.34, .34, "dark", "Winch")
cyl((-3.285, .62, .30), (-3.18, .62, .30), .07, .07, 6, "steel", "Guide rollers of the winch rope")
box(-1.10, -.10, .55, .90, -.42, .42, "dark", "Fuel tank")
box(.55, 1.45, .48, .95, -.30, .30, "dark", "Gearbox and steering gear")
box(1.60, 2.75, .62, 1.0, -.24, .24, "dark", "Engine")
rod((FX, .47, -.86), (FX, .47, .86), .10, "dark", "Front axle")
rod((FX + .10, .62, -.60), (FX + .10, .74, 0), .08, "dark", "Leaf spring", h=.06)
rod((FX + .10, .74, 0), (FX + .10, .62, .60), .08, "dark", h=.06)
for s in LR:
    rod((1.75, .62, s * .28), (FX, .48, s * .62), .06, "dark", "Struts of the front axle")
cyl((.10, .62, .52), (1.05, .62, .52), .10, .10, 6, "exhaust", "Silencer")
rod((.10, .62, .52), (-.55, .60, .56), .05, "exhaust", flame=1)

# ------------------------------------------------------------------ front: bumper, grille, bonnet, mudguards
box(3.24, 3.30, .72, .90, -1.16, 1.16, "paint", "Bumper")
box(3.30, 3.40, .74, .78, -.10, .10, "steel", "Towing jaw in front")
box(3.30, 3.40, .86, .90, -.10, .10, "steel")
rod((3.36, .70, 0), (3.36, .94, 0), .03, "steel", up=(1, 0, 0))
for s in LR:
    rod((3.27, .90, s * 1.10), (3.27, 1.36, s * 1.12), .018, "steel", "Width indicators", up=(0, 0, 1))
    box(3.25, 3.29, 1.36, 1.40, s * 1.12 - .02, s * 1.12 + .02, "ball")
prism([(2.93, .96, -.31), (2.93, .96, .31), (2.88, 1.63, .31), (2.88, 1.63, -.31)], [(2.86, .96, -.31), (2.86, .96, .31), (2.81, 1.63, .31), (2.81, 1.63, -.31)], "grille", "Grille")
for s in LR:
    prism([(2.95, .93, s * .31), (2.95, .93, s * .37), (2.895, 1.69, s * .37), (2.895, 1.69, s * .31)], [(2.85, .93, s * .31), (2.85, .93, s * .37), (2.80, 1.69, s * .37), (2.80, 1.69, s * .31)], note="Surround of the grille")
side([(2.79, 1.63), (2.90, 1.63), (2.89, 1.70), (2.79, 1.71)], -.31, .31, note="Surround of the grille")
side([(2.86, .93), (2.95, .93), (2.95, .97), (2.86, .97)], -.31, .31, note="Surround of the grille")
# the bonnet is a wedge that reaches the full width of the body at the cowl
X0, X1, W0, W1, Y0, Y1 = 1.50, 2.83, .88, .36, 1.80, 1.69
prism([(X0, .96, -W0), (X0, .96, W0), (X0, Y0 - .13, W0), (X0, Y0 - .13, -W0)], [(X1, .96, -W1), (X1, .96, W1), (X1, Y1 - .11, W1), (X1, Y1 - .11, -W1)], "bonnet", "Bonnet with its louvres")
prism([(X0, Y0 - .13, -W0), (X0, Y0 - .13, W0), (X0, Y0, W0 - .09), (X0, Y0, -W0 + .09)], [(X1, Y1 - .11, -W1), (X1, Y1 - .11, W1), (X1, Y1, W1 - .05), (X1, Y1, -W1 + .05)], "bonnet")
prism([(X0, Y0, -W0 + .09), (X0, Y0, W0 - .09), (X0, Y0 + .03, .30), (X0, Y0 + .03, -.30)], [(X1, Y1, -W1 + .05), (X1, Y1, W1 - .05), (X1, Y1 + .02, .12), (X1, Y1 + .02, -.12)], "bonnet")
cyl((2.78, 1.70, 0), (2.78, 1.755, 0), .045, .045, 6, "steel", "Cap of the radiator")
# cowl between the bonnet and the windscreen
sheets([(1.20, 1.05, 1.0), (X0, .98, W0), (X0, Y0 - .13, W0), (1.20, 1.76, 1.0)], .03, "paint", "Cowl", inside=(1.3, 1.4, 0))
sheets([(1.20, 1.76, 1.0), (X0, Y0 - .13, W0), (X0, Y0, W0 - .09), (1.20, 1.87, .93)], .03, "paint", "Cowl", inside=(1.3, 1.4, 0))
sheet([(1.20, 1.87, -.93), (1.20, 1.87, .93), (X0, Y0 + .005, W0 - .09), (X0, Y0 + .005, -W0 + .09)], .03, "paint", "Cowl", inside=(1.3, 1.4, 0))
both(1.52, 3.22, .93, .96, .30, .86, "guard", "Plates beside the engine")
ARCH = [(1.86, .74), (1.98, .97), (2.20, 1.13), (2.50, 1.20), (2.80, 1.19), (3.06, 1.08), (3.24, .92)]
car.strip(ARCH, .84, 1.12, .025, "guard", "Front mudguards")
for (x0, y0), (x1, y1) in zip(ARCH, ARCH[1:]):  # rounded shoulder
    sheets([(x0, y0, 1.115), (x1, y1, 1.115), (x1, y1 - .06, 1.185), (x0, y0 - .06, 1.185)], .02, "guard", inside=((x0 + x1) / 2, .5, 1.0))
for (x0, y0), (x1, y1) in zip(ARCH[1:-1], ARCH[2:]):  # inner side of the mudguards
    for s in LR:
        side([(x0, .95), (x1, .95), (x1, y1 - .02), (x0, y0 - .02)] if min(y0, y1) > .97 else [(x0, .93), (x1, .90), (x1, max(y1 - .02, .91)), (x0, y0 - .02)], min(s * .84, s * .86), max(s * .84, s * .86), "guard")
for s in LR:
    car.lamp((3.02, 1.10, s * .56), .11, .16)
    rod((2.94, .95, s * .56), (2.94, 1.03, s * .56), .035, "steel", up=(1, 0, 0))
car.notek((3.04, 1.24, -.98))

# ------------------------------------------------------------------ mudguards over the tracks
both(-3.05, 1.55, 1.15, 1.18, .62, 1.18, "guard", "Track guards")
both(-3.05, 1.55, 1.08, 1.15, 1.165, 1.185, "guard")
sheets([(-3.38, .97, .62), (-3.38, .97, 1.18), (-3.05, 1.18, 1.18), (-3.05, 1.18, .62)], .025, "guard", "Track guards", inside=(-3.0, .8, .9))
sheets([(1.55, 1.18, .62), (1.55, 1.18, 1.18), (1.84, .78, 1.18), (1.84, .78, .62)], .025, "guard", inside=(1.3, .8, .9))

# ------------------------------------------------------------------ body: floor, three rows of seats, closed compartment behind
box(-1.84, .66, 1.18, 1.22, -1.03, 1.03, "floor", "Floor")
box(.66, 1.46, 1.05, 1.09, -.95, .95, "floor", "Floor in front of the driver")
box(.64, .67, 1.05, 1.20, -.95, .95, "inside")
side([(1.44, 1.05), (1.48, 1.05), (1.48, 1.78), (1.44, 1.78)], -.85, .85, "inside", "Bulkhead of the engine")
side([(1.20, 1.60), (1.44, 1.52), (1.44, 1.78), (1.20, 1.84)], -.90, .90, "inside", "Dashboard")
box(1.185, 1.205, 1.66, 1.78, -.26, .26, "dial", "Instruments")
ROWS = (.30, -.82, -1.84)  # backs of the three rows
for i, x in enumerate(ROWS):
    top = 1.96
    if i < 2:
        box(x - .10, x, 1.22, top, -1.02, 1.02, "paint", "Backs of the seats")
    box(x, x + .50, 1.22, 1.43, -1.01, 1.01, "paint", "Boxes under the seats", lid=1)
    side([(x + .02, 1.43), (x + .54, 1.43), (x + .54, 1.56), (x + .02, 1.53)], -1.0, 1.0, "leather", "Seats")
    side([(x, 1.60), (x + .09, 1.60), (x + .07, 1.94), (x, 1.94)], -1.0, 1.0, "leather")
    for s in LR:  # side pieces with their grab handles
        sbox(s, x - (.10 if i < 2 else 0), x + .26, 1.43, top, 1.02, 1.05, "paint", "Side pieces of the seats")
        rod((x + .18, 1.50, s * 1.09), (x + .18, 1.86, s * 1.09), .022, "steel", "Grab handles", up=(0, 0, 1))
        for y in (1.50, 1.86):
            rod((x + .18, y, s * 1.05), (x + .18, y, s * 1.10), .022, "steel")
# rifles of the crew behind the first row
for z in (-.55, -.35, .35, .55):
    rod((.17, 1.28, z), (.17, 1.62, z), .055, "wood", "Rifles in their clips", up=(0, 0, 1))
    rod((.17, 1.62, z), (.17, 2.14, z), .025, "gun", up=(0, 0, 1))
car.steering_wheel((.93, 1.80, -.50), .23, (1.30, 1.40, -.50))
rod((1.10, 1.09, -.12), (1.00, 1.56, -.14), .022, "steel", "Gear levers")
rod((1.16, 1.09, -.02), (1.08, 1.44, -.03), .022, "steel")
box(.98, 1.02, 1.56, 1.60, -.16, -.12, "rubber")
for z in (-.62, -.50, -.34):
    box(1.38, 1.40, 1.14, 1.25, z - .035, z + .035, "rubber", "Pedals")
# closed compartment for ammunition and tools
Z = 1.06
both(-3.20, -1.84, 1.18, 1.82, Z - .03, Z, "paint", "Ammunition compartment", doors=1)
box(-1.88, -1.84, 1.22, 1.97, -1.03, 1.03, "paint", "Backs of the seats")
for s in LR:
    sheet([(-3.20, 1.05, s * Z), (-3.20, 1.82, s * Z), (-3.37, 1.82, s * (Z - .14)), (-3.30, 1.05, s * (Z - .14))], .03, "paint", "Ammunition compartment", inside=(-2.6, 1.4, 0))
    for x in (-2.93, -2.46):
        sbox(s, x, x + .03, 1.42, 1.56, Z, Z + .03, "steel", "Handles of the compartment")
sheet([(-3.37, 1.40, -Z + .14), (-3.37, 1.40, Z - .14), (-3.39, 1.82, Z - .14), (-3.39, 1.82, -Z + .14)], .03, "paint", "Rear doors", inside=(-2.6, 1.4, 0), doors=2)
sheet([(-3.25, .98, -Z + .14), (-3.25, .98, Z - .14), (-3.37, 1.40, Z - .14), (-3.37, 1.40, -Z + .14)], .03, "paint", "Rear doors", inside=(-2.6, 1.4, 0))
box(-3.38, -1.84, 1.81, 1.845, -Z + .01, Z - .01, "paint", "Roof of the compartment", slats=1)
for z in (-.03, .03):
    box(-3.43, -3.385, 1.52, 1.66, z - .012, z + .012, "steel", "Handles of the compartment")
# rails on the roof
RAIL = [(-1.95, .98), (-3.30, .98), (-3.30, -.98), (-1.95, -.98)]
for y in (2.02, 2.18):
    for (x0, z0), (x1, z1) in zip(RAIL, RAIL[1:]):
        rod((x0, y, z0), (x1, y, z1), .022, "steel", "Rails on the roof")
for s in LR:
    for x in (-1.95, -2.62, -3.30):
        rod((x, 1.84, s * .98), (x, 2.19, s * .98), .024, "steel", up=(0, 0, 1))
    rod((-3.30, 1.84, s * .34), (-3.30, 2.19, s * .34), .024, "steel", up=(0, 0, 1))
box(-2.45, -2.02, 1.845, 2.05, -.92, -.30, "crate", "Boxes on the roof")
box(-2.45, -2.02, 1.845, 2.05, -.24, .38, "crate")
car.can((-2.25, 1.845, .56), True)
car.can((-2.25, 1.845, .75), True)
# rear
box(-3.42, -3.395, 1.16, 1.3475, -.86, -.485, "plate", "Number plates", rows=2)
box(-3.42, -3.37, 1.18, 1.28, .62, .76, "tail", "Rear lights")
box(-3.42, -3.37, 1.18, 1.28, -.42, -.30, "tail")
car.tow_hook(HOOK)
box(3.30, 3.312, .75, .875, .16, .7225, "plate", "Number plates", rows=1)
# tools on the guards
car.shovel((-1.70, 1.30, 1.085), .95, 1)
car.pick((-1.70, 1.30, -1.085), .85)
rod((-.60, 1.21, 1.12), (.45, 1.21, 1.12), .035, "steel", "Crowbar")

# ------------------------------------------------------------------ windscreen in two panes, upright or folded onto the bonnet
for only, lo, hi in ((UP, (1.24, 1.89), (1.10, 2.40)), (FLAT, (1.27, 1.90), (1.79, 1.86))):
    extra = dict(only=only)
    for (x, y) in (lo, hi):
        rod((x, y, -.94), (x, y, .94), .035, "paint", "Windscreen", **extra)
    for z in (-.925, 0, .925):
        rod((*lo, z), (*hi, z), .035, "paint", up=(0, 0, 1), **extra)
    for s in LR:
        sheet([(*lo, s * .02), (*lo, s * .91), (*hi, s * .91), (*hi, s * .02)], .012, "glass", "Windscreen", inside=(-.5, .2, 0) if only is FLAT else (0, 1.5, 0), **extra)
for s in LR:
    rod((1.13, 2.34, s * .40), (1.20, 2.06, s * .25), .014, "rubber", "Wipers", only=UP)
    rod((1.24, 1.80, s * 1.0), (1.30, 1.96, s * 1.12), .016, "steel", "Mirrors")
    cyl((1.295, 2.0, s * 1.13), (1.31, 2.0, s * 1.13), .075, .075, 8, "mirror")

# ------------------------------------------------------------------ top of canvas on four bows
up = dict(only=CLOSED)
ROOF = [(1.10, 2.43), (.22, 2.57), (-.85, 2.60), (-1.86, 2.57), (-3.34, 2.46)]
SHOULDER = .11
for (x0, y0), (x1, y1) in zip(ROOF, ROOF[1:]):
    sheet([(x0, y0, -.86), (x0, y0, .86), (x1, y1, .86), (x1, y1, -.86)], .022, "canvas", "Top", inside=(-1, 1.5, 0), cloth="top", **up)
    for s in LR:
        sheet([(x0, y0, s * .86), (x0, y0 - SHOULDER, s * 1.04), (x1, y1 - SHOULDER, s * 1.04), (x1, y1, s * .86)], .022, "canvas", inside=(-1, 1.5, 0), cloth="top", **up)
for s in LR:
    sheet([(-3.34, 1.84, s * 1.05), (-1.86, 1.84, s * 1.05), (-1.86, 2.57 - SHOULDER, s * 1.04), (-3.34, 2.46 - SHOULDER, s * 1.04)], .022, "canvas", inside=(-1, 1.5, 0), cloth="side", **up)
    for (x0, y0), (x1, y1) in zip(ROOF[:3], ROOF[1:4]):  # valance above the open sides
        sheet([(x1, y1 - .28, s * 1.045), (x0, y0 - .28, s * 1.045), (x0, y0 - SHOULDER, s * 1.04), (x1, y1 - SHOULDER, s * 1.04)], .018, "canvas", inside=(-1, 1.5, 0), cloth="side", **up)
    for x in ROWS:
        y = np.interp(x - .06, [v[0] for v in ROOF][::-1], [v[1] for v in ROOF][::-1]) - .03
        rod((x - .06, 1.45, s * 1.03), (x - .06, y - SHOULDER, s * 1.01), .028, "steel", "Bows of the top", up=(1, 0, 0), **up)
        rod((x - .06, y - SHOULDER, s * 1.01), (x - .06, y, s * .84), .028, "steel", up=(1, 0, 0), **up)
for x in ROWS:
    y = np.interp(x - .06, [v[0] for v in ROOF][::-1], [v[1] for v in ROOF][::-1]) - .03
    rod((x - .06, y, -.84), (x - .06, y, .84), .028, "steel", up=(1, 0, 0), **up)
sheet([(-3.35, 1.84, -1.03), (-3.35, 1.84, 1.03), (-3.34, 2.35, 1.03), (-3.34, 2.35, -1.03)], .022, "canvas", "Top", inside=(-1, 1.5, 0), cloth="rear", **up)
sheet([(-3.34, 2.35, -1.03), (-3.34, 2.35, 1.03), (-3.34, 2.455, .86), (-3.34, 2.455, -.86)], .022, "canvas", inside=(-1, 1.5, 0), cloth="rear", **up)
down = dict(only=OPEN)
for x0, x1, y0, y1, w in ((-3.20, -2.62, 1.845, 1.93, .90), (-3.14, -2.68, 1.93, 2.01, .86), (-3.06, -2.76, 2.01, 2.07, .80)):
    box(x0, x1, y0, y1, -w, w, "canvas", "Top, folded", fold=1, **down)
for z in (-.5, .5):
    box(-3.08, -2.74, 2.07, 2.08, z - .025, z + .025, "strap", **down)

# ------------------------------------------------------------------ steered wheels
for s in LR:
    car.wheel(1, s, (FX, R, .99), [(.875, 1.085, R, R, 12, "tyre", {"tread": 1}), (1.085, 1.115, R, R * .82, 12, "tyre"), (.875, .85, R, R * .82, 12, "tyre"), (1.10, 1.12, .30, .28, 10, "rim"),
                                   (1.12, 1.165, .13, .10, 8, "hub")])

# ------------------------------------------------------------------ running gear: overlapping road wheels, drive sprocket in front, idler behind
WY, WR = .435, .35
SP, ID = (1.17, .66), (-2.53, .50)
WHEELS = (.395, -.09, -.575, -1.06, -1.53, -2.005)
TZ, PITCH = .90, 2.24  # middle of the track, length of a link in units: 140 mm


def wheels(s):
    def w(c, z0, z1, r0, r1, n, mat, note=None):
        cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note)

    for i, x in enumerate(WHEELS):
        c = (x, WY)
        if i % 2 == 0:
            w(c, 1.015, 1.06, WR, WR, 12, "road", "Outer road wheels")
            w(c, .74, .785, WR, WR, 8, "road")
            w(c, 1.06, 1.085, .10, .075, 6, "hub")
        else:
            w(c, .955, 1.0, WR, WR, 12, "road", "Inner road wheels")
            w(c, .80, .845, WR, WR, 8, "road")
            w(c, 1.0, 1.02, .08, .06, 6, "hub")
        w(c, .56, 1.01, .045, .045, 4, "dark")
    for z0, z1 in ((.985, 1.015), (.785, .815)):
        w(SP, z0, z1, .31, .31, 12, "sprocket", "Sprocket")
    w(SP, 1.015, 1.06, .21, .15, 8, "hub")
    w(SP, .56, .985, .17, .17, 6, "dark")
    for t in np.radians(np.arange(0, 360, 45)):  # rollers that take the links along
        x, y = SP[0] + .305 * np.cos(t), SP[1] + .305 * np.sin(t)
        rod((x, y, s * .79), (x, y, s * 1.01), .05, "steel", "Rollers of the sprocket", cen=np.array((SP[0] * U, SP[1] * U + G, s * TZ * U)), axis=np.array((0, 0, 1.)), rad=.34 * U)
    w(ID, 1.005, 1.05, .32, .32, 12, "road", "Idler")
    w(ID, .75, .795, .32, .32, 8, "road")
    w(ID, 1.05, 1.07, .09, .07, 6, "hub")
    w(ID, .56, 1.0, .05, .05, 4, "dark")


car.section("rightTrackWheelModels")
wheels(1)
car.section("leftTrackWheelModels")
wheels(-1)

# ------------------------------------------------------------------ track link Zpw 51/360/140, left side: inwards is +z, the wheels are at -y (see Model.links)
car.section("fancyTrackModel")


def slab(x0, x1, y0, y1, z, mat, note="", taper=0.):
    car.add(Part([(-x0, y0, -z), (x0, y0, -z), (x1, y1, -z + taper), (-x1, y1, -z + taper), (-x0, y0, z), (x0, y0, z), (x1, y1, z - taper), (-x1, y1, z - taper)], mat, 1), note)


slab(.98, .86, -.45, .25, 2.88, "link", "Track link: body, rubber pad that rests on the ground, guide horn, hinge")
slab(.66, .56, .25, .90, 2.2, "pad", taper=.14)
slab(.20, .45, -1.55, -.45, .30, "horn")
car.add(Part([(.86, -.35, -1.9), (1.36, -.35, -1.9), (1.36, .12, -1.9), (.86, .12, -1.9), (.86, -.35, 1.9), (1.36, -.35, 1.9), (1.36, .12, 1.9), (.86, .12, 1.9)], "hinge", 1), "")
TH = .45 / U


def path():
    """Slack track: from the sprocket down to the ground, round the idler and back over the road wheels."""
    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    gy, top = WY - WR - TH, WY + WR + TH
    g0, g1 = (WHEELS[0] + .05, gy), (WHEELS[-1] - .05, gy)
    t0, t1 = (.34, top + .006), (-2.05, top)  # the upper run lies on the wheels
    r, i = .335 + TH, .32 + TH
    pts = arc(SP, r, tan(SP, r, t0, -1) % 360, (tan(SP, r, g0, 1) + 180) % 360 - 180, 12) + [g0, g1]
    pts += arc(ID, i, tan(ID, i, g1, -1) % 360 - 360, tan(ID, i, t1, 1) % 360 - 360, 11)
    return pts + [t1, (-1.78, top - .007), (-1.53, top), (-1.30, top - .007), (-1.06, top), (-.82, top - .007), (-.575, top), (-.33, top - .007), (-.09, top), (.15, top - .007), t0]


TR = path()


def links():
    return car.links(TR, PITCH, TZ)


SCHEMES = {
    "grey": dict(paint="grey", inner="grey", tarpaulin="field"),
    "africa": dict(paint="africa41", inner="tropen", tarpaulin="tan", amount=.55),
    "tricolour": dict(paint="stripes", inner="yellow", tarpaulin="field"),
    "winter": dict(paint="grey_winter", inner="grey", tarpaulin="field"),
}


class Paint(TruckPainter):
    wheel_holes = 6

    def track(self, f):
        C, X, e, mt = self.iron(f.X, f.grain, (82, 75, 68)), f.X, f.e, f.part.mat
        if mt == "pad":
            C = self.rubber(f) * .86
            C = mix(C, self.dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * self.amount * .8)
            return mix(C, C * 1.35, (e < PX) * .7) if f.ny > .8 else C * .8
        C = mix(C, self.dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * self.amount * .8)
        if mt == "horn":
            return mix(C, (150, 148, 144), np.clip(-X[..., 1] - .9, 0, 1) * .6)
        if f.ny < -.8 and mt == "link":  # the side the wheels run on, with the openings for the teeth
            C = mix(C, C * .42, ((np.abs(X[..., 0]) < .42) & (np.abs(np.abs(X[..., 2]) - 1.05) < .42)) * .9)
            return mix(C, (132, 128, 122), (np.abs(np.abs(X[..., 2]) - 2.1) < .40) * .35)
        return C * .8

    def wheel(self, C, f):
        part, mt, r, th = f.part, f.part.mat, f.r, f.th
        if mt == "road":
            rubber, R = self.rubber(f), part.rad / self.U
            if not f.flat:
                return rubber
            C = C * ((1 - .22 * np.clip(f.V[..., 1] / self.U / R, -1, 1)))[..., None]
            n = 8
            d = np.hypot((th / (2 * np.pi) * n % 1 - .5) * 2 * np.pi * r / n, r - R * .62)
            C = mix(C, C * 1.22, (np.abs(d - .050) < .009) * .9)
            C = mix(C, (24, 22, 20), (d < .042) * 1.)
            C = mix(C, C * .5, (np.abs(r - R * .84) < .007) * .9)
            C = mix(C, C * 1.2, (np.abs(r - R * .80) < .007) * .8)
            C = bolts(C, th * R * .36, r - R * .36, R * .36 * 2 * np.pi / 8, 0, .010)
            return mix(C, rubber, (r > R * .86) * 1.)
        if mt == "sprocket":
            iron = self.bright(f)
            if not f.flat:
                return iron * .8
            C = mix(C, iron, (r > .285) * .7)
            C = mix(C, C * .5, (np.abs(r - .275) < .007) * .9)
            return mix(C, (28, 25, 22), ((r > .222) & (r < .262) & (np.abs(th / (2 * np.pi) * 8 % 1 - .5) < .33)) * .9)
        return super().wheel(C, f)

    def rim(self, C, f):
        R = f.part.rad / self.U
        if not f.flat:
            return C * .7
        C = C * ((1 - .22 * np.clip(f.V[..., 1] / self.U / R, -1, 1)))[..., None]
        arc = np.abs(f.th / (2 * np.pi) * 6 % 1 - .5) * 2 * np.pi * f.r / 6  # six spokes of cast steel with openings between them
        C = mix(C, (24, 22, 20), ((f.r > R * .52) & (f.r < R * .84) & (arc < f.r * .30)) * 1.)
        C = mix(C, C * 1.2, (np.abs(f.r - R * .93) < .010) * .9)
        return bolts(C, f.th * R * .90, f.r - R * .90, R * .90 * 2 * np.pi / 12, 0, .010)

    def seams(self, C, f, cloth):
        if cloth == "top":
            for x in (.22, -.85, -1.86):
                C = lines(C, f.x - x, .006, .5)
        if cloth == "side":
            C = lines(C, f.e - .03, .005, .5)
        if cloth == "rear" and f.nx < -.5:  # small window of celluloid
            d = np.maximum(np.abs(f.z) - .28, np.abs(f.y - 2.10) - .10)
            C = mix(mix(C, C * .55, (np.abs(d) < .016) * 1.), (118, 120, 108), (d < -.012) * .9)
        return C

    def own(self, C, f, inside):
        part, mt, note, e, x, y, z = f.part, f.part.mat, f.part.note, f.e, f.x, f.y, f.z
        if mt == "canvas" and getattr(part, "fold", 0):
            return lines(C, e - .02, .005, .3)
        if mt == "bonnet" and abs(f.nz) > .5:
            on = (np.abs(y - 1.34) < .17) & (x > 1.72) & (x < 2.66)
            C = mix(C, (34, 34, 34), (on & (x % .075 < .024)) * .85)
            C = mix(C, C * 1.15, (on & (np.abs(x % .075 - .032) < .008)) * .9)
            C = lines(C, y - 1.57, .008, .5)
        if mt == "bonnet" and f.ny > .7:
            C = lines(C, z, .009, .6)
        if mt != "paint":
            return C
        if note == "Backs of the seats" and f.nx < -.5 and x.mean() > -1.5:
            C = lines(C, e - .03, .008, .6)
            C = lines(C, np.abs(z) - .34, .007, .5)
        if note == "Cowl" and f.N @ (A(.9, 1.4, 0) - A(x.mean(), y.mean(), z.mean())) > 0:
            C = np.ones(f.X.shape) * self.inner * (.88 + .18 * fbm(f.X, .4))[..., None]
        if note == "Cowl" and abs(f.nz) > .6 and y.mean() < 1.6 and not self.looks_in(f):
            C = bolts(C, x - 1.25, y - 1.15, 9., .14, .010)
        if getattr(part, "doors", 0) == 1 and abs(f.nz) > .7:  # two doors on each side
            C = bolts(C, x - .05, y - 1.24, .17, 0, .011)
            d = np.maximum(np.abs(np.abs(x + 2.50) - .33) - .30, np.abs(y - 1.52) - .25)
            C = lines(C, d, .010, .8)
            C = mix(C, C * 1.15, (np.abs(d + .020) < .007) * .7)
            if not self.white:
                C = cross(C, x + 2.17, y - 1.50, .15)
        if getattr(part, "doors", 0) == 2 and f.nx < -.5:
            d = np.maximum(np.abs(np.abs(z) - .40) - .37, np.abs(y - 1.60) - .17)
            C = lines(C, d, .010, .8)
            C = mix(C, C * 1.15, (np.abs(d + .020) < .007) * .7)
        if getattr(part, "slats", 0) and f.ny > .7:
            C = lines(C, x % .17 - .085, .008, .5)
        if note == "Side pieces of the seats":
            C = mix(C, C * 1.15, (e < PX) * .8)
        return C

    def looks_in(self, f):
        return f.N @ (A(.9, 1.4, 0) - A(f.x.mean(), f.y.mean(), f.z.mean())) > 0


W, NUMBER = 512, "WH-407316"


def painter(name):
    return Paint(car, SCHEMES[name], NUMBER, 19.)


if __name__ == "__main__":
    car.report()
    for name in SCHEMES:
        print(name, len(car.scene(variant=name)), end=" ")
    P = np.array(TR + TR[:1])
    print("hook", car.hook_units(HOOK), "track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(links()) / len(car.sections["fancyTrackModel"]) / 2, 1))
