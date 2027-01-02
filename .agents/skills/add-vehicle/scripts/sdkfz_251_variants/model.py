"""Sd.Kfz. 251 Ausf. D with heavy weapons: 251/2, /9, /10, /16, /17, /21 and /22. All stand on a copy of the finished 251/1, of which only what really differed is taken out.

build(kind) returns what paint.py and build.py need. Axes as in the model of the 251/1: metres, x forward, y above the ground, z to the right. Run this file for box counts.
"""
import importlib.util
import sys
from copy import deepcopy
from pathlib import Path
from types import SimpleNamespace

import numpy as np

SCRIPTS = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(SCRIPTS))


def load(name, folder, file):
    spec = importlib.util.spec_from_file_location(name, SCRIPTS / folder / file)
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


base = load("half_track_251", "sdkfz_251_ausf_d", "model.py")

import halftrack_guns as hg
from at_guns import LR, Mount, pak40_barrel, pak40_cradle, pak40_mount, pak40_shield
from open_parts import clear, round_lying, strip

FLOOR, ROOF, FORK, REST = base.FLOOR, 1.785, base.FORK, base.REST
FRONT_MOUNT = "Rail of the machine gun",
REAR_MOUNT = "Rear mount: post and arm, which reaches into the vehicle",
LOAD = "Boxes of ammunition", "Water canister"


def build(kind):
    t = deepcopy(base.car)
    v = SimpleNamespace(kind=kind, tank=t, units=t.U, height=None, trunnion=None, bore=(0, 0), mounts={}, turrets={}, gunscale=1., rings=())
    {"2": mortar, "9": stummel, "10": pak36, "16": flame, "17": flak, "21": triple, "22": pak40}[kind](v, t)
    fixed = {"frontMountModel": ("MGFront", FORK, "frontMountModel"), "rearMountModel": ("MGRear", REST, "rearMountModel")}
    v.mounts = {k: a for k, a in fixed.items() if t.sections[k]}
    v.parts = t.parts()
    v.links = lambda: t.links(base.TR, base.PITCH, base.TZ)
    return v


def gun(v, t, at, *draw):
    """Draws a weapon with its trunnions at the point at, and marks its parts for the painter of guns."""
    before = {id(p) for p in t.parts()}
    m = Mount(t, at)
    for f in draw:
        f(m)
    for p in t.parts():
        if id(p) not in before:
            p.weapon = True
    t.section("bodyModel")
    return m


def benches(t, test=lambda lo, hi: True):
    strip(t, "Benches", where={"Benches": test})


def no_front(t):
    strip(t, *FRONT_MOUNT)
    clear(t, "frontMountModel")


def no_rear(t):
    strip(t, *REAR_MOUNT)
    clear(t, "rearMountModel")


def rack(m, s, x0, x1, z=.50, note="Racks for the ammunition"):
    """A shelf along the wall. The wall leans outwards, so higher shelves lie farther out."""
    m.box(x0, x1, FLOOR, .94, *hg.pairz(s, z - .08, z - .02), "inside", note)
    m.box(x0, x1, .94, .96, *hg.pairz(s, z - .06, z + .14), "inside")


def shells(m, s, x0, n, step, length, r, rows=2, y=1.02, z=.50):
    """Cartridges that lie along the vehicle in layers against the wall."""
    for i in range(rows):
        for k in range(n):
            round_lying(m, (x0, y + i * step, s * (z + i * .055 + k * step)), (1, 0, 0), length, r)


# ------------------------------------------------------------------ the seven versions
def mortar(v, t):
    benches(t, lambda lo, hi: lo[0] > -1.31)
    strip(t, *LOAD)
    at = (-1.02, .86, 0)
    gun(v, t, at, hg.grw34_tube, lambda m: hg.grw34_base(m, FLOOR - at[1] + .012))

    def load_(m):
        for s in LR:
            rack(m, s, -1.26, -.32, .54)
            for x0 in (-1.27, -.76):
                hg.mortar_boxes(m, x0, .965, .575, s, 2)
        for i in range(3):
            hg.mortar_round(m, -1.60 - i * .13, FLOOR + .02, .24)
        m.box(-1.95, -1.53, FLOOR, FLOOR + .02, .17, .31, "ammobin", "Tray of ready rounds")
        m.box(-2.26, -1.84, FLOOR + .012, FLOOR + .07, -.30, .10, "cast", "Base plate for the use on the ground")
    gun(v, t, (0, 0, 0), load_)
    v.trunnion, v.muzzle = at, at[0] + hg.GRW34["muzzle"]


