"""Paint of the Wespe: the painter of the Panzer II for hull and running gear, gun_paint.py for gun and fighting compartment, and schemes of 1942 to 1945."""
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
    "wespe": {
        "yellow": ("mid", "722", RED, WHITE, DUST, .45, "yellow", False),
        "patches": ("early", "43", None, WHITE, DUST, .42, "patches", False),
        "stripes": ("late", "11", BLACK, WHITE, DUST, .42, "stripes", False),
        "net": ("late", None, RED, WHITE, DUST, .42, "net", False),
        "winter": ("late", "613", RED, WHITE, MUD, .42, "winter", False),
        "grey": ("proto", None, WHITE, None, EARTH, .40, "grey", False),
    },
}
SHIFT = 93.6  # part of the pattern
MARKS = dict(crosses=((-1, -.72, 1.70, .12), (1, -.72, 1.70, .12)), numbers=((-1, -1.55, 1.69, .46), (1, -1.55, 1.69, .46)), face=(-.02, 1.69, .40), rings=.9)


def painter(v, name):
    scheme = SCHEMES[v.kind][name]
    state, text, fill, outline, dust, amount, paints, paste = scheme
    clean = (state, text, fill, outline, dust, amount, {"winter": "yellow"}.get(paints, paints), paste)
    tank_ = SimpleNamespace(kind="f", units=v.units)
    p2.SCHEMES["f"] = {name: scheme, "inside": clean}
    p2.SHIFT["f"] = SHIFT
    return gun_paint.painter(v, p2.painter(tank_, name), p2.painter(tank_, "inside"), (text, fill, outline, 0))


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
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
