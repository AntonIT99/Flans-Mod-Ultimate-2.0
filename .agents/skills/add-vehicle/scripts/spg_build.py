"""Writes classes, skins, icons and track points of the self-propelled guns with an open fighting compartment: the builds of marder_ii and marder_iii share it.

A build script names its vehicles in a table: class, skin, item, definition, comment of the class, seat gun of the loose machine gun. The worker functions
import paint.py of the folder themselves, because each process of the pool starts anew.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from copy import copy
from functools import partial
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "turretModel": "initMount", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initCradle", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun", "mountModel": "initMachineGunMount",
           "bodyDoorCloseModel": "initRaisedWalls", "bodyDoorOpenModel": "initLoweredWalls",
           "firingPositionModel": "initFiringPosition", "travellingPositionModel": "initTravellingPosition", "travellingWheelModel": "initTrailerWheels"}


def suffix(schemes, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(schemes)) else "_" + name


def link_points(v, track):
    path, offset, _ = track(v)

    def number(a):
        return ("%.2f" % a).rstrip("0").rstrip(".")

    return "\n".join(f"{side}LinkPoint [{number(x * v.units)},{number(y * v.units + v.tank.G)},{number(s * offset * v.units)}]"
                     for side, s in (("Left", -1), ("Right", 1)) for x, y in path)


def scene(v, state):
    return v.tank.scene(v.links(), variant=state)


def preview(out, kind, name):
    import paint
    from vehicle_kit import sheet
    v = paint.vehicle(kind)
    sheet(scene(v, paint.SCHEMES[kind][name][0]), paint.skin(kind, name), out / f"{kind}_{name}.png", size=(900, 520), zoom=8.6, c=(0, 10, 0))


def images(vehicles, kind, name):
    import paint
    from vehicle_kit import icon
    v, T, (_, skin, item, *_), end = paint.vehicle(kind), paint.skin(kind, name), vehicles[kind], suffix(paint.SCHEMES[kind], name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{skin}{end}.png", optimize=True)
    drawn = [copy(p) for p in scene(v, paint.SCHEMES[kind][name][0]) if p.mat not in ("rod", "lamp")]
    drawn = getattr(paint, "icon_parts", lambda _, parts: parts)(v, drawn)
    icon(drawn, T).save(ASSETS / f"textures/item/wolffgermany_{item}{end}.png", optimize=True)


def main(vehicles, track):
    """vehicles: kind -> (class, skin, item, definition, comment, seat gun of the loose machine gun); track(v): path, offset in metres and pitch in units."""
    import paint
    from vehicle_kit import write_class
    kinds = [a for a in sys.argv[1:] if a in vehicles] or list(vehicles)
    out = next((Path(a) for a in sys.argv[1:] if a not in vehicles), None)
    jobs = [(kind, name) for kind in kinds for name in paint.SCHEMES[kind]]
    with Pool(min(len(jobs), 6)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(partial(preview, out), jobs, 1)
            return
        pool.starmap(partial(images, vehicles), jobs, 1)
    for kind in kinds:
        name, _, _, file, comment, seat_gun = vehicles[kind]
        v = paint.vehicle(kind)
        methods = {k: m for k, m in METHODS.items() if v.tank.sections.get(k)}
        doc = [f"{comment}, at its real size: 16 units are one metre and the ground lies at y = -10."]
        if seat_gun:
            doc.append("The mount carries the handheld MG 34, which is not part of this model.")
        write_class(v.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, doc, (paint.W, v.height), v.trunnion, methods, getattr(v, "bow", None), v.links(),
                    mount=(seat_gun, v.mg) if seat_gun else None, mounts=getattr(v, "mounts", None), turrets=getattr(v, "turrets", None),
                    suppress=("java:S9133", "Coordinates, not approximations of constants"))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/{file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(v, track) + "\n", text, count=1)
        assert "TrackLinkLength %g\n" % track(v)[2] in text
        definition.write_bytes(text.encode("utf8"))
