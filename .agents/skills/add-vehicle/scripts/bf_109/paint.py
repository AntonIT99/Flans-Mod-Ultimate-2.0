"""Paint of the Bf 109: RLM colours, one painter for all families, and the schemes of every variant.

Everything is painted by its position on the plane, in metres: x forward, y up, z to the right.
"""
import sys
from functools import lru_cache
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parents[1]))
from camouflage import mix  # noqa: E402
from markings import number  # noqa: E402
from vehicle_kit import fbm, noise, pack, paint  # noqa: E402

from model import FAMILIES, build, is_early  # noqa: E402

W = 256  # width of the texture in units
RLM = {"02": (112, 117, 100), "62": (88, 100, 78), "63": (152, 156, 146), "65": (143, 166, 178), "66": (62, 65, 67), "70": (52, 60, 53), "71": (70, 79, 62), "74": (82, 88, 86), "75": (112, 113, 117),
       "76": (163, 175, 181), "78": (132, 160, 181), "79": (166, 133, 95), "80": (84, 92, 62), "81": (86, 77, 58), "82": (83, 98, 66), "83": (62, 75, 53),
       "04": (226, 178, 32), "21": (222, 222, 214), "22": (34, 34, 36), "23": (156, 42, 34), "24": (38, 62, 112), "25": (48, 104, 66), "snow": (214, 217, 214)}
RLM = {k: np.array(v, float) for k, v in RLM.items()}


def scheme(upper, lower, side="hard", line=.45, mottle=(), **more):
    """upper: the two colours of the splinter pattern; side: hard, soft or wavy border between upper and lower colour at the height line; mottle: colours of the spots on the sides."""
    return dict(upper=upper, lower=lower, side=side, line=line, mottle=mottle, **more)


DARK = scheme(("70", "71"), "65", line=.02)  # until the winter of 1939/40: dark green sides
LIGHT = scheme(("71", "02"), "65", line=.50)  # from the winter of 1939/40: light sides
BRITAIN = scheme(("71", "02"), "65", "soft", .48, ("02", "71"))
GREY = scheme(("74", "75"), "76", "soft", .50, ("74", "75", "02"))
DESERT = scheme(("79",), "78", "soft", .30)
SPOTTED = scheme(("79",), "78", "soft", .30, over="80")
WINTER = scheme(("snow",), "76", "soft", .42, snow=True)
LATE = scheme(("81", "82"), "76", "soft", .48, ("81", "82"))
LAST = scheme(("75", "83"), "76", "soft", .48, ("83", "75"))


def S(base, **more):
    return {**base, **more}


