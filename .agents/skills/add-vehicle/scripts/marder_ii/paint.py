"""Paint of the Marder II: the painter of the Panzer II for the hull, gun_paint.py for gun and fighting compartment, and schemes of 1942 to 1944."""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import gun_paint
import model
from model import build, tank
from vehicle_kit import pack, paint

sys.path.append(str(Path(__file__).resolve().parents[1] / "panzer_ii"))  # its tables of dimensions
sys.modules["model"] = tank  # the painter of the Panzer II takes its positions from the model of that tank
spec = importlib.util.spec_from_file_location("panzer_ii_paint", Path(__file__).resolve().parents[1] / "panzer_ii/paint.py")
p2 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(p2)
sys.modules["model"] = model
W = 512  # texture width in units
RED, WHITE, BLACK, EARTH, MUD, DUST = p2.RED, p2.WHITE, p2.BLACK, p2.EARTH, p2.MUD, p2.DUST

# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "131": {
        "yellow": (None, None, RED, WHITE, DUST, .45, "yellow", False),
        "stripes": (None, "223", RED, WHITE, DUST, .42, "stripes", False),
        "rings": (None, None, WHITE, None, DUST, .45, "green_stripes", False),
        "grey": (None, "131", WHITE, None, EARTH, .45, "grey", False),
        "winter": (None, "112", RED, WHITE, MUD, .42, "winter", False),
    },
    "132": {
        "grey": ("early", "211", WHITE, None, EARTH, .45, "grey", False),
        "winter": ("early", "232", RED, WHITE, MUD, .40, "grey_winter", False),
        "yellow": ("late", None, RED, WHITE, DUST, .45, "yellow", False),
        "stripes": ("late", "124", BLACK, WHITE, DUST, .42, "stripes", False),
    },
}
RINGS = {("131", "rings"): 19}  # the "Kohlenklau" vehicle of Panzerjäger-Abteilung 561
BASE = {"131": ("f", 51.3), "132": ("d", 63.9)}  # version of the Panzer II whose painter draws the hull, and the part of the pattern
MARKS = {"131": dict(crosses=((-1, -.80, 1.70, .09), (1, .42, 1.58, .10)), numbers=((-1, .30, 1.98, .40), (1, -.02, 2.02, .40)), face=None, rings=2.0),
         "132": dict(crosses=((-1, -.55, 1.56, .115), (1, -.55, 1.56, .115)), numbers=((-1, -1.35, 1.56, .46), (1, -1.35, 1.56, .46)), face=None, rings=.9)}


def painter(v, name):
    kind, shift = BASE[v.kind]
    scheme = SCHEMES[v.kind][name]
    state, text, fill, outline, dust, amount, paints, paste = scheme
    clean = (state, text, fill, outline, dust, amount, {"winter": "yellow", "grey_winter": "grey"}.get(paints, paints), paste)
    tank_ = SimpleNamespace(kind=kind, units=v.units)
    p2.SCHEMES[kind] = {name: scheme, "inside": clean}
    p2.SHIFT[kind] = shift
    return gun_paint.painter(v, p2.painter(tank_, name), p2.painter(tank_, "inside"), (text, fill, outline, RINGS.get((v.kind, name), 0)))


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
