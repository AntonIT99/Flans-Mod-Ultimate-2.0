"""Opel Blitz 3,6-36 S (Kfz. 305), the 3 t truck with the wooden flatbed, in metres: x forward, y above the ground, z to the right. 6.02 m long, 2.27 m wide.

The shape was checked against the trucks of two games and the published dimensions. Run this file to print the number of boxes and the size.
"""
import numpy as np

from truck_parts import LR, Truck
from truck_paint import A, TruckPainter, cross, fbm, lines, mix  # noqa: I001

car = Truck(cabin=(1.05, 1.45, 0))
box, side, rod, cyl, sbox, both, prism, sheet, sheets = car.box, car.side, car.rod, car.cyl, car.sbox, car.both, car.prism, car.sheet, car.sheets
FX, RX, R = 2.15, -1.45, .44  # axles 3.60 m apart, tyres 190-20
COVERED = ("grey", "tricolour", "winter")  # schemes with the tarpaulin on its bows
OPEN = ("grey_open", "africa")
HOOK = (-3.10, .70, 0)

# ------------------------------------------------------------------ frame, axles and what hangs on them
both(-2.98, 2.78, .64, .79, .37, .44, "dark", "Frame")
for x in (-2.95, -2.0, -.60, .55):
    box(x, x + .07, .65, .78, -.37, .37, "dark")
for x, z in ((FX, .70), (RX, .60)):
    rod((x, R, -z), (x, R, z), .09, "dark", "Axles")
    for s in LR:
        rod((x - .52, .62, s * .42), (x, .50, s * .42), .07, "dark", "Leaf springs", h=.05)
        rod((x + .52, .62, s * .42), (x, .50, s * .42), .07, "dark", h=.05)
cyl((RX, R, -.14), (RX, R, .14), .17, .17, 8, "dark", "Differential", flat=1)
rod((RX, R + .02, 0), (.80, .62, 0), .07, "dark", "Propeller shaft")
box(.75, 1.75, .52, .80, -.20, .20, "dark", "Gearbox")
cyl((.45, .55, -.30), (1.15, .55, -.30), .08, .08, 6, "exhaust", "Silencer")
rod((.45, .55, -.30), (-.35, .52, -.55), .05, "exhaust")
rod((-.35, .52, -.55), (-.45, .50, -.92), .05, "exhaust", flame=1)
cyl((-2.35, .60, 0), (-2.35, .79, 0), R * .97, R * .97, 10, "tyre", "Spare wheel under the bed")
cyl((-2.35, .585, 0), (-2.35, .60, 0), .24, .24, 8, "rim")
sbox(1, -.45, .40, .54, .92, .47, .88, "paint", "Tool box", lid=1)

# ------------------------------------------------------------------ front: bumper, grille, bonnet
box(2.85, 2.92, .60, .76, -.72, .72, "paint", "Bumper")
for s in LR:
    car.plan([(2.85, s * .72), (2.92, s * .72), (2.83, s * 1.0), (2.76, s * 1.0)] if s > 0 else [(2.76, -1.0), (2.83, -1.0), (2.92, -.72), (2.85, -.72)], .60, .76)
    rod((2.90, .68, s * .42), (3.0, .68, s * .42), .05, "steel", "Towing eyes in front")
    rod((2.99, .62, s * .42), (2.99, .75, s * .42), .03, "steel", up=(1, 0, 0))
    rod((2.88, .76, s * .95), (2.88, 1.20, s * .97), .016, "steel", "Width indicators", up=(0, 0, 1))
    box(2.862, 2.898, 1.20, 1.235, s * .97 - .018, s * .97 + .018, "ball")
