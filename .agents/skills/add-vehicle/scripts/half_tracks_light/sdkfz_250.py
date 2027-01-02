"""The light armoured half-track Sd.Kfz. 250 Ausf. B with its simplified hull, as 250/1, 250/7, 250/8, 250/9 and 250/10. Metres: x forward from the origin of the reference mesh, y above
the ground, z to the right.

The /8 and the /9 with the hexagonal turret exist on this hull only, so that all versions share it. Length, width, wheelbase and running gear were measured on a mesh of the
Ausf. A, whose chassis is the same, and checked against the published 4.56 x 1.945 x 1.66 m; the plates of the Ausf. B follow photographs. Run this file to print box counts, sizes and links."""
from types import SimpleNamespace

import numpy as np

from demag import LR, Gear, front_wheels
from light_mortar import GRW34, base_plate, mortar_barrel, mortar_base, mortar_bipod, round34
from light_pak36 import PAK36, pak36_barrel, pak36_cradle, pak36_mount, pak36_shield
from truck_parts import Truck
from at_guns import Mount, handwheel

KINDS = ("sdkfz_250_1", "sdkfz_250_7", "sdkfz_250_8", "sdkfz_250_9", "sdkfz_250_10")
FX = 1.77
T, FLOOR, INSIDE = .025, .62, (-.9, 1.0, 0)
LOW, TOP, SILL = 1.10, 1.60, .79  # edges of the side: on the lockers, at the open top; lower edge of the lockers
rear = lambda y: -2.265 + (y - .60) * .176
A, B, C, D, E = (.304, 1.30, .862), (.42, LOW, .97), (1.16, .93, .80), (2.196, .93, .50), (2.14, 1.13, .43)
F = (2.33, .45, .42)
SIDE = [(rear(LOW), LOW, .97), B, (.13, TOP, .70), (rear(TOP), TOP, .70)]
SCREEN = [(A[0], A[1], -A[2]), A, (.13, TOP, .70), (.13, TOP, -.70)]
DECK = [(A[0], A[1], -A[2]), (E[0], E[1], -E[2]), E, A]
FORK, REST, POST = np.array((-.06, 1.86, 0)), np.array((-1.92, 1.895, 0)), -2.02  # points in which the machine guns turn and pitch; post of the rear one
ASIDE = np.array((-1.74, 1.895, -.40))  # the same beside the barrel of the mortar
LEFT = np.array((-1.92, 1.895, -.40))  # and with the gunner beside the one at the front
RING = -1.0  # axis of the turret of the 250/9


def on(points, u, v, out=0., inside=INSIDE):
    """Point of a plate at the parts u and v of its two directions, out metres off its surface."""
    a, b, c, d = np.array(points, float)
    n = np.cross(c - a, d - b)
    n /= np.linalg.norm(n)
    n = -n if n @ (a - np.array(inside)) < 0 else n
    return (a + (b - a) * u) * (1 - v) + (d + (c - d) * u) * v + n * out


class Armoured(Truck):
    def plate(self, points, t=T, material="paint", note=None, inside=INSIDE, **extra):
        """An armour plate with its four outer corners in order. Its inner face, which looks at the point inside, gets the paint of the inside."""
        q = np.array(points, float)
        n = np.cross(q[2] - q[0], q[3] - q[1])
        n /= np.linalg.norm(n)
        n = -n if n @ (np.array(inside) - q.mean(0)) < 0 else n
        return self.prism(q, q + n * t, material, note, **{"inward": n, **extra})

    def plates(self, points, t=T, material="paint", note=None, inside=INSIDE, **extra):
        for s in LR:
            self.plate([(x, y, s * z) for x, y, z in points], t, material, note, (inside[0], inside[1], s * inside[2]), **extra)

    def patch(self, points, u0, u1, v0, v1, t, material="paint", note=None, sink=.004, inside=INSIDE, **extra):
        """A thin piece that lies on a part of a plate."""
        uv = ((u0, v0), (u1, v0), (u1, v1), (u0, v1))
        return self.prism([on(points, u, v, -sink, inside) for u, v in uv], [on(points, u, v, t, inside) for u, v in uv], material, note, **extra)


def mirror(s, points):
    return [(x, y, s * z) for x, y, z in points]


