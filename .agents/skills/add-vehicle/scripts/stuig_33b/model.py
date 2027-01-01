"""Sturm-Infanteriegeschuetz 33B of 1942 in metres: x forward, y above the ground, z to the right, the coordinates of the StuG III.

Hull and running gear are those of the StuG III Ausf. E, which has them from the Panzer III, the howitzer is the 15 cm sIG 33 of howitzers.py. The box-shaped superstructure
was measured on a reference mesh and checked against the published 5.40 x 2.90 x 2.30 m and photographs: the surviving vehicle in Kubinka for front and sides, one lost at
Stalingrad for roof and rear deck. Run this file to print the box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import howitzers  # noqa: E402
from at_guns import Mount  # noqa: E402
from vehicle_kit import Model  # noqa: E402


def load(name, folder):
    spec = importlib.util.spec_from_file_location(name, HERE.parent / folder / "model.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


STUG = load("stug_iii_of_33b", "stug_iii")
LR, U, G, PITCH, TZ, borrow, sbox, panzer = (getattr(STUG, k) for k in ("LR", "U", "G", "PITCH", "TZ", "borrow", "sbox", "panzer"))
FY, TOP, REAR = 1.29, 2.30, -.62  # foot and roof of the superstructure, its rear wall
GUN = (.67, 1.90, .085)  # trunnions, which lie behind the breech
SLOT = (-.155, .325)  # opening for the gun between two bolted strips
BALL = np.array((1.68, 1.58, .74))  # ball mount of the machine gun
COVER = (.84, -.17)  # round plate above the head of the sight
HATCH = (-.50, .06, -.92, -.40)
# parts of the Panzer III that the vehicle did not have or that lie below the wide superstructure
GONE = (STUG.PANZER - {"Side lights", "Covered driving light"}) | {"Cover of the smoke candles", "Smoke candles", "Cowls on the engine deck", "Hatches over the brakes", "Jack", "Crowbar",
                                                                  "Fire extinguisher", "Shovel"}


def front(y):
    """x of the front plate at height y."""
    return 1.70 - (y - FY) * .178


def half(y):
    """Half width of the superstructure at height y."""
    return 1.375 - (y - FY) * .315


def superstructure(t):
    """Box of flat plates with a slot for the gun in its front."""
    note, d = "Box superstructure", .26
    q = lambda x, y, z: [(x(FY), FY, z(FY)), (x(y), y, z(y))]
    inner = lambda y: front(y) - d
    t.add(t.corners([(REAR, FY, -half(FY)), (inner(FY), FY, -half(FY)), (inner(TOP), TOP, -half(TOP)), (REAR, TOP, -half(TOP)),
                     (REAR, FY, half(FY)), (inner(FY), FY, half(FY)), (inner(TOP), TOP, half(TOP)), (REAR, TOP, half(TOP))], "paint"), note, rims=(REAR, 9))
    for s, edge in zip(LR, SLOT):
        a = [(inner(FY), FY), (front(FY), FY), (front(TOP), TOP), (inner(TOP), TOP)]
        t.add(t.corners([(x, y, edge) for x, y in a] + [(x, y, s * half(y)) for x, y in a], "paint"), note, rims=(9, 9))
        # angle along the foot of the side
        sbox(t, s, REAR, 1.66, FY - .02, FY + .02, 1.35, 1.425, "steel", "Angle along the superstructure")
    t.side([(inner(FY), FY), (inner(FY) + .012, FY), (inner(TOP) + .012, TOP - .03), (inner(TOP), TOP - .03)], *SLOT, "hole", "Opening for the gun")
    t.side([(inner(TOP) - .01, TOP - .03), (front(TOP - .03) - .05, TOP - .03), (front(TOP) - .05, TOP), (inner(TOP) - .01, TOP)], *SLOT, "paint", note, rims=(9, 9))


def gun_opening(t):
    """Two bolted strips, the plate above the barrel that stands higher than the roof, and the bent splash plate below the gun."""
    for (z0, z1), top in (((-.275, -.155), 2.335), ((.325, .445), 2.30)):
        t.side([(front(FY - .03), FY - .03), (front(FY - .03) + .04, FY - .03), (front(top) + .04, top), (front(top), top)], z0, z1, "strip", "Strips beside the gun")
    note, z = "Plate above the gun", GUN[2]
    a = lambda y, o: front(y) + o
    slab = lambda y0, y1: [(a(y0, -.05), y0), (a(y0, .012), y0), (a(y1, .012), y1), (a(y1, -.05), y1)]
    t.side(slab(2.03, 2.385), *SLOT, "plate", note)
    for s, edge in zip(LR, SLOT):
        t.side(slab(1.86, 2.03), *sorted((edge, z + s * .145)), "plate", note)
        x0, x1 = a(1.94, -.05), a(1.94, .012)
        t.add(t.corners([(x0, 1.95, z + s * .146), (x1, 1.95, z + s * .146), (x1, 2.031, z + s * .146), (x0, 2.031, z + s * .146),
                         (x0, 2.029, z + s * .065), (x1, 2.029, z + s * .065), (x1, 2.031, z + s * .065), (x0, 2.031, z + s * .065)], "plate"), note)
    note = "Splash plate below the gun"
    for (xa, ya, wa), (xb, yb, wb) in (((1.66, 1.43, .235), (1.80, 1.33, .235)), ((1.80, 1.33, .235), (2.02, 1.215, .30))):
        t.add(t.corners([(xa, ya - .02, z - wa), (xb, yb - .02, z - wb), (xb, yb, z - wb), (xa, ya, z - wa),
                         (xa, ya - .02, z + wa), (xb, yb - .02, z + wb), (xb, yb, z + wb), (xa, ya, z + wa)], "plate"), note)


def front_fittings(t):
    """Driver's visor with the holes of his periscope above it, and the armour around the ball mount."""
    y = 1.30
    t.side([(front(y), y), (front(y) + .085, y), (front(y + .09) + .085, y + .09), (front(y + .09), y + .09)], -.83, -.41, "visor", "Driver's visor")
    t.side([(front(y + .09), y + .09), (front(y + .09) + .15, y + .09), (front(y + .17) + .10, y + .17), (front(y + .17), y + .17)], -.85, -.39, "visor")
    for z0, z1, top in ((-.74, -.50, 1.62), (-.79, -.74, 1.56), (-.50, -.45, 1.56)):
        t.side([(front(1.47), 1.47), (front(1.47) + .035, 1.47), (front(top) + .035, top), (front(top), top)], z0, z1, "visor", "Plate with the periscope holes")
    b = BALL
    for o, w, h in ((.03, .165, .135), (.055, .13, .10)):
        y0, y1 = b[1] - h, b[1] + h
        t.side([(front(y0), y0), (front(y0) + o, y0), (front(y1) + o, y1), (front(y1), y1)], b[2] - w, b[2] + w, "ballplate", "Ball mount of the machine gun")
    # lamp on the left track guard is that of the Panzer III; hooks on the upper corners of the sides
    for s in LR:
        for x in (1.33, -.47):
            p = np.array((x, 2.16, s * half(2.16)))
            t.rod(p, p + (0, .03, s * .07), .05, "steel", "Lifting hooks", h=.035)
            t.rod(p + (0, .02, s * .055), p + (0, .085, s * .055), .05, "steel", h=.03)


