"""VW Typ 82 Kuebelwagen (Kfz. 1), in metres: x forward, y above the ground, z to the right. 3.74 m long, 1.60 m wide, 1.65 m high with the top up, wheelbase 2.40 m.

The shape was checked against the cars of two games and the published dimensions. Run this file to print the number of boxes and the size.
"""
import numpy as np

from truck_parts import LR, Truck
from truck_paint import A, TruckPainter, cross, fbm, lines, mix  # noqa: I001

car = Truck(cabin=(0, .80, 0))
box, side, rod, cyl, sbox, both, prism, sheet, sheets = car.box, car.side, car.rod, car.cyl, car.sbox, car.both, car.prism, car.sheet, car.sheets
FX, RX, R = 1.20, -1.20, .335  # tyres 5.25-16
CLOSED = ("grey", "winter")  # schemes with the top up
OPEN = ("africa", "tricolour")
FLAT = ("africa",)  # windscreen folded onto the bonnet
UP = ("grey", "winter", "tricolour")
HOOK = (-1.86, .50, 0)
BELT, HALF, T = 1.07, .60, .022

# ------------------------------------------------------------------ floor, axles, engine
box(-.72, 1.02, .29, .32, -.58, .58, "floor", "Floor pan")
box(-.70, 1.00, .32, .42, -.065, .065, "inside", "Backbone of the floor pan")
side([(1.02, .29), (1.62, .50), (1.62, .56), (1.02, .33)], -.34, .34, "dark", "Underside of the nose")
both(1.14, 1.20, .30, .36, .08, .60, "dark", "Front axle with its torsion tubes")
both(1.14, 1.20, .40, .46, .08, .60, "dark")
for s in LR:
    rod((1.02, .36, s * .57), (1.18, .34, s * .59), .05, "dark")
    rod((-1.20, .40, s * .10), (-1.20, .36, s * .60), .07, "dark", "Swing axles")
    rod((-.72, .36, s * .46), (-1.20, .36, s * .56), .05, "dark", "Trailing arms")
    cyl((-1.20, .375, s * .55), (-1.20, .375, s * .61), .10, .10, 6, "dark", "Reduction gears of the rear hubs")
box(-1.28, -.74, .33, .52, -.14, .14, "dark", "Gearbox")
box(-1.72, -1.28, .36, .58, -.33, .33, "dark", "Boxer engine")
cyl((-1.76, .40, -.34), (-1.76, .40, .34), .065, .065, 6, "exhaust", "Silencer")
for s in LR:
    rod((-1.76, .36, s * .14), (-1.90, .31, s * .14), .035, "exhaust", flame=1)

# ------------------------------------------------------------------ body sides of ribbed sheet
DOORS = ((-.02, .60, "Front doors"), (-.66, -.04, "Rear doors"))
sheets([(.60, .32, HALF), (1.02, .32, HALF), (1.06, .90, .575), (.60, BELT, HALF)], T, "paint", "Body sides", rib=0)
for x0, x1, note in DOORS:
    sheets([(x0, .46, HALF), (x1, .46, HALF), (x1, BELT, HALF), (x0, BELT, HALF)], T, "paint", note, door=1)
both(-.72, .60, .32, .455, HALF - T, HALF, "paint", "Body sides")
both(-.045, -.015, .455, BELT, HALF - .05, HALF - .002, "paint", "Middle posts")
sheets([(-.72, .32, HALF), (-.66, .32, HALF), (-.66, BELT, HALF), (-.72, BELT, HALF)], T, "paint", "Body sides")
sheets([(-1.60, .58, HALF), (-.72, .58, HALF), (-.72, BELT, HALF), (-1.52, BELT, HALF)], T, "paint", "Rear sides", rib=1)
sheets([(-1.76, .58, HALF - .02), (-1.60, .58, HALF), (-1.52, BELT, HALF), (-1.54, BELT, HALF - .02)], T, "paint", "Rear sides")
for s in LR:
    rod((-1.53, BELT, s * (HALF - .01)), (.62, BELT, s * (HALF - .01)), .030, "paint", "Edge of the body", h=.026)
    for x in (.08, -.56):
        sbox(s, x, x + .10, .86, .88, HALF, HALF + .025, "steel", "Door handles")
    for x in (.585, -.63):
        for y in (.56, .96):
            sbox(s, x - .02, x + .02, y - .025, y + .025, HALF, HALF + .012, "steel", "Hinges")
