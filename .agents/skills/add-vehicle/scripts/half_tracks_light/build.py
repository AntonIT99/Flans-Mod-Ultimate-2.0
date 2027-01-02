"""Writes the Java classes, skins, icons and track points of the light half-tracks Sd.Kfz. 10, 10/5 and 250 into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/half_tracks_light/build.py [vehicles] [preview folder]
With a preview folder it writes nothing into the pack and draws the schemes there instead. One picture from any side:
build.py <vehicle> <scheme> <png> yaw pitch zoom x y z, the last three in metres.
"""
import os

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")  # the pool already uses the cores

import re  # noqa: E402
import sys  # noqa: E402
from copy import copy  # noqa: E402
from multiprocessing import Pool  # noqa: E402
from pathlib import Path  # noqa: E402

import numpy as np  # noqa: E402
from PIL import Image  # noqa: E402

from demag import LR, PITCH, TZ  # noqa: E402
import paint_armour  # noqa: E402
import paint_open  # noqa: E402
import sdkfz_10  # noqa: E402
import sdkfz_250  # noqa: E402
from vehicle_kit import icon, pack, paint, render, sheet, write_class  # noqa: E402

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
DEFINITIONS = PACK / "resources/flans_content/wolffgermany/definitions/vehicles"
SCALE = "at its real size: 16 units are one metre and the ground lies at y = -10."
W = 512
# kind -> class, definition, module of the shape, module of the paint, documentation
VEHICLES = {
    "sdkfz_10": ("SdKfz10", "SdKfz 10", sdkfz_10, paint_open, ["Leichter Zugkraftwagen 1 t (Sd.Kfz. 10), type Demag D7, " + SCALE, "The skins show top and windscreen up or folded."]),
    "sdkfz_10_5": ("SdKfz10Flak38", "SdKfz 10-5", sdkfz_10, paint_open, ["Sd.Kfz. 10/5 with the 2 cm Flak 38 on its platform, " + SCALE, "The skins show the sides of the platform up or folded, and the gun with or without shield."]),
}
for _n, _shape, _what in ((1, "SdKfz2501B", "Sd.Kfz. 250/1 Ausf. B with its two machine guns"), (7, "SdKfz2507B", "Sd.Kfz. 250/7 Ausf. B with the 8 cm Granatwerfer 34"),
                          (8, "SdKfz2508B", "Sd.Kfz. 250/8 Ausf. B with the 7.5 cm K 51 L/24"), (9, "SdKfz2509B", "Sd.Kfz. 250/9 Ausf. B with the 2 cm KwK 38 in its open turret"),
                          (10, "SdKfz25010B", "Sd.Kfz. 250/10 Ausf. B with the 3.7 cm Pak 36")):
    VEHICLES[f"sdkfz_250_{_n}"] = (_shape, f"SdKfz 250-{_n} Ausf B", sdkfz_250, paint_armour, [_what + ", " + SCALE])
METHODS = {"bodyModel": "initBody", "bodyDoorCloseModel": "initClosedDoor", "bodyDoorOpenModel": "initOpenDoor", "steeringWheelModel": "initSteeringWheel", "turretModel": "initTurret",
           "barrelModel": "initBarrel", "animBarrelModel": "initRecoilingBarrel", "leftFrontWheelModel": "initLeftFrontWheel", "rightFrontWheelModel": "initRightFrontWheel",
           "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels", "fancyTrackModel": "initTrackLink", "frontMountModel": "initFrontMount",
           "rearMountModel": "initRearMount"}
BUILT = {}


def vehicle(kind):
    if kind not in BUILT:
        v = VEHICLES[kind][2].build(kind)
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def schemes(kind):
    return VEHICLES[kind][3].SCHEMES[kind]


def raised(v, scene, angle=65.):
    """The mortar at a usual elevation; its barrel lies level in the model."""
    if v.kind != "sdkfz_250_7":
        return scene
    a, o, out = np.radians(angle), v.tank.units([v.trunnion])[0], []
    turn = np.array(((np.cos(a), np.sin(a), 0), (-np.sin(a), np.cos(a), 0), (0, 0, 1)))
    for p in scene:
        if p.sec == "barrelModel":
            p = copy(p)
            p.P = (p.P - o) @ turn + o
        out.append(p)
    return out


def skin(kind, name):
    v = vehicle(kind)
    return v, paint(v.parts, W, v.height, VEHICLES[kind][3].painter(v, name), name), raised(v, v.tank.scene(v.links(), variant=name))


def preview(kind, name, out):
    _, T, scene = skin(kind, name)
    sheet(scene, T, out / f"{kind}_{name}.png", zoom=12, size=(1000, 640), c=(0, 8, 0))


def images(kind, name):
    _, T, scene = skin(kind, name)
    suffix = "" if name == next(iter(schemes(kind))) else "_" + name  # the first scheme is the default skin
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{kind}{suffix}.png", optimize=True)
    icon(scene, T).save(ASSETS / f"textures/item/wolffgermany_{kind}{suffix}.png", optimize=True)


def write(kind):
    name, definition, _, _, doc = VEHICLES[kind]
    v = vehicle(kind)
    write_class(v.tank, PACK / f"java/com/flansmod/client/model/wolffgermany/Model{name}.java", f"Model{name}", "com.flansmod.client.model.wolffgermany", doc, (W, v.height), v.trunnion,
                {k: m for k, m in METHODS.items() if v.tank.sections.get(k)}, links=v.links(), mounts=getattr(v, "mounts", None))
    number = lambda a: ("%.2f" % a).rstrip("0").rstrip(".")
    U, G = v.tank.U, v.tank.G
    points = "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in v.TR)
    file = DEFINITIONS / f"{definition}.txt"
    text, n = re.subn(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: points + "\n", file.read_bytes().decode("utf8"), count=1)
    assert n and "TrackLinkLength %g" % PITCH in text
    file.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    if len(sys.argv) > 8:
        kind, name, out = sys.argv[1:4]
        yaw, pitch, zoom, *c = map(float, sys.argv[4:10])
        v, T, scene = skin(kind, name)
        print("texture", W, v.height, "boxes", len(scene))
        render(scene, T, yaw, pitch, 1300, 900, zoom, v.tank.units([c])[0], ss=1).save(out)
        sys.exit()
    kinds = [a for a in sys.argv[1:] if a in VEHICLES] or list(VEHICLES)
    folder = next((Path(a) for a in sys.argv[1:] if a not in VEHICLES), None)
    jobs = [(kind, name) for kind in kinds for name in schemes(kind)]
    with Pool(min(len(jobs), 8)) as pool:
        if folder:
            folder.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*j, folder) for j in jobs], 1)
        else:
            pool.starmap(images, jobs, 1)
            for kind in kinds:
                write(kind)
