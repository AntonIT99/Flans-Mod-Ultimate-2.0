"""Paint of the Jagdpanzer IV and the Panzer IV/70: the painter of the Panzer IV Ausf. H with what casemate and steel wheels need, and schemes of 1943 to 1945."""
import importlib.util
from pathlib import Path

import numpy as np

from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import AUTUMN, EARLY, FY, G, GZ, LATE, SPRING, SUMMER, U, ZERO, build  # of this folder
from vehicle_kit import fbm, pack, paint

spec = importlib.util.spec_from_file_location("panzer_iv_h_paint", Path(__file__).resolve().parents[1] / "panzer_iv_ausf_h/paint.py")
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)
h.COATED |= {"Casemate", "Rounded corners", "Sheets over the air intakes"}
h.FLAT = .78  # the front plates lie at 45 to 50 degrees
h.RUNNING |= {"steeltyre", "steeldrum"}
W = 512  # texture width in units
RED, WHITE, BLACK = h.RED, h.WHITE, h.BLACK
DUST, EARTH, MUD = (150, 128, 94), (146, 126, 96), (104, 94, 80)

# scheme: state of the vehicle, number or None, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "l48_60": {
        "stripes": (EARLY, "313", RED, WHITE, DUST, .42, "stripes", True),
        "yellow": (EARLY, "102", BLACK, WHITE, DUST, .48, "yellow", True),
        "zero": (ZERO, None, None, None, DUST, .30, "yellow", True),
        "spring_net": (SPRING, "221", BLACK, WHITE, DUST, .46, "net", True),
        "spring_winter": (SPRING, "134", RED, WHITE, MUD, .42, "winter", True),
    },
    "l48_80": {
        "summer_patches": (SUMMER, "322", BLACK, WHITE, EARTH, .42, "patches", True),
        "summer_ambush": (SUMMER, "201", BLACK, WHITE, EARTH, .40, "ambush", True),
        "summer_green": (SUMMER, "311", RED, WHITE, EARTH, .42, "green_stripes", True),
        "autumn_green": (AUTUMN, "123", BLACK, WHITE, EARTH, .40, "green", False),
        "autumn_winter": (AUTUMN, "212", RED, WHITE, MUD, .42, "winter", False),
    },
    "l70_v": {
        "late_ambush": (LATE, "133", BLACK, WHITE, EARTH, .40, "ambush", False),
        "late_green": (LATE, None, None, None, EARTH, .42, "plain_green", False),
        "late_winter": (LATE, "205", RED, WHITE, MUD, .42, "winter", False),
        "early_stripes": (EARLY, "332", RED, WHITE, DUST, .42, "stripes", True),
        "early_patches": (EARLY, "111", BLACK, WHITE, EARTH, .42, "patches", True),
    },
    "l70_a": {
        "early_ambush": (EARLY, "122", BLACK, WHITE, EARTH, .40, "ambush", False),
        "early_stripes": (EARLY, "214", RED, WHITE, DUST, .42, "stripes", False),
        "late_green": (LATE, "301", BLACK, WHITE, EARTH, .40, "green", False),
        "late_primer": (LATE, None, None, None, EARTH, .42, "primer", False),
        "late_winter": (LATE, "112", RED, WHITE, MUD, .42, "winter", False),
    },
}
SHIFT = dict(zip(SCHEMES, (4.7, 9.1, 15.3, 21.7)))  # another part of the pattern for every version


