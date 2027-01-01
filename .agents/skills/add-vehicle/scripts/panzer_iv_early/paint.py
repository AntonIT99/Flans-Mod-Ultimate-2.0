"""Paint of the Panzer IV Ausf. A to G: the painter of the Ausf. H with what these versions have of their own, and schemes of 1939 to 1943."""
import importlib.util
from pathlib import Path

import numpy as np

from camouflage import A, mix
from markings import bolts, lines, number
from model import EARLY, G, LATE, TY, TZ0, U, build  # of this folder; the painter of the H takes its positions from it
from vehicle_kit import pack, paint

spec = importlib.util.spec_from_file_location("panzer_iv_h_paint", Path(__file__).resolve().parents[1] / "panzer_iv_ausf_h/paint.py")
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)
W = 512  # texture width in units
RED, WHITE, BLACK, YELLOW = h.RED, h.WHITE, h.BLACK, (196, 164, 70)
EARTH, SAND, MUD = (112, 100, 82), (190, 164, 116), (104, 94, 80)

# scheme: state of the tank, None where there is only one, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "a": {
        "brown": (None, "413", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "822", WHITE, None, EARTH, .40, "grey", False),
    },
    "b": {
        "brown": (None, "411", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "432", WHITE, None, EARTH, .45, "grey", False),
        "winter": (None, "801", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "c": {
        "brown": (None, "422", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "802", YELLOW, None, EARTH, .45, "grey", False),
        "winter": (None, "414", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "d": {
        "grey": (LATE, "721", WHITE, None, EARTH, .45, "grey", False),
        "brown": (EARLY, "811", WHITE, None, EARTH, .42, "grey_brown", False),
        "desert": (LATE, "812", RED, WHITE, SAND, .55, "africa41", False),
        "winter": (LATE, "433", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "e": {
        "grey": (None, "831", RED, WHITE, EARTH, .45, "grey", False),
        "desert": (None, "423", RED, WHITE, SAND, .55, "africa41", False),
        "winter": (None, "841", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "f1": {
        "grey": (None, "412", WHITE, None, EARTH, .45, "grey", False),
        "desert": (None, "832", RED, WHITE, SAND, .55, "africa42", False),
        "winter": (None, "424", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "f2": {
        "grey": (None, "401", RED, WHITE, EARTH, .45, "grey", False),
        "desert": (None, "833", BLACK, WHITE, SAND, .55, "africa42", False),
        "winter": (None, "824", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "g": {
        "grey": (None, "434", RED, WHITE, EARTH, .42, "grey", False),
        "desert": (None, "813", BLACK, WHITE, SAND, .55, "africa42", False),
        "winter": (None, "435", RED, WHITE, MUD, .40, "grey_winter", False),
        "yellow": (None, "634", BLACK, WHITE, (150, 128, 94), .45, "yellow", False),
        "stripes": (None, "726", RED, WHITE, (150, 128, 94), .42, "stripes", False),
    },
}
SHIFT = dict(zip(SCHEMES, (0., 3.1, 7.7, 11.9, 17.3, 23.9, 29.3, 2.2)))  # another part of the pattern for every version


def mark(kind, s):
    """Middle of the cross: on the right clear of the aerial and the boxes, on the left of the E ahead of its armour plate."""
    if s > 0:
        return 1.08, 1.505
    return (1.08 if kind == "e" else .69), 1.43


def painter(v, name):
    """Colour for the parts of version v: the painter of the H first, then the details the H does not have."""
    kind, schemes = v.kind, SCHEMES[v.kind]
    base = h.fn(name, schemes, SHIFT[kind], 12 if kind in "abcde" else 7, lambda s: mark(kind, s))
    text, fill, outline = schemes[name][1:4]
    poland = kind == "a" and name == "brown"
    (cx, cz), short = v.cupola, v.muzzle < 2.5

    def colour(p, X, N, e):
        C = base(p, X, N, e)
        M, e, mt = X / U - A(0, G / U, 0), e / U, p.mat
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        top, s = ny > .7, 1 if nz > 0 else -1
        r = np.hypot(*((M - p.cen / U + A(0, G / U, 0)) @ np.column_stack(frame(p.axis))).transpose(2, 0, 1)) if hasattr(p, "cen") else None
        if mt == "trough":  # wood, painted over and worn
            C = mix(C, (120, 92, 62), ((np.sin(x * 9) * np.sin(x * 23 + 1) > .45) & (e < .03)) * .7)
            return lines(C, (x + .4) % .62 - .31, .010)
        if mt == "smoke":
            return lines(C, y - y.mean(), .008) * .78
        if mt == "launcher":
            return mix(C, (20, 20, 20), ((r < .036) & (abs(N @ p.axis) > .8) & (nx > 0)) * 1.)
        if mt == "plate" and max(abs(nx), abs(nz)) > .6:
            C = lines(C, e - .012, .008, .4)
            return bolts(C, (x if abs(nz) > .6 else z) - .05, y - 1.305, .29, .24, .014)
        if mt == "visor":
            C = mix(C, C * 1.15, (e < .014) * .8)
            if not top and ny > -.5 and p.note not in ("Hatch in the roof",):
                wide = x if abs(nz) > .6 else z
                C = mix(C, (22, 22, 24), ((np.abs(y - y.mean()) < .010) & (np.abs(wide - wide.mean()) < .34 * np.ptp(wide))) * .95)
            if p.note == "Hatch in the roof" and top:
                C = lines(C, e - .02, .007)
                C = lines(C, z - cz, .007)
        if mt == "door1" and abs(ny) < .75:
            C = mix(C, C * 1.16, (e < .016) * .8)
            C = lines(C, e - .035, .007, .35)
            C = bolts(C, x + .03, y - 1.87, 9., .22, .016)
        if mt == "hatch" and kind == "a" and top:  # two leaves
            C = lines(C, x - x.mean(), .012)
        if mt == "lid" and top:
            C = lines(C, z - cz, .011)
        if mt == "leaf" and abs(nz) > .6:
            C = lines(C, e - .03, .008)
        if mt == "drumcupola" and abs(ny) < .7:
            a = (np.degrees(np.arctan2(z - cz, x - cx)) + 22.5) % 45 - 22.5
            C = mix(C, (20, 20, 22), ((np.abs(a) < 12) & (np.abs(y - 2.475) < .014)) * 1.)
            C = lines(C, y - 2.345, .009)
            C = bolts(C, a / 57.3 * .335, y - 2.535, 9., 0, .011)
        if mt == "barrel" and short and nx > .8:  # the muzzle
            C = mix(C, (14, 14, 14), (r < .040) * 1.)
        if p.note == "Nose" and nx > .3 and kind == "e":
            C = bolts(C, z, y - .76, .42, .30, .014)
        # ---------------- marks
        if p.note == "Side doors" and mt == "door" or mt in ("door1",) or getattr(p, "tw", 0):
            if text and abs(nz) > .6 and kind in "abcd" and not (kind == "d" and schemes[name][0] == LATE):
                C = number(C, text, fill, outline, s * (x - .37), y - 1.785, .32)  # below the visor
        if mt == "bin" and text:
            if abs(nz) > .6 and x.mean() > -1.2:
                C = number(C, text, fill, outline, s * (x + 1.06), y - 2.0, .36)
            elif nx < -.5 and abs(nz) < .7:
                C = number(C, text, fill, outline, z - TZ0, y - 2.0, .40)
        if poland and p.note == "Superstructure" and abs(nz) > .7:  # plain white cross of September 1939
            u, v = np.abs(x - mark(kind, s)[0]), np.abs(y - mark(kind, s)[1])
            C = mix(C, WHITE, (((u < .035) & (v < .10)) | ((v < .035) & (u < .10))) * .95)
        return C

    return colour


def frame(axis):
    u = np.cross(axis, (0, 1, 0.) if abs(axis[1]) < .9 else (1, 0, 0.))
    u /= np.linalg.norm(u)
    return u, np.cross(u, axis)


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