# ------------------------------------------------------------------ the shared vehicle
def hull(car):
    """Lower hull, sides, rear beside the door, bonnet and nose."""
    box, side, plan, prism = car.box, car.side, car.plan, car.prism
    side([(-2.02, .36), (-.90, .32), (-.90, FLOOR), (-2.02, FLOOR)], -.55, .55, "under", "Lower hull")
    side([(rear(.56), .56), (-2.02, .36), (-2.02, FLOOR), (rear(FLOOR), FLOOR)], -.55, .55, "under", "Lower hull")
    box(-.90, .42, .32, .47, -.55, .55, "under", "Lower hull")  # lower floor of driver and commander
    car.both(-.90, .42, .47, FLOOR, .52, .55, "under")
    box(-.92, -.90, .47, FLOOR, -.52, .52, "inside")
    prism([(.42, .32, -.55), (1.30, .32, -.42), (1.30, .72, -.46), (.42, .72, -.55)], [(.42, .32, .55), (1.30, .32, .42), (1.30, .72, .46), (.42, .72, .55)], "under", "Lower hull")
    prism([(1.30, .32, -.42), (2.33, .44, -.40), (2.26, .70, -.42), (1.30, .72, -.46)], [(1.30, .32, .42), (2.33, .44, .40), (2.26, .70, .42), (1.30, .72, .46)], "under", "Lower hull")
    box(.395, .42, .47, 1.24, -.74, .74, "inside", "Bulkhead of the engine")
    car.plates(SIDE, note="Upper side")
    for s in LR:
        # stowage lockers over the tracks, as long as the crew compartment, with two doors
        z0, z1 = sorted((s * .58, s * .97))
        box(-2.20, .42, SILL, LOW, z0, z1, "paint", "Lockers")
        prism([(.42, SILL, s * .58), (.42, SILL, s * .97), (.42, LOW, s * .97), (.42, LOW, s * .58)], [(1.12, .89, s * .58), (1.12, .89, s * .97), (1.12, .94, s * .97), (1.12, .94, s * .58)], "paint", "Lockers")
        for m in (-1.52, -.36):
            car.sbox(s, m - .50, m + .50, SILL + .045, LOW - .04, .965, .982, "flap", "Doors of the lockers")
            car.sbox(s, m - .035, m + .035, .935, .975, .978, .996, "steel")
            for k in (-.33, .33):
                car.sbox(s, m + k - .05, m + k + .05, LOW - .055, LOW - .025, .968, .992, "steel")
        car.sbox(s, -2.20, .395, FLOOR, LOW, .55, .58, "inside", "Inner wall")
        # rear beside the door: over and under its widest line
        car.plate(mirror(s, [(rear(LOW), LOW, .44), (rear(LOW), LOW, .97), (rear(TOP), TOP, .70), (rear(TOP), TOP, .44)]), note="Rear plate")
        car.plate(mirror(s, [(rear(.64), .64, .44), (rear(.64), .64, .58), (rear(SILL), SILL, .97), (rear(SILL), SILL, .44)]), note="Rear plate")
        car.plate(mirror(s, [(rear(SILL), SILL, .44), (rear(SILL), SILL, .97), (rear(LOW), LOW, .97), (rear(LOW), LOW, .44)]), note="Rear plate")
        box(-2.235, -2.19, SILL, LOW, *sorted((s * .58, s * .96)), "paint")
        # bonnet
        car.plate(mirror(s, [A, B, C, D]), note="Bonnet side", inside=(1.2, .6, 0), inward=np.zeros(3))
        car.plate(mirror(s, [A, D, D, E]), note="Bonnet side", inside=(1.2, .6, 0), inward=np.zeros(3))
        car.plate(mirror(s, [(.42, .62, .56), F, D, (1.12, .93, .80)]), t=.02, material="under", note="Beside the engine", inside=(1.2, .7, 0))
    car.plate([(rear(.56), .56, -.55), (rear(.56), .56, .55), (rear(.64), .64, .58), (rear(.64), .64, -.58)], note="Rear plate")
    car.plate(DECK, note="Bonnet", inside=(1.2, .6, 0), inward=np.zeros(3))
    car.plate([(E[0], E[1], -E[2]), E, D, (D[0], D[1], -D[2])], note="Nose", inside=(1.2, .6, 0), inward=np.zeros(3))
    car.plate([(D[0], D[1], -D[2]), D, F, (F[0], F[1], -F[2])], note="Nose", inside=(1.2, .6, 0), inward=np.zeros(3))
    # lids on the bonnet and the cover of the radiator
    k = lambda x: (x - A[0]) / (E[0] - A[0])
    half = lambda x: A[2] + (E[2] - A[2]) * k(x)
    for s in LR:
        q = [on(DECK, k(x), .5 + s * z / (2 * half(x)), 0, (1.2, .6, 0)) for x, z in ((.86, .02), (1.72, .02), (1.72, .36), (.86, .55))]
        prism([p - (0, .004, 0) for p in q], [p + (0, .014, 0) for p in q], "lid", "Lids of the engine")
        for x, z in ((1.0, .48), (1.58, .36)):
            p = on(DECK, k(x), .5 + s * z / (2 * half(x)), .018, (1.2, .6, 0))
            car.rod(p - (0, 0, .05), p + (0, 0, .05), .07, "steel", "Hinges", h=.025)
    p = on(DECK, k(1.90), .5, 0, (1.2, .6, 0))
    car.cyl(p, p + (0, .026, 0), .075, .065, 8, "lid", "Cap of the radiator")
    p = np.array((F[0] - .045, .62, 0))
    car.cyl(p - (.02, 0, 0), p + (.022, .006, 0), .05, .05, 8, "lid", "Cover of the starting crank")


