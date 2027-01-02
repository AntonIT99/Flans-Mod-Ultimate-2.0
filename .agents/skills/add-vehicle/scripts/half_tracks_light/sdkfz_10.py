"""Sd.Kfz. 10, leichter Zugkraftwagen 1 t (Demag D7), and the Sd.Kfz. 10/5 with the 2 cm Flak 38 on a platform, in metres: x forward, y above the ground, z to the right.

4.75 m long, 1.93 m wide, 2.0 m high with the top up; the Flak carrier is 2.16 m wide. The shape was checked against the half-tracks of a game and the published
dimensions. Run this file to print the number of boxes, the size and the track."""
from types import SimpleNamespace

import numpy as np

from demag import LR, Gear, front_wheels
import flak_guns  # noqa: E402
from at_guns import Mount  # noqa: E402
from flak_guns import FLAK38  # noqa: E402
from truck_parts import Truck  # noqa: E402

KINDS = ("sdkfz_10", "sdkfz_10_5")
FX = 2.01
HOOK = (-2.44, .60, 0)
CLOSED, OPEN = ("grey", "winter"), ("africa", "tricolour")  # top up or folded
FLAT = ("africa",)  # windscreen folded onto the bonnet
BOARDS_UP, BOARDS_DOWN = ("grey", "winter"), ("yellow", "tricolour")  # sides of the platform
SHIELD = ("yellow", "tricolour")
GUN = -.90  # axis of the turntable on the platform of the Sd.Kfz. 10/5
SEAT = .02  # top of the gunner's seat above the trunnions


def chassis(car):
    box, side, rod, cyl, both = car.box, car.side, car.rod, car.cyl, car.both
    both(-2.20, 1.75, .38, .66, .50, .57, "dark", "Hull of the chassis")
    box(-2.20, 1.30, .36, .40, -.57, .57, "dark")
    side([(1.30, .36), (1.75, .50), (1.75, .54), (1.30, .40)], -.57, .57, "dark")
    box(-2.26, -2.20, .36, .76, -.57, .57, "paint", "Rear cross beam")
    box(1.15, 2.05, .52, .92, -.22, .22, "dark", "Engine")
    rod((FX, .44, -.74), (FX, .44, .74), .08, "dark", "Front axle")
    rod((FX + .02, .68, 0), (FX + .02, .52, .60), .09, "dark", "Leaf spring", h=.05)
    rod((FX + .02, .68, 0), (FX + .02, .52, -.60), .09, "dark", h=.05)
    for s in LR:
        rod((1.35, .50, s * .30), (FX, .45, s * .60), .045, "dark", "Struts of the front axle")
        both(1.75, 2.28, .52, .60, .27, .33, "dark", "Frame") if s > 0 else None
    cyl((1.12, .56, -.68), (1.12, .56, -.90), .10, .10, 8, "exhaust", "Silencer", flat=1)
    rod((1.18, .50, -.86), (1.34, .42, -.93), .045, "exhaust")


