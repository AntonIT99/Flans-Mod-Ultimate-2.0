"""Writes the Java class, skins and icons of the Type VII C into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/type_vii_c/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws the schemes there instead.
"""
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import DECK_GUN, FLAK, boat
from paint import H, SCHEME, W, skin
from vehicle_kit import icon, render, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
SUFFIX = {"sawfish": "", "devil": "_devil", "grey": "_grey", "mediterranean": "_mediterranean", "training": "_training"}
METHODS = {"bodyModel": "initHull", "deckGunMount": "initDeckGunMount", "deckGun": "initDeckGun", "flakMount": "initFlakMount", "flakGun": "initFlakGun"}
DOC = ["Submarine Type VII C as built in 1941, at its real size: 16 units are one metre and the waterline lies at y = 0."]


def preview(name, out):
    T = skin(name)
    o = Image.new("RGB", (1700, 1500))
    o.paste(render(boat.parts(), T, 0, -6, 1700, 300, 1.52, (5, 10, 0)), (0, 0))
    o.paste(render(boat.parts(), T, -32, -24, 850, 600, 5.0, (48, 42, 0), ss=2), (0, 300))
    o.paste(render(boat.parts(), T, 148, -24, 850, 600, 5.0, (48, 42, 0), ss=2), (850, 300))
    o.paste(render(boat.parts(), T, 0, 0, 1000, 600, 6.0, (40, 50, 0), ss=2), (0, 900))
    o.paste(render(boat.parts(), T, 0, -89.9, 700, 600, 3.4, (48, 0, 0), ss=2), (1000, 900))
    o.save(out / f"{name}.png")


def main():
    with Pool(len(SCHEME)) as pool:
        if len(sys.argv) > 1:
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(name, out) for name in SCHEME])
            return
        skins = dict(zip(SCHEME, pool.map(skin, SCHEME)))
    write_class(boat, PACK / "java/com/flansmod/client/model/wolffgermany/ModelTypeVIIC.java", "ModelTypeVIIC", "com.flansmod.client.model.wolffgermany", DOC, (W, H), None, METHODS,
                turrets={"deckGunMount": ("PassengerGun1", DECK_GUN, "deckGun"), "flakMount": ("PassengerGun2", FLAK, "flakGun")})
    for name, T in skins.items():
        Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_type_vii_c{SUFFIX[name]}.png", optimize=True)
        icon([p for p in boat.parts() if p.mat not in ("wire", "insulator", "rail")], T).save(ASSETS / f"textures/item/wolffgermany_type_vii_c{SUFFIX[name]}.png", optimize=True)


if __name__ == "__main__":
    main()
