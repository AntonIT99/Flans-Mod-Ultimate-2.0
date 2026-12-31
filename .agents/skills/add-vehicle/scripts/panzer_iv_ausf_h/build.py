"""Writes the Java class, skins, icons and track points of the Panzer IV Ausf. H into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzer_iv_ausf_h/build.py [preview folder]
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

from model import G, LR, MG, PITCH, PLATES, TR, TX, TY, TZ, U, links, tank
from paint import H, SCHEMES, W, skin
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
DEFINITION = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/Panzer IV Ausf H.txt"
# the first scheme is the default skin
SUFFIX = {k: "" if k == "yellow" else "_" + k for k in SCHEMES}
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
DOC = ["Pz.Kpfw. IV Ausf. H as built in November 1943, at its real size: 16 units are one metre and the ground lies at y = -10.",
       "The skirts of the hull are an attachment, see ModelPanzer4HSkirts."]
SKIRTS_DOC = ["Armour skirts of the hull of the Pz.Kpfw. IV Ausf. H, 5 mm plates on a rail. They use the skin of the tank."]


def link_points():
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(name, skirts=True):
    return tank.scene(links(), attached=[PLATES] if skirts else [])


def main():
    with Pool(len(SCHEMES)) as pool:
        skins = dict(zip(SCHEMES, pool.map(skin, SCHEMES)))
        if len(sys.argv) > 1:
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(sheet, [(scene(name, skirts), T, out / f"{name}{'' if skirts else '_bare'}.png") for name, T in skins.items() for skirts in (True, False)])
            return
    write_class(tank, PACK / "java/com/flansmod/client/model/wolffgermany/ModelPanzer4H.java", "ModelPanzer4H", "com.flansmod.client.model.wolffgermany",
                DOC, (W, H), (TX, TY), METHODS, MG, links())
    write_attachment(tank, PLATES, PACK / "java/com/flansmod/client/model/wolffgermany/ModelPanzer4HSkirts.java", "ModelPanzer4HSkirts",
                     "com.flansmod.client.model.wolffgermany", SKIRTS_DOC, (W, H))
    # two of the plates: the whole row would be a thin line
    icon([p for p in tank.sections["rightPlates"] if getattr(p, "plate", 0) in (1, 2)], skins["yellow"], fill=56).save(ASSETS / "textures/item/wolffgermany_panzer4skirts.png", optimize=True)
    for name, T in skins.items():
        Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_panzer_iv_ausf_h{SUFFIX[name]}.png", optimize=True)
        for skirts in (True, False):
            icon([p for p in scene(name, skirts) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_panzer4h{SUFFIX[name]}{'' if skirts else '_bare'}.png", optimize=True)
    text = DEFINITION.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    DEFINITION.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
