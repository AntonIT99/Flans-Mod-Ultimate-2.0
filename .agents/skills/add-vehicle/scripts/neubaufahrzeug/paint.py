"""Paint of the Neubaufahrzeug by position in metres.

No. 1 and 2 had the three colours of the years before 1937, all of them grey and brown afterwards. In Norway they looked plain grey, with open white crosses on both
sides of the turret and on the base of the front machine gun turret, and one of them had an elephant's head in front of the driver.
"""
import numpy as np
from PIL import Image, ImageDraw

from camouflage import mix
from markings import bolts, lines, number, stencil
from model import EARLY, AERIAL, LATER, X0, build
from tank_paint import DUST, EARTH, MUD, PX, WHITE, Painter, open_cross, spokes
from vehicle_kit import fbm, noise, pack, paint

W = 512  # texture width in units
# scheme: state of the tank, number on the turret, markings, dust, how much of it, camouflage
SCHEMES = {
    "k": {
        "norway": (LATER, "", ("cross",), MUD, .44, "grey"),  # Oslo and Lillehammer, April 1940
        "elephant": (LATER, "", ("cross", "elephant"), MUD, .36, "grey"),
        "brown": (LATER, "9", (), EARTH, .36, "grey_brown"),  # Putlos, 1937 to 1939
        "colourful": (EARLY, "", (), EARTH, .34, "colourful_cut"),  # No. 2, 1935
    },
    "r": {
        "colourful": (AERIAL, "", (), EARTH, .34, "colourful_soft"),  # No. 1, 1934 to 1937
        "brown": (LATER, "", (), EARTH, .36, "grey_brown"),
        "grey": (LATER, "", (), DUST, .30, "grey"),  # back at Alkett, 1940
    },
}


def elephant():
    """Head of an elephant from the front with ears, trunk and long tusks, 26 x 26 pixels."""
    im = Image.new("L", (104, 104))
    d = ImageDraw.Draw(im)
    for m in (lambda x: x, lambda x: 103 - x):
        d.polygon([(m(x), y) for x, y in ((40, 14), (20, 4), (4, 14), (2, 34), (12, 52), (28, 56), (38, 44))], fill=255)
        d.line([(m(x), y) for x, y in ((40, 52), (30, 74), (18, 84), (6, 82))], fill=255, width=7)
        d.line([(m(x), y) for x, y in ((38, 14), (34, 30), (37, 46))], fill=0, width=5)
    d.polygon([(40, 12), (63, 12), (68, 34), (61, 56), (59, 90), (66, 98), (50, 100), (45, 90), (42, 56), (35, 34)], fill=255)
    for x in (43, 60):
        d.ellipse((x - 4, 30, x + 4, 38), fill=0)
    return np.array(im.resize((26, 26), Image.LANCZOS)) / 255.