# number: text, fill, outline. cross: style on the fuselage, upper on the wings; nose, belly, rudder, band, tips: identification colours; spinner: colours and pattern
WHITE, YELLOW, RED, BLACK, BLUE = ("21", "22"), ("04", "22"), ("23", "21"), ("22", "21"), ("24", "21")
SPAIN = scheme(("63",), "63", legion=True, spinner=("63",))
SCHEMES = {
    "a0": {"legion": S(SPAIN, number=("6 4", "22", None))},
    "b1": {"splinter": S(DARK, number=("7", *WHITE), cross="thin", spinner=("70",)), "legion": S(SPAIN, number=("6 12", "22", None))},
    "b2": {"legion": S(scheme(("62",), "65", line=.18), legion=True, number=("6 36", "21", None), spinner=("62",)), "splinter": S(DARK, number=("3", *RED), cross="thin", spinner=("70", "23"))},
    "c1": {"splinter": S(DARK, number=("2", *WHITE), cross="thin", spinner=("70",))},
    "d1": {"splinter": S(DARK, number=("10", *YELLOW), cross="thin", spinner=("70",)), "light": S(LIGHT, number=("5", *WHITE), cross="wide", spinner=("70", "21"))},
    "e1": {"splinter": S(DARK, number=("8", *RED), cross="thin", spinner=("70",)), "light": S(LIGHT, number=("11", *WHITE), cross="wide", spinner=("70", "21"))},
    "e3": {"light": S(LIGHT, number=("1", *YELLOW), cross="wide", spinner=("70",)), "channel": S(BRITAIN, number=("13", *WHITE), cross="wide", nose="04", rudder="04", spinner=("70", "21"))},
    "e4": {"channel": S(BRITAIN, number=("5", *YELLOW), cross="wide", nose="04", rudder="04", spinner=("70", "04")), "light": S(LIGHT, number=("9", *WHITE), cross="wide", spinner=("70",)),
           "grey": S(GREY, number=("2", *BLACK), cross="wide", nose="04", rudder="04", spinner=("70", "21"))},
    "e5": {"channel": S(BRITAIN, number=("3", *BLUE), cross="wide", spinner=("70",))},
    "e6": {"channel": S(BRITAIN, number=("14", *BLACK), cross="wide", rudder="04", spinner=("70",))},
    "e7": {"grey": S(GREY, number=("6", *WHITE), cross="wide", nose="04", rudder="04", spinner=("70", "21")),
           "desert": S(SPOTTED, number=("4", *WHITE), cross="wide", band="21", spinner=("70", "21"), nose="04")},
    "e8": {"grey": S(GREY, number=("12", *RED), cross="wide", belly="04", rudder="04", spinner=("70",))},
    "e9": {"grey": S(GREY, number=("7", *BLUE), cross="wide", nose="04", spinner=("70",))},
    "f1": {"grey": S(GREY, number=("4", *WHITE), cross="wide", nose="04", rudder="04", spinner=("70", "21"))},
    "f2": {"grey": S(GREY, number=("9", *YELLOW), cross="wide", belly="04", rudder="04", spinner=("70", "21")), "winter": S(WINTER, number=("11", *BLACK), cross="wide", band="04", belly="04", spinner=("70",))},
    "f3": {"grey": S(GREY, number=("1", *BLACK), cross="wide", belly="04", spinner=("70",))},
    "f4": {"grey": S(GREY, number=("7", *RED), cross="wide", band="04", belly="04", spinner=("70", "21")), "desert": S(DESERT, number=("14", *YELLOW), cross="wide", band="21", tips="21", spinner=("70", "21")),
           "winter": S(WINTER, number=("3", *RED), cross="wide", band="04", belly="04", spinner=("70",))},
    "f5": {"grey": S(GREY, number=("2", *BLUE), cross="wide", belly="04", spinner=("70",))},
    "f6": {"grey": S(GREY, number=("5", *BLACK), cross="wide", belly="04", spinner=("70",))},
    "g1": {"grey": S(GREY, number=("11", *BLACK), cross="thin", belly="04", rudder="04", spinner=("70", "21"))},
    "g2": {"grey": S(GREY, number=("13", *YELLOW), cross="thin", band="04", belly="04", spinner=("70", "21")), "desert": S(DESERT, number=("6", *WHITE), cross="thin", band="21", tips="21", spinner=("70", "21")),
           "winter": S(WINTER, number=("8", *BLACK), cross="thin", band="04", belly="04", spinner=("70",))},
    "g3": {"grey": S(GREY, number=("10", *BLACK), cross="thin", spinner=("70", "21"))},
    "g4": {"grey": S(GREY, number=("4", *YELLOW), cross="thin", band="04", belly="04", spinner=("70", "21")), "desert": S(DESERT, number=("1", *WHITE), cross="thin", band="21", spinner=("70", "21"))},
    "g5": {"grey": S(GREY, number=("3", *BLACK), cross="thin", rudder="21", spinner=("70", "21", "spiral"))},
    "g6": {"grey": S(GREY, number=("7", *WHITE), cross="thin", belly="04", spinner=("70", "21", "spiral")), "desert": S(SPOTTED, number=("2", *RED), cross="thin", band="21", spinner=("70", "21")),
           "late": S(GREY, number=("15", *BLACK), cross="open", band="23", spinner=("70", "21", "spiral"), state="g6late"),
           "winter": S(WINTER, number=("5", *YELLOW), cross="thin", band="04", belly="04", spinner=("70",))},
    "g6u4": {"grey": S(GREY, number=("21", *BLACK), cross="open", band="23", spinner=("70", "21", "spiral"))},
    "g6as": {"grey": S(scheme(("75",), "76", "soft", .62, ("75",)), number=("12", *RED), cross="open", band="23", spinner=("70", "21", "spiral"))},
    "g8": {"grey": S(GREY, number=("8", *BLUE), cross="thin", band="04", spinner=("70",))},
    "g10": {"late": S(LATE, number=("11", *YELLOW), cross="open", spinner=("70", "21", "spiral")), "last": S(LAST, number=("3", *BLACK), cross="open", band="25", spinner=("70", "21", "spiral"))},
    "g10u4": {"last": S(LAST, number=("4", *RED), cross="open", spinner=("70", "21", "spiral"))},
    "g12": {"trainer": S(GREY, number=("27", *WHITE), cross="thin", band="04", belly="04", spinner=("70",))},
    "g14": {"grey": S(GREY, number=("9", *BLACK), cross="open", spinner=("70", "21", "spiral")), "last": S(LAST, number=("2", *YELLOW), cross="open", spinner=("70", "21", "spiral"))},
    "g14u4": {"last": S(LAST, number=("13", *WHITE), cross="open", spinner=("70", "21", "spiral"))},
    "g14as": {"grey": S(scheme(("74", "75"), "76", "soft", .55, ("74", "75")), number=("6", *BLUE), cross="open", band="23", spinner=("70", "21", "spiral")),
              "late": S(LATE, number=("10", *BLACK), cross="open", spinner=("70", "21", "spiral"))},
    "h1": {"grey": S(scheme(("74", "75"), "76", "soft", .58, ("75",)), number=("3", *WHITE), cross="thin", spinner=("70", "21"))},
    "k4": {"late": S(LATE, number=("8", *WHITE), cross="open", spinner=("70", "21", "spiral")), "last": S(LAST, number=("1", *YELLOW), cross="open", band="04", spinner=("70", "21", "spiral"))},
}