def outside(car, aerial=1):
    """Mudguards, lamps, tools, tow hooks, exhaust, number plates."""
    box, rod, cyl = car.box, car.rod, car.cyl
    arch = [(1.10, .78), (1.28, .955), (2.20, .955), (2.33, .84)]
    car.strip(arch, .52, .965, .02, "guard", "Mudguards")
    car.lip(arch[1:3], .967, .05)
    for s in LR:
        rod((1.30, .70, s * .44), (1.30, .93, s * .70), .025, "steel", "Struts of the mudguards")
        rod((2.24, .94, s * .90), (2.24, 1.10, s * .90), .022, "steel", "Width indicators")
        rod((2.24, 1.10, s * .90), (2.24, 1.34, s * .945), .014, "steel", up=(1, 0, 0))
        box(2.222, 2.258, 1.33, 1.366, s * .948 - .018, s * .948 + .018, "ball")
        rod((2.20, .53, s * .34), (2.40, .50, s * .34), .04, "steel", "Tow hooks")
        rod((2.39, .49, s * .34), (2.39, .58, s * .34), .035, "steel", up=(1, 0, 0))
    car.lamp((2.18, 1.07, -.70), .085, .14)
    rod((2.10, .95, -.70), (2.10, 1.02, -.70), .03, "steel")
    car.notek((2.10, 1.03, .70))
    rod((2.24, 1.14, -.91), (2.20, 1.22, -1.0), .014, "steel", "Mirror")
    cyl((2.185, 1.27, -1.005), (2.20, 1.27, -1.005), .06, .06, 8, "mirror")
    for s, name in ((1, "Spade"), (-1, "Pick")):
        rod((1.36, .975, s * .84), (1.90, .975, s * .84), .032, "wood", name)
        for x in (1.48, 1.72):
            box(x, x + .03, .955, 1.0, *sorted((s * .81, s * .87)), "steel")
    box(1.88, 2.06, .96, .98, .75, .93, "steel", "Spade")
    rod((1.87, .98, -.94), (1.87, .98, -.72), .032, "steel", "Pick")
    cyl((.95, .44, .60), (.95, .44, .88), .085, .085, 8, "exhaust", "Silencer", flat=1)
    rod((.95, .44, .88), (.80, .40, .955), .045, "exhaust")
    rod((.75, .48, .50), (.95, .46, .62), .05, "exhaust")
    nose = np.array((D[0] - F[0], D[1] - F[1], 0)) / np.hypot(D[0] - F[0], D[1] - F[1])
    p = np.array((F[0], F[1], 0)) + nose * .34 + np.array((nose[1], -nose[0], 0)) * .008
    rod(p - (0, 0, .2825), p + (0, 0, .2825), .012, "plate", "Number plates", up=nose, h=.125)
    # rear
    X = rear(.94) - .02
    box(X - .012, X, .84, 1.0275, -.935, -.56, "plate", "Number plates", rows=2)
    box(X - .03, X, .86, .94, .74, .90, "tail", "Rear lights")
    box(-2.30, -2.22, .50, .60, -.10, .10, "steel", "Towing hook")
    rod((-2.28, .55, 0), (-2.40, .55, 0), .07, "steel")
    for y in (.51, .59):
        rod((-2.38, y, 0), (-2.46, y, 0), .08, "steel", h=.025)
    rod((-2.43, .47, 0), (-2.43, .66, 0), .028, "steel", up=(1, 0, 0))
    # aerial in its rubber foot on the left or the right side
    p = on(mirror(aerial, SIDE), .88, .84)
    box(p[0] - .05, p[0] + .05, p[1] - .01, p[1] + .01, *sorted((p[2] - aerial * .03, p[2] + aerial * .07)), "steel", "Aerial")
    q = p + (0, 0, aerial * .035)
    cyl(q + (0, .01, 0), q + (0, .17, 0), .038, .022, 6, "rubber")
    rod(q + (0, .17, 0), q + (-.04, 1.45, 0), .012, "rod")


def front_plate(car, top=TOP):
    """The sloped plate before the driver with two raised visors, and the side visors."""
    openings = [(.5 - .33, .5 - .10), (.5 + .10, .5 + .33)]
    for u0, u1, v0, v1 in ((0, 1, 0, .22), (0, 1, .76, 1), (0, openings[0][0], .22, .76), (openings[0][1], openings[1][0], .22, .76), (openings[1][1], 1, .22, .76)):
        car.plate([on(SCREEN, u, v) for u, v in ((u0, v0), (u1, v0), (u1, v1), (u0, v1))], note="Driver's plate")
    for s in LR:
        u0, u1 = openings[s > 0]
        a = [on(SCREEN, u, v, .004) for u, v in ((u0 - .012, .78), (u1 + .012, .78))]
        b = [p + (.125, .04, 0) for p in a]
        car.prism([a[0], a[1], b[1], b[0]], [p + (-.006, .018, 0) for p in (a[0], a[1], b[1], b[0])], "flap", "Visors of driver and commander, raised")
        car.patch(SCREEN, u0 - .01, u1 + .01, .78, .88, .028, "steel")
        V = mirror(s, SIDE)
        car.patch(V, .872, .955, .50, .90, .016, "sidevisor", "Side visors")
        car.patch(V, .872, .955, .90, .97, .026, "steel")
        for u in (.10, .36, .62):
            p = on(V, u, .90, .012)
            car.rod(p - (.035, 0, 0), p + (.035, 0, 0), .016, "steel", "Hooks for the tarpaulin")


def rim(car, roof=.02):
    """Edge of the open top. roof: x to which the plate over driver and commander reaches."""
    car.box(roof, .135, TOP - .005, TOP + .02, -.70, .70, note="Roof")
    car.box(-2.085, -2.02, TOP - .005, TOP + .02, -.70, .70, note="Roof")
    car.both(-2.02, roof, TOP - .005, TOP + .02, .655, .70, note="Roof")


