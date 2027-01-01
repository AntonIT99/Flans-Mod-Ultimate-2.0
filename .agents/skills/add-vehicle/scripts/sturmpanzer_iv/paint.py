"""Paint of the Sturmpanzer IV: the painter of the Panzer IV Ausf. H for hull and running gear, that of the StuG III for the cupola, and schemes of 1943 to 1945."""
import copy
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

import model as own
from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import FIRST, FOURTH, FY, G, GUN, LAST, SECOND, THIRD, U, build, front, half, rear, roof
from vehicle_kit import fbm, pack, paint


def painter(folder, model):
    """The painter of another vehicle. It takes its positions from the given model."""
    sys.modules["model"] = model
    spec = importlib.util.spec_from_file_location(folder + "_paint", Path(__file__).resolve().parents[1] / folder / "paint.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    sys.modules["model"] = own
    return module


h = painter("panzer_iv_ausf_h", own)
g = own.load("stug_iii_parts", "stug_iii")
iii = painter("stug_iii", g)
W = 512  # texture width in units
DUST, EARTH, MUD = (150, 128, 94), (146, 126, 96), (104, 94, 80)
RED, WHITE, BLACK, GREEN = h.RED, h.WHITE, h.BLACK, (58, 78, 52)
# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "early": {
        "kursk": (FIRST, "11", None, WHITE, DUST, .50, "yellow", False),  # Sturmpanzer-Abteilung 216 at Kursk, July 1943
        "first_squiggles": (FIRST, "3", WHITE, None, DUST, .46, "net", False),  # the same battalion
        "first_winter": (FIRST, "12", RED, WHITE, MUD, .42, "winter", False),
        "italy": (SECOND, "27", WHITE, None, DUST, .48, "patches", True),  # the battalion at Anzio, 1944
        "third_stripes": (THIRD, None, None, None, EARTH, .42, "stripes", True),  # Sturmpanzer-Abteilung 217 in Normandy, August 1944
    },
    "late": {
        "ambush": (FOURTH, None, None, None, EARTH, .42, "ambush", True),  # Sturmpanzer-Abteilung 217, autumn 1944
        "stripes": (FOURTH, None, None, None, DUST, .46, "stripes", True),  # Sturmpanzer-Kompanie 218 in Warsaw, August 1944
        "last_patches": (LAST, "110", BLACK, WHITE, MUD, .42, "patches", False),  # Sturmpanzer-Abteilung 219 in Hungary, 1945
        "last_green": (LAST, "222", WHITE, None, EARTH, .42, "green", False),
    },
}
PATTERN = {"early": 11.3, "late": 24.9}  # part of the camouflage pattern
COATED = {"Fighting compartment", "Driver's box", "Bulge of the rear hatch", "Housing on the engine deck"}
OFFSET = A(-.28 - g.CX, .435, -.53 - g.CZ)  # from the cupola of the StuG III to that of the last series
CAST = {"ball", "sleeve", "ring"}
iii.cross = iii.number = lambda C, *_: C