# tail: luggage space, lid of the engine, underside
sheet([(-1.76, .58, -.58), (-1.76, .58, .58), (-1.54, BELT, .58), (-1.54, BELT, -.58)], T, "paint", "Tail", inside=(-1, .8, 0))
sheet([(-1.772, .61, -.43), (-1.772, .61, .43), (-1.642, .895, .43), (-1.642, .895, -.43)], .018, "paint", "Lid of the engine", inside=(-1, .8, 0), lid=1)
side([(-1.70, .32), (-1.64, .32), (-1.72, .58), (-1.765, .58)], -.50, .50, note="Apron under the engine")
box(-1.54, -.80, .93, .95, -.575, .575, "floor", "Floor of the luggage space")
box(-1.545, -1.50, BELT - .02, BELT + .01, -.58, .58, note="Edge of the body")
rod((-1.685, .84, -.05), (-1.685, .84, .05), .03, "steel", "Handle of the lid")

# ------------------------------------------------------------------ nose
NOSE = ((.66, BELT, .555), (1.70, .72, .33))  # the bonnet falls and narrows towards the front
(a, ya, wa), (b, yb, wb) = NOSE
sheets([(1.00, .32, .575), (1.70, .53, wb), (1.70, yb, wb), (1.06, .935, .468)], T, "paint", "Nose", inside=(1.0, .7, 0))
sheets([(1.03, .33, HALF - .01), (1.05, .90, .58), (1.06, .935, .468), (1.0, .33, .45)], .018, "paint", "Nose", inside=(.5, .7, 0))
sheets([(.60, BELT, HALF), (1.06, .90, .58), (1.06, .935, .468), (a, ya, wa)], .018, "paint", "Nose", inside=(.8, .5, 0))
sheet([(a, ya, -wa), (a, ya, wa), (b, yb, wb), (b, yb, -wb)], .022, "paint", "Bonnet", inside=(1, .5, 0), lid=1)
side([(1.68, .52), (1.715, .53), (1.715, .715), (1.68, .73)], -wb, wb, note="Nose")
box(.60, .70, BELT - .03, BELT + .01, -.585, .585, "paint", "Cowl")
# spare wheel on the bonnet
n = np.array((.319, .948, 0))  # upright on the bonnet
c = np.array((1.27, .87, 0))
cyl(c + n * .02, c + n * .145, R, R, 12, "tyre", "Spare wheel", tread=1)
cyl(c + n * .145, c + n * .165, R, R * .80, 12, "tyre")
cyl(c + n * .150, c + n * .172, .215, .20, 8, "rim")
cyl(c + n * .172, c + n * .20, .05, .04, 6, "steel")
cyl((.80, 1.02, .30), (.80, 1.085, .30), .05, .05, 6, "paint", "Filler of the fuel tank")
rod((1.52, .81, -.26), (1.52, .84, -.26), .05, "steel", "Catches of the bonnet")
rod((1.52, .81, .26), (1.52, .84, .26), .05, "steel")
# bumpers of tube with hooks
for x, y, w in ((1.80, .545, .40), (-1.82, .64, .46)):
    rod((x, y, -w), (x, y, w), .035, "steel", "Bumper tubes")
    for s in LR:
        rod((x, y, s * w * .9), (x - .10 * np.sign(x), y - .02, s * min(w * .9, .32)), .03, "steel")
        rod((x + .02 * np.sign(x), y - .05, s * w), (x + .02 * np.sign(x), y + .07, s * w), .03, "steel", "Hooks for the recovery rope", up=(0, 0, 1))
box(1.718, 1.728, .565, .69, -.28125, .28125, "plate", "Number plates", rows=1)
sheet([(-1.772, .66, .165), (-1.772, .66, .54), (-1.694, .8305, .54), (-1.694, .8305, .165)], .014, "plate", "Number plates", inside=(-1, .8, 0), rows=2)
box(-1.80, -1.755, .68, .76, -.56, -.46, "tail", "Rear light")
# a gun or a light trailer hangs on the jaw under the tail
car.tow_hook(HOOK)
rod((-1.74, .50, 0), (-1.60, .44, 0), .06, "steel")