prism([(2.79, .74, -.28), (2.79, .74, .28), (2.73, 1.47, .28), (2.73, 1.47, -.28)], [(2.72, .74, -.28), (2.72, .74, .28), (2.66, 1.47, .28), (2.66, 1.47, -.28)], "grille", "Grille")
prism([(2.755, .80, -.33), (2.755, .80, .33), (2.70, 1.52, .33), (2.70, 1.52, -.33)], [(2.69, .80, -.33), (2.69, .80, .33), (2.63, 1.54, .33), (2.63, 1.54, -.33)], note="Surround of the grille")
side([(2.74, .74), (2.81, .74), (2.805, .80), (2.74, .80)], -.33, .33, note="Surround of the grille")
side([(2.70, 1.47), (2.755, 1.47), (2.73, 1.52), (2.66, 1.53)], -.30, .30, note="Surround of the grille")
# the bonnet narrows from the cab to the grille; its top is round
x0, w0, y0, x1, w1, y1 = 1.44, .665, 1.57, 2.72, .33, 1.50
prism([(x0, .80, -w0), (x0, .80, w0), (x0, y0 - .12, w0), (x0, y0 - .12, -w0)], [(x1, .80, -w1), (x1, .80, w1), (x1, y1 - .12, w1), (x1, y1 - .12, -w1)], "bonnet", "Bonnet with its louvres")
prism([(x0, y0 - .12, -w0), (x0, y0 - .12, w0), (x0, y0, w0 - .06), (x0, y0, -w0 + .06)], [(x1, y1 - .12, -w1), (x1, y1 - .12, w1), (x1, y1, w1 - .06), (x1, y1, -w1 + .06)], "bonnet")
prism([(x0, y0, -w0 + .06), (x0, y0, w0 - .06), (x0, y0 + .055, w0 - .30), (x0, y0 + .055, -w0 + .30)], [(x1, y1, -w1 + .06), (x1, y1, w1 - .06), (x1 - .03, y1 + .05, w1 - .16), (x1 - .03, y1 + .05, -w1 + .16)], "bonnet", top=1)
cyl((2.66, 1.545, 0), (2.66, 1.60, 0), .035, .035, 6, "steel", "Cap of the radiator")

# ------------------------------------------------------------------ mudguards and running boards
ARCH = [(1.40, .66), (1.66, .96), (1.88, 1.10), (2.15, 1.15), (2.42, 1.09), (2.62, .96), (2.72, .76)]
car.strip(ARCH, .36, .90, .03, "guard", "Front mudguards")
car.lip(ARCH[1:], .90, .07)
both(.62, 1.42, .63, .66, .66, .90, "step", "Running boards")
for s in LR:
    box(.60, 1.42, .66, .82, min(s * .655, s * .675), max(s * .655, s * .675), "paint")
car.strip([(RX + .60 * np.cos(t), R + .01 + .60 * np.sin(t)) for t in np.radians([158, 125, 90, 55, 22])], .56, 1.05, .025, "guard", "Rear mudguards")
for s in LR:
    car.lamp((2.69, 1.12, s * .58), .095, .15)
    rod((2.60, .98, s * .56), (2.60, 1.06, s * .58), .03, "steel", up=(1, 0, 0))
car.notek((2.32, 1.20, -.78))

# ------------------------------------------------------------------ cab
W0, W1, WY = .69, .64, 1.58  # half width below the windows and under the roof, height of the sill


def zc(y):
    return W0 if y <= WY else W0 - (W0 - W1) * (y - WY) / .42


def wall(points, note=None, **extra):
    sheets([(x, y, zc(y)) for x, y in points], .035, "paint", note, **extra)


wall([(.60, .80), (.82, .80), (.82, WY), (.60, WY)], "Cab")
wall([(.82, .80), (1.46, .80), (1.46, WY), (.82, WY)], "Doors", door=1)
wall([(.60, WY), (.80, WY), (.80, 2.0), (.60, 2.0)], "Cab")
wall([(.80, 1.94), (1.39, 1.94), (1.37, 2.0), (.80, 2.0)], "Cab")
wall([(1.42, WY), (1.50, WY), (1.39, 1.96), (1.335, 1.96)], "Cab")
for s in LR:
    box(.60, .635, .80, 1.60, min(0, s * W0), max(0, s * W0), "paint", "Rear wall")
    sheet([(.60, 1.60, 0), (.60, 1.60, s * .69), (.60, 2.0, s * .64), (.60, 2.0, s * .22)], .035)
    sbox(s, .83, .94, 1.47, 1.49, .695, .715, "steel", "Door handles")
