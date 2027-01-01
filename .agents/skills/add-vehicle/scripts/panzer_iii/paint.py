"""Paint of the Panzer III Ausf. A to N: the painter of the Panzer IV Ausf. H for surfaces, wear and wheels, the details of the Panzer III, and schemes of 1937 to 1944."""
import copy
import importlib.util
from pathlib import Path

import numpy as np

from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import EARLY, G, LATE, TY, U, build  # of this folder; the painter of the Panzer IV takes its positions from it
from vehicle_kit import fbm, pack, paint

spec = importlib.util.spec_from_file_location("panzer_iv_h_paint", Path(__file__).resolve().parents[1] / "panzer_iv_ausf_h/paint.py")
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)
W = 512  # texture width in units
RED, WHITE, BLACK, YELLOW = h.RED, h.WHITE, h.BLACK, (196, 164, 70)
EARTH, SAND, MUD, DUST = (112, 100, 82), (190, 164, 116), (104, 94, 80), (150, 128, 94)

# scheme: state of the tank, None where there is only one, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit (never on a Panzer III)
SCHEMES = {
    "a": {
        "brown": (None, "223", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "124", WHITE, None, EARTH, .40, "grey", False),
    },
    "b": {
        "brown": (None, "213", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "36", WHITE, None, EARTH, .42, "grey", False),
    },
    "c": {
        "brown": (None, "410", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "241", WHITE, None, EARTH, .42, "grey", False),
    },
    "d": {
        "brown": (None, "243", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "136", WHITE, None, EARTH, .45, "grey", False),
        "winter": (None, "213", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "e": {
        "brown": (None, "212", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "222", WHITE, None, EARTH, .45, "grey", False),
        "winter": (None, "642", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "f": {
        "grey": (None, "125", WHITE, None, EARTH, .45, "grey", False),
        "brown": (None, "331", WHITE, None, EARTH, .42, "grey_brown", False),
        "winter": (None, "523", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "g": {
        "grey": (None, "235", YELLOW, None, EARTH, .45, "grey", False),
        "desert": (None, "612", RED, None, SAND, .55, "africa41", False),
        "winter": (None, "534", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "h": {
        "grey": (None, "615", WHITE, None, EARTH, .45, "grey", False),
        "desert": (None, "511", RED, WHITE, SAND, .55, "africa41", False),
        "winter": (None, "614", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "j": {
        "grey": (None, "731", RED, WHITE, EARTH, .45, "grey", False),
        "desert": (None, "134", RED, WHITE, SAND, .55, "africa42", False),
        "winter": (None, "131", RED, WHITE, MUD, .40, "grey_winter", False),
        "yellow": (None, "324", BLACK, WHITE, DUST, .45, "yellow", False),
    },
    "j1": {
        "grey": (None, "432", WHITE, None, EARTH, .45, "grey", False),
        "desert": (None, "812", RED, WHITE, SAND, .55, "africa42", False),
        "winter": (None, "521", RED, WHITE, MUD, .40, "grey_winter", False),
        "yellow": (None, "613", BLACK, WHITE, DUST, .45, "yellow", False),
    },
    "k": {
        "yellow": (None, "II01", BLACK, WHITE, DUST, .45, "yellow", False),
        "grey": (None, "I01", RED, WHITE, EARTH, .45, "grey", False),
        "stripes": (None, "R01", RED, WHITE, DUST, .42, "stripes", False),
        "winter": (None, "I02", RED, WHITE, MUD, .40, "winter", False),
    },
    "l": {
        "grey": (None, "711", WHITE, None, EARTH, .45, "grey", False),
        "desert": (None, "221", RED, WHITE, SAND, .55, "africa42", False),
        "winter": (None, "234", RED, WHITE, MUD, .40, "grey_winter", False),
        "stripes": (None, "422", RED, WHITE, DUST, .42, "green_stripes", False),
    },
    "m": {
        "yellow": (None, "632", BLACK, WHITE, DUST, .45, "yellow", False),
        "stripes": (None, "421", RED, WHITE, DUST, .42, "stripes", False),
        "patches": (None, "521", BLACK, WHITE, DUST, .42, "patches", False),
        "grey": (None, "601", RED, WHITE, EARTH, .45, "grey", False),
        "winter": (None, "512", RED, WHITE, MUD, .42, "winter", False),
    },
    "n": {
        "yellow": (LATE, "121", BLACK, WHITE, DUST, .45, "yellow", False),
        "stripes": (LATE, "331", RED, WHITE, DUST, .42, "stripes", False),
        "grey": (EARLY, "233", RED, WHITE, EARTH, .45, "grey", False),
        "desert": (EARLY, "124", RED, WHITE, SAND, .55, "africa42", False),
        "winter": (EARLY, "112", RED, WHITE, MUD, .40, "grey_winter", False),
    },
}
SHIFT = dict(zip(SCHEMES, (5.3, 9.1, 13.7, 18.9, 1.4, 6.6, 11.2, 21.5, 27.3, 24.4, 33.1, 3.9, 8.2, 15.8)))  # another part of the pattern for every version
# material here -> the one whose drawing of the Panzer IV fits, and the radius that the drawing is made for
WHEELS = {"tyre": ("tyre", .235), "drum": ("drum", .235), "roller": ("roller", .121), "sprocket6": ("sprocket", .335), "sprocket8": ("sprocket", .335),
          "idler": ("idler", .323), "idler8": ("idler", .323)}
OWN = {"door", "door1", "mantlet", "cupola", "periscope", "hatch", "barrel", "filter", "skirt", "tskirt"}  # materials drawn here, or with other positions


def painter(v, name):
    """Colour for the parts of version v: surfaces by the painter of the Panzer IV, then the details of the Panzer III."""
    kind, schemes = v.kind, SCHEMES[v.version]
    base = h.fn(name, schemes, SHIFT[v.version], 8)
    dust, amount = schemes[name][4:6]
    text, fill, outline = schemes[name][1:4]
    oldest, later = kind in "abcd", kind in "klmn"
    poland = oldest and name == "brown"
    (cx, cz), yc = v.cupola, 2.295 if kind not in "abef" else 2.285
    mark = {True: .40, False: .62} if oldest else {True: .62, False: .72}  # middle of the cross on the right and left of the superstructure

    def surface(p, X, N, e):
        """The painter of the Panzer IV, without the details at positions of its own."""
        q = copy.copy(p)
        if p.mat in WHEELS:
            q.mat, r = WHEELS[p.mat]
            k = r * U / p.rad
            q.rad = r * U
            X = p.cen + (X - p.cen) * k
            C = base(q, X, N, e)
            if p.mat in ("sprocket8", "idler"):  # closed disc inside the teeth or the rim
                q.mat = "disc"
                r = np.sqrt(((X - p.cen) ** 2).sum(-1) - ((X - p.cen) @ p.axis) ** 2) / U
                inside = r < (.285 if p.mat == "sprocket8" else .262)
                C = np.where((inside & (abs(N @ p.axis) > .8))[..., None], base(q, X, N, e), C)
            return C
        q.note = "Panzer III"
        q.tw = 0
        if p.mat in ("skirt", "tskirt"):
            q.plate = q.seg = 9
        elif p.mat in OWN:
            q.mat = "cast" if p.mat in ("mantlet", "cupola") else "paint"
        return base(q, X, N, e)

    def colour(p, X, N, e):
        C = surface(p, X, N, e)
        M, e, mt, note = X / U - A(0, G / U, 0), e / U, p.mat, p.note
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        az, top, s = np.abs(z), ny > .7, 1 if nz > 0 else -1
        flank = abs(nz) > .6
        r = th = None
        if hasattr(p, "cen"):
            u, w = frame(p.axis)
            D = M - p.cen / U + A(0, G / U, 0)
            r, th = np.hypot(D @ u, D @ w), np.arctan2(D @ u, D @ w)
            face = abs(N @ p.axis) > .8
        # ---------------- hull
        if note == "Superstructure":
            if top:
                C = lines(C, az - .90, .009)
                C = bolts(C, x, az - .925, .20, 0, .011)
                C = C * (1 - .35 * np.clip((.90 - np.hypot(x, z)) / .10, 0, 1))[..., None]
                C = lines(C, x - 1.30, .008)
            elif flank:
                u, w = x - mark[s > 0], y - 1.455
                if poland:  # plain white cross of September 1939
                    C = mix(C, WHITE, (((np.abs(u) < .032) & (np.abs(w) < .095)) | ((np.abs(w) < .032) & (np.abs(u) < .095))) * .95)
                else:
                    C = cross(C, u, w, .085)
                C = bolts(C, x, y - 1.555, .20, 0, .010)
                C = C * (1 - .22 * np.clip((1.36 - y) / .07, 0, 1))[..., None]
            elif nx > .5:
                C = lines(C, az - (.90 if not oldest else .93), .009)
                C = bolts(C, z + .03, y - 1.555, .23, 0, .012)
                C = C * (1 - .3 * np.clip((1.30 - y) / .06, 0, 1))[..., None]
        if note == "Flange of the superstructure" and flank:
            C = bolts(C, x, y - 1.295, .145, 0, .013)
        if note == "Engine compartment":
            if top:
                C = lines(C, az - .90, .008)
                C = bolts(C, x, az - .925, .20, 0, .010)
            elif flank:
                C = bolts(C, x, y - 1.50, .20, 0, .010)
        if note == "Air intakes" and abs(ny) < .5:
            C = C * .66
        if mt == "intake":  # bars in front of an opening
            C = mix(C, (24, 23, 22), ((e > .035) & (np.abs((x / .11) % 1 - .5) < .36) & (abs(ny) < .7)) * .9)
        if mt in ("deckhatch", "glacishatch", "hatch") and top:
            C = mix(C, C * 1.14, (e < .016) * .7)
            C = lines(C, e - .03, .008)
            if mt == "deckhatch" and oldest and kind != "d":
                C = lines(C, z, .009)
            if mt == "glacishatch":  # two leaves
                C = lines(C, (x if kind != "a" else z) - (x if kind != "a" else z).mean(), .010)
                C = bolts(C, x - x.mean() - .07, az - az.mean() - .15, 9., 0, .016)
        if mt in ("cowl",) and top:
            C = lines(C, e - .03, .009)
        if note == "Nose":
            if nx > .3 and ny < .5:
                edge = .86 if oldest else .84
                C = bolts(C, az - edge, y - .62, 9., .15, .014)
                C = bolts(C, z, y - .865, .20, 0, .013)
                if kind in "efg":
                    C = bolts(C, z - .1, y - .50, .24, 0, .013)
            elif ny > .5:
                C = bolts(C, x - .05, az - (.90 if oldest else .84), .20, 0, .012)
        if note in ("Lower hull", "Rear plate"):
            if nx < -.5:
                C = lines(C, az - .87, .009)
                C = bolts(C, z, y - 1.12, .22, 0, .013)
                C = lines(C, y - .98, .008)
            elif flank:
                C = bolts(C, x, y - 1.10, .17, 0, .012)
                C = C * (.62 if note == "Lower hull" else .8)
        if note == "Escape hatches in the hull" and flank:
            C = lines(C, e - .02, .008) * .8
        if mt == "plate" and max(abs(nx), abs(nz)) > .6:  # bolted or spaced armour
            C = lines(C, e - .012, .008, .4)
            wide = np.ptp(z) if abs(nx) > .6 else np.ptp(x)
            if wide > .3:
                C = bolts(C, (z if abs(nx) > .6 else x) - .05, y - y.mean(), .30, max(np.ptp(y) - .10, .08), .014)
        if mt == "smoke":
            C = lines(C, y - y.mean(), .008) * .78
        if mt == "trough":  # wood, painted over and worn
            C = mix(C, (120, 92, 62), ((np.sin(x * 9) * np.sin(x * 23 + 1) > .45) & (e < .03)) * .7)
            C = lines(C, (x + .4) % .62 - .31, .010)
        if mt == "box" and abs(ny) < .7:
            C = lines(C, y - y.max() + .035, .008)
        if mt == "spring":
            C = C * .72
            if flank:
                C = lines(C, e - .006, .006)
        if note == "Coil springs" and not face:
            C = mix(C, C * .45, (np.abs((y / .055) % 1 - .5) < .2) * .8)
        if mt == "visor" and not top and ny > -.5:
            C = mix(C, C * 1.15, (e < .014) * .8)
            wide = x if flank else z
            if note != "Pistol ports in the turret rear":
                C = mix(C, (22, 22, 24), ((np.abs(y - y.mean()) < .010) & (np.abs(wide - wide.mean()) < .34 * np.ptp(wide))) * .95)
        if mt == "launcher":
            C = mix(C, (20, 20, 20), ((r < .036) & face & (nx > 0)) * 1.)
        # ---------------- turret
        if getattr(p, "tw", 0):
            if top:
                C = C * (1 - .25 * np.clip((.45 - np.hypot(x - cx, z - cz)) / .06, 0, 1))[..., None]
                C = lines(C, x - .40, .009)
                C = bolts(C, z, x - 1.05, .22, 0, .011)
                C = bolts(C, x - .1, az - (.62 - np.clip(x - .4, 0, 1) * .06), .22, 0, .011)
            elif nx > .5:
                C = bolts(C, az - .58, y - 1.70, 9., .13, .013)
            else:
                C = C * (1 - .2 * np.clip((1.66 - y) / .08, 0, 1))[..., None]
                if flank:
                    C = bolts(C, x + .05, y - 2.095 + np.clip(x - .38, 0, 1) * .119, .17, 0, .010)
        if note == "Side doors" and abs(ny) < .8:
            C = mix(C, C * 1.16, (e < .016) * .8)
            C = lines(C, e - .035, .007, .35)
            C = bolts(C, x - x.mean(), y - 1.90, max(np.ptp(x) * .78, .05), .28, .012)
        if mt == "drumcupola" and abs(ny) < .7:
            a = (np.degrees(np.arctan2(z - cz, x - cx)) + 22.5) % 45 - 22.5
            C = mix(C, (20, 20, 22), ((np.abs(a) < 12) & (np.abs(y - 2.37) < .014)) * 1.)
            C = lines(C, y - 2.24, .009)
            C = bolts(C, a / 57.3 * .335, y - 2.43, 9., 0, .011)
        if mt == "cupola" and abs(ny) < .7:
            C = lines(C, y - yc + .065, .009)
        if mt == "periscope" and abs(ny) < .5 and N @ np.array((M.mean((0, 1)) - A(cx, 0, cz)) * A(1, 0, 1)) > .2:
            C = mix(C, (22, 28, 34), ((e > .018) & (np.abs(y - yc) < .030)) * 1.)
            C = mix(C, (92, 112, 124), ((e > .018) & (y > yc + .005) & (y < yc + .024)) * .55)
        if mt == "lid" and top:
            C = lines(C, z - cz, .011)
        if mt == "leaf" and flank:
            C = lines(C, e - .03, .008)
        if mt == "holed" and top:  # lightening holes of the brackets
            C = mix(C, (26, 25, 24), ((np.abs((z / .24) % 1 - .5) < .34) & (e > .04)) * .9)
        if note == "Ventilator" and face:
            C = mix(C, C * .45, ((np.abs(np.sin(th * 4)) < .35) & (r > .05) & (r < .11)) * .8)
        if mt == "mantlet" and not oldest and kind != "k" and nx > .3:
            C = bolts(C, az - .55, y - 1.86, 9., .20, .014)
        if note == "Housing of the recoil brakes" and nx > .7:
            C = bolts(C, z + .02, y - TY, .22, .18, .013)
        if note == "Plate of the coaxial MGs" and nx > .6:
            C = lines(C, e - .015, .008)
        if mt == "barrel" and nx > .8 and abs(x.mean() - v.muzzle) < .02:  # the muzzle
            C = mix(C, (14, 14, 14), (r < (.040 if kind == "n" else .027)) * 1.)
        # ---------------- skirts
        if mt == "skirt" and flank:
            C = bolts(C, x - .20, y - 1.555, .48, 0, .016)
            if p.plate == 2:
                C = cross(C, x + .27, y - 1.16, .13)
        if mt == "tskirt" and abs(ny) < .5:
            q = p.side_
            if nz * q > .15 or nx < -.5:
                C = bolts(C, x - .1, y - 2.07, .30, 0, .013)
                door = np.abs(x - .03)
                C = lines(C, np.where(x < .40, door - .27, 9.), .009)
                C = lines(C, np.where(door < .27, door, 9.), .008)
                C = mix(C, C * .6, ((np.abs(door - .05) < .012) & (np.abs(y - 1.90) < .05)) * .9)
                C = number(C, text, fill, outline, q * (x - .66), y - 1.895, .42)
                if x.mean() < -.9:
                    C = number(C, text, fill, outline, z, y - 1.895, .42)
        # ---------------- marks on the turret
        if flank and (getattr(p, "tw", 0) or note == "Side doors"):
            if later and kind != "k":
                C = number(C, text, fill, outline, s * (x - .62), y - 1.875, .36)
            elif oldest or kind in "efg":  # without a stowage bin the number stands on the doors
                C = number(C, text, fill, outline, s * (x - .02), y - 1.785, .30)
        if mt == "bin" and abs(ny) < .7:
            if flank:
                C = number(C, text, fill, outline, s * (x + (1.14 if kind == "k" else .79)), y - 1.94, .28 if kind == "k" else .38)
            elif nx < -.5 and abs(nz) < .45:
                C = number(C, text, fill, outline, z - cz, y - 1.94, .40)
        # ---------------- wheels: openings of the discs
        if r is not None and face and mt == "sprocket8":
            a = (th / (2 * np.pi) * 8) % 1 - .5
            d = np.hypot(a * 2 * np.pi / 8 * .225, r - .225)
            C = mix(C, (28, 25, 22), (d < .042) * .92)
            C = mix(C, C * 1.15, (np.abs(d - .050) < .006) * .7)
        if r is not None and face and mt == "idler":
            a = np.abs((th / (2 * np.pi) * 8) % 1 - .5)
            C = mix(C, (30, 27, 24), ((r > .19) & (r < .30) & (a < .24)) * .92)
            C = mix(C, C * 1.15, (np.abs(r - .31) < .008) * .7)
            C = mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * .5)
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