def door(car, angle, plate=False):
    """One large door, hung on its left edge. plate: with the base plate of the mortar."""
    hinge = np.array((rear(1.0), 1.0, -.44))
    axis = np.array((.176, 1., 0)) / np.hypot(.176, 1)
    t, n = -np.radians(angle), np.array((-1, .176, 0)) / np.hypot(.176, 1)

    def turned(points):
        q = np.array(points, float) - hinge
        return q * np.cos(t) + np.cross(axis, q) * np.sin(t) + np.outer(q @ axis, axis) * (1 - np.cos(t)) + hinge

    def lay(z0, z1, y0, y1, t0, t1, material, note=None, **extra):
        q = [np.array((rear(y), y, z)) for y, z in ((y0, z0), (y0, z1), (y1, z1), (y1, z0))]
        car.prism(turned([p + n * t0 for p in q]), turned([p + n * t1 for p in q]), material, note, **extra)

    inward = turned([hinge - n])[0] - hinge
    lay(-.436, .436, .65, TOP - .012, -.018, .012, "paint", "Rear door", inward=inward)
    for y in (.86, 1.36):
        lay(-.47, -.22, y - .025, y + .025, .010, .030, "steel", "Hinges")
    lay(.30, .33, 1.05, 1.18, .012, .045, "steel", "Handle")
    lay(-.20, .20, .90, 1.16, -.036, -.016, "satchel", "Pouch inside the door")
    if plate:
        base_plate(lay, 1.30, .04)


def doors(car, plate=False):
    for section, angle in (("bodyDoorCloseModel", 0), ("bodyDoorOpenModel", 112)):
        car.section(section)
        door(car, angle, plate)
    car.section("bodyModel")


def seat(car, x, z, floor, y, turned=0):
    """A seat with its backrest at the rear."""
    car.box(x - .18, x + .18, y - .07, y, z - .17, z + .17, "leather", "Seats")
    car.box(x - .12, x + .12, floor, y - .07, z - .11, z + .11, "steel")
    car.side([(x - .21, y), (x - .15, y), (x - .20, y + .40), (x - .26, y + .40)], z - .17, z + .17, "leather")


def driver(car):
    """Places of driver and commander."""
    box, rod, side = car.box, car.rod, car.side
    box(-.90, .395, .47, .478, -.52, .52, "floor", "Floor")
    box(-2.20, -.90, FLOOR, FLOOR + .008, -.55, .55, "floor", "Floor")
    side([(.24, 1.08), (.395, 1.06), (.395, 1.27), (.22, 1.28)], -.62, .62, "inside", "Dashboard")
    box(.222, .236, 1.11, 1.21, -.50, -.15, "dial", "Instruments")
    side([(-.62, .47), (.395, .47), (.395, .84), (-.28, .74)], -.11, .11, "inside", "Gearbox")
    rod((-.18, .74, .0), (-.14, .98, .02), .018, "steel", "Levers")
    box(-.155, -.125, .98, 1.01, .005, .035, "rubber")
    rod((-.30, .72, -.06), (-.36, .92, -.08), .018, "steel")
    for z in (-.44, -.34, -.22):
        box(.33, .36, .56, .66, z - .03, z + .03, "rubber", "Pedals")
    for s in LR:
        seat(car, -.38, s * .32, .47, .70)
    car.steering_wheel((.04, 1.02, -.32), .17, (.33, .98, -.32))
    # frames of the side
    for s in LR:
        for x in (-1.86, -.96, -.06):
            q = mirror(s, [(x - .02, LOW, .945), (x + .02, LOW, .945), (x + .02, TOP - .01, .685), (x - .02, TOP - .01, .685)])
            car.plate(q, .03, "inside", "Frames")


def rifles(car, s, xs):
    for x in xs:
        car.rod((x, 1.20, s * .875), (x + .30, 1.20, s * .875), .035, "wood", "Rifles", h=.075)
        car.rod((x + .30, 1.21, s * .875), (x + .68, 1.21, s * .875), .03, "wood", h=.04)
        car.rod((x + .68, 1.215, s * .875), (x + .92, 1.215, s * .875), .018, "gun")
        for k in (.22, .62):
            car.sbox(s, x + k - .01, x + k + .01, LOW, 1.235, .85, .905, "steel")


def bench(car, s, x0, x1):
    car.sbox(s, x0 + .03, x1 - .03, FLOOR, .86, .36, .55, "inside", "Benches")
    car.sbox(s, x0, x1, .86, .92, .28, .58, "leather")
    car.sbox(s, x0, x1, 1.0, 1.22, .575, .61, "leather")


def radio(car, x, s=1):
    car.sbox(s, x - .18, x + .18, LOW, LOW + .22, .58, .80, "radio", "Radio", dials=-s)
    car.sbox(s, x - .18, x + .18, LOW + .225, LOW + .30, .60, .74, "radio", dials=-s)


