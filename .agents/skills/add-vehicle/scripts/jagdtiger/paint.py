"""Paint of the Jagdtiger: the painters of the Tiger Ausf. B and the Panther for hull, surfaces and wear, the casemate with its markings, schemes of 1944/45."""
import importlib.util
from pathlib import Path

import numpy as np

from camouflage import A, mix
from cat_parts import steel_wheel_face
from markings import bolts, cross, lines, number
from model import AUTUMN, FIRST, LATE, PR, SUMMER, WR, build, casemate_front, shrink  # of this folder; the painters of both tanks take their positions from it
from vehicle_kit import fbm, pack, paint

spec = importlib.util.spec_from_file_location("tiger_b_paint", Path(__file__).resolve().parents[1] / "tiger_ausf_b/paint.py")
tank = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tank)
cat = tank.cat
W = 512  # texture width in units
BLACK, WHITE, DUST, MUD = cat.BLACK, cat.WHITE, cat.DUST, cat.MUD

# scheme: state of the vehicle, number, its colour, its outline, height of its field, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "p": {
        "yellow": (FIRST, "", None, None, .62, DUST, .46, "yellow", True),  # trials and training, spring 1944
        "stripes": (SUMMER, "", None, None, .62, DUST, .42, "stripes", True),  # August 1944, with the paste
        "green": (SUMMER, "", None, None, .62, MUD, .40, "green_stripes", True),  # training at Mielau, autumn 1944
    },
    "h": {
        "stripes": (AUTUMN, "331", BLACK, WHITE, .62, DUST, .40, "stripes", False),  # s.Pz.Jg.Abt. 653, 305020, March 1945
        "ambush": (AUTUMN, "134", BLACK, WHITE, .62, DUST, .38, "ambush", False),  # s.Pz.Jg.Abt. 653, autumn 1944
        "patches": (LATE, "", None, None, .62, DUST, .40, "patches", False),  # s.Pz.Jg.Abt. 512, Ruhr, April 1945
        "primer": (LATE, "", None, None, .62, MUD, .36, "primer_three", False),  # from the works, winter 1944/45
        "winter": (AUTUMN, "", None, None, .62, MUD, .40, "winter", False),  # s.Pz.Jg.Abt. 653, Alsace, January 1945
        "green": (LATE, "", None, None, .62, DUST, .36, "green", False),  # s.Pz.Jg.Abt. 512, Iserlohn, April 1945
    },
    "8": {  # the four of April 1945 never left the works: no numbers and little dirt
        "works": (LATE, "", None, None, .62, DUST, .20, "primer_green", False),  # primer with what paint there was
        "primer": (LATE, "", None, None, .62, DUST, .16, "plain_primer", False),  # not painted yet, without crosses
        "green": (LATE, "", None, None, .62, DUST, .20, "green", False),  # green ground, as ordered for 1945
        "patches": (LATE, "", None, None, .62, DUST, .20, "patches", False),  # three colours
    },
}
COATED = {"Superstructure", "Engine compartment", "Nose", "Sponsons", "Casemate"}


