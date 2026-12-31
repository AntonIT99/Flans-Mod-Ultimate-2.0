"""Paint of the Tiger Ausf. E: the painter of the H1 with Zimmerit, the parts of the later tank and schemes of 1943/44.

Each scheme belongs to one state of the tank; the parts of the other state stay transparent.
"""
import importlib.util
from pathlib import Path

import numpy as np

import model  # of this folder; the painter of the H1 takes its parts and positions from it
from model import B, G, LATE, MID, TY, U, parts
from vehicle_kit import fbm, noise, paint

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("tiger_h1_paint", HERE.parent / "tiger_ausf_h1/paint.py")
h1 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h1)
W, H, A, mix, lines, bolts, ramp = h1.W, h1.H, h1.A, h1.mix, h1.lines, h1.bolts, h1.ramp
YEL, GRN, BRN = h1.YEL, h1.GRN, h1.BRN

BLACK, WHITE = (28, 28, 30), (214, 208, 190)
# scheme: state, then as for the H1 number, its colour, its outline, dust, how much of it
SCHEMES = {
    "mid_yellow": (MID, "334", BLACK, WHITE, (150, 128, 94), .45),
    "mid_winter": (MID, "123", BLACK, WHITE, (104, 94, 80), .45),
    "mid_ambush": (MID, "212", BLACK, WHITE, (148, 124, 92), .42),
    "late_yellow": (LATE, "301", BLACK, WHITE, (150, 128, 94), .45),
    "late_ambush": (LATE, "131", BLACK, WHITE, (148, 124, 92), .42),
    "late_patches": (LATE, "221", BLACK, WHITE, (146, 126, 96), .40),
    "late_green": (LATE, "323", BLACK, WHITE, (146, 126, 96), .40),
}
h1.SCHEME.clear()
h1.SCHEME.update({k: v[1:] for k, v in SCHEMES.items()})
h1.TXT.clear()
h1.TXT.update({k: h1.text(v[1]) for k, v in SCHEMES.items()})
ZIMMERIT = {"Superstructure", "Nose"}


def base(name, M):
    """Camouflage at a position in metres."""
    y, o = M[..., 1], np.ones(M.shape)
    # stripes that lean forward, as sprayed from the ground
    q = M + np.stack([y * .8, y * 0, y * 0], -1)
    stripe = lambda s, f: noise(q * A(1, .35, .8) + s, f) + .20 * noise(M + s * 2, 4.2)
    if name.endswith(("yellow", "winter")):
        return o * YEL
    if name.endswith("ambush"):
        a, b = (4.1, 37.3) if name.startswith(MID) else (57.9, 22.6)
        return mix(mix(o * YEL, GRN, ramp(stripe(a, 1.55), .67, 7)), BRN, ramp(stripe(b, 1.45), .71, 7))
    if name.endswith("green"):
        return mix(o * YEL, GRN, ramp(np.abs(stripe(11.7, 1.25) - .62), .10, -16))
    # large patches with narrow lines of the yellow ground between them
    n = noise(q * A(1, .8, 1) + 21.7, 1.15) + .12 * noise(M + 5, 3.6)
    C = mix(o * GRN, BRN, ramp(n, .56, 60))
    gap = np.minimum(np.abs(n - .56), np.abs(noise(q * A(.8, 1, .9) + 63.1, 1.05) - .5) + .012)
    return mix(C, YEL, ramp(gap, .042, -45))


h1.base = base


def zimmerit(C, p, X, N):
    """Ridges of the paste against magnetic mines, combed row by row, chipped here and there."""
    M = X / U - A(0, G / U, 0)
    along = M[..., 0] if abs(N[2]) > abs(N[0]) else M[..., 2]
    field = np.floor(along / .27 + .35 * np.sin(np.floor(M[..., 1] / .33) * 2.1))
    row = np.floor(M[..., 1] * 64 + field * 1.4 + .6 * np.sin(along * 9))
    ridge = np.where(row % 3 == 0, .80, np.where(row % 3 == 1, 1.09, 1.0))
    chip = np.clip((noise(X + 83, .42) - .80) * 14, 0, 1)
    C = C * (ridge * (1 - chip) + chip)[..., None]
    return mix(C, C * .74 + A(24, 20, 15), chip * .8)


def coated(p, N):
    """Only upright plates of hull and turret, not the guards, the bin, hatches or the gun."""
    if abs(N[1]) > .7:
        return False
    if p.sec == "turretModel":
        return bool(getattr(p, "tw", 0))
    return p.note in ZIMMERIT or p.sec == "bodyModel" and p.mat == "paint" and p.h * p.d > 300 and N[0] < -.5


