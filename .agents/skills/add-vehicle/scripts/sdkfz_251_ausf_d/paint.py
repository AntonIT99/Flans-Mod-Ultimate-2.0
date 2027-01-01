"""Paint of the Sd.Kfz. 251/1 Ausf. D by position in metres: the four schemes of the pack's first model, with its number and crosses."""
import numpy as np

from camouflage import GRY, YEL, A, camouflage, mix
from model import G, U, parts
from vehicle_kit import fbm, noise, pack, paint

W = 512
H = -(-pack(parts, W) // 16) * 16
PX = .0156  # a texture pixel in metres
WHITE, BLACK, RED = (214, 210, 196), (28, 28, 30), (150, 40, 34)
# scheme: camouflage, colour of the number, its outline, paint inside, dust, how much of it
SCHEMES = {
    "grey": ("grey", WHITE, None, GRY, (112, 100, 82), .45),
    "ambush": ("ambush", WHITE, BLACK, YEL, (146, 126, 96), .42),
    "desert": ("yellow", WHITE, BLACK, YEL, (176, 152, 110), .50),
    "snow": ("grey_winter", RED, None, GRY, (104, 94, 80), .40),
}
NUMBER = "265"
SHIFT = 24.5  # part of the pattern in which no colour outweighs the others
FONT = {  # 3 x 5 pixels for number plates, rows from the top
    "W": ("101", "101", "101", "111", "101"), "H": ("101", "101", "111", "101", "101"), "1": ("010", "110", "010", "010", "111"), "2": ("111", "001", "111", "100", "111"),
    "5": ("111", "100", "111", "001", "111"), "6": ("111", "100", "111", "101", "111"), "8": ("111", "101", "111", "101", "111"), " ": ("000",) * 5}
STENCIL = {  # strokes of the number on the side, as on the first model: 5 x 9 cells
    "2": ("11111", "00001", "00001", "00001", "11111", "10000", "10000", "10000", "11111"), "6": ("11111", "10000", "10000", "10000", "11111", "10001", "10001", "10001", "11111"),
    "5": ("11111", "10000", "10000", "10000", "11111", "00001", "00001", "00001", "11111")}
SHELL = {"Upper side", "Lower side", "Rear plate", "Rear doors", "Driver's plate", "Roof", "Lower hull"}
PLAIN = dict(steel=(78, 75, 70), gun=(46, 46, 48), rod=(40, 40, 42), hole=(15, 15, 16), dark=(44, 40, 36), rubber=(38, 37, 36), cable=(52, 50, 47), strap=(74, 52, 36), dial=(30, 30, 32))


def lines(C, d, w=.009, k=.9):
    return mix(C, C * .5, (np.abs(d) < w) * k)


def bolts(C, u, v, su, sv, r=.013):
    """Rows of rivets, light above and shaded below. su, sv: spacing, sv = 0 for one row."""
    a = (u + su / 2) % su - su / 2
    b = (v + sv / 2) % sv - sv / 2 if sv else v
    d = np.hypot(a, b)
    return mix(mix(C, C * 1.30, (d < r) * .9), C * .55, ((np.hypot(a, b + r * 1.1) < r) & (d >= r)) * .8)


def glyphs(word, font, gap=1):
    rows = len(next(iter(font.values())))
    return np.array([[int(c) for c in ("0" * gap).join(font[t][i] for t in word)] for i in range(rows)])


def stamp(C, picture, u, v, cell, colour):
    """A picture of cells, centred at u = v = 0, u to the right and v up in metres."""
    h, w = picture.shape
    i, j = np.floor(h / 2 - v / cell).astype(int), np.floor(w / 2 + u / cell).astype(int)
    ok = (i >= 0) & (i < h) & (j >= 0) & (j < w)
    return mix(C, colour, np.where(ok, picture[i.clip(0, h - 1), j.clip(0, w - 1)], 0) * .96)


def outlined(picture):
    """The cells around a picture, for its dark outline."""
    p = np.pad(picture, 1)
    return np.maximum.reduce([np.roll(p, (a, b), (0, 1)) for a in (-1, 0, 1) for b in (-1, 0, 1)])


DIGITS = np.kron(glyphs(NUMBER, STENCIL, 2), np.ones((2, 2), int))


def cross(C, u, v, s, outline):
    """Balkenkreuz: white angles, on dark paint without a black bar."""
    a, b = np.abs(u) / s, np.abs(v) / s
    arm = lambda w, l: ((a < w) & (b < l)) | ((b < w) & (a < l))
    C = mix(C, BLACK, arm(.46, 1.08) * .9) if outline else C
    C = mix(C, WHITE, (arm(.36, 1) & ~arm(.20, 1)) * .96)
    return mix(C, BLACK, arm(.20, 1) * .95)


def fn(name):
    kind, ink, edge, inner, dust, amount = SCHEMES[name]
    dust, white = A(*dust), kind == "grey_winter"

    def disc(p, X, N):
        D = X - p.cen
        V = D - (D @ p.axis)[..., None] * p.axis
        u0 = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1]) < .9 else (1, 0, 0.))
        u0 /= np.linalg.norm(u0)
        return np.sqrt((V ** 2).sum(-1)) / U, np.arctan2(V @ np.cross(u0, p.axis), V @ u0), V, abs(N @ p.axis) > .8

    def bare(p, X, N, e, r, flat, grain):
        """Parts without the paint of the vehicle; None for painted steel."""
        o, mt = np.ones(X.shape), p.mat
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        g = (1 + .12 * grain)[..., None]
        if mt in ("hole", "dark", "dial"):
            C = o * PLAIN[mt] * (1 + .25 * grain)[..., None]
            if mt == "dial":  # three round instruments
                d = np.hypot((z + .35 + .05) % .10 - .05, y - 1.33)
                C = mix(C, (196, 192, 176), (np.abs(d - .034) < .008) * 1.)
                C = mix(C, (190, 60, 44), ((np.abs((z + .35 + .05) % .10 - .05) < .008) & (d < .03) & (y > 1.33)) * .9)
            return C
        if mt in PLAIN:
            C = o * PLAIN[mt] * (1 + .12 * grain + .25 * (e < PX) + .2 * (fbm(X, .5) - .5))[..., None]
            if mt == "steel":
                C = mix(C, (104, 74, 54), np.clip((fbm(X + 31, .45) - .60) * 6, 0, 1) * .6)
                C = mix(C, (200, 204, 208), (white and N[1] > .7 and y.mean() > 1.0) * np.clip((fbm(X + 4, .3) - .55) * 4, 0, 1))
            return C
        if mt in ("wood", "rifle"):
            along = np.ptp(p.P[:, 0]) > np.ptp(p.P[:, 2])
            n = noise(X * (A(.25, 2, 2) if along else A(2, 2, .25)), 1.6)
            return o * (A(142, 105, 65) if mt == "wood" else A(112, 74, 44)) * (.78 + .42 * n + .08 * grain)[..., None]
        if mt == "leather":
            C = o * A(82, 60, 44) * (.84 + .3 * fbm(X + 3, .5) + .07 * grain)[..., None]
            C = mix(C, C * 1.22, (e < PX) * 1.)
            C = lines(C, e - .035, .008, .7)
            return lines(C, (x + .1) % .30 - .15, .009, .7) if np.ptp(p.P[:, 0]) > 8 and abs(N[0]) < .5 else C
        if mt == "canvas":
            C = o * A(116, 110, 84) * (.80 + .35 * noise(X * A(.3, 2.2, 2.2) + 7, .8) + .1 * grain)[..., None]
            if flat:  # rolled layers
                C = lines(C, np.abs((r / .03) % 1 - .5) - .5, .2, .7)
            return mix(C, (200, 203, 206), (white and N[1] > .4) * np.clip((fbm(X + 4, .3) - .42) * 5, 0, 1))
        if mt in ("can", "box"):
            C = o * (A(92, 96, 72) if mt == "can" else A(84, 88, 66)) * (.90 + .2 * fbm(X + 9, .5) + .1 * grain)[..., None]
            C = mix(C, C * 1.25, (e < PX) * .8)
            if mt == "can" and abs(N[0]) > .7 or mt == "can" and abs(N[2]) > .7:  # pressed X of the canister
                u = (X - p.P.mean(0)) / np.maximum(np.ptp(p.P, axis=0), 1)
                h = u[..., 2] if abs(N[0]) > .7 else u[..., 0]
                C = lines(C, np.where(e > .03, np.abs(np.abs(h) - np.abs(u[..., 1]) * .8), 9.), .045, .7)
            if mt == "box":
                C = lines(C, np.where(abs(N[1]) < .5, y - y.mean() - .04, e - .03), .008)
            return C
        if mt == "bottle":
            return mix(o * A(76, 84, 62) * g, A(132, 42, 34), (np.abs(y - 1.27) < .035) * .9)
        if mt == "ball":
            return o * A(206, 202, 188) * g
        if mt == "mirror":
            C = o * (A(150, 166, 176) if N[0] < 0 else A(70, 70, 68)) * g
            return mix(C, (60, 60, 58), (r > .058) * 1.) if flat else C * .5
        if mt == "plate":
            C = mix(o * A(206, 202, 188) * (.95 + .1 * grain)[..., None], BLACK, (e < PX * .2) * 1.)
            if abs(N[0]) < .3:
                return C * .5
            s = 1 if N[0] > 0 else -1
            word = glyphs("WH 265" if s > 0 else "265", FONT)
            on = M - p.P.mean(0) / U + A(0, G / U, 0)
            return stamp(C, word, -s * on[..., 2], on[..., 1] / np.sqrt(1 - N[1] ** 2), PX, BLACK)
        if mt == "lamp":
            if getattr(p, "lens", 0) and N[0] > .8:  # covered but for a slit
                return mix(o * A(52, 52, 50) * g, A(214, 212, 190), ((np.abs(y - 1.215) < .016) & (np.abs(z + .70) < .07)) * 1.)
            if p.note == "Rear lights":
                C = o * inner * g
                return mix(C, A(150, 40, 32), ((np.abs(y - .985) < .022) & (np.abs(z + .93) < .03)) * 1.)
            return None
        if mt == "exhaust":
            C = mix(o * A(104, 72, 54), (66, 50, 44), np.clip((fbm(X, .35) - .45) * 4, 0, 1)) * (1 + .18 * grain)[..., None]
            return lines(C, r - .10, .010) if flat else C
        if p.sec == "fancyTrackModel":
            C = o * (A(44, 42, 41) if mt == "pad" else A(82, 75, 68)) * (.86 + .3 * fbm(X + 7, .9) + .16 * grain)[..., None]
            C = mix(C, dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * amount * .8)
            if mt == "pad":
                return mix(C, C * 1.35, (e < PX) * .7) if N[1] > .8 else C * .8
            C = mix(C, (100, 70, 52), np.clip((fbm(X + 51, .5) - .52) * 5, 0, 1) * .55)
            if mt == "horn":
                return mix(C, (150, 148, 144), np.clip(-X[..., 1] - .9, 0, 1) * .6)
            if N[1] < -.8 and mt == "link":  # the side the wheels run on, with the openings for the teeth
                C = mix(C, C * .42, ((np.abs(X[..., 0]) < .42) & (np.abs(np.abs(X[..., 2]) - .78) < .32)) * .9)
                return mix(C, (132, 128, 122), (np.abs(np.abs(X[..., 2]) - 1.7) < .35) * .35)
            return C * .8
        return None

    def f(p, X, N, e):
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        o, mt, note, e = np.ones(X.shape), p.mat, p.note, e / U
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        r = th = V = None
        flat = round_ = False
        if hasattr(p, "cen"):
            r, th, V, flat = disc(p, X, N)
            round_ = True
        C = bare(p, X, N, e, r, flat, grain)
        if C is not None:
            return C
        wheel = p.sec.endswith("WheelModels") or p.sec.endswith("FrontWheelModel")
        centre = p.P.mean(0) / U - A(0, G / U, 0)
        face = A(x.mean(), y.mean(), z.mean())
        seat = face - A(-.6, 1.25, 0)
        # faces that look into the crew compartment
        inside = mt == "inside" or note in SHELL and p.sec != "fancyTrackModel" and N @ seat < -.05 and face[1] > .42 and face[0] < 1.05 and note != "Roof"
        inside = inside or note == "Rear doors" and N @ A(-.864, -.503, 0) < -.8 and p.sec == "bodyDoorCloseModel"
        if p.sec == "bodyDoorOpenModel" and mt == "paint":
            inside = (p.P[:4].mean(0) - p.P[4:].mean(0)) @ N < 0
        # ---------------- paint with streaks of rain
        C = o * inner * 1.04 if inside else camouflage(kind, M * 1.35, SHIFT)
        C = C * (1 + .13 * (fbm(X + 13, .10) - .5) * 2 + .05 * grain)[..., None]
        C = C * (1 - .13 * np.clip((noise(X * A(1.5, .10, 1.5) + 3, 1.) - .52) * 4, 0, 1) if abs(ny) < .85 else 1 + .05 * (noise(X + 3, .5) - .5))[..., None]
        if white and not wheel and not inside:  # whitewash, brushed on and rubbed off
            a = .95 - .18 * np.clip((noise(X * A(.5, 1.3, .5) + 3, 1.) - .55) * 4, 0, 1)
            a -= .80 * np.clip((noise(X * A(.5, 1, .5) + 29, .22) - .64) * 7, 0, 1)
            a -= .75 * (e < .03) * np.clip((fbm(X + 17, .35) - .46) * 6, 0, 1)
            a -= .6 * np.clip((noise(X + 71, .9) - .84) * 12, 0, 1)
            a -= .7 * np.clip(1.0 - y, 0, 1) * np.clip(fbm(X + 5, .3) * 2.2 - .3, 0, 1)
            C = mix(C, o * A(206, 207, 202) * (.95 + .08 * fbm(X + 51, .3) + .05 * grain)[..., None], np.clip(a, 0, 1))
        out = not inside
        # ---------------- armour
        if note == "Upper side" and abs(nz) > .4 and np.ptp(p.P[:, 1]) > 4:
            s, v = np.sign(nz), (y - 1.495) * 1.22  # along the slope
            if out:
                C = bolts(C, x - .05, y - 1.325, .17, 0)
                C = bolts(C, x - .05, y - 1.665, .17, 0)
                C = bolts(C, x - .225, y - 1.5, 9., .09)
                C = stamp(C, outlined(DIGITS), s * (x + .98), v, PX, edge) if edge else C
                C = stamp(C, DIGITS, s * (x + .98), v, PX, ink)
                C = cross(C, x + .34, v, .155, edge)
            else:
                C = bolts(C, x - .05, y - 1.665, .17, 0, .010)
        if note == "Rear plate" and out and nx < -.5:
            C = bolts(C, np.abs(z) - .57, y, 9., .13)
            C = bolts(C, z, y - .59, .20, 0) if centre[1] < .8 else C
        if note == "Rear doors" and mt == "paint":
            C = mix(C, C * 1.18, (e < PX) * .9)
            C = lines(C, e - PX * 1.6, .007, .7)
            C = bolts(C, np.abs(z) - .09, y, 9., .15) if out and p.sec == "bodyDoorCloseModel" else C
        if note == "Driver's plate" and out and nx > .5:
            C = bolts(C, z, y - 1.555, .18, 0)
            C = bolts(C, z, y - 1.752, .18, 0)
        if note == "Roof" and ny > .8:
            C = bolts(C, x - .05, np.abs(z) - .685, .21, 0) if x.mean() < 0 and np.ptp(x) > 1 else C
            C = bolts(C, z, x - .62, .20, 0) if x.mean() > .3 else C
        if note == "Bonnet":
            if ny > .8:
                C = bolts(C, x - .05, np.abs(z) - (.89 - (x - .8) * .293) + .05, .17, 0)
                C = bolts(C, z, x - .86, .17, 0)
                C = lines(C, x - 1.27, .009)
                C = lines(C, np.where(x > 2.24, x - 2.25, 9.), .009)
            elif abs(nz) > .3 and N @ A(0, .6, np.sign(centre[2])) > 0:
                C = bolts(C, x - .05, y - (1.53 - (x - .8) * .152) + .05, .17, 0)
                low = np.where(x < 1.46, 1.30 - (x - .93) * .49, 1.04 - (x - 1.46) * .052)
                C = bolts(C, x - .05, y - low - .04, .17, 0)
            else:
                C = C * .5
        if note == "Nose" and nx > .4:
            C = mix(C, C * 1.15, (e < PX) * .8)
            C = bolts(C, np.abs(z) - (.50 - np.abs(y - .97) * .45), y, 9., .11) if centre[1] < .97 else C
        if note == "Stowage boxes":
            if abs(nz) > .7:
                C = bolts(C, x - .05, y - 1.275, .155, 0, .010)
                C = bolts(C, x - .05, y - .925, .155, 0, .010)
                C = cross(C, x + .165, y - 1.11, .105, edge) if kind != "ambush" else C
            if ny < -.5:
                C = C * .6
        if mt == "flap" and abs(nz) > .7:
            if note == "Flaps":
                C = mix(C, C * 1.16, (e < PX) * .9)
                C = lines(C, e - .03, .007, .7)
            else:
                C = C * 1.06
        if mt == "lid":
            if flat or round_:
                C = lines(C, r - .05, .008)
            elif ny > .5:
                C = mix(C, C * 1.16, (e < PX) * .9)
                C = lines(C, e - .035, .008)
                C = bolts(C, x - 1.76, e - .06, .17, 0, .010)
        if mt == "visor":
            C = mix(C, C * 1.18, (e < PX) * .8)
            C = bolts(C, x, e - .030, .13, 0, .009) if abs(nz) > .4 else bolts(C, z, e - .030, .13, 0, .009)
        if note == "Shield":
            C = mix(C, C * 1.2, (e < PX) * .9)
            C = bolts(C, z, e - .045, .09, 0, .009)
        if mt == "guard":
            C = mix(C, C * 1.15, (e < PX) * .7)
            if ny > .5 and np.ptp(p.P[:, 0]) > 8:  # tread pattern of the sheet
                i, j = np.floor(x / PX).astype(int), np.floor(z / PX).astype(int)
                C = mix(C, C * .84, (((i + j) % 4 == 0) & (i % 2 == 0)) * .9)
        if inside and note == "Lower hull" and ny > .8:  # chequered floor
            i, j = np.floor(x / PX).astype(int), np.floor(z / PX).astype(int)
            C = mix(C, C * .82, (((i + j) % 4 == 0) & (i % 2 == 0)) * .9)
            C = mix(C, dust, np.clip(fbm(X + 7, .25) * 2 - .7, 0, 1) * .5)
        if note == "Bulkhead of the engine":
            C = lines(C, np.abs(z) - .40, .009)
        if mt == "under" or note == "Lower hull" and out:
            C = C * .66
        # ---------------- wheels
        if wheel:
            rubber = o * A(56, 54, 52) * (.90 + .18 * fbm(X, .7) + .12 * grain)[..., None]
            iron = o * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
            turn = lambda n: th / (2 * np.pi) * n
            if mt in ("disc8", "disc6"):
                n = 8 if mt == "disc8" else 6
                if flat:
                    C = C * ((1 - .22 * np.clip(V[..., 1] / U / .25, -1, 1)))[..., None]
                    d = np.hypot((turn(n) % 1 - .5) * 2 * np.pi * r / n, r - .165)
                    C = mix(C, C * 1.22, (np.abs(d - .050) < .009) * .9)
                    C = mix(C, (24, 22, 20), (d < .042) * 1.)
                    C = mix(C, C * .5, (np.abs(r - .238) < .007) * .9)
                    C = mix(C, C * 1.2, (np.abs(r - .225) < .007) * .8)
                    C = bolts(C, th * .105, r - .105, .105 * 2 * np.pi / 8, 0, .010)
                    C = mix(C, rubber, (r > .246) * 1.)
                else:
                    C = rubber
            if mt == "sprocket":
                if flat:
                    C = mix(C, iron, (r > .262) * .7)
                    C = mix(C, C * .5, (np.abs(r - .252) < .007) * .9)
                    C = mix(C, (28, 25, 22), ((r > .205) & (r < .242) & (np.abs(turn(8) % 1 - .5) < .33)) * .9)
                else:
                    C = iron * .8
            if mt == "hub2" and flat:
                C = bolts(C, th * .095, r - .095, .095 * 2 * np.pi / 8, 0, .011)
                C = mix(C, C * .6, (np.abs(r - .06) < .008) * 1.)
            if mt == "hub" and flat:
                C = bolts(C, th * .045, r - .045, .045 * 2 * np.pi / 6, 0, .009)
            if mt == "rim":
                if flat:
                    C = C * ((1 - .22 * np.clip(V[..., 1] / U / .2, -1, 1)))[..., None]
                    d = np.hypot((turn(6) % 1 - .5) * 2 * np.pi * r / 6, (r - .178) * 1.5)
                    C = mix(C, (24, 22, 20), (d < .034) * 1.)
                    C = mix(C, C * 1.2, (np.abs(r - .225) < .009) * .9)
                    C = bolts(C, th * .145, r - .145, .145 * 2 * np.pi / 12, 0, .008)
                else:
                    C = C * .7
            if mt == "tyre":
                C = rubber
                across = X @ p.axis / U
                if getattr(p, "tread", 0) and not flat:  # blocks of the cross-country tread
                    block = (np.floor(turn(28)) + np.floor(np.abs(across - p.cen @ p.axis / U) / .038)) % 2
                    C = mix(C, C * .55, (block == 0) * .85)
                elif flat:
                    C = lines(C, r - .30, .008)
                else:
                    C = mix(C, C * .7, (np.abs(turn(28) % 1 - .5) < .16) * (r > .37) * .8)
            return mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * (1.05 if mt != "tyre" else .8))
        # ---------------- wear at the borders of a plate, dust, grime
        if not round_ and max(p.w, p.h, p.d) > 4 and not inside:
            k = np.clip((fbm(X + 61, .35) - .36) * 4, 0, 1)
            C = mix(C, C * 1.20, (e < PX) * (.35 + .65 * k))
            C = mix(C, C * .80, ((e >= PX) & (e < 2.2 * PX)) * .5)
            C = mix(C, (70, 66, 62), (e < PX) * np.clip((noise(X + 23, .8) - .78) * 12, 0, 1) * .9)
        if inside:
            return C * (.80 + .20 * np.clip((y - .5) / .8, 0, 1))[..., None]
        low = np.clip((1.25 - y) / .8, 0, 1)
        C = C * (1 - .18 * low)[..., None]
        C = mix(C, dust, np.clip(fbm(X + 37, .22) * 1.6 - .45, 0, 1) * (low * 1.1 + .22 * (ny > .7)) * amount)
        return C * .62 if ny < -.5 else C
    return f


def skin(name):
    return paint(parts, W, H, fn(name))