def front(car, flak):
    box, side, rod, sheet, sheets, prism, both, strip = car.box, car.side, car.rod, car.sheet, car.sheets, car.prism, car.both, car.strip
    box(2.27, 2.33, .54, .62, -.66, .66, "paint", "Bumper")
    for s in LR:
        rod((2.32, .57, s * .385), (2.47, .57, s * .385), .035, "steel", "Towing hooks in front")
        rod((2.46, .555, s * .385), (2.46, .66, s * .385), .03, "steel", up=(1, 0, 0))
        rod((2.30, .62, s * .88), (2.31, 1.12, s * .90), .016, "steel", "Width indicators", up=(0, 0, 1))
        rod((2.30, .58, s * .64), (2.30, .63, s * .88), .022, "steel")
        box(2.29, 2.33, 1.12, 1.16, s * .90 - .02, s * .90 + .02, "ball")
    # grille in its frame, leaning back
    G0, G1 = 2.345, 2.285
    prism([(G0, .62, -.33), (G0, .62, .33), (G1, 1.17, .33), (G1, 1.17, -.33)], [(G0 - .06, .62, -.33), (G0 - .06, .62, .33), (G1 - .06, 1.17, .33), (G1 - .06, 1.17, -.33)], "grille", "Grille")
    for s in LR:
        prism([(G0 + .018, .58, s * .33), (G0 + .018, .58, s * .385), (G1 + .018, 1.235, s * .385), (G1 + .018, 1.235, s * .33)],
              [(G0 - .08, .58, s * .33), (G0 - .08, .58, s * .385), (G1 - .08, 1.235, s * .385), (G1 - .08, 1.235, s * .33)], note="Surround of the grille")
        prism([(G0 + .010, .62, s * .105), (G0 + .010, .62, s * .125), (G1 + .010, 1.17, s * .125), (G1 + .010, 1.17, s * .105)],
              [(G0 - .01, .62, s * .105), (G0 - .01, .62, s * .125), (G1 - .01, 1.17, s * .125), (G1 - .01, 1.17, s * .105)])
    side([(2.22, 1.17), (2.30, 1.17), (2.295, 1.235), (2.215, 1.255)], -.33, .33, note="Surround of the grille")
    side([(2.265, .58), (2.363, .58), (2.363, .62), (2.265, .62)], -.33, .33, note="Surround of the grille")
    # the bonnet is a wedge that reaches the full width of the body at the cowl
    X0, X1, W0, W1, Y0, Y1 = .92, 2.24, .70, .375, 1.345, 1.25
    prism([(X0, .62, -W0), (X0, .62, W0), (X0, Y0 - .10, W0), (X0, Y0 - .10, -W0)], [(X1, .62, -W1), (X1, .62, W1), (X1, Y1 - .07, W1), (X1, Y1 - .07, -W1)], "bonnet", "Bonnet with its louvres")
    prism([(X0, Y0 - .10, -W0), (X0, Y0 - .10, W0), (X0, Y0, W0 - .09), (X0, Y0, -W0 + .09)], [(X1, Y1 - .07, -W1), (X1, Y1 - .07, W1), (X1, Y1, W1 - .05), (X1, Y1, -W1 + .05)], "bonnet")
    prism([(X0, Y0, -W0 + .09), (X0, Y0, W0 - .09), (X0, Y0 + .02, .26), (X0, Y0 + .02, -.26)], [(X1, Y1, -W1 + .05), (X1, Y1, W1 - .05), (X1, Y1 + .012, .12), (X1, Y1 + .012, -.12)], "bonnet")
    car.cyl((2.19, 1.25, 0), (2.19, 1.30, 0), .038, .038, 6, "steel", "Cap of the radiator")
    for s in LR:
        for x in (1.20, 1.95):
            t = (x - X0) / (X1 - X0)
            z = W0 + (W1 - W0) * t
            rod((x, 1.10 - .05 * t, s * (z + .005)), (x, 1.19 - .05 * t, s * (z + .005)), .022, "steel", "Locks of the bonnet", up=(1, 0, 0))
    # cowl up to the windscreen
    sheets([(.68, .96, .74), (X0, .96, W0), (X0, Y0 - .10, W0), (.68, 1.26, .74)], .025, "paint", "Cowl", inside=(.7, 1.1, 0))
    sheets([(.68, 1.26, .74), (X0, Y0 - .10, W0), (X0, Y0, W0 - .09), (.68, 1.385, .66)], .025, "paint", "Cowl", inside=(.7, 1.1, 0))
    sheet([(.68, 1.385, -.66), (.68, 1.385, .66), (X0, Y0 + .004, W0 - .09), (X0, Y0 + .004, -W0 + .09)], .025, "paint", "Cowl", inside=(.7, 1.1, 0))
    # mudguards of the front wheels with their inner side
    ARCH = [(1.37, .58), (1.44, .80), (1.58, .97), (1.80, 1.075), (2.02, 1.09), (2.25, 1.03), (2.44, .88)]
    strip(ARCH, .55, .885, .022, "guard", "Front mudguards")
    for (x0, y0), (x1, y1) in zip(ARCH, ARCH[1:]):  # rounded shoulder
        sheets([(x0, y0, .880), (x1, y1, .880), (x1, y1 - .05, .945), (x0, y0 - .05, .945)], .018, "guard", inside=((x0 + x1) / 2, .4, .8))
    for s in LR:
        side([(1.44, .60), (2.24, .60), (2.24, .99), (1.50, .84)], *sorted((s * .55, s * .565)), "guard", "Inner side of the mudguards")
        side([(1.50, .84), (2.24, .99), (2.02, 1.07), (1.68, 1.0)], *sorted((s * .55, s * .565)), "guard")
        car.plan([(1.15, s * .60), (2.24, s * .36), (2.24, s * .56), (1.15, s * .72)], .60, .62, "guard", "Plates beside the engine")
        car.lamp((2.38, 1.06, s * .44), .085, .15)
        rod((2.30, .80, s * .44), (2.30, .99, s * .44), .03, "steel", up=(1, 0, 0))
    car.notek((2.28, 1.09, -.76))
    box(2.335, 2.347, .42, .545, -.28125, .28125, "plate", "Number plates", rows=1)
    # steps up to the driver in front of the track guards
    for s in LR:
        side([(.98, .97), (1.02, .99), (1.20, .58), (1.17, .56)], *sorted((s * .58, s * .945)), "guard", "Front of the track guards")


