"""Paint of the heavy open self-propelled guns: gun_paint.py with what the guns of heavy_guns.py and their big fighting compartments have of their own.

painter(v, paints, ...) joins the painter of the Panzer IV for hull and running gear, gun_paint.py for gun and compartment, and the details below. The vehicle brings:
v.room(x, y, z): the space inside the plates, painted plainly and never whitewashed. v.vents: x and y of the air intakes in the side plates. v.crosses and v.numbers:
side, x, y, size. v.outlined: the same for crosses without black. v.emblem: side, x, y, size of a small shield. v.ringsets: x of the first ring and how many, v.silhouette: x of
a small tank between them. v.heart: side, x, y, size of a playing card heart. v.wheels: material of a wheel -> material the painter of the Panzer IV knows, its radius there.
v.joint: x of the joint in the side plates.
"""
import importlib.util
import sys
from copy import copy
from pathlib import Path

import numpy as np

import gun_paint
from camouflage import A, mix
from markings import bolts, lines
from vehicle_kit import fbm, noise

WHITE, DARK = (206, 200, 184), (26, 25, 24)
# parts that the painter of the Panzer IV would take for its own plates and details
OWN = {"Superstructure", "Engine compartment", "Nose", "Air intakes", "Ventilator"}
HULL = {"barrel": "cast", "brake": "cast", "mantlet": "cast"}  # what it gets to see instead
STEEL = {"deck3": "paint", "slat": "paint", "recuperator": "paint", "visor": "paint", "toolbox": "paint", "smoke": "paint"}  # drawn here, for both painters just painted steel
PLAIN = {"winter": "yellow", "grey_winter": "grey", "grey_streaks": "grey", "africa42": "grey"}  # the paint inside; all camouflage was sprayed on from outside
SOLDIERS = ("stripes", "green_stripes", "brown_stripes", "patches", "net", "green", "ambush")


