"""Writes the Java class, skins, icons and track points of the StuIG 33B into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/stuig_33b/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")  # the pool already uses the cores

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import G, LR, PITCH, TZ, U
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
NAME, PACKAGE = "ModelStuIG33B", "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatch", "bodyDoorOpenModel": "initOpenHatch", "barrelModel": "initCradle", "animBarrelModel": "initGun",
           "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}


def suffix(name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES)) else "_" + name


def link_points():
    def number(value):
        return ("%.2f" % value).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in vehicle().path)


def scene():
    v = vehicle()
    return v.tank.scene(v.links())


def preview(name, out):
    sheet(scene(), skin(name), out / f"33b_{name}.png", size=(900, 450), zoom=5.6)


def images(name):
    T = skin(name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_stuig_33b{suffix(name)}.png", optimize=True)
    icon([p for p in scene() if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_stuig33b{suffix(name)}.png", optimize=True)


def classes():
    """Java class and the track points of the definition."""
    v = vehicle()
    doc = ["Sturm-Infanteriegeschuetz 33B of autumn 1942 at its real size: 16 units are one metre and the ground lies at y = -10.",
           "The howitzer stands behind a slot in the fixed front plate: only barrel and cradle turn."]
    write_class(v.tank, PACK / f"java/com/flansmod/client/model/wolffgermany/{NAME}.java", NAME, PACKAGE, doc, (W, v.height), v.trunnion, METHODS, v.mg, v.links(),
                suppress=("java:S9133", "Coordinates, not approximations of constants"))
    definition = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/StuIG 33B.txt"
    text = definition.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    definition.write_bytes(text.encode("utf8"))


def main():
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    with Pool(len(SCHEMES)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(name, out) for name in SCHEMES], 1)
            return
        pool.map(images, SCHEMES, 1)
    classes()


if __name__ == "__main__":
    main()
