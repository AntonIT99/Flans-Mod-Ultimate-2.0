"""Writes the Java classes, skins, icons and track points of the Porsche Tiger, its command tank, the Ferdinand and the Elefant into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/tiger_p/build.py [vk command ferdinand elefant] [preview folder]
Names choose some of the vehicles. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import LR, PITCH, TR, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatches", "bodyDoorOpenModel": "initOpenHatches", "turretModel": "initTurret",
           "turretDoorCloseModel": "initClosedTurretHatches", "turretDoorOpenModel": "initOpenTurretHatches", "barrelModel": "initMantlet", "animBarrelModel": "initGun",
           "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
# class, definition, skin, icon and what the class shows
VEHICLES = {
    "vk": ("TigerP", "Tiger P", "tiger_p", "tigerp", "Pz.Kpfw. VI (P), the VK 45.01 (P) of Porsche, as built in summer 1942 with the low turret of the first eight tanks"),
    "command": ("TigerPCommand", "Tiger P Command", "tiger_p_command", "tigerpcommand", "Panzerbefehlswagen VI (P), the only one, as rebuilt in spring 1944 with 200 mm of armour in front"),
    "ferdinand": ("Ferdinand", "Ferdinand", "ferdinand", "ferdinand", "Panzerjäger Tiger (P) Ferdinand as built in spring 1943"),
    "elefant": ("Elefant", "Elefant", "elefant", "elefant", "Panzerjäger Tiger (P) Elefant, the Ferdinand as rebuilt in early 1944"),
}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def link_points(v):
    def number(value):
        return ("%.2f" % value).rstrip("0").rstrip(".")

    U, G = v.tank.U, v.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def preview(kind, name, out):
    v = vehicle(kind)
    sheet(v.tank.scene(v.links()), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 450), zoom=5.8)


def images(kind, name):
    v, T = vehicle(kind), skin(kind, name)
    _, _, texture, item, _ = VEHICLES[kind]
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{texture}{suffix(kind, name)}.png", optimize=True)
    icon([p for p in v.tank.scene(v.links()) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_{item}{suffix(kind, name)}.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in VEHICLES] or list(VEHICLES)
    out = next((Path(a) for a in sys.argv[1:] if a not in VEHICLES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 10)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        v = vehicle(kind)
        name, file, _, _, shows = VEHICLES[kind]
        doc = [f"{shows}, at its real size:", "16 units are one metre and the ground lies at y = -10."]
        if kind in ("ferdinand", "elefant"):
            doc.append("The gun sits in the casemate at the rear: only its ball and the barrel turn.")
        methods = METHODS if v.mg is not None else {k: m for k, m in METHODS.items() if k != "gunModel"}
        write_class(v.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, doc, (W, v.height), v.trunnion, methods, v.mg, v.links(),
                    suppress=("java:S9133", "Coordinates, not approximations of constants"))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/{file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(v) + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