def driver(car, back=1.30):
    """Floor, dashboard, pedals, levers, two seats and the steering wheel on the left."""
    box, side, rod, sbox = car.box, car.side, car.rod, car.sbox
    box(-.02, .92, .62, .66, -.64, .64, "floor", "Floor in front of the driver")
    side([(.88, .66), (.93, .66), (.93, 1.33), (.88, 1.33)], -.66, .66, "inside", "Bulkhead of the engine")
    side([(.69, 1.18), (.90, 1.12), (.90, 1.34), (.69, 1.365)], -.65, .65, "inside", "Dashboard")
    box(.675, .692, 1.215, 1.315, -.22, .22, "dial", "Instruments")
    for s in LR:
        sbox(s, .08, .55, .66, .80, .17, .60, "inside", "Seats of driver and co-driver")
        side([(.07, .80), (.58, .80), (.58, .90), (.07, .87)], *sorted((s * .17, s * .61)), "leather", "Seats of driver and co-driver")
        side([(.04, .88), (.13, .88), (.04, back), (-.03, back - .02)], *sorted((s * .17, s * .61)), "leather")
    car.steering_wheel((.52, 1.27, -.39), .19, (.86, .98, -.39))
    rod((.52, .66, -.04), (.42, 1.06, -.05), .020, "steel", "Gear levers")
    rod((.58, .66, .04), (.51, .98, .04), .020, "steel")
    box(.40, .44, 1.06, 1.10, -.07, -.03, "rubber")
    for z in (-.51, -.39, -.27):
        box(.84, .86, .74, .84, z - .03, z + .03, "rubber", "Pedals")


def windscreen(car, flat, up, both_ways):
    for only, lo, hi in both_ways:
        if not only:
            continue
        extra = dict(only=only)
        for x, y in (lo, hi):
            car.rod((x, y, -.70), (x, y, .70), .030, "paint", "Windscreen", **extra)
        for z in (-.69, 0, .69):
            car.rod((*lo, z), (*hi, z), .030, "paint", up=(0, 0, 1), **extra)
        for s in LR:
            car.sheet([(*lo, s * .015), (*lo, s * .675), (*hi, s * .675), (*hi, s * .015)], .012, "glass", "Windscreen", inside=(-.5, .2, 0) if only is flat else (-.3, 1.5, 0), **extra)
    for s in LR:
        if up:
            car.rod((.765, 1.745, s * .30), (.82, 1.55, s * .20), .012, "rubber", "Wipers", only=up)
        car.rod((.80, 1.25, s * .73), (.84, 1.42, s * .83), .014, "steel", "Mirrors")
        car.cyl((.835, 1.45, s * .84), (.85, 1.45, s * .84), .065, .065, 8, "mirror")


def track_guards(car, rear):
    """Boxes over the tracks, closed at the side, on which the crew steps."""
    for s in LR:
        car.sbox(s, rear, 1.0, .945, .98, .62, .945, "guard", "Track guards")
        car.sbox(s, rear, 1.0, .77, .945, .915, .945, "paint", "Sides of the track guards")
        car.sbox(s, rear, 1.0, .64, .945, .62, .645, "inside")
        car.sbox(s, rear, rear + .025, .77, .945, .645, .915, "paint", "Sides of the track guards")
    car.both(-2.20, 1.0, .755, .775, .57, .945, "dark", "Underside of the track guards")


def pick(car):
    """Lies on the left track guard."""
    car.rod((-1.60, 1.0, -.84), (-.80, 1.0, -.84), .032, "wood", "Pick")
    car.rod((-.83, 1.0, -.935), (-.83, 1.0, -.72), .032, "steel")
    for x in (-1.35, -1.0):
        car.box(x, x + .03, .98, 1.022, -.865, -.815, "steel")


