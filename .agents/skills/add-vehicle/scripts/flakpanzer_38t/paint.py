"""Paint of the Flakpanzer 38(t): the painter of the Marder III for hull, gun and fighting compartment, with schemes of 1944."""
import importlib.util
import sys
from pathlib import Path

import numpy as np

import model
from model import KINDS, build, marder
from vehicle_kit import pack, paint

sys.modules["model"] = marder  # the painter of the Marder III builds upon the model of that vehicle
spec = importlib.util.spec_from_file_location("marder_iii_paint", Path(__file__).resolve().parents[1] / "marder_iii/paint.py")
pm = importlib.util.module_from_spec(spec)
spec.loader.exec_module(pm)
sys.modules["model"] = model
W = 512  # texture width in units
WHITE, CLAY = pm.WHITE, pm.CLAY
KIND = KINDS[0]

# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage. The photographs show no numbers, only the cross on the front corner of the walls.
SCHEMES = {KIND: {
    "yellow": (None, None, WHITE, WHITE, CLAY, .42, "yellow"),
    "patches": (None, None, WHITE, WHITE, CLAY, .42, "patches"),
    "stripes": (None, None, WHITE, WHITE, CLAY, .42, "stripes"),
}}
pm.SCHEMES, pm.SHIFT = SCHEMES, {KIND: 31.7}
MARKS = dict(crosses=((-1, -1.36, 1.905, .125), (1, -1.36, 1.905, .125)), numbers=(), face=None, rings=9.)
BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.__dict__.update(MARKS)
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, pm.painter(v, name), SCHEMES[kind][name][0])


def icon_parts(v, parts, pitch=35, thick=.15):
    """Copies for the icon: the gun points at the sky, like those of the Flakpanzer IV, with a barrel thick enough in metres to be seen in an icon of 64 pixels."""
    c, a = np.array(v.trunnion) * v.units + (0, v.tank.G, 0), np.radians(pitch)
    R = np.array([[np.cos(a), np.sin(a), 0], [-np.sin(a), np.cos(a), 0], [0, 0, 1]])
    for p in parts:
        if p.sec == "barrelModel":
            size = np.ptp(p.P, axis=0)
            if p.P[:, 0].min() > c[0] + .3 * v.units and max(size[1:]) < thick * v.units:
                m = p.P.mean(0)
                p.P = m + (p.P - m) * (1, *(thick * v.units / size[1:]))
            p.P = (p.P - c) @ R + c
    return parts
