"""Writes the Java classes, skins and icons of the Opel Blitz, the Kuebelwagen and the Sd.Kfz. 7 into the Germany pack, and the track points of the last one.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/transport_vehicles/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import importlib
import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from truck_parts import LR, Truck  # noqa: F401, puts the folder of the kit on the path
from vehicle_kit import VIEWS, icon, pack, paint, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
DEFINITIONS = PACK / "resources/flans_content/wolffgermany/definitions/vehicles"
SCALE = "at its real size: 16 units are one metre and the ground lies at y = -10."
# module, class, skins and icons, documentation
VEHICLES = [
    ("opel_blitz", "ModelOpelBlitz", "opel_blitz", ["Opel Blitz 3,6-36 S (Kfz. 305) with the wooden flatbed, " + SCALE, "The skins show the bed open or under its tarpaulin."]),
    ("kuebelwagen", "ModelKuebelwagen", "kuebelwagen", ["Volkswagen Typ 82, the Kuebelwagen, " + SCALE,
                                                     "The skins show top and windscreen up or folded."]),
    ("sdkfz_7", "ModelSdKfz7", "sdkfz_7", ["Mittlerer Zugkraftwagen 8 t (Sd.Kfz. 7), type KM m 11, " + SCALE, "The skins show top and windscreen up or folded."])]
METHODS = {"bodyModel": "initBody", "steeringWheelModel": "initSteeringWheel", "leftFrontWheelModel": "initLeftFrontWheel", "rightFrontWheelModel": "initRightFrontWheel",
           "leftBackWheelModel": "initLeftBackWheel", "rightBackWheelModel": "initRightBackWheel", "leftTrackWheelModels": "initLeftWheels",
           "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink"}


def prepare(module):
    m = importlib.import_module(module)
    parts = m.car.parts()
    return m, parts, -(-pack(parts, m.W) // 16) * 16


def skin(module, name):
    m, parts, H = prepare(module)
    T = paint(parts, m.W, H, m.painter(name), name)
    scene = m.car.scene(m.links() if hasattr(m, "links") else (), variant=name)
    return T, icon(scene, T), scene


def link_points(m):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    U, G = m.car.U, m.car.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * m.TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in m.TR)


def main():
    jobs = [(module, name) for module, *_ in VEHICLES for name in importlib.import_module(module).SCHEMES]
    with Pool(len(jobs)) as pool:
        done = dict(zip(jobs, pool.starmap(skin, jobs)))
        if len(sys.argv) > 1:
            out = Path(sys.argv[1])
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(sheet, [(scene, T, out / f"{module}_{name}.png", 9, VIEWS, 3, (1300, 640), (0, 8, 0)) for (module, name), (T, _, scene) in done.items()])
            return
    for module, name, file, doc in VEHICLES:
        m, parts, H = prepare(module)
        methods = {k: v for k, v in METHODS.items() if m.car.sections.get(k)}
        write_class(m.car, PACK / f"java/com/flansmod/client/model/wolffgermany/{name}.java", name, "com.flansmod.client.model.wolffgermany", doc, (m.W, H), None, methods,
                    links=m.links() if hasattr(m, "links") else ())
        for i, scheme in enumerate(m.SCHEMES):
            T, picture, _ = done[module, scheme]
            suffix = "_" + scheme if i else ""  # the first scheme is the default skin
            Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{file}{suffix}.png", optimize=True)
            picture.save(ASSETS / f"textures/item/wolffgermany_{file}{suffix}.png", optimize=True)
        if hasattr(m, "links"):
            definition = DEFINITIONS / "SdKfz 7.txt"
            text = definition.read_bytes().decode("utf8")
            text, n = re.subn(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(m) + "\n", text, count=1)
            assert n and "TrackLinkLength %g" % m.PITCH in text
            definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
