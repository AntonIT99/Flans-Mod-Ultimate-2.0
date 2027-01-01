"""Paint of the Bergepanther: the painter of the Panther with what superstructure, winch, spade and crane need, and schemes of 1943 to 1945.

No tactical number of a Bergepanther is confirmed, so the skins carry only the cross.
"""
from types import SimpleNamespace

import numpy as np

from camouflage import A, mix
from markings import bolts, cross, lines
from model import BASE, DECK, FLOOR, HULL, NEW, REBUILT, STATE, X0, X1, YS, YT, build, load  # of this folder
from vehicle_kit import fbm, noise, pack, paint

base = load("panther_paint", "panther", "paint")
W = 512  # texture width in units
WHITE, DUST, MUD = base.WHITE, base.DUST, base.MUD

# scheme: state of the vehicle, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "d": {
        "yellow": (NEW, DUST, .46, "yellow", False),
        "stripes": (NEW, DUST, .44, "green_stripes", False),
        "patches": (REBUILT, MUD, .40, "patches", True),
        "winter": (REBUILT, MUD, .42, "winter", True),
    },
    "early": {
        "yellow": (None, DUST, .46, "yellow", False),
        "stripes": (None, DUST, .42, "stripes", False),
        "winter": (None, MUD, .42, "winter", False),
    },
    "late": {
        "stripes": (None, DUST, .42, "stripes", True),
        "yellow": (None, DUST, .46, "yellow", True),
        "patches": (None, MUD, .40, "patches", True),
        "ambush": (None, DUST, .38, "ambush", False),
        "winter": (None, MUD, .42, "winter", True),
    },
    "g": {
        "primer": (None, DUST, .34, "primer_three", False),
        "green": (None, DUST, .36, "green", False),
        "patches": (None, MUD, .38, "patches", False),
        "winter": (None, MUD, .42, "winter", False),
    },
}
SHIFT = {"d": 3.1, "early": 7.7, "late": 9.2, "g": 14.6}  # another part of the camouflage for each version
BARE = dict(gun=(50, 49, 50), barrel2=(52, 51, 52), leather=(92, 66, 46), battery=(52, 46, 42), winch=(92, 96, 92), roller=(86, 80, 74), chain=(70, 64, 58), hoist=(74, 72, 68),
            block=(96, 78, 62), strap=(76, 72, 66), floor=(64, 60, 54), canvas=(112, 106, 82), radio=(74, 76, 74))


