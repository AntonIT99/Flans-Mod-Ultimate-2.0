"""Painter for unarmoured vehicles by position in metres: sheet, wood, canvas, glass, tyres, spoked and pressed wheels, whitewash and number plates. Each vehicle adds its own joints and marks."""
import numpy as np

from camouflage import A, GRN, GRY, YEL, camouflage, mix
from markings import bolts, cross, lines
from tank_paint import BLACK, DUST, EARTH, MUD, PX, RED, WHITE, Painter
from vehicle_kit import fbm, noise

TAN, FIELD = A(150, 130, 92), A(98, 98, 78)
TONES = {"grey": GRY, "yellow": YEL, "tropen": A(160, 132, 84), "green": GRN}
CLOTH = {"grey": A(96, 98, 88), "tan": TAN, "field": FIELD, "white": A(104, 104, 92)}
FONT = {  # 3 x 5 pixels for number plates, rows from the top
    "W": ("101", "101", "101", "111", "101"), "H": ("101", "101", "111", "101", "101"), "L": ("100", "100", "100", "100", "111"), "0": ("111", "101", "101", "101", "111"),
    "1": ("010", "110", "010", "010", "111"), "2": ("111", "001", "111", "100", "111"), "3": ("111", "001", "111", "001", "111"), "4": ("101", "101", "111", "001", "001"),
    "5": ("111", "100", "111", "001", "111"), "6": ("111", "100", "111", "101", "111"), "7": ("111", "001", "001", "010", "010"), "8": ("111", "101", "111", "101", "111"),
    "9": ("111", "101", "111", "001", "111"), "-": ("000", "000", "111", "000", "000")}


def glyphs(word):
    return np.array([[int(c) for c in "0".join(FONT[t][i] for t in word)] for i in range(5)])


def stamp(C, picture, u, v, cell, colour):
    """A picture of cells, centred at u = v = 0, u to the right and v up in metres."""
    h, w = picture.shape
    i, j = np.floor(h / 2 - v / cell + .25).astype(int), np.floor(w / 2 + u / cell + .25).astype(int)
    ok = (i >= 0) & (i < h) & (j >= 0) & (j < w)
    return mix(C, colour, np.where(ok, picture[i.clip(0, h - 1), j.clip(0, w - 1)], 0) * .96)


