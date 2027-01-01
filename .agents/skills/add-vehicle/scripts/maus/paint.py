"""Paint of the Maus by position in metres. Neither prototype carried crosses or numbers.

The second one drove in dark primer in June 1944 and got thin winding lines on dark yellow afterwards. The first one was dark yellow in January 1944 and had broad upright
stripes from February on. In 1945 the Red Army put the turret of the second on the hull of the first, each in its own paint.
"""
import numpy as np

from camouflage import mix
from cat_parts import steel_wheel_face
from markings import bolts, lines
from model import BROW, FRONT, GUN, LOW, build
from tank_paint import DUST, EARTH, MUD, Painter
from vehicle_kit import fbm, noise, pack, paint

W = 512  # texture width in units
# scheme: paint of the hull and of the turret, dust, how much of it
SCHEMES = {
    "winding": ("winding", "winding", EARTH, .40),
    "primer": ("dark_primer", "dark_primer", DUST, .30),
    "yellow": ("yellow", "yellow", EARTH, .36),
    "stripes": ("upright", "upright", EARTH, .36),
    "kubinka": ("upright", "winding", MUD, .48),
}
HULL = ("bodyModel", "leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel")


class Maus(Painter):
    def __init__(self, p, name):
        self.hull, self.turret, dust, amount = SCHEMES[name]
        super().__init__(p.tank, self.hull, dust, amount)

    def __call__(self, part, X, N, e):
        self.scheme = self.hull if part.sec in HULL else self.turret
        if part.sec.endswith("WheelModels") and self.hull in ("winding", "upright"):
            self.scheme = "yellow"  # the wheels were painted before the pattern was sprayed
        return super().__call__(part, X, N, e)

    def track(self, f):
        X, mt = f.X, f.part.mat
        C = mix(self.iron(X, f.grain), self.dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * self.amount * .8)
        if mt == "horn":
            return mix(C, (150, 148, 144), np.clip(-X[..., 1] - .9, 0, 1) * .5)
        z = np.abs(X[..., 2])
        if f.ny > .8:  # the side on the ground
            if mt == "linkbar":
                return mix(C, (142, 140, 136), np.clip(.35 + .8 * noise(X + 5, .8), 0, 1) * .9)
            return mix(C, C * .5, (np.abs(z % 2.9 - 1.45) < .25) * .6)
        if f.ny < -.8:  # the side the wheels run on
            return mix(C, (136, 132, 126), ((np.abs(z - 1.1) < .9) | (np.abs(z - 4.9) < 2)) * .35)
        return C * .72

    def wheel(self, C, f):
        r, th, flat, mt, R = f.r, f.th, f.flat, f.part.mat, f.part.rad / self.U
        if mt == "roadwheel":  # steel rim with rubber rings inside
            return steel_wheel_face(C, r * .385 / R, th, f.V * .385 / R, self.U) if flat else self.bright(f) * .85
        if mt == "sprocket":
            n = 17
            tooth = np.abs(((th / (2 * np.pi) * n) % 1) - .5) >= .25
            if not flat:
                return mix(np.ones(f.X.shape) * (66, 62, 58), (24, 22, 20), ~tooth * .9)
            C = bolts(C, th * (R - .11), r - R + .11, (R - .11) * 2 * np.pi / 16, 0, .012)
            C = mix(C, (24, 22, 20), ((r > R - .055) & ~tooth) * .95)
            return mix(C, self.bright(f), ((r > R - .055) & tooth) * .5)
        if mt == "idler":
            C = self.bright(f) * .8 if not flat else mix(C, self.bright(f), (r > R - .03) * 1.)
            return bolts(C, th * .30, r - .30, .30 * 2 * np.pi / 12, 0, .012) if flat else C
        return bolts(C, th * .045, r - .045, .045 * 2 * np.pi / 6, 0, .010) if flat else C

    def details(self, C, f):
        part, mt, note, e = f.part, f.part.mat, f.part.note, f.e
        x, y, z, nx, ny, nz = f.x, f.y, f.z, f.nx, f.ny, f.nz
        side = abs(nz) > .6
        if note == "Turret":
            if ny > .8:  # the roof plate lies between the side plates
                C = lines(C, np.abs(z) - .80, .010)
                for a in (1.44, -1.98):
                    C = lines(C, np.where(np.abs(z) < .80, x - a, 9), .010)
                return bolts(C, x - .1, np.abs(z) - .84, .62, 0, .016)
            if side:  # joints with the bent front plate and the rear plate, and the pins that hold them
                C = lines(C, x - FRONT + .03, .010)
                C = lines(C, x - (y - LOW) * .268 + 2.386 - .22, .010)
                C = bolts(C, x - 1.42, y - 2.45, 9., .32, .024)
                return bolts(C, x - (y - LOW) * .268 + 2.386 - .11, y - 2.45, 9., .32, .024)
            return C
        if note == "Round turret front" and not side:
            return lines(C, np.abs(z) - (1.46 - np.maximum(0, y - LOW) * .577), .009)
        if note == "Side plates":
            if not side:
                return lines(C, e - .02, .006, .3) if ny > .9 else C
            if part.P[:, 0].max() / self.U > 5.5:  # dovetails of the front plates
                d = (x - 5.719) * .581 + (y - 1.37) * .814 + .24 + .035 * np.sign(np.sin(x * 9))
                return lines(C, d, .008, .4)
            C = lines(C, y - 1.02, .007, .22)  # the plate is thinner below this line
            return bolts(C, x - 1.05, y - 1.85, 2.3, 0, .030)
        if note == "Upper front plate" and nx > .4:
            C = lines(C, np.abs(z) - 1.64, .009)
            return bolts(C, np.abs(z) - 1.69, x - BROW[0] - .15, 9., .30, .020)
        if note == "Lower front plate" and nx > .4:
            return lines(C, y - .66, .008, .4)
        if note == "Upper rear plate" and nx < -.4:
            C = lines(C, np.abs(z) - 1.64, .009)
            return bolts(C, np.abs(z) - 1.69, y - 1.35, 9., .22, .020)
        if note == "Lower rear plate" and nx < -.4:
            return bolts(C, z, y - .66, .22, 0, .016)
        if note.startswith("Guards") and abs(nx) > .6:
            return bolts(C, np.abs(z) - .62, y - 1.0, .50, .22, .018)
        if note == "Deck" and ny > .8:
            for a in (3.68, 1.45, -1.48):  # plates of the deck
                C = lines(C, x - a, .010)
            C = lines(C, np.where((x < 3.68) & (x > 1.45), np.abs(z) - .78, 9), .008)
            C = bolts(C, np.abs(z) - 1.66, x, 9., .36, .016)
            return bolts(C, z, x - 3.74, .30, 0, .016)
        if mt == "lower":
            return C * .66
        if mt == "bearing" and side:  # slots in which the axle is moved to tension the track
            C = mix(C, (20, 19, 18), ((np.abs(y - .53) < .022) & (np.abs(np.abs(x - 5.14) - .11) < .055)) * 1.)
            return lines(C, np.hypot(x - 5.14, y - .82) - .24, .009)
        if mt == "lug" and side:
            d = np.hypot(x + 3.12, y - .82)
            return lines(mix(C, (18, 17, 16), (d < .055) * 1.), d - .075, .009)
        if mt == "grille" and ny > .6:
            k = (x / .10) % 1
            inside = (e > .035) & (np.abs(np.abs(z) - np.abs(z).mean()) > .02)
            C = mix(C, (20, 19, 18), ((k < .58) & inside) * .95)
            return lines(mix(C, C * 1.2, ((k > .66) & (k < .86) & inside) * .7), e - .028, .006, .4)
        if mt == "slat":
            return C * (1.06 if ny > .5 else .7)
        if mt == "drum":
            if part.note == "Hoops of the fuel drum":
                return C * 1.06
            if f.flat:
                R = part.rad / self.U
                return lines(lines(C, f.r - R * .72, .010), f.r - R * .2, .008)
            for a in (.55, .80):
                C = lines(C, np.abs(z) - a, .009)
            stain = np.clip(1 - np.abs(z + .15) / .14, 0, 1) * np.clip((fbm(f.X * (.4, .1, 1) + 3, 1.) - .30) * 3, 0, 1)
            return mix(C, (62, 54, 44), stain * .5)
        if mt == "exhaust" or mt == "lid":
            if mt == "lid" and f.flat:
                R = part.rad / self.U
                C = lines(C, f.r - R * .84, .007)
                return bolts(C, f.th * R * .92, f.r - R * .92, R * .92 * 2 * np.pi / 10, 0, .011) if R > .12 else C
            return C
        if note == "Mantlet" and mt == "mantlet" and nx > .5:
            return C
        if note.startswith("Collar") and not f.flat:
            return lines(C, x - 2.60, .007) if part.rad / self.U > .2 else C
        if mt == "barrel":
            return self.barrel(C, f, .064 if x.max() > GUN[0] - .5 else .0375)
        if note == "Plug of the hatch in the rear" and f.flat:
            return lines(C, f.r - .035, .008)
        C1 = self.common(C, f)
        return C if C1 is None else C1


BUILT = []


def vehicle():
    """The model with its texture laid out: every process that paints gets the same layout."""
    if not BUILT:
        p = build()
        p.height = -(-pack(p.parts, W) // 16) * 16
        BUILT.append(p)
    return BUILT[0]


def skin(name):
    p = vehicle()
    return paint(p.parts, W, p.height, Maus(p, name))
