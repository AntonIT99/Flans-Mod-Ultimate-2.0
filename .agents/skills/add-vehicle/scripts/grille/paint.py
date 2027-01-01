"""Paint of the Grille: the painter of the Marder III for hull, gun and fighting compartment, and schemes of 1943 to 1945."""
import importlib.util
import sys
from pathlib import Path

import model
from model import build, marder
from vehicle_kit import pack, paint

sys.modules["model"] = marder  # the painter of the Marder III builds upon the model of that vehicle
spec = importlib.util.spec_from_file_location("marder_iii_paint", Path(__file__).resolve().parents[1] / "marder_iii/paint.py")
pm = importlib.util.module_from_spec(spec)
spec.loader.exec_module(pm)
sys.modules["model"] = model
W = 512  # texture width in units
RED, WHITE, BLACK, MUD, CLAY = pm.RED, pm.WHITE, pm.BLACK, pm.MUD, pm.CLAY
DARK = (52, 46, 42)

# scheme: state of the vehicle, number or name, its colour, its outline, dust, how much of it, camouflage. The 9th company of an armoured infantry regiment had the heavy guns.
SCHEMES = {
    "h": {
        "yellow": (None, "932", None, BLACK, CLAY, .45, "yellow"),
        "stripes": (None, None, RED, WHITE, CLAY, .42, "stripes"),
        "patches": (None, ("FEUER", "TEUFEL"), DARK, None, CLAY, .45, "patches"),
        "net": (None, "914", BLACK, WHITE, CLAY, .45, "net"),
        "winter": (None, None, RED, WHITE, MUD, .42, "winter"),
    },
    "k": {
        "yellow": (None, None, RED, WHITE, CLAY, .45, "yellow"),
        "stripes": (None, "922", RED, WHITE, CLAY, .42, "stripes"),
        "patches": (None, None, RED, WHITE, CLAY, .42, "patches"),
        "ambush": (None, None, RED, WHITE, CLAY, .40, "bmm_ambush"),
        "winter": (None, "911", RED, WHITE, MUD, .42, "winter"),
    },
}
SHIFT = {"h": 186.52, "k": 64.9}  # another part of the pattern for every version
MARKS = {"h": dict(crosses=((-1, -1.05, 1.62, .13), (1, -1.05, 1.62, .13)), numbers=((-1, -.08, 1.92, .46), (1, -.08, 1.92, .46)), face=None, rings=9.),
         "k": dict(crosses=((-1, -2.30, 1.30, .12), (1, -2.30, 1.30, .12)), numbers=((-1, -1.60, 1.98, .46), (1, -1.60, 1.98, .46)), face=None, rings=9.)}
pm.SCHEMES, pm.SHIFT = SCHEMES, SHIFT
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
    return paint(v.parts, W, v.height, pm.painter(v, name), SCHEMES[kind][name][0])
