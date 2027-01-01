"""Paint of the Sturmgeschuetz III: the painter of the Panzer III for hull, running gear and wear, the details of the superstructures, and the schemes of 1940 to 1945."""
import copy
import importlib.util
import sys
from pathlib import Path

import numpy as np

import model as own
from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import EARLY, G, LATE, SLOPED, SY, TROPICAL, TY, U, build
from vehicle_kit import fbm, noise, pack, paint


def painter_of_the_panzer_iii():
    """It takes its positions from the model of its own folder."""
    sys.modules["model"] = own.III
    spec = importlib.util.spec_from_file_location("panzer_iii_paint", Path(__file__).resolve().parents[1] / "panzer_iii/paint.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    sys.modules["model"] = own
    return module


III = painter_of_the_panzer_iii()
W = 512  # texture width in units
RED, WHITE, BLACK, YELLOW, EARTH, SAND, MUD, DUST = (getattr(III, k) for k in ("RED", "WHITE", "BLACK", "YELLOW", "EARTH", "SAND", "MUD", "DUST"))

# scheme: state of the vehicle, None where there is only one, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "a": {
        "grey": (None, "3", WHITE, None, EARTH, .42, "grey", False),
        "brown": (None, "11", WHITE, None, EARTH, .42, "grey_brown", False),
        "winter": (None, "3", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "b": {
        "grey": (None, "21", WHITE, None, EARTH, .45, "grey", False),
        "winter": (None, "13", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "c": {
        "grey": (None, "H", WHITE, None, EARTH, .45, "grey", False),
        "winter": (None, "32", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "d": {
        "grey": (None, "34", WHITE, None, EARTH, .45, "grey", False),
        "desert": (TROPICAL, None, WHITE, None, SAND, .55, "africa41", False),
        "winter": (None, "22", RED, WHITE, MUD, .40, "grey_winter", False),
    },
    "e": {
        "grey": (None, "24", WHITE, None, EARTH, .45, "grey", False),
        "winter": (None, "14", RED, WHITE, MUD, .40, "grey_winter", False),
        "yellow": (None, "31", BLACK, WHITE, DUST, .45, "yellow", False),
    },
    "f": {
        "grey": (EARLY, "16", WHITE, None, EARTH, .45, "grey", False),
        "grey_winter": (EARLY, "23", RED, WHITE, MUD, .40, "grey_winter", False),
        "late_grey": (LATE, "202", WHITE, None, EARTH, .45, "grey", False),
        "late_stripes": (LATE, "102", WHITE, None, DUST, .42, "green_stripes", False),
        "late_winter": (LATE, "274", RED, WHITE, MUD, .42, "winter", False),
    },
    "f8": {
        "grey": (None, "243", RED, WHITE, EARTH, .45, "grey", False),
        "winter": (None, "121", RED, WHITE, MUD, .42, "winter", False),
        "grey_winter": (None, "203", RED, WHITE, MUD, .40, "grey_winter", False),
        "stripes": (None, "34", BLACK, WHITE, DUST, .42, "stripes", False),
    },
    "g": {
        "yellow": (EARLY, "305", BLACK, WHITE, DUST, .45, "yellow", False),
        "stripes": (EARLY, "25", RED, WHITE, DUST, .42, "stripes", False),
        "grey_winter": (EARLY, "12", RED, WHITE, MUD, .40, "grey_winter", False),
        "late_patches": (LATE, "131", RED, WHITE, DUST, .42, "patches", True),
        "late_ambush": (LATE, "815", BLACK, WHITE, DUST, .40, "ambush", True),
        "late_winter": (LATE, "221", RED, WHITE, MUD, .42, "winter", True),
    },
    "h42": {
        "yellow": (EARLY, "114", RED, WHITE, DUST, .44, "yellow", False),
        "stripes": (EARLY, "207", BLACK, WHITE, DUST, .42, "stripes", False),
        "winter": (EARLY, "307", RED, WHITE, MUD, .42, "winter", False),
        "late_patches": (LATE, "231", BLACK, WHITE, DUST, .42, "patches", True),
        "late_ambush": (LATE, "313", RED, WHITE, DUST, .40, "ambush", True),
    },
}
SHIFT = {"a": 2.1, "b": 5.4, "c": 7.7, "d": 9.2, "e": 11.1, "f": 13.9, "f8": 15.6, "g": 12.3, "h42": 17.9}  # another part of the pattern for every version
LOW = {"Low superstructure", "Front plates, low", "Spaced plates", "Panniers", "Short mantlet", "Flange of the mantlet", "Raised roof plate"}
COATED = {"Superstructure", "Front plates", "Side armour in front", "Nose", "Lower hull", "Rear plate", "Engine compartment"}


def waffle(C, M, N):
    """Zimmerit in the squares that Alkett pressed into the paste, chipped here and there."""
    u, v = (M[..., 0] if abs(N[2]) > abs(N[0]) else M[..., 2]), M[..., 1]
    a, b = np.abs((u / .125) % 1 - .5), np.abs((v / .125) % 1 - .5)
    joint = np.maximum(a, b) > .42
    grain = np.where((np.floor(u * 64) + np.floor(v * 64)) % 2 == 0, 1.03, .97)
    chip = np.clip((noise(M * U + 83, .42) - .80) * 14, 0, 1)
    C = C * (np.where(joint, .78, grain) * (1 - chip) + chip)[..., None]
    return mix(C, C * .74 + A(24, 20, 15), chip * .8)


def low(C, p, text, fill, outline, M, N, e):
    """Seams, screws and markings of the superstructures of the Ausf. A to F/8."""
    note, mt = p.note, p.mat
    x, y, z = M[..., 0], M[..., 1], M[..., 2]
    nx, ny, nz = N
    az, top, s, flank = np.abs(z), ny > .7, 1 if nz > 0 else -1, abs(nz) > .6
    side = flank and note in ("Spaced plates", "Panniers")
    if side:
        C = cross(C, x - .78 if note == "Spaced plates" else x - .55 if p.P[:, 0].max() > 10 else 9., y - 1.57, .10)
        if text:
            C = number(C, text, fill, outline, s * (x - .08), y - 1.53, .30)
        C = mix(C, C * 1.12, (e < .012) * .7)
        C = C * (1 - .22 * np.clip((1.41 - y) / .07, 0, 1))[..., None]
    if note == "Spaced plates" and nx > .5:
        C = C * .96
    if note == "Panniers":
        C = lines(C, e - .022, .008, .35)
    if note == "Low superstructure":
        if top:
            C = lines(C, az - .925, .008)
            C = bolts(C, x + .1, az - .895, .18, 0, .011)
            C = lines(C, x - .14, .007, .5)
        elif nx < -.5:
            C = bolts(C, z, y - 1.70, .20, 0, .012)
        elif flank:
            C = bolts(C, x + .1, y - 1.775, .20, 0, .011)
    if note == "Front plates, low":
        if nx > .7:
            C = lines(C, e - .012, .008, .4)
            if N[0] > .7 and z.mean() < 0:  # holes of the driver's periscope above the visor
                for c in (-.56, -.64):
                    C = mix(C, (18, 18, 18), (np.hypot(z - c, y - 1.475) < .022) * 1.)
                    C = lines(C, np.hypot(z - c, y - 1.475) - .032, .008)
        elif mt == "steps" and ny > .5:
            C = mix(C, C * .55, ((((x - 1.05) / .075) % 1 < .16) & (az < .9)) * .9)
        elif ny > .5:
            C = bolts(C, x - 1.05, az - .905, .16, 0, .011)
    if mt == "welded":
        C = mix(C, C * .62, ((e > .004) & (e < .020)) * (.5 + .5 * noise(M * U + 31, 2.2)))
    if note in ("Gunner's hatch",) or note.endswith("roof hatch, closed") or note.endswith("roof hatch, open") and mt == "hatch":
        C = mix(C, C * 1.15, (e < .016) * .7)
        C = lines(C, e - .03, .008)
        if ny > .5:
            C = mix(C, C * .5, ((np.abs(z - z.mean()) < .05) & (np.abs(x - x.mean()) < .011)) * .9)
            if note == "Gunner's hatch":
                C = lines(C, x - x.mean(), .009)
    if note in ("Short mantlet", "Flange of the mantlet"):
        if nx > .7:
            C = bolts(C, np.abs(z - own.GZ) - .215, np.abs(y - SY) - .07, 9., 9., .014)
        elif ny > .7 and note == "Short mantlet":
            C = lines(C, x - 1.64, .008, .5)
    if note == "Raised roof plate" and top:
        C = bolts(C, x + .1, np.abs(z) - .295, .15, 0, .011)
    if mt == "canvas":
        C = mix(C, A(92, 90, 70) * (.86 + .28 * noise(M * U * A(.6, 1, 2) + 7, 1.1))[..., None], .92)
        C = C * (1 - .25 * (np.abs(((x + z * .4) / .17) % 1 - .5) < .06))[..., None]
    if mt == "strap":
        C = mix(C, (64, 46, 30), .9)
    return C


def painter(v, name):
    kind = v.kind
    text, fill, outline, dust, amount, _, paste = SCHEMES[kind][name][1:8]
    as_iii = copy.copy(v)
    as_iii.kind = as_iii.version = "stug " + kind
    as_iii.cupola = v.cupola or (9, 9)
    III.SCHEMES[as_iii.kind], III.SHIFT[as_iii.kind] = SCHEMES[kind], SHIFT[kind]
    base = III.painter(as_iii, name)
    cx, cz = as_iii.cupola

    def colour(p, X, N, e):
        q = copy.copy(p)
        mt, note = p.mat, p.note
        if note in ("Superstructure", "Side armour in front", "Front plates") or note in LOW:
            q.note = "Assault gun"
        if mt in ("cast", "mantlet", "saukopf", "periscope", "visor", "shield", "hatch", "lid"):
            q.mat = {"saukopf": "cast", "mantlet": "paint", "periscope": "cast", "shield": "paint", "hatch": "paint", "lid": "cast"}.get(mt, mt)
        if mt in ("steps", "welded"):
            q.mat = "paint"
        if mt == "skirt":
            q.plate = 9
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        if note == "Superstructure":  # its plates are larger than the boxes: no worn edges where two of these meet
            rims = [np.abs(x - p.rims[0]), np.abs(x - p.rims[1])] if abs(N[0]) < .7 else []
            rims += [np.abs(np.abs(z) - 1.145)] if abs(N[2]) < .6 else [np.abs(y - 1.83), np.abs(y - 1.31)]
            e = np.where(np.min(rims, 0) < .04, e, 9 * U)
        if note == "Low superstructure":
            rims = [np.abs(x - p.rims[1])] if abs(N[0]) < .7 else []
            rims += [np.abs(np.abs(z) - .945)] if abs(N[2]) < .6 else [np.abs(y - 1.82)]
            e = np.where(np.min(rims, 0) < .04, e, 9 * U)
        Y = X
        if mt == "skirt" and SCHEMES[kind][name][6] == "ambush":  # the dots are little spheres: move the thin plate into the middle of a layer, or it cuts none
            Y = X.copy()
            Y[..., 2] = ((np.floor((z + SHIFT[kind]) / .125) + .5) * .125 - SHIFT[kind]) * U
        C = base(q, Y, N, e)
        e = e / U
        nx, ny, nz = N
        az, top, s, flank = np.abs(z), ny > .7, 1 if nz > 0 else -1, abs(nz) > .6
        r = th = None
        if hasattr(p, "cen"):
            u, w = III.frame(p.axis)
            D = X / U - p.cen / U
            r, th, face = np.hypot(D @ u, D @ w), np.arctan2(D @ u, D @ w), abs(N @ p.axis) > .8
        if paste and abs(ny) < .7 and note in COATED and not (note == "Lower hull" and flank):
            C = waffle(C, M, N)
        # ---------------- superstructure
        if note == "Superstructure":
            if top:
                C = lines(C, az - 1.12, .009)
                C = bolts(C, x + .1, az - 1.09, .20, 0, .011)
                C = lines(C, x - .955, .008)
                C = C * (1 - .3 * np.clip((.46 - np.hypot(x - cx, z - cz)) / .07, 0, 1))[..., None]
            elif flank:
                if not (paste and v.states[0]):
                    C = bolts(C, x + .1, y - 1.79, .22, 0, .011)
                C = cross(C, x - .62, y - 1.57, .11)
                C = number(C, text, fill, outline, s * (x - .18), y - 1.57, .34)
                C = C * (1 - .22 * np.clip((1.40 - y) / .07, 0, 1))[..., None]
            elif nx < -.5:
                C = lines(C, az - 1.10, .009)
                C = bolts(C, z, y - 1.80, .22, 0, .012)
        if kind not in SLOPED:
            C = low(C, p, text, fill, outline, M, N, e)
        if note == "Flange of the superstructure" and kind in SLOPED:
            C = bolts(C, x, (az - 1.245) if top else (y - 1.33), .145, 0, .012)
        if note == "Front plates":
            if nx > .7:
                C = lines(C, e - .012, .008, .4)
            elif ny > .5:
                C = bolts(C, x - 1.05, az - .90, .16, 0, .011)
                C = lines(C, az - .935, .008)
        if note == "Side armour in front" and ny > .5:
            C = bolts(C, x - 1.05, az - 1.16 - (x - .98) * .1, .16, 0, .011)
        if note == "Cheeks beside the gun" and flank:
            C = C * .86
        # ---------------- roof
        if mt == "periscope":
            if note == "Sight":
                if nx > .5:
                    C = mix(C, (22, 28, 34), ((e > .016) & (y > 1.95)) * 1.)
                    C = mix(C, (92, 112, 124), ((e > .016) & (y > 1.985) & (y < 2.005)) * .55)
            elif abs(ny) < .5 and N @ np.array((M.mean((0, 1)) - A(cx, 0, cz)) * A(1, 0, 1)) > .2:
                C = mix(C, (22, 28, 34), ((e > .014) & (np.abs(y - y.mean()) < .022)) * 1.)
                C = mix(C, (92, 112, 124), ((e > .014) & (y > y.mean() + .004) & (y < y.mean() + .018)) * .55)
        if note == "Commander's cupola" and face and top:
            C = bolts(C, th * .345, r - .36, .345 * 2 * np.pi / 8, 0, .012)
        if note.startswith("Commander's hatch") and face:
            C = lines(C, r - .215, .010)
            C = lines(C, r - .07, .009)
            C = bolts(C, th * .24, r - .24, .24 * 2 * np.pi / 6, 0, .012)
        if note.startswith("Loader's hatch") and mt == "hatch":
            C = mix(C, C * 1.15, (e < .016) * .7)
            C = lines(C, e - .03, .008)
            if ny > .5:
                C = mix(C, C * .55, ((np.abs(z - .62) < .05) & (np.abs(np.abs(x - x.mean()) - .05) < .009)) * .9)
        if note == "Base of the remote MG" and face:
            C = bolts(C, th * .10, r - .10, .10 * 2 * np.pi / 8, 0, .011)
        if note == "Close defence weapon" and face:
            C = lines(C, r - .055, .009)
            C = bolts(C, th * .09, r - .09, .09 * 2 * np.pi / 6, 0, .010)
        if note == "Ventilator" and face:
            C = mix(C, C * .45, ((np.abs(np.sin(th * 4)) < .35) & (r > .05) & (r < .11)) * .8)
        if mt == "shield" and max(abs(nx), abs(nz)) > .5:
            C = mix(C, C * 1.15, (e < .014) * .7)
        # ---------------- gun
        if mt == "mantlet":
            C = mix(C, C * 1.16, (e < .014) * .8)
            C = lines(C, e - .03, .008, .35)
            if note == "Front plate of the mantlet" and nx > .7:
                C = bolts(C, z - v.gun_z, y - TY - .25, .22, .14, .014)
        if note == "Plate behind the mantlet" and nx > .5:
            C = bolts(C, np.abs(z - v.gun_z) - .31, y - TY - .13, 9., .17, .014)
        if mt == "saukopf":
            C = C * (.93 + .16 * (noise(X + 3, 1.3) - .5))[..., None]
            C = C * (1 - .18 * np.clip((1.45 - y) / .1, 0, 1))[..., None]
        if getattr(p, "slit", 0) and face and nx > .8:
            C = mix(C, (16, 16, 16), ((np.abs(y - 1.205) < .014) & (np.abs(az - .78) < .07)) * 1.)
            C = lines(C, r - .088, .009)
        if note == "Driving light" and r is not None and face and nx > .8:
            C = mix(C, (40, 40, 42), ((np.abs(y - 1.20) < .018) & (r < .06)) * 1.)
        # ---------------- skirts
        if mt == "skirt" and flank:
            if p.plate == 1:
                C = cross(C, x + .28, y - 1.28, .13)
            if p.plate == 2:
                C = number(C, text, fill, outline, s * (x - .72), y - 1.28, .48)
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