def painter(v, name):
    """The colour function: the Panther's painter asks own first, which knows the parts of the recovery tank."""
    state, dust, amount, scheme, paste = SCHEMES[v.kind][name]
    snow = scheme == "winter"

    def wood(X, M, along, tone):
        """Boards with their grain; along: axis of the boards."""
        k = A(.25, 2, 2) if along == 0 else A(2, 2, .25)
        return np.ones(X.shape) * A(*tone) * (.76 + .44 * noise(X * k, 1.6) + .10 * (fbm(X + 9, .4) - .5))[..., None]

    def planks(C, part, X, M, N, e):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        if getattr(part, "floor", 0):
            C = wood(X, M, 2, (128, 104, 74))
            C = mix(C, (70, 60, 48), np.clip((fbm(X + 31, .25) - .52) * 5, 0, 1) * .55)
            return lines(C, (x + .06) % .24 - .12, .014, .5) if abs(N[1]) > .5 or abs(N[0]) > .5 and np.ptp(y) > .3 else C * .8
        worn = np.clip((noise(X * A(.4, 2, .4) + 17, .8) - .70) * 8, 0, 1) * np.clip((fbm(X + 5, .3) - .4) * 4, 0, 1)
        C = mix(C, wood(X, M, 0 if abs(N[2]) > .5 else 2, (138, 112, 78)), worn * .75)
        if abs(N[1]) > .5:
            return mix(C, wood(X, M, 0, (138, 112, 78)), .6)
        C = C * (1 + .10 * np.sin(np.floor((y - YS) / .1075) * 2.6))[..., None]
        d = np.abs((y - YS + .05375) % .1075 - .05375)
        return lines(C, d, .010, .30)

    def own(C, part, X, V, M, N, e, r, th, flat):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note = part.mat, part.note
        grain = (noise(X + 3, 1.7) - .5)
        if note == "Superstructure":  # the open hull: seen from outside as the closed one, plain walls inside
            inside = abs(nz) > .5 and nz * z.mean() < 0 or abs(nx) > .9
            if inside:
                return C * .62 * np.clip(.55 + (y - 1.43) * 1.1, 0, 1)[..., None]
            if ny > .8:
                C = bolts(C, x - .1, np.abs(z) - 1.20, .24, 0, .012)
                return lines(C, np.abs(z) - 1.245, .008, .3)
            return None
        if mt == "planks":
            return planks(C, part, X, M, N, e)
        if mt == "beam":
            C = wood(X, M, 0, (150, 118, 78))
            C = mix(C, (74, 60, 46), np.clip((fbm(X + 31, .25) - .50) * 5, 0, 1) * .6)
            return mix(C, (212, 214, 212), snow * (ny > .7) * np.clip((fbm(X + 4, .3) - .45) * 5, 0, 1)) if abs(nx) < .5 else lines(C * .9, np.hypot(y - y.mean(), z - z.mean()) % .05 - .025, .008, .4)
        if mt == "steelwall":
            if (nz * z.mean() < 0 and abs(nz) > .5 or nx * x.mean() < 0 and abs(nx) > .5) and np.ptp(y) > .3:
                C = C * (.70 + .25 * np.clip((y - DECK) / .4, 0, 1))[..., None]
            elif np.ptp(y) > .3:
                C = bolts(C, x if abs(nz) > .5 else z, y - DECK - .05, .25, 0, .012)
                C = lines(C, y - YS + .03, .008, .4)
            return mix(C, C * 1.18, (e < .016) * .6)
        if mt == "ringcover":
            if flat:
                C = lines(C, x, .012)
                return lines(bolts(C, th * .97, r - .97, .97 * 2 * np.pi / 24, 0, .012), r - 1.01, .008)
            return lines(C, y - DECK - .17, .010)
        if mt in ("gunhouse", "gunshield"):
            C = lines(C, e - .03, .006, .3)
            if mt == "gunhouse" and abs(nz) > .7:  # oval holes in the cheeks
                d = np.hypot((x - 2.10) / .050, (y - 2.01) / .085)
                C = mix(C, (22, 22, 22), (d < 1) * 1.)
            return mix(C, C * 1.15, (e < .016) * .7)
        if mt == "pushplate":
            if nx > .5:
                d = np.minimum(np.hypot(np.abs(y - .985) - .085, np.abs(np.abs(z) - .58) - .085), np.hypot(y - .985, np.abs(z) - .58))
                C = mix(C, (70, 64, 58), (d < .022) * .8)
                C = mix(C, (112, 92, 74), np.clip((fbm(X + 41, .5) - .48) * 5, 0, 1) * .6)
            return lines(C, e - .010, .006, .4)
        if mt == "spade":
            bare = np.clip((fbm(X + 77, .28) - .50) * 5, 0, 1) * (.75 if note == "Blade of the spade" else .35)
            C = mix(C, (112, 92, 78), bare * .75)
            C = mix(C, (150, 144, 136), bare * np.clip((noise(X * A(.4, 1.5, .4) + 7, 1.2) - .55) * 5, 0, 1) * .6)
            C = mix(C, C * 1.2, (e < .016) * .6)
            return lines(C, e - .030, .008, .35) if max(np.ptp(x), np.ptp(y), np.ptp(z)) > .25 else C
        if mt in ("crane", "towbar"):
            return C * (1 + .12 * grain)[..., None] if not flat else C * .7
        if mt == "drum_cable":
            if flat:
                return np.ones(X.shape) * A(80, 76, 70) * .7
            C = np.ones(X.shape) * A(112, 104, 92) * (1 + .18 * grain)[..., None]
            return mix(C, C * .45, (np.abs((z / .036) % 1 - .5) > .36) * .9)
        if mt in BARE:
            C = np.ones(X.shape) * A(*BARE[mt]) * (1 + .25 * grain + .22 * (e < .016))[..., None]
            C = mix(C, (100, 72, 54), np.clip((fbm(X + 31, .45) - .58) * 6, 0, 1) * .5) if mt in ("winch", "roller", "chain", "hoist", "block", "strap", "floor") else C
            if mt == "winch":
                C = C if not flat else bolts(lines(C, r - .24, .010), th * .28, r - .28, .28 * 2 * np.pi / 8, 0, .014)
            if mt == "block" and flat:
                return bolts(lines(C, r - .12, .010), th * .14, r - .14, .14 * 2 * np.pi / 6, 0, .012)
            if mt == "battery" and ny > .5:
                return lines(C, (x + .01) % .07 - .035, .010, .5)
            if mt == "radio" and nx < -.5:
                d = np.hypot((y + .02) % .09 - .045, (z + .01) % .09 - .045)
                return mix(C, (190, 190, 176), (d < .022) * .8)
            if mt == "canvas":
                C = C * (1 + .16 * (noise(X * A(1, 1, .35) + 21, .7) - .5))[..., None]
                return lines(C, np.abs(z) - .46, .008, .35)
            return mix(C, (208, 210, 208), snow * (ny > .7) * np.clip((fbm(X + 4, .3) - .5) * 4, 0, 1)) if mt == "strap" else C
        return None

    def marked(C, part, X, V, M, N, e, r, th, flat):
        D = own(C, part, X, V, M, N, e, r, th, flat)
        # the cross stands on the steel wall, or on the slanting side of the vehicle without one
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        if part.mat == "steelwall" and N[2] * z.mean() > .5 and np.ptp(x) > 2:
            return cross(D, x + .33, y - 2.05, .10)
        return D

    hull = HULL[v.kind]
    p = SimpleNamespace(**{**vars(v.base), "kind": hull, "tank": v.tank})
    table = {hull: {name: (STATE[v.kind], "", None, WHITE, .42, dust, amount, scheme, paste)}}
    return base.painter(p, name, table, frozenset(base.COATED), SHIFT[v.kind], marked)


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