def tank_painter(tank):
    """The painter of the Panzer IV, taking its positions from the given module."""
    before = sys.modules.get("model")
    sys.modules["model"] = tank
    spec = importlib.util.spec_from_file_location("panzer_iv_paint_of_spg", Path(__file__).resolve().parent / "panzer_iv_ausf_h/paint.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    sys.modules["model"] = before
    return module


def small_tank(u, v):
    """Side view of a tank, u and v in units of its length from its middle."""
    return ((np.abs(u) < .5) & (v > -.22) & (v < -.02)) | ((np.abs(u + .05) < .22) & (v >= -.02) & (v < .16)) | ((u > .1) & (u < .62) & (np.abs(v - .07) < .035))


def painter(v, h, scheme, shift, spokes):
    """scheme: state, number, its colour, its outline, dust, how much of it, camouflage."""
    U, G = v.units, v.tank.G
    paints = scheme[6]
    dust, amount = A(*scheme[4]), scheme[5]
    streaks = paints == "grey_streaks"
    outer = "grey" if streaks else paints
    wash = streaks or paints.endswith("winter")
    off = lambda s: (99., 99.)
    hull = h.fn("x", {"x": (*scheme[:6], outer, False)}, shift, spokes, off)
    plain = h.fn("x", {"x": (*scheme[:6], "yellow" if paints in SOLDIERS else PLAIN.get(paints, paints), False)}, shift, spokes, off)

    def known(f):
        def g(p, X, N, e):
            q = copy(p)
            q.mat, q.note = HULL.get(p.mat, p.mat), None if p.note in OWN else p.note
            return f(q, X, N, e)
        return g

    hull, plain = known(hull), known(plain)

    def base(p, X, N, e):
        c = X.reshape(-1, 3).mean(0) / U - A(0, G / U, 0) - N * .004
        if not hasattr(p, "inward") and v.room(c[0], c[1], abs(c[2])) and p.sec in ("bodyModel", "turretModel", "turretDoorCloseModel", "turretDoorOpenModel"):
            C = plain(p, X, N, e)
            y = X[..., 1] / U - G / U
            return C * (.72 + .18 * np.clip((y - .9) / 1.3, 0, 1))[..., None]
        C = hull(p, X, N, e)
        if streaks and p.mat in ("paint", "armour", "guard", "cast", "toolbox", "shield") and not p.sec.endswith("WheelModels"):  # thin whitewash, run down by the rain
            k = np.clip((noise(X * A(1.6, .12, 1.6) + 11, .9) - .44) * 3.2, 0, 1) * np.clip(fbm(X + 27, .25) * 2.6 - .7, 0, 1)
            C = mix(C, (186, 186, 180), k * (.72 if abs(N[1]) < .7 else .45))
            C = mix(C, (150, 132, 96), np.clip((noise(X * A(1, .3, 1) + 61, .5) - .68) * 6, 0, 1) * .5)
        return C

    gun = gun_paint.painter(v, base, plain, (*scheme[1:4], 0))

    def colour(p, X, N, e):
        mt, note = p.mat, p.note
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        s, E = 1 if nz > 0 else -1, e / U
        q = copy(p)
        q.mat = STEEL.get(mt, mt)
        if mt in v.wheels and hasattr(p, "cen"):
            q.mat, r0 = v.wheels[mt]
            q.rad = r0 * U
            C = gun(q, p.cen + (X - p.cen) * r0 * U / p.rad, N, e)
            if mt == "sprocket8" and abs(nz) > .8:  # closed disc with eight round holes
                r, th = np.hypot(x - p.cen[0] / U, y - (p.cen[1] - G) / U), np.arctan2(X[..., 1] - p.cen[1], X[..., 0] - p.cen[0])
                q.mat = "disc"
                C = mix(C, gun(q, X, N, e), (r < .285) * 1.)
                hole = np.hypot(r * np.cos(th % (np.pi / 4) - np.pi / 8) - .225, r * np.sin(th % (np.pi / 4) - np.pi / 8))
                C = mix(C, (28, 25, 22), (hole < .042) * .95)
                C = bolts(C, th * .135, r - .135, .135 * 2 * np.pi / 10, 0, .010)
            return C
        # ---------------- without the paint of the vehicle
        if mt == "shell15":  # the shells of the field howitzer: dark grey green, copper bands, a bright fuze
            C = np.ones(X.shape) * A(70, 73, 62) * (.9 + .2 * fbm(X, .6))[..., None]
            if getattr(p, "tip", 0):
                return mix(C, (168, 158, 128), (y > y.max() - .07) * .95)
            C = mix(C, (164, 104, 66), (np.abs(y - y.min() - .055) < .016) * .95)
            return mix(C, (206, 200, 184), (np.abs(y - y.max() + .10) < .010) * .8)
        if mt == "aim":  # stakes to aim at, red and white
            C = np.ones(X.shape) * A(206, 200, 186)
            return mix(C, (158, 44, 36), ((z / .34) % 1 < .5) * .95) * (.9 + .2 * fbm(X, .6))[..., None]
        if mt == "handle":
            return np.ones(X.shape) * A(96, 66, 42) * (.85 + .3 * fbm(X, .6))[..., None]
        if mt == "canvas":
            C = np.ones(X.shape) * A(112, 106, 80) * (.74 + .46 * fbm(X * A(1, 1, .35) + 5, .9))[..., None]
            C = C * (.93 + .10 * np.sin(z * 34 + 3 * noise(X, .4)))[..., None]
            return mix(C, (196, 198, 194), np.clip((fbm(X + 17, .3) - .5) * 4, 0, 1) * wash * (ny > .3) * .7)
        if mt == "cradle" and x.mean() > 0 and not v.room(x.mean(), y.mean(), abs(z.mean())):  # in front of the shield it was painted like the barrel
            q.mat = "cast"
        elif mt == "recuperator":
            q.sec = "turretModel"  # plain inside the compartment
        C = gun(q, X, N, e)
        if C.shape[-1] == 4:
            return C
        # ---------------- hull
        indoor = v.room(x.mean() - nx * .004, y.mean() - ny * .004, abs(z.mean()))
        if mt == "deck3":
            if ny > .7:
                C = lines(C, z, .008)
                C = lines(C, np.abs(z) - .46, .008)
                C = bolts(C, x, np.abs(z) - (np.abs(z).max() - .035), .18, 0, .012)
            elif nx < -.3 and indoor:
                C = lines(C, np.abs(z) - .34, .009)
                C = bolts(C, z, y - y.max() + .05, .16, 0, .012)
                C = lines(C, np.where(np.abs(z) < .34, y - y.mean(), 9), .008)
        if note == "Superstructure" and ny > .5:
            C = bolts(C, x - .05, np.abs(z) - .88, .16, 0, .012)
        if note == "Nose" and nx > .3 and ny < .6:
            C = lines(C, np.abs(z) - .86, .011)
            C = bolts(C, z, y - y.max() + .05, .24, 0, .014)
        if note in ("Compartment of the driver", "Dummy compartment", "Compartment over the full width") and abs(ny) < .7:
            C = bolts(C, x if abs(nz) > .7 else z, E - .032, .13, 0, .010)
        if mt == "visor":
            C = mix(C, C * 1.16, (E < .012) * .8)
            if -.5 < ny < .7:
                wide = x if abs(nz) > .6 else z
                C = mix(C, (20, 20, 22), ((np.abs(y - y.mean()) < .009) & (np.abs(wide - wide.mean()) < .32 * np.ptp(wide))) * .95)
        if mt == "toolbox":
            C = mix(C, C * 1.14, (E < .012) * .7)
            if abs(ny) < .5 and np.ptp(y) > .10:
                C = lines(C, y - y.max() + .045, .007)
                C = lines(C, E - .024, .006, .25)
        if mt == "slat":
            C = C * (.62 if ny < -.3 else .90)
        if mt == "smoke":
            C = C * .8
        # ---------------- plates of the compartment: rows of bolts, the dark gaps between the slats
        if mt in ("armour", "shield") and hasattr(p, "inward"):
            out = N @ p.inward < -.7
            if out and abs(nz) > .7 and getattr(v, "vents", None):
                x0, x1, y0, y1 = v.vents
                C = mix(C, DARK, ((x > x0) & (x < x1) & (y > y0) & (y < y1)) * .92)
            riv = getattr(p, "riv", "")
            if riv and (out or abs(N @ p.inward) > .7):
                along = x if abs(nz) > .7 else z
                if "b" in riv:
                    C = bolts(C, along, y - y.min() - .035, .13, 0, .011)
                if "t" in riv:
                    C = bolts(C, along, E - .032, .15, 0, .010)
                if "k" in riv and abs(nz) > .7 and v.joint is not None:
                    C = bolts(C, x - v.joint, y, 9., .14, .011)
                    C = lines(C, x - v.joint - .03, .007)
                if "f" in riv or "s" in riv:
                    C = bolts(C, y, np.where(E < .07, E - .034, 9.), .14, 0, .010)
            if out:
                for k, a, b, size in getattr(v, "outlined", ()):
                    if abs(nz) > .7 and k == s:
                        u, w = np.abs(x - a) / size, np.abs(y - b) / size
                        arm = lambda t, l: ((u < t) & (w < l)) | ((w < t) & (u < l))
                        ends = ((u > .88) & (w < .36)) | ((w > .88) & (u < .36))
                        C = mix(C, WHITE, (arm(.36, 1) & ~arm(.20, 1.1) & ~ends) * .92)
                for k, a, b, size in getattr(v, "emblem", ()):
                    if abs(nz) > .7 and k == s:
                        u, w = (x - a) / size, (y - b) / size
                        on = lambda f: (np.abs(u) < .42 * f) & (w < .5 * f) & (w > -.5 * f + np.abs(u) * .6)
                        C = mix(C, WHITE, on(1.) * .9)
                        C = mix(C, (52, 54, 56), on(.72) * .9)
                        C = mix(C, WHITE, ((np.abs(u) < .10) & (w < .30) & (w > -.16) | (np.abs(w - .12) < .07) & (np.abs(u) < .22)) * .9)
                for k, a, b, size in getattr(v, "heart", ()):
                    if abs(nz) > .7 and k == s:
                        u, w = (x - a) / size, (y - b) / size
                        C = mix(C, WHITE, ((np.abs(u) < .40) & (np.abs(w) < .55)) * .95)
                        C = mix(C, (168, 40, 34), ((u * 3.0) ** 2 + (w * 2.8 - np.sqrt(np.abs(u * 3.0)) * .8) ** 2 < .85) * .95)
        # ---------------- gun
        if mt == "mantlet":
            C = lines(C, E - .020, .006, .35)
            if nx > .3 and np.ptp(y) > .2:
                C = bolts(C, z, E - .042, .12, 0, .011)
        if mt == "recuperator":
            C = lines(C, (x - p.P[:, 0].min() / U) % .46 - .05, .007, .5) if abs(nx) < .7 else C * .8
        if mt in ("barrel", "brake") and getattr(p, "muzzle", 0) and nx > .7:
            d = np.hypot(z, y - v.bore[1])
            C = mix(C, (12, 12, 12), (d < p.muzzle) * 1.)
            C = mix(C, (120, 116, 108), (np.abs(d - p.muzzle - .009) < .009) * .8)
        if mt == "barrel" and abs(nx) < .7 and np.ptp(x) > .6:
            for x0, n in getattr(v, "ringsets", ()):
                i = np.round((x - x0) / .055)
                C = mix(C, WHITE, ((i >= 0) & (i < n) & (np.abs(x - x0 - i * .055) < .0125)) * .95)
            if getattr(v, "silhouette", None) and abs(nz) > .6:
                C = mix(C, WHITE, small_tank((x - v.silhouette) / .24, (y - v.bore[1]) / .24) * .95)
        return C

    return colour