def front_gun(car):
    """Mount of the front machine gun with its tall, narrow shield. It turns with the gunner; the weapon is the handheld MG 42."""
    x, y, _ = FORK
    car.box(-.12, .10, TOP + .02, TOP + .04, -.10, .10, "steel", "Foot of the front mount")
    car.section("frontMountModel")
    car.rod((x, TOP + .035, 0), (x, y - .065, 0), .045, "steel", "Front mount with its shield", up=(0, 0, 1))
    car.box(x - .03, x + .03, y - .07, y - .05, -.045, .045, "steel")
    for s in LR:
        car.box(x - .02, x + .02, y - .055, y + .01, s * .036 - .006, s * .036 + .006, "steel")
        q = mirror(s, [(.22, 1.645, .055), (.10, 1.645, .36), (-.08, 2.02, .33), (.04, 2.06, .055)])
        car.plate(q, .012, "paint", "Shield", inside=(-1, 1.8, 0))
        car.rod((x + .01, y - .10, s * .02), (.115, y - .07, s * .16), .018, "steel", h=.018)
    car.plate([(.22, 1.645, -.055), (.22, 1.645, .055), (.155, 1.79, .055), (.155, 1.79, -.055)], .012, "paint", "Shield", inside=(-1, 1.8, 0))
    car.section("bodyModel")


def rear_gun(car, rest=REST):
    """Swinging arm of the anti-aircraft machine gun at the rear."""
    x, y, z = rest
    car.section("rearMountModel")
    car.box(x - .025, x + .025, y - .065, y - .04, z - .045, z + .045, "steel", "Fork of the rear mount")
    for s in LR:
        car.box(x - .02, x + .02, y - .05, y + .01, z + s * .036 - .006, z + s * .036 + .006, "steel")
    car.section("bodyModel")
    car.cyl((POST, TOP + .02, 0), (POST, TOP + .035, 0), .055, .055, 6, "steel", "Rear mount: post and arm")
    car.rod((POST, TOP + .02, 0), (POST, y - .04, 0), .05, "steel", up=(0, 0, 1))
    car.rod((POST, y - .08, 0), (x, y - .08, z), .028, "steel")
    car.rod((POST, TOP + .06, 0), (x + (-.12 if z else -.04), y - .09, z * .6), .020, "steel")


def belts(car, places):
    """Boxes of ammunition for the machine guns: x, y, z."""
    for x, y, z in places:
        car.box(x - .15, x + .15, y, y + .18, z - .05, z + .05, "ammobin", "Boxes of ammunition")
        car.box(x - .05, x + .05, y + .18, y + .195, z - .012, z + .012, "strap")


def mg42(m, x, y, z):
    """The machine gun 42 beside or over a gun, in the frame of its mount; x: front of the receiver."""
    m.box(x - .48, x, y - .05, y + .045, z - .030, z + .030, "gun", "MG 42")
    m.box(x - .30, x - .10, y + .045, y + .065, z - .034, z + .034, "gun")
    m.box(x, x + .46, y - .030, y + .032, z - .026, z + .026, "gun")
    m.cyl((x + .46, y, z), (x + .56, y, z), .022, .030, 6, "gun")
    m.box(x - .24, x - .12, y - .07, y + .03, z - .16, z - .030, "belt_drum", "Drum of the belt")


# ------------------------------------------------------------------ the versions
def personnel(car):
    """250/1: half a section of grenadiers with two machine guns."""
    rim(car)
    front_gun(car)
    rear_gun(car, LEFT)
    for s in LR:
        bench(car, s, -2.05, -.98)
        rifles(car, s, (-1.84, -.86))
    belts(car, ((-1.2, FLOOR, .12), (-1.2, FLOOR, .0), (-1.2, FLOOR, -.12), (-.72, .478, .44), (-.72, .478, -.44)))
    car.cyl((-2.10, .70, .36), (-2.10, 1.0, .36), .055, .055, 6, "extinguisher", "Fire extinguisher")
    car.can((-.72, LOW, .70), True, "Water canister")
    return dict(trunnion=None, bore=None)


def mortar(car):
    """250/7: the mortar in the middle of the compartment, its rounds in racks."""
    rim(car)
    rear_gun(car, ASIDE)
    at = (-1.64, .86, 0)
    m = Mount(car, at)
    mortar_base(m, FLOOR - at[1])
    mortar_bipod(m, .76 - at[1])
    mortar_barrel(m)
    car.section("bodyModel")
    car.box(-.97, -.68, .735, .76, -.50, .50, "floor", "Beam under the bipod")
    for s in LR:
        car.box(-.84, -.80, .47, .735, *sorted((s * .42, s * .48)), "paint")
    for s, x0, n in ((1, -2.08, 6), (-1, -2.08, 6)):  # racks with rounds over the lockers
        car.sbox(s, x0, x0 + n * .145, LOW, LOW + .03, .60, .80, "paint", "Racks of rounds")
        car.sbox(s, x0, x0 + n * .145, LOW + .15, LOW + .17, .60, .62, "paint")
        for i in range(n):
            round34(car, x0 + .0725 + i * .145, LOW + .03, s * .70, "shell" if s < 0 and i > 3 else "shellhe")
    for s in LR:
        car.sbox(s, -2.0, -1.62 if s > 0 else -1.3, FLOOR, .84, .36, .55, "ammobin", "Chests of rounds")
        car.sbox(s, -2.01, -1.61 if s > 0 else -1.29, .84, .86, .35, .56, "ammolid")
    rifles(car, 1, (-.95,))
    radio(car, -.62, -1)
    belts(car, ((-.72, .478, .44),))
    return dict(trunnion=at, bore=(at[0] + GRW34["muzzle"], at[1], 0))


