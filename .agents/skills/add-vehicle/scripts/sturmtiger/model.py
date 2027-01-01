"""Sturmmoerserwagen 606/4 mit 38 cm RW 61, the Sturmtiger, built from the Tiger Ausf. E, in metres: x forward from the axis the turret had, y above the ground, z to the right.

One model with three states; a part of some states only has their names in `only`, and the skins of the others leave it transparent.
    PROTO  the prototype of October 1943: wheels with rubber tyres, plate of 50 mm bolted on the nose
    PLAIN  production vehicle with a straight barrel
    RING   production vehicle with the counterweight, a ring around the muzzle
Casemate, ball mantlet, barrel and crane were measured on reference meshes and checked against published dimensions.
Run this file to print the box count, size and links.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from cat_parts import unit

spec = importlib.util.spec_from_file_location("tiger_e", HERE.parent / "tiger_ausf_e/model.py")
tiger = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tiger)

tank, U, G, LR, PITCH, TZ, TR, links = tiger.tank, tiger.U, tiger.G, tiger.LR, tiger.PITCH, tiger.TZ, tiger.TR, tiger.links
add, P8, box, side, plan, rod, cyl = tank.add, tank.corners, tank.box, tank.side, tank.plan, tank.rod, tank.cyl
PROTO, PLAIN, RING = "prototype", "plain", "ring"
STATES = (PROTO, PLAIN, RING)
BUILT = (PLAIN, RING)  # production vehicles

# ------------------------------------------------------------------ what stays of the tank
# superstructure and everything on its front and roof goes, like the tools, cables and lamps that had their places there
DECK = -1.15  # the engine deck behind this line stays
GONE = {"Superstructure", "Driver's visor", "Ball mount of the bow MG", "Hatches", "Ventilator", "Tools", "Jack block", "Fire extinguisher and cutters", "Towing cables", "Track cable",
        "Headlight in the middle of the front plate", "Travel lock for the gun", "Guard of the turret ring", "Spare links on the nose"}
TANK = {tiger.MID: PROTO, tiger.LATE: BUILT}
note, keep = None, []
for p in tank.sections["bodyModel"]:
    note = p.note = p.note or note  # later boxes of a group have no note of their own
    c = tiger.centre(p)
    if note in GONE or c[1] > 1.78 and c[0] > DECK and p.mat != "rod" and note != "Aerial":
        continue
    keep.append(p)
tank.sections["bodyModel"][:] = keep
for k in ("leftTrackWheelModels", "rightTrackWheelModels"):
    for p in tank.sections[k]:
        p.only = TANK.get(p.only, p.only)
for k in ("turretModel", "barrelModel", "animBarrelModel", "gunModel", "turretDoorCloseModel", "turretDoorOpenModel"):
    tank.sections[k] = []
for k in ("turretDoorCloseModel", "turretDoorOpenModel"):
    del tank.sections[k]
tank.sections.update({"bodyDoorCloseModel": [], "bodyDoorOpenModel": []})

# ------------------------------------------------------------------ casemate
HW, SW = .96, 1.57
RY, ROOF = 1.78, 2.66
RH = 1.283  # half width of the roof
F = 3.93  # the front plate stands at 45 degrees: x + y = F
B0, B1 = -.98, -.81  # its rear below and above
N = unit((1, 1, 0))


def front(y, z, o=0.):
    """A point on the front plate, o away from it."""
    return np.array((F - y, y, z)) + N * o


def wide(y):
    """Half the width of the casemate at the height y."""
    return SW + (RH - SW) * np.clip((np.asarray(y, float) - RY) / (ROOF - RY), 0, 1)


def rear(y, z, o=0.):
    n = unit((-(ROOF - RY), B1 - B0, 0))
    return np.array((B0 + (B1 - B0) * (y - RY) / (ROOF - RY), y, z)) + n * o


tank.section("bodyModel")
side([(-2.70, 1.26), (F - 1.425, 1.425), (F - RY, RY), (-2.785, 1.80)], -SW, SW, note="Superstructure")
q = [(B0, RY - .01, SW), (F - RY + .01, RY - .01, SW), (F - ROOF, ROOF, RH), (B1, ROOF, RH)]
add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Casemate")
# the front plate is a slab of its own that stands out a little
q = [(1.43, 1.545), (ROOF - .03, RH - .02)]
add(P8([tuple(front(y, s * z, o)) for o in (-.01, .025) for y, z, s in ((q[0][0], q[0][1], -1), (q[0][0], q[0][1], 1), (q[1][0], q[1][1], 1), (q[1][0], q[1][1], -1))], "paint"), "Front plate")
for s in LR:
    a, b = front(ROOF - .12, s * (RH - .05), .035), front(ROOF - .12, s * (RH - .36), .035)
    rod(a, b, .09, "cast", "Lugs on the front plate", up=N, h=.07)
# driver's visor, opening of the gun sight, ball mount of the machine gun
VY, VZ = 1.80, -.59
rod(front(VY - .03, VZ - .22, .03), front(VY - .03, VZ + .22, .03), .17, "visor", "Driver's visor", up=N, h=.11)
rod(front(VY + .08, VZ - .24, .04), front(VY + .08, VZ + .24, .04), .07, "paint", "Driver's visor", up=N, h=.14)
SY, SZ = 2.15, -.66
for a, b, w in (((-.13, -.17), (-.13, .17), .05), ((.13, -.17), (.13, .17), .05), ((-.13, -.15), (.13, -.15), .05), ((-.13, .15), (.13, .15), .05)):
    rod(front(SY + a[0] * .71, SZ + a[1], .03), front(SY + b[0] * .71, SZ + b[1], .03), w, "paint", "Frame around the opening of the gun sight", up=N, h=.05)
rod(front(SY, SZ - .12, .026), front(SY, SZ + .12, .026), .20, "sighthole", "Opening of the gun sight", up=N, h=.004)
c = front(1.87, 1.12)
cyl(c, c + N * .07, .225, .205, 10, "cast", "Ball mount of the bow MG")
cyl(c + N * .07, c + N * .13, .205, .13, 10, "cast", "Ball mount of the bow MG")
MG = c + N * .09
# ring around the ball of the mortar
TX, TY, GZ = 1.42, 2.07, .26  # trunnions of the mortar, right of the middle
c = front(2.05, GZ)
cyl(c, c + N * .05, .66, .64, 12, "cast", "Ring around the ball mantlet")

# ------------------------------------------------------------------ roof
y = ROOF
cyl((.89, y - .01, .89), (.89, y + .15, .89), .245, .165, 10, "cast", "Dome of the ventilator", flat=1)
cyl((-.40, y - .01, -.73), (-.40, y + .035, -.73), .13, .12, 8, "cast", "Close defence weapon", flat=1)
HX, HZ, HR = -.51, -.27, .30
cyl((HX, y - .01, HZ), (HX, y + .02, HZ), HR + .03, HR + .03, 12, "paint", "Rim of the loading hatch")
rod((HX + .24, y + .01, HZ - .33), (HX + .24, y + .01, HZ + .33), .05, "steel", "Hinge of the loading hatch", h=.04)
for x in (-.05, .70):
    rod((x, y + .03, -.02), (x, y + .03, .24), .022, "steel", "Handles on the roof", h=.06)
box(.45, .57, y - .01, y + .06, -.90, -.74, "periscope", "Periscope of the driver")
box(-.10, .02, y - .01, y + .07, -.94, -.80, "periscope", "Periscope of the commander")
for x, z in ((B1 + .10, -1.16), (B1 + .10, .95), (1.15, -1.16), (1.15, 1.16)):
    rod((x - .05, y + .035, z), (x + .05, y + .035, z), .035, "steel", "Lifting hooks", h=.09)
tank.section("bodyDoorCloseModel")
cyl((HX, y + .02, HZ), (HX, y + .05, HZ), HR, HR - .01, 12, "lid2", "Loading hatch, closed", flat=1)
rod((HX - .10, y + .075, HZ), (HX + .10, y + .075, HZ), .03, "steel", "Loading hatch, closed")
tank.section("bodyDoorOpenModel")
cyl((HX + .31, y + .34, HZ), (HX + .34, y + .34, HZ), HR, HR - .01, 12, "lid2", "Loading hatch, open", flat=1)
cyl((HX, y + .02, HZ), (HX, y + .024, HZ), HR - .03, HR - .03, 12, "hole", "Loading hatch, open", flat=1)

# ------------------------------------------------------------------ rear of the casemate: round hatch and crane for the rounds
tank.section("bodyModel")
cyl(rear(2.20, 0, -.01), rear(2.20, 0, .05), .27, .255, 12, "rearhatch", "Hatch in the rear of the casemate", up=(0, 1, 0), flat=1)
for d in (-.07, .07):
    rod(rear(2.20 + d, -.14, .065), rear(2.20 + d, -.36, .065), .05, "steel", "Hatch in the rear of the casemate", up=(1, 0, 0), h=.03)
rod(rear(2.20, -.36, .03), rear(2.20, -.42, .03), .20, "cast", "Hatch in the rear of the casemate", up=(1, 0, 0), h=.06)
CX, CZ, CY = -1.09, 1.15, 3.19
cyl((CX, 2.02, CZ), (CX, 3.40, CZ), .045, .04, 8, "paint", "Crane for the rounds: mast")
for h in (2.05, 2.56):
    rod((CX, h, CZ), rear(h, CZ), .10, "cast", "Crane for the rounds: brackets", h=.07)
rod((CX, CY, CZ), (.20, CY, CZ), .045, "paint", "Crane for the rounds: jib", h=.06)
rod((CX, 3.38, CZ), (.02, CY + .07, CZ), .025, "steel", "Crane for the rounds: stay")
for x in (-.82, .12):
    cyl((x, CY, CZ - .035), (x, CY, CZ + .035), .075, .075, 8, "steel", "Crane for the rounds: pulleys")
cyl((CX + .11, 2.80, CZ - .10), (CX + .11, 2.80, CZ + .08), .10, .10, 8, "paint", "Crane for the rounds: winch")
rod((CX + .11, 2.80, CZ + .08), (CX + .11, 2.80, CZ + .16), .03, "steel", "Crane for the rounds: winch")
rod((CX + .11, 2.80, CZ + .15), (CX - .06, 2.66, CZ + .15), .03, "steel", "Crane for the rounds: winch")
rod((CX + .13, 2.89, CZ), (-.84, CY - .07, CZ), .014, "cable", "Crane for the rounds: cable")
rod((-.82, CY - .075, CZ), (.12, CY - .075, CZ), .014, "cable", "Crane for the rounds: cable")
rod((.19, CY, CZ), (.19, CY - .22, CZ), .014, "cable", "Crane for the rounds: cable")
rod((.19, CY - .20, CZ), (.19, CY - .32, CZ), .06, "steel", "Crane for the rounds: hook", h=.03)

# ------------------------------------------------------------------ towing cables, which hang over the sides of the casemate
for s in LR:
    at = lambda x, yy, o=.03: np.array((x, yy, s * (wide(yy) + o)))
    pts = [(-2.20, 1.825, s * 1.42), (-1.62, 1.84, s * 1.49), at(-1.06, 2.24), at(-.35, 2.45), at(.70, 2.56), at(.98, 2.26), at(.80, 1.90), at(.42, 1.60, .05), at(-.45, 1.585, .05), at(-1.25, 1.66, .05), (-1.80, 1.84, s * 1.46)]
    for a, b in zip(pts, pts[1:]):
        rod(a, b, .045, "cable", "Towing cables")
    for a, b in ((pts[0], pts[1]), (pts[-1], pts[-2])):
        a, d = np.array(a), unit(np.array(a) - b) * (1, 0, 1)
        rod(a, a + d * .20, .10, "eye", "Towing cables", h=.045)
    for x, yy in ((-.30, 2.46), (.45, 2.535), (-.05, 1.59)):
        rod(at(x - .03, yy, .025), at(x + .03, yy, .025), .09, "steel", "Towing cables", h=.06)
# headlight on the left of the nose
c = np.array((2.74, 1.35, -.80))
rod(c, c + (0, .09, 0), .05, "steel", "Headlight")
cyl(c + (-.05, .15, 0), c + (.03, .15, 0), .06, .095, 8, "lamp", "Headlight")
cyl(c + (.03, .15, 0), c + (.09, .15, 0), .095, .095, 8, "lamp", "Headlight", lens=1)
# plate of 50 mm on the nose of the prototype
nose = np.array(((2.813, .675), (3.085, 1.262)))
out = np.array((.905, -.42)) / np.hypot(.905, .42)
side([tuple(nose[0]), tuple(nose[0] + out * .05), tuple(nose[1] + out * .05), tuple(nose[1])], -.78, .78, "paint", "Plate of 50 mm on the nose", only=PROTO)


# ------------------------------------------------------------------ mortar: the ball pitches and turns as a whole
def rings(cuts, mat, note, n=12):
    """Body of round or oval slabs between rings (x, height of the middle, half height, half width)."""
    z = sorted(round(-np.cos(np.pi / n + 2 * np.pi * i / n), 6) for i in range(n // 2))
    for a, b in zip(cuts, cuts[1:]):
        for c0, c1 in zip(z, z[1:]):
            q = [(x, yy + k * h, w * np.sqrt(1 - k * k)) for (x, yy, h, w), k in ((a, c0), (b, c0), (b, c1), (a, c1))]
            add(P8([(x, v, GZ - w) for x, v, w in q] + [(x, v, GZ + w) for x, v, w in q], mat), note)


tank.section("turretModel")
R = .585
ball = lambda x: (TX + x, TY, *(np.sqrt(R * R - x * x),) * 2)
rings([ball(-.10), ball(.14), ball(.32), ball(.44), ball(.52)], "ball", "Ball mantlet")
tank.section("barrelModel")
cyl((1.80, TY, GZ), (2.14, TY, GZ), .315, .315, 10, "cast", "Neck of the mantlet")
rings([(2.10, TY - .01, .375, .53), (2.17, TY - .01, .375, .51), (2.38, TY, .30, .30)], "cast", "Shield in front of the ball")
tank.section("animBarrelModel")
MUZZLE, BORE = 2.88, .19
cyl((2.30, TY, GZ), (MUZZLE, TY, GZ), .28, .28, 12, "barrel", "38 cm RW 61 L/5.4")
cyl((MUZZLE, TY, GZ), (MUZZLE + .004, TY, GZ), .28, .28, 12, "muzzle", "Muzzle with the vents for the gases of the rocket", flat=1)
cyl((MUZZLE - .05, TY, GZ), (MUZZLE + .002, TY, GZ), .37, .37, 12, "barrel", "Counterweight around the muzzle", only=RING)
box(MUZZLE - .11, MUZZLE - .01, TY + .33, TY + .385, GZ - .09, GZ + .09, "barrel", "Counterweight around the muzzle", only=RING)

# ------------------------------------------------------------------ bow machine gun
tank.section("gunModel")
cyl(MG - (.02, 0, 0), MG + (.09, 0, 0), .12, .075, 8, "cast", "Ball")
rod(MG + (.08, 0, 0), MG + (.33, 0, 0), .05, "gun", "MG 34")
rod(MG + (.33, 0, 0), MG + (.37, 0, 0), .036, "gun", "MG 34")
parts = tank.parts()

if __name__ == "__main__":
    tank.report(ignore=("rod",))
    for v in STATES:
        print(v, "boxes seen", len(tank.scene(variant=v)))
    print("links per side", round(len(links()) / len(tank.sections["fancyTrackModel"]) / 2, 1))
