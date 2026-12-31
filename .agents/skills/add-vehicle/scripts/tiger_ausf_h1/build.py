"""Writes the Java class, skins, icons and track points of the Tiger Ausf. H1 into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/tiger_ausf_h1/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import G, LR, MG, PITCH, TR, TX, TY, TZ, U, links, tank
from paint import H, SCHEME, W, skin
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
DEFINITION = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/Tiger Ausf H1.txt"
SUFFIX = {"tropen": "", "grey": "_grey", "winter": "_winter", "yellow": "_yellow", "kursk": "_ambush", "green": "_green"}
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
DOC = ["Pz.Kpfw. VI Tiger Ausf. H1 as built in February 1943, at its real size: 16 units are one metre and the ground lies at y = -10.",
       "Dimensions follow the surveys published on tiger1.info."]


def link_points():
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def main():
    with Pool(len(SCHEME)) as pool:
        skins = dict(zip(SCHEME, pool.map(skin, SCHEME)))
    if len(sys.argv) > 1:
        out = Path(sys.argv[1])
        out.mkdir(parents=True, exist_ok=True)
        with Pool(len(SCHEME)) as pool:
            pool.starmap(sheet, [(tank.scene(links()), T, out / f"{name}.png") for name, T in skins.items()])
        return
    write_class(tank, PACK / "java/com/flansmod/client/model/wolffgermany/ModelTigerAusfH1.java", "ModelTigerAusfH1", "com.flansmod.client.model.wolffgermany",
                DOC, (W, H), (TX, TY), METHODS, MG, links())
    for name, T in skins.items():
        Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_tiger_ausf_h1{SUFFIX[name]}.png", optimize=True)
        icon([p for p in tank.scene(links()) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_tigerh1{SUFFIX[name]}.png", optimize=True)
    text = DEFINITION.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    DEFINITION.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
