"""Sturmgeschuetz IV (Sd.Kfz. 167) in the states of its production, in metres: x forward, y above the ground, z to the right.

Hull and running gear are those of the Pz.Kpfw. IV Ausf. J of panzer_iv_ausf_j, in the same coordinates. Superstructure, mantlets and gun are those of the Sturmgeschuetz III
Ausf. G of stug_iii, moved by SHIFT. New are the strips that fit the superstructure to the wider hull, the driver's armoured box, the concrete and the skirts.
The type had no versions, only changes in the course of production: a part that came or went with one names its states in `only`; the skins of the other states leave it
transparent. Run this file to print the box count, size and links.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))


def script(folder):
    spec = importlib.util.spec_from_file_location(folder + "_base", HERE.parent / folder / "model.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


j, g = script("panzer_iv_ausf_j"), script("stug_iii")
h, tank, LR, U, G = j.h, j.tank, j.LR, j.U, j.G
PITCH, TR, FY, HW = h.PITCH, h.TR, h.FY, h.HW
MESH, PLATES = j.MESH, j.PLATES
add, P8, box, side, rod, cyl, sbox = tank.add, tank.corners, tank.box, tank.side, tank.rod, tank.cyl, h.sbox
# December 1943: box mantlet. Spring 1944: cast mantlet. September 1944: also flame-damping exhausts and the machine gun fired from inside.
# December 1944: also three return rollers, side plates with towing holes, a travel lock, no Zimmerit
FIRST, EARLY, MID, LATE = STATES = "first", "early", "mid", "late"
SHIFT = (-.33, .03, 0)  # from the hull of the Panzer III to that of the Panzer IV
TX, TY, GZ = g.TX + SHIFT[0], g.TY + SHIFT[1], g.GZ
CX, CZ = g.CX + SHIFT[0], g.CZ
MOUNT = tuple(np.add(g.MOUNT, SHIFT))
TZ0 = GZ  # name of the gun's place in the painter of the Panzer IV

# ------------------------------------------------------------------ what the Panzer IV had and the assault gun did not
PANZER = {"Superstructure", "Driver's visor", "Ball mount of the bow MG", "Hatches of driver and radio operator", "Aerial", "Spare links on the right side"}
WHEN = {"Silencer": (FIRST, EARLY), "Flame-damping exhausts": (MID, LATE), "Towing eyes": (FIRST, EARLY, MID), "Side plates with towing holes": (LATE,),
        "Spare road wheels": (FIRST, EARLY, MID), "Box of the spare wheels": (FIRST, EARLY, MID), "Spare links": (FIRST, EARLY, MID)}
for k in ("turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel", "gunModel", "mountModel", "leftPlates", "rightPlates"):
    tank.sections[k] = []
body, note, removed = [], None, 0
for p in tank.sections["bodyModel"]:
    note = p.note or note
    c = j.centre(p)
    if note in PANZER or note == "Spare links" and 1.9 < c[0] < 2.1 or note == "Handles" and c[0] > -.84:
        removed += 1
        continue
    p.note = note
    if note in WHEN:
        p.only = WHEN[note]
    assert p.only not in (j.EARLY, j.LATE), (note, c)
    body.append(p)
assert removed == 30, removed
tank.sections["bodyModel"] = body
for k in ("leftTrackWheelModels", "rightTrackWheelModels"):
    for p in tank.sections[k]:
        if p.only:
            p.only = (LATE,) if p.only == j.LATE else (FIRST, EARLY, MID)
# braces of the mesh in front, where the superstructure of the tank was wider
for s, k in zip(LR, ("leftMesh", "rightMesh")):
    tank.sections[k] = [p for p in tank.sections[k] if not (j.centre(p)[0] > 1. and np.ptp(p.P[:, 2]) > 4 and j.centre(p)[1] > 1.4)]
    tank.section(k)
    rod((1.24, 1.24, s * 1.22), (1.24, 1.585, s * 1.63), .035, "paint", "Braces of the mesh", h=.02)
tank.sections.update(bodyDoorCloseModel=[], bodyDoorOpenModel=[])


# ------------------------------------------------------------------ superstructure of the StuG III Ausf. G
def moved(make, *args, **extra):
    """Adds parts of the StuG III in their place on this hull. The painter of the StuG III paints them, see paint.py."""
    before = {k: len(v) for k, v in tank.sections.items()}
    result = g.moved(tank, SHIFT, make, *args, **extra)
    for k, v in tank.sections.items():
        for p in v[before.get(k, 0):]:
            p.of_iii = True
    return result


tank.section("bodyModel")
moved(g.superstructure_g, floor=1.20)
moved(g.cupola_g, deflector=STATES)
moved(g.loader_hatch_g)
moved(g.sight_g)
moved(g.ventilator_rear)
moved(g.mg_shield, state=(FIRST, EARLY))
moved(g.remote_mg, state=(MID, LATE))
moved(g.close_defence, state=(LATE,))
tank.section("bodyModel")
# strips below its sides, as the hull is lower at the track guards, and the joint with the engine compartment
for s in LR:
    sbox(s, -.77, 1.25, FY, 1.345, .90, 1.237, note="Strips below the superstructure")
    sbox(s, -.86, -.77, FY, 1.60, .60, 1.185, note="Joint with the engine compartment")
    # aerials on the rear wall
    sbox(s, -.86, -.77, 1.72, 1.82, 1.0, 1.08, "cast", "Aerials")
    rod((-.815, 1.82, s * 1.04), (-.815, 1.92, s * 1.04), .05, "cast")
    rod((-.815, 1.92, s * 1.04), (-.815, 3.55, s * 1.04), .02, "rod")
box(-.86, -.77, 1.40, 1.60, -.60, .60, note="Joint with the engine compartment")
for x, z in ((-.62, .98), (-.62, -.98), (.52, .98)):
    y = g.roof_g(x - SHIFT[0], z) + SHIFT[1]
    cyl((x, y - .02, z), (x, y + .025, z), .035, .035, 6, "cast", "Sockets of the winch crane", flat=1, only=(MID, LATE))

# ------------------------------------------------------------------ driver's armoured box: the seat of the Panzer IV lies further forward than that of the Panzer III
Z0, Z1 = -.935, -.245
DX, DY = 1.99, 1.56  # its front at the foot, its roof
side([(1.38, FY - .02), (DX, FY - .02), (DX - .085, DY), (1.38, DY)], Z0, Z1, note="Driver's box")
side([(1.46, DY - .01), (1.84, DY - .01), (1.84, DY + .022), (1.46, DY + .022)], Z0 + .09, Z1 - .09, "hatch", "Driver's hatch")
rod((1.465, DY + .025, Z0 + .16), (1.465, DY + .025, Z1 - .16), .035, "steel")
for z in (-.74, -.44):  # two periscopes under armoured covers
    side([(1.66, DY + .015), (1.83, DY + .015), (1.81, DY + .085), (1.67, DY + .085)], z - .10, z + .10, "scope", "Periscopes of the driver", head=1)
side([(1.38, FY - .02), (1.49, FY - .02), (1.475, 1.285), (1.38, 1.285)], -.32, .56, note="Plate below the gun")
# travel lock of the barrel, folded on the glacis
for s in LR:
    rod((2.10, 1.215, GZ + s * .09), (2.60, 1.09, GZ + s * .05), .03, "steel", "Travel lock", h=.05, only=(LATE,))
rod((2.09, 1.215, GZ - .13), (2.09, 1.215, GZ + .13), .06, "steel", only=(LATE,))
rod((2.60, 1.10, GZ - .10), (2.60, 1.10, GZ + .10), .06, "steel", h=.09, only=(LATE,))
# concrete that the troops poured on the sloping plates beside the gun
for z0, z1 in ((-.90, -.36), (.60, .92)):
    side([(.70, 1.83), (1.385, 1.57), (1.44, 1.655), (.74, 1.915)], z0, z1, "concrete", "Concrete", only=(LATE,))

# ------------------------------------------------------------------ gun
tank.section("barrelModel")
moved(g.collar)
moved(g.box_mantlet, state=(FIRST,))
moved(g.cast_mantlet, state=(EARLY, MID, LATE))
tank.section("animBarrelModel")
muzzle = moved(g.stuk40, 48) + SHIFT[0]

# ------------------------------------------------------------------ skirts: five 5 mm plates a side, higher than on the tank to cover the superstructure
SKX = ((-2.24, 1.57, .57), (-1.34, 1.77, .57), (-.38, 1.77, .57), (.57, 1.77, .57), (1.57, 1.77, .57), (2.50, 1.33, .64))
for s in LR:
    tank.section("leftPlates" if s < 0 else "rightPlates")
    for i, ((x0, t0, b0), (x1, t1, b1)) in enumerate(zip(SKX, SKX[1:])):
        z, lap, bent = 1.645 + .014 * (i % 2), .02 * (i < 4), .06 * (i == 4)
        q = [(x0, b0, z), (x1 + lap, b1, z - bent), (x1 + lap, t1, z - bent), (x0, t0, z)]
        add(P8([(x, y, s * (w + o)) for o in (0, .012) for x, y, w in q], "skirt"), "Skirts of the hull", plate=i)
    for (xa, ya), (xb, yb) in zip(((-2.20, 1.50), (-1.34, 1.62), (1.55, 1.62)), ((-1.34, 1.62), (1.55, 1.62), (2.20, 1.32))):
        rod((xa, ya, s * 1.625), (xb, yb, s * 1.625), .025, "paint", "Rail", h=.045)
    for x, w, y in ((-1.93, 1.18, 1.54), (-1.05, 1.18, 1.58), (-.10, 1.17, 1.62), (.60, 1.17, 1.62)):
        rod((x, y, s * w), (x, y, s * 1.62), .035, "paint", h=.02)
    for x in (-1.93, -1.05, -.10, .86, 1.75):
        rod((x, 1.25, s * 1.42), (x, 1.13, s * 1.64), .035, "paint", h=.02)
    rod((1.45, 1.245, s * 1.40), (1.45, 1.61, s * 1.62), .035, "paint", h=.02)

parts = tank.parts()
links = h.links

if __name__ == "__main__":
    tank.report(ignore=("rod",))
    for v in STATES:
        print(v, len(tank.scene(variant=v, attached=[PLATES])), "muzzle", round(muzzle, 3))