def tractor(car):
    """Six men sit on two benches along the sides, rifles and load between them and the front seats."""
    box, side, rod, cyl, sbox, both, sheet, sheets = car.box, car.side, car.rod, car.cyl, car.sbox, car.both, car.sheet, car.sheets
    track_guards(car, -2.25)
    box(-2.22, -.02, .56, .60, -.62, .62, "floor", "Floor")
    box(-2.25, -2.22, .60, 1.27, -.68, .68, "paint", "Rear wall", rear=1)
    for s in LR:
        sbox(s, -1.92, -.42, .60, .77, .27, .62, "paint", "Boxes under the benches", lid=1)
        sbox(s, -1.94, -.40, .77, .84, .25, .63, "leather", "Benches")
        for x0, x1 in ((-2.25, -1.50), (-.40, -.04)):  # upright side pieces
            sbox(s, x0, x1, .98, 1.27, .655, .68, "paint", "Side pieces")
        for x0, x1 in ((-1.48, -.98), (-.94, -.44)):  # rails on which the men lean
            rod((x0, 1.27, s * .675), (x1, 1.27, s * .675), .024, "steel", "Rails of the benches")
            for x in (x0, x1):
                rod((x, .97, s * .675), (x, 1.28, s * .675), .024, "steel", up=(0, 0, 1))
        sbox(s, -1.44, -.46, 1.03, 1.22, .655, .675, "leather", "Backs of the benches")
        sbox(s, -2.20, -1.96, .60, 1.16, .30, .64, "crate", "Boxes of ammunition")
    box(-.38, -.35, .60, 1.25, -.655, .655, "paint", "Wall behind the front seats")
    box(-.35, -.06, .66, .80, -.655, .655, "paint", "Racks of the rifles")
    for s in LR:
        for z in (.12, .25, .38, .51):
            rod((-.20, .80, s * z), (-.20, 1.10, s * z), .05, "wood", "Rifles in their rack", up=(0, 0, 1))
            rod((-.20, 1.10, s * z), (-.20, 1.62, s * z), .022, "gun", up=(0, 0, 1))
        sbox(s, -.235, -.165, 1.16, 1.19, .07, .56, "steel", "Racks of the rifles")
    car.can((-2.08, .60, .0), False)
    # top of canvas on its bows
    ROOF, SH = [(.76, 1.80), (.12, 1.92), (-.63, 1.955), (-1.42, 1.945), (-2.24, 1.84)], .09
    up = dict(only=CLOSED)
    for (x0, y0), (x1, y1) in zip(ROOF, ROOF[1:]):
        sheet([(x0, y0, -.62), (x0, y0, .62), (x1, y1, .62), (x1, y1, -.62)], .020, "canvas", "Top", inside=(-1, 1.2, 0), cloth="top", **up)
        for s in LR:
            sheet([(x0, y0, s * .62), (x0, y0 - SH, s * .735), (x1, y1 - SH, s * .735), (x1, y1, s * .62)], .020, "canvas", inside=(-1, 1.2, 0), cloth="top", **up)
            sheet([(x1, y1 - SH - .07, s * .738), (x0, y0 - SH - .07, s * .738), (x0, y0 - SH, s * .735), (x1, y1 - SH, s * .735)], .016, "canvas", inside=(-1, 1.2, 0), cloth="side", **up)
    for s in LR:
        sheet([(-2.25, 1.25, s * .69), (-1.52, 1.25, s * .69), (-1.42, 1.945 - SH, s * .735), (-2.24, 1.84 - SH, s * .735)], .020, "canvas", inside=(-1, 1.2, 0), cloth="side", **up)
        for x, y in ROOF[1:4]:
            rod((-1.90 if x < -1 else x, 1.0, s * .70), (x, y - SH - .02, s * .705), .024, "steel", "Bows of the top", up=(1, 0, 0), **up)
            rod((x, y - SH - .02, s * .705), (x, y - .035, s * .60), .024, "steel", up=(1, 0, 0), **up)
    for x, y in ROOF[1:4]:
        rod((x, y - .035, -.60), (x, y - .035, .60), .024, "steel", up=(1, 0, 0), **up)
    sheet([(-2.27, 1.25, -.69), (-2.27, 1.25, .69), (-2.245, 1.75, .735), (-2.245, 1.75, -.735)], .020, "canvas", "Top", inside=(-1, 1.2, 0), cloth="rear", **up)
    sheet([(-2.245, 1.75, -.735), (-2.245, 1.75, .735), (-2.24, 1.84, .62), (-2.24, 1.84, -.62)], .020, "canvas", inside=(-1, 1.2, 0), cloth="rear", **up)
    down = dict(only=OPEN)
    for x0, x1, y0, y1, w in ((-2.47, -2.10, 1.28, 1.37, .70), (-2.43, -2.14, 1.37, 1.44, .66)):
        box(x0, x1, y0, y1, -w, w, "canvas", "Top, folded", fold=1, **down)
    for z in (-.4, .4):
        box(-2.40, -2.17, 1.44, 1.45, z - .02, z + .02, "strap", **down)
    # rear
    box(-2.285, -2.255, .98, 1.1675, -.665, -.285, "plate", "Number plates", rows=2)
    box(-2.30, -2.25, .80, .88, -.90, -.77, "tail", "Rear lights")
    box(-2.30, -2.25, .80, .88, .72, .86, "tail")
    ring = [(-2.35, .95 + .25 * np.sin(t), .06 + .25 * np.cos(t)) for t in np.radians(np.arange(0, 360, 45) + 22.5)]
    for a, b in zip(ring, ring[1:] + ring[:1]):
        rod(a, b, .035, "cable", "Tow rope", up=(1, 0, 0))
    for z in (-.12, .24):
        rod((-2.25, 1.14, z), (-2.38, 1.15, z), .03, "steel", "Hooks of the tow rope")
    for s in LR:
        sbox(s, -1.95, -1.91, .80, .90, .945, .96, "steel", "Clamps")
    car.shovel((-1.60, .86, .965), .85, 1)
    pick(car)


