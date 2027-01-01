"""Paint of the Pz.Kpfw. 35(t): the painter of the Pz.Kpfw. 38(t) with the wheels, decks and canisters of this tank, and schemes of 1939 to 1941."""
import importlib.util
from pathlib import Path

import numpy as np

from camouflage import A, mix
from markings import bolts, lines
from model import EARLY, LATE, G, U, build
from vehicle_kit import fbm, pack, paint

spec = importlib.util.spec_from_file_location("panzer_38t_paint", Path(__file__).resolve().parents[1] / "panzer_38t/paint.py")
c38 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(c38)
c38.h.RUNNING |= {"wheel35", "roller35", "sprocket35", "flare35", "hub35"}
W = 512  # texture width in units
WHITE, EARTH = c38.WHITE, c38.EARTH

# the same columns as for the Pz.Kpfw. 38(t): the Soviet Union in 1941, Poland in 1939 and France in 1940
SCHEMES = {
    "35": {
        "grey": (LATE, "713", WHITE, None, EARTH, .45, "grey"),
        "brown": (EARLY, "311", WHITE, None, EARTH, .42, "grey_brown", c38.CROSSES),
        "france": (LATE, "701", WHITE, None, EARTH, .42, "grey_brown", c38.HULL),
    },
}


def painter(v, name):
    scheme = SCHEMES[v.kind][name]
    base = c38.details(v, c38.h.fn(name, {name: (*scheme[:7], False)}, 47.3), scheme)
    dust, amount = A(*scheme[4]), scheme[5]

    def colour(p, X, N, e):
        C = base(p, X, N, e)
        mt = p.mat
        M, e = X / U - A(0, G / U, 0), e / U
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        if mt == "duct":  # openings for the air between the guard and the side
            C = C * (.45 if ny < .5 else .8)
            if abs(nz) > .7:
                C = mix(C, (20, 20, 20), ((np.abs((x / .30) % 1 - .5) < .40) & (x < -.80) & (e > .03)) * .85)
        if mt == "deck35" and ny > .7:  # louvres of the covers
            C = mix(C, C * .55, ((np.abs(np.abs(x + 1.35) - .24) < .17) & (np.abs(np.abs(z) - .55) < .10) & ((x / .055) % 1 < .45)) * .9)
        if mt == "can":
            C = mix(C, C * 1.15, (e < .014) * .5)
            C = mix(C, C * .70, (np.abs(e - .05) < .008) * .8)
        if mt == "brake35" and abs(nx) < .5:  # rows of holes
            C = mix(C, (22, 21, 20), (np.hypot((x - 1.455) % .034 - .017, min(abs(ny), abs(nz)) * 0 + (y + z) % .026 - .013) < .0085) * .95)
        if not hasattr(p, "cen"):
            return C
        r, th, V, flat = c38.disc(p, X, N)
        turn = lambda n, at: (th / (2 * np.pi) * n % 1 - .5) * 2 * np.pi * at / n  # distance along the circle from the nearest of n places
        if mt == "lid35" and flat:
            C = bolts(C, th * .22, r - .22, .22 * 2 * np.pi / 10, 0, .009)
        if mt == "hub35" and flat:
            C = bolts(C, th * .075, r - .075, .075 * 2 * np.pi / 8, 0, .010)
        if mt not in ("wheel35", "roller35", "sprocket35", "flare35"):
            return C
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        rubber = np.ones(X.shape) * A(58, 56, 54) * (.92 + .16 * fbm(X, .7) + .12 * grain)[..., None]
        iron = np.ones(X.shape) * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
        if mt == "wheel35":
            if flat:
                C = mix(C, C * .55, (np.abs(r - .085) < .008) * .7)
                C = bolts(C, th * .105, r - .105, .105 * 2 * np.pi / 8, 0, .009)
                C = mix(C, C * .5, (np.abs(r - .132) < .007) * .9)
                C = mix(C, rubber, (r > .138) * 1.)
            else:
                C = rubber
        if mt == "roller35":
            C = mix(mix(C, C * .55, (np.abs(r - .05) < .007) * .9), rubber, (r > .078) * 1.) if flat else rubber
        if mt == "sprocket35":
            tooth = np.abs(turn(19, 1.) * 19 / (2 * np.pi)) < .25
            C = mix(C, (24, 22, 20), ((r > .225) & ~tooth) * .9)
            C = mix(C, iron, ((r > .225) & tooth) * .5)
        if mt == "flare35":
            C = C * (1 - .28 * np.clip(V[..., 1] / U / .28, -1, 1) * (not flat))[..., None]  # a cone: light from above falls on its lower half
            if flat:
                C = mix(C, C * 1.15, (r > .265) * .7)
                C = mix(C, C * .6, (np.abs(r - .258) < .007) * .8)
                C = lines(C, r - .16, .007, .5)
                C = bolts(C, th * .145, r - .145, .145 * 2 * np.pi / 10, 0, .012)
        return mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * .5)

    return colour


BUILT = {}


def vehicle(kind="35"):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
