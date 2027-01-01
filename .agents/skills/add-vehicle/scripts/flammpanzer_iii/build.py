"""Writes the Java classes, skins, icons and track points of the Flammpanzer III into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/flammpanzer_iii/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")  # the pool already uses the cores

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import G, LR, PITCH, PLATES, TZ, U
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initFlameGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}


def suffix(name):
    return "" if name == next(iter(SCHEMES)) else "_" + name


def scene(v, skirts=True):
    return v.tank.scene(v.links(), attached=[PLATES] if skirts else [])


def preview(name, out):
    v, T = vehicle(), skin(name)
    for skirts, end in ((True, ""), (False, "_bare")):
        sheet(scene(v, skirts), T, out / f"{name}{end}.png", size=(900, 450), zoom=6.3)


def images(name):
    v, T = vehicle(), skin(name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_flammpanzer_iii{suffix(name)}.png", optimize=True)
    for skirts, end in ((True, ""), (False, "_bare")):
        icon([p for p in scene(v, skirts) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_flammpanzer3{suffix(name)}{end}.png", optimize=True)


def link_points(v):
    def number(a):
        return ("%.2f" % a).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in v.path)


def main():
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    with Pool(len(SCHEMES)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(name, out) for name in SCHEMES], 1)
            return
        pool.map(images, SCHEMES, 1)
    v = vehicle()
    write_class(v.tank, JAVA / "ModelFlammpanzer3.java", "ModelFlammpanzer3", PACKAGE,
                ["Pz.Kpfw. III (Fl), the flame tank on the Ausf. M of spring 1943, at its real size: 16 units are one metre and the ground lies at y = -10.",
                 "The skirts are an attachment, see ModelFlammpanzer3Skirts."], (W, v.height), v.trunnion, METHODS, v.mg, v.links(),
                suppress=("java:S9133", "Coordinates, not approximations of constants"))
    write_attachment(v.tank, PLATES, JAVA / "ModelFlammpanzer3Skirts.java", "ModelFlammpanzer3Skirts", PACKAGE,
                     ["Armour skirts of the Flammpanzer III, 5 mm plates on hull and turret. They use the skin of the tank."], (W, v.height))
    definition = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/Flammpanzer III.txt"
    text = definition.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(v) + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