def gun75(car):
    """250/8: the short 7.5 cm K 51 (Sf) L/24 behind an angled shield on the front of the compartment."""
    rim(car, -.02)
    at = (-.02, 1.82, 0)
    m = Mount(car, at)
    # beam over the compartment with the pivot
    car.box(-.30, .12, TOP - .07, TOP - .005, -.68, .68, "paint", "Beam of the gun")
    m.section("bodyModel")
    m.cyl((0, -.225, 0), (0, -.19, 0), .22, .22, 10, "steel", "Turntable")
    m.section("turretModel")
    m.box(-.24, .20, -.19, -.165, -.24, .24, "paint", "Saddle")
    for s in LR:
        m.side([(-.18, -.165), (.16, -.165), (.07, .05), (-.07, .05)], *sorted((s * .19, s * .23)), "paint", "Cheeks of the mount")
    # shield that turns with the gun: front with an opening, sides swept back
    lo, hi, x = -.185, .245, lambda y: .36 - (y + .185) * .28
    for s in LR:
        q = [(x(lo), lo, s * .155), (x(lo) - .03, lo, s * .44), (x(hi) - .03, hi, s * .38), (x(hi), hi, s * .155)]
        m.plate(q, .0145, "shield", "Shield of the gun", sight=s < 0)
        q = [(x(lo) - .03, lo, s * .44), (-.42, lo, s * .60), (-.34, hi - .10, s * .50), (x(hi) - .03, hi, s * .38)]
        m.plate(q, .012, "shield", wing=1)
    m.plate([(x(lo), lo, -.155), (x(lo), lo, .155), (x(-.10), -.10, .155), (x(-.10), -.10, -.155)], .0145, "shield")
    m.plate([(x(.13), .13, -.155), (x(.13), .13, .155), (x(hi), hi, .155), (x(hi), hi, -.155)], .0145, "shield")
    m.section("barrelModel")
    m.box(.16, .31, -.105, .135, -.15, .15, "cast", "Mantlet")
    m.box(-.72, .16, -.15, -.085, -.07, .07, "cradle", "Cradle with the recoil brake")
    m.cyl((0, -.03, -.19), (0, -.03, .19), .05, .05, 6, "steel", "Trunnions")
    for z in (-.15, .138):
        m.box(-.98, -.35, -.10, .12, z, z + .012, "paint", "Guard of the breech")
    m.box(-1.0, -.98, -.10, .12, -.15, .15, "paint")
    m.box(-.96, -.55, -.17, -.10, -.11, .11, "rodcase", "Bag for the cases")
    m.box(-.30, -.16, .06, .17, -.30, -.23, "gun", "Gun sight")
    m.cyl((-.36, .125, -.265), (-.28, .125, -.265), .03, .026, 6, "gun", eye=1)
    m.rod((-.22, .05, -.265), (-.22, .05, -.15), .03, "steel")
    m.section("animBarrelModel")
    m.box(-.62, -.40, -.11, .11, -.11, .11, "breech", "Breech of the 7.5 cm K 51", bore=0., chamber=.048)
    m.cyl((-.40, 0, 0), (.30, 0, 0), .090, .080, 8, "barrel", "7.5 cm K 51 L/24")
    m.cyl((.30, 0, 0), (.62, 0, 0), .080, .080, 10, "barrel")
    m.cyl((.62, 0, 0), (.69, 0, 0), .080, .058, 10, "barrel")
    m.cyl((.69, 0, 0), (1.18, 0, 0), .058, .056, 10, "barrel", mouth=.0375)
    handwheel(m, (-.40, -.06, -.32), (0, 0, 1), .09)
    handwheel(m, (-.32, -.14, -.40), (0, 1, 0), .08)
    m.section("turretModel")
    m.rod((-.10, -.10, -.20), (-.40, -.10, -.32), .03, "steel")
    m.section("barrelModel")
    mg42(m, .10, .325, 0)
    m.rod((-.05, .12, 0), (-.05, .28, 0), .035, "steel", "Bracket of the machine gun", up=(0, 0, 1))
    m.rod((.05, .12, 0), (.05, .30, 0), .03, "steel", up=(0, 0, 1))
    # twenty rounds in racks over the lockers and at the rear
    car.section("bodyModel")
    for s in LR:
        car.sbox(s, -1.95, -1.05, LOW, LOW + .05, .60, .85, "ammobin", "Racks of rounds")
        for i, (y, z) in enumerate(((1.20, .655), (1.20, .76), (1.30, .655))):
            for x in (-1.92, -1.46):
                car.cyl((x, y, s * z), (x + .24, y, s * z), .046, .046, 6, "case", "Rounds of the gun")
                car.cyl((x + .24, y, s * z), (x + .41, y, s * z), .038, .012, 6, "shellhe" if i else "shell")
        for x in (-1.84, -1.38):
            car.sbox(s, x, x + .03, LOW + .05, LOW + .26, .600, .608, "strap")
    seat(car, -.98, -.28, FLOOR, .92)
    seat(car, -1.30, .28, FLOOR, .92)
    radio(car, -.72, 1)
    belts(car, ((-1.75, FLOOR, .44), (-1.75, FLOOR, -.44), (-1.75, FLOOR, .32)))
    car.cyl((-2.10, .70, .36), (-2.10, 1.0, .36), .055, .055, 6, "extinguisher", "Fire extinguisher")
    return dict(trunnion=at, bore=(at[0] + 1.18, at[1], 0))


