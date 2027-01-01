"""Paint of the Panzerjäger I: the painter of the Panzer I for hull and running gear, gun_paint.py for gun and fighting compartment, and schemes of 1940 to 1942."""
import importlib.util
import sys
from copy import copy
from pathlib import Path

import gun_paint
import model
from model import build, tank
from vehicle_kit import pack, paint

sys.modules["model"] = tank  # the painter of the Panzer I asks for the model of that tank
spec = importlib.util.spec_from_file_location("panzer_i_paint", Path(__file__).resolve().parents[1] / "panzer_i/paint.py")
p1 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(p1)
sys.modules["model"] = model
W = 512  # texture width in units
WHITE, EARTH, SAND, MUD = p1.WHITE, p1.EARTH, p1.SAND, p1.MUD

# scheme: state of the vehicle, number or name on the shield, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "panzerjaeger1": {
        "brown": ("early", None, WHITE, None, EARTH, .42, "grey_brown", False),  # France, 1940
        "grey": ("early", ("Linz",), WHITE, None, EARTH, .44, "grey", False),  # Abteilung 521, 1941
        "late": ("late", None, WHITE, None, EARTH, .42, "grey", False),
        "africa": ("afrika", "16", WHITE, None, SAND, .50, "africa41", False),  # Abteilung 605
        "winter": ("winter", None, WHITE, None, MUD, .40, "grey_winter", False),
    },
}
NUMBER, NAME = ((-1, .06, 1.70, .42), (1, .06, 1.70, .42)), ((-1, .0, 1.45, .36), (1, .0, 1.45, .36))


def painter(v, name):
    state, text, fill, outline, dust, amount, paints, paste = SCHEMES[v.kind][name]
    row = ["", WHITE, None, "cross", dust, amount, paints]
    p1.SCHEMES["b"] = {name: row, "inside": row[:-1] + [paints.replace("_winter", "")]}
    base, clean = p1.painter(v.base, name), p1.painter(v.base, "inside")

    def outside(colour):
        """Crosses and rivets only on the outside of a plate."""
        def one(p, X, N, e):
            if hasattr(p, "inward") and N @ p.inward > .7:
                p = copy(p)
                p.note = None
            return colour(p, X, N, e)
        return one

    w = copy(v)
    w.numbers = NAME if isinstance(text, tuple) else NUMBER
    return gun_paint.painter(w, outside(base), outside(clean), (text, fill, outline, 0))


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