box(.60, .635, 1.60, 1.66, -.23, .23)
box(.60, .635, 1.92, 2.0, -.23, .23)
# roof: edge, slope and top
prism([(.60, 2.0, -W1), (1.40, 1.96, -W1), (1.40, 1.96, W1), (.60, 2.0, W1)], [(.66, 2.08, -W1 + .07), (1.33, 2.045, -W1 + .07), (1.33, 2.045, W1 - .07), (.66, 2.08, W1 - .07)], "paint", "Roof", roof=1)
prism([(.66, 2.08, -W1 + .07), (1.33, 2.045, -W1 + .07), (1.33, 2.045, W1 - .07), (.66, 2.08, W1 - .07)], [(.76, 2.12, -W1 + .25), (1.18, 2.10, -W1 + .25), (1.18, 2.10, W1 - .25), (.76, 2.12, W1 - .25)], "paint", roof=1)
# windscreen in two panes, the left one is tilted a little outwards on some trucks; here both are shut
SCREEN = ((1.50, 1.60), (1.395, 1.95))
rod((*SCREEN[0], -.66), (*SCREEN[0], .66), .05, "paint", "Frame of the windscreen", h=.05)
rod((*SCREEN[1], -.62), (*SCREEN[1], .62), .05, "paint", h=.05)
rod((*SCREEN[0], 0), (*SCREEN[1], 0), .03, "paint", up=(1, 0, 0), h=.04)
for s in LR:
    sheet([(1.495, 1.62, s * .02), (1.495, 1.62, s * .65), (1.40, 1.93, s * .62), (1.40, 1.93, s * .02)], .012, "glass", "Windows")
    sheet([(.80, 1.58, s * .665), (1.43, 1.58, s * .665), (1.345, 1.94, s * .635), (.80, 1.94, s * .635)], .012, "glass")
    rod((1.505, 1.62, s * .30), (1.47, 1.76, s * .42), .012, "rubber", "Wipers")
    rod((1.46, 1.60, s * .68), (1.47, 1.68, s * .88), .016, "steel", "Mirrors")
    cyl((1.455, 1.72, s * .89), (1.47, 1.72, s * .89), .075, .075, 8, "mirror")
sheet([(.61, 1.66, -.23), (.61, 1.66, .23), (.61, 1.92, .23), (.61, 1.92, -.23)], .012, "glass")
# inside
box(.62, 1.42, .78, .82, -.655, .655, "floor", "Floor of the cab")
side([(1.42, .78), (1.46, .78), (1.46, 1.58), (1.42, 1.58)], -.655, .655, "inside", "Bulkhead")
side([(1.30, 1.36), (1.43, 1.30), (1.43, 1.58), (1.33, 1.58)], -.645, .645, "inside", "Dashboard")
box(1.298, 1.315, 1.40, 1.54, -.16, .16, "dial", "Instruments")
box(.72, 1.14, .82, 1.02, -.60, .60, "inside", "Seat bench over the fuel tank")
side([(.72, 1.02), (1.18, 1.02), (1.18, 1.17), (.72, 1.13)], -.64, .64, "leather", "Seat bench")
side([(.64, 1.12), (.75, 1.12), (.68, 1.62), (.64, 1.62)], -.64, .64, "leather")
car.steering_wheel((1.16, 1.42, -.33), .21, (1.42, 1.26, -.33))
rod((1.20, .82, .02), (1.13, 1.20, .02), .018, "steel", "Gear lever")
for z in (-.42, -.27):
    box(1.36, 1.38, .86, .96, z - .03, z + .03, "rubber", "Pedals")

# ------------------------------------------------------------------ flatbed
B0, B1, FLOOR, WIDE = -3.05, .50, 1.14, 1.115
both(-3.0, .46, .79, .93, .36, .46, "wood", "Beams under the bed")
for x in (-2.86, -2.05, -.68, .05, .36):
    box(x - .04, x + .04, .93, 1.08, -1.08, 1.08, "wood")
box(B0, B1, 1.08, FLOOR, -WIDE, WIDE, "planks", "Floor of the bed")
both(B0 + .03, B1 - .03, FLOOR, 1.56, WIDE - .03, WIDE, "board", "Side boards")
for x, note in ((B0, "Tailboard"), (B1 - .03, "Front board")):
    box(x, x + .03, FLOOR, 1.56, -WIDE, WIDE, "board", note)
POSTS = (-2.98, -2.13, -1.27, -.42, .43)
for s in LR:
    for i, x in enumerate(POSTS):
        sbox(s, x - .035, x + .035, 1.0, 1.60 if 0 < i < 4 else 1.56, WIDE, WIDE + .018, "steel", "Hinges and straps of the boards")
        sbox(s, x - .035, x + .035, 1.56, 2.02, WIDE - .035, WIDE - .005, "woodpaint", "Slatted sides, backrests of the benches")
    for y in (1.66, 1.80, 1.94):
        sbox(s, B0 + .03, B1 - .03, y - .045, y + .045, WIDE - .055, WIDE - .035, "woodpaint")
    # benches along the sides
    for z in (.70, .87):
        sbox(s, B0 + .15, B1 - .12, 1.53, 1.555, z, z + .15, "woodpaint", "Benches")
    for x in (-2.75, -1.27, .20):
        sbox(s, x - .03, x + .03, FLOOR, 1.53, .72, .76, "woodpaint")
        sbox(s, x - .03, x + .03, 1.49, 1.53, .70, 1.06, "woodpaint")
