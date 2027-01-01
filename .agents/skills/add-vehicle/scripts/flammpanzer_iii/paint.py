"""Paint of the Flammpanzer III: the painter of the Panzer III Ausf. M, the nozzle and the schemes of 1943 and 1944."""
import importlib.util
import sys
from pathlib import Path

import numpy as np

import model as own
from flame_guns import SLOTS
from vehicle_kit import pack, paint


def painter_of_the_panzer_iii():
    """It takes its positions from the model of its own folder."""
    sys.modules["model"] = own.III
    spec = importlib.util.spec_from_file_location("panzer_iii_paint", Path(__file__).resolve().parents[1] / "panzer_iii/paint.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    sys.modules["model"] = own
    return module


III = painter_of_the_panzer_iii()
W = III.W
RED, WHITE, BLACK, EARTH, MUD, DUST = (getattr(III, k) for k in ("RED", "WHITE", "BLACK", "EARTH", "MUD", "DUST"))
# scheme: state, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "yellow": (None, "F23", BLACK, WHITE, DUST, .45, "yellow", False),  # captured in Italy at the end of 1943, so 26. Panzer-Division
    "patches": (None, "651", BLACK, WHITE, DUST, .42, "patches", False),  # 6. Panzer-Division at Kursk, July 1943
    "stripes": (None, "F24", BLACK, WHITE, DUST, .42, "stripes", False),  # the second of the two tanks captured in Italy; its pattern is not known
    "grey": (None, "1825", BLACK, WHITE, EARTH, .45, "grey", False),  # training, after a photograph
    "winter": (None, "61", RED, WHITE, MUD, .42, "winter", False),
}
III.SCHEMES["m"], III.SHIFT["m"] = SCHEMES, 19.4


def painter(v, name):
    base = III.painter(v, name)

    def colour(p, X, N, e):
        C = base(p, X, N, e)
        if p.mat == "nozzle":
            r = np.sqrt((((X - p.cen) / own.U) ** 2).sum(-1) - ((X - p.cen) @ p.axis / own.U) ** 2)
            C = np.where((r < .044)[..., None], (15., 14., 13.), np.array((58., 52., 46.)))
            C = np.where((np.abs(r - .016) < .006)[..., None], (96., 84., 66.), C)  # the nozzle itself, deep in the tube
        elif p.mat == "barrel":
            back = v.muzzle - X[..., 0] / own.U
            if p.note == "Muzzle piece of the flame gun" and abs(N[0]) < .5:
                across = np.minimum(np.abs(X[..., 1] - p.cen[1]), np.abs(X[..., 2] - p.cen[2])) / own.U
                C = np.where(((across < .010) & (back < SLOTS[0]) & (back > SLOTS[1]))[..., None], (20., 18., 16.), C)
            soot = np.clip(1 - back / .25, 0, 1)[..., None] * .62
            C = C * (1 - soot) + np.array((30., 27., 24.)) * soot
        return C

    return colour


BUILT = []


def vehicle():
    """The model with its texture laid out: every process that paints gets the same layout."""
    if not BUILT:
        v = own.build()
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT.append(v)
    return BUILT[0]


def skin(name):
    v = vehicle()
    return paint(v.parts, W, v.height, painter(v, name), None)