def turret20(car):
    """250/9: reconnaissance vehicle with the 2 cm KwK 38 and an MG 42 in the open turret under wire screens."""
    box, plan = car.box, car.plan
    Y0, Y1 = TOP - .005, TOP + .02
    R = .56  # half width of the opening
    box(RING + .58, .135, Y0, Y1, -.70, .70, note="Roof")
    box(-2.085, RING - .62, Y0, Y1, -.70, .70, note="Roof")
    car.both(RING - .62, RING + .58, Y0, Y1, R, .70, note="Roof")
    for s in LR:  # corners of the opening
        for x, k in ((RING + .58, -1), (RING - .62, 1)):
            plan([(x, s * R), (x + k * .20, s * R), (x + k * .002, s * (R - .20)), (x, s * (R - .20))], Y0, Y1, note="Roof")
    for s in LR:
        box(-.30, .06, Y1, Y1 + .018, *sorted((s * .14, s * .56)), "hatch", "Hatches over driver and commander")
        box(-.14, -.06, Y1 + .018, Y1 + .035, *sorted((s * .31, s * .39)), "steel")
    at = (RING + .10, 1.86, 0)
    m = Mount(car, (RING, 0, 0))
    m.section("turretModel")
    lo, hi = TOP + .03, TOP + .33
    low = [(.90, 0), (.58, .68), (-.67, .66), (-.94, 0)]
    high = [(.67, 0), (.42, .50), (-.50, .50), (-.70, 0)]
    for s in LR:
        for i, ((a, b), (c, d)) in enumerate(zip(zip(low, low[1:]), zip(high, high[1:]))):
            if i == 0:  # the front plates leave a slot for the gun and the sight
                k = .17
                a, c = [(p[0] + (q[0] - p[0]) * k, p[1] + (q[1] - p[1]) * k) for p, q in ((a, b), (c, d))]
            q = [(a[0], lo, s * a[1]), (b[0], lo, s * b[1]), (d[0], hi, s * d[1]), (c[0], hi, s * c[1])]
            m.plate(q, .014, "turret", "Turret", inside=(-.1, 1.7, 0), face=i)
    for s in LR:  # ring under the turret
        m.rod((.60, lo - .005, s * .10), (.40, lo - .005, s * .47), .05, "steel", "Ring of the turret", h=.03)
        m.rod((.40, lo - .005, s * .47), (-.45, lo - .005, s * .47), .05, "steel", h=.03)
        m.rod((-.45, lo - .005, s * .47), (-.66, lo - .005, s * .10), .05, "steel", h=.03)
        # two folding wire screens with their frames
        q = [(.34, hi + .035, s * .03), (.34, hi + .035, s * .47), (.10, hi + .20, s * .10), (.10, hi + .20, s * .02)]
        y = hi + .17
        m.plate([(.52, hi + .005, s * .03), (.40, hi + .005, s * .49), (.22, y, s * .36), (.28, y, s * .012)], .012, "mesh", "Wire screens")
        m.plate([(.40, hi + .005, s * .49), (-.48, hi + .005, s * .49), (-.38, y, s * .36), (.22, y, s * .36)], .012, "mesh")
        m.plate([(-.48, hi + .005, s * .49), (-.66, hi + .005, s * .012), (-.50, y, s * .012), (-.38, y, s * .36)], .012, "mesh")
        m.plan([(.28, s * .012), (.22, s * .36), (-.38, s * .36), (-.50, s * .012)], y - .006, y + .006, "mesh")
        for a, b in (((.28, .03), (.22, .36)), ((.22, .36), (-.38, .36)), ((-.38, .36), (-.50, .03))):
            m.rod((a[0], y, s * a[1]), (b[0], y, s * b[1]), .022, "steel", "Frames of the screens")
        m.rod((.28, y, s * .018), (-.50, y, s * .018), .018, "steel")
        m.cyl((.40, hi + .012, s * .30), (.40, hi + .012, s * .42), .02, .02, 4, "steel", "Hinges of the screens")
        m.cyl((-.30, hi + .012, s * .44), (-.18, hi + .012, s * .44), .02, .02, 4, "steel")
    # seat of the gunner, hanging from the turret, and the mount
    m.box(-.52, -.18, 1.02, 1.08, -.17, .17, "leather", "Seats")
    for s in LR:
        m.rod((-.35, 1.03, s * .15), (-.35, lo, s * .40), .03, "steel")
        m.side([(.0, lo - .01), (.22, lo - .01), (.14, 1.88), (.06, 1.88)], *sorted((s * .10, s * .125)), "paint", "Cheeks of the mount")
        m.rod((.11, lo - .005, s * .11), (.11, lo - .005, s * .47), .04, "steel")
    g = Mount(car, at)
    g.section("barrelModel")
    g.box(-.42, .12, -.055, .05, -.045, .045, "gun", "Receiver of the 2 cm KwK 38")
    g.cyl((-.48, 0, 0), (-.42, 0, 0), .035, .045, 6, "gun")
    g.cyl((0, 0, -.13), (0, 0, .13), .03, .03, 6, "steel", "Trunnions")
    g.hexa([(-.14, -.03, -.045), (-.02, -.03, -.045), (.0, -.03, -.22), (-.12, -.03, -.24), (-.14, .03, -.045), (-.02, .03, -.045), (.0, .03, -.22), (-.12, .03, -.24)], "magazine", "Magazine")
    g.box(.43, .62, -.085, .095, -.11, .11, "cast", "Mantlet")
    g.cyl((.12, 0, 0), (.46, 0, 0), .040, .040, 8, "barrel", "2 cm KwK 38")
    g.cyl((.62, 0, 0), (.80, 0, 0), .048, .040, 8, "barrel")
    g.box(-.24, -.10, .07, .16, .05, .12, "gun", "Gun sight")
    g.cyl((-.34, .115, .085), (-.24, .115, .085), .028, .024, 6, "gun", eye=1)
    mg42(g, .28, 0, -.20)
    g.box(.40, .44, -.02, .02, -.18, .0, "steel")
    g.section("animBarrelModel")
    g.cyl((.46, 0, 0), (1.05, 0, 0), .030, .026, 8, "barrel", "2 cm KwK 38")
    g.cyl((1.05, 0, 0), (1.42, 0, 0), .024, .021, 6, "barrel")
    g.cyl((1.42, 0, 0), (1.56, 0, 0), .024, .038, 6, "hider", "Flash hider", hole=1, slots=1)
    handwheel(m, (-.05, 1.72, -.30), (0, 0, 1), .08)
    handwheel(m, (-.02, 1.72, .30), (0, 0, 1), .08)
    car.section("bodyModel")
    for s in LR:
        for i in range(4):
            x = -1.95 + i * .22
            car.sbox(s, x, x + .19, LOW, LOW + .22, .60, .80, "ammobin", "Chests of magazines")
            car.sbox(s, x - .005, x + .195, LOW + .22, LOW + .24, .595, .805, "ammolid")
    radio(car, -.76, 1)
    belts(car, ((-1.95, FLOOR, .44), (-1.95, FLOOR, -.44)))
    return dict(trunnion=at, bore=(at[0] + 1.56, at[1], 0), gunscale=1.)