class NbFz(Painter):
    def __init__(self, p, name):
        state, self.digits, self.signs, dust, amount, scheme = SCHEMES[p.kind][name]
        super().__init__(p.tank, scheme, dust, amount, {"k": 0., "r": 4.3}[p.kind])
        self.p, self.head = p, elephant()

    def track(self, f):
        X, mt = f.X, f.part.mat
        C = mix(self.iron(X, f.grain), self.dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * self.amount * .8)
        if mt == "horn":
            return mix(C, (150, 148, 144), np.clip(-X[..., 1] - .5, 0, 1) * .6)
        z = np.abs(X[..., 2])
        if f.ny > .8:  # the side on the ground
            if mt == "linkbar":
                return mix(C, (142, 140, 136), np.clip(.35 + .8 * noise(X + 5, .8), 0, 1) * .9)
            return mix(C, C * .5, (np.abs(z - 1.2) < .25) * .6)
        if f.ny < -.8:  # the side the wheels run on
            return mix(C, (136, 132, 126), (np.abs(z - 1.) < .6) * .35)
        return C * .72

    def wheel(self, C, f):
        part, r, th, flat, mt, R = f.part, f.r, f.th, f.flat, f.part.mat, f.part.rad / self.U
        if mt in ("tyre", "roller"):
            if not flat:
                return self.rubber(f)
            edge = R - (.040 if mt == "tyre" else .030)
            C = mix(C, C * .6, (np.abs(r - R * .50) < .008) * 1.)
            C = bolts(C, th * R * .36, r - R * .36, R * .36 * 2 * np.pi / 6, 0, .009)
            C = mix(C, C * .45, (np.abs(r - edge) < .007) * 1.)
            return mix(C, self.rubber(f), (r > edge) * 1.)
        if mt == "sprocket":
            n = 20
            tooth = np.abs(((th / (2 * np.pi) * n) % 1) - .5) >= .25
            if not flat:
                return mix(np.ones(f.X.shape) * (66, 62, 58), (24, 22, 20), ~tooth * .9)
            C = spokes(C, th, r, .145, R - .115, 7, .085)
            C = bolts(C, th * (R - .085), r - R + .085, (R - .085) * 2 * np.pi / 14, 0, .010)
            C = mix(C, (24, 22, 20), ((r > R - .042) & ~tooth) * .95)
            return mix(C, self.bright(f), ((r > R - .042) & tooth) * .5)
        if mt == "idler":  # a dish that is nearly closed
            if not flat:
                return self.bright(f) * .75
            lit = 1 - .25 * np.clip(f.V[..., 1] / self.U / R * 1.3, -1, 1)
            C = C * (1 + (lit - 1) * (r < R - .06))[..., None]
            C = spokes(C, th + .2, r, R * .50, R * .70, 6, .15)
            C = mix(C, C * 1.2, (np.abs(r - R + .05) < .008) * .9)
            C = bolts(C, th * .135, r - .135, .135 * 2 * np.pi / 8, 0, .010)
            return mix(C, self.bright(f), (r > R - .022) * 1.)
        return bolts(C, th * .060, r - .060, .060 * 2 * np.pi / 6, 0, .010) if flat else C

    def details(self, C, f):
        part, mt, note, e = f.part, f.part.mat, f.part.note, f.e
        x, y, z, nx, ny, nz, s = f.x, f.y, f.z, f.nx, f.ny, f.nz, f.s
        krupp = self.p.kind == "k"
        if note == "Turret":
            if ny > .8:  # roof
                return bolts(C, x, np.abs(z) - (.60 if krupp else .52), .20, 0, .011) if krupp else lines(C, x - .30, .007)
            C = bolts(C, x if abs(nz) > abs(nx) else z, y - (2.06 if krupp else 2.02), .17, 0, .012)
            if krupp and nx > .7:
                C = bolts(C, z, y - 2.50, .15, 0, .011)
            if abs(nz) > .6 and "cross" in self.signs and x.max() > .9:
                C = open_cross(C, x - .30, y - 2.36, .17)
            if self.digits and abs(nz) > .6 and x.min() < -1.2:
                C = number(C, self.digits, WHITE, None, s * (x + 1.03), y - 2.35, .72)
            return C
        if note == "Base of the turret" and f.r is not None and not f.flat:
            return bolts(lines(C, y - 1.865, .007), f.th * .96, y - 1.60, .25, 0, .011)
        if note == "Deck":
            if ny > .8:
                C = lines(C, x + 1.0, .008) if x.min() < -2 else C
                return lines(C, z - .22, .007) if x.min() < -2 else C
            if nx > .7 and "cross" in self.signs and z.min() > .1:
                C = open_cross(C, z - .62, y - 1.465, .085)
            return C
        if note == "Driver's compartment":
            if ny > .6:
                return lines(C, e - .02, .006, .35)
            return bolts(C, x if abs(nz) > .6 else z, y - 1.60, .16, 0, .011) if nx < .7 else C
        if note == "Nose":
            if ny > .6:
                if "elephant" in self.signs:
                    C = stencil(C, self.head, WHITE, -(z + .55) / PX, (2.05 - x) / PX)
                return bolts(C, z, x - 2.36, .17, 0, .011)
            if nx > .5:
                C = bolts(C, z, y - .52, .15, 0, .012)
                C = bolts(C, z + .07, y - 1.07, .15, 0, .012) if y.max() < 1.15 else C
                return lines(C, y - .74, .008)
            return C
        if mt == "lower":
            return C * .68
        if mt == "skirt" and abs(nz) > .7:
            m = x + X0
            C = bolts(C, x, y - .475, .16, 0, .011)
            if nz * np.sign(z.mean()) > 0:
                C = bolts(C, m - 2.37, y, 9., .12, .011)
                C = bolts(C, m + 2.28, y, 9., .12, .011)
                # door near the idler and round cover near the sprocket
                a = np.maximum(np.abs(m - 2.11) - .16, 0) ** 2 + np.maximum(np.abs(y - .88) - .22, 0) ** 2
                C = lines(C, np.sqrt(a) - .09, .009)
                b = np.hypot((m + 1.34) / .28, (y - .76) / .215)
                C = lines(C, (b - 1) * .22, .009)
                for c in (-1.48, -1.20):
                    C = mix(C, C * .55, ((np.abs(m - c) < .045) & (np.abs(y - .565) < .018)) * 1.)
            return C
        if mt == "guard":
            return bolts(C, x, np.abs(z) - 1.47, .21, 0, .010) if ny > .6 and np.ptp(x) > .3 else C
        if mt == "plate" and ny > .8:
            C = lines(C, e - .03, .007, .4)
            return bolts(C, np.abs(x - x.mean()) - .10, z, 9., .24, .010)
        if mt == "grille" and nx < -.5:  # three louvres
            k = ((y - y.min()) / (np.ptp(y) + 1e-6) * 3) % 1
            C = mix(C, (22, 21, 20), ((k < .55) & (e > .012)) * .95)
            return mix(C, C * 1.25, ((k > .62) & (k < .85) & (e > .012)) * .7)
        if note == "Tail" and nx < -.5:
            C = bolts(C, z, y - .80, .21, 0, .012)
            return bolts(C, np.abs(z) - .92, y, 9., .15, .012)
        if note == "Hood of the air outlet" and ny > .6:
            return lines(C, e - .03, .006, .35)
        if note == "Small turret":
            if ny > .8:
                return C
            return bolts(C, x if abs(nz) > .6 else z, y - 1.635, .11, 0, .010)
        if note == "Mantlet" and krupp and not f.flat:
            C = lines(C, np.abs(z) - .235, .008)
            return bolts(C, f.th * .25, np.abs(z) - .205, .14, 0, .010)
        if note == "Mantlet" and nx > .8:
            return bolts(C, np.abs(z + .015) - .22, y, 9., .11, .012)
        if note == "Housing of the two guns":
            C = lines(C, x - 1.50, .007) if abs(nz) > .6 else C
            return bolts(C, x, y - 2.20, .12, 0, .010) if abs(nz) > .6 and y.min() < 2.3 else C
        if mt == "barrel":
            return self.barrel(C, f, .0375 if part.rad / self.U > .045 else .0185)
        if mt == "brake" and f.flat and nx > .8:
            return lines(C, f.r - .025, .008)
        if note == "Cupola hatch" and f.r is None:
            return C  # the joint is the gap between its leaves
        C1 = self.common(C, f)
        return C if C1 is None else C1


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        p = build(kind)
        p.height = -(-pack(p.parts, W) // 16) * 16
        BUILT[kind] = p
    return BUILT[kind]


def skin(kind, name):
    p = vehicle(kind)
    return paint(p.parts, W, p.height, NbFz(p, name), SCHEMES[kind][name][0])
