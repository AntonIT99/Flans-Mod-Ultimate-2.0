"""Writes the Java classes, skins, icons and track points of the Panzer I Ausf. A, B, C, D and F into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzer_i/build.py [a b c d f] [preview folder]
Letters choose some of the variants. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from parts import LR
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink"}
STATES = {"a": "as built in 1935", "b": "as built in 1937", "c": "as built in summer 1942", "d": "as planned in March 1942. No tank was finished: the larger engine compartment is our reconstruction",
          "f": "as built in summer 1942"}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def link_points(p):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    U, G = p.tank.U, p.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * p.TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in p.TR)


def scene(p):
    return p.tank.scene(p.links())


def preview(kind, name, out):
    p = vehicle(kind)
    sheet(scene(p), skin(kind, name), out / f"{kind}_{name}.png", size=(640, 340), zoom=7.6, c=(0, 11, 0))


def images(kind, name):
    p, T = vehicle(kind), skin(kind, name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_panzer_i_ausf_{kind}{suffix(kind, name)}.png", optimize=True)
    icon([q for q in scene(p) if q.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_panzer1{kind}{suffix(kind, name)}.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in STATES] or list(STATES)
    out = next((Path(a) for a in sys.argv[1:] if a not in STATES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 12)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        p, K = vehicle(kind), kind.upper()
        doc = [f"Pz.Kpfw. I Ausf. {K} {STATES[kind]}, at its real size: 16 units are one metre and the ground lies at y = -10."]
        methods = {section: name for section, name in METHODS.items() if p.tank.sections[section]}
        write_class(p.tank, JAVA / f"ModelPanzer1{K}.java", f"ModelPanzer1{K}", PACKAGE, doc, (W, p.height), p.trunnion, methods, None, p.links(),
                    suppress=("java:S9133", "Coordinates, not approximations of constants"))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/Panzer I Ausf {K}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(p) + "\n", text, count=1)
        assert "TrackLinkLength %g" % p.PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
