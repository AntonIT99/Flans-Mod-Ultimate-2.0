"""Paint of the Panzer I by position in metres, with schemes that fit the years of each Ausführung."""
import numpy as np

from camouflage import A, camouflage, mix
from markings import bolts, cross, lines, number
from model import build
from vehicle_kit import fbm, noise, pack, paint

W = 512  # texture width in units
PX = .0156  # a texture pixel in metres
RED, WHITE, BLACK, YELLOW = (142, 38, 32), (214, 208, 190), (28, 28, 30), (196, 164, 70)
EARTH, SAND, MUD, DUST = (112, 100, 82), (190, 164, 116), (104, 94, 80), (150, 128, 96)

# scheme: number on the turret, its colour, its outline, cross, dust, how much of it, camouflage
SCHEMES = {
    "a": {
        "brown": ("", WHITE, None, "white", EARTH, .42, "grey_brown"),  # Poland, September 1939
        "grey": ("21", WHITE, None, "cross", EARTH, .42, "grey"),
        "colourful": ("", WHITE, None, "", EARTH, .36, "colourful"),
        "desert": ("15", RED, WHITE, "cross", SAND, .52, "africa41"),
    },
    "b": {
        "brown": ("12", WHITE, None, "cross", EARTH, .42, "grey_brown"),
        "grey": ("13", YELLOW, None, "cross", EARTH, .44, "grey"),
        "desert": ("11", RED, WHITE, "cross", SAND, .52, "africa41"),
        "winter": ("24", RED, WHITE, "cross", MUD, .40, "grey_winter"),
    },
    "c": {
        "grey": ("15", WHITE, None, "cross", EARTH, .42, "grey"),
        "yellow": ("", BLACK, WHITE, "cross", DUST, .44, "yellow"),
        "stripes": ("22", RED, WHITE, "cross", DUST, .40, "stripes"),
    },
    "d": {
        "grey": ("", WHITE, None, "cross", EARTH, .34, "grey"),
        "yellow": ("", BLACK, WHITE, "cross", DUST, .36, "yellow"),
    },
    "f": {
        "grey": ("11", WHITE, None, "cross", EARTH, .42, "grey"),
        "winter": ("13", RED, WHITE, "cross", MUD, .40, "grey_winter"),
        "yellow": ("", BLACK, WHITE, "cross", DUST, .44, "yellow"),
    },
}
PLAIN = dict(steel=(80, 76, 70), gun=(50, 49, 50), jacket=(54, 53, 54), rod=(40, 40, 42), hole=(16, 16, 17), dark=(44, 40, 36))
WHEELS = {"tyre", "drum", "hub", "sprocket", "idler", "spoked", "dish", "roller", "drive"}