def stummel(v, t):
    no_front(t)
    benches(t, lambda lo, hi: lo[0] > -1.31 or lo[2] > 0)
    strip(t, *LOAD)
    at = (.30, 2.015, 0)
    gun(v, t, at, hg.k51_gun, lambda m: hg.k51_mount(m, ROOF - at[1]), lambda m: hg.k51_shield(m, ROOF - at[1]))

    def load_(m):
        rack(m, 1, -2.22, -.40)
        for x0 in (-2.15, -1.55, -.95):
            shells(m, 1, x0, 2, .105, .50, .046, 3, 1.02, .52)
        m.box(-1.22, -.45, FLOOR, 1.16, -.60, -.40, "ammobin", "Chest for shells")
        m.box(-1.23, -.44, 1.16, 1.18, -.61, -.39, "ammolid", lid=1)
    gun(v, t, (0, 0, 0), load_)
    v.trunnion, v.muzzle = at, at[0] + hg.K51["muzzle"]


def pak36(v, t):
    no_front(t)
    benches(t, lambda lo, hi: lo[0] > -1.31 and lo[2] > 0)
    strip(t, "Water canister")
    at = (.27, 2.03, 0)
    gun(v, t, at, hg.pak36_gun, lambda m: hg.pak36_mount(m, ROOF - at[1]), hg.pak36_low_shield)

    def load_(m):
        m.box(-1.24, -.44, FLOOR, 1.20, .40, .58, "ammobin", "Chest for shells")
        m.box(-1.25, -.43, 1.20, 1.22, .39, .59, "ammolid", lid=1)
        for i in range(4):
            round_lying(m, (-1.16 + .17 * i, 1.22 + .028, .49), (0, 0, 1) if i % 2 else (0, 0, -1), .17, .02)
    gun(v, t, (0, 0, 0), load_)
    v.trunnion, v.muzzle = at, at[0] + hg.PAK36["muzzle"]


FLAMES = {"flameLeftModel": (-1.39, 1.935, -.70, "FlameLeft"), "flameRightModel": (-.99, 1.935, .70, "FlameRight")}


def flame(v, t):
    no_rear(t)
    benches(t)
    strip(t, *LOAD, "Rifles", where={"Rifles": lambda lo, hi: lo[0] < -1.2})
    for k in FLAMES:
        t.sections[k], t.sections[k[:-5] + "GunModel"] = [], []

    def load_(m):
        for k, (x, y, z, _) in FLAMES.items():
            hg.side_flame(t, (x, y, z), k, k[:-5] + "GunModel")
        t.section("bodyModel")
        for s, (x, y, z, _) in zip(LR, FLAMES.values()):
            m.cyl((x, ROOF - .005, z), (x, ROOF + .02, z), .07, .065, 8, "cast", "Sockets of the flame guns")
            a = [(x, y - .06, z - s * .30), (x - .10, 1.45, z - s * .32), (-1.95, 1.05, s * .42), (-2.02, 1.0, s * .30)]
            for p, q in zip(a, a[1:]):
                m.rod(p, q, .045, "rubber", "Hoses of the flame guns")
        # two long tanks along the walls and one across the rear, with the pump before it
        for s in LR:
            m.cyl((-1.85, 1.02, s * .50), (-.50, 1.02, s * .50), .17, .17, 8, "tank", "Tanks for 700 l of flame oil")
            for x in (-1.60, -.75):
                m.box(x - .03, x + .03, FLOOR, 1.20, *hg.pairz(s, .32, .345), "steel")
                m.box(x - .05, x + .05, FLOOR, .87, *hg.pairz(s, .36, .52), "inside")
            m.cyl((-1.70, 1.18, s * .50), (-1.70, 1.215, s * .50), .05, .05, 6, "steel", "Filler caps")
        m.cyl((-2.22, 1.0, -.46), (-2.22, 1.0, .46), .19, .19, 8, "tank", "Tank across the rear")
        m.box(-2.36, -2.06, FLOOR, .84, -.40, .40, "inside")
        m.box(-1.98, -1.70, FLOOR, FLOOR + .22, -.20, .16, "cast", "Pump with its motor")
        m.cyl((-1.94, FLOOR + .30, -.02), (-1.72, FLOOR + .30, -.02), .09, .09, 8, "cast")
        # seat of the gunner who stands between the two guns
        m.box(-.64, -.36, FLOOR, FLOOR + .25, -.17, .17, "box", "Box of spare parts")
    gun(v, t, (0, 0, 0), load_)
    v.turrets = {k: (name, (x, y, z), k[:-5] + "GunModel") for k, (x, y, z, name) in FLAMES.items()}