def painter_of(v, name):
    state, text, fill, outline, dust, amount, kind, paste = SCHEMES[v.kind][name]
    early, white = v.kind == "early", kind.endswith("winter")
    hull = h.fn(name, SCHEMES[v.kind], PATTERN[v.kind], 7 if state != LAST else 12)
    iii.SCHEMES["g"] = {k: (*s[:7], False) for k, s in SCHEMES[v.kind].items()}
    iii.SHIFT["g"] = PATTERN[v.kind] + OFFSET
    upper = iii.painter(SimpleNamespace(kind="g", cupola=(g.CX, g.CZ), states=v.states, gun_z=g.GZ, muzzle=9.), name)
    # marks on the sides: middle of the cross and of the number behind it
    mark = (.02, 2.14) if early else (-.10, 2.05)

    def colour(p, X, N, e):
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note, s = p.mat, p.note, 1 if nz > 0 else -1
        r = th = V = None
        flat = False
        if hasattr(p, "cen"):
            r, th, V, flat = disc(p, X, N)
        if getattr(p, "of_iii", 0):
            q = copy.copy(p)
            q.P = p.P - OFFSET * U
            if hasattr(p, "cen"):
                q.cen = p.cen - OFFSET * U
            return upper(q, X - OFFSET * U, N, e)
        q = copy.copy(p)
        if mt == "skirt":
            q.plate = 9  # the marks are on the fighting compartment, above the skirts
        C = hull(q, X, N, e)
        e = e / U
        if paste and note in COATED and abs(ny) < .75:
            C = h.zimmerit(C, X, N)
        if note == "Fighting compartment":
            if ny > .8:  # roof, held by bolts at its edges
                C = lines(C, np.abs(z) - half(v.kind, roof(v.kind, x)) + .05, .010)
                C = bolts(C, x - .05, np.abs(z) - half(v.kind, roof(v.kind, x)) + .10, .26, 0, .012)
                C = C * (1 - .22 * np.clip((.55 - np.hypot(x - GUN[0] + .30, z - GUN[2])) / .15, 0, 1))[..., None]
            elif abs(nz) > .7 and not getattr(p, "nose", 0):
                C = C * (1 - .20 * np.clip((FY + .08 - y) / .08, 0, 1))[..., None]
                C = lines(C, x - rear(v.kind, 1.60) - .05 + (y - 1.60) * (.3 if not early else 0), .009, .4)
                if early:
                    C = lines(C, y - 1.97, .010, .7)
                C = cross(C, x - mark[0], y - mark[1], .11)
                if text:
                    C = number(C, text, fill, outline, s * (x - mark[0] - .38), y - mark[1], .42)
            elif nx > .3 and abs(nz) < .3:  # front plate, interlocked with the sides
                edge = .92 if early else half("late", y)
                C = lines(C, np.abs(z) - edge + .05, .010)
                C = mix(C, C * .62, (np.abs(np.abs(z) - edge + .025) < .03) * (np.abs((y / .17) % 1 - .5) < .05) * .8)
                C = C * (1 - .28 * np.clip((.50 - np.hypot((y - GUN[1]) * 1.25, z - GUN[2])) / .1, 0, 1))[..., None]
                C = C * (1 - .25 * np.clip((FY + .07 - y) / .07, 0, 1))[..., None]
            elif nx < -.3:
                C = lines(C, np.abs(z) - half(v.kind, y) + .05, .010)
                C = bolts(C, z, y - 1.68, .24, 0, .012)
        if note == "Casting of the machine gun" and nx > .3:
            C = C * (1 - .25 * np.clip((.24 - np.hypot(y - 2.10, z + .66)) / .06, 0, 1))[..., None]
        if note == "Strip below the machine gun":
            C = bolts(C, z + .72, y - 1.915, .19, 0, .013)
        if mt in CAST:
            C = C * (.95 + .14 * (fbm(X + 3, 1.3) - .5))[..., None]
            C = C * (1 - .16 * np.clip((GUN[1] - .12 - y) / .15, 0, 1))[..., None]
        if mt == "ring" and flat:
            C = bolts(C, th * .385, r - .385, .385 * 2 * np.pi / 12, 0, .014)
        if mt == "sleeve" and flat and nx > .5:
            C = mix(C, C * .45, (r < .130) * 1.)
        if mt == "howitzer":
            C = C * (1 - .12 * np.clip((GUN[1] - .03 - y) / .1, 0, 1))[..., None]
            if flat and nx > .5:
                C = mix(C, (18, 18, 18), (r < .072) * 1.)
                C = mix(C, (110, 106, 98), (np.abs(r - .080) < .008) * .8)
                for a in range(0, 180, 30):  # rifling
                    d = np.radians(a)
                    C = mix(C, (70, 68, 64), ((np.abs(np.sin(th - d)) < .12) & (r > .055) & (r < .072)) * .7)
            elif not flat:
                C = mix(C, A(52, 46, 42), np.clip((x - v.muzzle + .16) / .16, 0, 1) * .55)
        if mt == "leafhatch":
            C = lines(C, e - .022, .008)
            C = bolts(C, x - x.mean(), z - z.mean(), .30, .42, .012) if ny > .7 else C
        if mt == "slide" and ny > .7:
            C = lines(C, e - .014, .007)
            C = mix(C, (22, 22, 24), ((np.abs(z - (-.30 if early else -.22)) < .085) & (np.abs(x - .70) < .16)) * .9)
        if mt == "visor" and nx > .3 and ny < .9:
            C = mix(C, (20, 21, 23), ((np.abs(y - 1.495) < .016) & (np.abs(np.abs(z + .34) - .11) < .075)) * .95)
        if mt == "scope" and nx > .5:
            C = mix(C, (22, 28, 34), ((e > .016) & (y > 1.60)) * 1.)
            C = mix(C, (92, 112, 124), ((e > .016) & (y > 1.63) & (y < 1.645)) * .55)
        if mt == "periscope" and note == "Gun sight":
            C = hull(SimpleNamespace(**{**p.__dict__, "mat": "cast"}), X, N, e * U)
            if nx > .5:
                C = mix(C, (30, 38, 46), (e > .016) * .95)
        if note == "Cover of the fan" and flat:
            C = lines(C, r - .05, .008)
        if mt in ("steeltyre", "steeldrum", "steelroller"):
            steel = np.ones(X.shape) * A(112, 106, 98) * (.84 + .3 * fbm(X, .7))[..., None]
            R = .121 if mt == "steelroller" else .235
            if flat:  # dished disc between steel rims, the rubber lies hidden inside
                C = C * (1 - .22 * np.clip(V[..., 1] / U / .18, -1, 1) * np.clip((r - .08) / .06, 0, 1))[..., None]
                if R > .2:
                    C = mix(C, C * 1.2, (np.abs(r - .196) < .009) * .9)
                    C = mix(C, C * .42, (np.abs(r - .182) < .008) * 1.)
                    C = mix(C, C * .78, ((r > .125) & (r < .176)) * .8)
                    C = bolts(C, th * .150, r - .150, .150 * 2 * np.pi / 10, 0, .011)
                C = mix(C, C * .5, (np.abs(r - R * .38) < .008) * 1.)
                C = bolts(C, th * .066, r - .066, .066 * 2 * np.pi / 6, 0, .010)
                C = mix(C, steel, (r > R - .020) * .85)
            else:
                C = steel
            C = C * (.62 if mt == "steeldrum" else 1.)
            C = mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .5, 0, 1) * amount)
        if mt in ("leafhatch", "slide", "cast") and not white:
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


h.RUNNING |= {"steeltyre", "steeldrum", "steelroller"}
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
    return paint(v.parts, W, v.height, painter_of(v, name), SCHEMES[kind][name][0])
