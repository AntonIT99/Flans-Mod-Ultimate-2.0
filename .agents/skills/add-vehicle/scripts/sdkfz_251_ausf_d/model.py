"""Sd.Kfz. 251/1 Ausf. D, in metres: x forward, y above the ground, z to the right.

The plates follow the pack's own model of 2026, whose layout was right but which was 6.7 m long and 2.6 m wide. Their corners now lie where a reference
mesh and published dimensions put them. Wheels, tracks, fittings and most of the crew compartment are new. Run this file to print box count, size and links.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, Part

car = Model(units=16., ground=-10.)
U, G, sec = car.U, car.G, car.sections
add, P8, box, side, plan, rod, cyl = car.add, car.corners, car.box, car.side, car.plan, car.rod, car.cyl
LR = (-1, 1)
PITCH = 2.24  # length of a track link in units, 140 mm
for name in ("bodyDoorCloseModel", "bodyDoorOpenModel", "leftFrontWheelModel", "rightFrontWheelModel", "steeringWheelModel", "frontMountModel", "rearMountModel"):
    sec[name] = []


def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
    """A box of side s, z0 and z1 measured outwards from the middle."""
    return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)


def mirror(s, points):
    return [(x, y, s * z) for x, y, z in points]


def plate(points, t, material="paint", note=None, inside=(-.6, 1.0, 0), **extra):
    """A plate with the four outer corners given in order, t thick towards the point inside."""
    q = np.array(points, float)
    n = np.cross(q[2] - q[0], q[3] - q[1])
    n /= np.linalg.norm(n)
    if n @ (np.array(inside) - q.mean(0)) < 0:
        n = -n
    return add(P8(np.vstack([q, q + n * t]), material), note, **extra)


def on(points, u, v, out=0.):
    """Point of a plate at the parts u and v of its two directions, out metres off its surface, away from the middle of the vehicle."""
    a, b, c, d = np.array(points, float)
    p = (a + (b - a) * u) * (1 - v) + (d + (c - d) * u) * v
    n = np.cross(c - a, d - b)
    n /= np.linalg.norm(n)
    if n @ (a - np.array((-.6, 1.0, 0))) < 0:
        n = -n
    return p + n * out


def patch(points, u0, u1, v0, v1, t, material="paint", note=None, sink=.004, **extra):
    """A thin plate that lies on a part of another plate."""
    uv = ((u0, v0), (u1, v0), (u1, v1), (u0, v1))
    return add(P8([on(points, u, v, -sink) for u, v in uv] + [on(points, u, v, t) for u, v in uv], material), note, **extra)


# ------------------------------------------------------------------ corners of the armour, right side
def rear(y):
    """x of the rear plate at a height: one piece, leaning back."""
    return -2.92 + (1.69 - y) * .583


UP = [(rear(1.30), 1.30, 1.05), (.93, 1.30, 1.05), (.71, 1.69, .778), (rear(1.69), 1.69, .778)]  # upper side
RIM = [(rear(1.69), 1.69, .778), (.71, 1.69, .778), (.66, 1.78, .715), (-2.84, 1.78, .715)]
LOW = [(rear(.66), .66, .525), (.93, .66, .525), (.93, 1.30, .98), (rear(1.30), 1.30, .98)]  # lower side, behind the boxes
A, B, C, D, E = (.80, 1.53, .89), (.93, 1.30, 1.05), (1.46, 1.04, 1.05), (2.80, .97, .55), (2.71, 1.24, .33)  # bonnet side
F, L = (2.955, .58, .42), (2.90, .45, .36)  # nose
M = tuple(np.array(A) + (np.array(E) - A) * .35)
T = .03
FLOOR = .70

# ------------------------------------------------------------------ hull below the floor
side([(-1.84, .35), (-.89, .29), (-.89, FLOOR), (-1.84, FLOOR)], -.525, .525, note="Lower hull")
side([(rear(.54), .54), (-1.84, .35), (-1.84, FLOOR), (rear(FLOOR), FLOOR)], -.525, .525, note="Lower hull")
box(-.89, -.25, .29, FLOOR, -.525, .525, note="Lower hull")
box(-.25, 1.08, .29, .44, -.525, .525, note="Lower hull")  # lower floor of driver and commander
add(P8([(1.08, .29, -.525), (2.02, .29, -.34), (2.02, .66, -.50), (1.08, .66, -.525), (1.08, .29, .525), (2.02, .29, .34), (2.02, .66, .50), (1.08, .66, .525)], "paint"), "Lower hull")
add(P8([(2.02, .29, -.34), (2.50, .43, -.34), (2.50, .66, -.42), (2.02, .66, -.50), (2.02, .29, .34), (2.50, .43, .34), (2.50, .66, .42), (2.02, .66, .50)], "paint"), "Lower hull")
add(P8([(2.50, .43, -.34), (L[0], L[1], -L[2]), (F[0], F[1], -F[2]), (2.50, .66, -.42), (2.50, .43, .34), (L[0], L[1], L[2]), (F[0], F[1], F[2]), (2.50, .66, .42)], "paint"), "Lower hull")

# ------------------------------------------------------------------ sides and rear
for s in LR:
    plate(mirror(s, UP), T, note="Upper side")
    plate(mirror(s, RIM), T, note="Upper side")
    plate(mirror(s, LOW), T, "under", "Lower side")
    # beside the engine
    plate(mirror(s, [(.93, .66, .525), (1.42, .66, .525), (1.42, 1.08, .83), (.93, 1.30, .98)]), T, "under")
    # stowage boxes over the tracks: three with flaps on the outside, the last one drawn up to the mudguard
    for x0, x1 in ((-2.28, -1.22), (-1.215, -.165), (-.16, .93)):
        add(P8([(x0, .90, s * .70), (x1, .90, s * .70), (x1, .90, s * 1.045), (x0, .90, s * 1.045), (x0, 1.30, s * .985), (x1, 1.30, s * .985), (x1, 1.30, s * 1.045), (x0, 1.30, s * 1.045)], "paint"),
            "Stowage boxes")
        m = (x0 + x1) / 2 + (0 if x1 < .5 else .10)
        sbox(s, m - .37, m + .37, .985, 1.235, 1.04, 1.057, "flap", "Flaps")
        sbox(s, m - .075, m + .075, 1.085, 1.225, 1.055, 1.063, "flap")
        sbox(s, m - .025, m + .025, 1.13, 1.165, 1.06, 1.078, "steel")
        for k in (-.27, .27):
            sbox(s, m + k - .05, m + k + .05, .965, .995, 1.045, 1.068, "steel")
    add(P8([(.93, .90, s * .70), (1.46, .965, s * .70), (1.46, .965, s * 1.045), (.93, .90, s * 1.045), (.93, 1.29, s * .97), (1.46, 1.04, s * .80), (1.46, 1.04, s * 1.045), (.93, 1.29, s * 1.045)], "paint"),
        "Stowage boxes")
    # rear plate beside and under the doors
    plate(mirror(s, [(rear(1.30), 1.30, .53), (rear(1.30), 1.30, 1.045), (rear(1.69), 1.69, .775), (rear(1.69), 1.69, .53)]), T, note="Rear plate")
    plate(mirror(s, [(rear(.76), .76, .53), (rear(.76), .76, .60), (rear(1.30), 1.30, 1.00), (rear(1.30), 1.30, .53)]), T, note="Rear plate")
plate([(rear(.54), .54, -.525), (rear(.54), .54, .525), (rear(.76), .76, .60), (rear(.76), .76, -.60)], T, note="Rear plate")
plate([(rear(1.69), 1.69, -.778), (rear(1.69), 1.69, .778), (-2.84, 1.78, .715), (-2.84, 1.78, -.715)], T, note="Rear plate")

# ------------------------------------------------------------------ rim of the open top and roof over the driver
box(-2.85, -2.70, 1.755, 1.785, -.715, .715, note="Roof")
box(.18, .665, 1.755, 1.785, -.715, .715, note="Roof")
for s in LR:
    sbox(s, -2.70, .18, 1.755, 1.785, .655, .715, note="Roof")
    add(P8([(-2.70, 1.755, s * .56), (-2.58, 1.755, s * .66), (-2.70, 1.755, s * .66), (-2.70, 1.755, s * .60), (-2.70, 1.785, s * .56), (-2.58, 1.785, s * .66), (-2.70, 1.785, s * .66), (-2.70, 1.785, s * .60)], "paint"), "Roof")
    # rails for the tarpaulin and the hooks on the side
    sbox(s, -2.45, .10, 1.785, 1.797, .69, .705, "steel", "Rail for the tarpaulin")
box(.175, .20, 1.72, 1.757, -.66, .66, note="Roof")
# rail on which the shield of the machine gun turns
arc = [(.27, .66), (.45, .40), (.53, .13), (.53, -.13), (.45, -.40), (.27, -.66)]
for (x0, z0), (x1, z1) in zip(arc, arc[1:]):
    rod((x0, 1.80, z0), (x1, 1.80, z1), .028, "steel", "Rail of the machine gun", h=.03)

# ------------------------------------------------------------------ driver's plate with its visors, side visors
SCREEN = [(A[0], A[1], -A[2]), (A[0], A[1], A[2]), (.66, 1.78, .715), (.66, 1.78, -.715)]
OPENINGS = [(.5 - .345, .5 - .10), (.5 + .10, .5 + .345)]  # the visors are raised, driver and commander look out below them
for u0, u1, v0, v1 in ((0, 1, 0, .16), (0, 1, .72, 1), (0, OPENINGS[0][0], .16, .72), (OPENINGS[0][1], OPENINGS[1][0], .16, .72), (OPENINGS[1][1], 1, .16, .72)):
    plate([on(SCREEN, u, v) for u, v in ((u0, v0), (u1, v0), (u1, v1), (u0, v1))], T, note="Driver's plate")
for s in LR:
    u0, u1 = OPENINGS[s > 0]
    a = [on(SCREEN, u, v, .004) for u, v in ((u0 - .012, .74), (u1 + .012, .74))]
    b = [p + (.155, .055, 0) for p in a]
    add(P8([a[0], a[1], b[1], b[0]] + [p + (-.006, .018, 0) for p in (a[0], a[1], b[1], b[0])], "visor"), "Visors of driver and commander, raised")
    patch(SCREEN, u0 - .01, u1 + .01, .74, .84, .03, "steel")
    for u in (u0 + .005, u1 - .005):
        rod(on(SCREEN, u, .45, .01), on(SCREEN, u, .74, .0) + (.10, .035, 0), .012, "steel", up=(0, 0, 1))
    V = mirror(s, UP)
    patch(V, .868, .952, .52, .93, .016, "visor", "Side visor")
    patch(V, .884, .926, .68, .78, .024, "hole", sink=-.012)
    patch(V, .868, .952, .93, .985, .026, "steel")
    for u in (.40, .69):
        p = on(V, u, .80, .02)
        rod(p - (.04, 0, 0), p + (.04, 0, 0), .018, "steel", "Hooks for the tarpaulin")

# ------------------------------------------------------------------ bonnet and nose
plate([(A[0], A[1], -A[2]), (E[0], E[1], -E[2]), E, A], T, note="Bonnet", inside=(1.5, .5, 0))
for s in LR:
    plate(mirror(s, [A, B, C, M]), T, note="Bonnet", inside=(1.5, .5, 0))
    plate(mirror(s, [M, C, D, E]), T, note="Bonnet", inside=(1.5, .5, 0))
    plate(mirror(s, [(1.42, .55, .525), (F[0], F[1], F[2]), D, (1.42, 1.04, .80)]), T, "under", "Beside the engine", inside=(1.5, .7, 0))
plate([(D[0], D[1], -D[2]), D, E, (E[0], E[1], -E[2])], T, note="Nose", inside=(1.5, .7, 0))
plate([(F[0], F[1], -F[2]), F, D, (D[0], D[1], -D[2])], T, note="Nose", inside=(1.5, .7, 0))
DECK = [(A[0], A[1], -A[2]), (E[0], E[1], -E[2]), E, A]  # u forward, v to the right
deck = lambda x, z: ((x - A[0]) / (E[0] - A[0]), z / (2 * (A[2] + (E[2] - A[2]) * (x - A[0]) / (E[0] - A[0]))) + .5)
for s in LR:
    q = [(1.34, .01), (2.19, .01), (2.19, .37), (1.34, .53)]
    q = [on(DECK, *deck(x, s * z)) for x, z in q]
    up = on(DECK, .5, .5, 1) - on(DECK, .5, .5)
    add(P8([p - up * .004 for p in q] + [p + up * .012 for p in q], "lid"), "Hatches of the engine")
    for x, z in ((1.50, .52), (2.03, .42)):
        p = on(DECK, *deck(x, s * z), .018)
        rod(p + (0, 0, s * .05), p - (0, 0, s * .05), .085, "steel", "Hinges", h=.03)
    p = on(DECK, *deck(1.76, s * .06), .02)
    rod(p - (.05, 0, 0), p + (.05, 0, 0), .02, "steel", "Handles", h=.03)
p = on(DECK, *deck(2.36, 0))
cyl(p, on(DECK, *deck(2.36, 0), .028), .088, .075, 8, "lid", "Cap of the radiator")
nose = np.array((F[0] - D[0], F[1] - D[1], 0))
n = np.array((-nose[1], nose[0], 0)) / np.hypot(*nose[:2])
n = n if n[0] > 0 else -n
p = np.array((D[0], D[1], 0)) + nose * .80
cyl(p, p + n * .012, .055, .055, 8, "lid", "Cover of the starting crank")
p = np.array((D[0], D[1], 0)) + nose * .42
rod(p - (0, 0, .24), p + (0, 0, .24), .012, "plate", "Number plate", up=nose, h=.11)

# ------------------------------------------------------------------ mudguards with the open part behind the front wheels
for s in LR:
    z0, z1 = min(s * .56, s * 1.03), max(s * .56, s * 1.03)
    side([(2.09, 1.005), (2.77, 1.005), (2.76, 1.03), (2.105, 1.03)], z0, z1, "guard", "Mudguards")
    side([(2.77, .925), (2.795, .925), (2.76, 1.03), (2.735, 1.03)], z0, z1, "guard")
    side([(1.975, .66), (2.005, .66), (2.105, 1.03), (2.075, 1.03)], z0, z1, "guard")
    side([(1.66, .64), (1.99, .64), (1.99, .665), (1.65, .665)], z0, z1, "guard")
    side([(1.63, .66), (1.665, .66), (1.45, 1.03), (1.415, 1.03)], z0, z1, "guard")
    sbox(s, 2.09, 2.78, .955, 1.012, 1.018, 1.032, "guard")
    rod((1.88, .665, s * .985), (2.00, 1.0, s * .985), .02, "steel", up=(0, 0, 1))
    # behind the track
    side([(-2.36, .70), (-2.335, .70), (-2.265, .90), (-2.29, .90)], min(s * .57, s * 1.03), max(s * .57, s * 1.03), "guard", "Rear flaps")

# ------------------------------------------------------------------ fittings outside
for s in LR:
    rod((2.69, 1.03, s * .93), (2.69, 1.18, s * .93), .024, "steel", "Width indicators")
    rod((2.69, 1.18, s * .93), (2.685, 1.45, s * 1.045), .016, "steel", up=(1, 0, 0))
    box(2.665, 2.705, 1.45, 1.49, s * 1.05 - .02, s * 1.05 + .02, "ball")
    # tow hooks
    rod((2.72, .60, s * .455), (2.965, .555, s * .455), .045, "steel", "Tow hooks")
    rod((2.955, .55, s * .455), (3.03, .60, s * .455), .04, "steel")
    rod((3.03, .585, s * .455), (3.03, .665, s * .455), .035, "steel", up=(1, 0, 0))
# headlight on the left mudguard
cyl((2.60, 1.03, -.70), (2.60, 1.13, -.70), .045, .03, 6, "steel", "Headlight")
cyl((2.52, 1.215, -.70), (2.63, 1.215, -.70), .085, .105, 8, "lamp", flat=1)
cyl((2.63, 1.215, -.70), (2.70, 1.215, -.70), .11, .098, 8, "lamp", lens=1)
rod((2.62, 1.31, -.70), (2.74, 1.285, -.70), .15, "lamp", h=.012)
rod((2.55, 1.04, -.66), (2.40, 1.03, -.58), .02, "cable")
# mirror on the left width indicator
rod((2.69, 1.24, -.955), (2.66, 1.30, -1.06), .014, "steel", "Mirror")
cyl((2.64, 1.36, -1.075), (2.655, 1.36, -1.075), .07, .07, 8, "mirror")
# tools: pick on the right mudguard, shovel on the left
rod((1.92, 1.052, .92), (2.47, 1.052, .92), .032, "wood", "Pick")
rod((2.38, 1.055, .795), (2.435, 1.06, .92), .035, "steel")
rod((2.435, 1.06, .92), (2.36, 1.055, 1.025), .035, "steel")
for x in (2.15, 2.31):
    rod((x, 1.05, .885), (x, 1.05, .955), .035, "steel", h=.05)
rod((1.93, 1.052, -.90), (2.42, 1.052, -.90), .034, "wood", "Shovel")
plan([(2.40, -.95), (2.60, -1.0), (2.60, -.80), (2.40, -.85)], 1.035, 1.055, "steel")
for x in (2.17, 2.36):
    rod((x, 1.05, -.935), (x, 1.05, -.865), .035, "steel", h=.05)
# canister strapped to the right mudguard, in front where the bonnet leaves room for it
box(2.49, 2.66, 1.03, 1.42, .65, .785, "can", "Fuel canister")
box(2.51, 2.64, 1.42, 1.45, .67, .765, "can")
box(2.48, 2.67, 1.20, 1.225, .64, .795, "strap")
# rolled tarpaulin on the right side
V = mirror(1, UP)
a, b = on(V, .09, .60, .075), on(V, .30, .60, .075)
cyl(a, b, .085, .085, 6, "canvas", "Rolled tarpaulin")
for u in (.13, .195, .26):
    c = on(V, u, .60, .075)
    cyl(c - (.02, 0, 0), c + (.02, 0, 0), .092, .092, 6, "strap")
# aerial of the radio
V = mirror(1, UP)
box(-.10, 0, 1.69, 1.705, .77, .86, "steel", "Aerial")
cyl((-.05, 1.70, .82), (-.05, 1.90, .82), .045, .028, 6, "rubber")
rod((-.05, 1.90, .82), (-.05, 3.25, .82), .014, "rod")
# silencer under the left mudguard
cyl((1.80, .50, -.56), (1.80, .50, -.90), .125, .125, 8, "exhaust", "Silencer", flat=1)
rod((1.55, .52, -.50), (1.72, .52, -.60), .06, "exhaust")
rod((1.76, .44, -.90), (1.62, .36, -.99), .055, "exhaust")
# rear: towing hook, light, number plate, step
box(-2.36, -2.26, .52, .74, -.11, .11, "steel", "Towing hook")
rod((-2.34, .62, 0), (-2.48, .62, 0), .09, "steel")
for y in (.565, .675):
    rod((-2.46, y, 0), (-2.57, y, 0), .10, "steel", h=.03)
rod((-2.53, .53, 0), (-2.53, .76, 0), .035, "steel", up=(1, 0, 0))
sbox(-1, -2.335, -2.285, .94, 1.03, .80, 1.0, "lamp", "Rear lights")
sbox(1, -2.30, -2.285, .96, 1.07, .74, 1.02, "plate", "Number plate")
sbox(1, -2.33, -2.285, .915, .955, .84, .92, "steel")

# ------------------------------------------------------------------ rear doors, closed and open
HINGE = np.array((rear(1.225), 1.225, 0))
AXIS = np.array((rear(1.69) - rear(.76), .93, 0))
AXIS /= np.linalg.norm(AXIS)


def turned(points, s, angle):
    """The door swings round its outer edge."""
    p0 = HINGE + (0, 0, s * .53)
    q, t = np.array(points, float) - p0, np.radians(angle) * s
    return q * np.cos(t) + np.cross(AXIS, q) * np.sin(t) + np.outer(q @ AXIS, AXIS) * (1 - np.cos(t)) + p0


def doors(angle):
    for s in LR:
        out = [(rear(.765), .765, s * .004), (rear(.765), .765, s * .527), (rear(1.685), 1.685, s * .527), (rear(1.685), 1.685, s * .004)]
        n = np.array((-.864, -.503, 0))

        def door(points, material, note=None):
            add(P8(turned(points, s, angle), material), note)

        def lay(z0, z1, y0, y1, t0, t1, material, note=None):
            q = [np.array((rear(y), y, s * z)) for y, z in ((y0, z0), (y0, z1), (y1, z1), (y1, z0))]
            door([p + n * t0 for p in q] + [p + n * t1 for p in q], material, note)

        door([np.array(p) + n * .008 for p in out] + [np.array(p) - n * .022 for p in out], "paint", "Rear doors")
        for y in (.95, 1.50):
            lay(.45, .56, y - .035, y + .035, .006, .03, "steel", "Hinges")
        lay(.06, .085, 1.17, 1.30, .012, .04, "steel", "Handle")
        lay(.10, .40, .90, 1.20, -.034, -.02, "box", "Pouch inside the door")


car.section("bodyDoorCloseModel")
doors(0)
car.section("bodyDoorOpenModel")
doors(108)
car.section("bodyModel")

# ------------------------------------------------------------------ crew compartment
box(1.04, 1.08, .44, 1.45, -.79, .79, "inside", "Bulkhead of the engine")
for s in LR:
    sbox(s, -.25, 1.04, .44, FLOOR, .495, .525, "inside")
box(-.27, -.25, .44, FLOOR, -.525, .525, "inside")
side([(.80, 1.20), (1.04, 1.18), (1.04, 1.47), (.77, 1.47)], -.62, .62, "inside", "Dashboard")
box(.785, .80, 1.24, 1.42, -.50, -.20, "dial", "Instruments")
side([(-.36, FLOOR), (-.25, .44), (.40, .80), (-.33, .78)], -.12, .12, "inside", "Gearbox")
side([(-.25, .44), (1.04, .44), (1.04, .92), (.40, .80)], -.13, .13, "inside")
rod((.30, .78, .03), (.36, 1.02, .05), .018, "steel", "Levers")
box(.345, .375, 1.02, 1.05, .035, .065, "rubber")
rod((.18, .78, -.06), (.10, .98, -.08), .018, "steel")
for s in LR:
    sbox(s, -.17, .25, .52, .62, .15, .485, "leather", "Seats of driver and commander")
    sbox(s, -.13, .21, .44, .52, .19, .45, "steel")
    side([(-.20, .60), (-.14, .60), (-.19, 1.10), (-.25, 1.10)], min(s * .15, s * .485), max(s * .15, s * .485), "leather")
    # benches with backrests
    for x0, x1 in ((-2.24, -1.32), (-1.30, -.38)):
        sbox(s, x0 + .02, x1 - .02, FLOOR, .92, .38, .525, "inside", "Benches")
        sbox(s, x0, x1, .92, .975, .34, .67, "leather")
        plate(mirror(s, [(x0, 1.06, .765), (x1, 1.06, .765), (x1, 1.30, .815), (x0, 1.30, .815)]), .035, "leather")
    # rifles in their clamps behind the backrests
    for x in (-2.12, -.98):
        rod((x, 1.37, s * .90), (x + .36, 1.36, s * .90), .04, "rifle", "Rifles", h=.085)
        rod((x + .36, 1.375, s * .90), (x + .78, 1.375, s * .90), .032, "rifle", h=.045)
        rod((x + .78, 1.38, s * .90), (x + 1.02, 1.38, s * .90), .018, "gun")
        for k in (.30, .70):
            sbox(s, x + k - .012, x + k + .012, 1.31, 1.40, .875, .965, "steel")
    # frames of the side
    for x in (-2.32, -1.31, -.30):
        q = mirror(s, [(x - .02, 1.33, 1.0), (x + .02, 1.33, 1.0), (x + .02, 1.755, .70), (x - .02, 1.755, .70)])
        plate(q, .035, "inside", "Frames")
    sbox(s, -2.24, -.38, 1.292, 1.312, .83, 1.0, "inside", "Shelf")
# ribs of the floor
for x in (-2.0, -1.62, -1.24, -.86, -.48):
    box(x - .02, x + .02, FLOOR, FLOOR + .012, -.36, .36, "steel", "Ribs of the floor")
# load: boxes of ammunition, fire extinguisher, canister
box(-.70, -.40, FLOOR, FLOOR + .19, .16, .34, "box", "Boxes of ammunition")
box(-.70, -.40, FLOOR, FLOOR + .19, -.34, -.16, "box")
box(-.66, -.44, FLOOR + .19, FLOOR + .205, -.27, -.23, "strap")
cyl((-2.50, 1.10, .60), (-2.50, 1.45, .60), .06, .06, 6, "bottle", "Fire extinguisher")
box(-2.58, -2.45, 1.08, 1.12, .54, .72, "steel")
box(-2.43, -2.27, FLOOR, FLOOR + .36, -.50, -.37, "can", "Water canister")

# steering wheel: turns round its middle
car.section("steeringWheelModel")
WHEEL = np.array((.50, 1.04, -.32))
rim = [WHEEL + .19 * np.array((0, np.sin(t), np.cos(t))) for t in np.radians(np.arange(0, 360, 60) + 30)]
for a, b in zip(rim, rim[1:] + rim[:1]):
    rod(a, b, .024, "rubber", "Steering wheel", up=(1, 0, 0))
rod(WHEEL - (0, 0, .18), WHEEL + (0, 0, .18), .018, "steel")
rod(WHEEL - (0, .17, 0), WHEEL, .018, "steel", up=(1, 0, 0))
for p in sec["steeringWheelModel"]:
    p.pivot = car.units([WHEEL])[0]
car.section("bodyModel")
rod(WHEEL - (.02, 0, 0), WHEEL + (.32, -.02, 0), .035, "steel", "Steering column")

# ------------------------------------------------------------------ mounts of the machine guns: the forks turn with the gunner, the weapon is the handheld MG 42
FORK, REST, POST = np.array((.42, 2.04, 0)), np.array((-2.18, 2.085, 0)), -2.775  # points in which the weapons turn and pitch; post of the rear mount
car.section("frontMountModel")
rod((.42, 1.795, 0), (.42, 1.975, 0), .05, "steel", "Front mount with its shield", up=(0, 0, 1))
box(.36, .60, 1.795, 1.825, -.06, .06, "steel")
box(.39, .45, 1.97, 1.99, -.045, .045, "steel")
for s in LR:
    box(.40, .44, 1.985, 2.05, s * .036 - .006, s * .036 + .006, "steel")
    # two wings, swept back and leaning to the rear, with the slot for the weapon between them
    q = mirror(s, [(.64, 1.80, .055), (.45, 1.80, .42), (.27, 2.09, .405), (.47, 2.12, .055)])
    plate(q, .015, "paint", "Shield", inside=(0, 1.8, 0))
    rod((.42, 1.86, s * .02), (.50, 1.90, s * .20), .02, "steel", h=.02)
q = [(.64, 1.80, -.055), (.64, 1.80, .055), (.60, 1.875, .055), (.60, 1.875, -.055)]
plate(q, .015, "paint", "Shield", inside=(0, 1.8, 0))
car.section("rearMountModel")
box(REST[0] - .025, REST[0] + .025, 2.02, 2.045, -.045, .045, "steel", "Fork of the rear mount")
for s in LR:
    box(REST[0] - .02, REST[0] + .02, 2.035, 2.095, s * .036 - .006, s * .036 + .006, "steel")
car.section("bodyModel")
cyl((POST, 1.785, 0), (POST, 1.80, 0), .07, .07, 6, "steel", "Rear mount: post and arm, which reaches into the vehicle")
rod((POST, 1.79, 0), (POST, 2.04, 0), .055, "steel", up=(0, 0, 1))
box(POST - .035, POST + .035, 2.035, 2.065, -.035, .035, "ball")
rod((POST, 2.0, 0), (REST[0] + .02, 2.005, 0), .028, "steel")
rod((POST, 1.84, 0), (REST[0] - .06, 1.995, 0), .022, "steel")

# ------------------------------------------------------------------ front axle and front wheels
car.section("bodyModel")
FW = (2.459, .41)
rod((FW[0], .41, -.72), (FW[0], .41, .72), .06, "dark", "Front axle")
for s in LR:
    rod((FW[0], .55, 0), (FW[0], .47, s * .60), .09, "dark", "Leaf spring", h=.05)
    rod((1.75, .56, s * .50), (FW[0], .43, s * .55), .04, "dark", "Struts")
    sbox(s, FW[0] - .05, FW[0] + .05, .34, .52, .64, .73, "dark")


def front_wheel(s):
    def w(z0, z1, r0, r1, n, mat, **extra):
        cyl((*FW, s * z0), (*FW, s * z1), r0, r1, n, mat, "Front wheel", **extra)

    w(.785, .935, .41, .41, 12, "tyre", tread=1)
    w(.935, .975, .405, .33, 12, "tyre")
    w(.785, .75, .405, .33, 12, "tyre")
    w(.95, .982, .25, .235, 8, "rim")
    w(.982, 1.01, .13, .10, 6, "hub")
    for p in sec[car.current]:
        p.pivot = np.array((FW[0] * U, FW[1] * U + G, s * .86 * U))  # one for all, so that the wheel steers as a whole


car.section("leftFrontWheelModel")
front_wheel(-1)
car.section("rightFrontWheelModel")
front_wheel(1)

# ------------------------------------------------------------------ running gear: overlapping road wheels, drive sprocket in front, idler behind
WY, WR = .385, .29
SP, ID = (1.248, .485), (-1.608, .435)


def wheels(s):
    def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
        cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

    for i, x in enumerate((.627, .271, -.09, -.445, -.80, -1.155)):
        c = (x - (.067 if s > 0 else 0), WY)  # the torsion bars lie behind each other
        if i % 2 == 0:
            w(c, .905, .945, WR, WR, 12, "disc8", "Outer road wheels")
            w(c, .665, .70, WR, WR, 8, "disc8")
            w(c, .945, .965, .085, .06, 6, "hub")
        else:
            w(c, .82, .86, WR, WR, 12, "disc6", "Inner road wheels")
            w(c, .725, .765, WR, WR, 8, "disc6")
            w(c, .86, .88, .07, .05, 6, "hub")
        w(c, .525, .90, .04, .04, 4, "dark")
    w(SP, .86, .89, .285, .285, 12, "sprocket", "Sprocket")
    w(SP, .72, .75, .285, .285, 12, "sprocket")
    w(SP, .89, .925, .20, .13, 8, "hub2")
    w(SP, .525, .86, .16, .16, 6, "dark")
    for t in np.radians(np.arange(0, 360, 45)):  # rollers that take the links along
        x, y = SP[0] + .285 * np.cos(t), SP[1] + .285 * np.sin(t)
        rod((x, y, s * .725), (x, y, s * .885), .05, "steel", "Rollers of the sprocket", cen=np.array((SP[0] * U, SP[1] * U + G, s * .805 * U)), axis=np.array((0, 0, 1.)), rad=.32 * U)
    w(ID, .905, .945, WR, WR, 12, "disc6", "Idler")
    w(ID, .665, .70, WR, WR, 8, "disc6")
    w(ID, .945, .965, .08, .06, 6, "hub")
    w(ID, .525, .90, .05, .05, 4, "dark")


car.section("rightTrackWheelModels")
wheels(1)
car.section("leftTrackWheelModels")
wheels(-1)

# ------------------------------------------------------------------ track link, left side: inwards is +z, the wheels are at -y (see Model.links)
car.section("fancyTrackModel")


def link(corners, mat, note=""):
    add(Part(corners, mat, 1), note)


def slab(x0, x1, y0, y1, z, mat, note="", taper=0.):
    link([(-x0, y0, -z), (x0, y0, -z), (x1, y1, -z + taper), (-x1, y1, -z + taper), (-x0, y0, z), (x0, y0, z), (x1, y1, z - taper), (-x1, y1, z - taper)], mat, note)


slab(.98, .86, -.45, .25, 2.24, "link", "Track link: body, rubber pad that rests on the ground, guide horn, hinge")
slab(.66, .56, .25, .90, 1.75, "pad", taper=.12)
slab(.20, .45, -1.55, -.45, .28, "horn")
link([(.86, -.35, -1.5), (1.36, -.35, -1.5), (1.36, .12, -1.5), (.86, .12, -1.5), (.86, -.35, 1.5), (1.36, -.35, 1.5), (1.36, .12, 1.5), (.86, .12, 1.5)], "hinge")

# ------------------------------------------------------------------ track path
TZ = .805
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
    g0, g1 = (.627 + .05, gy), (-1.155 - .05, gy)
    t0, t1 = (.40, top + .004), (-.95, top)  # the upper run lies on the wheels
    r, i = .31 + TH, WR + TH
    pts = arc(SP, r, tan(SP, r, t0, -1) % 360, (tan(SP, r, g0, 1) + 180) % 360 - 180, 12) + [g0, g1]
    pts += arc(ID, i, tan(ID, i, g1, -1) % 360 - 360, tan(ID, i, t1, 1) % 360 - 360, 11)
    return pts + [t1, (-.60, top - .006), (-.27, top), (.08, top - .006), t0]


TR = path()
parts = car.parts()


def links():
    return car.links(TR, PITCH, TZ)


if __name__ == "__main__":
    car.report(ignore=("rod",))
    P = np.array(TR + TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(links()) / len(sec["fancyTrackModel"]) / 2, 1))