class TruckPainter(Painter):
    """scheme: paint (kind of camouflage), inner (tone inside), tarpaulin (tone of the cloth), dust, amount. number: of the plate, two rows when it is not wide."""
    wheel_holes = 6

    def __init__(self, truck, scheme, number, offset=0.):
        kind = scheme["paint"]
        dust = {"grey": EARTH, "grey_winter": MUD}.get(kind, DUST)
        super().__init__(truck, kind, dust, scheme.get("amount", .42), offset)
        self.inner, self.cloth, self.number, self.white = TONES[scheme["inner"]], CLOTH[scheme["tarpaulin"]], number, kind == "grey_winter"

    # ------------------------------------------------ parts without paint
    def bare(self, f):
        part, X, e, r, grain, mt, x, y, z = f.part, f.X, f.e, f.r, f.grain, f.part.mat, f.x, f.y, f.z
        o, g = np.ones(X.shape), (1 + .12 * grain)[..., None]
        if mt == "glass":  # empty but for a few streaks of light, because the game shows no half-transparent pixels here
            wide = z if abs(f.nx) > .6 else x
            t = (wide - wide.min()) / max(np.ptp(wide), .01) - (y - y.min()) / max(np.ptp(y), .01) * .35
            high = (y - y.min()) / max(np.ptp(y), .01)
            on = (np.abs(t + .16) < .012) & (high > .60) & (e > .02)  # only in an upper corner, out of the driver's sight
            if min(np.ptp(wide), np.ptp(y)) < .05:
                on = on & False
            return np.concatenate([o * A(150, 164, 170), (on * 255.)[..., None]], -1)
        if mt in ("rubber", "dial", "strap"):
            C = o * A(*{"rubber": (40, 39, 38), "dial": (34, 34, 36), "strap": (74, 52, 36)}[mt]) * (1 + .12 * grain + .22 * (e < PX))[..., None]
            if mt == "dial" and abs(f.nx) > .7:
                n = max(1, round(np.ptp(z) / .10))
                u = (z - z.min()) / np.ptp(z) * n
                d = np.hypot((u % 1 - .5) * np.ptp(z) / n, y - y.mean())
                C = mix(C, (196, 192, 176), (np.abs(d - .036) < .007) * 1.)
                C = mix(C, (200, 196, 180), ((np.abs((u % 1 - .5) * np.ptp(z) / n - (y - y.mean())) < .006) & (d < .028) & (y > y.mean())) * .9)
            return C
        if mt in ("planks", "crate", "woodpaint", "board", "wood"):
            P = np.ptp(part.P, axis=0)
            along = int(np.argmax(P))
            k = A(2, 2, 2)
            k[along] = .25
            n = noise(X * k, 1.6)
            if mt in ("woodpaint", "board"):
                return None
            C = o * {"wood": A(140, 106, 68), "planks": A(122, 100, 74), "crate": A(150, 120, 78)}[mt] * (.76 + .44 * n + .08 * grain)[..., None]
            if mt == "planks" and abs(f.ny) > .6:  # boards along the bed, worn paint left between them
                C = mix(C, self.inner * .9, np.clip((fbm(X + 9, .2) - .46) * 4, 0, 1) * .6)
                C = lines(C, z % .16 - .08, .007, .5)
                C = mix(C, self.dust, np.clip(fbm(X + 7, .25) * 2 - .8, 0, 1) * .5)
            if mt == "crate":
                C = mix(C, C * .55, (e < PX) * .8)
                if abs(f.ny) < .5:
                    C = lines(C, y - y.max() + .05, .006, .5)
                    wide = z if abs(f.nx) > .6 else x
                    C = mix(C, (36, 34, 32), ((np.abs(y - y.mean() + .01) < .022) & (np.abs(wide - wide.mean()) < .11) & (wide % .034 < .020)) * .8)
            return C
        if mt == "leather":
            C = o * getattr(self, "seat_tone", A(74, 58, 46)) * (.84 + .3 * fbm(X + 3, .5) + .07 * grain)[..., None]
            C = mix(C, C * 1.22, (e < PX) * 1.)
            wide = z if np.ptp(part.P[:, 2]) >= np.ptp(part.P[:, 0]) else x
            return lines(C, wide % .11 - .055, .007, .5) if np.ptp(wide) > .2 else C
        if mt == "canvas":
            C = o * self.cloth * (.84 + .22 * noise(X * A(.25, .8, .8) + 7, .8) + .07 * grain)[..., None]
            C = C * (1 + .05 * np.sin(X[..., 0] * 9) * (np.floor(X[..., 1] * 4) % 2 * 2 - 1))[..., None]  # weave
            if f.flat:  # rolled layers
                return lines(C, np.abs((r / .03) % 1 - .5) - .5, .2, .6)
            cloth = getattr(part, "cloth", "")
            if cloth:
                inside = f.N @ (part.P.mean(0) / self.U - A(-1.3, 0, 0) - A(0, self.G / self.U, 0) - A(0, 1.9, 0)) < 0
                C = mix(C, C * .78, np.clip((noise(X * A(1.4, .25, 1.4) + 41, .8) - .45) * 3, 0, 1) * .45)
                C = mix(C, self.dust, np.clip((fbm(X + 5, .2) - .5) * 4, 0, 1) * .25)
                C = self.seams(C, f, cloth) if not inside else C * .72
            if self.white and f.ny > .3 and y.mean() > 1.2:
                C = mix(C, (204, 206, 206), np.clip((fbm(X + 4, .25) - .40) * 5, 0, 1) * .9)
            return C
        if mt == "can":
            C = o * self.inner * .96 * (.90 + .2 * fbm(X + 9, .5) + .1 * grain)[..., None]
            C = mix(C, C * 1.25, (e < PX) * .8)
            if np.ptp(part.P[:, 1]) > 4 and min(np.ptp(x) + np.ptp(z), 9) > .2 and abs(f.ny) < .5:  # pressed cross of the canister
                u = (X - part.P.mean(0)) / np.maximum(np.ptp(part.P, axis=0), 1)
                h = u[..., 2] if abs(f.nx) > .7 else u[..., 0]
                C = lines(C, np.where(e > .03, np.abs(np.abs(h) - np.abs(u[..., 1]) * .8), 9.), .045, .7)
            return C
        if mt == "ball":
            return o * A(206, 202, 188) * g
        if mt == "mirror":
            C = o * (A(150, 166, 176) if f.nx < 0 else A(70, 70, 68)) * g
            return mix(C, (60, 60, 58), (r > .058) * 1.) if f.flat else C * .5
        if mt == "plate":
            C = mix(o * A(206, 202, 188) * (.95 + .1 * grain)[..., None], BLACK, (e < PX * .5) * 1.)
            if abs(f.nx) < .3:
                return C * .5
            s, c = 1 if f.nx > 0 else -1, part.P.mean(0) / self.U - A(0, self.G / self.U, 0)
            u, v = -s * (z - c[2]), (y - c[1]) / max(np.sqrt(1 - f.ny ** 2), .2)
            if getattr(part, "rows", 1) == 1:
                return stamp(C, glyphs(self.number), u, v, 1 / 64, BLACK)
            head, tail = self.number.split("-")
            return stamp(stamp(C, glyphs(head), u, v - .047, 1 / 64, BLACK), glyphs(tail), u, v + .047, 1 / 64, BLACK)
        if mt == "lamp":
            if getattr(part, "lens", 0) and f.flat and f.nx > .5:  # covered but for a slit
                c = part.cen / self.U
                return mix(o * A(50, 50, 48) * g, A(214, 212, 190), ((np.abs(y - c[1] + self.G / self.U) < .014) & (np.abs(z - c[2]) < .06)) * 1.)
            return None
        if mt == "tail":
            C = o * self.inner * .8 * g
            return mix(C, A(150, 40, 32), ((np.abs(y - y.mean()) < .022) & (np.abs(z - z.mean()) < .035)) * 1.) if f.nx < -.5 else C
        return super().bare(f)

    def seams(self, C, f, cloth):
        return C

    def rim(self, C, f):
        """A pressed steel disc with openings near its edge."""
        part, r, th = f.part, f.r, f.th
        R = part.rad / self.U
        if not f.flat:
            return C * .7
        n = self.wheel_holes
        C = C * ((1 - .22 * np.clip(f.V[..., 1] / self.U / R, -1, 1)))[..., None]
        d = np.hypot((th / (2 * np.pi) * n % 1 - .5) * 2 * np.pi * r / n, (r - R * .72) * 1.5)
        C = mix(C, (24, 22, 20), (d < R * .14) * 1.)
        C = mix(C, C * 1.2, (np.abs(r - R * .92) < .009) * .9)
        return bolts(C, th * R * .48, r - R * .48, R * .48 * 2 * np.pi / 8, 0, .010)

    def wheel(self, C, f):
        part, mt = f.part, f.part.mat
        if mt == "tyre":
            C, across = self.rubber(f), f.X @ part.axis / self.U
            turn = f.th / (2 * np.pi)
            if getattr(part, "tread", 0) and not f.flat:  # blocks of the cross-country tread
                block = (np.floor(turn * 30) + np.floor(np.abs(across - part.cen @ part.axis / self.U) / .036)) % 2
                return mix(C, C * .55, (block == 0) * .85)
            if f.flat:
                return lines(C, f.r - part.rad / self.U * .72, .007)
            return mix(C, C * .7, (np.abs(turn * 30 % 1 - .5) < .16) * (f.r > part.rad / self.U * .9) * .8)
        if mt == "rim":
            return self.rim(C, f)
        if mt == "hub" and f.flat:
            R = part.rad / self.U
            return bolts(C, f.th * R * .7, f.r - R * .7, R * .7 * 2 * np.pi / 6, 0, .009)
        return C

    def inside(self, f):
        """True for faces in the paint of the cabin."""
        return f.part.mat in ("inside", "floor")

    def __call__(self, part, X, N, e):
        section = part.sec
        if part.mat in ("tyre", "rim", "hub") or section.endswith("WheelModel") and section != "steeringWheelModel":  # wheels of a car and spare ones count as running gear
            part.sec = "WheelModels"
        try:
            C = super().__call__(part, X, N, e)
        finally:
            part.sec = section
        return C

    def details(self, C, f):
        part, mt, e, x, y, z = f.part, f.part.mat, f.e, f.x, f.y, f.z
        X, inside = f.X, self.inside(f)
        if inside:
            C = np.ones(X.shape) * self.inner * (.90 + .2 * fbm(X + 13, .2) + .05 * f.grain)[..., None]
        elif self.white and mt not in ("tyre",):  # whitewash, brushed on and rubbed off
            a = .95 - .18 * np.clip((noise(X * A(.5, 1.3, .5) + 3, 1.) - .55) * 4, 0, 1)
            a -= .80 * np.clip((noise(X * A(.5, 1, .5) + 29, .22) - .64) * 7, 0, 1)
            a -= .75 * (e < .03) * np.clip((fbm(X + 17, .35) - .46) * 6, 0, 1)
            a -= .6 * np.clip((noise(X + 71, .9) - .84) * 12, 0, 1)
            a -= .7 * np.clip(1.0 - y, 0, 1) * np.clip(fbm(X + 5, .3) * 2.2 - .3, 0, 1)
            C = mix(C, np.ones(X.shape) * A(206, 207, 202) * (.95 + .08 * fbm(X + 51, .3) + .05 * f.grain)[..., None], np.clip(a, 0, 1))
        if mt in ("woodpaint", "board"):
            long = int(np.argmax(np.ptp(part.P, axis=0)))
            k = A(2, 2, 2)
            k[long] = .25
            C = C * (.90 + .20 * noise(X * k, 1.6))[..., None]
            C = mix(C, (134, 106, 74), np.clip((noise(X * k + 9, .9) - .72) * 6, 0, 1) * .6)
            if mt == "board" and abs(f.ny) < .5:
                C = lines(C, (y - 1.28), .007, .5)
                C = lines(C, (y - 1.42), .007, .5)
        if mt in ("guard", "step") and f.ny > .5 and mt == "step":
            C = mix(C, C * .74, ((z % .05) < .018) * .8)
        if mt == "floor" and f.ny > .5:
            i, j = np.floor(x / PX).astype(int), np.floor(z / PX).astype(int)
            C = mix(C * .86, C * .68, (((i + j) % 4 == 0) & (i % 2 == 0)) * .9)
            C = mix(C, self.dust, np.clip(fbm(X + 7, .25) * 2 - .7, 0, 1) * .5)
        if mt == "grille" and abs(f.nx) > .6:
            C = mix(C * .9, (24, 24, 24), (np.abs(z) % .05 > .020) * (e > .012) * 1.)
        if getattr(part, "lid", 0) and abs(f.nz) > .7:
            C = mix(lines(C, e - .03, .007, .7), C * 1.15, (e < PX) * .8)
        special = self.common(C, f) if mt in ("notek", "hatch", "bin") else None
        C = special if special is not None else C
        return self.own(C, f, inside)

    def own(self, C, f, inside):
        return C


__all__ = ["A", "BLACK", "PX", "RED", "TruckPainter", "WHITE", "bolts", "cross", "fbm", "glyphs", "lines", "mix", "noise", "stamp"]
