"""Writes the Java class, skins, icons and track points of the Tiger Ausf. E into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/tiger_ausf_e/build.py [preview folder]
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

from model import G, LR, MG, PITCH, TR, TX, TY, TZ, U, links, tank
from paint import H, SCHEMES, W, skin
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
DEFINITION = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/Tiger Ausf E.txt"
# the first scheme is the default skin
SUFFIX = {k: "" if k == "mid_yellow" else "_" + k for k in SCHEMES}
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
DOC = ["Pz.Kpfw. Tiger Ausf. E in two states, as built in December 1943 and in April 1944, at its real size: 16 units are one metre and the ground",
       "lies at y = -10. The parts of both states are here; each skin leaves those of the other state transparent.",
       "Dimensions follow the surveys published on tiger1.info."]


def link_points():
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(name):
    return tank.scene(links(), variant=SCHEMES[name][0])


def main():
    with Pool(len(SCHEMES)) as pool:
        skins = dict(zip(SCHEMES, pool.map(skin, SCHEMES)))
        if len(sys.argv) > 1:
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(sheet, [(scene(name), T, out / f"{name}.png") for name, T in skins.items()])
            return
    write_class(tank, PACK / "java/com/flansmod/client/model/wolffgermany/ModelTigerAusfE.java", "ModelTigerAusfE", "com.flansmod.client.model.wolffgermany",
                DOC, (W, H), (TX, TY), METHODS, MG, links())
    for name, T in skins.items():
        Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_tiger_ausf_e{SUFFIX[name]}.png", optimize=True)
        icon([p for p in scene(name) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_tigere{SUFFIX[name]}.png", optimize=True)
    text = DEFINITION.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    DEFINITION.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