def platform(car):
    """Flat platform whose sides and rear fold down, and the anti-aircraft gun on it."""
    box, side, rod, cyl, sbox, both = car.box, car.side, car.rod, car.cyl, car.sbox, car.both
    track_guards(car, -2.20)
    X0, X1, Z, Y = -2.28, -.10, 1.04, 1.055
    box(X0, X1, 1.005, Y, -Z, Z, "floor", "Platform")
    for x in (-2.1, -1.5, -.9, -.3):
        box(x - .03, x + .03, .975, 1.005, -Z + .02, Z - .02, "dark", "Beams of the platform")
    box(-2.20, -.10, .60, .975, -.60, .60, "dark", "Underside of the platform")
    box(-.13, -.10, 1.055, 1.19, -.66, .66, "paint", "Wall behind the front seats")  # low enough for the shield that turns above it
    box(-.10, -.02, .60, 1.005, -.62, .62, "inside", "Wall behind the front seats")
    for s in LR:
        rod((-.115, 1.05, s * .84), (-.115, 1.205, s * .84), .035, "steel", "Rail behind the seats", up=(0, 0, 1))
        rod((-.115, 1.19, s * .66), (-.115, 1.19, s * .86), .03, "steel")
        rod((-.10, 1.18, s * .84), (.06, .98, s * .84), .028, "steel")
    H = .42  # height of the folding sides, steel frames with wire mesh

    def frame(p, u, v, n, k, **extra):
        """A side of the platform from the corner p along u and v, with k fields."""
        p, u, v, n = (np.array(q, float) for q in (p, u, v, n))
        L, w = np.linalg.norm(u), .035
        e, f = u / L, v / np.linalg.norm(v)
        for q in (p + f * w / 2, p + v - f * w / 2):
            rod(q, q + u, w, "paint", "Sides of the platform", up=n, **extra)
        for i in range(k + 1):
            q = p + e * (w / 2 + (L - w) * i / k)
            rod(q + f * w, q + v - f * w, w, "paint", up=n, **extra)
        car.prism([p + n * .004, p + u + n * .004, p + u + v + n * .004, p + v + n * .004], [p - n * .004, p + u - n * .004, p + u + v - n * .004, p + v - n * .004], "mesh", "Wire of the sides", **extra)

    for s in LR:
        frame((X0, Y, s * (Z - .02)), (X1 - X0, 0, 0), (0, H, 0), (0, 0, s), 4, only=BOARDS_UP)
        frame((X0, Y - .02, s * (Z + .005)), (X1 - X0, 0, 0), (0, 0, s * H), (0, 1, 0), 4, only=BOARDS_DOWN)
        for x in (-2.0, -1.19, -.38):
            sbox(s, x - .05, x + .05, 1.00, 1.05, Z, Z + .03, "steel", "Hinges of the sides")
    frame((X0 + .02, Y, -Z + .05), (0, 0, 2 * Z - .10), (0, H, 0), (-1, 0, 0), 4, only=BOARDS_UP)
    frame((X0 - .005, Y - .02, -Z + .05), (0, 0, 2 * Z - .10), (-H, 0, 0), (0, 1, 0), 4, only=BOARDS_DOWN)
    # ready bins with magazines of 20 rounds along the front of the platform and on the front panel
    for s in LR:
        for z in (.50, .76):
            box(-.40, -.16, Y, Y + .125, *sorted((s * (z - .11), s * (z + .11))), "ammobin", "Chests for magazines")
            box(-.41, -.15, Y + .125, Y + .145, *sorted((s * (z - .12), s * (z + .12))), "ammolid")
    # rack for the gun crew's rifles and the rear of the chassis
    for s in LR:
        rod((.02, .99, s * .74), (.62, .99, s * .74), .05, "wood", "Rifles on the track guards")
        rod((.30, 1.01, s * .74), (.92, 1.01, s * .74), .02, "gun")
    box(-2.285, -2.255, .78, .9675, -.60, -.225, "plate", "Number plates", rows=2)
    box(-2.30, -2.20, .82, .90, -.90, -.77, "tail", "Rear lights")
    box(-2.30, -2.20, .82, .90, .72, .86, "tail")
    car.shovel((-1.60, .86, .965), .85, 1)
    pick(car)
    # the gun: its base with three feet stands on the platform
    g = Mount(car, (GUN, Y - .055, 0))
    g.section("bodyModel")
    g.cyl((0, .055, 0), (0, .128, 0), .50, .50, 12, "cast", "Base of the gun")
    g.plan([(-.94, -.075), (-.30, -.27), (-.30, .27), (-.94, .075)], .060, .122, "paint", "Base of the gun")
    gun = Mount(car, (GUN - FLAK38["turntable"], Y - .055 + .128 - FLAK38["floor"], 0))
    flak_guns.flak38_mount(gun, seat=SEAT)
    flak_guns.flak38_shield(gun, sight=True, only=SHIELD)
    flak_guns.flak38_details(gun, only=SHIELD)
    flak_guns.flak38_cradle(gun)
    flak_guns.flak38_net(gun)
    flak_guns.flak38_gun(gun)
    gun.section("bodyModel")
    return gun