def family_of(kind):
    return next(f for f, kinds in FAMILIES.items() if kind in kinds)


def state_of(kind, name):
    return SCHEMES[kind][name].get("state", kind)


@lru_cache(None)
def plane(family):
    """The model with places in the texture, and the height of the texture in units. Attachments come last, so the plane alone could use less."""
    m = build(family)
    parts = [p for v in m.sections.values() for p in v]
    return m, -(-pack(parts, W) // 8) * 8


# ------------------------------------------------------------------ pattern
def soft(v, a, k):
    """0 below a, 1 above it, over the width k."""
    return np.clip((v - a) / k + .5, 0, 1)


RNG = np.random.default_rng(109)
CUTS = [(a, o) for a, o in zip(np.radians(np.tile((34, 118, 62, 146), 9) + RNG.uniform(-9, 9, 36)), np.repeat(np.linspace(-7.5, 7.5, 9), 4) + RNG.uniform(-.5, .5, 36))]


def splinter(M, width, shift=0.):
    """Polygons with straight edges: which of the two colours lies here. width of the border in metres."""
    u, v = M[..., 0] + shift, M[..., 2] + np.sign(M[..., 2]) * np.clip(M[..., 1] - .1, 0, 1) * .6
    r = np.ones(u.shape)
    for a, o in [c for i, c in enumerate(CUTS) if i % 4 != 3]:
        d = u * np.cos(a) + v * np.sin(a) - o
        r = r * np.clip(d / max(width, .004), -1, 1)
    return (r + 1) / 2


def leading(early):
    return ((.62, .65, 4.70, .33) if early else (.62, .62, 4.30, .355))


class Painter:
    def __init__(self, kind, name, sensitive=False):
        self.kind, self.s, self.sensitive = kind, SCHEMES[kind][name], sensitive
        self.family = family_of(kind)
        self.early = is_early(self.family)
        self.state = state_of(kind, name)
        self.seed = sum(map(ord, kind + name)) % 17

    # -------------------------------------------------------------- base colours
    def top_colour(self, M):
        s = self.s
        a = RLM[s["upper"][0]] * np.ones(M.shape)
        if len(s["upper"]) > 1:
            a = mix(a, RLM[s["upper"][1]], splinter(M, .004 if s["side"] == "hard" else .05, self.seed * .31))
        if s.get("over"):
            a = mix(a, RLM[s["over"]], soft(fbm(M + 4, 4.5), .60, .10) * .9)
        if s.get("snow"):
            under = mix(RLM["74"] * np.ones(M.shape), RLM["75"], splinter(M, .05, self.seed * .31))
            a = mix(a, under, soft(fbm(M * (.5, 1, 1) + 9, 2.2), .60, .16) * .75)
        return a

    def camouflage(self, M, N, wing):
        s = self.s
        low = RLM[s["lower"]] * np.ones(M.shape)
        top = self.top_colour(M)
        if wing:
            return mix(low, top, (N[1] > -.15) * 1.)
        y, rise = M[..., 1], np.interp(M[..., 0], (-6.2, -2, 2.2), (.30, .0, -.18))
        line = s["line"] + rise
        if s["side"] == "hard":
            return mix(low, top, soft(y, line, .008))
        line = line + (fbm(M * (1, .4, .4) + 2, 1.6) - .5) * .22
        C = mix(low, top, soft(y, line, .14))
        for i, c in enumerate(s["mottle"]):
            spots = soft(fbm(M + 11 * i + self.seed, 5.5), .585, .10) * soft(y, line - .42, .30)
            C = mix(C, RLM[c], spots * .62 * (1 - soft(y, line, .14)))
        return C

    # -------------------------------------------------------------- markings
    def cross(self, C, u, v, h, style):
        """Balkenkreuz; h: length of an arm. wide: broad white angles of 1940, thin: narrow ones, open: only the white angles of the end of the war."""
        a, b = np.abs(u) / h, np.abs(v) / h
        lo, hi = np.minimum(a, b), np.maximum(a, b)
        core, white = {"wide": (.25, .50), "thin": (.25, .375), "open": (.25, .37)}[style]
        inside = hi < 1
        if style != "open":
            C = mix(C, RLM["22"], (inside & (lo < white + .045)) * 1.)
        C = mix(C, RLM["21"], (inside & (lo < white)) * 1.)
        centre = RLM["22"] if style != "open" else None
        if centre is not None:
            return mix(C, centre, (inside & (lo < core)) * 1.)
        return C

    def open_cross(self, C, before, u, v, h):
        a, b = np.abs(u) / h, np.abs(v) / h
        lo, hi = np.minimum(a, b), np.maximum(a, b)
        angle = (hi < 1) & (lo < .40) & (lo >= .25)
        return mix(before, RLM["21"], angle * 1.)

    def balkenkreuz(self, C, u, v, h, style):
        return self.open_cross(C, C, u, v, h) if style == "open" else self.cross(C, u, v, h, style)

    def legion_disc(self, C, u, v, r, x_mark):
        d = np.hypot(u, v)
        C = mix(C, RLM["22"], (d < r) * 1.)
        if x_mark:
            a, b = np.abs(u + v) / 1.414, np.abs(u - v) / 1.414
            C = mix(C, RLM["21"], ((d < r) & (np.minimum(a, b) < r * .13)) * 1.)
        return C

    def side_markings(self, C, M, N):
        s, x, y, left = self.s, M[..., 0], M[..., 1], N[2] < 0
        u = (-1 if left else 1)
        at = -3.18
        mid = np.interp(at, (-4.4, -1.95), (.30, .17) if self.early else (.40, .27)) + .02
        if s.get("band"):
            d = np.abs(x + 4.02)
            C = mix(C, RLM[s["band"]] * .97, (d < .25) * 1.)
        if s.get("legion"):
            a, b = s["number"][0].split()
            C = self.legion_disc(C, x - at, y - mid, .29, False)
            fill = RLM[s["number"][1]]
            front, rear = (a, b)
            C = number(C, front, fill, None, u * (x - at - .55), y - mid, .78)
            return number(C, rear, fill, None, u * (x - at + .62), y - mid, .78)
        C = self.balkenkreuz(C, x - at, y - mid, .40 if s["cross"] == "wide" else .42, s["cross"])
        text, fill, outline = s["number"]
        return number(C, text, RLM[fill], RLM[outline], u * (x - at - .84), y - mid, 1.02)

    def tail_marking(self, C, M, N):
        """The national emblem of the time, for the texture with the full historical markings only."""
        x, y = M[..., 0] + (5.36 if self.early else 5.42), M[..., 1] - (1.02 if self.early else 1.10)
        u = x * (-1 if N[2] < 0 else 1)
        a, b = (u + y) / 1.41421, (y - u) / 1.41421

        def arms(a, b, r, w):
            bar = ((np.abs(a) < w) & (np.abs(b) < r)) | ((np.abs(b) < w) & (np.abs(a) < r))
            hook = ((b > r - 2 * w) & (b < r) & (a > 0) & (a < r)) | ((b < -r + 2 * w) & (b > -r) & (a < 0) & (a > -r)) \
                | ((a > r - 2 * w) & (a < r) & (b < 0) & (b > -r)) | ((a < -r + 2 * w) & (a > -r) & (b > 0) & (b < r))
            return bar | hook
        C = mix(C, RLM["21"], arms(a, b, .172, .034 + .017) * 1.)
        return mix(C, RLM["22"], arms(a, b, .155, .034 * .93) * 1.)

    def wing_markings(self, C, M, N):
        s, x, z = self.s, M[..., 0], M[..., 2]
        far = 3.55 if self.early or self.family != "high" else 4.5
        u, v = np.abs(z) - far, x + .22
        if s.get("legion"):
            return self.legion_disc(C, u, v, .46, True)
        if N[1] > 0:
            return self.balkenkreuz(C, u, v, .44, s["cross"] if s["cross"] != "wide" else "thin")
        return self.cross(C, u, v, .46, "wide" if s["cross"] == "wide" else "thin")

    # -------------------------------------------------------------- lines and wear
    def joint(self, C, d, k=.30):
        return mix(C, C * .55, np.clip(1 - np.abs(d) / .011, 0, 1) * k * 2)

    def hull_lines(self, C, M, N):
        x, y, z = (M[..., i] for i in range(3))
        for at in (-4.92, -4.44, -3.96, -3.46, -2.96, -2.46, -1.97, -.60, .42, .78, 1.50, 2.03):
            C = self.joint(C, x - at, .34 if at in (.78, -1.97, 2.03) else .22)
        rear = x < -1.97
        C = mix(C, C * .74, np.clip(1 - np.abs(y - np.interp(x, (-5.3, -1.97), (.36, .22))) / .009, 0, 1) * rear * .5)
        front = x > .78
        C = self.joint(C, np.where(front, y - .20, 1), .30)
        C = self.joint(C, np.where(front & (x < 1.9), y + .18, 1), .30)
        # hatches: first aid and radio on the left, fuel filler with the triangle of the octane number, starter crank on the right
        if abs(N[2]) > .5:
            left = N[2] < 0
            for cx, cy, w, h, on in ((-2.42, .30, .17, .15, left), (-1.70 if self.early else -2.14, .20 if self.early else .66, .07, .05, left), (1.16, .28, .07, .05, not left), (-4.60, .33, .09, .06, True)):
                if on:
                    d = np.maximum(np.abs(x - cx) - w, np.abs(y - cy) - h)
                    C = self.joint(C, d, .42)
            fx, fy = (-1.70, .04) if self.early else (-2.14, .50)
            tri = (np.abs(x - fx) < (.07 - (y - fy)) * .55) & (y > fy - .07) & left
            C = mix(C, RLM["04"], tri * .9)
        return C

    def fasteners(self, C, M):
        x, y = M[..., 0], M[..., 1]
        d = np.hypot((x + .06) % .12 - .06, np.minimum(np.abs(y - .17), np.abs(y + .15)) - .0)
        return mix(C, C * .6, ((d < .011) & (x > .84) & (x < 1.9)) * .7)

    def stains(self, C, M, N):
        x, y, z = (M[..., i] for i in range(3))
        # exhaust gases run back along the side and over the wing root
        y0 = -.10 + np.interp(x, (-2.5, .8), (.02, 0))
        trail = np.exp(-((y - y0) / np.interp(x, (-2.6, .8), (.17, .06))) ** 2) * np.interp(x, (-2.6, -.6, .8, .95), (0, .34, .62, 0)) * (abs(N[2]) > .4)
        C = mix(C, np.array((58, 54, 50.)), trail * (.7 + .5 * fbm(M * (.4, 1.4, 1), 5)))
        # oil below the engine, and powder behind the muzzles
        oil = soft(fbm(M * (.35, 1, 1.6) + 5, 5), .60, .12) * (N[1] < -.3) * (x > -1.4) * (x < 1.9) * (np.abs(z) < .45)
        return mix(C, np.array((52, 46, 40.)), oil * .35)

    def wear(self, C, M, edge, wing):
        C = C * (1 + (fbm(M + 21, 1.1) - .5) * .13)[..., None] * (1 + (noise(M + 2, 9) - .5) * .05)[..., None]
        grain = np.random.default_rng(int(abs(M[0, 0].sum()) * 1000) % 2 ** 31).normal(0, 1.6, M.shape[:2])
        C = C + grain[..., None]
        if wing:
            chips = soft(fbm(M * 1.5 + 31, 9), .66, .05)
            walk = (np.abs(np.abs(M[..., 2]) - .78) < .25) * (M[..., 0] < .1) * (M[..., 0] > -1.3)
            C = mix(C, np.array((150, 152, 150.)), chips * walk * .30)
        return C

    # -------------------------------------------------------------- painted sheet metal
    def sheet(self, p, M, N, edge):
        s, x, y, z = self.s, *(M[..., i] for i in range(3))
        note, sec = p.note, p.sec
        wing = note in ("wing", "wing tip", "wing root", "fillet of the wing root", "landing flap", "aileron", "slat") or "blister" in note or "bulge over the drum" in note
        tail = note in ("tailplane", "elevator")
        C = self.camouflage(M, N, (wing or tail) and not (note == "fillet of the wing root" and N[1] < .6))
        if note in ("coolant radiator", "oil cooler", "gondola of the MG 151/20", "cover of the belt", "launching tube for the 21 cm rocket", "ETC 500", "ETC 50", "rack of the drop tank",
                    "door of the leg", "outer wheel door"):
            C = RLM[s["lower"]] * np.ones(M.shape)
        if note == "strut of the tailplane":
            C = RLM[s["lower"]] * np.ones(M.shape)
        nose_part = sec == "noseModel"
        if s.get("nose") and nose_part:
            C = mix(C, RLM[s["nose"]], soft(x, .80, .02) * 1.)
        if s.get("belly") and nose_part:
            C = mix(C, RLM[s["belly"]], soft(x, .80, .02) * (1 - soft(y, -.19, .03)))
        if s.get("rudder") and note in ("rudder", "horn balance of the rudder"):
            C = RLM[s["rudder"]] * np.ones(M.shape)
        if s.get("legion") and note in ("rudder", "horn balance of the rudder"):
            C = RLM["21"] * np.ones(M.shape)
            a, b = x + 5.93, y - .80
            C = mix(C, RLM["22"], ((np.minimum(np.abs(a + b), np.abs(a - b)) < .055) & (np.hypot(a, b) < .32)) * 1.)
        outer = 4.05 if self.family != "high" else 5.0
        if wing and (s.get("legion") or s.get("tips")) and N[1] * (1 if s.get("legion") else -1) > -2:
            C = mix(C, RLM["21"], (np.abs(z) > outer + .28) * (1. if s.get("legion") or N[1] < 0 else 0))
        elif wing and s.get("band") == "04" and N[1] < 0:
            C = mix(C, RLM["04"], (np.abs(z) > outer + .1) * 1.)
        if wing and note in ("wing", "aileron", "landing flap", "wing tip"):
            C = self.wing_markings(C, M, N)
            C = self.wing_lines(C, M, N, note)
        if note in ("fin", "rudder", "tailplane", "elevator", "horn balance of the rudder"):
            C = self.tail_lines(C, M, N, note)
            if note in ("fin", "rudder") and self.sensitive and not s.get("legion"):
                C = self.tail_marking(C, M, N)
        if note in ("rear fuselage", "front decking", "engine cowling", "front of the cowling", "side walls of the cockpit", "side walls of the rear cockpit", "hull behind the seat", "hull behind the seats",
                    "hull below the cockpit", "hull below the rear cockpit"):
            inside = note.startswith("side walls") and N[2] * np.mean(z) < 0
            if inside or note == "front decking" and N[0] < -.9:
                C = (RLM["02"] if self.early else RLM["66"]) * np.ones(M.shape)
                return self.wear(C * .86, M, edge, False)
            if abs(N[2]) > .25 and not nose_part:
                C = self.side_markings(C, M, N)
            C = self.hull_lines(C, M, N)
            if nose_part:
                C = self.fasteners(C, M)
                C = self.nose_details(C, M, N)
        C = self.stains(C, M, N)
        if getattr(p, "intake", False) and abs(N[0]) > .8:
            grid = .75 + .25 * (((y * 40).astype(int) + (z * 40).astype(int)) % 2)
            C = mix(C, np.array((40, 40, 40.)) * grid[..., None], soft(edge, .28, .1))
        if getattr(p, "tube", False) and abs(N[0]) > .8:
            C = np.array((38, 38, 38.)) * np.ones(M.shape)
        C = self.wear(C, M, edge, wing)
        light = 1.0 + .05 * max(N[1], 0) - .07 * max(-N[1], 0)
        return C * light

    def nose_details(self, C, M, N):
        x, y, z = (M[..., i] for i in range(3))
        gun = .155 if self.early else .19
        if N[1] > .2:  # troughs of the guns
            C = mix(C, np.array((50, 50, 50.)), ((np.abs(np.abs(z) - gun) < .030) & (x > 1.05) & (x < 1.86)) * .8)
        if abs(N[2]) > .4:  # dark field around the exhausts, and louvres
            y0 = -.10 if self.family == "emil" else -.085
            C = mix(C, np.array((66, 60, 56.)), ((np.abs(y - y0) < .065) & (x > .80) & (x < 2.0)) * .55)
            if self.family not in ("jumo", "emil"):
                C = mix(C, C * .55, ((np.abs(y - .33) < .035) & (np.abs(x - 1.72) < .055)) * .6)
        return C

    def wing_lines(self, C, M, N, note):
        x, a = M[..., 0], np.abs(M[..., 2])
        z0, l0, z1, l1 = leading(self.early)
        shift = 1. if self.family == "high" else 0
        b = np.where(a > .62, np.maximum(.62, a - shift), a)
        lead = l0 + (b - z0) * (l1 - l0) / (z1 - z0)
        if note == "wing":
            C = self.joint(C, lead - x - np.interp(b, (.6, 4.7), (.86, .46)), .30)
            slat = a > 2.50 + shift
            if N[1] > -.15:
                C = self.joint(C, np.where(slat, lead - x - np.interp(b, (2.5, 4.7), (.24, .17)), 1), .5)
            C = self.joint(C, np.where(lead - x < .24, a - 2.50 - shift, 1), .5)
            for r in (1.0, 1.46, 1.95, 2.45, 2.95, 3.45, 3.95, 4.3):
                C = self.joint(C, a - r - shift * (r > 1.2), .17)
            if N[1] < 0:
                C = self.gear_well(C, M, shift)
                C = mix(C, np.array((60, 62, 60.)), ((np.abs(a - 2.31) < .04) & (np.abs(x + .30) < .11)) * (.8 if self.early else 0))
        return C

    def gear_well(self, C, M, shift):
        x, a = M[..., 0], np.abs(M[..., 2])
        wheel = np.hypot(x - .06, a - 1.58 - shift * .95) - .36
        px, pz, qx, qz = .33, .60 + shift * .95, .08, 1.50 + shift * .95
        t = np.clip(((x - px) * (qx - px) + (a - pz) * (qz - pz)) / ((qx - px) ** 2 + (qz - pz) ** 2), 0, 1)
        leg = np.hypot(x - px - t * (qx - px), a - pz - t * (qz - pz)) - .13
        d = np.minimum(wheel, leg)
        C = mix(C, RLM["02"] * .50, soft(-d, 0, .02))
        C = mix(C, RLM["02"] * .28, soft(-d, .06, .08) * .8)
        return self.joint(C, d, .5)

    def tail_lines(self, C, M, N, note):
        x, y, a = M[..., 0], M[..., 1], np.abs(M[..., 2])
        if note == "fin":
            for h in (.80, 1.06, 1.32):
                C = self.joint(C, y - h, .15)
        if note in ("rudder", "elevator"):  # fabric over ribs
            r = (y if note == "rudder" else a) % .17 - .085
            C = mix(C, C * 1.08, (np.abs(r) < .012) * .7)
            C = mix(C, C * .90, (np.abs(r - .02) < .012) * .7)
        if note == "tailplane":
            for r in (.5, .95):
                C = self.joint(C, a - r, .16)
        return C

    # -------------------------------------------------------------- everything
    def glass(self, p, M, N, edge, X):
        """Panes are holes with a few light streaks, so that the cockpit shows; frames are opaque."""
        x, y, z = (M[..., i] for i in range(3))
        inner = N @ (p.P.mean(0) / 16 - (-1, .4, 0)) < 0
        frame = RLM["66"] * .9 * np.ones(M.shape) if inner else self.camouflage(M, np.array((0, 1, 0)), True)
        kind = p.kind
        width = {"front": .62, "windscreen": .5, "erla": .42, "rear": .42, "trainer": .42}.get(kind, .46)
        bar = edge < width
        if kind in ("square", "rounded"):
            bar |= np.abs(x + .98) < .020
            if kind == "square":
                bar |= np.abs(x + .74) < .012
        if kind == "trainer":
            bar |= np.abs(x + 2.0) < .018
        if kind == "erla":
            bar |= np.abs(x + 1.62) < .020
        streak = ((x * 9 + y * 11) % 5.2 < .30) & (noise(M + 5, 3) > .42)
        C = np.where(bar[..., None], frame, np.array((196, 210, 214.)))
        return np.dstack([C, np.where(bar | streak & ~inner, 255, 0)])

    def spinner(self, M):
        s = self.s["spinner"]
        C = RLM[s[0]] * np.ones(M.shape)
        hub = {"jumo": 0., "late": 0., "kurfuerst": 0., "emil": .025}.get(self.family, .078)
        angle = np.arctan2(M[..., 1] - hub, M[..., 2])
        x = M[..., 0]
        if len(s) == 3:
            turn = (angle / (2 * np.pi) + (x - 2.2) * 2.6) % 1
            return mix(C, RLM[s[1]], (turn < .26) * 1.)
        if len(s) == 2:
            return mix(C, RLM[s[1]], ((angle > 0) & (angle < np.pi / 1.5) | (x > 2.56)) * 1.)
        return C

    def colour(self, p, X, N, edge):
        M, mat = X / 16, p.mat
        x, y, z = (M[..., i] for i in range(3))
        one = np.ones(M.shape)
        if mat == "glass":
            return self.glass(p, M, N, edge, X)
        if mat == "paint":
            return self.sheet(p, M, N, edge)
        dark = 1 - .18 * (edge < .22)[..., None]
        grain = 1 + (noise(M + 4, 30)[..., None] - .5) * .14
        if mat == "spinner":
            return self.wear(self.spinner(M), M, edge, False)
        if mat == "blade":
            C = RLM["70"] * one
            r = np.hypot(y, z)
            return self.wear(mix(C, np.array((120, 122, 120.)), soft(fbm(M * 2, 9), .62, .08) * .5), M, edge, False)
        if mat in ("interior", "seat"):
            return (RLM["02"] if self.early or mat == "seat" and self.family == "fritz" else RLM["66"]) * (1.05 if mat == "seat" else .9) * grain * dark
        if mat == "panel":
            C = RLM["66"] * .8 * one
            if abs(N[0]) > .7:
                u, v = (z + .5) % .105 - .0525, (y + .5) % .105 - .0525
                d = np.hypot(u, v)
                C = mix(C, np.array((22, 22, 22.)), (d < .042) * 1.)
                C = mix(C, np.array((170, 170, 160.)), ((d < .042) & (np.abs(u - v * .6) < .007) & (v > -.01)) * 1.)
            return C
        if mat == "tyre":
            r = np.hypot(x - p.P[:, 0].mean() / 16, 0)
            return np.array((48, 47, 46.)) * grain * (1 - .12 * ((np.arctan2(y, x) * 30 % 1) < .3)[..., None])
        if mat == "hub":
            return np.array((74, 76, 74.)) * grain * dark
        if mat == "gear":
            return RLM["02"] * grain * dark
        if mat == "exhaust":
            return mix(np.array((92, 72, 60.)) * one, np.array((52, 48, 46.)), fbm(M + 1, 14)) * grain * (.35 if N[0] < -.8 else 1)
        if mat == "gun":
            return np.array((58, 59, 62.)) * grain * (.55 if N[0] > .8 else 1)
        if mat == "tank":
            C = self.wear(RLM["65" if self.early else "76"] * one, M, edge, False)
            for at in (.42, -.20, -.95):
                C = self.joint(C, x - at, .35)
            return mix(C, RLM["04"], (np.abs(x - .30) < .03) * (abs(N[2]) > .6) * 0)
        if mat == "metal":
            return np.array((128, 130, 130.)) * grain * dark
        if mat == "wire":
            return np.array((52, 52, 52.)) * one
        return np.array((44, 45, 46.)) * grain * dark  # dark


def skin(kind, name, sensitive=False):
    m, height = plane(family_of(kind))
    parts = [p for v in m.sections.values() for p in v]
    return paint(parts, W, height, Painter(kind, name, sensitive).colour, state_of(kind, name))
