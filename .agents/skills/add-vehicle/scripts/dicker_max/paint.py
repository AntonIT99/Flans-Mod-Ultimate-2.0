"""Paint of Dicker Max: the painters of heavy_paint.py with the looks of both vehicles from 1941 to the winter of Stalingrad."""
import model
import heavy_paint
from model import build
from vehicle_kit import pack, paint

h = heavy_paint.tank_painter(model.early)
W = 512  # texture width in units
WHITE, EARTH, MUD = h.WHITE, (112, 100, 82), (104, 94, 80)

# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage
SCHEMES = {
    "dicker_max": {
        "grey": ("front", None, WHITE, None, EARTH, .45, "grey"),  # both vehicles from June 1941
        "factory": ("factory", None, WHITE, None, EARTH, .15, "grey"),  # January 1941
        "rebuilt": ("rebuilt", None, WHITE, None, EARTH, .30, "grey"),  # the second vehicle in May 1942
        "winter": ("rebuilt", None, WHITE, None, MUD, .45, "grey_streaks"),  # the same at Stalingrad
    },
}
CROSS = ((-1, -1.55, 1.50, .11), (1, -1.55, 1.50, .11))
EMBLEM = ((-1, -.55, 1.62, .15), (1, -.55, 1.62, .15))
RINGS = {"rebuilt": (((2.35, 7),), 2.95), "winter": (((2.30, 8), (3.05, 12)), 2.89)}  # rings round the barrel for kills, and the small tank beside them


def room(x, y, z):
    low = .90 if x < -.95 else 1.25 if z > .93 and x < .5 else 1.34
    side = 1.17 if x < -.10 else 1.17 - (x + .10) * .35
    return -2.33 < x < .70 - max(y - 1.72, 0) * .2 and y > low and z < ((side - max(y - 1.715, 0) * .39) if y > 1.235 else .90) and (y < 2.35 or x < -.2)


def painter(v, name):
    shown = name != "factory"
    v.outlined, v.emblem = CROSS if shown else (), EMBLEM if shown else ()
    v.ringsets, v.silhouette = RINGS.get(name, ((), None))
    return heavy_paint.painter(v, h, SCHEMES[v.kind][name], 131.7, 12)


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.__dict__.update(room=room, vents=None, joint=None, crosses=(), numbers=(), face=None, wheels={})
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
