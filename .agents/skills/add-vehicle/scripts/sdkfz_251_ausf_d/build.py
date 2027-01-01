"""Writes the Java class, skins, icons and track points of the Sd.Kfz. 251/1 Ausf. D into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/sdkfz_251_ausf_d/build.py [preview folder]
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

from model import FORK, G, LR, PITCH, REST, TR, TZ, U, car, links
from paint import H, SCHEMES, W, skin
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
DEFINITION = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/SdKfz 251 Ausf D.txt"
# the first scheme is the default skin
SUFFIX = {k: "" if k == "grey" else "_" + k for k in SCHEMES}
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedDoors", "bodyDoorOpenModel": "initOpenDoors", "steeringWheelModel": "initSteeringWheel",
           "leftFrontWheelModel": "initLeftFrontWheel", "rightFrontWheelModel": "initRightFrontWheel", "leftTrackWheelModels": "initLeftWheels",
           "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "frontMountModel": "initFrontMount", "rearMountModel": "initRearMount"}
DOC = ["Sd.Kfz. 251/1 Ausf. D, at its real size: 16 units are one metre and the ground lies at y = -10.",
       "The mounts carry the handheld MG 42, which is not part of this model."]


def link_points():
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def main():
    with Pool(len(SCHEMES)) as pool:
        skins = dict(zip(SCHEMES, pool.map(skin, SCHEMES)))
        if len(sys.argv) > 1:
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(sheet, [(car.scene(links()), T, out / f"{name}.png") for name, T in skins.items()])
            return
    write_class(car, PACK / "java/com/flansmod/client/model/wolffgermany/ModelSdKfz251D.java", "ModelSdKfz251D", "com.flansmod.client.model.wolffgermany", DOC, (W, H), None,
                METHODS, links=links(), mounts={"frontMountModel": ("MGFront", FORK, "frontMountModel"), "rearMountModel": ("MGRear", REST, "rearMountModel")})
    for name, T in skins.items():
        Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_sdkfz_251_ausf_d{SUFFIX[name]}.png", optimize=True)
        icon([p for p in car.scene(links()) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_sdkfz251{name}.png", optimize=True)
    text = DEFINITION.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    DEFINITION.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