def flak(v, t):
    no_front(t)
    no_rear(t)
    benches(t)
    strip(t, *LOAD)
    at = (-.55, 2.0, 0)
    gun(v, t, at, hg.float38_gun, lambda m: hg.float38_mount(m, FLOOR - at[1]), hg.float38_shield)

    def load_(m):
        for s in LR:
            rack(m, s, -2.24, -.30, .54)
            for k in range(7):  # magazines stand in two rows
                x = -2.14 + k * .27
                for i in range(2):
                    m.box(x - .035 + i * .06, x + .010 + i * .06, .96, 1.13, *hg.pairz(s, .49 + i * .02, .65 + i * .02), "magazine", "Magazines in their racks")
            m.box(-2.24, -.30, 1.06, 1.075, *hg.pairz(s, .475, .49), "steel")
    gun(v, t, (0, 0, 0), load_)
    v.trunnion, v.muzzle = at, at[0] + hg.FLOAT["muzzle"]


def triple(v, t):
    no_front(t)
    no_rear(t)
    benches(t)
    strip(t, *LOAD)
    at = (-.62, 2.14, 0)
    gun(v, t, at, hg.triple_guns, lambda m: hg.triple_mount(m, FLOOR - at[1]))

    def load_(m):
        for s in LR:
            rack(m, s, -2.24, -1.44, .48)
            for x0 in (-2.22, -1.84):
                for i in range(2):
                    m.box(x0, x0 + .34, .965 + i * .19, 1.145 + i * .19, *hg.pairz(s, .46 + i * .06, .66 + i * .06), "ammobin", "Boxes of belts")
                    m.box(x0 + .10, x0 + .24, 1.03 + i * .19, 1.07 + i * .19, *hg.pairz(s, .448 + i * .06, .46 + i * .06), "steel")
    gun(v, t, (0, 0, 0), load_)
    v.trunnion, v.muzzle = at, at[0] + hg.TRIPLE["outer"]


def pak40(v, t):
    no_front(t)
    no_rear(t)  # its gunner would stand inside the breech
    benches(t, lambda lo, hi: lo[0] > -1.31)
    strip(t, *LOAD)
    at = (-.57, 1.87, 0)
    gun(v, t, at, pak40_barrel, pak40_cradle, pak40_mount, lambda m: pak40_shield(m, -.01, .44))

    def load_(m):
        m.cyl((-.57, FLOOR + .10, 0), (-.57, 1.46, 0), .17, .15, 8, "cast", "Pedestal of the gun")
        m.box(-1.05, -.05, FLOOR, FLOOR + .10, -.10, .10, "cast", "Beams below the gun")
        m.box(-.65, -.49, FLOOR, FLOOR + .10, -.46, .46, "cast")
        for s in LR:
            m.rod((-.57, 1.30, s * .12), (-.57, FLOOR + .09, s * .42), .06, "cast")
            rack(m, s, -1.28, -.95, .50)
        rack(m, 1, -1.28, -.30)
        shells(m, 1, -1.26, 2, .115, .96, .050, 3, 1.02, .52)
        rack(m, -1, -1.28, -.30)
        shells(m, -1, -1.26, 2, .115, .96, .050, 2, 1.02, .52)
    gun(v, t, (0, 0, 0), load_)
    v.trunnion, v.muzzle, v.bore = at, at[0] + 3.13, (0, at[1] + .21)


KINDS = "2", "9", "10", "16", "17", "21", "22"

if __name__ == "__main__":
    for k in KINDS:
        v = build(k)
        print(k, end=" ")
        v.tank.report(ignore=("rod",))
