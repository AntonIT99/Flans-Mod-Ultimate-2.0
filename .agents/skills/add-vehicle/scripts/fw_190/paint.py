"""Paint of the Fw 190: the painter of the Bf 109 for colours, patterns and wear, with the markings, panel lines and schemes of the Fw 190.

Everything is painted by its position on the plane, in metres: x forward, y up, z to the right.
"""
import copy
import importlib.util
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parents[1]))
from camouflage import mix  # noqa: E402
from markings import number  # noqa: E402
from vehicle_kit import fbm, noise  # noqa: E402

from model import AIR, FAMILIES, HEAVY, HUB  # noqa: E402  of this folder, and so takes the painter of the Bf 109 its model from here

spec = importlib.util.spec_from_file_location("bf_109_paint", Path(__file__).resolve().parents[1] / "bf_109/paint.py")
bf = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bf)
RLM, S, scheme, soft, W = bf.RLM, bf.S, bf.scheme, bf.soft, bf.W
GREY, WINTER, LATE, LAST = bf.GREY, bf.WINTER, bf.LATE, bf.LAST
WHITE, YELLOW, RED, BLACK, BLUE, GREEN = bf.WHITE, bf.YELLOW, bf.RED, bf.BLACK, bf.BLUE, ("25", "21")
FOREST = scheme(("70", "80"), "76", "soft", .36, ("80", "70"))  # greens of JG 54 in Russia
DESERT = scheme(("79",), "78", "soft", .12, over="80")
NIGHT = scheme(("74", "75"), "22", "soft", .40)  # undersides and sides black, for raids at night
SPIRAL = ("70", "21", "spiral")

