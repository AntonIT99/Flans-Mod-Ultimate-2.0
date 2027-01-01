"""Writes the Java classes, skins, icons and track points of the Sturmgeschuetz IV into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/stug_iv/build.py [preview folder [scheme ...]]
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

from model import G, LATE, LR, MESH, MOUNT, PITCH, PLATES, TR, TX, TY, U, links, tank
from model import h as panzer
from paint import H, SCHEMES, W, skin
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
DEFINITION = PACK / "resources/flans_content/wolffgermany/definitions/vehicles/StuG IV.txt"
SUFFIX = {k: "_" + k if i else "" for i, k in enumerate(SCHEMES)}  # the first scheme is the default skin
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatches", "bodyDoorOpenModel": "initOpenHatches", "barrelModel": "initMantlet", "animBarrelModel": "initGun",
           "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "mountModel": "initRoofMount"}
DOC = ["Sturmgeschuetz IV (Sd.Kfz. 167) in four states of its production from December 1943 to spring 1945, at its real size: 16 units are one metre",
       "and the ground lies at y = -10. The parts of all states are here; each skin leaves those of the others transparent.",
       "The skirts are attachments, see ModelStuG4Skirts and ModelStuG4MeshSkirts.",
       "The mount on the roof carries the handheld MG 34, which is not part of this model."]
ATTACHMENTS = {PLATES: ("ModelStuG4Skirts", ["Armour skirts of the Sturmgeschuetz IV, 5 mm plates on a rail. They use the skin of the vehicle."]),
               MESH: ("ModelStuG4MeshSkirts", ["Skirts of wire mesh in frames for the late Sturmgeschuetz IV. They use the skin of the vehicle."])}


def link_points():
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * panzer.TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(name, skirts=True):
    state = SCHEMES[name][0]
    return tank.scene(links(), variant=state, attached=[MESH if state == LATE else PLATES] if skirts else [])


def preview(name, out):
    T = skin(name)
    for skirts in (True, False):
        sheet(scene(name, skirts), T, out / f"{name}{'' if skirts else '_bare'}.png")


def images(name):
    T = skin(name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_stug_iv{SUFFIX[name]}.png", optimize=True)
    for skirts in (True, False):
        icon([p for p in scene(name, skirts) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_stug4{SUFFIX[name]}{'' if skirts else '_bare'}.png", optimize=True)
    if not SUFFIX[name]:  # two of the plates: the whole row would be a thin line
        icon([p for p in tank.sections["rightPlates"] if getattr(p, "plate", 0) in (2, 3)], T, fill=56).save(ASSETS / "textures/item/wolffgermany_stug4skirts.png", optimize=True)


def main():
    with Pool(len(SCHEMES)) as pool:
        if len(sys.argv) > 1:
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(name, out) for name in sys.argv[2:] or SCHEMES], 1)
            return
        pool.map(images, SCHEMES, 1)
    write_class(tank, JAVA / "ModelStuG4.java", "ModelStuG4", PACKAGE, DOC, (W, H), (TX, TY), METHODS, None, links(), mounts={"mountModel": ("RoofMG", MOUNT, "roofMountModel")},
                suppress=("java:S9133", "Coordinates, not approximations of constants"))
    for attachment, (name, doc) in ATTACHMENTS.items():
        write_attachment(tank, attachment, JAVA / f"{name}.java", name, PACKAGE, doc, (W, H))
    text = DEFINITION.read_bytes().decode("utf8")
    text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
    assert "TrackLinkLength %g" % PITCH in text
    DEFINITION.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
