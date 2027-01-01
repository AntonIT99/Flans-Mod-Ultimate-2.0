"""Paint of the Jagdpanther: the painter of the Panther with what casemate, collar and hatches need, and schemes of 1944 and 1945."""
from types import SimpleNamespace

import numpy as np

from camouflage import mix
from markings import bolts, cross, lines, number
from model import AUTUMN, BX, BY, DECK, EARLY, FX, FY, GZ, LATE, SUMMER, WX, build, load  # of this folder
from vehicle_kit import pack, paint

base = load("panther_paint", "panther", "paint")
W = 512  # texture width in units
RED, WHITE, BLACK, DUST, MUD = base.RED, base.WHITE, base.BLACK, base.DUST, base.MUD
COATED = frozenset(base.COATED | {"Casemate"})

# scheme: state of the vehicle, number, its colour, its outline, height of its field, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "g1": {
        "stripes": (SUMMER, "314", BLACK, WHITE, .42, DUST, .42, "stripes", True),
        "yellow": (EARLY, "112", RED, WHITE, .42, DUST, .46, "yellow", True),
        "brown": (AUTUMN, "", None, WHITE, .42, DUST, .40, "brown_stripes", False),
        "ambush": (AUTUMN, "", None, WHITE, .42, DUST, .38, "ambush", False),
        "winter": (AUTUMN, "", None, WHITE, .42, MUD, .42, "winter", False),
    },
    "g2": {
        "bands": (LATE, "823", WHITE, None, .46, DUST, .36, "bands", False),
        "patches": (LATE, "102", BLACK, WHITE, .42, MUD, .38, "patches", False),
        "primer": (LATE, "", None, WHITE, .42, DUST, .34, "primer_three", False),
        "green": (LATE, "", None, WHITE, .42, DUST, .36, "green", False),
        "winter": (LATE, "", None, WHITE, .42, MUD, .42, "winter", False),
    },
}
SHIFT = {"g1": 5.3, "g2": 11.9}  # another part of the camouflage for each version


def painter(v, name):
    """The colour function: the Panther's painter asks own first, which knows the parts of the casemate."""
    state, digits, fill, outline, size, *_, paste = SCHEMES[v.kind][name]
    hull, f = v.hull, v.front

    def casemate(C, X, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        a = np.abs(z)
        if N[1] > .95:  # roof, 16 mm: welded into the plates around it, with a bolted plate over the gun
            C = lines(C, hull.wide(y) - a - .045, .010)
            C = lines(C, x - BX - .05, .009)
            C = lines(C, x - FX + .05, .009)
            return lines(C, np.where(a < .70, x - .42, 9.), .008, .35) if v.kind == "g2" else C
        if abs(N[2]) > .6:
            C = lines(C, y - 1.44, .012)
            d = x - f.glacis(y)  # the front plate interlocks with the sides
            C = lines(C, d + .11, .009)
            C = lines(C, np.where((d > -.11) & (np.abs((y - 1.53) % .26 - .13) < .012), 0., 9.), .009)
            back = x - f.foot(y)
            C = lines(C, np.where(y > DECK, back - .06, 9.), .009)
            C = C * (1 - .2 * np.clip((1.50 - y) / .07, 0, 1))[..., None]
            C = cross(C, x - .02, y - 2.16, .10)
            return number(C, digits, fill, outline, (1 if N[2] > 0 else -1) * (x + .50), y - 2.16, size) if digits else C
        if N[0] > .4:
            if paste:  # the Panther's painter takes a plate this flat for a roof
                C = base.zimmerit(C, M, X, N)
            edge = hull.wide(y) - a
            C = lines(C, edge - .05, .010)
            C = lines(C, np.where((edge < .05) & (np.abs((y - 1.53) % .26 - .13) < .012), 0., 9.), .009)
            C = lines(C, np.where(y < 1.50, a - .93, 9.), .010)
            return C * (1 - .25 * np.clip((.06 - np.maximum(np.abs(z - GZ) - .55, np.abs(y - 1.935) - .42)) / .06, 0, 1))[..., None]
        if N[0] < -.4:
            C = lines(C, hull.wide(y) - a - .05, .010)
            return lines(C, y - DECK - .02, .012)
        return C

    def own(C, part, X, V, M, N, e, r, th, flat):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note = part.mat, part.note
        if note == "Casemate":
            return casemate(C, X, M, N)
        if note == "Engine compartment" and ny > .8:
            a = np.abs(z)
            C = C * (1 - .3 * np.clip((WX - .02 - x < .05) * (.07 - (WX - x)) / .07, 0, 1))[..., None]
            C = lines(C, np.where(a > .47, x + 2.66, 9.), .009)
            C = lines(C, a - .54, .010)
            C = lines(C, a - 1.245, .008, .3)
            return bolts(C, z, x + 3.10, .25, 0, .012)
        if mt == "recess":  # inside of the collar, in the shade
            return C * .34
        if mt == "collar":
            C = C * (.96 + .08 * (N[1] > .5))
            return mix(C, C * 1.16, (e < .016) * .7)
        if mt == "slit" and nx > .4:
            C = lines(C, e - .012, .007)
            return mix(C, (18, 20, 23), ((e > .026)) * 1.)
        if mt == "sidescope":
            return mix(C, (24, 30, 36), ((e > .016) & (abs(nz) > .7) & (y > y.min() + .03)) * 1.) if abs(ny) < .5 else lines(C, e - .012, .006)
        if mt in ("slide", "rail") and ny > .8:
            return lines(C, e - .010, .006, .5)
        if mt == "ringseam":
            return C * .74
        if mt == "roundhatch" and flat:
            R, t = part.rad / part_units, np.radians(part.turn)
            C = lines(C, r - R * .88, .009)
            d = V / part_units
            return lines(C, d[..., 0] * np.cos(t) + d[..., 2] * np.sin(t), .010)
        if mt == "leafhatch":
            return lines(C, e - .022, .008)
        if mt == "reardoor":
            return lines(C, np.where(np.abs(z) > .05, e - .025, 9.), .008, .5)
        if note == "Port for spent cases" and flat:
            return lines(bolts(C, th * .10, r - .10, .1 * 2 * np.pi / 4, 0, .010), r - .05, .008)
        if note == "Close defence weapon" and flat:
            return bolts(lines(C, r - .10, .009), th * .135, r - .135, .135 * 2 * np.pi / 6, 0, .012)
        if note == "Turning periscope of the commander" and flat:
            return bolts(C, th * .24, r - .24, .24 * 2 * np.pi / 10, 0, .011)
        if note == "Cover of the spare port" and flat:
            return mix(C, (18, 18, 18), (r < .032) * 1.)
        if mt == "mantlet":
            return C * (1 - .18 * np.clip((1.88 - y) / .12, 0, 1))[..., None]
        if mt == "barrel":
            return mix(C, C * .6, (np.abs(x - 2.99) < .010) * (state != EARLY) * .8)
        return None

    part_units = v.tank.U
    # the Panther's painter takes the G1 for an Ausf. G of the early state: the same sides, wheels and idler
    p = SimpleNamespace(**{**vars(v.base), "kind": "g", "tank": v.tank})
    return base.painter(p, name, {"g": SCHEMES[v.kind]}, COATED, SHIFT[v.kind], own)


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