def roof(t):
    """Hatch at the left rear, and a round plate on four feet that covers the head of the periscope sight."""
    x0, x1, z0, z1 = HATCH
    t.section("bodyDoorCloseModel")
    t.box(x0, x1, TOP - .005, TOP + .022, z0, z1, "hatch", "Roof hatch, closed")
    t.section("bodyDoorOpenModel")
    t.add(t.corners([(x0, TOP + .01, z1 - .005), (x1, TOP + .01, z1 - .005), (x1, TOP + .49, z1 + .17), (x0, TOP + .49, z1 + .17),
                     (x0, TOP + .01, z1 + .022), (x1, TOP + .01, z1 + .022), (x1, TOP + .48, z1 + .197), (x0, TOP + .48, z1 + .197)], "hatch"), "Roof hatch, open")
    t.box(x0 + .02, x1 - .02, TOP - .005, TOP + .006, z0 + .02, z1 - .02, "hole")
    t.section("bodyModel")
    for x in (x0 + .13, x1 - .13):
        t.box(x - .055, x + .055, TOP, TOP + .035, z1 + .005, z1 + .065, "steel", "Hinges")
    x, z = COVER
    for a, b in ((-.17, -.17), (-.17, .17), (.17, -.17), (.17, .17)):
        t.rod((x + a, TOP, z + b), (x + a, TOP + .10, z + b), .035, "steel", "Cover of the sight")
    t.cyl((x, TOP + .095, z), (x, TOP + .115, z), .29, .29, 14, "cast", "Cover of the sight", flat=1)
    t.box(x - .05, x + .05, TOP - .01, TOP + .085, z - .05, z + .05, "scope", "Head of the sight")


