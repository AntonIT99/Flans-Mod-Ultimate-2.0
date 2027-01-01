"""Paint of the Panther by position in metres, with schemes that fit the months of each Ausführung."""
import numpy as np

from camouflage import A, camouflage, mix
from markings import bolts, cross, lines, number
from model import AX, EARLY, LATE, TY, WY, build
from vehicle_kit import fbm, noise, pack, paint

W = 512  # texture width in units
PX = .0156  # a texture pixel in metres
RED, WHITE, BLACK = (142, 38, 32), (214, 208, 190), (28, 28, 30)
DUST, MUD = (150, 128, 96), (104, 94, 80)

# scheme: state of the tank, None where there is only one, number, its colour, its outline, height of its field, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "d": {
        "yellow": (EARLY, "121", RED, WHITE, .46, DUST, .48, "yellow", False),
        "green_stripes": (EARLY, "445", BLACK, None, .34, DUST, .45, "green_stripes", False),
        "patches": (LATE, "512", RED, WHITE, .46, DUST, .40, "patches", True),
        "winter": (LATE, "234", RED, WHITE, .46, MUD, .42, "winter", True),
    },
    "a": {
        "yellow": (LATE, "215", RED, WHITE, .46, DUST, .48, "yellow", True),
        "net": (EARLY, "135", BLACK, WHITE, .46, DUST, .48, "net", True),
        "stripes": (LATE, "424", RED, WHITE, .46, DUST, .42, "stripes", True),
        "patches": (LATE, "831", BLACK, WHITE, .46, DUST, .40, "patches", True),
        "winter": (EARLY, "512", RED, WHITE, .46, MUD, .42, "winter", True),
    },
    "g": {
        "yellow": (EARLY, "321", BLACK, WHITE, .46, DUST, .46, "yellow", True),
        "stripes": (EARLY, "204", RED, WHITE, .46, DUST, .42, "stripes", True),
        "ambush": (EARLY, "132", BLACK, WHITE, .46, DUST, .36, "ambush", True),
        "primer": (LATE, "", BLACK, WHITE, .46, DUST, .34, "primer", False),
        "patches": (LATE, "111", RED, WHITE, .46, MUD, .38, "patches", False),
        "winter": (LATE, "215", RED, WHITE, .46, MUD, .42, "winter", False),
        "green": (LATE, "301", None, WHITE, .46, DUST, .36, "green", False),
    },
    "f": {
        "green": (None, "101", None, WHITE, .42, DUST, .32, "green", False),
        "plain_green": (None, "", None, WHITE, .42, DUST, .34, "plain_green", False),
        "primer": (None, "", None, WHITE, .42, DUST, .32, "primer", False),
    },
}
COATED = {"Superstructure", "Engine compartment", "Nose", "Sponsons", "Turret", "Cheeks of the turret front"}
PLAIN = dict(steel=(80, 76, 70), gun=(50, 49, 50), rod=(40, 40, 42), hole=(16, 16, 17), dark=(44, 40, 36))
RUNNING = {"tyre", "drum", "hub", "hub2", "sprocket", "idler", "steelwheel", "steelwheel2"}


def zimmerit(C, M, X, N):
    """Ridges of the paste against magnetic mines, combed in small fields, chipped here and there."""
    along = M[..., 0] if abs(N[2]) > abs(N[0]) else M[..., 2]
    field = np.floor(along / .24 + .35 * np.sin(np.floor(M[..., 1] / .30) * 2.1))
    row = np.floor(M[..., 1] * 64 + field * 1.4 + .6 * np.sin(along * 9))
    ridge = np.where(row % 3 == 0, .82, np.where(row % 3 == 1, 1.08, 1.0))
    chip = np.clip((noise(X + 83, .42) - .80) * 14, 0, 1)
    C = C * (ridge * (1 - chip) + chip)[..., None]
    return mix(C, C * .74 + A(24, 20, 15), chip * .8)


