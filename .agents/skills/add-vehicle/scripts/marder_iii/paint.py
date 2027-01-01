"""Paint of the Marder III: the painter of the Panzer 38(t) for hull and running gear, gun_paint.py for gun and fighting compartment, and schemes of 1942 to 1944."""
import importlib.util
import sys
from pathlib import Path

import numpy as np

import gun_paint
import model
from markings import lines
from model import build, tank
from vehicle_kit import pack, paint

sys.modules["model"] = tank  # the painter of the Panzer 38(t) takes its positions from the model of that tank
spec = importlib.util.spec_from_file_location("panzer_38t_paint", Path(__file__).resolve().parents[1] / "panzer_38t/paint.py")
p38 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(p38)
sys.modules["model"] = model
W = 512  # texture width in units
RED, WHITE, BLACK, EARTH, MUD, CLAY = p38.RED, p38.WHITE, p38.BLACK, p38.EARTH, p38.MUD, p38.CLAY
SAND = (190, 164, 116)

# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage
SCHEMES = {
    "139": {
        "grey": (None, "121", WHITE, None, EARTH, .45, "grey"),
        "desert": (None, None, WHITE, None, SAND, .55, "africa42"),
        "winter": (None, "113", RED, WHITE, MUD, .40, "grey_winter"),
        "stripes": (None, "231", RED, WHITE, CLAY, .42, "stripes"),
    },
    "h": {
        "yellow": (None, "212", RED, WHITE, CLAY, .45, "yellow"),
        "grey": (None, "132", WHITE, None, EARTH, .45, "grey"),
        "winter": (None, "114", RED, WHITE, MUD, .40, "grey_winter"),
        "stripes": (None, "322", BLACK, WHITE, CLAY, .42, "stripes"),
    },
    "m": {
        "yellow": ("early", None, RED, WHITE, CLAY, .45, "yellow"),
        "stripes": ("late", "123", RED, WHITE, CLAY, .42, "stripes"),
        "net": ("late", "211", BLACK, WHITE, CLAY, .45, "net"),
        "command": ("command", "101", RED, WHITE, CLAY, .42, "patches"),
        "winter": ("late", "134", RED, WHITE, MUD, .42, "winter"),
    },
}
SHIFT = {"139": 73.1, "h": 81.7, "m": 90.3}  # another part of the pattern for every version
MARKS = {"139": dict(crosses=((-1, -.95, 1.50, .11), (1, -.95, 1.50, .11)), numbers=((-1, -1.45, 1.47, .36), (1, -1.45, 1.47, .36)), face=None, rings=1.3),
         "h": dict(crosses=((-1, -.55, 1.78, .12), (1, -.55, 1.78, .12)), numbers=((-1, -.05, 1.80, .40), (1, -.05, 1.80, .40)), face=None, rings=1.3),
         "m": dict(crosses=((-1, -2.25, 1.32, .12), (1, -2.50, 1.34, .12)), numbers=((-1, -1.95, 1.84, .46), (1, -1.95, 1.84, .46)), face=(-.28, 1.69, .36), rings=-.1)}


def painter(v, name):
    scheme = SCHEMES[v.kind][name]
    paints = scheme[6]
    clean = (*scheme[:6], {"winter": "yellow", "grey_winter": "grey"}.get(paints, paints))
    b = v.base

    def hull(s):
        return p38.details(b, p38.h.fn("x", {"x": (*s[:7], False)}, SHIFT[v.kind]), s)

    b.marks, b.plates = (), ()
    colour = gun_paint.painter(v, hull(scheme), hull(clean), (*scheme[1:4], 0))

    plain = p38.h.fn("x", {"x": (*scheme[:7], False)}, SHIFT[v.kind])

    def smooth(p, X, N, e):
        """The sprocket of the Ausf. M has no holes."""
        C = colour(p, X, N, e)
        if getattr(p, "smooth", 0) and abs(N[2]) > .8:
            r = np.hypot(X[..., 0] - p.cen[0], X[..., 1] - p.cen[1]) / v.units
            k = np.clip((.235 - r) / .01, 0, 1)[..., None]
            C = lines(C * (1 - k) + k * plain(p, X, N, e), r - .15, .008, .5)
        return C

    return smooth


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.__dict__.update(MARKS[kind])
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