def build(kind):
    flak = kind == "sdkfz_10_5"
    car = Truck(cabin=(.3, 1.1, 0), rear_wheels=False)
    chassis(car)
    front(car, flak)
    driver(car, 1.19 if flak else 1.30)
    upright, folded = ((.90, 1.40), (.76, 1.79)), ((.92, 1.40), (1.33, 1.375))
    if flak:
        windscreen(car, None, None, [(("yellow", "grey", "tricolour", "winter"), *folded)])
        gun = platform(car)
        trunnion, bore = tuple(gun.at), gun.p(FLAK38["muzzle"], 0.)
    else:
        up = tuple(n for n in (*CLOSED, *OPEN) if n not in FLAT)
        windscreen(car, FLAT, up, [(up, *upright), (FLAT, *folded)])
        tractor(car)
        trunnion = bore = None
    car.tow_hook(HOOK)
    car.rod((HOOK[0] + .16, HOOK[1], 0), (-2.25, HOOK[1], 0), .07, "steel")
    front_wheels(car, FX)
    gear = Gear(car, (.10, -.25, -.61, -.95, -1.30), (.63, .445), (-1.74, .45))
    return SimpleNamespace(kind=kind, tank=car, units=car.U, parts=car.parts(), trunnion=trunnion, bore=bore, gear=gear, TR=gear.TR, links=gear.links, mg=None, bow=None, gunscale=1.)


if __name__ == "__main__":
    for kind in KINDS:
        v = build(kind)
        print("==", kind)
        v.tank.report(ignore=("rod",))
        for name in ("grey", "tricolour"):
            print(name, len(v.tank.scene(variant=name)), end=" ")
        v.gear.report()
        print("hook", v.tank.hook_units(HOOK), "trunnion", v.trunnion, "muzzle", v.bore)