def painter(p, name, schemes=SCHEMES, coated=frozenset(COATED), shift=None, own=None):
    """The colour function for vehicle_kit.paint. p: the model of build().

    A vehicle with the same kind of parts can borrow it with schemes and coated plates of its own. own(C, part, X, V, M, N, e, r, th, flat) then paints
    what differs and returns None for the rest, shift picks another part of the camouflage.
    """
    U, G, kind = p.tank.U, p.tank.G, p.kind
    state, digits, fill, outline, size, dust, amount, scheme, paste = schemes[kind][name]
    dust, white, old = A(*dust), scheme == "winter", kind in "da"
    CX, _, CZ = p.cupola
    roof = 2.0  # parts above it belong to the turret

    def camo(part, M):
        if kind == "f" and scheme == "primer" and part.sec in TURRET:
            return camouflage("plain_green", M)
        return camouflage(scheme, M, .7 * "dagf".index(kind) if shift is None else shift)

    def disc(part, X, N):
        D = X - part.cen
        V = D - (D @ part.axis)[..., None] * part.axis
        u0 = np.cross(part.axis, (0, 1, 0.) if abs(part.axis[1]) < .9 else (1, 0, 0.))
        u0 /= np.linalg.norm(u0)
        return np.sqrt((V ** 2).sum(-1)) / U, np.arctan2(V @ np.cross(u0, part.axis), V @ u0), V, abs(N @ part.axis) > .8

    def link(part, X, M, e, grain):
        """Spare links on the armour: pins between them, two pockets for the teeth in each."""
        C = np.ones(X.shape) * A(90, 78, 67) * (.84 + .3 * fbm(X + 7, .9) + .14 * grain)[..., None]
        C = mix(C, (104, 70, 50), np.clip((fbm(X + 51, .5) - .47) * 5, 0, 1) * .6)
        if part.mat == "sparehorn":
            return mix(C, C * 1.25, (e < .016) * .8)
        middle, along, across, length = part.row
        t, v = ((M - middle) @ along / length + .5) * round(length / .15), np.abs((M - middle) @ across) / .66
        cell = np.abs(t % 1 - .5)
        C = mix(C, C * .42, (cell > .44) * .9)
        C = mix(C, C * .5, (np.abs(cell - .2) < .05) * (v < .46) * .5)
        C = mix(C, C * .45, ((np.abs(v - .33) < .08) & (cell < .30)) * .85)
        return mix(C, C * 1.22, (e < .016) * .6)

    def track(part, X, N, grain):
        C = np.ones(X.shape) * A(78, 72, 66) * (.86 + .3 * fbm(X + 7, .9) + .16 * grain)[..., None]
        C = mix(C, (96, 70, 54), np.clip((fbm(X + 51, .5) - .52) * 5, 0, 1) * .55)
        C = mix(C, dust, np.clip((fbm(X + 91, .6) - .40) * 3, 0, 1) * amount * .8)
        if part.mat == "horn":
            return mix(C, (150, 148, 144), np.clip(-X[..., 1] - 1., 0, 1) * .6)
        if N[1] > .8:  # the side on the ground is worn bright on its bar, which later links have cut into cleats
            if part.mat == "linkbar":
                C = mix(C, (142, 140, 136), np.clip(.35 + .8 * noise(X + 5, .8), 0, 1) * .9)
                return C if kind == "d" else mix(C, C * .5, (np.abs(X[..., 2] % 1.5 - .75) < .16) * .8)
            return mix(C, C * .55, (np.abs(np.abs(X[..., 0]) - .78) < .14) * .7)
        if N[1] < -.8:  # the side the wheels run on
            C = mix(C, C * .45, ((np.abs(X[..., 0]) < .35) & (np.abs(np.abs(X[..., 2]) - 3.4) < .55)) * .8)
            return mix(C, (136, 132, 126), (np.abs(np.abs(X[..., 2]) - 1.2) < .7) * .35)
        return C * .72

    def bare(part, X, M, N, e, r, flat, grain):
        """Parts without camouflage; None for painted steel."""
        o, mt = np.ones(X.shape), part.mat
        if part.sec == "fancyTrackModel":
            return track(part, X, N, grain)
        if mt in ("spare", "sparehorn"):
            return link(part, X, M, e, grain)
        if mt in ("hole", "dark"):
            return o * PLAIN[mt] * (1 + .25 * grain)[..., None]
        if mt in PLAIN:
            C = o * PLAIN[mt] * (1 + .12 * grain + .25 * (e < PX) + .2 * (fbm(X, .5) - .5))[..., None]
            C = mix(C, (104, 74, 54), np.clip((fbm(X + 31, .45) - .60) * 6, 0, 1) * .6)
            return mix(C, (200, 204, 208), (white and N[1] > .7) * np.clip((fbm(X + 4, .3) - .5) * 4, 0, 1)) if mt == "steel" else C
        if mt == "wood":
            return o * A(142, 105, 65) * (.78 + .42 * noise(X * A(.25, 2, 2), 1.6) + .08 * grain)[..., None]
        if mt == "cable":
            return o * A(84, 80, 72) * (.86 + .22 * np.sin((X @ A(1., 2.4, 2.4)) * 3.1) + .12 * grain)[..., None]
        if mt == "lamp" and getattr(part, "lens", 0) and N[0] > .8:
            return mix(o * A(196, 200, 192) * (1 + .12 * grain)[..., None], A(70, 72, 70), (r > .072) * 1.)
        if mt in ("exhaust", "pipe", "flame"):
            tone = dict(exhaust=(104, 82, 62), pipe=(94, 72, 56), flame=(84, 66, 54))[mt]
            C = mix(o * tone, (66, 50, 44), np.clip((fbm(X, .35) - .45) * 4, 0, 1)) * (1 + .18 * grain)[..., None]
            C = mix(C, (38, 34, 32), np.clip((M[..., 1] - 1.78) * 5, 0, 1) * .7)
            return mix(C, (14, 13, 13), (r < .078) * 1.) if mt == "flame" and flat and kind == "f" and M[..., 0].mean() < -3.88 else C
        return None

    def superstructure(C, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        if N[1] > .8:
            a = np.abs(z)
            C = lines(C, x - 1.06, .010)  # front roof plate, bolted for work on the gearbox
            C = bolts(C, x - .1, a - 1.20, .24, 0, .012)
            C = lines(C, np.where(x > 1.06, a - 1.02, 9.), .009)
            C = bolts(C, z, x - 1.10, .22, 0, .012)
            C = lines(C, a - 1.245, .008, .3)
            return C * (1 - .35 * np.clip((1.05 - np.hypot(x, z)) / .10, 0, 1))[..., None]
        if abs(N[2]) > .6:
            C = lines(C, y - 1.44, .012)
            d = x - (2.04 + (1.87 - y) / .712)  # the glacis interlocks with the sides
            C = lines(C, d + .11, .009)
            C = lines(C, np.where((d > -.11) & (np.abs((y - 1.53) % .22 - .11) < .012), 0., 9.), .009)
            return C * (1 - .2 * np.clip((1.50 - y) / .07, 0, 1))[..., None]
        if N[0] > .4:  # glacis
            edge = p.hull.wide(y) - np.abs(z)
            C = lines(C, edge - .045, .010)
            C = lines(C, np.where((edge < .045) & (np.abs((y - 1.53) % .22 - .11) < .012), 0., 9.), .009)
            C = lines(C, y - 1.835, .009)
            return lines(C, np.where(y < 1.50, np.abs(z) - .93, 9.), .010)
        return C

    def engine(C, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        a = np.abs(z)
        if N[1] > .8:
            C = lines(C, x + 1.215, .010)
            C = lines(C, np.where(a > .47, x + 1.66, 9.), .009)
            C = lines(C, np.where(a > .47, x + 2.64, 9.), .009)
            C = lines(C, a - .48, .010)
            C = lines(C, np.where(a < .48, x + 2.52, 9.), .010)
            C = bolts(C, x, a - .525, .215, 0, .012)
            C = bolts(C, x + .1, a - 1.20, .24, 0, .012)
            C = lines(C, a - 1.245, .008, .3)
            return bolts(C, z, x + 3.10, .25, 0, .012)
        if abs(N[2]) > .6:
            C = lines(C, x + 1.20, .009, .35)
            C = lines(C, y - 1.44, .012)
            return lines(C, x - p.hull.rear(y) - .08, .009)
        if N[0] < -.5:
            C = lines(C, p.hull.wide(y) - a - .045, .010)
            return bolts(C, a - .55, y - 1.60, 9., .2, .013)
        return C

    def turret(C, part, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        if N[1] > .8:
            C = C * (1 - .25 * np.clip((.52 - np.hypot(x - CX, z - CZ)) / .06, 0, 1))[..., None]
            C = bolts(C, x - .05, np.abs(z) - .62, .33, 0, .012)
            return C if kind == "f" else lines(C, x + .06, .008, .35)
        C = C * (1 - .2 * np.clip((1.97 - y) / .08, 0, 1))[..., None]
        if N[0] < -.8:  # rear, its edges are toothed into the sides
            C = lines(C, np.abs(z) - (.735 - (y - 1.885) * .24), .010)
            if digits and kind != "f":
                C = number(C, digits, fill, outline, z + .34, y - 2.24, size * .9)
            if kind == "f":
                C = lines(C, np.hypot(z - .46, y - 2.49) - .09, .010)
                C = lines(C, np.hypot(z - .46, y - 2.49) - .03, .009)
            return C
        if N[0] > .8:
            return lines(C, np.abs(z) - (.755 - (y - 1.885) * .33), .010)
        s = 1 if N[2] > 0 else -1
        if digits:
            C = number(C, digits, fill, outline, s * (x + (.13 if kind != "f" else .22)), y - (2.23 if kind != "f" else 2.30), size)
        return cross(C, x - (.50 if kind != "f" else .52), y - 2.08, .09) if kind != "f" else cross(C, x - .36, y - 2.22, .09)

    def wheel(C, part, X, V, N, r, th, flat, grain):
        o, mt = np.ones(X.shape), part.mat
        rubber = o * A(58, 56, 54) * (.92 + .16 * fbm(X, .7) + .12 * grain)[..., None]
        iron = o * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
        if mt in ("tyre", "drum"):
            if not flat:
                return rubber * (.62 if mt == "drum" else 1.)
            # the disc is a deep dish: lit below its middle, dark above
            C = C * ((1 - .34 * np.clip(V[..., 1] / U / .25, -1, 1) * np.clip((r - .10) / .05, 0, 1) * (r < .285)) * (.72 + .28 * np.clip((r - .09) / .17, 0, 1)))[..., None]
            C = mix(C, C * 1.22, (np.abs(r - .292) < .009) * .9)
            n = 16 if kind == "d" else 24
            C = bolts(C, th * .318, r - .318, .318 * 2 * np.pi / n, 0, .012)
            C = mix(C, C * .45, (np.abs(r - .343) < .008) * 1.)
            C = mix(C, C * .55, (np.abs(r - .100) < .009) * 1.)
            C = bolts(C, th * .125, r - .125, .125 * 2 * np.pi / 8, 0, .011)
            C = mix(C, rubber, (r > .350) * 1.)
            C = mix(C, rubber * .72, (np.abs(r - .378) < .006) * .8)
            return C * (.62 if mt == "drum" else 1.)
        if mt == "sprocket":
            tooth = np.abs(((th / (2 * np.pi) * 17) % 1) - .5) >= .25
            if not flat:
                return mix(o * A(66, 62, 58), (24, 22, 20), ~tooth * .9)
            C = mix(C, (24, 22, 20), ((r > .345) & ~tooth) * .9)
            C = mix(C, iron, ((r > .345) & tooth) * .5)
            C = mix(C, C * .5, (np.abs(r - .332) < .009) * .9)
            C = bolts(C, th * .305, r - .305, .305 * 2 * np.pi / 18, 0, .012)
            return mix(C, (28, 25, 22), ((r > .185) & (r < .275) & (np.abs(((th / (2 * np.pi) * 8) % 1) - .5) < .32)) * .9)  # openings between the spokes
        if mt == "idler":
            if not flat:
                return iron * .75
            later = kind == "f" or kind == "g" and state == LATE
            inner, n, w = (.105, 7, .36) if later else (.175, 7, .22)
            C = mix(C, (30, 27, 24), ((r > inner) & (r < .245) & (np.abs(((th / (2 * np.pi) * n) % 1) - .5) < w)) * .92)
            C = mix(C, C * 1.2, (np.abs(r - .252) < .010) * .8)
            return mix(C, iron, (r > .275) * .5)
        if mt == "hub2" and flat:
            C = bolts(C, th * .11, r - .11, .11 * 2 * np.pi / 8, 0, .012)
            return mix(C, C * .6, (np.abs(r - .06) < .008) * 1.)
        return bolts(C, th * .045, r - .045, .045 * 2 * np.pi / 6, 0, .009) if flat else C

    def details(C, part, X, M, N, e, r, th, flat):
        """Joints, bolts, slits and markings of one part."""
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note = part.mat, part.note
        if note == "Superstructure":
            return superstructure(C, M, N)
        if note == "Engine compartment":
            return engine(C, M, N)
        if note in ("Turret", "Cheeks of the turret front") and note == "Turret":
            return turret(C, part, M, N)
        if note == "Nose":
            C = lines(C, np.abs(z) - .85, .010)
            return C if ny > 0 else bolts(C, z, y - .56, .28, 0, .013)
        if mt == "lower" or note == "Sponsons":
            if nx < -.5:
                C = lines(C, np.abs(z) - .84, .010)
                return bolts(C, z, y - .62, .26, 0, .014)
            return C * .60 if abs(nz) > .7 or ny < -.5 else C
        if mt == "guard" and abs(nx) + abs(ny) > .8 and np.ptp(z) > .4:
            return lines(C, np.abs(z) - 1.30, .009, .3)
        if mt == "hatch":
            if flat:
                C = lines(C, r - .235, .010)
                return bolts(C, th * .262, r - .262, .262 * 2 * np.pi / 12, 0, .011)
            if ny > .5 and note.startswith("Hatch above"):
                C = lines(C, e - .03, .008)
                return bolts(C, x + 1.97, np.abs(z) - .345, .22, 0, .013)
            if ny > .5:
                a = np.hypot(x - 1.42, np.abs(z) - .56)
                C = lines(C, a - .15, .010)
                return bolts(C, x - 1.42, np.abs(z) - .56, .42, .50, .014)
        if mt == "grille" and ny > .7:
            C = mix(C, (26, 25, 24), ((np.abs((x / .06) % 1 - .5) < .27) & (e > .045)) * .92)
            C = mix(C, C * 1.2, (np.abs(np.abs(z) - .91) < .012) * .8)
            return lines(C, e - .035, .007)
        if mt == "fan" and flat:
            C = mix(C, (24, 23, 22), ((np.abs((r / .045) % 1 - .5) < .28) & (r < .235) & (r > .05)) * .92)
            return mix(C, C * 1.35 + 14, ((np.abs(np.sin(th * 2)) < .012 / np.maximum(r, .03)) & (r < .235)) * .8)
        if note == "Fan" and flat:
            return lines(bolts(C, th * .20, r - .20, .2 * 2 * np.pi / 8, 0, .012), r - .155, .010)
        if mt == "visor" and nx > .4:
            C = mix(C, (18, 18, 20), ((np.abs(y - 1.69) < .018) & (np.abs(z + .49) < .10)) * 1.)
            return lines(C, e - .02, .008)
        if mt == "cast" and note == "Flap of the bow MG" and nx > .4:
            return lines(C, np.abs(z - .49) - .035, .009)
        if mt == "tool":
            return lines(C, x - x.mean(), .012)
        if mt == "bin":
            if nx < -.5:
                C = lines(C, e - .03, .007)
                C = mix(C, C * .8, (np.abs((np.abs(z) - 1.12) * (1.5 - y)) < .0016) * (e > .04) * .5)  # pressed cross
                return cross(C, z + 1.02, y - 1.45, .09) if z.mean() < 0 else C
            return lines(C, x - x.mean(), .010) if note == "Tool box" else C
        if mt == "binlid" and ny > .5:
            return lines(C, np.abs(z) - np.abs(z).mean(), .010)
        if mt == "tube":
            return lines(C, (x if old or kind == "g" else z) % .66 - .33, .010) if not flat else lines(C, r - .05, .009)
        if mt == "skirt" and abs(ny) < .7:
            C = C * (1 + .11 * (noise(X * A(1, 1, 0) + 57, .22) - .5))[..., None]
            C = mix(C, (112, 74, 54), np.clip((noise(X + 23, .30) - .78) * 9, 0, 1) * np.clip((fbm(X + 5, .9) - .4) * 5, 0, 1) * .75)
            C = mix(C, (96, 78, 64), (e < PX) * np.clip((noise(X + 63, .5) - .55) * 6, 0, 1) * .8)
            C = lines(C, np.where(e > PX, e - PX * 1.5, 9.), .007, .28)
            C = bolts(C, x - x.min() - .10, y - y.max() + .12, np.ptp(x) - .20, 0, .015)
            return mix(C, dust, np.clip((1.2 - y) * 1.6, 0, 1) * np.clip(fbm(X + 3, .3) * 1.8 - .4, 0, 1) * amount)
        if mt == "periscope" and abs(ny) < .5 and not (kind == "d" and y.mean() > roof):
            facing = nx > .5 if y.mean() < roof or note != "Periscopes of the cupola" else N @ np.array((M.mean((0, 1)) - A(CX, 0, CZ)) * A(1, 0, 1)) > .2
            if facing:
                m = y.mean()
                C = mix(C, (22, 28, 34), ((e > .014) & (np.abs(y - m) < .026)) * 1.)
                return mix(C, (92, 112, 124), ((e > .014) & (y > m + .004) & (y < m + .022)) * .55)
        if mt == "periscope" and kind == "d" and y.mean() > roof and abs(ny) < .5:
            return mix(C, (16, 18, 22), ((np.abs(y - 2.775) < .010) & (e > .02)) * 1.)
        if mt == "lid" and flat:
            R = part.rad / U
            C = lines(C, r - R * .84, .010)
            C = bolts(C, th * R * .92, r - R * .92, R * .92 * 2 * np.pi / 8, 0, .012)
            return lines(C, r - R * .3, .010)
        if mt == "mantlet" and abs(nx) > .2:
            C = mix(C, C * .6, (np.abs(y - 1.99) < .007) * (note == "Mantlet with a chin") * .6)
            return C
        if note == "Cheeks of the turret front":
            return lines(C, e - .02, .009) if nx > .4 else C
        if mt == "barrel":
            return mix(C, C * .62, (np.abs(x - 3.2) < .010) * .8)
        if mt == "brake":
            C = mix(C, (38, 35, 33), np.clip((fbm(X + 9, .7) - .30) * 2.6, 0, 1) * (.75 if x.mean() > 5.1 else .35))
            if flat and nx > .8:
                C = mix(C, (12, 12, 12), (r < .040) * 1.)
                C = mix(C, (120, 116, 108), (np.abs(r - .050) < .010) * .8)
            return C
        if mt == "launcher" and flat and N @ part.axis > .8:
            return mix(C, (18, 18, 18), (r < .034) * 1.)
        if note == "Cover of the gearbox of the fans" and flat:
            C = bolts(C, th * .21, r - .21, .21 * 2 * np.pi / 10, 0, .013)
            return lines(C, r - .09, .010)
        if note == "Pistol ports" and flat:
            return lines(C, r - .022, .009)
        return C

    def colour(part, X, N, e):
        M = X / U - A(0, G / U, 0)
        y, ny, mt, note, e = M[..., 1], N[1], part.mat, part.note, e / U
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
        C = camo(part, M)
        C = C * (1 + .13 * (fbm(X + 13, .10) - .5) * 2 + .05 * grain)[..., None]
        C = C * (1 - .13 * np.clip((noise(X * A(1.5, .10, 1.5) + 3, 1.) - .52) * 4, 0, 1) if abs(ny) < .85 else 1 + .05 * (noise(X + 3, .5) - .5))[..., None]
        if paste and note in coated and abs(ny) < .8:
            C = zimmerit(C, M, X, N)
        if white and mt not in RUNNING and mt != "brake":  # whitewash, brushed on and rubbed off
            a = .95 - .18 * np.clip((noise(X * A(.5, 1.3, .5) + 3, 1.) - .55) * 4, 0, 1)
            a -= .80 * np.clip((noise(X * A(.5, 1, .5) + 29, .22) - .62) * 7, 0, 1)
            a -= .75 * (e < .03) * np.clip((fbm(X + 17, .35) - .44) * 6, 0, 1)
            a -= .6 * np.clip((noise(X + 71, .9) - .84) * 12, 0, 1)
            a -= .7 * np.clip(1.15 - y, 0, 1) * np.clip(fbm(X + 5, .3) * 2.2 - .3, 0, 1)
            if ny > .7:
                a -= .6 * np.clip((fbm(X + 43, .16) - .52) * 7, 0, 1)
            C = mix(C, np.ones(X.shape) * A(206, 207, 202) * (.95 + .08 * fbm(X + 51, .3) + .05 * grain)[..., None], np.clip(a, 0, 1))
        if round_ and not running:
            C = mix(C, C * 1.20, (flat & (np.abs(part.rad / U - r - PX * .6) < PX * .7)) * .9)
        special = own(C, part, X, V, M, N, e, r, th, flat) if own else None
        if special is not None:
            C = special
        else:
            C = wheel(C, part, X, V, N, r, th, flat, grain) if running else details(C, part, X, M, N, e, r, th, flat)
        if mt in ("cast", "mantlet", "exhaust", "cupola"):
            C = C * (.95 + .14 * (noise(X + 3, 1.3) - .5))[..., None]
        # ---------------- wear at the borders of a plate, dust, grime
        if not round_ and not getattr(part, "tw", 0) and mt not in ("skirt", "mantlet") and max(part.w, part.h, part.d) > 4:
            k = np.clip((fbm(X + 61, .35) - .36) * 4, 0, 1)
            C = mix(C, C * 1.20, (e < PX) * (.35 + .65 * k))
            C = mix(C, C * .80, ((e >= PX) & (e < 2.2 * PX)) * .5)
            C = mix(C, (70, 66, 62), (e < PX) * np.clip((noise(X + 23, .8) - .80) * 12, 0, 1) * .9)
        if running:
            return mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * 1.05)
        low = np.clip((1.45 - y) / .8, 0, 1)
        C = C * (1 - .20 * low)[..., None]
        C = mix(C, dust, np.clip(fbm(X + 37, .22) * 1.6 - .45, 0, 1) * (low * 1.1 + .22 * (ny > .7)) * amount)
        return C * .62 if ny < -.5 else C

    return colour


TURRET = {"turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel", "mountModel"}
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
    return paint(p.parts, W, p.height, painter(p, name), SCHEMES[kind][name][0])
