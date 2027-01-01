"""Writes the Java classes, skins, icons and track points of the Pz.Kpfw. 35(t) into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzer_35t/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import LR, TX, TY, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
KIND = "35"


def suffix(name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[KIND])) else "_" + name


def link_points(p):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    U, G = p.tank.U, p.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in p.path)


def scene(p, name):
    return p.tank.scene(p.links(), variant=SCHEMES[KIND][name][0])


def preview(name, out):
    p = vehicle(KIND)
    sheet(scene(p, name), skin(KIND, name), out / f"{name}.png", size=(900, 450), zoom=8.6, c=(-3, 10, 0))


def images(name):
    p, T = vehicle(KIND), skin(KIND, name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_panzer_35t{suffix(name)}.png", optimize=True)
    icon([q for q in scene(p, name) if q.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_panzer35t{suffix(name)}.png", optimize=True)


def main():
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    names = list(SCHEMES[KIND])
    with Pool(len(names)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(name, out) for name in names], 1)
            return
        pool.map(images, names, 1)
    p = vehicle(KIND)
    doc = ["Pz.Kpfw. 35(t) in the states of 1939 and 1940, at its real size: 16 units are one metre and the ground lies at y = -10.",
           "The skin decides which state is seen: parts of the other one are transparent there."]
    write_class(p.tank, JAVA / "ModelPanzer35t.java", "ModelPanzer35t", PACKAGE, doc, (W, p.height), (TX, TY), METHODS, p.mg, p.links(),
                suppress=("java:S9133", "Coordinates, not approximations of constants"))
    definition = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/Panzer 35t.txt"
    text = definition.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(p) + "\n", text, count=1)
    definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