# ------------------------------------------------------------------ mudguards
FRONT = [(.80, .30), (.84, .52), (.98, .70), (1.20, .775), (1.42, .72), (1.58, .58), (1.64, .46)]
REAR = [(-1.63, .36), (-1.56, .58), (-1.42, .72), (-1.20, .775), (-.98, .71), (-.82, .54), (-.76, .34)]
car.strip(FRONT, .44, .76, .022, "guard", "Front mudguards")
car.lip(FRONT[1:], .80, .05)
car.strip(REAR, .56, .76, .022, "guard", "Rear mudguards")
car.lip(REAR[:-1], .80, .05)
for outline in (FRONT, REAR):  # rounded shoulder between the crown and the edge
    for (x0, y0), (x1, y1) in zip(outline[1:-1], outline[2:]):
        sheets([(x0, y0, .755), (x1, y1, .755), (x1, y1 - .035, .80), (x0, y0 - .035, .80)], .018, "guard", inside=(np.mean((x0, x1)), .3, .70))
both(.60, .82, .30, .325, HALF, .76, "step", "Steps")
for s in LR:
    car.lamp((1.47, .90, s * .60), .085, .13)
    rod((1.40, .72, s * .60), (1.40, .83, s * .60), .035, "steel", up=(1, 0, 0))
car.notek((1.52, .80, -.42))

# ------------------------------------------------------------------ inside
side([(.56, .78), (.62, .74), (.62, BELT), (.58, BELT)], -.575, .575, "inside", "Dashboard")
box(.548, .565, .85, .98, -.17, .17, "dial", "Instruments")
for s in LR:
    x0, x1 = -.10, .36
    side([(x0, .50), (x1, .54), (x1, .62), (x0, .58)], s * .32 - .235, s * .32 + .235, "leather", "Seats")
    side([(-.16, .60), (-.09, .60), (-.18, 1.03), (-.23, 1.02)], s * .32 - .225, s * .32 + .225, "leather")
    for z in (-.21, .21):
        rod((x1 - .03, .32, s * .32 + z), (x1 - .03, .55, s * .32 + z), .025, "steel")
        rod((x0 + .02, .32, s * .32 + z), (x0 + .02, .51, s * .32 + z), .025, "steel")
side([(-.80, .46), (-.36, .50), (-.36, .62), (-.80, .58)], -.56, .56, "leather", "Rear bench")
box(-.78, -.40, .32, .48, -.55, .55, "inside")
side([(-.80, .58), (-.72, .58), (-.84, 1.05), (-.89, 1.05)], -.56, .56, "leather")
car.steering_wheel((.30, .93, -.32), .19, (.60, .66, -.32))
rod((.28, .42, 0), (.24, .72, 0), .018, "steel", "Gear lever and hand brake")
box(.225, .255, .71, .74, -.015, .015, "rubber")
rod((.12, .42, .04), (.22, .52, .04), .02, "steel")
for z in (-.42, -.34, -.22):
    box(.70, .72, .38, .46, z - .03, z + .03, "rubber", "Pedals")
# rifles stand in their clips behind the front seats
for z in (-.06, .06):
    rod((-.28, .33, z), (-.30, .66, z), .05, "wood", "Rifles in their clips", up=(0, 0, 1))
    rod((-.30, .66, z), (-.33, 1.18, z), .025, "gun", up=(0, 0, 1))

# ------------------------------------------------------------------ windscreen, upright or folded onto the bonnet
S0, S1 = (.635, 1.09), (.50, 1.40)
for only, lo, hi in ((UP, S0, S1), (FLAT, (.68, 1.10), (1.02, 1.09))):
    extra = dict(only=only)
    for (x, y) in (lo, hi):
        rod((x, y, -.54), (x, y, .54), .028, "paint", "Windscreen", **extra)
    for s in LR:
        rod((*lo, s * .53), (*hi, s * .53), .028, "paint", up=(0, 0, 1), **extra)
    sheet([(*lo, -.52), (*lo, .52), (*hi, .52), (*hi, -.52)], .010, "glass", "Windscreen", inside=(-.5, .2, 0) if only is FLAT else None, **extra)
