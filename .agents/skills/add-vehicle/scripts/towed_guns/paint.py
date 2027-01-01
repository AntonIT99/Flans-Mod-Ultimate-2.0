"""Paint of the towed guns: the shared painter of tank_paint.py for the carriage, gun_paint.py for the gun and its shield, and schemes of 1939 to 1945."""
from copy import copy

import numpy as np

import carriages
import gun_paint
from camouflage import A, mix
from markings import bolts, lines
from model import build
from tank_paint import BLACK, DUST, EARTH, MUD, PX, WHITE, Painter
from vehicle_kit import fbm, pack, paint

W = 512  # texture width in units
# scheme: state of the gun, dust, how much of it, camouflage, offset of its pattern, rings of victories on the barrel
SCHEMES = {
    "pak40": {
        "yellow": ("mid", DUST, .45, "yellow", 0., 0),
        "stripes": ("mid", DUST, .42, "stripes", 7.3, 3),
        "net": ("mid", DUST, .42, "net", 3.1, 0),
        "winter": ("mid", MUD, .40, "winter", 5.7, 0),
    },
    "lefh18": {
        "grey": ("plain", EARTH, .42, "grey", 0., 0),
        "yellow": ("m", DUST, .45, "yellow", 0., 0),
        "patches": ("m", DUST, .42, "patches", 11.2, 0),
        "winter": ("m", MUD, .40, "winter", 4.4, 0),
    },
}
WINDOW = (.325, .455, 1.52, 1.66)  # of the gunner in the shield of the leFH 18: z on the left, y


class CarriagePainter(Painter):
    def __call__(self, part, X, N, e):
        if "Wheel" in part.sec:  # the arrays of these wheels have other names than those of tanks
            part = copy(part)
            part.sec = "rightTrackWheelModels"
        return super().__call__(part, X, N, e)

    def whitewash(self, C, f):
        """Lime brushed over the paint for the winter, worn off at the borders and where hands and boots touch it."""
        if self.scheme != "winter" or f.part.mat in ("tyre", "spade"):
            return C
        n = .62 * fbm(f.X + 51, .16) + .38 * fbm(f.X + 17, .55)
        k = np.clip((n - .34) * 6, 0, 1) * np.clip(.45 + f.e / .03, 0, 1)
        return mix(C, A(206, 208, 202) * (.92 + .14 * fbm(f.X + 29, .4))[..., None], k * .92)

    def wheel(self, C, f):
        C = self.whitewash(C, f)
        p, mt = f.part, f.part.mat
        d = f.M - p.centre
        r = np.hypot(d[..., 0], d[..., 1])
        if mt == "tyre":
            rubber = self.rubber(f)
            if abs(f.nz) < .5:  # tread outside, painted rim inside
                return mix(rubber, rubber * .74, (np.abs(f.z - f.z.mean()) < .010) * .8) if r.mean() > p.rim else C * .80
            C = mix(C, C * 1.14, (np.abs(r - p.rim + .012) < .007) * .7)
            return mix(C, mix(rubber, rubber * .70, (np.abs(r - p.rim - .008) < .008) * .9), (r > p.rim) * 1.)
        if mt == "spoke":
            return mix(C, C * .78, (f.e < PX) * .5) if abs(f.nz) > .6 else C * .82
        if mt == "hub":
            if not f.flat:
                return C * .90
            R = p.rad / self.U
            C = lines(C, r - R * .62, .007)
            if R > .07:
                C = bolts(C, np.arctan2(d[..., 1], d[..., 0]) * R * .80, r - R * .80, R * .80 * 2 * np.pi / 8, 0, .012)
            return mix(C, (52, 48, 42), np.clip(fbm(f.X + 5, .6) * 2 - .8, 0, 1) * .35 * (r < R * .6))
        return C

    def details(self, C, f):
        C = self.whitewash(C, f)
        mt = f.part.mat
        if mt == "spade":  # scoured by the ground
            k = np.clip((.16 - f.y) / .16, 0, 1) * np.clip(fbm(f.X + 21, .5) * 2.2 - .35, 0, 1)
            return mix(C, self.iron(f.X, f.grain, (104, 96, 84)), k * .85)
        if mt == "trail" and abs(f.ny) < .7:
            C = lines(C, f.e - .030, .006, .35)
            return bolts(C, np.hypot(f.x, f.z), f.e - .016, .11, 0, .010)
        if mt == "drum" and not f.flat:
            return lines(C, f.z - f.z.mean(), .008)
        if mt == "cast":
            return bolts(C, f.x - f.x.mean(), f.e - .020, .10, 0, .010) if max(np.ptp(f.x), np.ptp(f.z)) > .25 else C
        if mt == "shield":  # the fixed plates of the carriage and what gun_paint adds to
            return lines(C, f.e - .022, .005, .22)
        D = self.common(C, f)
        return C if D is None else D


def painter(v, name):
    _, dust, amount, scheme, offset, rings = SCHEMES[v.kind][name]
    base = CarriagePainter(v.tank, scheme, dust, amount, offset)
    clean = CarriagePainter(v.tank, {"winter": "yellow"}.get(scheme, scheme), dust, amount, offset)
    gun = gun_paint.painter(v, base, clean, (None, WHITE, BLACK, rings))

    def colour(p, X, N, e):
        if "Wheel" in p.sec or p.mat in ("spade", "trail", "drum"):
            return base(p, X, N, e)
        C = gun(p, X, N, e)
        if getattr(p, "window", False):
            a, b = -X[..., 2] / v.units, (X[..., 1] - v.tank.G) / v.units
            z0, z1, y0, y1 = WINDOW
            inside = (a > z0) & (a < z1) & (b > y0) & (b < y1)
            near = (a > z0 - .025) & (a < z1 + .025) & (b > y0 - .025) & (b < y1 + .025)
            return np.concatenate([mix(C, C * 1.15, (near & ~inside) * .9), np.where(inside, 0., 255.)[..., None]], -1)
        return C

    return colour


BUILT = {}


def vehicle(kind, stance=carriages.FIRING):
    """The gun with its texture laid out: every process that paints gets the same layout."""
    if (kind, stance) not in BUILT:
        v = build(kind, stance)
        v.rings = 1.35
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind, stance] = v
    return BUILT[kind, stance]


def skin(kind, name, stance=carriages.FIRING):
    v = vehicle(kind, stance)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])


def icon_parts(_, parts):
    """The thin rods only make specks at the size of an icon."""
    return [p for p in parts if p.mat != "wood"]
