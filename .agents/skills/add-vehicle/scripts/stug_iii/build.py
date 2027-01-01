"""Writes the Java classes, skins, icons and track points of the Sturmgeschuetz III into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/stug_iii/build.py [kind ...] [preview folder]
Kinds choose some of the variants. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import KINDS, LR, MOUNT, NAMES, PITCH, PLATES, SKIRTED, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatches", "bodyDoorOpenModel": "initOpenHatches", "barrelModel": "initMantlet", "animBarrelModel": "initGun",
           "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "mountModel": "initRoofMount"}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def link_points(p):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    U, G = p.tank.U, p.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in p.path)


def scene(p, name, skirts=True):
    return p.tank.scene(p.links(), variant=SCHEMES[p.kind][name][0], attached=[PLATES] if skirts and p.kind in SKIRTED else [])


def preview(kind, name, out):
    p, T = vehicle(kind), skin(kind, name)
    sheet(scene(p, name), T, out / f"{kind}_{name}.png", size=(900, 450), zoom=6.3)
    if kind in SKIRTED:
        sheet(scene(p, name, False), T, out / f"{kind}_{name}_bare.png", size=(900, 450), zoom=6.3)


def images(kind, name):
    p, T = vehicle(kind), skin(kind, name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{NAMES[kind][2]}{suffix(kind, name)}.png", optimize=True)
    for skirts in (True, False) if kind in SKIRTED else (True,):
        bare = "_bare" if kind in SKIRTED and not skirts else ""
        icon([q for q in scene(p, name, skirts) if q.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_{NAMES[kind][0].lower()}{suffix(kind, name)}{bare}.png", optimize=True)
    if kind == "g" and not suffix(kind, name):
        # two of the plates: the whole row would be a thin line
        icon([q for q in p.tank.sections["rightPlates"] if getattr(q, "plate", 0) in (2, 3)], T, fill=56).save(ASSETS / "textures/item/wolffgermany_stug3skirts.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in NAMES] or list(KINDS)
    out = next((Path(a) for a in sys.argv[1:] if a not in NAMES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 12)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        p, (name, title, _, month, file) = vehicle(kind), NAMES[kind]
        doc = [f"{title} as built in {month}, at its real size: 16 units are one metre and the ground lies at y = -10."]
        if kind in SKIRTED:
            doc.append(f"The skirts are an attachment, see Model{name}Skirts.")
        if p.states[0]:
            doc.append("The skins of the earlier and later vehicles leave the parts of the other state transparent.")
        mounts = {"mountModel": ("RoofMG", MOUNT, "roofMountModel")} if "mountModel" in p.tank.sections else {}
        write_class(p.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, doc, (W, p.height), p.trunnion, {k: m for k, m in METHODS.items() if k in p.tank.sections}, None, p.links(), mounts=mounts,
                    suppress=("java:S9133", "Coordinates, not approximations of constants"))
        if kind in SKIRTED:
            write_attachment(p.tank, PLATES, JAVA / f"Model{name}Skirts.java", f"Model{name}Skirts", PACKAGE,
                             [f"Armour skirts of the {title}, 5 mm plates. They use the skin of the vehicle."], (W, p.height))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/{file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(p) + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
