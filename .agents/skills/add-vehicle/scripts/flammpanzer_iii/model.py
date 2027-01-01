"""Pz.Kpfw. III (Fl), called Flammpanzer III, in metres: x forward, y above the ground, z to the right.

The Ausf. M of panzer_iii with the flame gun in place of the 5 cm gun and 30 mm plates on the nose, as Wegmann converted 100 of them from February to April 1943.
Run this file to print the box count, size and links.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from flame_guns import flame_tube  # noqa: E402


def script(folder, name="model"):
    spec = importlib.util.spec_from_file_location(folder, Path(__file__).resolve().parents[1] / folder / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


III = script("panzer_iii")
G, U, TY, PLATES, PITCH, TZ, LR = III.G, III.U, III.TY, III.PLATES, III.PITCH, III.TZ, III.LR
NOSE, GLACIS = np.array((.932, -.361, 0)), np.array((.525, .851, 0))  # directions that point away from the two plates of the nose
THICK = .03


def build():
    v = III.build("m")
    t = v.tank
    # ---------------- 30 mm plates on the nose: the spare links move out with them
    note = None
    for p in t.sections["bodyModel"]:
        note = p.note or note
        if note == "Spare links":
            p.P = (p.P + (NOSE if p.P[:, 1].mean() < G + .95 * U else GLACIS) * THICK * U).round(3)
    t.section("bodyModel")
    for outline, half in ((((2.575, .50), (2.603, .489), (2.773, .927), (2.745, .938)), .69), (((2.45, 1.105), (2.74, .957), (2.756, .983), (2.466, 1.131)), .64)):
        t.side(outline, -half, half, "plate", "Armour added to the nose")
    # ---------------- flame gun
    note, keep = None, []
    for p in t.sections["barrelModel"]:
        note = p.note or note
        if note != "Sleeve":
            keep.append(p)
    t.sections["barrelModel"][:] = keep
    t.sections["animBarrelModel"].clear()
    z = v.gun_z
    t.section("barrelModel")
    t.cyl((1.68, TY, z), (1.80, TY, z), .125, .118, 8, "cast", "Sleeve of the flame gun")
    t.cyl((1.80, TY, z), (1.83, TY, z), .118, .078, 8, "cast")
    t.section("animBarrelModel")
    v.muzzle = flame_tube(t, 1.82, TY, z)
    v.parts = t.parts()
    return v


if __name__ == "__main__":
    v = build()
    v.tank.report(ignore=("rod",))
    print("muzzle", v.muzzle, "links per side", round(len(v.links()) / 3 / 2, 1))
