"""Paint of the Bf 110: the painter of the Bf 109 for colours, patterns and wear, with the codes, markings, panel lines and schemes of the Bf 110.

Everything is painted by its position on the plane, in metres: x forward, y up, z to the right.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parents[1]))
from camouflage import mix  # noqa: E402
from markings import number  # noqa: E402
from vehicle_kit import fbm, noise  # noqa: E402

from model import ENGINE, HUB, SHARES  # noqa: E402  of this folder, and so takes the painter of the Bf 109 its model from here

spec = importlib.util.spec_from_file_location("bf_109_paint", Path(__file__).resolve().parents[1] / "bf_109/paint.py")
bf = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bf)
W = bf.W = 512  # width of the texture in units
RLM, S, scheme, soft = bf.RLM, bf.S, bf.scheme, bf.soft
RLM["77"] = np.array((176., 182., 184.))
DARK, LIGHT, BRITAIN, GREY, DESERT, SPOTTED, WINTER = S(bf.DARK, ink="77"), bf.LIGHT, bf.BRITAIN, bf.GREY, bf.DESERT, bf.SPOTTED, bf.WINTER
BLACK = scheme(("22",), "22", ink="77", night=True)  # night fighters until 1942
WAVES = scheme(("76",), "76", "soft", .50, ("75",), over="75")  # light grey night fighters from 1943
SQUIGGLE = scheme(("74", "75"), "76", "soft", .50, ("70", "71"), over="70")  # with green lines sprayed over the grey in Russia
WHITE, YELLOW, RED, INK, BLUE, GREEN = ("21", "22"), ("04", "22"), ("23", "21"), ("22", "21"), ("24", "21"), ("25", "21")

# code: wing, letter of the aircraft, Staffel; letter: fill and outline of the aircraft's own letter; ink: colour of the others; mouth, wasp, flash: pictures on the nose; cowl, belly: yellow engines or only their
# undersides; rudder, band, tips: identification colours; dark: right wing black below, which told the flak a friend at night
SCHEMES = {
    "b1": {"dark": S(DARK, code=("L1", "B", "H"), letter=WHITE, cross="wide")},
    "b2": {"dark": S(DARK, code=("L1", "D", "K"), letter=YELLOW, cross="wide")},
    "b3": {"dark": S(DARK, code=("", "5", ""), letter=WHITE, cross="wide")},
    "c1": {"dark": S(DARK, code=("M8", "D", "H"), letter=WHITE, cross="wide"), "light": S(LIGHT, code=("2N", "K", "K"), letter=RED, cross="wide")},
    "c2": {"light": S(LIGHT, code=("3U", "G", "N"), letter=WHITE, cross="wide", spinner=("70", "21")), "dark": S(DARK, code=("M8", "A", "C"), letter=GREEN, cross="wide")},
    "c3": {"light": S(LIGHT, code=("A2", "B", "L"), letter=YELLOW, cross="wide"), "mottled": S(BRITAIN, code=("3U", "H", "M"), letter=WHITE, cross="wide", cowl="04")},
    "c4": {"mottled": S(BRITAIN, code=("M8", "C", "M"), letter=WHITE, cross="wide", spinner=("21",)), "shark": S(BRITAIN, code=("M8", "I", "P"), letter=YELLOW, cross="wide", mouth=True, spinner=("70", "21")),
           "wasp": S(GREY, code=("2N", "A", "P"), letter=YELLOW, cross="wide", wasp=True), "black": S(BLACK, code=("L1", "D", "H"), letter=("77", "21"), cross="wide", band="21", spinner=("70", "21"))},
    "c4b": {"mottled": S(BRITAIN, code=("S9", "C", "K"), letter=RED, cross="wide"), "grey": S(GREY, code=("S9", "N", "H"), letter=WHITE, cross="wide", belly="04", band="04")},
    "c5": {"mottled": S(BRITAIN, code=("5F", "C", "M"), letter=WHITE, cross="wide")},
    "c6": {"mottled": S(BRITAIN, code=("S9", "T", "H"), letter=WHITE, cross="wide")},
    "c7": {"grey": S(GREY, code=("3U", "L", "R"), letter=WHITE, cross="wide", spinner=("70", "21"))},
    "d0": {"light": S(LIGHT, code=("M8", "E", "H"), letter=WHITE, cross="wide")},
    "d1": {"light": S(LIGHT, code=("M8", "B", "H"), letter=WHITE, cross="wide"), "black": S(BLACK, code=("G9", "G", "A"), letter=("25", "77"), cross="wide", flash=True, spinner=("22",))},
    "d2": {"mottled": S(BRITAIN, code=("M8", "F", "L"), letter=YELLOW, cross="wide")},
    "d3": {"shark": S(BRITAIN, code=("M8", "A", "P"), letter=YELLOW, cross="wide", mouth=True, cowl="04", rudder="04", spinner=("70", "21")),
           "spotted": S(SPOTTED, code=("3U", "G", "S"), letter=RED, cross="wide", band="21", spinner=("70", "23"))},
    "d4": {"grey": S(GREY, code=("4U", "B", "L"), letter=YELLOW, cross="wide")},
    "e1": {"grey": S(GREY, code=("S9", "I", "C"), letter=GREEN, cross="wide", belly="04", band="04"), "black": S(BLACK, code=("3C", "A", "R"), letter=("77", "21"), cross="wide", flash=True, spinner=("22", "21"))},
    "e2": {"grey": S(GREY, code=("S9", "D", "P"), letter=WHITE, cross="wide", belly="04", band="04", wasp=True), "desert": S(DESERT, code=("3U", "G", "S"), letter=RED, cross="wide", band="21", tips="21", spinner=("70", "23"))},
    "e3": {"desert": S(DESERT, code=("4U", "X", "K"), letter=RED, cross="wide", band="21", tips="21"), "grey": S(GREY, code=("5F", "K", "H"), letter=WHITE, cross="wide", band="04")},
    "f1": {"grey": S(GREY, code=("2N", "F", "M"), letter=WHITE, cross="wide", belly="04", band="04", wasp=True)},
    "f2": {"squiggle": S(SQUIGGLE, code=("2N", "B", "R"), letter=WHITE, cross="wide", belly="04", band="04", wasp=True, tips="04"), "winter": S(WINTER, code=("LN", "L", "R"), letter=INK, cross="wide", tips="04"),
           "grey": S(GREY, code=("LN", "F", "R"), letter=WHITE, cross="wide", spinner=("70", "21"))},
    "f3": {"grey": S(GREY, code=("4N", "E", "H"), letter=WHITE, cross="thin", band="04")},
    "f4": {"waves": S(WAVES, code=("G9", "F", "Z"), letter=INK, cross="thin", flash=True), "black": S(BLACK, code=("3C", "B", "S"), letter=("23", "77"), cross="thin", flash=True, spinner=("22",)),
           "day": S(GREY, code=("3C", "H", "R"), letter=YELLOW, cross="thin", flash=True)},
    "g2": {"grey": S(GREY, code=("2N", "V", "M"), letter=WHITE, cross="thin", band="04", spinner=("70", "21", "spiral")), "winter": S(WINTER, code=("S9", "K", "N"), letter=RED, cross="thin", tips="04")},
    "g2r3": {"grey": S(GREY, code=("3U", "C", "R"), letter=YELLOW, cross="thin", band="23", spinner=("70", "21", "spiral"))},
    "g3": {"grey": S(GREY, code=("Q1", "V", "B"), letter=WHITE, cross="thin", band="04", spinner=("70", "25"))},
    "g4": {"waves": S(WAVES, code=("D5", "R", "L"), letter=YELLOW, cross="thin", flash=True, spinner=("21",)), "dark": S(WAVES, code=("2Z", "O", "P"), letter=RED, cross="open", dark=True, flash=True, spinner=("22",)),
           "day": S(GREY, code=("G9", "E", "N"), letter=WHITE, cross="thin", flash=True, spinner=("70", "21", "spiral"))},
}
bf.SCHEMES = SCHEMES
for _schemes in SCHEMES.values():
    for _s in _schemes.values():
        _s.setdefault("spinner", ("70",))
family_of, state_of, plane = bf.family_of, bf.state_of, bf.plane

HULL = ("nose", "rear fuselage", "hull below the cockpit", "side walls of the cockpit", "tail", "longer tail with a dinghy", "edge of the gunner's place", "rail below the windscreen")
NACELLE = ("engine cowling", "nacelle with the wheel bay", "supercharger intake", "tropical dust filter")
WING = ("wing", "wing tip", "wing root", "landing flap", "aileron")
TAILPLANE, FINS = ("tailplane", "elevator"), ("fin", "rudder")
CROSS = -3.90  # of the fuselage


class Painter(bf.Painter):
    def camouflage(self, M, N, wing, line=None):
        """line: height where the upper colours end, for sides."""
        s = self.s
        low, top = RLM[s["lower"]] * np.ones(M.shape), self.top_colour(M)
        if s.get("night"):
            return low * (1 + .10 * (fbm(M + 5, 1.5) - .5))[..., None]
        if wing:
            return mix(low, top, (N[1] > -.15) * 1.)
        y = M[..., 1]
        if s["side"] == "hard":
            return mix(low, top, soft(y, line, .008))
        line = line + (fbm(M * (1, .4, .4) + 2, 1.6) - .5) * .26
        C = mix(low, top, soft(y, line, .16))
        for i, c in enumerate(s["mottle"]):
            spots = soft(fbm(M + 11 * i + self.seed, 4.6), .575, .10) * soft(y, line - .68, .36)
            C = mix(C, RLM[c], spots * .62 * (1 - soft(y, line, .16)))
        return C

    # -------------------------------------------------------------- markings
    def side_markings(self, C, M, N):
        s, x, y = self.s, M[..., 0], M[..., 1]
        u = -1 if N[2] < 0 else 1
        mid = .355
        if s.get("band"):
            C = mix(C, RLM[s["band"]] * .97, (np.abs(x + 5.92) < .24) * 1.)
        C = self.balkenkreuz(C, x - CROSS, y - mid, .40, s["cross"])
        wing, own, staffel = s["code"]
        ink, h = RLM[s.get("ink", "22")], 1.12
        fill, outline = s["letter"]
        if not wing:  # schools used numbers, in front of the cross
            return number(C, own, RLM[fill], RLM[outline], u * (x - CROSS) + .95, y - mid, h)
        C = number(C, wing, ink, None, u * (x - CROSS) + .98, y - mid, h)
        C = number(C, own, RLM[fill], RLM[outline], u * (x - CROSS) - .76, y - mid, h)
        return number(C, staffel, ink, None, u * (x - CROSS) - 1.27, y - mid, h)

    def tail_marking(self, C, M, N):
        q = M.copy()
        q[..., 0] += 7.33 - (5.36 if self.early else 5.42)
        q[..., 1] += (1.02 if self.early else 1.10) - .90
        return super().tail_marking(C, q, N)

    def wing_markings(self, C, M, N):
        s, u, v = self.s, np.abs(M[..., 2]) - 5.72, M[..., 0] + .20
        if N[1] > 0:
            return self.balkenkreuz(C, u, v, .58, s["cross"] if s["cross"] != "wide" else "thin")
        if s.get("dark"):
            C = mix(C, RLM["22"], (M[..., 2] > .5) * 1.)
        return self.cross(C, u, v, .58, "wide" if s["cross"] == "wide" else "thin")

    def nose_art(self, C, M, N):
        s, x, y = self.s, M[..., 0], M[..., 1]
        if abs(N[2]) < .12:
            return C
        if s.get("mouth"):  # the shark of II./ZG 76
            at, half = np.interp(x, (2.15, 2.8, 3.95), (.16, -.04, .10)), np.interp(x, (2.15, 2.5, 3.3, 3.95), (0, .10, .19, .07))
            d = half - np.abs(y - at)
            tooth = (1 - np.abs((x % .17) / .085 - 1)) * np.minimum(half * .78, .13)
            C = mix(C, RLM["22"], (d > -.018) * 1.)
            C = mix(C, RLM["23"], (d > 0) * 1.)
            C = mix(C, RLM["21"], ((d > .004) & (d < tooth)) * 1.)
            eye = np.hypot(x - 2.95, (y - .40) * 1.25)
            C = mix(C, RLM["21"], (eye < .085) * 1.)
            C = mix(C, RLM["22"], ((eye > .075) & (eye < .10) | (eye < .038)) * 1.)
        if s.get("wasp"):  # the wasp of ZG 1
            a, b = (x - 2.95) * .97 + (y - .20) * .24, (y - .20) * .97 - (x - 2.95) * .24
            body = np.hypot(a / .62, b / (.125 + .02 * np.sin(a * 5)))
            wing = np.hypot((a + .18) * .8 + (b - .22) * .6, ((b - .22) * .8 - (a + .18) * .6) * 2.9)
            C = mix(C, RLM["22"], (wing < .295) * .9)
            C = mix(C, RLM["21"], (wing < .27) * .9)
            C = mix(C, RLM["22"], (body < 1.14) * 1.)
            C = mix(C, RLM["04"], ((body < 1) & ((a % .19 > .075) | (a > .38)) & (np.hypot(a - .47, b - .03) > .035)) * 1.)
        if s.get("flash"):  # badge of the night fighters: a lightning bolt on a shield
            u, v = x - 2.62, y - .22
            shield = np.maximum(np.abs(u) * 1.15, np.where(v < 0, np.hypot(u * 1.1, v), np.abs(v)))
            C = mix(C, RLM["21"], (shield < .155) * 1.)
            C = mix(C, np.array((70., 92., 128.)), (shield < .135) * 1.)
            bolt = np.abs(u - .35 * v - .045 * np.where(v > .02, 1, -1)) < .026
            C = mix(C, RLM["23"], (bolt & (shield < .135)) * 1.)
        return C

    # -------------------------------------------------------------- lines and dirt
    def hull_lines(self, C, M, N):
        x, y = M[..., 0], M[..., 1]
        for at in (-6.90, -6.32, -5.62, -4.96, -4.30, -3.64, -2.98, -2.34, -1.76, -1.25, 1.50, 2.10, 2.72, 3.34):
            C = self.joint(C, x - at, .34 if at in (-6.90, -1.25, 1.50, 3.34) else .20)
        if abs(N[2]) > .5:
            C = self.joint(C, np.where(x < -1.25, y - .36, 1), .20)
            left = N[2] < 0
            for cx, cy, w, h, on in ((2.42, .32, .28, .17, True), (-2.05, .28, .20, .17, left), (-.95, .16, .14, .22, left), (.55, -.10, .09, .07, True), (-2.66, .05, .09, .07, not left), (-6.05, .33, .10, .08, True)):
                if on:
                    C = self.joint(C, np.maximum(np.abs(x - cx) - w, np.abs(y - cy) - h), .42)
        if N[1] > .3:  # troughs of the upper machine guns
            C = mix(C, np.array((50, 50, 50.)), ((np.abs(np.abs(M[..., 2]) - .115) < .026) & (x > 3.30)) * .8)
        return C

    def nacelle_lines(self, C, M, N):
        x, y = M[..., 0], M[..., 1]
        for at in (.84, 1.20, 2.14, -.10):
            C = self.joint(C, x - at, .36 if at in (.84, 2.14) else .22)
        if abs(N[2]) > .35:
            for h in (.20, -.30):
                C = self.joint(C, np.where(x > .84, y - h, 1), .34)
            d = np.hypot((x + .07) % .14 - .07, np.minimum(np.abs(y - .17), np.abs(y + .27)))
            C = mix(C, C * .6, ((d < .011) & (x > .88) & (x < 2.3)) * .7)
            C = mix(C, np.array((60, 55, 52.)), ((np.abs(y - .02 - HUB[self.family]) < .085) & (x > 1.1) & (x < 2.12)) * .45)
        return C

    def bay(self, C, M, N):
        x, a = M[..., 0], np.abs(np.abs(M[..., 2]) - ENGINE)
        d = np.maximum(np.abs(x + .11) - .94, a - .33)
        C = mix(C, RLM["02"] * .45, soft(-d, 0, .02))
        C = mix(C, RLM["02"] * .26, soft(-d, .05, .08) * .8)
        return C

    def stains(self, C, M, N):
        x, y, a = M[..., 0], M[..., 1], np.abs(np.abs(M[..., 2]) - ENGINE)
        soot = np.exp(-((a - .52) / .15) ** 2) * np.interp(x, (-1.9, -.6, 1.15, 1.35), (.05, .30, .62, 0)) * (np.abs(M[..., 2]) > 1.2)
        C = mix(C, np.array((52, 48, 46.)), np.clip(soot, 0, 1) * (.65 + .5 * fbm(M * (.4, 1.4, 1), 5)))
        oil = soft(fbm(M * (.35, 1, 1.6) + 5, 5), .60, .12) * (N[1] < -.3) * (a < .45) * (x > -1.9) * (x < 2.3)
        return mix(C, np.array((52, 46, 40.)), oil * .35)

    def wing_lines(self, C, M, N, note):
        x, z = M[..., 0], M[..., 2]
        a = np.abs(z)
        if note in ("aileron", "landing flap"):
            return mix(C, C * .92, ((a % .30) < .012) * (.8 if note == "aileron" else .4))
        lead = np.interp(a, (.7, 1.7, 7.95, 8.14), (1.27, 1.16, .475, .33))
        trail = np.interp(a, (.7, 7.95, 8.14), (-2.03, -.775, -.60))
        for share in (.15, .40, SHARES[-1] - .012):
            C = self.joint(C, x - lead - share * (trail - lead), .26)
        for r in (1.05, 1.52, 2.96, 3.62, 4.25, 4.74, 5.35, 6.0, 6.65, 7.3, 7.9):
            C = self.joint(C, a - r, .34 if r in (1.05, 2.96) else .18)
        slat = np.maximum(np.abs(a - 6.33) - 1.62, x - lead - .17 * (trail - lead))  # automatic slats in front of the ailerons
        if N[1] > -.15:
            C = self.joint(C, np.where(a > 4.6, x - lead - .17 * (trail - lead), 1), .5)
            C = mix(C, C * .9, (np.abs(slat) < .01) * .3)
        for cz in (1.35, 3.9):  # fuel tanks behind and in front of the spar
            C = self.joint(C, np.maximum(np.abs(a - cz) - .17, np.abs(x + .55 if cz < 2 else x + .30) - .20), .36)
        light = (np.abs(z + 3.22) < .17) & (x > lead - .07)  # landing light in the left wing
        return mix(C, np.array((206, 214, 214.)), light * .9)

    def tail_lines(self, C, M, N, note):
        x, y, a = M[..., 0], M[..., 1], np.abs(M[..., 2])
        if note in ("rudder", "elevator"):  # fabric over ribs
            r = (y if note == "rudder" else a) % .19 - .095
            C = mix(C, C * 1.08, (np.abs(r) < .012) * .7)
            C = mix(C, C * .90, (np.abs(r - .02) < .012) * .7)
            if note == "rudder":
                C = self.joint(C, np.maximum(np.abs(x + 7.86) - .06, np.abs(y - .62) - .22), .4)
        elif note == "fin":
            C = self.joint(C, y - .80, .18)
        else:
            for r in (.55, 1.1, 1.65):
                C = self.joint(C, a - r, .16)
        return C

    # -------------------------------------------------------------- everything
    def sheet(self, p, M, N, edge):
        s, note, x, y, z = self.s, p.note, *(M[..., i] for i in range(3))
        light = 1 + .05 * max(N[1], 0) - .07 * max(-N[1], 0)
        if note in HULL:
            if note in ("side walls of the cockpit", "edge of the gunner's place") and N[2] * np.mean(z) < 0 or note == "rear fuselage" and N[0] > .8:
                return self.wear((RLM["02"] if self.early else RLM["66"]) * .88 * np.ones(M.shape), M, edge, False)
            line = -.12 + s["line"] * 1.5 + np.interp(x, (-7, -4, 1.5, 3.9), (.05, 0, 0, -.22))
            C = self.camouflage(M, N, False, line)
            if abs(N[2]) > .22 and np.mean(x) < -1.2:
                C = self.side_markings(C, M, N)
            C = self.hull_lines(C, M, N)
            if note == "nose":
                C = self.nose_art(C, M, N)
        elif note in NACELLE:
            C = self.camouflage(M, N, False, -.18 + s["line"] * .95 + np.interp(x, (-1.95, -.9, .3), (-.42, -.25, 0)))
            if s.get("cowl"):
                C = mix(C, RLM[s["cowl"]], soft(x, .84, .01) * 1.)
            if s.get("belly"):
                C = mix(C, RLM[s["belly"]], soft(x, .84, .01) * (1 - soft(y, -.30, .03)) * .95)
            C = self.nacelle_lines(C, M, N)
            if note == "nacelle with the wheel bay" and N[1] < -.5:
                C = self.bay(C, M, N)
        elif note in WING:
            C = self.camouflage(M, N, True)
            if s.get("tips") and N[1] < 0:
                C = mix(C, RLM[s["tips"]], (np.abs(z) > 6.95) * 1.)
            if note != "wing root":
                C = self.wing_markings(C, M, N)
            C = self.wing_lines(C, M, N, note)
        elif note in TAILPLANE:
            C = self.tail_lines(self.camouflage(M, N, True), M, N, note)
        elif note in FINS:
            C = self.camouflage(M, N, False, -1. if s["line"] < .1 else 1.45)
            if s.get("rudder") and note == "rudder":
                C = RLM[s["rudder"]] * np.ones(M.shape)
            C = self.tail_lines(C, M, N, note)
            if self.sensitive and N[2] * np.mean(z) > 0:
                C = self.tail_marking(C, M, N)
        elif note in ("aerial mast", "bow of the hood"):
            C = self.camouflage(M, np.array((0, 1, 0)), True)
        else:  # everything below wings and fuselage
            C = RLM[s["lower"]] * np.ones(M.shape)
            if "cover of the wheel bay" in note and N[2] * np.mean(z - np.sign(z) * ENGINE) * np.mean(z) < 0:
                C = RLM["02"] * np.ones(M.shape)
        C = self.stains(C, M, N)
        if getattr(p, "intake", False) and abs(N[0]) > .8:
            grid = .75 + .25 * (((y * 40).astype(int) + (z * 40).astype(int)) % 2)
            C = mix(C, np.array((40, 40, 40.)) * grid[..., None], soft(edge, .28, .1))
        if getattr(p, "tube", False) and abs(N[0]) > .8:
            C = np.array((38, 38, 38.)) * np.ones(M.shape)
        return self.wear(C, M, edge, False) * light

    def glass(self, p, M, N, edge, X):
        x, y = M[..., 0], M[..., 1]
        inner = N @ (p.P.mean(0) / 16 - (.4, .6, 0)) < 0
        frame = RLM["02" if self.early else "66"] * .9 * np.ones(M.shape) if inner else self.camouflage(M, np.array((0, 1, 0)), True)
        bar = edge < {"front": .62}.get(p.kind, .46)
        streak = ((x * 9 + y * 11) % 5.2 < .30) & (noise(M + 5, 3) > .42)
        C = np.where(bar[..., None], frame, np.array((196, 210, 214.)))
        return np.dstack([C, np.where(bar | streak & ~inner, 255, 0)])

    def spinner(self, M):
        q = M.copy()
        q[..., 0] -= .40
        q[..., 1] += {"db601": .078}.get(self.family, 0) - HUB[self.family]
        q[..., 2] += ENGINE
        return super().spinner(q)

    def colour(self, p, X, N, edge):
        grain = 1 + (noise(X / 16 + 4, 30)[..., None] - .5) * .14
        if p.mat == "radar":
            return np.array((172, 178, 180.)) * grain
        if p.mat == "ammo":
            return np.array((92, 94, 78.)) * grain * (1 - .25 * (edge < .25)[..., None])
        if p.mat == "radio":
            C = np.array((58, 60, 62.)) * grain * (1 - .3 * (((X[..., 2] + .01) % 3.4 < .3) | ((X[..., 1] + 1) % 3.2 < .3))[..., None])
            d = np.hypot((X[..., 2]) % 3.4 - 1.8, (X[..., 1] + 1) % 3.2 - 1.8)
            return mix(C, np.array((168, 168, 158.)), (np.abs(d - .8) < .22) * .7)
        return super().colour(p, X, N, edge)


bf.Painter = Painter
skin = bf.skin
