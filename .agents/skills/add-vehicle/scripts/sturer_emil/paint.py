"""Paint of Sturer Emil: the painters of heavy_paint.py with the looks of both vehicles in 1942."""
import importlib.util
from pathlib import Path

import heavy_paint
from model import build
from vehicle_kit import pack, paint

spec = importlib.util.spec_from_file_location("panzer_iv_model", Path(__file__).resolve().parents[1] / "panzer_iv_ausf_h/model.py")
tank = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tank)
h = heavy_paint.tank_painter(tank)
W = 512  # texture width in units
WHITE, EARTH, SAND = h.WHITE, (112, 100, 82), (170, 150, 112)

# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage
SCHEMES = {
    "sturer_emil": {
        "grey": ("front", None, WHITE, None, EARTH, .45, "grey"),  # eastern front, summer and autumn 1942
        "factory": ("factory", None, WHITE, None, EARTH, .15, "grey"),  # March 1942
        "brown": ("front", None, WHITE, None, SAND, .45, "africa42"),  # brown and grey of 1942, not certain
    },
}
WHEELS = {"tyre": ("tyre", .235), "tyre2": ("tyre", .235), "drum": ("drum", .235), "roller": ("roller", .121), "sprocket": ("sprocket", .335), "idler": ("idler", .323)}


def room(x, y, z):
    side = 1.03 - (y - 1.42) * .178
    return -3.60 + max(y - 1.18, 0) * .24 < x < .22 - max(y - 1.42, 0) * .25 and y > 1.17 and z < (side if x > -3.10 else side - (-3.10 - x) * 1.0) and (y < 2.60 or x < -.4)


def painter(v, name):
    shown = name != "factory"
    v.outlined = ((-1, -1.75, 1.72, .16), (1, -1.75, 2.05, .16)) if shown else ()
    v.emblem = ((-1, -1.22, 1.72, .17), (1, -1.22, 2.05, .17)) if shown else ()
    v.ringsets = ((3.15, 22),) if shown else ()
    return heavy_paint.painter(v, h, SCHEMES[v.kind][name], 149.3, 7)


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.__dict__.update(room=room, vents=None, joint=None, crosses=(), numbers=(), face=None, wheels=WHEELS, silhouette=None)
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
