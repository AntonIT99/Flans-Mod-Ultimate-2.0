"""The part of a painter that every tank shares: bare steel, tools, track links, camouflage, rain streaks, wear, dust. A tank adds its own joints, wheels and markings.

Made for the Neubaufahrzeug and the Maus; the older tanks carry their own copies in their paint.py.
"""
from types import SimpleNamespace

import numpy as np

from camouflage import A, camouflage, mix
from markings import bolts, lines
from vehicle_kit import fbm, noise

PX = .0156  # a texture pixel in metres
RED, WHITE, BLACK, YELLOW = (142, 38, 32), (214, 208, 190), (28, 28, 30), (196, 164, 70)
EARTH, MUD, DUST = (112, 100, 82), (104, 94, 80), (150, 128, 96)
PLAIN = dict(steel=(80, 76, 70), gun=(50, 49, 50), jacket=(54, 53, 54), rod=(40, 40, 42), hole=(16, 16, 17), dark=(44, 40, 36), aerial=(70, 68, 64))


def open_cross(C, u, v, s):
    """Balkenkreuz of which only the four white corners are painted, as on the grey tanks of 1940. s: length of the arms."""
    a, b = np.abs(u) / s, np.abs(v) / s
    w, t = .24, .17
    return mix(C, WHITE, (((a > w) & (a < 1) & (b > w) & (b < w + t)) | ((b > w) & (b < 1) & (a > w) & (a < w + t))) * .95)


def spokes(C, th, r, r0, r1, n, width, dark=(26, 24, 22)):
    """Openings between n spokes from r0 to r1, rounded towards the rim; width: of a spoke in metres."""
    arc = (np.abs(((th / (2 * np.pi) * n) % 1) - .5) - .5) * -2 * np.pi * r / n  # distance to the middle of the nearest spoke
    hole = (r > r0) & (r < r1) & (arc > width / 2 + .012 * (r > r1 - .02))
    rim = (r > r0 - .008) & (r < r1 + .008) & (arc > width / 2 - .008) & ~hole
    return mix(mix(C, C * 1.16, rim * .8), dark, hole * .95)


