"""Paint of the Panzer IV Ausf. H of November 1943 by position in metres, with the schemes of winter 1943 to summer 1944.

The Ausf. J uses the same painter with its own model and schemes: it calls `use` and `fn`. The helpers come from the Tiger Ausf. H1.
"""
import importlib.util
from pathlib import Path

import numpy as np

import model  # of the folder that is built; the painter of the Tiger lays out its parts
from model import CX, CZ, G, TY, TZ0, U, parts
from vehicle_kit import fbm, noise, paint

spec = importlib.util.spec_from_file_location("tiger_h1_paint", Path(__file__).resolve().parents[1] / "tiger_ausf_h1/paint.py")
h1 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h1)
W, H, A, mix, lines, bolts, ramp, cross = h1.W, h1.H, h1.A, h1.mix, h1.lines, h1.bolts, h1.ramp, h1.cross
YEL, GRN, BRN = h1.YEL, h1.GRN, h1.BRN
RED, WHITE, BLACK = (142, 38, 32), (214, 208, 190), (28, 28, 30)
PX = .0156  # a texture pixel in metres

# scheme: state of the tank, None where there is only one, number on the turret skirts, its colour, its outline, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "yellow": (None, "521", BLACK, WHITE, (150, 128, 94), .45, "yellow", True),
    "stripes": (None, "834", RED, WHITE, (150, 130, 98), .42, "stripes", True),
    "patches": (None, "612", RED, WHITE, (146, 126, 96), .40, "patches", True),
    "winter": (None, "432", RED, WHITE, (104, 94, 80), .42, "winter", True),
    "net": (None, "415", BLACK, WHITE, (150, 126, 92), .52, "net", True),
}


def use(schemes):
    """Makes these schemes the ones the helpers of the Tiger know, for their numbers."""
    h1.SCHEME.clear()
    h1.SCHEME.update({k: v[1:6] for k, v in schemes.items()})
    h1.TXT.clear()
    h1.TXT.update({k: h1.text(v[1]) for k, v in schemes.items()})


use(SCHEMES)


def camouflage(kind, M, shift=0.):
    """Colour of the sprayed paint at a position in metres. shift: another part of the pattern, so that two tanks differ."""
    M = M + shift
    y, o = M[..., 1], np.ones(M.shape)
    q = M + np.stack([y * .8, y * 0, y * 0], -1)  # leans forward, as sprayed from the ground
    stripe = lambda s, f: noise(q * A(1, .35, .8) + s, f) + .20 * noise(M + s * 2, 4.2)
    if kind in ("yellow", "winter"):
        return o * YEL
    if kind == "stripes":
        return mix(mix(o * YEL, GRN, ramp(stripe(14.1, 1.75), .67, 7)), BRN, ramp(stripe(47.3, 1.65), .72, 7))
    if kind == "net":
        return mix(o * YEL, GRN, ramp(np.abs(stripe(31.7, 1.35) - .62), .09, -16))
    if kind == "patches":
        return mix(mix(o * YEL, GRN, ramp(noise(q * A(1, .8, 1) + 8.3, 1.35) + .16 * noise(M + 9, 4.5), .56, 10)), BRN, ramp(noise(q * A(1, .8, 1) + 71.2, 1.3) + .16 * noise(M + 19, 4.5), .66, 10))
    n = noise(q * A(1, .8, 1) + 33.7, 1.3) + .12 * noise(M + 5, 3.6)
    m = noise(q * A(.9, 1, 1) + 66.1, 1.2) + .12 * noise(M + 7, 3.6)
    if kind == "green":  # green over the whole tank with hard fields of yellow and brown
        return mix(mix(o * GRN, BRN, ramp(n, .64, 45)), YEL, ramp(m, .70, 45))
    # ambush: hard fields with dots of the neighbouring colours
    a, b = ramp(n, .58, 45), ramp(m, .66, 45)
    C = mix(mix(o * YEL, GRN, a), BRN, b)
    cell = np.floor(M / .125)
    chance = lambda k: np.modf(np.abs(np.sin((cell * A(12.9898, 78.233, 37.719)).sum(-1) + k) * 43758.5453))[0]
    keep = chance(0)
    middle = .5 + .36 * (np.stack([chance(1), chance(2), chance(3)], -1) - .5)
    d = np.sqrt((((M / .125) % 1 - middle) ** 2).sum(-1))
    dot = (d < .22 + .14 * chance(4)) & (keep > .45)
    return mix(C, np.where((np.maximum(a, b) > .5)[..., None], YEL, np.where((keep > .7)[..., None], GRN, BRN)), dot * .92)


