"""Paint of the Jagdpanzer 38(t): the painter of the Pz.Kpfw. 38(t) with the plates, wheels and mantlet of this tank, and schemes of 1944 and 1945.

Each scheme belongs to one state of the tank; the parts of the other states stay transparent. The patterns are those of photographs. Of the late ones only
black and white photographs exist and the sources contradict each other about their colours.
"""
import importlib.util
from pathlib import Path
from types import SimpleNamespace

import numpy as np

import model
from camouflage import A, mix
from markings import bolts, cross, lines, number, stencil, word
from model import BX, EARLY, LATE, MIDDLE, RY, SZ, G, U
from vehicle_kit import fbm, noise, pack, paint

spec = importlib.util.spec_from_file_location("panzer_38t_paint", Path(__file__).resolve().parents[1] / "panzer_38t/paint.py")
own, model.build = model.parts, None  # the painter of the 38(t) asks for the function that builds its versions, and empties the list of parts
c38 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(c38)
model.parts = own
c38.h.RUNNING |= {"wheelh", "dishh", "sprocketh", "idlerh"}
W = 512  # texture width in units
BLACK, WHITE, RED = c38.BLACK, c38.WHITE, c38.RED
EARTH, MUD = (146, 126, 96), (104, 94, 80)
HOLES = {EARLY: (12, .212, .030), MIDDLE: (8, .205, .046), LATE: (6, .190, .050)}  # idler: number of holes, their distance from the axis, their radius
BOLTS = {EARLY: (32, .368), MIDDLE: (32, .376), LATE: (16, .376)}  # road wheel: bolts or rivets on the rim, and where the rubber begins

# scheme: state of the tank, number, its colour, its outline, dust, how much of it, camouflage
SCHEMES = {
    "ambush": (MIDDLE, "", BLACK, WHITE, EARTH, .40, "bmm_ambush"),  # BMM, from August 1944
    "yellow": (EARLY, "", BLACK, WHITE, EARTH, .48, "yellow"),  # all tanks until August 1944
    "chwat": (EARLY, "", BLACK, WHITE, EARTH, .45, "yellow"),  # captured by the Armia Krajowa in Warsaw on 2 August 1944
    "bands": (LATE, "", BLACK, WHITE, EARTH, .40, "bmm_bands"),  # BMM, from November 1944
    "skoda": (LATE, "", BLACK, WHITE, EARTH, .40, "skoda_patches"),  # Skoda, 1945
    "winter": (LATE, "", RED, WHITE, MUD, .42, "winter"),
}
BARE_GUN = {"ambush": ("barrel",), "skoda": ("barrel", "mantlet38")}  # parts left in the light primer
EAGLE = np.array([[c == "#" for c in row] for row in (
    "....###.....",
    ".#..####..#.",
    "###..##..###",
    "####.##.####",
    "############",
    "############",
    "###.####.###",
    "##..####..##",
    "#...####...#",
    "..##.##.##..",
    ".....##.....",
    "....####....")], float)


