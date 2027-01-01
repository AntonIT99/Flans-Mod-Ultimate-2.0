"""Paint of the StuIG 33B: the painter of the StuG III for hull and running gear, that of the open-mounted guns for the howitzer, and the plates of its own superstructure."""
import copy
import importlib.util
import sys
from pathlib import Path

import numpy as np

import model as own
from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import BALL, COVER, FY, G, HATCH, REAR, SLOT, TOP, U, build, front, half
from vehicle_kit import fbm, pack, paint
import gun_paint


def painter_of_the_stug():
    """It takes its positions from the model of its own folder."""
    sys.modules["model"] = own.STUG
    spec = importlib.util.spec_from_file_location("stug_iii_paint", Path(__file__).resolve().parents[1] / "stug_iii/paint.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    sys.modules["model"] = own
    return module


iii = painter_of_the_stug()
W = 512  # texture width in units
RED, WHITE, BLACK, EARTH, MUD, DUST = (getattr(iii, k) for k in ("RED", "WHITE", "BLACK", "EARTH", "MUD", "DUST"))
# scheme: state (only one), number, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "grey": (None, None, None, None, EARTH, .48, "grey", False),  # Stalingrad, November 1942
    "winter": (None, None, None, None, MUD, .40, "grey_winter", False),  # winter of 1942
    "stripes": (None, "G-2", RED, WHITE, DUST, .42, "stripes", False),  # as the vehicle in Kubinka is painted today, for Panzer-Regiment 201 in 1943
    "yellow": (None, None, None, None, DUST, .46, "yellow", False),  # spring 1943
}
HOWITZER = {"barrel", "cradle"}
CROSS = (.42, 1.87)  # middle of the cross on the sides