for s in LR:
    rod((.62, 1.06, s * .60), (.66, 1.20, s * .76), .014, "steel", "Mirrors")
    cyl((.655, 1.22, s * .77), (.67, 1.22, s * .77), .06, .06, 8, "mirror")
rod((.52, 1.36, -.30), (.60, 1.18, -.18), .012, "rubber", "Wiper", only=UP)

# ------------------------------------------------------------------ top of canvas
ROOF = [(.50, 1.425), (-.10, 1.60), (-.70, 1.645), (-1.18, 1.60)]  # bows, from the windscreen to the rear
e = .07  # the roof is bent down at its sides
up = dict(only=CLOSED)
for (x0, y0), (x1, y1) in zip(ROOF, ROOF[1:]):
    sheet([(x0, y0, -.50), (x0, y0, .50), (x1, y1, .50), (x1, y1, -.50)], .018, "canvas", "Top", inside=(0, .8, 0), cloth="top", **up)
    for s in LR:
        sheet([(x0, y0, s * .50), (x0, y0 - e, s * .575), (x1, y1 - e, s * .575), (x1, y1, s * .50)], .018, "canvas", inside=(0, .8, 0), cloth="top", **up)
for s in LR:
    # side pieces above the doors leave the windows open, as they were without the side curtains
    sheet([(-.72, BELT + .015, s * .595), (-1.50, BELT + .015, s * .595), (-1.18, 1.60 - e, s * .575), (-.70, 1.645 - e, s * .575)], .018, "canvas", inside=(0, .8, 0), cloth="side", **up)
    sheet([(-.66, 1.40, s * .58), (-.10, 1.45, s * .58), (-.10, 1.60 - e, s * .575), (-.70, 1.645 - e, s * .575)], .016, "canvas", inside=(0, .8, 0), cloth="side", **up)
    rod((-.68, BELT, s * .57), (-.70, 1.57, s * .55), .022, "steel", "Bows of the top", up=(0, 0, 1), **up)
    rod((-.68, BELT, s * .57), (-.10, 1.53, s * .55), .022, "steel", up=(0, 0, 1), **up)
for a0, a1 in ((-.575, -.30), (.30, .575)):
    sheet([(-1.52, BELT + .01, a0), (-1.52, BELT + .01, a1), (-1.18, 1.60, a1 * .9), (-1.18, 1.60, a0 * .9)], .018, "canvas", "Top", inside=(0, .8, 0), cloth="rear", **up)
for t0, t1 in ((0, .36), (.72, 1)):  # above and below the small window in the rear
    p = lambda t: (-1.52 + .34 * t, BELT + .01 + (1.60 - BELT - .01) * t)
    sheet([(*p(t0), -.30), (*p(t0), .30), (*p(t1), .30), (*p(t1), -.30)], .018, "canvas", inside=(0, .8, 0), cloth="rear", **up)
for x, y in ((-.10, 1.58), (-.70, 1.625)):
    rod((x, y, -.49), (x, y, .49), .022, "steel", "Bows of the top", **up)
# folded: lies on the edge behind the bench, its bows along the sides
down = dict(only=OPEN)
for y, x0, x1, w, t in ((BELT + .02, -1.62, -1.23, .57, .06), (BELT + .08, -1.60, -1.25, .55, .055), (BELT + .135, -1.57, -1.28, .52, .04)):
    box(x0, x1, y, y + t, -w, w, "canvas", "Top, folded", fold=1, **down)
for s in LR:
    rod((-.70, BELT + .03, s * .585), (-1.52, BELT + .10, s * .585), .024, "steel", "Bows of the top, folded", up=(0, 0, 1), **down)
    rod((-.74, BELT + .02, s * .565), (-1.20, BELT + .17, s * .565), .024, "steel", up=(0, 0, 1), **down)
for z in (-.30, .30):
    box(-1.58, -1.27, BELT + .17, BELT + .18, z - .02, z + .02, "strap", **down)
# canisters for the desert, white cross for water
car.can((-1.04, .95, -.35), True, "Jerrycans in the luggage space")
car.can((-1.04, .95, -.17), True)
box(-1.46, -.94, .95, 1.06, .02, .50, "crate", "Box in the luggage space")

# ------------------------------------------------------------------ outside: spade
car.shovel((-.60, .39, -.615), .85, -1)