def painter(name):
    state, text, fill, outline, dust, amount, kind = SCHEMES[name]
    v = SimpleNamespace(kind="", cupola=(0, 9), marks=(), low=0)
    base = c38.details(v, c38.h.fn(name, {name: (*SCHEMES[name], False)}, 61.9), SCHEMES[name])
    bare = c38.details(v, c38.h.fn(name, {name: (*SCHEMES[name][:-1], "light_primer", False)}, 61.9), SCHEMES[name])
    dust = A(*dust)

    def colour(p, X, N, e):
        mt, note = p.mat, p.note
        # the line that the other painter draws on the step of the barrel belongs further forward here
        C = (bare if mt in BARE_GUN.get(name, ()) else base)(p, X - A((model.MUZZLE - 3.58) * U, 0, 0) if mt == "barrel" else X, N, e)
        M, e = X / U - A(0, G / U, 0), e / U
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        glass = lambda on: mix(mix(C, (22, 28, 34), on * 1.), (92, 112, 124), (on & (np.modf(np.abs(y) * 40)[0] < .4)) * .35)
        # ---------------- plates; the roof and the deck are bolted on
        if note == "Crew compartment":
            if ny > .95:
                side = .72 - np.abs(z)
                C = bolts(C, x - .05, side - .035, .115, 0, .010)
                C = bolts(C, z, x - .80, .115, 0, .010)
                C = bolts(C, z, x - BX - .035, .115, 0, .010)
            elif nx > .3:
                C = lines(C, (SZ(y) - np.abs(z)) * .77 - .035, .007, .35)
                up = lambda y0: (y - y0) / .5008
                if name == "chwat":  # as on the photographs: the eagle and the word in quotation marks below the periscopes
                    C = stencil(C, EAGLE, WHITE, (-.26 - z) * 44, up(1.46) * 44)
                    C = word(C, "„CHWAT”", WHITE, -.70 - z, up(1.455), .115)
                if name == "bands":  # false slots beside the real ones, to draw the fire
                    for z0, y0 in ((-.74, 1.60), (-.20, 1.53)):
                        C = mix(C, (22, 22, 22), ((np.abs(z - z0) < .068) & (np.abs(up(y0)) < .028)) * .95)
            elif abs(nz) > .7:
                s, up = np.sign(nz), lambda y0: (y - y0) / .7647  # measured on the sloping plate
                if name != "chwat":
                    C = cross(C, x - .22, up(1.46), .105)
                if text:
                    C = number(C, text, fill, outline, s * (x - .74), up(1.46), .24)
        if note == "Engine compartment":
            if ny > .8:
                half = .72 + (BX - x) * .1086
                C = bolts(C, x, half - np.abs(z) - .035, .125, 0, .010)
                C = lines(C, x + 1.755, .007)
                if state == LATE:  # hatches at the rear corners, where the heat of the flame damper does not reach
                    C = lines(C, np.maximum(np.abs(x + 1.94) - .12, np.abs(np.abs(z) - .70) - .085), .007)
            elif nx < -.5:
                C = lines(C, y - 1.255, .006)
        if note == "Tub":
            if abs(nz) > .8:
                C = C * .72
                C = bolts(C, x, y - 1.12, .17, 0, .012)
            elif nx < -.5:
                C = bolts(C, z, y - 1.14, .19, 0, .011)
                C = bolts(C, z, y - .52, .19, 0, .011)
            elif nx > .5 and ny < .5:
                C = lines(C, np.abs(z) - .70 - (y - .47) * .262, .008, .4)
        if mt == "rhatch" and ny > .5:
            C = mix(C, C * 1.14, (e < .014) * .7)
            C = lines(C, e - .020, .006)
            hinge = np.abs(np.abs(x - x.mean()) - .13) < .035
            C = mix(C, C * .62, (hinge & (np.abs(e - .045) < .016)) * .8)
            if getattr(p, "flaps", 0) and state != EARLY:  # a small hatch for the scissors telescope, opening to the rear
                C = lines(C, np.maximum(np.abs(x + .64) - .075, np.abs(z - .52) - .11), .008)
        if mt == "deckhatch" and ny > .5:
            if state != EARLY:  # flaps over the fillers of petrol and cooling water
                C = lines(C, np.maximum(np.abs(x + 1.58), np.abs(np.abs(z) - .52)) - .085, .008)
            C = mix(C, C * 1.14, (e < .014) * .7)
            C = lines(C, e - .022, .006)
            C = bolts(C, x - x.mean(), e - .055, .24, 0, .011)
        if mt == "flap" and max(ny, -nx) > .5:
            C = mix(C, C * 1.12, (e < .014) * .7)
            C = bolts(C, z + .19, x + 1.86, .25, 0, .012)
        if mt == "sightplate" and ny > .5:  # the sight runs in a slot that is part of a circle around the gun; sheets that move with it cover it
            r = np.hypot(x - model.TX, z - model.GZ)
            R = np.hypot(model.SX - model.TX, model.SZ0 - model.GZ)
            angle = np.degrees(np.arctan2(model.GZ - z, model.TX - x))
            C = mix(C, C * .55, ((np.abs(r - R) < .055) & (angle > 6) & (angle < 58)) * .55)
            C = mix(C, C * 1.15, (np.abs(np.abs(r - R) - .065) < .008) * ((angle > 4) & (angle < 60)) * .8)
            C = lines(C, e - .016, .006, .35)
        if mt in ("sighthead", "periscope38") and abs(ny) < .6 and (nx > .5 if mt == "sighthead" else abs(nx) > .5):
            C = glass(e > .012)
        if mt == "cowlh" and nx > .7:
            C = mix(C, (18, 18, 20), ((np.abs(np.abs(z + .4635) - .088) < .068) & (np.abs(y - 1.662) < .018)) * 1.)
        if mt == "scopeh" and nx > .3:
            C = mix(C, (18, 20, 24), (e > .012) * .95)
        if mt == "hbox":
            C = mix(C, C * 1.15, (e < .012) * .6)
            if abs(nz) > .7 or abs(nx) > .7:
                C = lines(C, y - y.max() + .035, .006)
            if ny > .5:
                C = lines(C, np.abs(x - x.mean()) - .12, .008)
        if mt == "shield" and abs(nz) > .7:
            C = mix(C, C * 1.15, (e < .012) * .7)
        # ---------------- gun: rough castings
        if mt == "mantlet38" or note in ("Housing of the gun", "Collar of the gun housing"):
            C = C * (.94 + .15 * (noise(X + 3, 1.3) - .5))[..., None]
        if mt == "mantlet38":
            C = lines(C, x - (2.18 if state == EARLY else 2.20), .006, .35)
        if note == "Collar of the gun housing" and ny > .6:
            C = bolts(C, z - model.GZ, (y - 1.34), .16, 0, .012)
        if mt == "barrel" and getattr(p, "bore", 0) and nx > .8:
            r = c38.disc(p, X, N)[0]
            C = mix(mix(C, C * 1.2, (r > .055) * .6), (14, 14, 14), (r < .0375) * 1.)
        # ---------------- running gear
        if mt not in ("wheelh", "dishh", "sprocketh", "idlerh"):
            return C
        r, th, V, flat = c38.disc(p, X, N)
        turn = lambda n, at: (th / (2 * np.pi) * n % 1 - .5) * 2 * np.pi * at / n  # distance along the circle from the nearest of n places
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        rubber = np.ones(X.shape) * A(58, 56, 54) * (.92 + .16 * fbm(X, .7) + .12 * grain)[..., None]
        iron = np.ones(X.shape) * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
        shade = (1 - .22 * np.clip(V[..., 1] / U / .28, -1, 1) * np.clip((r - .08) / .06, 0, 1))[..., None]
        if mt == "wheelh":
            if flat:
                n, tyre = BOLTS[state]
                C = bolts(C, th * .350, r - .350, .350 * 2 * np.pi / n, 0, .010 if n > 16 else .013)
                C = mix(C, C * .5, (np.abs(r - tyre + .005) < .007) * .8)
                C = mix(C, rubber, (r > tyre) * 1.)
            else:
                C = rubber
        if mt == "dishh":
            C = C * shade
            C = mix(C, C * .55, (np.abs(r - .322) < .010) * .8)
            C = mix(C, C * .7, (np.abs(r - .165) < .009) * .5)
            C = bolts(C, th * .190, r - .190, .190 * 2 * np.pi / 12, 0, .010)
        if mt == "sprocketh":
            tooth = np.abs(turn(19, 1.) * 19 / (2 * np.pi)) < .25
            if flat:
                C = mix(C, (24, 22, 20), ((r > .292) & ~tooth) * .9)
                C = mix(C, iron, ((r > .292) & tooth) * .5)
                C = mix(C, C * .5, (np.abs(r - .280) < .008) * .9)
                C = bolts(C, th * .255, r - .255, .255 * 2 * np.pi / 12, 0, .011)
                C = mix(C, (28, 25, 22), (np.hypot(r - .208, turn(8, .208)) < .030) * .95)
            else:
                C = mix(np.ones(X.shape) * A(66, 62, 58), (24, 22, 20), ~tooth * .9)
        if mt == "idlerh":
            n, at, size = (4, .185, .050) if name == "skoda" else HOLES[state]
            if flat:
                hole = np.hypot(r - at, turn(n, at))
                C = mix(C, C * 1.2, (np.abs(hole - size - .008) < .008) * .7)
                C = mix(C, (30, 27, 24), (hole < size) * .95)
                C = mix(C, iron, (r > .285) * .5)
            else:
                C = iron * .75
        return mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * .5)

    return colour


H = -(-pack(own, W) // 16) * 16


def skin(name):
    return paint(own, W, H, painter(name), SCHEMES[name][0])
