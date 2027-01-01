"""Writes the Java class, skins, icons and track points of the Sturmtiger into the Germany pack. Prototype and production vehicles share the class.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/sturmtiger/build.py [schemes] [preview folder]
Names of schemes limit it to those. With a preview folder it writes nothing into the pack and draws the schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import G, LR, MG, PITCH, PROTO, TR, TX, TY, TZ, U, links, tank
from paint import HEIGHT, SCHEMES, W, skin
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
DEFINITIONS = PACK / "resources/flans_content/wolffgermany/definitions/vehicles"
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatches", "bodyDoorOpenModel": "initOpenHatches", "turretModel": "initBallMantlet",
           "barrelModel": "initMantlet", "animBarrelModel": "initMortar", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
DOC = ["Sturmtiger at its real size: 16 units are one metre and the ground lies at y = -10. The prototype of October 1943 on rubber-tyred wheels and the",
       "production vehicles on steel wheels, some with a counterweight around the muzzle, share this class. Each skin leaves the parts of the others transparent."]


def names(scheme):
    """Skin and icon of a scheme. The first scheme of each vehicle is its default skin."""
    prototype = SCHEMES[scheme][0] == PROTO
    first = next(k for k, v in SCHEMES.items() if (v[0] == PROTO) == prototype)
    suffix = "" if scheme == first else "_" + scheme.removeprefix("proto_")
    texture, item = ("sturmtiger_prototype", "sturmtigerprototype") if prototype else ("sturmtiger", "sturmtiger")
    return texture + suffix, item + suffix


def link_points():
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(name):
    return tank.scene(links(), variant=SCHEMES[name][0])


def preview(name, out):
    sheet(scene(name), skin(name), out / f"{name}.png", size=(900, 450), zoom=6)


def images(name):
    T = skin(name)
    texture, item = names(name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{texture}.png", optimize=True)
    icon([p for p in scene(name) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_{item}.png", optimize=True)


def main():
    schemes = [a for a in sys.argv[1:] if a in SCHEMES] or list(SCHEMES)
    out = next((Path(a) for a in sys.argv[1:] if a not in SCHEMES), None)
    with Pool(min(len(schemes), 7)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(name, out) for name in schemes], 1)
            return
        pool.map(images, schemes, 1)
    write_class(tank, PACK / "java/com/flansmod/client/model/wolffgermany/ModelSturmtiger.java", "ModelSturmtiger", "com.flansmod.client.model.wolffgermany",
                DOC, (W, HEIGHT), (TX, TY), METHODS, MG, links())
    for file in ("Sturmtiger", "Sturmtiger Prototype"):
        definition = DEFINITIONS / f"{file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
