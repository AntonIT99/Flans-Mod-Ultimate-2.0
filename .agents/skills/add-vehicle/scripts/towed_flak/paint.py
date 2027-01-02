"""Paint of the towed Flak: tank_paint.py for the steel, gun_paint.py for gun and shield, and what only these guns have: tyres, rims, dials and the cups of the fuze setter."""
from copy import copy

import numpy as np

import gun_paint
from camouflage import mix
from markings import bolts, lines
from model import KINDS, build  # noqa: F401
from tank_paint import EARTH, Painter, spokes
from vehicle_kit import pack, paint

W = 512  # texture width in units
WHITE, CLAY, SAND = (214, 208, 190), (150, 128, 96), (190, 164, 116)

# scheme: state of the gun, dust, how much of it, camouflage, rings round the barrel. The first one is the default skin.
SCHEMES = {
    "flak38": {
        "yellow": (None, CLAY, .42, "yellow", 0),
        "grey": (None, EARTH, .42, "grey", 0),
        "africa": (None, SAND, .55, "tropen", 0),
        "patches": (None, CLAY, .42, "patches", 0),
    },
    "flak36": {
        "yellow": (None, CLAY, .42, "yellow", 0),
        "grey": (None, EARTH, .42, "grey", 0),
        "africa": (None, SAND, .55, "tropen", 7),
        "patches": (None, CLAY, .42, "patches", 0),
    },
}
SCHEMES = {kind: {name: (name, *s[1:]) for name, s in d.items()} for kind, d in SCHEMES.items()}
SHIFT = {"flak38": 12.4, "flak36": 47.9}
RINGS = {"flak38": 9., "flak36": 2.66}  # where the first ring sits


class Steel(Painter):
    def details(self, C, f):
        p, mt = f.part, f.part.mat
        if mt == "tyre":
            C = self.rubber(f)
            if f.flat:
                R = p.rad / self.U
                return lines(mix(C, C * 1.15, (f.r > R * .86) * .4), f.r - R * .84, .008)
            return mix(C, C * .62, (np.abs(((f.th / (2 * np.pi) * 40 + np.abs(f.M[..., 2] - f.M[..., 2].mean()) * 9) % 1) - .5) < .17) * .8)
        if mt == "rim":
            if not f.flat:
                return C
            R = p.rad / self.U
            C = spokes(C, f.th, f.r, R * .36, R * .84, 6, .055)
            C = lines(C, f.r - R * .90, .008)
            return bolts(C, f.th * R * .27, f.r - R * .27, R * .27 * 2 * np.pi / 6, 0, .012)
        if mt == "seat":
            return mix(C, (30, 28, 26), (np.hypot((f.x / .060) % 1 - .5, (f.z / .060) % 1 - .5) < .20) * (f.r < p.rad / self.U * .8) * .8) if f.flat else C
        if mt == "cup":
            return mix(C, (16, 16, 17), (f.r < p.rad / self.U * .70) * 1.) if f.flat and f.ny > .5 else C
        if mt == "dials":  # data receivers: round windows with pointers on the side of the crew
            if abs(f.nz) > .7:
                u, w = f.x - f.x.mean(), f.y - f.y.mean()
                for c in (-.25 * np.ptp(f.x), .25 * np.ptp(f.x)):
                    d = np.hypot(u - c, w)
                    C = mix(C, (36, 38, 40), (d < .050) * 1.)
                    C = mix(C, (196, 190, 168), ((d < .038) & ((np.abs(u - c) < .008) | (d > .026))) * .8)
            return lines(C, f.e - .012, .006, .3)
        if mt == "cast" and f.flat and abs(f.ny) > .7 and p.rad / self.U > .3:
            R = p.rad / self.U
            return bolts(C, f.th * R * .93, f.r - R * .93, R * 2 * np.pi / 16, 0, .014)
        return C


def painter(v, name):
    _, dust, amount, paints, rings = SCHEMES[v.kind][name]
    steel = Steel(v.tank, paints, dust, amount, SHIFT[v.kind])
    colour = gun_paint.painter(v, steel, steel, (None, WHITE, WHITE, rings))

    def shade(p, X, N, e):
        """The rear of the shield lies in the shade."""
        C = colour(p, X, N, e)
        return C * .86 if p.mat == "shield" and N[0] < -.3 else C

    return shade


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.rings = RINGS[kind]
        v.height = -(-pack(v.parts, W) // 16) * 16
        v.tank.share_texture()
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])


def icon_parts(v, parts):
    """Copies for the icon: the gun points at the sky, with a barrel thick enough to be seen in an icon of 64 pixels."""
    pitch, thick = {"flak38": (40, .09), "flak36": (30, .0)}[v.kind]
    c, a = np.array(v.trunnion) * v.units + (0, v.tank.G, 0), np.radians(pitch)
    R = np.array([[np.cos(a), np.sin(a), 0], [-np.sin(a), np.cos(a), 0], [0, 0, 1]])
    out = []
    for p in map(copy, parts):
        if p.sec in ("barrelModel", "animBarrelModel"):
            size = np.ptp(p.P, axis=0)
            if p.P[:, 0].min() > c[0] + .3 * v.units and max(size[1:]) < thick * v.units:
                m = p.P.mean(0)
                p.P = m + (p.P - m) * (1, *(thick * v.units / size[1:]))
            p.P = (p.P - c) @ R + c
        out.append(p)
    return out