def hull_front(t):
    """30 mm armour bolted on nose and glacis, with round covers over the air outlets of the brakes."""
    borrow(t, panzer("h").tank.sections["bodyModel"], only=("Armour bolted on the nose",))
    glacis = lambda x: 1.19 - (x - 1.80) * .105
    t.side([(1.80, glacis(1.80) - .01), (2.42, glacis(2.42) - .01), (2.42, glacis(2.42) + .03), (1.80, glacis(1.80) + .03)], -.90, .90, "glacis", "Armour bolted on the glacis")
    for s in LR:
        c, n = np.array((2.18, glacis(2.18) + .025, s * .62)), np.array((.104, .995, 0))
        t.cyl(c, c + n * .03, .125, .115, 10, "cast", "Covers of the air outlets", flat=1)


def rear_deck(t):
    """Long box on feet across the rear of the engine deck, and two spare wheels on each track guard."""
    deck = lambda x: np.interp(x, (-2.35, -1.50, -.43), (1.39, 1.55, 1.575))
    t.side([(-2.33, 1.64), (-1.93, 1.64), (-1.93, 1.99), (-2.33, 1.93)], -.78, .78, "stowage", "Stowage box on the engine deck")
    t.side([(-2.345, 1.915), (-1.915, 1.975), (-1.915, 2.00), (-2.345, 1.94)], -.795, .795, "stowagelid")
    for x in (-2.26, -2.00):
        for z in (-.70, .70):
            t.rod((x, deck(x) - .02, z), (x, 1.645, z), .04, "paint", "Feet of the box")
    STUG.spare_wheels(t, -1.86)
    gy = lambda x: np.interp(x, (-2.25, -1.55, .95, 1.80, 2.62), (1.262, 1.305, 1.318, 1.285, 1.21))
    for s in LR:
        for x in (-1.58, 1.74):
            sbox(t, s, x - .018, x + .018, gy(x), gy(x) + .028, 1.0, 1.45, "steel", "Braces of the track guards")
    # aerial on the rear wall
    z = -.90
    t.box(REAR - .11, REAR, 2.06, 2.15, z - .045, z + .045, "cast", "Aerial")
    t.rod((REAR - .065, 2.15, z), (REAR - .065, 2.26, z), .05, "cast")
    t.rod((REAR - .065, 2.26, z), (REAR - .065, 3.80, z), .02, "rod")


def howitzer(t):
    """The sIG 33 with what its armour leaves visible."""
    m = Mount(t, GUN)
    howitzers.sig33_barrel(m)
    howitzers.sig33_cradle(m, arcs=False)
    for k in ("barrelModel", "animBarrelModel"):  # the rest lies inside
        name = None
        for p in t.sections[k]:
            name = p.note = p.note or name
        t.sections[k][:] = [p for p in t.sections[k] if p.P[:, 0].max() > 1.45 * U]
    return GUN[0] + howitzers.SIG33["muzzle"]


def build():
    t = Model(units=U, ground=G)
    t.sections.update(bodyDoorCloseModel=[], bodyDoorOpenModel=[])
    t.section("bodyModel")
    borrow(t, panzer("f").tank.sections["bodyModel"], skip=GONE)
    t.sections["bodyModel"][:] = [p for p in t.sections["bodyModel"] if not (p.note == "Hinges" and p.P[:, 0].min() > 1.8 * U)]
    hull_front(t)
    superstructure(t)
    gun_opening(t)
    front_fittings(t)
    roof(t)
    rear_deck(t)
    muzzle = howitzer(t)
    t.section("gunModel")
    t.cyl(BALL - (.02, 0, 0), BALL + (.085, 0, 0), .095, .055, 8, "cast", "Ball")
    t.rod(BALL + (.08, 0, 0), BALL + (.27, 0, 0), .055, "gun", "MG 34")
    t.rod(BALL + (.27, 0, 0), BALL + (.36, 0, 0), .035, "gun")
    path = STUG.running_gear(t, "e")
    return SimpleNamespace(kind="33b", tank=t, parts=t.parts(), units=U, muzzle=muzzle, mg=BALL, gun_z=GUN[2], trunnion=GUN, gunscale=1., bore=(0, GUN[1]), cupola=None, states=(None,), path=path,
                           links=lambda: t.links(path, PITCH, TZ))


if __name__ == "__main__":
    v = build()
    v.tank.report(ignore=("rod",))
    print("boxes", len(v.tank.scene()), "muzzle", round(v.muzzle, 3))