class Painter:
    """Calling it gives the colour function for vehicle_kit.paint. A tank overrides track, wheel and details.

    f holds what a texel knows: part, X in units, M in metres with x, y, z, the normal with nx, ny, nz, e the distance to the border in metres, side, grain and for
    round parts r, th, V and flat, which is true on their ends.
    """

    def __init__(self, tank, scheme, dust=EARTH, amount=.42, offset=0., pitch=.12):
        self.U, self.G, self.scheme, self.dust, self.amount, self.offset, self.pitch = tank.U, tank.G, scheme, A(*dust), amount, offset, pitch

    # ---------------- to override
    def track(self, f):
        return self.iron(f.X, f.grain)

    def wheel(self, C, f):
        return C

    def details(self, C, f):
        return C

    # ---------------- shared
    @staticmethod
    def iron(X, grain, tone=(78, 72, 66)):
        C = np.ones(X.shape) * A(*tone) * (.86 + .3 * fbm(X + 7, .9) + .16 * grain)[..., None]
        return mix(C, (96, 70, 54), np.clip((fbm(X + 51, .5) - .52) * 5, 0, 1) * .55)

    @staticmethod
    def rubber(f):
        return np.ones(f.X.shape) * A(58, 56, 54) * (.92 + .16 * fbm(f.X, .7) + .12 * f.grain)[..., None]

    @staticmethod
    def bright(f):
        return np.ones(f.X.shape) * A(112, 106, 98) * (.88 + .25 * fbm(f.X, .7) + .12 * f.grain)[..., None]

    def bare(self, f):
        """Parts without camouflage; None for painted steel."""
        part, X, M, e, r, grain, mt = f.part, f.X, f.M, f.e, f.r, f.grain, f.part.mat
        o = np.ones(X.shape)
        if part.sec == "fancyTrackModel":
            return self.track(f)
        if mt == "spare":
            C = self.iron(X, grain, (90, 78, 67))
            n = getattr(part, "row", 1)
            t = (f.x - part.P[:, 0].min() / self.U) / (np.ptp(part.P[:, 0]) / self.U) * n
            C = mix(C, C * .42, (np.abs(t % 1 - .5) > .43) * .9)
            C = mix(C, C * .55, (np.abs(f.z - part.P[:, 2].mean() / self.U) < .03) * .6)
            return mix(C, C * 1.25, (e < PX) * .7)
        if mt in ("hole", "dark"):
            return o * PLAIN[mt] * (1 + .25 * grain)[..., None]
        if mt in PLAIN:
            C = o * PLAIN[mt] * (1 + .12 * grain + .25 * (e < PX) + .2 * (fbm(X, .5) - .5))[..., None]
            if mt == "jacket" and not f.flat:  # holes of the cooling jacket
                C = mix(C, (20, 20, 21), (((f.x / .034) % 1 < .5) & (e > .004)) * .85)
            if mt in ("gun", "jacket") and f.flat and getattr(part, "muzzle", 0):
                C = mix(C, (12, 12, 12), (r < .011) * 1.)
            return mix(C, (104, 74, 54), np.clip((fbm(X + 31, .45) - .60) * 6, 0, 1) * .6) if mt == "steel" else C
        if mt == "wood":
            return o * A(142, 105, 65) * (.78 + .42 * noise(X * A(.25, 2, 2), 1.6) + .08 * grain)[..., None]
        if mt == "cable":
            return o * A(84, 80, 72) * (.86 + .22 * np.sin((X @ A(1., 2.4, 2.4)) * 3.1) + .12 * grain)[..., None]
        if mt == "lamp" and getattr(part, "lens", 0) and f.nx > .8:
            R = part.rad / self.U
            return mix(o * A(196, 200, 192) * (1 + .12 * grain)[..., None], A(70, 72, 70), (r > R * .86) * 1.)
        if mt == "exhaust":
            C = mix(o * (104, 82, 62), (66, 50, 44), np.clip((fbm(X, .35) - .45) * 4, 0, 1)) * (1 + .18 * grain)[..., None]
            return mix(C, (14, 13, 13), (r < .028) * 1.) if f.flat and getattr(part, "flame", 0) else C
        return None

    def barrel(self, C, f, bore):
        """Muzzle of a gun and its joints."""
        if f.flat and f.nx > .8 and getattr(f.part, "muzzle", 0):
            return mix(mix(C, C * .55, (f.r > bore) * .5), (12, 12, 12), (f.r < bore) * 1.)
        return C

    def common(self, C, f):
        """Details that look alike on all tanks: hatches, visors, tools, lamps. None if the part needs its own."""
        part, mt, e, x, y, z, r, th, flat = f.part, f.part.mat, f.e, f.x, f.y, f.z, f.r, f.th, f.flat
        if mt == "hatch":
            if f.r is not None:
                return lines(C, r - part.rad / self.U + .024, .007, .45) if flat else C
            return lines(C, e - .024, .007, .45)
        if mt == "visor" and abs(f.ny) < .8:
            wide = x if abs(f.nz) > .6 else z
            C = mix(C, C * 1.15, (e < .012) * .8)
            C = mix(C, (18, 18, 20), ((np.abs(y - y.mean()) < .010) & (np.abs(wide - wide.mean()) < .33 * np.ptp(wide))) * 1.)
            return bolts(C, wide - wide.mean(), y - y.max() + .018, np.ptp(wide) * .7, 0, .009)
        if mt == "door" and flat:
            R = part.rad / self.U
            C = lines(C, r - R * .84, .009)
            C = bolts(C, th * R * .93, r - R * .93, R * .93 * 2 * np.pi / 12, 0, .012)
            return lines(C, r - .05, .008)
        if mt == "muffler":
            C = mix(C, (104, 78, 60), np.clip((fbm(f.X + 9, .5) - .42) * 3, 0, 1) * .8)
            return lines(C, x % .40 - .20, .007)
        if mt == "bottle":
            return lines(C, x - x.mean(), .012) if not flat else C
        if mt == "bin":
            C = lines(C, e - .022, .006, .4)
            return bolts(C, x - x.mean(), y - y.max() + .05, .16, 0, .012) if abs(f.nz) > .6 else C
        if mt == "cupola" and flat:
            R = part.rad / self.U
            return bolts(lines(C, r - R * .80, .007), th * R * .9, r - R * .9, R * .9 * 2 * np.pi / 10, 0, .010)
        if mt == "periscope" and abs(f.ny) < .5:
            m = y.mean()
            C = mix(C, (22, 28, 34), ((e > .010) & (np.abs(y - m) < .018)) * 1.)
            return mix(C, (92, 112, 124), ((e > .010) & (y > m + .002) & (y < m + .014)) * .55)
        if mt == "notek" and f.nx > .5:
            return mix(C, (30, 32, 32), (np.abs(y - y.mean()) < .012) * 1.)
        return None

    def __call__(self, part, X, N, e):
        M = X / self.U - A(0, self.G / self.U, 0)
        nx, ny, nz = N
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        f = SimpleNamespace(part=part, X=X, M=M, x=M[..., 0], y=M[..., 1], z=M[..., 2], N=N, nx=nx, ny=ny, nz=nz, e=e / self.U, grain=grain, r=None, th=None, V=None, flat=False,
                            s=1 if nz > 0 else -1)
        round_ = hasattr(part, "cen")
        if round_:
            D = X - part.cen
            f.V = D - (D @ part.axis)[..., None] * part.axis
            u0 = np.cross(part.axis, (0, 1, 0.) if abs(part.axis[1]) < .9 else (1, 0, 0.))
            u0 /= np.linalg.norm(u0)
            f.r, f.th, f.flat = np.sqrt((f.V ** 2).sum(-1)) / self.U, np.arctan2(f.V @ np.cross(u0, part.axis), f.V @ u0), abs(N @ part.axis) > .8
        C = self.bare(f)
        if C is not None:
            return C
        running = part.sec.endswith("WheelModels")
        # ---------------- paint with streaks of rain
        C = camouflage(self.scheme, M, self.offset)
        C = C * (1 + .13 * (fbm(X + 13, .10) - .5) * 2 + .05 * grain)[..., None]
        C = C * (1 - .13 * np.clip((noise(X * A(1.5, .10, 1.5) + 3, 1.) - .52) * 4, 0, 1) if abs(ny) < .85 else 1 + .05 * (noise(X + 3, .5) - .5))[..., None]
        if round_ and not running:
            C = mix(C, C * 1.20, (f.flat & (np.abs(part.rad / self.U - f.r - PX * .6) < PX * .7)) * .9)
        C = self.wheel(C, f) if running else self.details(C, f)
        if part.mat in ("cast", "mantlet", "cupola"):
            C = C * (.95 + .14 * (noise(X + 3, 1.3) - .5))[..., None]
        # ---------------- wear at the borders of a plate, dust, grime
        if not round_ and not getattr(part, "tw", 0) and part.mat != "mantlet" and max(part.w, part.h, part.d) > 4:
            k = np.clip((fbm(X + 61, .35) - .36) * 4, 0, 1)
            C = mix(C, C * 1.20, (f.e < PX) * (.35 + .65 * k))
            C = mix(C, C * .80, ((f.e >= PX) & (f.e < 2.2 * PX)) * .5)
            C = mix(C, (70, 66, 62), (f.e < PX) * np.clip((noise(X + 23, .8) - .80) * 12, 0, 1) * .9)
        if running:
            return mix(C, self.dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * self.amount * 1.05)
        low = np.clip((1.15 - f.y) / .7, 0, 1)
        C = C * (1 - .20 * low)[..., None]
        C = mix(C, self.dust, np.clip(fbm(X + 37, .22) * 1.6 - .45, 0, 1) * (low * 1.1 + .22 * (ny > .7)) * self.amount)
        return C * .62 if ny < -.5 else C