# keys as for the Bf 109, and nose: also stripes or black; defence: red undersides with white stripes; eagle: black wing behind the exhausts
SCHEMES = {
    "a1": {"grey": S(GREY, number=("7", *WHITE), cross="wide", belly="04", rudder="04", spinner=("70",))},
    "a2": {"grey": S(GREY, number=("5", *BLACK), cross="wide", belly="04", rudder="04", spinner=("70", "21"))},
    "a3": {"grey": S(GREY, number=("13", *YELLOW), cross="wide", belly="04", rudder="04", spinner=("70",)), "eagle": S(GREY, number=("2", *WHITE), cross="wide", eagle=True, belly="04", rudder="04", spinner=("70",))},
    "a4": {"grey": S(GREY, number=("4", *RED), cross="wide", belly="04", rudder="04", spinner=("70", "21")), "forest": S(FOREST, number=("9", *WHITE), cross="wide", band="04", belly="04", spinner=("70",)),
           "winter": S(WINTER, number=("10", *BLACK), cross="wide", band="04", belly="04", spinner=("70",))},
    "a5": {"grey": S(GREY, number=("8", *BLACK), cross="thin", belly="04", spinner=("70", "21")), "forest": S(FOREST, number=("5", *BLACK), cross="thin", band="04", belly="04", spinner=("70",)),
           "winter": S(WINTER, number=("3", *RED), cross="thin", band="04", belly="04", spinner=("70",))},
    "a6": {"grey": S(GREY, number=("15", *YELLOW), cross="thin", spinner=SPIRAL), "forest": S(FOREST, number=("1", *WHITE), cross="thin", band="04", spinner=("70",))},
    "a6r1": {"grey": S(GREY, number=("11", *WHITE), cross="thin", nose="04", spinner=("70", "21"))},
    "a7": {"grey": S(GREY, number=("6", *BLUE), cross="thin", spinner=SPIRAL), "stripes": S(GREY, number=("10", *WHITE), cross="thin", nose="stripes", band="23", spinner=("70",))},
    "a8": {"grey": S(GREY, number=("12", *RED), cross="thin", band="23", spinner=SPIRAL), "late": S(LATE, number=("7", *YELLOW), cross="open", state="a8late", spinner=SPIRAL),
           "winter": S(WINTER, number=("2", *BLACK), cross="thin", band="04", belly="04", spinner=("70",))},
    "a8r2": {"black": S(GREY, number=("13", *BLACK), cross="thin", nose="22", band="21", spinner=SPIRAL)},
    "a9": {"grey": S(GREY, number=("14", *WHITE), cross="open", spinner=SPIRAL), "last": S(LAST, number=("5", *RED), cross="open", band="04", spinner=SPIRAL)},
    "d9": {"late": S(LATE, number=("4", *BLACK), cross="open", spinner=SPIRAL), "last": S(LAST, number=("15", *YELLOW), cross="open", band="04", state="d9late", spinner=SPIRAL),
           "red": S(LATE, number=("1", *RED), cross="open", defence=True, state="d9late", spinner=("70",))},
    "d11": {"red": S(LAST, number=("4", *RED), cross="open", defence=True, spinner=("70",)), "late": S(LATE, number=("6", *WHITE), cross="open", spinner=SPIRAL)},
    "d13": {"last": S(LAST, number=("10", *YELLOW), cross="open", band="21", spinner=SPIRAL)},
    "f1": {"grey": S(GREY, number=("3", *GREEN), cross="wide", belly="04", spinner=("70",))},
    "f2": {"grey": S(GREY, number=("7", *BLACK), cross="thin", band="04", belly="04", spinner=("70",)), "winter": S(WINTER, number=("11", *BLUE), cross="thin", band="04", belly="04", spinner=("70",))},
    "f3": {"grey": S(GREY, number=("9", *YELLOW), cross="thin", band="04", belly="04", spinner=("70",)), "desert": S(DESERT, number=("4", *WHITE), cross="thin", band="21", tips="21", spinner=("70",))},
    "f8": {"grey": S(GREY, number=("5", *WHITE), cross="thin", band="04", belly="04", spinner=SPIRAL), "late": S(LATE, number=("3", *YELLOW), cross="open", band="04", spinner=SPIRAL),
           "winter": S(WINTER, number=("8", *GREEN), cross="thin", band="04", belly="04", spinner=("70",))},
    "f9": {"last": S(LAST, number=("2", *BLACK), cross="open", band="04", spinner=SPIRAL)},
    "g1": {"grey": S(GREY, number=("6", *WHITE), cross="wide", belly="04", spinner=("70",))},
    "g2": {"grey": S(GREY, number=("12", *BLACK), cross="thin", belly="04", spinner=("70",)), "night": S(NIGHT, number=("8", *RED), cross="thin", spinner=("70",))},
    "g3": {"desert": S(DESERT, number=("1", *RED), cross="thin", band="21", tips="21", spinner=("70",)), "grey": S(GREY, number=("14", *BLUE), cross="thin", spinner=("70",))},
    "g8": {"grey": S(GREY, number=("15", *RED), cross="thin", band="04", belly="04", spinner=SPIRAL), "night": S(NIGHT, number=("2", *WHITE), cross="open", spinner=("70",))},
}
bf.SCHEMES = SCHEMES
family_of, state_of, plane = bf.family_of, bf.state_of, bf.plane
UNDERSIDE = {"ETC 501", "ER 4", "ETC 503", "ETC 50", "pod of the MK 103", "strut of the pod", "gondola of the two MG 151/20", "bulge below the gun in the wing", "launching tube for the 21 cm rocket", "door of the leg"}


