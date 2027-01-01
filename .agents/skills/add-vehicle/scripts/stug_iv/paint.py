"""Paint of the Sturmgeschuetz IV: the painter of the Pz.Kpfw. IV for hull and running gear, that of the StuG III for superstructure and gun, and the schemes of 1944 and 1945."""
import copy
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

import model as own
from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import EARLY, FIRST, G, LATE, MID, SHIFT, STATES, U, parts
from vehicle_kit import fbm, noise, paint


def painter(folder, model):
    """The painter of another vehicle. It takes its positions from the given model."""
    sys.modules["model"] = model
    spec = importlib.util.spec_from_file_location(folder + "_paint", Path(__file__).resolve().parents[1] / folder / "paint.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    sys.modules["model"] = own
    return module


h, iii = painter("panzer_iv_ausf_h", own), painter("stug_iii", own.g)
W, H = h.W, h.H
DUST, MUD = (146, 126, 96), (104, 94, 80)
# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage, Zimmerit (until September 1944)
SCHEMES = {
    "stripes": (EARLY, "4334", h.BLACK, h.WHITE, DUST, .42, "stripes", True),  # 17th SS division in Normandy, summer 1944
    "net": (EARLY, "310", h.BLACK, h.WHITE, DUST, .46, "net", True),  # Italy, 1944
    "first_yellow": (FIRST, "221", h.BLACK, h.WHITE, (150, 128, 94), .46, "yellow", True),
    "first_winter": (FIRST, "123", h.RED, h.WHITE, MUD, .42, "winter", True),
    "ambush": (MID, "115", h.BLACK, h.WHITE, DUST, .40, "ambush", False),
    "late_green": (LATE, "214", h.WHITE, None, DUST, .40, "green", False),
    "late_winter": (LATE, "332", h.RED, h.WHITE, MUD, .42, "winter", False),
}
PATTERN = 17.6  # part of the camouflage pattern
COATED = {"Superstructure", "Front plates", "Side armour in front", "Driver's box", "Plate below the gun", "Strips below the superstructure"}
OFFSET = A(*SHIFT)
# the StuG III as its painter sees it: the same pattern runs on over hull and superstructure, the Zimmerit is the ribbed one of Krupp, and the marks stand elsewhere
AS_III = SimpleNamespace(kind="g", cupola=(own.g.CX, own.g.CZ), states=STATES, gun_z=own.g.GZ, muzzle=own.muzzle - SHIFT[0])
iii.SCHEMES["g"] = {k: (*v[:7], False) for k, v in SCHEMES.items()}
iii.SHIFT["g"] = PATTERN + OFFSET
iii.cross = iii.number = lambda C, *_: C


def fn(name):
    state, text, fill, outline, dust, amount, kind, paste = SCHEMES[name]
    hull = h.fn(name, SCHEMES, PATTERN, 12 if state == LATE else 7)
    upper = iii.painter(AS_III, name)

    def colour(p, X, N, e):
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note, s = p.mat, p.note, 1 if nz > 0 else -1
        if getattr(p, "of_iii", 0):
            q = copy.copy(p)
            q.P = p.P - OFFSET * U
            if hasattr(p, "cen"):
                q.cen = p.cen - OFFSET * U
            if hasattr(p, "rims"):
                q.rims = p.rims
            C = upper(q, X - OFFSET * U, N, e)
        elif mt == "concrete":
            C = np.ones(X.shape) * A(146, 142, 132) * (.80 + .34 * fbm(X + 7, .7) + .10 * noise(X + 3, 2.1))[..., None]
            C = mix(C, C * .6, np.clip((noise(X + 41, .9) - .80) * 14, 0, 1))
            C = mix(C, A(206, 207, 202), (kind.endswith("winter")) * np.clip((fbm(X + 17, .3) - .30) * 4, 0, 1) * .85)
            return mix(C, dust, np.clip(fbm(X + 37, .22) * 1.6 - .6, 0, 1) * amount)
        else:
            q = copy.copy(p)
            if mt == "skirt":
                q.plate = 9  # the marks follow below
            C = hull(q, X, N, e)
        e = e / U
        if paste and note in COATED and abs(ny) < .7:
            C = h.zimmerit(C, X, N)
        if note == "Superstructure" and abs(nz) > .6:
            if s > 0 or state == LATE:  # the box of the spare wheels covers the left side
                C = cross(C, x - .34, y - 1.60, .10)
                C = number(C, text, fill, outline, s * (x + .22), y - 1.60, .36)
        if note == "Box of the spare wheels" and mt == "guard" and nz < -.6:
            C = cross(C, x - x.mean(), y - 1.345, .075)
        if note == "Driver's box":
            if ny > .7:
                C = bolts(C, x, np.abs(z + .59) - .315, .12, 0, .010)
            elif nx > .5:
                C = bolts(C, z + .59, y - 1.30, .20, 0, .012)
                C = lines(C, np.abs(z + .59) - .31, .008)
            elif abs(nz) > .7:
                C = bolts(C, x - 1.45, y - 1.53, .14, 0, .010)
        if mt == "scope" and nx > .5:
            C = mix(C, (22, 28, 34), ((e > .016) & (y > own.DY + .03)) * 1.)
            C = mix(C, (92, 112, 124), ((e > .016) & (y > own.DY + .05) & (y < own.DY + .065)) * .55)
        if note == "Plate below the gun" and nx > .5:
            C = bolts(C, z, y - 1.262, .14, 0, .010)
        if note == "Strips below the superstructure" and abs(nz) > .7:
            C = C * .86
        if mt == "skirt" and abs(nz) > .5:
            if p.plate == 1:
                C = cross(C, x + .86, y - 1.22, .13)
            if p.plate == 2:
                C = number(C, text, fill, outline, s * (x - .10), y - 1.22, .50)
        return C

    return colour


def skin(name):
    return paint(parts, W, H, fn(name), SCHEMES[name][0])