def painter(p, name):
    """The colour function for vehicle_kit.paint. p: the model of build()."""
    U = p.tank.U
    state, digits, fill, outline, size = SCHEMES[p.kind][name][:5]
    hull = tank.details(p, name, SCHEMES, 18 if p.kind == "p" else 9)
    wheel = PR if p.kind == "p" else WR
    CX, _, CZ = p.cupola
    bare = SCHEMES[p.kind][name][7] == "plain_primer"

    def casemate(C, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        a = np.abs(z)
        if N[1] > .8:  # the roof is bolted on so that the gun can be taken out
            edge = np.minimum(np.minimum(x + 1.47, 1.29 - x), p.hull.wide(y) - a)
            C = lines(C, edge - .05, .010)
            C = bolts(C, x - .02, a - p.hull.wide(y) + .10, .27, 0, .013)
            C = bolts(C, z, np.minimum(np.abs(x + 1.37), np.abs(x - 1.19)), .27, 0, .013)
            return lines(C, np.where(a < .80, x - .42, 9.), .009, .3)
        edge = p.hull.wide(y) - a
        if N[0] > .4:
            C = C * (1 - .25 * np.clip((1.06 - np.hypot(z / .80, (y - 2.30) / .50)) / .10, 0, 1))[..., None]
            return lines(C, edge - .06, .010)
        if N[0] < -.5:
            C = lines(C, edge - .05, .010)
            return C if bare else cross(C, z - .74, y - 2.34, .10)
        s = 1 if N[2] > 0 else -1
        d = x - casemate_front(y)
        C = lines(C, d + .24, .010)  # the front plate is 250 mm thick and sits between the sides
        C = lines(C, np.where((d > -.24) & (np.abs((y - 2.0) % .30 - .15) < .012), 0., 9.), .009)
        C = C * (1 - .2 * np.clip((1.98 - y) / .08, 0, 1))[..., None]
        if digits:  # above the spare links
            C = number(C, digits, fill, outline, s * (x - .52), y - 2.71, .34)
        return C if bare else cross(C, s * (x + .50), y - 2.71, .085)

    def own(C, part, X, V, M, N, e, r, th, flat):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note = part.mat, part.note
        if part.sec.endswith("WheelModels") and mt in ("steelwheel", "steelwheel2"):
            k = WR / wheel
            iron = np.ones(X.shape) * A(112, 106, 98) * (.88 + .25 * fbm(X, .7))[..., None]
            C = mix(steel_wheel_face(C, r * k, th, V * k, U), iron, (r * k > .378) * .85) if flat else iron
            return C * (.66 if mt == "steelwheel2" else 1)
        if note == "Casemate":
            return casemate(C, M, N)
        if mt == "reardoor" and nx < -.5:
            C = lines(C, e - .03, .009)
            C = bolts(C, y - 2.06, np.minimum(e - .06, .2), .145, 0, .012)
            return lines(C, np.where(z > 0, np.hypot(z - .26, y - 2.34) - .05, 9.), .009)  # port for a pistol
        if note.startswith(("Ring of the commander", "Turntable")) and flat:
            R = part.rad / U
            C = bolts(C, th * (R - .035), r - R + .035, (R - .035) * 2 * np.pi / 16, 0, .012)
            return lines(C, r - R + .075, .010)
        if mt == "lid2" and flat:
            C = lines(C, r - .235, .010)
            C = bolts(C, th * .255, r - .255, .255 * 2 * np.pi / 10, 0, .012)
            return lines(C, r - .09, .010)
        if note == "Ventilator over the breech" and flat:
            return bolts(lines(C, r - .08, .010), th * .135, r - .135, .135 * 2 * np.pi / 6, 0, .012)
        if note == "Ventilator of the driver's compartment" and flat:
            return C
        if mt == "mantlet" or note == "Cast collar of the gun":
            return C * (.93 + .16 * (fbm(X + 7, .8) - .5) * 2)[..., None]
        if mt == "barrel" and p.kind == "8":
            return mix(C, C * .62, (np.abs(x - p.muzzle + 1.80) < .010) * .8)
        if mt == "barrel":
            if flat and nx > .8 and x.mean() > 6.6:  # the face of the muzzle
                return mix(C, (120, 116, 108), (np.abs(r - .076) < .010) * .8)
            return mix(C, C * .62, (np.abs(x - 6.50) < .010) * .8)
        if mt == "brake":
            M = M + (.6, 0, 0)  # the tank's gun reaches that much further forward
        if part.sec in ("bodyModel", "leftGuards", "rightGuards"):
            M = np.stack([shrink(x), y, z], -1)  # the hull is that of the tank, stretched
        return hull(C, part, X, V, M, N, e, r, th, flat)

    return cat.painter(p, name, SCHEMES, COATED, {"h": 7.4, "p": 6.1, "8": 11.9}[p.kind], own)


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        p = build(kind)
        p.height = -(-pack(p.parts, W) // 16) * 16
        BUILT[kind] = p
    return BUILT[kind]


def skin(kind, name):
    p = vehicle(kind)
    return paint(p.parts, W, p.height, painter(p, name), SCHEMES[kind][name][0])
