"""Paint of the anti-aircraft tanks on the Panzer IV: the painters of our Panzer IV for the hulls, gun_paint.py for turrets, walls and guns, and schemes of 1943 to 1945."""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

import gun_paint
import model
from camouflage import mix
from model import build
from vehicle_kit import pack, paint

sys.modules["model"] = model.early  # the painter of the Panzer IV takes its positions from the model of that tank
spec = importlib.util.spec_from_file_location("panzer_iv_early_paint", Path(__file__).resolve().parents[1] / "panzer_iv_early/paint.py")
p4 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(p4)
sys.modules["model"] = model
W = 512  # texture width in units
RED, WHITE, BLACK = p4.RED, p4.WHITE, p4.BLACK
CLAY, MUD = (146, 126, 96), (104, 94, 80)

# scheme: hull, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit on the hull
SCHEMES = {
    "wirbelwind": {
        "stripes": ("g", None, BLACK, WHITE, CLAY, .42, "stripes", False),
        "yellow": ("g", None, BLACK, WHITE, CLAY, .40, "yellow", True),
        "patches": ("h", "044", BLACK, WHITE, CLAY, .42, "patches", True),
        "winter": ("h", "031", BLACK, None, MUD, .42, "winter", False),
    },
    "ostwind": {
        "ambush": ("late", None, BLACK, WHITE, CLAY, .40, "ambush", False),
        "patches": ("g", None, BLACK, WHITE, CLAY, .40, "patches", True),
        "green": ("late", None, BLACK, WHITE, CLAY, .40, "green", False),
        "winter": ("late", None, RED, WHITE, MUD, .42, "winter", False),
    },
    "ostwind2": {
        "green": ("late", None, BLACK, WHITE, CLAY, .30, "green", False),
        "stripes": ("late", None, BLACK, WHITE, CLAY, .40, "stripes", False),
    },
    "moebelwagen": {
        "patches": ("late", None, BLACK, WHITE, CLAY, .42, "patches", False),
        "yellow": ("early", None, BLACK, WHITE, CLAY, .45, "yellow", True),
        "stripes": ("late", "011", None, WHITE, CLAY, .42, "stripes", False),
        "winter": ("late", None, BLACK, WHITE, MUD, .42, "winter", False),
    },
    "vierling": {
        "yellow": ("h", None, BLACK, WHITE, CLAY, .30, "yellow", False),
    },
    "zerstoerer45": {  # no photograph shows its paint: orders and habits of the winter 1944 to 1945
        "ambush": ("h", None, BLACK, WHITE, CLAY, .30, "ambush", False),
        "green": ("h", None, BLACK, WHITE, CLAY, .34, "green", False),
        "yellow": ("h", None, BLACK, WHITE, CLAY, .30, "yellow", False),
    },
}
SHIFT = dict(zip(SCHEMES, (37.1, 45.7, 53.3, 61.9, 69.1, 77.3)))  # another part of the pattern for every version
NOWHERE = (99., 99.)
ON_HULL = {1: (1.08, 1.505), -1: (.69, 1.43)}  # crosses on the superstructure
# crosses and numbers on turret and walls: side, x, y, size
MARKS = {"wirbelwind": dict(crosses=[(s, .025, 2.40, .095) for s in (-1, 1)], numbers=[(s, -.72, 2.38, .46) for s in (-1, 1)], hull=False),
         "ostwind": dict(crosses=[(s, -.18, 2.40, .105) for s in (-1, 1)], hull=False),
         "ostwind2": dict(crosses=[], hull=True),
         "moebelwagen": dict(crosses=[(s, .56, 1.99, .13) for s in (-1, 1)], numbers=[(s, 1.18, 2.0, .50) for s in (-1, 1)], hull=False),
         "vierling": dict(crosses=[], hull=False),
         "zerstoerer45": dict(crosses=[(s, .025, 2.40, .095) for s in (-1, 1)], hull=False)}


def painter(v, name):
    scheme = SCHEMES[v.kind][name]
    clean = (*scheme[:6], "yellow" if scheme[6] == "winter" else scheme[6], scheme[7])
    p4.mark = lambda kind, s: ON_HULL[s] if MARKS[v.kind]["hull"] else NOWHERE

    def hull(s):
        if scheme[0] == "late":  # welded idlers with twelve spokes
            return p4.h.fn("x", {"x": s}, SHIFT[v.kind], 12, lambda side: p4.mark("g", side))
        p4.SCHEMES["g"], p4.SHIFT["g"] = {"x": s}, SHIFT[v.kind]
        return p4.painter(SimpleNamespace(kind="g", cupola=(0., 0.), muzzle=3.), "x")

    colour = gun_paint.painter(v, hull(scheme), hull(clean), (*scheme[1:4], 0))

    def window(p, X, N, e):
        """Everything but the window of the sight, which is an opening in the armour."""
        if p.mat != "window":
            if p.sec in ("bodyDoorCloseModel", "barrelModel") and -.95 < N[1] < -.1:  # leaning walls and shields stand in the light, unlike the underside of a hull
                N = np.array((N[0], 0, N[2])) / np.hypot(N[0], N[2])
            return colour(p, X, N, e)
        C = np.ones(X.shape) * (22, 23, 25)
        return mix(C, (70, 66, 60), (e / v.units < .012) * 1.)

    return window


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


def icon_parts(v, parts, pitch=35, thick=.15):
    """Copies for the icon: the guns point at the sky, with barrels thick enough in metres to be seen in an icon of 64 pixels."""
    c, a = np.array(v.trunnion) * v.units + (0, v.tank.G, 0), np.radians(pitch)
    R = np.array([[np.cos(a), np.sin(a), 0], [-np.sin(a), np.cos(a), 0], [0, 0, 1]])
    # front and rear walls that lean far out are lines from the side, which break up into loose pixels
    parts = [p for p in parts if v.kind != "vierling" or p.sec != "bodyDoorCloseModel" or -11 < p.P[:, 0].mean() < 31]
    for p in parts:
        if p.sec in ("barrelModel", "animBarrelModel"):
            size = np.ptp(p.P, axis=0)
            if p.P[:, 0].min() > c[0] + .3 * v.units and max(size[1:]) < thick * v.units:
                m = p.P.mean(0)
                p.P = m + (p.P - m) * (1, *(thick * v.units / size[1:]))
            p.P = (p.P - c) @ R + c
    return parts