def painter(p, name):
    """The colour function for vehicle_kit.paint. p: the model of build()."""
    U, G, kind, late = p.tank.U, p.tank.G, p.kind, p.kind not in "ab"
    digits, fill, outline, sign, dust, amount, scheme = SCHEMES[kind][name]
    dust, white = A(*dust), scheme == "grey_winter"
    roof, TZ0 = p.roof, p.TZ0
    signs = {"a": (0., 1.17, .085), "b": (0., 1.17, .085), "c": (.04, 1.25, .09), "d": (.04, 1.25, .09), "f": (-.86, 1.40, .075)}[kind]
    marks = {"a": (-.03, 1.535, .32), "b": (-.03, 1.535, .32), "c": (.03, 1.60, .36), "d": (.03, 1.60, .36), "f": (.03, 1.785, .38)}[kind]

    def disc(part, X, N):
        D = X - part.cen
        V = D - (D @ part.axis)[..., None] * part.axis
        u0 = np.cross(part.axis, (0, 1, 0.) if abs(part.axis[1]) < .9 else (1, 0, 0.))
        u0 /= np.linalg.norm(u0)
        return np.sqrt((V ** 2).sum(-1)) / U, np.arctan2(V @ np.cross(u0, part.axis), V @ u0), V, abs(N @ part.axis) > .8

    def iron(X, grain, tone=(78, 72, 66)):
        C = np.ones(X.shape) * A(*tone) * (.86 + .3 * fbm(X + 7, .9) + .16 * grain)[..., None]
        return mix(C, (96, 70, 54), np.clip((fbm(X + 51, .5) - .52) * 5, 0, 1) * .55)

    def track(part, X, N, grain):
        C = mix(iron(X, grain), dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * amount * .8)
        if part.mat == "horn":
            return mix(C, (150, 148, 144), np.clip(-X[..., 1] - .5, 0, 1) * .6)
        z = X[..., 2]
        if N[1] > .8:  # the side on the ground
            if part.mat == "linkbar":
                C = mix(C, (142, 140, 136), np.clip(.35 + .8 * noise(X + 5, .8), 0, 1) * .9)
                return mix(C, C * .5, (np.abs(z % 1.5 - .75) < .14) * .7) if late else C
            return mix(C, C * .5, (np.abs(np.abs(z) - 1.1) < .22) * .6)
        if N[1] < -.8:  # the side the wheels run on
            return mix(C, (136, 132, 126), ((np.abs(np.abs(z) - (1.0 if late else 0.)) < .6) if kind != "f" else (np.abs(np.abs(z) - 1.9) < .8)) * .35)
        return C * .72

    def bare(part, X, M, N, e, r, flat, grain):
        """Parts without camouflage; None for painted steel."""
        o, mt = np.ones(X.shape), part.mat
        if part.sec == "fancyTrackModel":
            return track(part, X, N, grain)
        if mt == "spare":
            C = iron(X, grain, (90, 78, 67))
            t = M[..., 2] / (p.PITCH / U)
            C = mix(C, C * .42, (np.abs(t % 1 - .5) > .43) * .9)
            C = mix(C, C * .5, (np.abs(np.abs(t % 1 - .5) - .2) < .06) * .4)
            return mix(C, C * 1.25, (e < PX) * .7)
        if mt in ("hole", "dark"):
            return o * PLAIN[mt] * (1 + .25 * grain)[..., None]
        if mt in PLAIN:
            C = o * PLAIN[mt] * (1 + .12 * grain + .25 * (e < PX) + .2 * (fbm(X, .5) - .5))[..., None]
            if mt == "jacket" and not flat:  # holes of the cooling jacket
                C = mix(C, (20, 20, 21), (((M[..., 0] / .034) % 1 < .5) & (e > .004)) * .85)
            if mt in ("gun", "jacket") and flat and getattr(part, "muzzle", 0):
                C = mix(C, (12, 12, 12), (r < .011) * 1.)
            if mt == "steel":
                C = mix(C, (104, 74, 54), np.clip((fbm(X + 31, .45) - .60) * 6, 0, 1) * .6)
                C = mix(C, (200, 204, 208), (white and N[1] > .7) * np.clip((fbm(X + 4, .3) - .5) * 4, 0, 1))
            return C
        if mt == "wood":
            return o * A(142, 105, 65) * (.78 + .42 * noise(X * A(.25, 2, 2), 1.6) + .08 * grain)[..., None]
        if mt == "cable":
            return o * A(84, 80, 72) * (.86 + .22 * np.sin((X @ A(1., 2.4, 2.4)) * 3.1) + .12 * grain)[..., None]
        if mt == "lamp" and getattr(part, "lens", 0) and N[0] > .8:
            R = part.rad / U
            return mix(o * A(196, 200, 192) * (1 + .12 * grain)[..., None], A(70, 72, 70), (r > R * .86) * 1.)
        if mt == "exhaust":
            C = mix(o * (104, 82, 62), (66, 50, 44), np.clip((fbm(X, .35) - .45) * 4, 0, 1)) * (1 + .18 * grain)[..., None]
            return mix(C, (14, 13, 13), (r < .02) * 1.) if flat and getattr(part, "flame", 0) else C
        return None

    def superstructure(C, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        if N[1] > .8:
            C = C * (1 - .35 * np.clip((.64 - np.hypot(x, z - TZ0)) / .08, 0, 1))[..., None]
            return bolts(C, x - .03, np.abs(z) - (.57 if late else .74), .19, 0, .011)
        C = C * (1 - .2 * np.clip(((1.06 if late else .957) + .07 - y) / .07, 0, 1))[..., None]
        if kind == "f":
            C = lines(C, y - 1.25, .009, .3) if abs(N[2]) > .6 else C
            return bolts(C, x, y - 1.55, .17, 0, .012) if abs(N[2]) > .6 else C
        # rows of rivets along the borders of the plates
        along = x if abs(N[2]) > .6 else z
        C = bolts(C, along, y - roof + .035, .115, 0, .0105)
        return bolts(C, along + .03, y - (1.06 if late else .957) - .035, .115, 0, .0105) if N[0] < .7 else C

    def engine(C, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        half = .56 if late and kind != "f" else .64
        if N[1] > .8:
            return bolts(C, x, np.abs(z) - half + .045, .17, 0, .011)
        if abs(N[2]) > .6:
            C = bolts(C, x + .03, y - p.deck(x) + .045, .14, 0, .011)
            return lines(C, y - 1.07, .009, .3) if late else C
        if N[0] < -.5:
            C = bolts(C, np.abs(z) - half + .05, y, 9., .13, .011)
            if sign and kind in "ab":
                C = cross(C, z + .36, y - 1.02, .065) if sign == "cross" else plus(C, z + .36, y - 1.02, .07)
        return C

    def plus(C, u, v, s):
        """The plain white cross of September 1939."""
        a, b = np.abs(u), np.abs(v)
        return mix(C, WHITE, (((a < s * .36) & (b < s)) | ((b < s * .36) & (a < s))) * .95)

    def turret(C, part, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2] - TZ0
        if N[1] > .8:
            return bolts(C, x - .02, np.abs(z) - .30, .16, 0, .010)
        C = C * (1 - .2 * np.clip((roof + .09 - y) / .08, 0, 1))[..., None]
        if not late:
            C = bolts(C, x + .01, y - roof - .035, .09, 0, .010)
        if digits and abs(N[2]) > .6:
            C = number(C, digits, fill, outline, (1 if N[2] > 0 else -1) * (x - marks[0]), y - marks[1], marks[2])
        return C

    def spokes(C, th, r, r0, r1, n, width, dark=(26, 24, 22)):
        """Openings between n spokes from r0 to r1, rounded towards the rim; width: of a spoke in metres."""
        arc = (np.abs(((th / (2 * np.pi) * n) % 1) - .5) - .5) * -2 * np.pi * r / n  # distance to the middle of the nearest spoke
        hole = (r > r0) & (r < r1) & (arc > width / 2 + .012 * (r > r1 - .02))
        rim = (r > r0 - .008) & (r < r1 + .008) & (arc > width / 2 - .008) & ~hole
        return mix(mix(C, C * 1.16, rim * .8), dark, hole * .95)

    def wheel(C, part, X, V, N, r, th, flat, grain):
        o, mt, R = np.ones(X.shape), part.mat, part.rad / U
        rubber = o * A(58, 56, 54) * (.92 + .16 * fbm(X, .7) + .12 * grain)[..., None]
        bright = o * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
        lit = 1 - .30 * np.clip(V[..., 1] / U / R * 1.3, -1, 1)  # a dish is lit below its middle
        idler = part.note == "Idler" or mt == "idler"
        if mt in ("tyre", "spoked", "dish", "drum", "idler"):
            tread = bright * .75 if idler and (late or kind == "b") else rubber
            if not flat:
                return tread * (.62 if mt == "drum" else 1.)
            edge = R - (.018 if idler and (late or kind == "b") else .045 if kind != "f" else .065)
            C = C * (1 + (lit - 1) * (r < edge - .03) * np.clip((r - .06) / .04, 0, 1))[..., None]
            if mt == "dish":
                C = mix(C, C * 1.2, (np.abs(r - edge + .03) < .008) * .9)
                C = mix(C, C * .6, (np.abs(r - R * .36) < .008) * 1.)
                if kind == "f":  # ribs
                    arc = (np.abs(((th / (2 * np.pi) * 9) % 1) - .5)) * 2 * np.pi * r / 9
                    C = mix(C, C * 1.2, ((arc < .010) & (r > R * .36) & (r < edge - .03)) * .8)
                C = bolts(C, th * .105, r - .105, .105 * 2 * np.pi / 8, 0, .010)
            else:
                n, inner, outer, w = (5, .11, edge - .035, .085) if kind == "f" and not idler else (6, .09, edge - .03, .062) if late else (6, .085, edge - .028, .066)
                if mt == "drum":
                    return mix(C, rubber, (r > edge) * 1.) * .5
                C = spokes(C, th, r, inner, outer, n, w)
            C = mix(C, C * .45, (np.abs(r - edge) < .007) * 1.)
            return mix(C, tread, (r > edge) * 1.)
        if mt == "roller":
            return mix(C, rubber, (r > .07) * 1.) if flat else rubber
        if mt == "sprocket":
            n = {"f": 19, "c": 21, "d": 21}.get(kind, 20)
            tooth = np.abs(((th / (2 * np.pi) * n) % 1) - .5) >= .25
            if not flat:
                return mix(o * A(66, 62, 58), (24, 22, 20), ~tooth * .9)
            C = mix(C, (24, 22, 20), ((r > R - .030) & ~tooth) * .9)
            return mix(mix(C, bright, ((r > R - .030) & tooth) * .5), C * .5, (np.abs(r - R + .040) < .008) * .9)
        if mt == "drive" and flat:
            C = mix(C, C * .55, (np.abs(r - R * .96) < .006) * .8)
            C = bolts(C, th * R * .80, r - R * .80, R * .80 * 2 * np.pi / 10, 0, .012)
            C = lines(C, r - R * .45, .008)
            return bolts(C, th * R * .28, r - R * .28, R * .28 * 2 * np.pi / 6, 0, .009)
        return bolts(C, th * .036, r - .036, .036 * 2 * np.pi / 6, 0, .008) if flat else C

    def details(C, part, X, M, N, e, r, th, flat):
        """Joints, bolts, slits and markings of one part."""
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note, s = part.mat, part.note, 1 if nz > 0 else -1
        if sign and abs(nz) > .7 and (note in ("Superstructure", "Driver's door") if kind != "f" else note == "Engine compartment"):
            C = (cross if sign == "cross" else plus)(C, x - signs[0], y - signs[1], signs[2] * (1.35 if sign == "white" else 1.))
        if note in ("Superstructure", "Foot of the superstructure"):
            return superstructure(C, M, N)
        if note == "Engine compartment":
            return engine(C, M, N)
        if note == "Turret":
            return turret(C, part, M, N)
        if note == "Nose":
            if ny > .5:
                return bolts(C, x + .02, np.abs(z) - (.50 if late else .315), .12, 0, .011)
            C = bolts(C, z, y - (.74 if late else .84), .13, 0, .012)
            return bolts(C, z + .05, y - .40, .13, 0, .012)
        if mt == "lower":
            if nx < -.5:
                C = bolts(C, z, y - .50, .13, 0, .011)
                return lines(C, np.hypot(z, y - .72) - .13, .009) if not late else C
            return bolts(C, x, y - .36, .16, .42, .012) * .66 if abs(nz) > .7 or ny < -.5 else C
        if mt == "guard":
            if ny > .6 and np.ptp(x) > .5:  # pressed ribs
                w = (x / .11) % 1
                C = mix(C, C * .86, ((w < .22) & (e > .03)) * .7)
                C = mix(C, C * 1.10, ((w > .22) & (w < .38) & (e > .03)) * .7)
            return C
        if mt == "hatch":
            if ny > .5 and note == "Turret hatch":
                C = lines(C, e - .022, .006, .4)
                return lines(C, x + .20, .006) if not late else C
            C = lines(C, e - .024, .007, .45)
            return bolts(C, x - x.mean(), np.abs((z if ny > .5 else y) - (z if ny > .5 else y).mean()) - .1, .2, 0, .010) if note != "Driver's hatch" else C
        if mt in ("grille", "louvre", "hood"):
            if mt == "grille" and ny > .6:
                C = mix(C, (24, 23, 22), ((np.abs((x / .055) % 1 - .5) < .27) & (e > .035)) * .92)
                return lines(C, e - .026, .006)
            if mt == "louvre" and ny > .6:
                w = (x / .07) % 1
                C = mix(C, (26, 25, 24), ((w < .34) & (e > .035)) * .9)
                return mix(C, C * 1.2, ((w > .34) & (w < .55) & (e > .035)) * .7)
            if mt == "louvre" and abs(nz) > .6:
                return mix(C, (30, 28, 26), ((np.abs((y / .045) % 1 - .5) < .2) & (e > .03)) * .85)
            if abs(nz) > .6 and mt == "grille" or nx < -.6 and mt == "grille":
                return mix(C, (20, 19, 18), (e > .014) * .9)
            if mt == "hood" and ny > .6:
                C = lines(C, np.abs(np.abs(z) - .32), .008)
                return bolts(C, x + .8, np.abs(z) - .58, .16, 0, .011)
            return C
        if mt == "visor" and abs(ny) < .8:
            wide = x if abs(nz) > .6 else z
            big = note == "Driver's visor"
            C = mix(C, C * 1.15, (e < .012) * .8)
            C = mix(C, (18, 18, 20), ((np.abs(y - y.mean()) < (.012 if big else .009)) & (np.abs(wide - wide.mean()) < .33 * np.ptp(wide))) * 1.)
            return bolts(C, wide - wide.mean(), y - y.max() + .018, np.ptp(wide) * .7, 0, .009)
        if mt == "door" and flat:
            C = lines(C, r - .18, .009)
            C = bolts(C, th * .205, r - .205, .205 * 2 * np.pi / 10, 0, .012)
            return lines(C, r - .05, .008)
        if mt == "mantlet":
            if nx > .2 and not flat:
                C = lines(C, np.abs(z - TZ0) - (.44 if kind == "f" else .28 if not late else .18), .006, .4)
                if not late:  # vision slits beside the sight
                    C = mix(C, (18, 18, 20), ((np.abs(np.abs(z - TZ0 - .03) - .10) < .025) & (np.abs(y - 1.525) < .007)) * 1.)
            return C
        if mt == "sleeve":
            return lines(C, x - x.min() - .03, .007) if not flat else mix(C, (18, 18, 18), (r < .025) * .9)
        if mt == "launcher" and flat and N @ part.axis > .8:
            return mix(C, (18, 18, 18), (r < .036) * 1.)
        if mt == "muffler":
            C = mix(C, (104, 78, 60), np.clip((fbm(X + 9, .5) - .42) * 3, 0, 1) * .8)
            return lines(C, x % .22 - .11, .007) if kind in "a" else C
        if mt == "bottle":
            return lines(C, x - x.mean(), .012) if not flat else C
        if mt == "can" and abs(nz) > .6 and np.ptp(y) > .2:
            u, v = np.abs(x - x.mean()) / .17, np.abs(y - y.mean()) / .12
            return mix(C, C * .7, (np.abs(u - v) < .07) * (u < 1) * .8)
        if mt == "bin":
            C = lines(C, e - .022, .006, .4)
            return bolts(C, x - x.mean(), y - y.max() + .05, .16, 0, .012) if abs(nz) > .6 else C
        if mt in ("lid", "cupola") and flat:
            R = part.rad / U
            C = lines(C, r - R * .80, .007)
            return bolts(C, th * R * .9, r - R * .9, R * .9 * 2 * np.pi / 8, 0, .010)
        if mt == "periscope" and abs(ny) < .5:
            m = y.mean()
            C = mix(C, (22, 28, 34), ((e > .010) & (np.abs(y - m) < .018)) * 1.)
            return mix(C, (92, 112, 124), ((e > .010) & (y > m + .002) & (y < m + .014)) * .55)
        if mt == "girder" and abs(nz) > .7:
            return bolts(C, x, y - .33, .12, 0, .010)
        if mt == "leaf" and abs(nz) > .7:
            return lines(C, (y * 60) % 1 - .5, .12, .4)
        if mt == "spring" and not flat:
            return mix(C, (28, 26, 24), (((y / .045) % 1) < .42) * .85)
        if mt == "notek" and nx > .5:
            return mix(C, (30, 32, 32), (np.abs(y - y.mean()) < .012) * 1.)
        return C

    def colour(part, X, N, e):
        M = X / U - A(0, G / U, 0)
        y, ny, mt, e = M[..., 1], N[1], part.mat, e / U
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        r = th = V = None
        flat, round_ = False, hasattr(part, "cen")
        if round_:
            r, th, V, flat = disc(part, X, N)
        C = bare(part, X, M, N, e, r, flat, grain)
        if C is not None:
            return C
        running = part.sec.endswith("WheelModels")
        # ---------------- paint with streaks of rain
        C = camouflage(scheme, M, 1.9 * "abcdf".index(kind))
        C = C * (1 + .13 * (fbm(X + 13, .10) - .5) * 2 + .05 * grain)[..., None]
        C = C * (1 - .13 * np.clip((noise(X * A(1.5, .10, 1.5) + 3, 1.) - .52) * 4, 0, 1) if abs(ny) < .85 else 1 + .05 * (noise(X + 3, .5) - .5))[..., None]
        if white and mt not in WHEELS:  # whitewash, brushed on and rubbed off
            a = .95 - .18 * np.clip((noise(X * A(.5, 1.3, .5) + 3, 1.) - .55) * 4, 0, 1)
            a -= .80 * np.clip((noise(X * A(.5, 1, .5) + 29, .22) - .62) * 7, 0, 1)
            a -= .75 * (e < .03) * np.clip((fbm(X + 17, .35) - .44) * 6, 0, 1)
            a -= .6 * np.clip((noise(X + 71, .9) - .84) * 12, 0, 1)
            a -= .7 * np.clip(.95 - y, 0, 1) * np.clip(fbm(X + 5, .3) * 2.2 - .3, 0, 1)
            if ny > .7:
                a -= .6 * np.clip((fbm(X + 43, .16) - .52) * 7, 0, 1)
            C = mix(C, np.ones(X.shape) * A(206, 207, 202) * (.95 + .08 * fbm(X + 51, .3) + .05 * grain)[..., None], np.clip(a, 0, 1))
        if round_ and not running:
            C = mix(C, C * 1.20, (flat & (np.abs(part.rad / U - r - PX * .6) < PX * .7)) * .9)
        C = wheel(C, part, X, V, N, r, th, flat, grain) if running else details(C, part, X, M, N, e, r, th, flat)
        if mt in ("cast", "mantlet", "cupola"):
            C = C * (.95 + .14 * (noise(X + 3, 1.3) - .5))[..., None]
        # ---------------- wear at the borders of a plate, dust, grime
        if not round_ and not getattr(part, "tw", 0) and mt != "mantlet" and max(part.w, part.h, part.d) > 4:
            k = np.clip((fbm(X + 61, .35) - .36) * 4, 0, 1)
            C = mix(C, C * 1.20, (e < PX) * (.35 + .65 * k))
            C = mix(C, C * .80, ((e >= PX) & (e < 2.2 * PX)) * .5)
            C = mix(C, (70, 66, 62), (e < PX) * np.clip((noise(X + 23, .8) - .80) * 12, 0, 1) * .9)
        if running:
            return mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * 1.05)
        low = np.clip((1.05 - y) / .6, 0, 1)
        C = C * (1 - .20 * low)[..., None]
        C = mix(C, dust, np.clip(fbm(X + 37, .22) * 1.6 - .45, 0, 1) * (low * 1.1 + .22 * (ny > .7)) * amount)
        return C * .62 if ny < -.5 else C

    return colour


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
    return paint(p.parts, W, p.height, painter(p, name))