def painter(v, name):
    """Colour for the parts of version v: the painter of the Panzer IV first, then casemate, roof and steel wheels."""
    state, text, fill, outline, dust, amount, kind, _ = SCHEMES[v.kind][name]
    # cast idlers with seven spokes, late hulls of Nibelungenwerk with the welded ones with twelve
    base = h.fn(name, SCHEMES[v.kind], SHIFT[v.kind], 12 if v.kind == "l70_a" else 7)
    alkett, RY, half = v.kind == "l70_a", v.roof, v.front.half
    white = kind.endswith("winter")
    middle = 2.03 if alkett else 1.50  # height of the marks on the sides
    PX = v.pivot[0]

    def colour(p, X, N, e):
        C = base(p, X, N, e)
        M, e, mt, note = X / U - A(0, G / U, 0), e / U, p.mat, p.note
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        s, top = (1 if nz > 0 else -1), ny > .8
        r = th = V = None
        flat = False
        if hasattr(p, "cen"):
            r, th, V, flat = disc(p, X, N)
        if note == "Casemate" or note == "Rounded corners":
            if top:  # roof: welded all round, bolted plate over the gun
                C = lines(C, np.abs(z) - half + .05, .010)
                C = lines(C, x - v.front.rear - .05, .010)
                C = bolts(C, x - .1, np.abs(z) - half + .09, .30, 0, .012)
                if y.mean() > RY - .1:
                    C = C * (1 - .30 * np.clip((.55 - np.hypot(x - PX, z - GZ)) / .12, 0, 1))[..., None]
            elif abs(nz) > .7:
                C = C * (1 - .22 * np.clip((FY + .07 - y) / .07, 0, 1))[..., None]
                C = lines(C, x - v.front.rear - .06 + (RY - y) * .2, .009, .4)
                if p.P[:, 1].max() / U - G / U > RY - .05:
                    C = cross(C, x - .62, y - middle, .10)
                    if text:
                        C = number(C, text, fill, outline, s * (x - .02), y - middle, .42)
            elif nx > .3:
                if note == "Casemate":  # front plate, interlocked with the sides
                    w = np.abs(z) - (half + (RY - y) * ((1.42 - 1.10) / .99 if alkett else .555))
                    C = lines(C, w + .05, .010)
                    C = mix(C, C * .62, (np.abs(w + .025) < .030) * (np.abs((y / .16) % 1 - .5) < .05) * .8)
            elif nx < -.3:  # rear plate with the round cover of the telephone and a rim of bolts
                C = bolts(C, z, y - RY + .06, .24, 0, .013)
        if note == "Nose" and not alkett:
            C = lines(C, np.abs(z) - .87, .010)
        if mt == "sheet":
            C = lines(C, e - .02, .008, .35)
            C = bolts(C, x, y - 1.36, .30, 0, .012)
        if mt == "rim":
            C = mix(C, C * 1.15, (e < .014) * .7)
            C = bolts(C, y * 1.35, np.minimum(e, .045) - .045, .15, 0, .016)
        if mt == "cast" and r is not None and note == "Housing of the ball" and not flat:
            C = C * (1 - .18 * np.clip((1.30 + (RY - 1.83) - y) / .15, 0, 1))[..., None]
        if mt == "mantlet" and nx > .2:
            C = C * (1 - .16 * np.clip((v.trunnion[1] - .05 - y) / .1, 0, 1))[..., None]
        if mt == "cone":
            C = C * (1 - .22 * np.clip((v.front.port[1] - y) / .1, -.4, 1))[..., None]
            if flat and nx > .3:
                C = mix(C, (18, 18, 18), (r < .030) * 1.)
        if mt == "plug" and flat:
            C = lines(C, r - .115, .012)
        if mt == "visor" and nx > .3 and ny < .9:
            C = mix(C, (20, 21, 23), ((np.abs(y - 1.292) < .014) & (np.abs(np.abs(z + .66) - .095) < .065)) * .95)
        if note == "Driver's visor" and alkett and nx > .5:
            C = lines(C, y - 1.415, .008)
        if mt in ("slide",) and top:
            C = lines(C, e - .012, .006)
        if mt == "sight" and nx > .6 and y.max() > RY + .10:
            C = mix(C, (30, 38, 46), (e > .016) * .95)
        if mt == "periscope" and (abs(nx) > .5 or abs(nz) > .5) and v.kind:
            glass = nx > .5 if abs(z.mean()) < .6 else s * nz > .5 if abs(nz) > .5 else False
            if glass:
                C = mix(C, (24, 30, 36), ((e > .018) & (np.abs(y - RY - .045) < .026)) * 1.)
                C = mix(C, (92, 112, 124), ((e > .018) & (np.abs(y - RY - .055) < .009)) * .55)
        if mt == "roundhatch" and flat:
            C = lines(C, r - .225, .009)
            C = lines(C, r - .075, .009)
            C = bolts(C, th * .20, r - .20, .2 * 2 * np.pi / 6, 0, .012)
            if getattr(p, "two", 0):  # two leaves, hinged at front and rear
                C = lines(C, V[..., 0] / U, .010)
        if mt == "ringseam" and top:
            C = C * .72
        if mt == "leafhatch":
            C = lines(C, e - .022, .008)
        if mt in ("steeltyre", "steeldrum"):
            steel = np.ones(X.shape) * A(112, 106, 98) * (.84 + .3 * fbm(X, .7))[..., None]
            if flat:  # dished disc between steel rims, the rubber lies hidden inside
                C = C * (1 - .22 * np.clip(V[..., 1] / U / .18, -1, 1) * np.clip((r - .08) / .06, 0, 1))[..., None]
                C = mix(C, C * 1.2, (np.abs(r - .196) < .009) * .9)
                C = mix(C, C * .42, (np.abs(r - .182) < .008) * 1.)
                C = mix(C, C * .78, ((r > .125) & (r < .176)) * .8)
                C = bolts(C, th * .150, r - .150, .150 * 2 * np.pi / 10, 0, .011)
                C = mix(C, C * .5, (np.abs(r - .088) < .008) * 1.)
                C = bolts(C, th * .066, r - .066, .066 * 2 * np.pi / 6, 0, .010)
                C = mix(C, steel, (r > .216) * .85)
            else:
                C = steel
            C = C * (.62 if mt == "steeldrum" else 1.)
            C = mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .5, 0, 1) * amount)
        if mt in ("rail", "slide", "hatch", "roundhatch", "rim") and not white:
            C = mix(C, C * 1.12, (e < .010) * .6)
        return C

    return colour


def disc(p, X, N):
    """Distance from the axis of a round part, angle, vector from the axis, and whether the face is its end."""
    D = X - p.cen
    V = D - (D @ p.axis)[..., None] * p.axis
    u = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1]) < .9 else (1, 0, 0.))
    u /= np.linalg.norm(u)
    return np.sqrt((V ** 2).sum(-1)) / U, np.arctan2(V @ np.cross(u, p.axis), V @ u), V, abs(N @ p.axis) > .8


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