def pak37(car):
    """250/10: vehicle of a platoon leader with the 3.7 cm Pak 36 over the front plate."""
    rim(car)
    rear_gun(car)
    at = (-.02, TOP + .20, 0)
    m = Mount(car, at)
    car.box(-.20, .12, TOP - .07, TOP - .005, -.68, .68, "paint", "Beam of the gun")
    m.section("bodyModel")
    m.cyl((0, -.205, 0), (0, -.18, 0), .15, .15, 8, "steel", "Socket")
    pak36_mount(m, -.20)
    pak36_shield(m)
    pak36_cradle(m)
    pak36_barrel(m)
    car.section("bodyModel")
    for s in LR:
        bench(car, s, -2.05, -1.25)
        for i in range(3):
            x = -1.13 + i * .28
            car.sbox(s, x, x + .25, LOW, LOW + .17, .60, .84, "ammobin", "Chests of rounds")
            car.sbox(s, x - .005, x + .255, LOW + .17, LOW + .19, .595, .845, "ammolid")
        rifles(car, s, (-2.04,))
    for i, z in enumerate((.645, .705, .765)):  # an opened chest
        car.cyl((-1.02, LOW + .215, z), (-.82, LOW + .215, z), .025, .023, 6, "case", "Rounds of the gun")
        car.cyl((-.82, LOW + .215, z), (-.71, LOW + .215, z), .0185, .006, 4, "shell" if i else "shellhe")
    belts(car, ((-1.10, FLOOR, .46), (-1.10, FLOOR, -.46)))
    car.cyl((-2.10, .70, .36), (-2.10, 1.0, .36), .055, .055, 6, "extinguisher", "Fire extinguisher")
    return dict(trunnion=at, bore=(at[0] + PAK36["muzzle"], at[1] + PAK36["bore"], 0))


VERSIONS = dict(zip(KINDS, (personnel, mortar, gun75, turret20, pak37)))


def build(kind):
    car = Armoured(cabin=INSIDE, rear_wheels=False)
    for name in ("bodyDoorCloseModel", "bodyDoorOpenModel", "frontMountModel", "rearMountModel"):
        car.sections[name] = []
    hull(car)
    outside(car)
    front_plate(car)
    driver(car)
    gun = VERSIONS[kind](car)
    doors(car, kind == "sdkfz_250_7")
    front_wheels(car, FX)
    gear = Gear(car, (-.20, -.55, -.90, -1.25), (.46, .49), (-1.69, .47), outer=1)
    mounts = {k: v for k, v in {"frontMountModel": ("MGFront", FORK, "frontMountModel"), "rearMountModel": ("MGRear", {"sdkfz_250_1": LEFT, "sdkfz_250_7": ASIDE}.get(kind, REST), "rearMountModel")}.items() if car.sections[k]}
    return SimpleNamespace(kind=kind, tank=car, units=car.U, parts=car.parts(), gear=gear, TR=gear.TR, links=gear.links, mg=None, bow=None, mounts=mounts,
                           rings=0, **{"gunscale": 1., **gun})


if __name__ == "__main__":
    for kind in KINDS:
        v = build(kind)
        print("==", kind)
        v.tank.report(ignore=("rod",))
        print("drawn", len(v.tank.scene()), "trunnion", v.trunnion, "muzzle", v.bore)
    v.gear.report()
