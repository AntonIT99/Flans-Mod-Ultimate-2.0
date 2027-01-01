"""Paint of the Panzer II: the painter of the Panzer IV Ausf. H for weather, tracks and tools, with the plates, wheels and marks of the Panzer II on top."""
import importlib.util
from pathlib import Path

import numpy as np

from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import CX, CZ, G, HW, TZ0, U, build  # of this folder; the painter of the H takes its positions from it
from vehicle_kit import fbm, pack, paint

spec = importlib.util.spec_from_file_location("panzer_iv_h_paint", Path(__file__).resolve().parents[1] / "panzer_iv_ausf_h/paint.py")
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)
W = 512  # texture width in units
PX = .0162  # a texture pixel in metres
RED, WHITE, BLACK, YELLOW = h.RED, h.WHITE, h.BLACK, (196, 164, 70)
EARTH, SAND, MUD, DUST = (112, 100, 82), (190, 164, 116), (104, 94, 80), (150, 128, 94)

# scheme: state of the tank, None where there is only one, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "a": {
        "brown": (None, "141", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "223", WHITE, None, EARTH, .42, "grey", False),
    },
    "b": {
        "grey": (None, "113", WHITE, None, EARTH, .45, "grey", False),
        "brown": (None, "612", WHITE, None, EARTH, .42, "grey_brown", False),
        "winter": (None, "224", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "c": {
        "grey": (None, "122", RED, WHITE, EARTH, .45, "grey", False),
        "desert": (None, "514", RED, WHITE, SAND, .55, "africa41", False),
        "winter": (None, "631", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "d": {
        "brown": (None, "343", WHITE, None, EARTH, .42, "grey_brown", False),
        "grey": (None, "112", WHITE, None, EARTH, .42, "grey", False),
    },
    "e": {
        "grey": (None, None, WHITE, None, EARTH, .30, "grey", False),
        "brown": (None, None, WHITE, None, EARTH, .30, "grey_brown", False),
    },
    "f": {
        "grey": (None, "214", WHITE, None, EARTH, .45, "grey", False),
        "desert": (None, "823", BLACK, WHITE, SAND, .55, "africa42", False),
        "winter": (None, "115", RED, WHITE, MUD, .40, "grey_winter", False),
        "stripes": (None, "633", RED, WHITE, DUST, .42, "stripes", False),
    },
}
SHIFT = dict(zip("abcdefghjlm", (5.3, 9.1, 13.7, 21.3, 26.9, 33.1, 2.9, 7.3, 18.1, 40.7, 11.3)))  # another part of the pattern for every version


def frame(axis):
    u = np.cross(axis, (0, 1, 0.) if abs(axis[1]) < .9 else (1, 0, 0.))
    u /= np.linalg.norm(u)
    return u, np.cross(u, axis)


def openings(r, th, n, r0, r1, share):
    """True in the gaps between n spokes."""
    return (r > r0) & (r < r1) & (np.abs(((th / (2 * np.pi) * n) % 1) - .5) < share / 2)


def painter(v, name):
    """Colour for the parts of version v."""
    kind, schemes = v.kind, SCHEMES[v.kind]
    base = h.fn(name, schemes, SHIFT[kind])
    text, fill, outline = schemes[name][1:4]
    white = schemes[name][6].endswith("winter")
    poland = kind in "ad" and name == "brown"

    def colour(p, X, N, e):
        C = base(p, X, N, np.full(e.shape, 99.) if getattr(p, "join", 0) else e)
        if p.sec == "fancyTrackModel":
            return C
        M, e, mt = X / U - A(0, G / U, 0), e / U, p.mat
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        top, s = ny > .7, 1 if nz > 0 else -1
        r = th = None
        flat = False
        if hasattr(p, "cen"):
            q = (X - p.cen) @ np.column_stack(frame(p.axis)) / U
            r, th, flat = np.hypot(q[..., 0], q[..., 1]), np.arctan2(q[..., 1], q[..., 0]), abs(N @ p.axis) > .7
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        rubber = np.ones(C.shape) * A(58, 56, 54) * (.92 + .16 * fbm(X, .7) + .12 * grain)[..., None]
        iron = np.ones(C.shape) * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
        gap = A(28, 25, 23)
        # ---------------- running gear
        if mt == "road":  # dished disc with a rubber tyre
            if not flat:
                return rubber
            C = C * (.80 + .20 * np.clip((r - .09) / .10, 0, 1))[..., None]
            C = mix(C, C * 1.2, (np.abs(r - .205) < .010) * .9)
            C = mix(C, C * .45, (np.abs(r - .224) < .009) * 1.)
            C = bolts(C, th * .130, r - .130, .130 * 2 * np.pi / 8, 0, .011)
            C = mix(C, rubber, (r > .232) * 1.)
            return mix(C, rubber * .72, (np.abs(r - .252) < .006) * .8)
        if mt in ("star", "disc"):  # the big wheels of the cavalry tanks
            if not flat:
                return rubber
            C = C * (.74 + .26 * np.clip((r - .09) / .15, 0, 1))[..., None]
            C = mix(C, C * 1.2, (np.abs(r - .262) < .009) * .9)
            C = mix(C, C * .45, (np.abs(r - .280) < .009) * 1.)
            if mt == "disc":
                C = bolts(C, th * .135, r - .135, .135 * 2 * np.pi / 6, 0, .012)
                C = mix(C, C * .6, (np.abs(r - .175) < .007) * .7)
            C = mix(C, rubber, (r > .290) * 1.)
            return mix(C, rubber * .72, (np.abs(r - .322) < .006) * .8)
        if mt == "drive2":  # open wheel with thin spokes, teeth on the one of the D, rollers on that of the E
            n, rim = (22, p.rad / U) if kind == "d" else (16, p.rad / U)
            tooth = np.abs(((th / (2 * np.pi) * n) % 1) - .5) >= .25
            if not flat:
                return mix(np.ones(C.shape) * A(66, 62, 58), gap, ~tooth * .9)
            C = mix(C, gap, ((r > rim - .05) & ~tooth) * .92)
            C = mix(C, iron, ((r > rim - .05) & tooth) * .6)
            C = mix(C, C * .5, (np.abs(r - rim + .058) < .008) * .9)
            return mix(C, C * .30, openings(r, th, 12, .165, .300, .70) * .96)
        if mt in ("roadhub", "drivehub") and flat:
            C = bolts(C, th * .05, r - .05, .05 * 2 * np.pi / 6, 0, .010)
            return mix(C, C * .55, (r < .018) * 1.)
        if mt == "return":
            if not flat:
                return rubber
            C = mix(C, rubber, (r > .078) * 1.)
            return mix(C, C * .5, (np.abs(r - .032) < .008) * .9)
        if mt == "drive":
            rim = p.rad / U
            tooth = np.abs(((th / (2 * np.pi) * 26) % 1) - .5) >= .25
            if not flat:
                return mix(np.ones(C.shape) * A(66, 62, 58), gap, ~tooth * .9)
            C = mix(C, gap, ((r > rim - .055) & ~tooth) * .92)
            C = mix(C, iron, ((r > rim - .055) & tooth) * .6)
            C = mix(C, C * .5, (np.abs(r - rim + .066) < .008) * .9)
            C = bolts(C, th * (rim - .095), r - rim + .095, (rim - .095) * 2 * np.pi / 14, 0, .012)
            return C * (.84 + .16 * np.clip((r - .18) / .08, 0, 1))[..., None]
        if mt == "spoked":  # sheet with narrow ribs
            if not flat:
                return iron * .75
            C = mix(C, C * .36, openings(r, th, 16, .11, .245, .34) * .95)
            C = mix(C, C * 1.2, (np.abs(r - .258) < .009) * .9)
            return mix(C, iron, (r > .280) * .5)
        if mt == "cone":
            if not flat:
                return iron * .75 if p.rad > .28 * U else C
            C = mix(C, iron, (r > .280) * .5)
            return mix(C, C * .5, (np.abs(r - .262) < .008) * .9)
        if mt == "spring":  # leaves
            return lines(C * .82, (np.abs((y + .16 * x) / .03) % 1 - .5) * .03, .007) if abs(nz) > .7 else C * .8
        # ---------------- hull
        if mt == "hull":
            if abs(nz) > .7:
                return bolts(C, x, y - 1.10, .18, 0, .012) * .62
            if nx < -.5:
                C = lines(C, np.abs(z) - HW + .02, .009)
                C = bolts(C, z, y - 1.10, .22, 0, .013)
                C = bolts(C, np.abs(z) - HW + .05, y - .62, 9., .15, .013)
        if mt in ("nose", "round", "applique"):
            if abs(nz) > .7:
                C = C * .62
            elif ny > .5:
                C = bolts(C, np.abs(z) - HW + .035, x - .1, 9., .16, .012)
                C = lines(C, np.where(np.abs(np.abs(z) - .62) < 2, np.abs(z) - HW + .008, 9.), .008)
            elif mt == "applique":
                C = bolts(C, np.abs(z) - .68, y - .62, 9., .20, .016)
        if mt == "nose2":
            if abs(nz) > .7:
                C = C * .62
            elif nx > .5:
                C = bolts(C, np.abs(z) - HW + .0, y - .56, 9., .14, .016)
                C = lines(C, np.abs(z) - HW + .05, .008, .3)
                C = lines(C, y - .955, .008)
            elif ny > .5:
                C = bolts(C, np.abs(z) - .765, x - .06, 9., .17, .012)
        if mt == "addplate":
            C = lines(C, np.where(e > PX, e - PX * 1.4, 9.), .006, .3)
            if nx > .5:
                C = bolts(C, z - .03, y - y.mean(), .22, 0, .014)
        if mt == "super":
            if top:
                C = lines(C, x + .675, .008)
                C = bolts(C, x, np.abs(z) - HW + .03, .2, 0, .011) if kind in "abc" else C
                C = bolts(C, x, np.abs(z) - .96, .2, 0, .011) if kind in "de" and x.mean() < .5 else C
                C = C * (1 - .32 * np.clip((.80 - np.hypot(x - .30, z - TZ0)) / .08, 0, 1))[..., None]
            elif max(abs(nx), abs(nz)) > .5:
                wide = z if abs(nx) > abs(nz) else x
                C = bolts(C, wide - .07, y - 1.452, .19, 0, .011)
                C = C * (1 - .24 * np.clip((1.20 - y) / .05, 0, 1))[..., None]
                C = mix(C, C * 1.16, (np.abs(y - 1.473) < .007) * .8)
                if kind in "de":
                    if kind == "d" and abs(nz) > .99:
                        C = cross(C, x + .46, y - 1.395, .075)
                elif s < 0 and abs(nz) > .7 and y.mean() > 1:
                    C = cross(C, x + .555, y - 1.315, .085)
                elif s > 0 and abs(nz) > .7 and kind not in "cf":
                    C = cross(C, x + .50, y - 1.335, .085)
        if mt == "deck":
            if top:
                C = lines(C, x + .71, .009)
                C = lines(C, np.abs(z - .34) - .385, .008)
                C = bolts(C, x, np.abs(z - .34) - .400, .2, 0, .011)
            elif nx > -.5:
                C = bolts(C, x, y - 1.18, .2, 0, .011)
        if mt == "deck2":
            if top:
                C = lines(C, np.abs(z) - .705, .008)
                C = bolts(C, x, np.abs(z) - .725, .2, 0, .010)
                C = lines(C, x + .745, .009)
            elif abs(nz) > .7:
                C = bolts(C, x, y - 1.175, .2, 0, .011)
        if mt in ("hatch2", "hatch3") and top:
            C = lines(C, e - .022, .008)
            C = bolts(C, x - x.mean(), z - z.mean(), .9 * np.ptp(x) / 2, .84 * np.ptp(z), .013)
        if mt == "slots" and top:
            C = mix(C, (26, 25, 24), ((np.abs(((x + 1.25) / .075) % 1 - .5) < .24) & (e > .05)) * .9)
            C = lines(C, e - .030, .007)
        if mt in ("visor", "cover"):
            C = mix(C, C * 1.16, (e < .016) * .8)
            C = lines(C, e - .024, .006, .35)
            if mt == "visor" and max(abs(nx), abs(nz)) > .6:
                wide = z if abs(nx) > abs(nz) else x
                C = bolts(C, wide - wide.mean(), y - y.mean(), .74 * np.ptp(wide), .70 * np.ptp(y), .011)
        if mt == "slit":
            C = mix(C, C * 1.15, (e < .012) * .8)
            if max(abs(nx), abs(nz)) > .6:
                wide = z if abs(nx) > abs(nz) else x
                C = mix(C, (20, 20, 22), ((np.abs(y - y.mean()) < .009) & (np.abs(wide - wide.mean()) < .40 * np.ptp(wide))) * .95)
        if mt == "deflector":
            C = bolts(C, x + .9 * z, 0 * x, .28, 0, .011) if top else C * .9
        # ---------------- turret
        if mt == "turret":
            if top:
                C = lines(C, x - .505, .008) if x.mean() < .6 else C
                C = C * (1 - .25 * np.clip((.37 - np.hypot(x - CX, z - CZ)) / .05, 0, 1))[..., None]
            elif abs(ny) < .75:
                C = C * (1 - .24 * np.clip((1.53 - y) / .05, 0, 1))[..., None]
                C = lines(C, y - 1.652, .007, .35)
                C = mix(C, C * 1.18, (np.abs(y - 1.985) < .009) * .8)
                if text and abs(nz) > .6:
                    C = number(C, text, fill, outline, s * (x - .355), y - 1.815, .40)
        if mt == "periscopes" and not flat:
            a = (np.degrees(np.arctan2(z - CZ, x - CX)) + 22.5) % 45 - 22.5
            C = mix(C, (20, 24, 28), ((np.abs(a) < 13) & (np.abs(y - 2.055) < .018)) * 1.)
            C = mix(C, (92, 112, 124), ((np.abs(a) < 12) & (np.abs(y - 2.062) < .006)) * .5)
        if mt == "brim" and flat:
            C = mix(C, C * 1.15, (np.abs(r - .325) < .010) * .8)
        if mt == "lid2" and flat:
            C = lines(C, r - .175, .009)
            C = bolts(C, th * .190, r - .190, .190 * 2 * np.pi / 6, 0, .010)
            C = lines(C, r - .05, .008)
        if mt in ("leaf2", "frame") and top:
            C = lines(C, e - .024, .007)
        if mt == "mantlet2":
            C = C * (.95 + .14 * (fbm(X, 1.3) - .5))[..., None]
            C = lines(C, np.abs(z - TZ0) - .33, .008) if kind in "abcdef" else C
            if nx > .3:
                C = bolts(C, z - TZ0 - .05, y - y.mean(), .20, 0, .012) if abs(ny) < .5 else C
        if mt == "muzzle2" and flat and nx > .8:
            C = mix(C, (14, 14, 14), (r < .017) * 1.)
        if mt == "barrel2" and not flat:
            C = mix(C, C * .62, (np.abs(x - x.min() - .03) < .010) * .9)
        # ---------------- boxes and tools
        if mt == "bin2":
            C = lines(C, np.where(e > PX, e - .030, 9.), .006, .25)
            if abs(nz) > .7:
                C = bolts(C, x - x.mean(), y - y.max() + .05, .42, 0, .016)
                if p.note == "Stowage box" and s > 0:
                    C = cross(C, x - .30, y - 1.31, .10)
        if mt == "binlid2" and top:
            C = lines(C, e - .03, .007)
        if mt == "trough":  # wood, painted over and worn
            C = mix(C, (120, 92, 62), ((np.sin(x * 9) * np.sin(x * 23 + 1) > .45) & (e < .03)) * .7)
            C = lines(C, (x + .4) % .62 - .31, .010)
        if mt == "extinguisher" and r is not None and not flat:
            C = lines(C, np.abs(x + 1.435) - .10, .009)
        if mt == "lamp2" and nx < -.5:
            C = mix(C, (120, 34, 30), ((np.abs(y - y.mean()) < .018) & (np.abs(z - z.mean()) < .06)) * .9)
        if mt == "smoke2":
            C = lines(C, (z + .62) % .096 - .048, .008) * .85
        if poland and (mt == "super") and abs(nz) > .7:  # plain white cross of September 1939
            X0, Y0, a = (.46, 1.395, .075) if kind == "d" else (.555, 1.315, .10) if s < 0 else (.50, 1.335, .10)
            u, w = np.abs(x + X0), np.abs(y - Y0)
            C = mix(C, WHITE, (((u < .035) & (w < a)) | ((w < .035) & (u < a))) * (.95 if kind == "a" or abs(nz) > .99 else 0))
        return C

    return colour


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
