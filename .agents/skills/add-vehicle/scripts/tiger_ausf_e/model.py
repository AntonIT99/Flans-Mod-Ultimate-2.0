"""Pz.Kpfw. Tiger Ausf. E in two states that share one model: "mid" as built in December 1943, "late" as built in April 1944.

Built from the Ausf. H1 of tiger_ausf_h1: this file removes what had gone by then and adds the rest. A part of one state only has its name in
`only`; the skins of the other state leave it transparent. Same coordinates as the H1. Run this file to print the box count, size and links.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from cat_parts import cast_cupola, light_brake, steel_wheel

spec = importlib.util.spec_from_file_location("tiger_h1", HERE.parent / "tiger_ausf_h1/model.py")
h1 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h1)

tank, U, G, sec, LR = h1.tank, h1.U, h1.G, h1.sec, h1.LR
B, R, rr, TX, TY, TZ, MG, PITCH = h1.B, h1.R, h1.rr, h1.TX, h1.TY, h1.TZ, h1.MG, h1.PITCH
add, box, side, plan, rod, cyl = tank.add, tank.box, tank.side, tank.plan, tank.rod, tank.cyl
MID, LATE = "mid", "late"


# ------------------------------------------------------------------ what the H1 had and the Ausf. E had no longer
def centre(p):
    c = (p.P.min(0) + p.P.max(0)) / 2
    return np.array((c[0], c[1] - G, c[2])) / U


GONE = {"Headlights", "S-mine dischargers", "Feifel air filters", "Track tool box", "Commander's drum cupola", "Loader's hatch", "Pistol port", "Smoke candle dischargers"}
# parts without a name of their own: brackets and hoses of the filters, lid of the tool box
NAMELESS = [(-2.81, 1.75, 1.255), (-2.81, 1.75, -1.255), (-1.74, 1.90, .27), (-1.74, 1.90, -.27), (-2.85, 1.455, -1.275)]
gone = 0
for k in sec:
    keep = []
    for p in sec[k]:
        c = centre(p)
        if p.note in GONE or p.mat in ("filter", "hose", "lamp", "smoke") or k.startswith("turretDoor") or k == "turretModel" and p.note == "Ventilator" \
                or any(np.abs(c - q).max() < .02 for q in NAMELESS):
            gone += 1
            continue
        if k == "animBarrelModel" and p.mat in ("brake", "hole") or p.mat in ("tyre", "tyre2", "drum", "idler") \
                or p.mat in ("wood", "steel") and c[0] > 2.4 and 1.3 < c[1] < 1.5 and abs(c[2] + .05) < .02:
            p.only = MID
        keep.append(p)
    sec[k][:] = keep
assert gone == 101, gone

# ------------------------------------------------------------------ hull
tank.section("bodyModel")
rod((2.30, 1.70, 0), (2.30, 1.60, 0), .05, "steel", "Headlight in the middle of the front plate")
cyl((2.27, 1.70, 0), (2.36, 1.70, 0), .07, .105, 8, "lamp")
cyl((2.36, 1.70, 0), (2.43, 1.70, 0), .105, .105, 8, "lamp", lens=1)
# travel lock for the gun when it points to the rear, folded down on the rear plate; its place right of the middle is not measured
for z in (.70, 1.06):
    box(-2.80, -2.68, 1.80, 1.86, z - .04, z + .04, "cast", "Travel lock for the gun", only=MID)
    rod((-2.81, 1.83, z), (-2.90, 1.36, .88 + (z - .88) * .35), .05, "paint", only=MID)
rod((-2.91, 1.36, .76), (-2.91, 1.36, 1.0), .11, "cast", only=MID, h=.09)
# guard of the gap below the turret: three segments of 95 degrees, open towards the engine deck
a = np.radians(np.linspace(-142.5, 142.5, 10))
for t, q in zip(a, a[1:]):
    rod((1.262 * np.cos(t), 1.815, 1.262 * np.sin(t)), (1.262 * np.cos(q), 1.815, 1.262 * np.sin(q)), .08, "paint", "Guard of the turret ring", only=LATE, h=.035)
# twelve links of spare track across the nose
nose = np.array(((2.836, .70), (3.073, 1.21)))
out = np.array((.905, -.42)) / np.hypot(.905, .42)
side([tuple(nose[0]), tuple(nose[0] + out * .05), tuple(nose[1] + out * .05), tuple(nose[1])], -.80, .80, "spare", "Spare links on the nose", only=LATE)
for t in (.42, .82):
    c = nose[0] + (nose[1] - nose[0]) * t
    for i in range(6):
        z = -.665 + .266 * i
        rod((*(c + out * .04), z), (*(c + out * .12), z), .09, "sparehorn", only=LATE, h=.07)

# ------------------------------------------------------------------ turret
tank.section("turretModel")
CX, CZ = -.40, -.54
cast_cupola(tank, CX, R, CZ, 2.735 - R)
box(-.18 - .25, -.18 + .25, R - .01, 2.65, .65 - .27, .65 + .27, note="Loader's hatch, old", only=MID)
box(-.18 - .26, -.18 + .26, R - .01, 2.645, .635 - .31, .635 + .31, note="Loader's hatch, hinged", only=LATE)
cyl((0, R - .01, .015), (0, 2.68, .015), .19, .17, 8, "paint", "Ventilator over the breech")
plan([(.32, .555), (.47, .51), (.47, .78), (.32, .735)], 2.58, 2.70, note="Cover of the loader's periscope")
cyl((-.68, R - .01, .57), (-.68, 2.66, .57), .125, .11, 8, "cast", "Close defence weapon", only=LATE)
# spare links in their holders: five on the left, two on the right
for s, xs in ((-1, (-.555, -.35, -.145, .06, .265)), (1, (-.10, .105))):
    for x in xs:
        n = np.array((x, 0, s * np.sqrt((rr * 1.012) ** 2 - x * x))) / (rr * 1.012)
        c = n * (rr * 1.012) + (0, 2.225, 0)
        rod(c + n * .055 - (0, .363, 0), c + n * .055 + (0, .363, 0), .135, "spare", "Spare links", up=n, h=.05)
        for y in (0, -.235):
            rod(c + n * .06 + (0, y, 0), c + n * .16 + (0, y, 0), .06, "sparehorn", h=.075)
tank.section("turretDoorCloseModel")
cyl((CX, 2.80, CZ), (CX, 2.835, CZ), .26, .245, 12, "lid2", "Hatch covers, closed", flat=1)
rod((CX - .08, 2.85, CZ), (CX + .08, 2.85, CZ), .03, "steel")
box(-.18 - .21, -.18 + .21, 2.65, 2.685, .65 - .23, .65 + .23, "lid", only=MID)
box(-.18 - .23, -.18 + .23, 2.645, 2.675, .635 - .27, .635 + .27, "lid", only=LATE)
rod((-.18, 2.71, .54), (-.18, 2.71, .72), .03, "steel")
tank.section("turretDoorOpenModel")
cyl((CX - .30, 2.875, CZ - .36), (CX - .30, 2.91, CZ - .36), .26, .245, 12, "lid2", "Hatch covers, open", flat=1)
rod((CX - .12, 2.80, CZ - .22), (CX - .12, 2.89, CZ - .22), .06, "steel")
box(CX - .19, CX + .19, 2.795, 2.806, CZ - .19, CZ + .19, "hole")
box(.06, .10, 2.65, 3.05, .65 - .23, .65 + .23, "lid", only=MID)
box(.05, .08, 2.645, 3.12, .635 - .27, .635 + .27, "lid", only=LATE)
box(-.37, .01, 2.648, 2.655, .45, .85, "hole")

# ------------------------------------------------------------------ gun: the lighter muzzle brake of the late tank
tank.section("animBarrelModel")
light_brake(tank, 4.79, TY, LATE)

# ------------------------------------------------------------------ running gear: steel wheels in four rows, smaller idler
for name, s in zip(("leftTrackWheelModels", "rightTrackWheelModels"), LR):
    tank.section(name)

    for i, x in enumerate(h1.AX):
        c = (x, h1.WY)
        if i % 2:
            steel_wheel(tank, s, c, 1.60, 1.685, 16, note="Steel wheels, outer rows", only=LATE)
            steel_wheel(tank, s, c, 1.235, 1.325, 8, "steelwheel2", only=LATE)
        else:
            steel_wheel(tank, s, c, 1.475, 1.555, 12, note="Steel wheels, inner rows", only=LATE)
            steel_wheel(tank, s, c, 1.36, 1.44, 8, "steelwheel2", only=LATE)
    steel_wheel(tank, s, h1.ID, 1.47, 1.55, 12, "idler2", "Idler of 600 mm", .30, only=LATE)
    steel_wheel(tank, s, h1.ID, 1.09, 1.17, 8, "idler2", r=.30, only=LATE)

# one track for both idlers: it lies between their radii
TR = h1.path(.335)
parts = tank.parts()


def links():
    return tank.links(TR, PITCH, TZ)


if __name__ == "__main__":
    tank.report(ignore=("rod",))
    for v in (MID, LATE):
        print(v, "boxes seen", len(tank.scene(variant=v)))
    print("links per side", round(len(links()) / len(sec["fancyTrackModel"]) / 2, 1))