for y in (1.66, 1.80, 1.94):
    box(B1 - .055, B1 - .035, y - .045, y + .045, -WIDE + .05, WIDE - .05, "woodpaint")
for s in LR:
    sbox(s, B0 - .018, B0, 1.0, 1.56, .55, .62, "steel", "Hinges and straps of the boards")
    sbox(s, B1, B1 + .018, 1.0, 1.56, .55, .62, "steel")
# the load: boxes of ammunition behind the cab
for x0, x1, y, z0, z1 in ((-.18, .40, 0, -.62, -.22), (-.18, .40, 0, -.19, .21), (-.18, .40, 0, .24, .64), (-.12, .36, .24, -.44, -.04)):
    box(x0, x1, FLOOR + y, FLOOR + y + .23, z0, z1, "crate", "Boxes of ammunition")
# what hangs on the bed
car.shovel((-2.0, 1.005, -1.10), .95, -1)
car.pick((-2.1, .995, 1.10), .9)
for z in (-.86, .86):
    box(-3.02, -2.97, .84, .94, z - .07, z + .07, "tail", "Rear lights")
    box(-3.0, -2.98, .94, 1.08, z - .03, z + .03, "steel")
box(-3.01, -2.985, .75, .9375, .345, .72, "plate", "Number plates", rows=2)
box(2.92, 2.935, .62, .745, -.28125, .28125, "plate", "Number plates", rows=1)
car.tow_hook(HOOK)

# ------------------------------------------------------------------ tarpaulin on five bows
LOW, EAVE, TOP = 1.49, 2.40, 2.80
OUT = WIDE + .022
SEC = [(OUT, LOW), (OUT - .01, EAVE), (.88, 2.68), (0, TOP)]
STEPS = np.linspace(B0 - .02, B1 + .02, 9)
cover = dict(only=COVERED)
for i, (x0, x1) in enumerate(zip(STEPS, STEPS[1:])):
    d0, d1 = (0, .045) if i % 2 == 0 else (.045, 0)  # it sags between the bows
    for s in LR:
        for k, ((za, ya), (zb, yb)) in enumerate(zip(SEC, SEC[1:])):
            if k == 0 and i % 2:
                continue  # the sides hang straight: one piece for two steps
            xe = STEPS[i + 2] if k == 0 else x1
            a0, a1 = (0, 0) if k < 2 else (d0 * .7, d1 * .7)
            b0, b1 = (0, 0) if k == 0 else (d0 * (.7 if k == 1 else 1), d1 * (.7 if k == 1 else 1))
            sheet([(x0, ya - a0, s * za), (xe, ya - a1, s * za), (xe, yb - b1, s * zb), (x0, yb - b0, s * zb)], .02, "canvas", "Tarpaulin", inside=(-1.3, 1.9, 0), cloth=("side", "slope", "top")[k], **cover)
WALL = B1 + .018
sheet([(WALL, LOW, -OUT), (WALL, LOW, OUT), (WALL, EAVE, OUT), (WALL, EAVE, -OUT)], .02, "canvas", inside=(-1.3, 1.9, 0), cloth="end", **cover)
for s in LR:
    sheet([(WALL, EAVE, 0), (WALL, EAVE, s * OUT), (WALL, 2.68, s * .88), (WALL, TOP, 0)], .02, "canvas", inside=(-1.3, 1.9, 0), cloth="end", **cover)
    rod((B0 + .01, LOW, s * (WIDE - .09)), (B0 + .01, EAVE + .05, s * (WIDE - .09)), .14, "canvas", "Rolled up flap at the rear", up=(0, 0, 1), h=.06, **cover)
    for x in (-2.13, -1.27, -.42):  # bows, seen from the bed
        rod((x, 2.0, s * (WIDE - .03)), (x, EAVE, s * (WIDE - .03)), .035, "wood", "Bows", up=(1, 0, 0), **cover)
        rod((x, EAVE, s * (WIDE - .03)), (x, 2.645, s * .86), .035, "wood", up=(1, 0, 0), **cover)
        rod((x, 2.645, s * .86), (x, 2.765, 0), .035, "wood", up=(1, 0, 0), **cover)
# taken down: rolled up across the front of the bed, the bows lie beside it
cyl((.33, 2.10, -.95), (.33, 2.10, .95), .11, .11, 6, "canvas", "Tarpaulin, rolled up", roll=1, only=OPEN)
for z in (-.6, .6):
    cyl((.33, 2.10, z - .02), (.33, 2.10, z + .02), .117, .117, 6, "strap", only=OPEN)