def fn(name):
    old = h1.fn(name)
    late, dust, amount = SCHEMES[name][0] == LATE, A(*SCHEMES[name][4]), SCHEMES[name][5]

    def f(p, X, N, e):
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        o, mt = np.ones(X.shape), p.mat
        grain = noise(X + 9, 3.7) - .5
        if mt in ("spare", "sparehorn"):
            C = o * A(92, 80, 68) * (.84 + .3 * fbm(X + 7, .9) + .14 * grain)[..., None]
            C = mix(C, (104, 70, 50), np.clip((fbm(X + 51, .5) - .47) * 5, 0, 1) * .6)
            if mt == "sparehorn":
                return mix(C, C * 1.25, (e < .25) * .8)
            if p.sec == "turretModel":
                # one link upright: pins at both sides, two pockets for the teeth
                v = y - p.P[:, 1].mean() / U + G / U
                C = mix(C, C * .42, ((np.abs(np.abs(v) - .15) < .055) & (e > .4)) * .9)
                C = mix(C, C * 1.22, (e < .28) * .7)
                return C
            C = lines(C, (y - .70) % .13 - .065, .012, .5)
            C = mix(C, C * .42, ((np.abs(np.abs(z) - .38) < .11) & (np.abs((y - .70) % .13 - .065) > .03)) * .8)
            return lines(C, np.minimum(np.abs(z - .78), np.abs(z + .78)), .012)
        if mt == "periscope":
            C = old(p, X, N, e)
            out = N @ np.array((M.mean((0, 1)) - A(model.CX, 0, model.CZ)) * A(1, 0, 1)) > .2
            if out and abs(N[1]) < .5:
                C = mix(C, (22, 28, 34), (e > .28) * 1.)
                C = mix(C, (92, 112, 124), ((e > .28) & (y > 2.768)) * .55)
            return C
        number, h1.number = h1.number, lambda C, *_: C
        try:
            C = old(p, X, N, e)
        finally:
            h1.number = number
        if coated(p, N):
            C = zimmerit(C, p, X, N)
        # the number stands ahead of the spare links and on the back of the bin
        if p.sec == "turretModel" and getattr(p, "tw", 0) and abs(N[2]) > .35:
            C = number(C, name, np.sign(N[2]) * (x - .80), y - 2.07, .44, np.full(x.shape, True))
        if mt == "bin" and p.sec == "turretModel" and N[0] < -.5:
            C = number(C, name, z, y - 2.21, .46, np.full(x.shape, True))
        if mt == "sight" and late and N[0] > .5:
            r = np.hypot(z + .54, y - TY - .075)
            C = mix(C, base(name, M) * .92, (r < .052) * 1.)
            C = mix(C, C * .55, (np.abs(r - .040) < .008) * .9)
        if hasattr(p, "cen"):
            D = X - p.cen
            R = D - (D @ p.axis)[..., None] * p.axis
            r, flat = np.sqrt((R ** 2).sum(-1)) / U, abs(N @ p.axis) > .8
            u0 = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1]) < .9 else (1, 0, 0.))
            u0 /= np.linalg.norm(u0)
            th = np.arctan2(R @ np.cross(u0, p.axis), R @ u0)
            bare = o * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
            if mt in ("steelwheel", "steelwheel2"):
                if flat:
                    # dished disc between two steel rims with hidden rubber
                    C = C * (1 - .24 * np.clip(R[..., 1] / U / .30, -1, 1) * np.clip((r - .12) / .1, 0, 1))[..., None]
                    C = mix(C, C * 1.20, (np.abs(r - .322) < .012) * .9)
                    C = mix(C, C * .42, (np.abs(r - .302) < .010) * 1.)
                    C = mix(C, C * .74, ((r > .215) & (r < .292)) * .8)
                    C = mix(C, C * 1.18, (np.abs(r - .208) < .009) * .8)
                    C = bolts(C, th * .255, r - .255, .255 * 2 * np.pi / 12, 0, .015)
                    C = mix(C, C * .5, (np.abs(r - .128) < .010) * 1.)
                    C = bolts(C, th * .098, r - .098, .098 * 2 * np.pi / 6, 0, .015)
                    C = mix(C, C * .6, (np.abs(r - .055) < .009) * 1.)
                    C = mix(C, bare, (r > .378) * .85)
                else:
                    C = mix(bare, dust, np.clip(fbm(X + 3, .4) * 1.6 - .5, 0, 1) * amount)
                if mt == "steelwheel2":
                    C = C * .66
            if mt == "idler2":
                if flat:
                    C = mix(C, C * .5, (np.abs(r - .235) < .009) * 1.)
                    C = mix(C, C * .62, ((np.abs(((th / (2 * np.pi) * 8) % 1) - .5) < .06) & (r > .12) & (r < .23)) * .9)
                    C = mix(C, bare, (r > .272) * .7)
                else:
                    C = bare * .8
            if mt == "lid2" and flat:
                C = lines(C, r - .215, .010)
                C = bolts(C, th * .235, r - .235, .235 * 2 * np.pi / 8, 0, .012)
                C = lines(C, r - .09, .010)
        return C
    return f


def skin(name):
    return paint(parts, W, H, fn(name), SCHEMES[name][0])
