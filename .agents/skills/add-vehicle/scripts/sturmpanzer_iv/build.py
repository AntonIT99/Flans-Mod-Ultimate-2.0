"""Writes the Java classes, skins, icons and track points of both Sturmpanzer IV into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/sturmpanzer_iv/build.py [early|late] [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")  # the pool already uses the cores

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import G, LR, PITCH, PLATES, TR, TZ, U
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatches", "bodyDoorOpenModel": "initOpenHatches", "barrelModel": "initMantlet", "animBarrelModel": "initGun",
           "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun", "mountModel": "initRoofMount"}
# class, definition, skin, icon and what the class shows
VERSIONS = {
    "early": ("Sturmpanzer4", "Sturmpanzer IV Series 1 to 3", "sturmpanzer_iv", "sturmpanzer4",
              "Sturmpanzer IV (Sd.Kfz. 166) of the first three series, as built in April 1943, in December 1943 and in spring 1944"),
    "late": ("Sturmpanzer4Late", "Sturmpanzer IV Series 4", "sturmpanzer_iv_late", "sturmpanzer4late",
             "Sturmpanzer IV (Sd.Kfz. 166) of the fourth series, as built in June 1944 and in 1945"),
}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def link_points():
    def number(value):
        return ("%.2f" % value).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(kind, name, attached=True):
    v = vehicle(kind)
    return v.tank.scene(v.links(), variant=SCHEMES[kind][name][0], attached=[PLATES] if attached else [])


def preview(kind, name, out):
    sheet(scene(kind, name), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 450), zoom=5.6)


def images(kind, name):
    T = skin(kind, name)
    _, _, texture, item, _ = VERSIONS[kind]
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{texture}{suffix(kind, name)}.png", optimize=True)
    for attached in (True, False):
        parts = [p for p in scene(kind, name, attached) if p.mat != "rod"]
        icon(parts, T).save(ASSETS / f"textures/item/wolffgermany_{item}{suffix(kind, name)}{'' if attached else '_bare'}.png", optimize=True)
    if name == "stripes":  # two of the plates: the whole row would be a thin line
        plates = [p for p in vehicle(kind).tank.sections["rightPlates"] if getattr(p, "plate", 0) in (1, 2)]
        icon(plates, T, fill=56).save(ASSETS / "textures/item/wolffgermany_sturmpanzer4skirts.png", optimize=True)


def classes(kinds=VERSIONS):
    """Java classes and the track points of the definitions."""
    for kind in kinds:
        v = vehicle(kind)
        name, file, _, _, shows = VERSIONS[kind]
        doc = [f"{shows}, at its real size:", "16 units are one metre and the ground lies at y = -10. Each skin leaves the parts of the other states transparent.",
               f"The gun sits in the front plate: only its ball and sleeve turn with it. The skirts are an attachment, see Model{name}Skirts.",
               "The mount on the roof carries the handheld MG 34, which is not part of this model."]
        write_class(v.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, doc, (W, v.height), v.trunnion, {k: m for k, m in METHODS.items() if k != "gunModel" or v.mg is not None}, v.mg, v.links(),
                    mounts={"mountModel": ("RoofMG", v.mount, "roofMountModel")}, suppress=("java:S9133", "Coordinates, not approximations of constants"))
        write_attachment(v.tank, PLATES, JAVA / f"Model{name}Skirts.java", f"Model{name}Skirts", PACKAGE,
                         [f"Armour skirts of the vehicle of Model{name}, 5 mm plates on a rail. They use its skin."], (W, v.height))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/{file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points() + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


def main():
    kinds = [a for a in sys.argv[1:] if a in VERSIONS] or list(VERSIONS)
    out = next((Path(a) for a in sys.argv[1:] if a not in VERSIONS), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 6)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    classes(kinds)


if __name__ == "__main__":
    main()
