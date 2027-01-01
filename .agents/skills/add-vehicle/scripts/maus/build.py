"""Writes the Java class, skins, icons and track points of the Maus into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/maus/build.py [preview folder [scheme]]
With a preview folder it writes nothing into the pack and draws the schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import LR, PITCH, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
NAME, PACKAGE = "ModelPanzerMaus", "com.flansmod.client.model.wolffgermany"
DEFINITION = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/Panzer Maus.txt"
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initTurretMachineGun"}
DOC = ["Panzerkampfwagen Maus: the second prototype, which got its turret with the 12.8 cm KwK 44 and the 7.5 cm KwK 44 in June 1944.",
       "At its real size: 16 units are one metre and the ground lies at y = -10."]


def suffix(name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES)) else "_" + name


def link_points(p):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    U, G = p.tank.U, p.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in p.TR)


def preview(name, out):
    p = vehicle()
    sheet(p.tank.scene(p.links()), skin(name), out / f"{name}.png", size=(900, 480), zoom=4.9, c=(22, 16, 0))


def images(name):
    p, T = vehicle(), skin(name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_panzer_maus{suffix(name)}.png", optimize=True)
    icon([q for q in p.tank.scene(p.links()) if q.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_panzermaus{suffix(name)}.png", optimize=True)


def main():
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        names = sys.argv[2:] or list(SCHEMES)
        with Pool(len(names)) as pool:
            pool.starmap(preview, [(name, out) for name in names], 1)
        return
    with Pool(len(SCHEMES)) as pool:
        pool.map(images, SCHEMES, 1)
    p = vehicle()
    write_class(p.tank, PACK / f"java/com/flansmod/client/model/wolffgermany/{NAME}.java", NAME, PACKAGE, DOC, (W, p.height), p.trunnion, METHODS, p.mg, p.links())
    text = DEFINITION.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(p) + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    DEFINITION.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