# ------------------------------------------------------------------ wheels
for s in LR:
    car.wheel(1, s, (FX, R, .77), [(.69, .85, R, R, 12, "tyre", {"tread": 1}), (.85, .875, R, R * .80, 12, "tyre"), (.69, .665, R, R * .80, 12, "tyre"), (.84, .882, .275, .255, 10, "rim"), (.882, .93, .10, .075, 6, "hub")])
    car.wheel(-1, s, (RX, R, .81), [(.845, 1.0, R, R, 12, "tyre", {"tread": 1}), (1.0, 1.025, R, R * .80, 12, "tyre"), (.60, .77, R, R, 12, "tyre", {"tread": 1}), (.77, .845, .29, .29, 8, "tyre"),
                                    (1.0, 1.029, .28, .27, 10, "rim"), (1.029, 1.045, .12, .10, 6, "hub")])
SCHEMES = {
    "grey": dict(paint="grey", inner="grey", tarpaulin="grey"),
    "grey_open": dict(paint="grey", inner="grey", tarpaulin="grey"),
    "africa": dict(paint="africa41", inner="tropen", tarpaulin="tan", amount=.55),
    "tricolour": dict(paint="stripes", inner="yellow", tarpaulin="field"),
    "winter": dict(paint="grey_winter", inner="grey", tarpaulin="grey"),
}


class Paint(TruckPainter):
    wheel_holes = 6

    def seams(self, C, f, cloth):
        if cloth == "side":
            C = lines(C, f.y - LOW - .05, .006, .5)
            C = mix(C, (52, 46, 40), ((np.abs(f.y - LOW - .05) < .016) & (np.abs(f.x % .28 - .14) < .012)) * .9)  # eyelets
            C = mix(C, (70, 58, 44), ((f.y < LOW + .05) & (np.abs(f.x % .28 - .14) < .008)) * .8)
        return lines(C, f.x + 1.27, .008, .5) if cloth != "end" else C

    def own(self, C, f, inside):
        part, mt, note, e, x, y, z = f.part, f.part.mat, f.part.note, f.e, f.x, f.y, f.z
        if mt == "bonnet" and abs(f.nz) > .6:
            C = mix(C, (34, 34, 34), ((np.abs(y - 1.18) < .15) & (x > 1.75) & (x < 2.45) & (x % .07 < .024)) * .85)  # louvres
            C = mix(C, C * 1.15, ((np.abs(y - 1.18) < .15) & (x > 1.75) & (x < 2.45) & (np.abs(x % .07 - .032) < .008)) * .9)
            C = lines(C, y - 1.395 + (x - 1.44) * .05, .007, .5)
        if mt == "bonnet" and f.ny > .7:
            C = lines(C, z, .008, .5)
        if mt == "paint" and note == "Surround of the grille" and f.nx > .7 and y.mean() > 1.45:
            C = mix(C, C * 1.35, ((np.abs(y - y.mean() - z * .25) < .008) & (np.abs(z) < .05)) * 1.)  # the lightning of the badge
        if getattr(part, "door", 0) and abs(f.nz) > .6:
            out = f.N @ A(0, 0, np.sign(z.mean())) > 0
            C = lines(C, e - .012, .008, .7)
            if out:
                C = lines(C, y - 1.50, .006, .4)
                if not self.white:
                    C = cross(C, x - 1.14, y - 1.18, .11)
            else:
                C = np.ones(f.X.shape) * self.inner * (.92 + .15 * fbm(f.X, .4))[..., None]
                C = lines(C, e - .06, .008, .6)
        if mt == "paint" and note in ("Cab", "Rear wall", "Roof") and self.looks_in(f):
            C = np.ones(f.X.shape) * self.inner * (.88 + .18 * fbm(f.X, .4))[..., None]
        if mt == "board" and not inside and "Tailboard" == note and f.nx < -.7:
            C = lines(C, np.abs(z) - .34, .006, .3)
        return C

    def looks_in(self, f):
        c = A(f.x.mean(), f.y.mean(), f.z.mean())
        return f.N @ (A(1.0, 1.5, 0) - c) > .02


W, NUMBER = 512, "WH-634128"


def painter(name):
    return Paint(car, SCHEMES[name], NUMBER, 11.)


if __name__ == "__main__":
    car.report()
    print("covered", len(car.scene(variant="grey")), "open", len(car.scene(variant="grey_open")), "hook", car.hook_units(HOOK))