# ------------------------------------------------------------------ wheels
for s in LR:
    for end, x in ((1, FX), (-1, RX)):
        car.wheel(end, s, (x, R, .68), [(.61, .735, R, R, 12, "tyre", {"tread": 1}), (.735, .755, R, R * .80, 12, "tyre"), (.61, .595, R, R * .8, 12, "tyre"), (.745, .765, .218, .205, 10, "rim"),
                                        (.765, .785, .10, .085, 8, "hub")])
SCHEMES = {
    "grey": dict(paint="grey", inner="grey", tarpaulin="field"),
    "africa": dict(paint="africa41", inner="tropen", tarpaulin="tan", amount=.60),
    "tricolour": dict(paint="stripes", inner="yellow", tarpaulin="field"),
    "winter": dict(paint="grey_winter", inner="grey", tarpaulin="field"),
}


class Paint(TruckPainter):
    wheel_holes = 5
    seat_tone = A(92, 86, 66)  # canvas covers

    def seams(self, C, f, cloth):
        if cloth == "side":
            C = lines(C, f.y - BELT - .05, .005, .5)
        if cloth == "rear":
            C = lines(C, f.e - .03, .006, .5)
        return C

    def rim(self, C, f):
        R = f.part.rad / self.U
        if not f.flat:
            return C * .7
        C = C * ((1 - .22 * np.clip(f.V[..., 1] / self.U / R, -1, 1)))[..., None]
        C = mix(C, C * .55, (np.abs(f.r - R * .86) < .008) * .9)
        C = mix(C, C * 1.2, (np.abs(f.r - R * .94) < .008) * .9)
        n = 5
        return mix(C, (30, 28, 26), (np.hypot((f.th / (2 * np.pi) * n % 1 - .5) * 2 * np.pi * f.r / n, f.r - R * .58) < .010) * 1.)

    def looks_in(self, f):
        c = A(f.x.mean(), f.y.mean(), f.z.mean())
        return f.N @ (A(-.2, .75, 0) - c) > .05

    def own(self, C, f, inside):
        part, mt, note, e, x, y, z = f.part, f.part.mat, f.part.note, f.e, f.x, f.y, f.z
        if mt != "paint":
            return lines(C, e - .02, .005, .3) if mt == "canvas" else C
        body = note in ("Body sides", "Front doors", "Rear doors", "Middle posts", "Rear sides", "Tail", "Cowl", "Edge of the body")
        if body and self.looks_in(f):
            C = np.ones(f.X.shape) * self.inner * (.88 + .18 * fbm(f.X, .4))[..., None]
        big = abs(f.nz) > .8 and np.ptp(x) > .25
        if big and note in ("Front doors", "Rear doors", "Body sides", "Rear sides"):  # pressed ribs along the whole side
            for h in ((.90, .74, .58) if note != "Rear sides" else (.90, .78, .66)):
                on = (e > .045) & (np.abs(y - h) < .030)
                C = mix(C, C * 1.17, (on & (y > h + .006)) * .8)
                C = mix(C, C * .80, (on & (y < h - .010)) * .8)
        if getattr(part, "door", 0) and abs(f.nz) > .8:
            C = lines(C, e - .006, .008, .8)
            if note == "Front doors" and not self.looks_in(f) and not self.white:
                C = cross(C, x - .29, y - .74, .085)
        if note == "Lid of the engine" and f.nx < -.5:  # slots for the cooling air
            C = mix(C, (28, 28, 28), ((np.abs(y - .84) < .022) & (np.abs(z) < .32) & (np.abs(z) % .05 < .026)) * .9)
        if note == "Bonnet" and f.ny > .5:
            C = mix(C, C * 1.14, ((np.abs(np.abs(z) - .10) < .012) & (e > .05)) * .8)
            C = lines(C, np.abs(z) - .085, .006, .4)
        if note == "Nose" and abs(f.nz) > .6:
            C = mix(C, C * .82, ((np.abs(y - .62) < .008) & (e > .05)) * .8)
        return C


W, NUMBER = 512, "WH-847203"


def painter(name):
    return Paint(car, SCHEMES[name], NUMBER, 30.)


if __name__ == "__main__":
    car.report()
    for name in SCHEMES:
        print(name, len(car.scene(variant=name)), end=" ")
    print("hook", car.hook_units(HOOK))
