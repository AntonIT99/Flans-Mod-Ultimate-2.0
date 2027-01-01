"""Writes the Java classes, skins, icons and track points of the Panzer IV Ausf. A to G into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzer_iv_early/build.py [a b c d e f1 f2 g] [preview folder]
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

from model import LR, PITCH, TR, TX, TY, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
MONTHS = {"a": "February 1938", "b": "August 1938", "c": "June 1939", "d": "March 1940", "e": "March 1941", "f1": "September 1941", "f2": "April 1942", "g": "January 1943"}


def first(kind):
    """The first scheme is the default skin."""
    return next(iter(SCHEMES[kind]))


def suffix(kind, name):
    return "" if name == first(kind) else "_" + name


def link_points(p):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    U, G = p.tank.U, p.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(p, name):
    return p.tank.scene(p.links(), variant=SCHEMES[p.kind][name][0])


def preview(kind, name, out):
    p = vehicle(kind)
    sheet(scene(p, name), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 450), zoom=6.3)


def images(kind, name):
    p, T = vehicle(kind), skin(kind, name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_panzer_iv_ausf_{kind}{suffix(kind, name)}.png", optimize=True)
    icon([q for q in scene(p, name) if q.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_panzer4{kind}{suffix(kind, name)}.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in MONTHS] or list(MONTHS)
    out = next((Path(a) for a in sys.argv[1:] if a not in MONTHS), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 12)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        p, K = vehicle(kind), kind.upper()
        doc = [f"Pz.Kpfw. IV Ausf. {K} as built in {MONTHS[kind]}, at its real size: 16 units are one metre and the ground lies at y = -10."]
        if p.states[0]:
            doc.append("The skins of the earlier and later tanks leave the parts of the other state transparent.")
        methods = {section: name for section, name in METHODS.items() if section != "gunModel" or p.mg is not None}  # the Ausf. B and C had no bow gun
        write_class(p.tank, JAVA / f"ModelPanzer4{K}.java", f"ModelPanzer4{K}", PACKAGE, doc, (W, p.height), (TX, TY), methods, p.mg, p.links(),
                    suppress=("java:S9133", "Coordinates, not approximations of constants"))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/Panzer IV Ausf {K}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(p) + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
