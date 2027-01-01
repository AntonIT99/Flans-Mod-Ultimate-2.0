"""Writes the Java classes, skins, icons and track points of the Panzer II into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzer_ii/build.py [a b c ...] [preview folder]
Letters choose some of the variants. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from copy import copy
from multiprocessing import Pool
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from PIL import Image

from model import G, LR
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink"}
STATE = {"a": "as built in early 1938", "b": "as used in France in May 1940", "c": "as refitted in the summer of 1941",
         "d": "as built in early 1939", "e": "as planned in 1939, when only the chassis was built",
         "f": "as built in the summer of 1941", "g": "of the trials in August 1941", "h": "as planned with the finished chassis of 1942", "j": "as built in 1942",
         "l": "as used by the 4th Panzer Division in 1943", "m": "as planned in early 1942, when none was finished"}


def first(kind):
    """The first scheme is the default skin."""
    return next(iter(SCHEMES[kind]))


def suffix(kind, name):
    return "" if name == first(kind) else "_" + name


def link_points(p):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * p.units)},{number(y * p.units + G)},{number(s * p.tz * p.units)}]" for side, s in zip(("Left", "Right"), LR) for x, y in p.TR)


def scene(p, name):
    return p.tank.scene(p.links(), variant=SCHEMES[p.kind][name][0])


def preview(kind, name, out):
    p = vehicle(kind)
    sheet(scene(p, name), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 520), zoom=9.2, c=(0, 8, 0))


def drawn(parts):
    """The parts for the icon: without rods and headlights, the thin gun twice as thick, so that it does not break up into single pixels."""
    for q in parts:
        if q.mat in ("rod", "lamp"):
            continue
        if q.mat in ("barrel2", "muzzle2"):
            q = copy(q)
            q.P = q.P.copy()
            q.P[:, 1:] += q.P[:, 1:] - q.P[:, 1:].mean(0)
        yield q


def images(kind, name):
    p, T = vehicle(kind), skin(kind, name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_panzer_ii_ausf_{kind}{suffix(kind, name)}.png", optimize=True)
    icon(list(drawn(scene(p, name))), T).save(ASSETS / f"textures/item/wolffgermany_panzer2{kind}{suffix(kind, name)}.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in SCHEMES] or list(SCHEMES)
    out = next((Path(a) for a in sys.argv[1:] if a not in SCHEMES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 12)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        p, K = vehicle(kind), kind.upper()
        doc = [f"Pz.Kpfw. II Ausf. {K} {STATE[kind]}, at its real size: 16 units are one metre and the ground lies at y = -10."]
        write_class(p.tank, JAVA / f"ModelPanzer2{K}.java", f"ModelPanzer2{K}", PACKAGE, doc, (W, p.height), p.trunnion, METHODS, None, p.links(),
                    suppress=("java:S9133", "Coordinates, not approximations of constants"))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/Panzer II Ausf {K}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(p) + "\n", text, count=1)
        assert "TrackLinkLength %g" % p.pitch in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
