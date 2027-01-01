"""Writes the Java classes, skins, icons and track points of the four versions of the Bergepanther into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bergepanther/build.py [d early late g] [preview folder]
Names choose some of the versions. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import LR, PITCH, PLATES, TR, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatches", "bodyDoorOpenModel": "initOpenHatches", "turretModel": "initShield",
           "barrelModel": "initReceiver", "animBarrelModel": "initBarrel", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
NAMES = {"d": ("D", "D", "Ausf. D as built in summer 1943 and rebuilt in 1944, without a winch"),
         "early": ("A Early", "AEarly", "Ausf. A as built in autumn 1943, with the mount of a 2 cm gun and without a winch"),
         "late": ("A Late", "ALate", "Ausf. A as built in summer 1944, with winch and spade"),
         "g": ("G", "G", "Ausf. G as built from October 1944, with winch and spade")}  # file, class, text
SKINS = {"d": "ausf_d", "early": "ausf_a_early", "late": "ausf_a_late", "g": "ausf_g"}


def first(kind):
    """The first scheme is the default skin."""
    return next(iter(SCHEMES[kind]))


def suffix(kind, name):
    return "" if name == first(kind) else "_" + name


def link_points(v):
    def number(value):
        return ("%.2f" % value).rstrip("0").rstrip(".")

    U, G = v.tank.U, v.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(v, name, skirts=True):
    return v.tank.scene(v.links(), variant=SCHEMES[v.kind][name][0], attached=[PLATES] if skirts else [])


def preview(kind, name, out):
    sheet(scene(vehicle(kind), name), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 450), zoom=5.6)


def images(kind, name):
    v, T = vehicle(kind), skin(kind, name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_bergepanther_{SKINS[kind]}{suffix(kind, name)}.png", optimize=True)
    for skirts in (True, False):
        icon([p for p in scene(v, name, skirts) if p.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_bergepanther{NAMES[kind][1].lower()}{suffix(kind, name)}{'' if skirts else '_bare'}.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in NAMES] or list(NAMES)
    out = next((Path(a) for a in sys.argv[1:] if a not in NAMES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 10)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        v, (file, name, text) = vehicle(kind), NAMES[kind]
        doc = [f"Bergepanther {text}.", "At its real size: 16 units are one metre and the ground lies at y = -10.",
               *(["Each skin leaves the parts of the other states transparent."] if len(v.states) > 1 else []),
               f"The skirts are an attachment, see ModelBergepanther{name}Skirts."]
        methods = {section: method for section, method in METHODS.items() if v.tank.sections.get(section)}
        write_class(v.tank, JAVA / f"ModelBergepanther{name}.java", f"ModelBergepanther{name}", PACKAGE, doc, (W, v.height), v.trunnion, methods, v.mg, v.links())
        write_attachment(v.tank, PLATES, JAVA / f"ModelBergepanther{name}Skirts.java", f"ModelBergepanther{name}Skirts", PACKAGE,
                         [f"Armour skirts of the Bergepanther Ausf. {file}, 5 mm plates like those of the Panther. They use the skin of the vehicle."], (W, v.height))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/Bergepanther Ausf {file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(v) + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