class Painter(bf.Painter):
    def __init__(self, kind, name, sensitive=False):
        super().__init__(kind, name, sensitive)
        self.striped = self.s.get("nose") == "stripes"
        self.radial = self.family != "dora"
        self.back = 0 if self.radial else -.45  # how much farther back the tail lies
        self.cowl = {"short": 1.80, "long": 1.95, "dora": 2.74}[self.family]

    # -------------------------------------------------------------- markings
    def side_markings(self, C, M, N):
        s, x, y = self.s, M[..., 0], M[..., 1]
        u = -1 if N[2] < 0 else 1
        at, mid = -2.92, -.01
        if s.get("band"):
            C = mix(C, RLM[s["band"]] * .97, (np.abs(x + 4.15 - self.back * .6) < .25) * 1.)
        C = self.balkenkreuz(C, x - at, y - mid, .39, s["cross"])
        text, fill, outline = s["number"]
        return number(C, text, RLM[fill], RLM[outline], u * (x - at - .90), y - mid + .03, .86)

    def tail_marking(self, C, M, N):
        q = M.copy()  # the emblem sits farther forward and lower than on the Bf 109
        q[..., 0] += 5.33 - self.back - (5.36 if self.early else 5.42)
        q[..., 1] += (1.02 if self.early else 1.10) - .86
        return super().tail_marking(C, q, N)

    def wing_markings(self, C, M, N):
        s, u, v = self.s, np.abs(M[..., 2]) - 3.72, M[..., 0] + .18
        if N[1] > 0:
            return self.balkenkreuz(C, u, v, .44, s["cross"] if s["cross"] != "wide" else "thin")
        return self.cross(C, u, v, .46, "wide" if s["cross"] == "wide" else "thin")

    def defence(self, C, M, N):
        """Red undersides with white stripes along the flight, by which the flak knew the fighters that guarded the airfields of the jets."""
        z = np.abs(M[..., 2])
        C = mix(C, RLM["23"], (np.ones(z.shape)) * .97)
        return mix(C, RLM["21"], ((z % .52 < .11) & (z > .2)) * 1.)

    # -------------------------------------------------------------- lines and dirt
    def hull_lines(self, C, M, N):
        x, y, z = (M[..., i] for i in range(3))
        for at in (-5.00 + self.back, -4.50, -3.96, -3.44, -2.92, -2.40, -1.88, -1.35, -.62, .18, .66):
            C = self.joint(C, x - at, .34 if at in (-3.44, .66) else .20)
        front = x > .78
        if self.radial:
            for at in (1.17, self.cowl - .33, self.cowl):
                C = self.joint(C, x - at, .36)
            for h in (.33, -.02, -.47):  # panels that swing open around the engine
                C = self.joint(C, np.where(front, y - h, 1), .34)
        else:
            for at in (.98, 1.62, 2.17):
                C = self.joint(C, x - at, .34)
            for h in (.20, -.33):
                C = self.joint(C, np.where(front, y - h, 1), .34)
        C = mix(C, C * .74, np.clip(1 - np.abs(y - np.interp(x, (-5, -1.35), (.20, .33))) / .009, 0, 1) * (x < -1.35) * .45)
        if abs(N[2]) > .5:
            left = N[2] < 0
            for cx, cy, w, h, on in ((-2.18, -.02, .19, .17, left), (-.28, .20, .09, .06, not left), (-1.62, .20, .09, .06, not left), (-3.72, -.10, .12, .10, True), (.30, -.28, .07, .10, left)):
                if on:
                    C = self.joint(C, np.maximum(np.abs(x - cx) - w, np.abs(y - cy) - h), .42)
            for fx in (-.28, -1.62):  # the two fuel tanks are filled on the right
                C = mix(C, RLM["04"], ((np.abs(x - fx) < (.07 - (y - .03)) * .55) & (y > -.04) & (not left)) * .9)
        return C

    def fasteners(self, C, M):
        x, y = M[..., 0], M[..., 1]
        rows = np.minimum(np.abs(y - .30), np.abs(y + .44)) if self.radial else np.minimum(np.abs(y - .17), np.abs(y + .30))
        return mix(C, C * .6, ((np.hypot((x + .07) % .14 - .07, rows) < .011) & (x > .84) & (x < self.cowl)) * .7)

    def nose_details(self, C, M, N):
        x, y, z = (M[..., i] for i in range(3))
        if self.striped:
            angle = np.arctan2(y - HUB[self.family], z) / (2 * np.pi) * 16
            C = mix(C, np.where((np.floor(angle) % 2 > 0)[..., None], RLM["21"], RLM["22"]), soft(x, .80, .01) * 1.)
        if N[1] > .2 and self.state not in ("d11", "d13"):  # troughs in front of the guns on the engine
            C = mix(C, np.array((50, 50, 50.)), ((np.abs(np.abs(z) - .172) < .033) & (x > .84) & (x < (1.52 if self.radial else 1.75))) * .8)
        return C

    def behind_the_engine(self, C, M, N):
        """Slots that let the cooling air out, soot, and the black field that hid it on some aircraft."""
        x, y = M[..., 0], M[..., 1]
        if not self.radial or abs(N[2]) < .5:
            return C
        if self.s.get("eagle"):
            lo, hi = np.interp(x, (-.60, -.1, .78), (-.10, -.33, -.50)), np.interp(x, (-.60, -.1, .40, .78), (.10, .24, .31, .24))
            feather = ((x + .62) % .17) / .17 * np.interp(x, (-.60, .5), (.16, .05))  # the rear edge ends in feathers
            C = mix(C, RLM["22"] * 1.1, ((y > lo + feather) & (y < hi - feather * .5) & (x > -.60) & (x < .78)) * .95)
            C = mix(C, RLM["21"], ((np.hypot(x - .42, y - .17) < .035)) * 1.)
        if self.state == "a1":
            return C
        slots = (np.abs(y - .02) < .16) & (x > .17) & (x < .60) & ((x - .17) % .145 < (.045 if self.family == "short" else .02))
        return mix(C, np.array((40, 40, 40.)), slots * .85)

    def stains(self, C, M, N):
        x, y, z = (M[..., i] for i in range(3))
        side = abs(N[2]) > .35
        if self.radial:
            y0 = np.interp(x, (-2.6, .7), (-.06, -.13))
            trail = np.exp(-((y - y0) / np.interp(x, (-2.6, .7), (.20, .17))) ** 2) * np.interp(x, (-2.6, -.8, .62, .72), (0, .30, .66, 0))
            low = np.exp(-((np.abs(z) - .18) / .13) ** 2) * np.interp(x, (-2.6, .5, .64), (0, .55, 0)) * (N[1] < -.5) * (np.abs(z) < .5)
            trail = trail * side + low
        else:
            y0 = np.interp(x, (-2.2, .8), (-.08, -.20))
            trail = np.exp(-((y - y0) / np.interp(x, (-2.2, .8), (.17, .06))) ** 2) * np.interp(x, (-2.2, -.5, .9, 2.0), (0, .32, .60, 0)) * side
        C = mix(C, np.array((54, 50, 47.)), np.clip(trail, 0, 1) * (.7 + .5 * fbm(M * (.4, 1.4, 1), 5)))
        oil = soft(fbm(M * (.35, 1, 1.6) + 5, 5), .60, .12) * (N[1] < -.3) * (x > -1.6) * (x < 1.7) * (np.abs(z) < .5)
        return mix(C, np.array((52, 46, 40.)), oil * .35)

    def wing_lines(self, C, M, N, note):
        x, a = M[..., 0], np.abs(M[..., 2])
        if note != "wing":
            if note == "aileron":  # fabric over ribs
                C = mix(C, C * .92, ((a % .19) < .012) * .7)
            return C
        lead = .87 + (a - 1.0) * (.44 - .87) / 3.9
        trail = -1.33 + (a - 1.0) * (-.86 + 1.33) / 3.9
        for share in (.17, .46):  # spars
            C = self.joint(C, x - lead - share * (trail - lead), .26)
        for r in (1.15, 1.72, 2.20, 2.72, 3.20, 3.72, 4.25):
            C = self.joint(C, a - r, .18)
        hatch = np.maximum(np.abs(a - 2.46) - .20, np.abs(x + .22) - .26)
        C = self.joint(C, hatch, .45)
        C = self.joint(C, np.maximum(np.abs(a - .98) - .14, np.abs(x + .12) - .30), .35 if N[1] > 0 else 0)
        return C if N[1] > 0 else self.gear_well(C, M, 0)

    def gear_well(self, C, M, shift):
        x, a = M[..., 0], np.abs(M[..., 2])
        wheel = np.hypot(x - .50, a - .52) - .375
        leg = np.maximum(np.abs(x - .45) - np.interp(a, (.8, 1.95), (.15, .10)), np.abs(a - 1.40) - .58)
        d = np.minimum(wheel, leg)
        C = mix(C, RLM["02"] * .50, soft(-d, 0, .02))
        C = mix(C, RLM["02"] * .28, soft(-d, .06, .08) * .8)
        return self.joint(C, d, .5)

    # -------------------------------------------------------------- everything
    def sheet(self, p, M, N, edge):
        s, x, y = self.s, M[..., 0], M[..., 1]
        hull = p.note in ("rear fuselage", "front decking", "engine cowling", "side walls of the cockpit", "hull below the cockpit", "ring of the cowling", "cooling flaps")
        q = copy.copy(p)
        if p.note in UNDERSIDE:
            q.note = "ETC 500"
        keep = self.s
        # the yellow field below the engine is narrower than on the Bf 109, and stripes are painted by nose_details
        self.s = {**s, "nose": None if self.striped else s.get("nose"), "belly": None}
        C = super().sheet(q, M, N, edge)
        self.s = keep
        light = 1 + .05 * max(N[1], 0) - .07 * max(-N[1], 0)
        if p.sec == "noseModel" and s.get("belly") and not s.get("nose"):
            C = mix(C, RLM[s["belly"]] * light, soft(x, .80, .02) * (1 - soft(y, -.47 if self.radial else -.33, .03)) * .93)
        if self.striped and p.note in ("ring of the cowling", "bulge over the air duct", "cover of the MG 131"):
            C = self.nose_details(C, M, np.array((0, 0, 1.)))
        if hull and p.sec == "bodyModel" and not p.note.startswith("side walls"):
            C = self.behind_the_engine(C, M, N)
            if p.note == "front decking" and N[1] < -.25:
                C = self.gear_well(C, M, 0)
        if s.get("defence") and N[1] < -.30 and p.note != "door of the leg" and (hull or p.note in ("wing", "wing tip", "aileron", "landing flap", "tailplane", "elevator", "wing root") or p.note in UNDERSIDE):
            D = self.wear(self.defence(C, M, N), M, edge, False) * light
            if p.note in ("wing", "aileron", "wing tip", "landing flap"):
                D = self.wing_lines(self.wing_markings(D, M, N), M, N, p.note)
            if p.note == "front decking":
                D = self.gear_well(D, M, 0)
            C = self.stains(D, M, N)
        return C

    def glass(self, p, M, N, edge, X):
        """The hood is one piece behind its front frame; its thin rear end is sheet metal."""
        x, y = M[..., 0], M[..., 1]
        inner = N @ (p.P.mean(0) / 16 - (-1.3, .4, 0)) < 0
        frame = RLM["66"] * .9 * np.ones(M.shape) if inner else self.camouflage(M, np.array((0, 1, 0)), True)
        if p.kind in ("flat", "blown"):
            sill = np.interp(x, (-3.16, -2.7, -2.2, -.8), (.46, .42, .405, .39))
            bar = (x > -.855) | (y < sill + .035) | (x < -2.72)
        else:
            bar = edge < {"front": .62, "armour": .55}.get(p.kind, .5)
        streak = ((x * 9 + y * 11) % 5.2 < .30) & (noise(M + 5, 3) > .42)
        C = np.where(bar[..., None], frame, np.array((196, 210, 214.)))
        return np.dstack([C, np.where(bar | streak & ~inner, 255, 0)])

    def spinner(self, M):
        q = M.copy()
        q[..., 1] -= HUB[self.family] - .078
        if self.family == "dora":
            q[..., 0] -= .35
        return super().spinner(q)

    def colour(self, p, X, N, edge):
        if p.mat == "fan":
            return np.array((92, 98, 96.)) * (1 + (noise(X / 16 + 4, 30)[..., None] - .5) * .14)
        return super().colour(p, X, N, edge)


bf.Painter = Painter
skin = bf.skin
assert AIR and FAMILIES and HEAVY  # noqa: S101  the model of this folder, not that of the Bf 109