def painter_of(v, name):
    text, fill, outline = SCHEMES[name][1:4]
    iii.SCHEMES["33b"], iii.SHIFT["33b"] = SCHEMES, 31.7
    plain = dict(SCHEMES)
    plain[name] = (*SCHEMES[name][:6], SCHEMES[name][6].replace("grey_winter", "grey"), False)
    hull = iii.painter(v, name)
    iii.SCHEMES["33b"] = plain
    clean = iii.painter(v, name)
    gun = gun_paint.painter(v, hull, clean, (None, None, None, 0))

    def colour(p, X, N, e):
        mt, note = p.mat, p.note
        if mt in HOWITZER:
            return gun(p, X, N, e)
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        q = copy.copy(p)
        q.mat = {"strip": "paint", "plate": "paint", "ballplate": "paint", "stowage": "box", "stowagelid": "box", "scope": "cast", "glacis": "paint"}.get(mt, mt)
        E = e
        if note == "Box superstructure":  # its plates are larger than the boxes: no worn edges where two of these meet
            q.note = "Assault gun"
            rims = [np.abs(y - TOP), np.abs(np.abs(z) - half(y))] if abs(ny) < .6 else [np.abs(np.abs(z) - half(TOP)), np.abs(x - REAR), np.abs(x - front(TOP))]
            if abs(nz) > .6:
                rims = [np.abs(y - TOP), np.abs(x - REAR), np.abs(x - front(y))]
            E = np.where(np.min(rims, 0) < .04, np.minimum(e, np.min(rims, 0) * U), 9 * U)
        C = hull(q, X, N, E)
        e = e / U
        if note == "Box superstructure":
            if ny > .8:
                C = lines(C, np.abs(z) - half(TOP) + .035, .008)
                C = lines(C, x - .98, .008, .7)
                C = lines(C, x - .12, .008, .7)
                C = bolts(C, x + .1, np.abs(z) - half(TOP) + .075, .25, 0, .012)
                C = C * (1 - .22 * np.clip((.40 - np.hypot(x - COVER[0], z - COVER[1])) / .12, 0, 1))[..., None]
            elif abs(nz) > .7:
                s = 1 if nz > 0 else -1
                C = C * (1 - .24 * np.clip((FY + .08 - y) / .08, 0, 1))[..., None]
                C = lines(C, x - REAR - .035, .008, .5)
                C = lines(C, x - front(y) + .035, .008, .5)
                C = cross(C, x - CROSS[0], y - CROSS[1], .125)
                if text:
                    C = number(C, text, fill, outline, s * (x - CROSS[0]), y - CROSS[1] - .27, .30)
            elif nx > .5:  # the heads of the bolts that hold the outer plate
                row, col = (y - 1.42) / .27, np.abs(z - .085)
                C = bolts(C, z - .085, y - 1.42 - .27 * np.round(row), .30, 0, .019) if abs(ny) < .6 else C
                C = lines(C, np.abs(z) - half(y) + .05, .008, .5)
                C = C * (1 - .25 * np.clip((FY + .07 - y) / .07, 0, 1))[..., None]
                C = C * (1 - .18 * np.clip((.42 - col) / .06, 0, 1))[..., None]
            elif nx < -.5:
                C = lines(C, np.abs(z) - half(y) + .035, .008)
                C = bolts(C, z, y - 2.20, .24, 0, .012)
                C = C * (1 - .30 * np.clip((1.62 - y) / .10, 0, 1))[..., None]
        if mt == "strip":
            C = mix(C, C * 1.14, (e < .012) * .7)
            C = bolts(C, z - z.mean(), y - 1.33, 9., .105, .017) if nx > .5 else C
        if mt == "plate":
            C = mix(C, C * 1.14, (e < .012) * .6)
            if note == "Splash plate below the gun" and ny > .2:
                C = C * .92
        if mt == "ballplate" and nx > .5:
            C = mix(C, C * 1.14, (e < .012) * .7)
            d = np.hypot(y - BALL[1], z - BALL[2])
            C = C * (1 - .45 * np.clip((.115 - d) / .02, 0, 1))[..., None]
            if np.ptp(z) > .28:
                C = bolts(C, np.abs(z - BALL[2]) - .147, np.abs(y - BALL[1]) - .117, 9., 9., .012)
        if note == "Plate with the periscope holes" and nx > .5:
            for c in (-.57, -.67):
                d = np.hypot(z - c, y - 1.555)
                C = mix(C, (18, 18, 18), (d < .024) * 1.)
                C = lines(C, d - .035, .008)
        if mt == "glacis" and ny > .5:
            C = lines(C, np.abs(z) - .885, .008, .5)
            for a in (1.92, 2.36):
                C = bolts(C, z, x - a, .26, 0, .017)
        if note == "Covers of the air outlets" and ny > .5:
            C = lines(C, e - .018, .008, .5)
        if mt == "hatch" and abs(ny) > .5:
            C = lines(C, e - .030, .008)
            C = mix(C, C * .5, ((np.abs(z - HATCH[2] - .09) < .012) & (np.abs(x + .22) < .07)) * .9)
        if mt == "scope" and nx > .5:
            C = mix(C, (22, 28, 34), ((e > .016) & (y > TOP + .02)) * 1.)
            C = mix(C, (92, 112, 124), ((e > .016) & (y > TOP + .045) & (y < TOP + .06)) * .55)
        if mt in ("stowage", "stowagelid"):
            C = C * (.94 + .14 * (fbm(X + 5, .9) - .5))[..., None]
            C = lines(C, e - .020, .008, .45)
            if mt == "stowage" and nx < -.5:  # the crews painted a cross on its rear
                C = cross(C, z, y - 1.79, .085)
            if mt == "stowage" and nx > .5:
                C = mix(C, C * .55, ((np.abs(np.abs(z) - .45) < .025) & (y > 1.90)) * .9)
        return C

    return colour


BUILT = {}


def vehicle():
    """The model with its texture laid out: every process that paints gets the same layout."""
    if not BUILT:
        v = build()
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[0] = v
    return BUILT[0]


def skin(name):
    v = vehicle()
    return paint(v.parts, W, v.height, painter_of(v, name), None)
