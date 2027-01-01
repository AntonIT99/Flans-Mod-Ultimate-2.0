"""Writes the Java classes, skins, icons and track points of the Jagdpanzer 38(t) into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/jagdpanzer_38t/build.py [preview folder]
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

from model import G, LR, MX, MZ, PITCH, PLATES, TR, TX, TY, TZ, U, links, tank
from paint import H, SCHEMES, W, skin
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
DEFINITION = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/Jagdpanzer 38t.txt"
DEFAULT = next(iter(SCHEMES))  # the first scheme is the default skin
METHODS = {"bodyModel": "initHull", "turretModel": "initSight", "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels",
           "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "mountModel": "initRoofMount"}
DOC = ["Jagdpanzer 38(t) Hetzer in three states, as built in May 1944, in September 1944 and from the winter of 1944, at its real size: 16 units are one",
       "metre and the ground lies at y = -10. The parts of all states are here; each skin leaves those of the others transparent.",
       "The skirts are an attachment, see ModelJagdpanzer38tSkirts. The mount on the roof carries the handheld MG 34, which is not part of this model."]
SUPPRESS = ("java:S9133", "Coordinates, not approximations of constants")


def suffix(name):
    return "" if name == DEFAULT else "_" + name


def link_points():
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(name, skirts=True):
    return tank.scene(links(), variant=SCHEMES[name][0], attached=[PLATES] if skirts else [])


def preview(name, skirts, out):
    sheet(scene(name, skirts), skin(name), out / f"{name}{'' if skirts else '_bare'}.png")


def images(name):
    T = skin(name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_jagdpanzer_38t{suffix(name)}.png", optimize=True)
    for skirts in (True, False):
        icon([p for p in scene(name, skirts) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_jagdpanzer38t{suffix(name)}{'' if skirts else '_bare'}.png", optimize=True)
    if name == DEFAULT:
        icon([p for p in tank.sections["rightPlates"] if p.mat == "skirt" and (p.only is None or SCHEMES[name][0] in p.only)], T, fill=56).save(
            ASSETS / "textures/item/wolffgermany_jagdpanzer38tskirts.png", optimize=True)


def main():
    with Pool(len(SCHEMES)) as pool:
        if len(sys.argv) > 1:
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(name, skirts, out) for name in SCHEMES for skirts in (True, False)], 1)
            return
        pool.map(images, SCHEMES, 1)
    write_class(tank, JAVA / "ModelJagdpanzer38t.java", "ModelJagdpanzer38t", PACKAGE, DOC, (W, H), (TX, TY), METHODS, None, links(), ("RoofGun", (MX, 0, MZ)), suppress=SUPPRESS)
    write_attachment(tank, PLATES, JAVA / "ModelJagdpanzer38tSkirts.java", "ModelJagdpanzer38tSkirts", PACKAGE,
                     ["Armour skirts of the Jagdpanzer 38(t), 5 mm plates above the road wheels. They use the skin of the tank."], (W, H))
    text = DEFINITION.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    DEFINITION.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