COATED = {"Superstructure", "Engine compartment", "Nose", "Lower hull", "Turret"}


def zimmerit(C, X, N):
    """Ridges of the paste against magnetic mines, combed row by row, chipped here and there."""
    M = X / U - A(0, G / U, 0)
    along = M[..., 0] if abs(N[2]) > abs(N[0]) else M[..., 2]
    field = np.floor(along / .24 + .35 * np.sin(np.floor(M[..., 1] / .30) * 2.1))
    row = np.floor(M[..., 1] * 64 + field * 1.4 + .6 * np.sin(along * 9))
    ridge = np.where(row % 3 == 0, .82, np.where(row % 3 == 1, 1.08, 1.0))
    chip = np.clip((noise(X + 83, .42) - .80) * 14, 0, 1)
    C = C * (ridge * (1 - chip) + chip)[..., None]
    return mix(C, C * .74 + A(24, 20, 15), chip * .8)


PLAIN = dict(steel=(80, 76, 70), gun=(50, 49, 50), rod=(40, 40, 42), hole=(16, 16, 17), dark=(44, 40, 36))
RUNNING = {"tyre", "drum", "hub", "hub2", "roller", "sprocket", "idler"}


def fn(name, schemes=None, shift=0., spokes=7):
    state, _, _, _, dust, amount, kind, paste = (schemes or SCHEMES)[name]
    dust, white = A(*dust), kind == "winter"

    def disc(p, X, N):
        D = X - p.cen
        V = D - (D @ p.axis)[..., None] * p.axis
        u0 = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1]) < .9 else (1, 0, 0.))
        u0 /= np.linalg.norm(u0)
        return np.sqrt((V ** 2).sum(-1)) / U, np.arctan2(V @ np.cross(u0, p.axis), V @ u0), V, abs(N @ p.axis) > .8

    def bare(p, X, N, e, r, th, flat, grain):
        """Parts without camouflage; None for painted steel."""
        o, mt = np.ones(X.shape), p.mat
        g = (1 + .12 * grain)[..., None]
        if mt in ("hole", "dark"):
            return o * PLAIN[mt] * (1 + .25 * grain)[..., None]
        if mt in PLAIN:
            C = o * PLAIN[mt] * (1 + .12 * grain + .25 * (e < PX) + .2 * (fbm(X, .5) - .5))[..., None]
            C = mix(C, (104, 74, 54), np.clip((fbm(X + 31, .45) - .60) * 6, 0, 1) * .6)
            return mix(C, (200, 204, 208), (white and N[1] > .7) * np.clip((fbm(X + 4, .3) - .5) * 4, 0, 1)) if mt == "steel" else C
        if mt in ("wood", "block"):
            along = np.ptp(p.P[:, 0]) > np.ptp(p.P[:, 2])
            n = noise(X * (A(.25, 2, 2) if along else A(2, 2, .25)), 1.6)
            return o * A(142, 105, 65) * (.78 + .42 * n + .08 * grain)[..., None]
        if mt == "cable":
            return o * A(84, 80, 72) * (.86 + .22 * np.sin((X @ A(1., 2.4, 2.4)) * 3.1) + .12 * grain)[..., None]
        if mt == "hose":
            return o * A(56, 54, 50) * (.88 + .2 * np.sin(X[..., 0] * 5.2 + X[..., 2]) + .1 * grain)[..., None]
        if mt == "lamp":
            if getattr(p, "lens", 0) and N[0] > .8:
                return mix(o * A(196, 200, 192) * g, A(70, 72, 70), (r > .068) * 1.)
            return None
        if mt == "exhaust":
            C = mix(o * A(104, 72, 54), (66, 50, 44), np.clip((fbm(X, .35) - .45) * 4, 0, 1)) * (1 + .18 * grain)[..., None]
            if r is not None and flat:
                C = lines(C, r - .10, .010)
            return C
        if mt in ("spare", "sparehorn"):
            C = o * A(90, 78, 67) * (.84 + .3 * fbm(X + 7, .9) + .14 * grain)[..., None]
            C = mix(C, (104, 70, 50), np.clip((fbm(X + 51, .5) - .47) * 5, 0, 1) * .6)
            if mt == "sparehorn":
                return mix(C, C * 1.25, (e < .016) * .8)
            q = p.P / U
            size = np.ptp(q, axis=0)
            axis = int(np.argmax(size)) if p.sec == "bodyModel" else 0
            # rows of links: pins between them, two pockets for the teeth in each
            t = (X[..., axis] / U - q[:, axis].min()) / size[axis]
            k = max(1, round(np.linalg.norm(size) / .13)) if p.sec == "bodyModel" and size[2] > .8 else 3
            cell = np.abs((t * k) % 1 - .5)
            C = mix(C, C * .42, (cell > .45) * .9)
            across = 1 if axis == 2 or axis == 0 and size[1] > .25 else 2
            v = np.abs((X[..., across] / U - q[:, across].mean()) / max(size[across], .01))
            C = mix(C, C * .45, ((np.abs(v - .30) < .09) & (cell < .32)) * .85)
            return mix(C, C * 1.22, (e < .016) * .6)
        if p.sec == "fancyTrackModel":
            C = o * A(78, 72, 66) * (.86 + .3 * fbm(X + 7, .9) + .16 * grain)[..., None]
            C = mix(C, (96, 70, 54), np.clip((fbm(X + 51, .5) - .52) * 5, 0, 1) * .55)
            C = mix(C, dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * amount * .8)
            if mt == "horn":
                return mix(C, (150, 148, 144), np.clip(-X[..., 1] - 1., 0, 1) * .6)
            if N[1] > .8:  # the side on the ground is worn bright on its bar
                C = mix(C, (142, 140, 136), (np.abs(X[..., 0]) < .42) * np.clip(.35 + .8 * noise(X + 5, .8), 0, 1) * .9)
                return mix(C, C * .5, (np.abs(np.abs(X[..., 2]) - 1.75) < .3) * .8)
            if N[1] < -.8:  # the side the wheels run on
                C = mix(C, C * .45, ((np.abs(X[..., 0]) < .35) & (np.abs(np.abs(X[..., 2]) - 1.35) < .6)) * .8)
                return mix(C, (136, 132, 126), (np.abs(np.abs(X[..., 2]) - 2.6) < .5) * .35)
            return C * .72
        return None

    def f(p, X, N, e):
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        o, mt, note, e = np.ones(X.shape), p.mat, p.note, e / U
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        r = th = V = None
        flat = round_ = False
        if hasattr(p, "cen"):
            r, th, V, flat = disc(p, X, N)
            round_ = True
        if mt == "mesh":
            C = camouflage(kind, M, shift) * (.82 + .12 * grain)[..., None]
            C = mix(C, (96, 66, 48), np.clip((fbm(X + 31, .45) - .5) * 5, 0, 1) * .6)
            C = mix(C, (196, 198, 194), white * np.clip((fbm(X + 17, .3) - .36) * 4, 0, 1) * .85)
            if abs(nz) < .5:
                return np.concatenate([C, np.full(C.shape[:2] + (1,), 255.)], -1)
            i, j = np.indices(x.shape)
            wire = (i % 3 == 0) | (j % 3 == 0) | (e < PX * 1.6)
            C = C * np.where(e < PX * 1.6, 1.08, .92)[..., None]
            return np.concatenate([C, np.where(wire, 255., 0.)[..., None]], -1)
        C = bare(p, X, N, e, r, th, flat, grain)
        if C is not None:
            return C
        wheel = p.sec.endswith("WheelModels")
        # ---------------- paint with streaks of rain
        C = camouflage(kind, M, shift)
        C = C * (1 + .13 * (fbm(X + 13, .10) - .5) * 2 + .05 * grain)[..., None]
        C = C * (1 - .13 * np.clip((noise(X * A(1.5, .10, 1.5) + 3, 1.) - .52) * 4, 0, 1) if abs(ny) < .85 else 1 + .05 * (noise(X + 3, .5) - .5))[..., None]
        if paste and note in COATED and abs(ny) < .7 and not (note == "Lower hull" and abs(nz) > .5 and y.max() < 1.0):
            C = zimmerit(C, X, N)
        if white and mt not in RUNNING and mt != "brake":  # whitewash, brushed on and rubbed off
            a = .95 - .18 * np.clip((noise(X * A(.5, 1.3, .5) + 3, 1.) - .55) * 4, 0, 1)
            a -= .80 * np.clip((noise(X * A(.5, 1, .5) + 29, .22) - .62) * 7, 0, 1)
            a -= .75 * (e < .03) * np.clip((fbm(X + 17, .35) - .44) * 6, 0, 1)
            a -= .6 * np.clip((noise(X + 71, .9) - .84) * 12, 0, 1)
            a -= .7 * np.clip(1.15 - y, 0, 1) * np.clip(fbm(X + 5, .3) * 2.2 - .3, 0, 1)
            if ny > .7:
                a -= .6 * np.clip((fbm(X + 43, .16) - .52) * 7, 0, 1)
            C = mix(C, o * A(206, 207, 202) * (.95 + .08 * fbm(X + 51, .3) + .05 * grain)[..., None], np.clip(a, 0, 1))
        seam = not round_ and not getattr(p, "tw", 0)
        if round_ and not wheel:
            C = mix(C, C * 1.20, (flat & (np.abs(p.rad / U - r - PX * .6) < PX * .7)) * .9)
        s = 1 if nz > 0 else -1
        # ---------------- hull
        if note == "Superstructure":
            if ny > .8:
                a = np.abs(z)
                C = lines(C, a - (1.19 - np.clip(x - .9, 0, 9) * .25), .010)
                C = bolts(C, x - .1, a - (1.165 - np.clip(x - .9, 0, 9) * .25), .22, 0, .012)
                C = lines(C, x - .90, .010)
                C = C * (1 - .35 * np.clip((1.0 - np.hypot(x, z - TZ0)) / .10, 0, 1))[..., None]
            elif abs(nz) > .7:
                C = cross(C, x - .69, y - 1.43, .085, np.full(x.shape, True))
                C = bolts(C, x - .1, y - 1.265, .22, 0, .011)
                C = C * (1 - .22 * np.clip((1.30 - y) / .07, 0, 1))[..., None]
            elif nx > .5:  # driver's plate, interlocked with the sides
                C = lines(C, np.abs(z) - .90, .010)
                C = bolts(C, z - .40, y - 1.52, .32, 0, .015)
                C = C * (1 - .3 * np.clip((1.29 - y) / .06, 0, 1))[..., None]
        if note == "Engine compartment":
            if ny > .8:
                C = lines(C, x + .86, .010)
                C = lines(C, np.abs(z) - 1.10, .008)
                C = bolts(C, x, np.abs(z) - 1.14, .21, 0, .011)
                C = lines(C, np.where(x < -1.9, 9., z - .20), .009)
                C = lines(C, x + 1.93, .009)
            elif abs(nz) > .7:
                C = bolts(C, x, y - 1.575, .21, 0, .011)
            elif nx < -.5:
                C = lines(C, np.abs(z) - .95, .010)
                C = bolts(C, z, y - 1.57, .24, 0, .013)
        if note == "Air intakes" and abs(ny) < .5:
            C = C * .62
        if note == "Nose":
            if nx > .3 and ny < .5:
                C = lines(C, np.abs(z) - .86, .012)
                C = bolts(C, np.abs(z) - .89, y - .70, 9., .14, .013)
            elif ny > .5:
                C = lines(C, np.abs(z) - .87, .010)
                C = lines(C, np.where(np.abs(np.abs(z) - .62) < .21, np.abs(np.abs(x - 2.51) - .20), 9.), .009)
                C = lines(C, np.where(np.abs(x - 2.51) < .20, np.abs(np.abs(np.abs(z) - .62) - .21), 9.), .009)
        if note == "Lower hull":
            if nx < -.5:
                C = lines(C, np.abs(z) - .88, .010)
                C = bolts(C, z, y - .80, .23, 0, .014)
                C = lines(C, y - 1.02, .009)
            elif abs(nz) > .7:
                C = bolts(C, x, y - 1.05, .16, 0, .013)
                C = C * .60
        if mt == "guard":
            if ny > .5:
                C = mix(C, C * .82, (np.abs((x / .125) % 1 - .5) < .12) * (abs(np.ptp(p.P[:, 0]) / U) > 1) * .6)  # ribbed sheet
                C = lines(C, (x + .2) % 1.05 - .52, .010)
            if note == "Box of the spare wheels" and abs(nz) > .5:
                C = lines(C, y - 1.40, .008)
        if mt == "hatch" and ny > .5:
            C = lines(C, e - .03, .008)
            C = mix(C, C * 1.15, (e < .02) * .7)
            C = bolts(C, x - x.mean(), z - z.mean(), .32, .36, .014)
            c = np.hypot(x - x.mean() - .06, z - z.mean() - .02)
            C = lines(C, c - .10, .010)
        if mt == "grille":
            if ny > .7:
                wide = z if np.ptp(z) > np.ptp(x) else x
                C = mix(C, (26, 25, 24), ((np.abs((wide / .075) % 1 - .5) < .27) & (e > .045)) * .92)
                C = lines(C, e - .035, .007)
        if note == "Hatches of the engine deck" and mt == "paint" and ny > .7:
            C = lines(C, e - .025, .008)
        if mt == "tool":
            C = lines(C, x - x.mean(), .012)
        if mt == "filter":
            if round_ and not flat:
                C = lines(C, np.abs(x) - .20, .009)
                C = C * (1 - .08 * np.abs(np.sin(th * 2)))[..., None]
            elif round_:
                C = lines(C, r - .06, .010)
        # ---------------- skirts: thin sheets, dented and rubbed bright at their edges, held by hooks on the rail
        if mt in ("skirt", "tskirt") and abs(ny) < .7:
            C = C * (1 + .11 * (noise(X * A(1, 1, 0) + 57, .22) - .5))[..., None]
            C = mix(C, (112, 74, 54), np.clip((noise(X + 23, .30) - .78) * 9, 0, 1) * np.clip((fbm(X + 5, .9) - .4) * 5, 0, 1) * .75)
            C = mix(C, (96, 78, 64), (e < PX) * np.clip((noise(X + 63, .5) - .55) * 6, 0, 1) * .8)
            C = lines(C, np.where(e > PX, e - PX * 1.5, 9.), .007, .28)
        if mt == "skirt" and abs(nz) > .5:
            C = bolts(C, x - x.mean() - .30, y - 1.555, .60, 0, .016)
            if getattr(p, "plate", 0) == 2:
                C = cross(C, x - .0, y - 1.22, .13, np.full(x.shape, True))
            C = mix(C, dust, np.clip((1.0 - y) * 1.6, 0, 1) * np.clip(fbm(X + 3, .3) * 1.8 - .4, 0, 1) * amount)
        if mt == "tskirt" and abs(ny) < .5:
            on, q = np.full(x.shape, True), p.side_
            out = nz * q > .2 or p.seg == 5 and nx < -.5
            if out:
                C = bolts(C, x - .1, y - 2.09 + np.clip(x, 0, 9) * .098, .34, 0, .013)
                if p.seg in (0, 1):
                    C = h1.number(C, name, q * (x - .50), y - 1.965, .46, on)
                    door = np.abs(np.abs(x + .30) - .31)
                    C = lines(C, np.where(x < .02, door, 9.), .009)
                    C = lines(C, np.where((np.abs(x + .30) < .31) & (x < .02), np.abs(x + .30), 9.), .008)
                    C = mix(C, C * .6, ((np.abs(np.abs(x + .30) - .05) < .012) & (np.abs(y - 1.98) < .05)) * .9)
                if p.seg == 5:
                    C = h1.number(C, name, z - TZ0, y - 1.965, .46, on)
        # ---------------- turret
        if getattr(p, "tw", 0):
            if ny > .8:
                C = C * (1 - .25 * np.clip((.49 - np.hypot(x - CX, z - CZ)) / .06, 0, 1))[..., None]
                C = lines(C, x - .10, .010)
                C = lines(C, x + .06, .008, .3)
                C = bolts(C, z - .03, x - .57, .24, 0, .013)
            elif nx > .5:
                C = lines(C, np.abs(z - TZ0) - .62, .012)
                C = lines(C, np.abs(z - TZ0) - .40, .009)
                C = bolts(C, np.abs(z - TZ0) - .50, y - 1.75, 9., .13, .015)
            else:
                C = C * (1 - .2 * np.clip((1.72 - y) / .08, 0, 1))[..., None]
        if mt == "door" and abs(ny) < .75:
            C = mix(C, C * 1.18, (e < .018) * .8)
            C = lines(C, y - 2.02, .010) if x.mean() < -.28 else C
            C = bolts(C, x, y - 1.83, .10, .26, .011)
        if mt == "cupola" and abs(ny) < .7:
            a = (np.degrees(np.arctan2(z - CZ, x - CX)) + 36) % 72 - 36
            C = mix(C, (20, 20, 22), ((np.abs(a) < 13) & (np.abs(y - 2.405) < .024)) * 1.)
            C = lines(C, y - 2.335, .010)
        if mt == "periscope":
            if abs(ny) < .5 and N @ np.array((M.mean((0, 1)) - A(CX, 0, CZ)) * A(1, 0, 1)) > .2:
                C = mix(C, (22, 28, 34), ((e > .018) & (np.abs(y - 2.405) < .035)) * 1.)
                C = mix(C, (92, 112, 124), ((e > .018) & (y > 2.412) & (y < 2.435)) * .55)
        if mt == "lid" and flat:
            C = lines(C, r - .215, .010)
            C = bolts(C, th * .235, r - .235, .235 * 2 * np.pi / 8, 0, .012)
            C = lines(C, r - .08, .010)
        if note == "Ventilator" and flat:
            C = mix(C, C * .45, ((np.abs(np.sin(th * 4)) < .35) & (r > .05) & (r < .11)) * .8)
        if mt == "bin" and nx < -.5:
            C = lines(C, y - 2.10, .008)
        if mt == "binlid" and ny > .6:
            C = mix(C, C * .85, (np.abs((z / .16) % 1 - .5) < .08) * .6)
        # ---------------- gun
        if mt == "mantlet":
            if nx > .5:
                C = mix(C, (16, 18, 22), (np.hypot(z + .285, y - TY - .03) < .026) * 1.)
                C = mix(C, C * 1.25, (np.abs(np.hypot(z + .285, y - TY - .03) - .038) < .009) * .9)
                C = lines(C, np.abs(z - TZ0) - .27, .009)
        if mt in ("cast", "mantlet"):
            C = C * (.95 + .14 * (noise(X + 3, 1.3) - .5))[..., None]
        if note == "Housing of the recoil brakes":
            C = lines(C, x - 1.36, .010)
            if nx > .7:
                C = bolts(C, z - TZ0 - .05, y - TY + .07, .22, .16, .014)
        if mt == "barrel":
            C = mix(C, C * .62, (np.abs(x - 2.75) < .012) * .9)
        if mt == "brake":
            C = mix(C, (38, 35, 33), np.clip((fbm(X + 9, .7) - .30) * 2.6, 0, 1) * (.75 if x.mean() > 3.85 else .35))
            if round_ and nx > .8:
                C = mix(C, (12, 12, 12), (r < .040) * 1.)
                C = mix(C, (120, 116, 108), (np.abs(r - .050) < .010) * .8)
        # ---------------- running gear
        if round_ and (wheel or note == "Spare road wheels"):
            rubber = o * A(58, 56, 54) * (.92 + .16 * fbm(X, .7) + .12 * grain)[..., None]
            iron = o * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
            if mt in ("tyre", "drum"):
                if flat:
                    C = C * ((1 - .26 * np.clip(V[..., 1] / U / .18, -1, 1) * np.clip((r - .08) / .06, 0, 1)) * (.82 + .18 * np.clip((r - .08) / .1, 0, 1)))[..., None]
                    C = mix(C, C * 1.2, (np.abs(r - .172) < .010) * .9)
                    C = mix(C, C * .45, (np.abs(r - .187) < .008) * 1.)
                    C = bolts(C, th * .115, r - .115, .115 * 2 * np.pi / 8, 0, .011)
                    C = mix(C, C * .55, (np.abs(r - .088) < .008) * 1.)
                    if mt == "tyre" and not wheel:
                        C = mix(C, (24, 23, 22), (r < .055) * 1.)
                    C = mix(C, rubber, (r > .190) * 1.)
                    C = mix(C, rubber * .72, (np.abs(r - .213) < .006) * .8)
                else:
                    C = rubber
                C = C * (.62 if mt == "drum" else 1.)
            if mt == "roller":
                if flat:
                    C = mix(C, rubber, (r > .092) * 1.)
                    C = mix(C, C * .5, (np.abs(r - .045) < .008) * .9)
                    C = bolts(C, th * .068, r - .068, .068 * 2 * np.pi / 6, 0, .010)
                else:
                    C = rubber
            if mt == "sprocket":
                tooth = np.abs(((th / (2 * np.pi) * 20) % 1) - .5) >= .25
                if flat:
                    C = mix(C, (24, 22, 20), ((r > .300) & ~tooth) * .9)
                    C = mix(C, iron, ((r > .300) & tooth) * .5)
                    C = mix(C, C * .5, (np.abs(r - .288) < .009) * .9)
                    C = bolts(C, th * .262, r - .262, .262 * 2 * np.pi / 14, 0, .012)
                    # openings between the spokes
                    C = mix(C, (28, 25, 22), ((r > .175) & (r < .235) & (np.abs(((th / (2 * np.pi) * 6) % 1) - .5) < .33)) * .9)
                else:
                    C = mix(o * A(66, 62, 58), (24, 22, 20), ~tooth * .9)
            if mt == "idler":
                if flat:
                    C = mix(C, (30, 27, 24), ((r > .100) & (r < .262) & (np.abs(((th / (2 * np.pi) * spokes) % 1) - .5) < .32)) * .92)
                    C = mix(C, C * 1.2, (np.abs(r - .272) < .010) * .8)
                    C = mix(C, iron, (r > .305) * .5)
                else:
                    C = iron * .75
            if mt == "hub2" and flat:
                C = bolts(C, th * .09, r - .09, .09 * 2 * np.pi / 8, 0, .012)
                C = mix(C, C * .6, (np.abs(r - .05) < .008) * 1.)
            if mt == "hub" and flat:
                C = bolts(C, th * .045, r - .045, .045 * 2 * np.pi / 6, 0, .009)
        # ---------------- wear at the borders of a plate, dust, grime
        if seam and max(p.w, p.h, p.d) > 4 and mt not in ("skirt", "tskirt"):
            k = np.clip((fbm(X + 61, .35) - .36) * 4, 0, 1)
            C = mix(C, C * 1.20, (e < PX) * (.35 + .65 * k))
            C = mix(C, C * .80, ((e >= PX) & (e < 2.2 * PX)) * .5)
            C = mix(C, (70, 66, 62), (e < PX) * np.clip((noise(X + 23, .8) - .80) * 12, 0, 1) * .9)
        if wheel:
            return mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * 1.05)
        low = np.clip((1.35 - y) / .8, 0, 1)
        C = C * (1 - .20 * low)[..., None]
        C = mix(C, dust, np.clip(fbm(X + 37, .22) * 1.6 - .45, 0, 1) * (low * 1.1 + .22 * (ny > .7)) * amount)
        if ny < -.5:
            C = C * .62
        return C
    return f


def skin(name):
    return paint(parts, W, H, fn(name), SCHEMES[name][0])
