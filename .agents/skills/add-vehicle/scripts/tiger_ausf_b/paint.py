"""Paint of the Tiger Ausf. B: the painter of the Panther for surfaces, wear and the parts both had, the plates and markings of this tank, schemes of 1944/45."""
import importlib.util
from pathlib import Path

import numpy as np

from cat_parts import steel_wheel_face
from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import BASE, EARLY, LAST, LATE, build  # of this folder; the painter of the Panther takes its positions from it
from vehicle_kit import fbm, pack, paint

spec = importlib.util.spec_from_file_location("panther_paint", Path(__file__).resolve().parents[1] / "panther/paint.py")
cat = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cat)
W = 512  # texture width in units
PX, RED, WHITE, BLACK, DUST, MUD = cat.PX, cat.RED, cat.WHITE, cat.BLACK, cat.DUST, cat.MUD

OLIVE, BLUE, LEMON = (78, 84, 56), (44, 62, 104), (206, 176, 74)
# scheme: state of the tank, number, its colour, its outline, height of its field, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "p": {
        "yellow": (EARLY, "11", BLACK, WHITE, .62, DUST, .46, "yellow", True),  # Panzer-Kompanie (Funklenk) 316, February 1944
        "stripes": (LATE, "111", BLACK, WHITE, .62, DUST, .42, "stripes", True),  # s.Pz.Abt. 503, Normandy, July 1944
        "green": (LATE, "", None, None, .62, DUST, .40, "green_stripes", True),  # s.Pz.Abt. 506, Arnhem, September 1944
        "winter": (LATE, "", None, None, .62, MUD, .40, "winter", True),  # s.Pz.Abt. 503, Hungary, December 1944
    },
    "h": {
        "ambush": (LATE, "233", BLACK, WHITE, .62, DUST, .38, "ambush", True),  # s.Pz.Abt. 503, Budapest, October 1944
        "patches": (LATE, "104", OLIVE, WHITE, .62, DUST, .42, "patches", True),  # s.SS-Pz.Abt. 101, France, August 1944
        "brown": (LATE, "314", BLACK, LEMON, .62, DUST, .42, "brown_stripes", True),  # s.Pz.Abt. 506, autumn 1944
        "stripes": (LATE, "332", BLUE, WHITE, .62, MUD, .40, "stripes", False),  # s.SS-Pz.Abt. 501, Ardennes, December 1944
        "primer": (LATE, "213", BLACK, WHITE, .62, MUD, .36, "primer_three", False),  # the same, La Gleize, December 1944
        "winter": (LATE, "", None, None, .62, MUD, .40, "winter", False),  # s.Pz.Abt. 509, Hungary, January 1945
        "green": (LAST, "314", BLACK, None, .62, DUST, .36, "green", False),  # s.SS-Pz.Abt. 503, Berlin, April 1945
    },
}


def marks(C, kind, name, s, x, y):
    """Number and cross on the side s of the turret, -1 is the left. x, y: position on the tank; u runs to the right for someone who looks at the side."""
    _, digits, fill, outline, size = SCHEMES[kind][name][:5]
    u = s * (x + .12)
    if (kind, name) == ("h", "ambush"):  # after photographs: the left side had the cross alone
        return number(cross(C, u + .42, y - 2.38, .10), digits, fill, outline, u - .02, y - 2.38, size) if s > 0 else cross(C, u, y - 2.38, .10)
    if (kind, name) == ("h", "brown"):  # the cross stood behind the first digit
        C = number(C, digits[0], fill, outline, u + .33, y - 2.38, size)
        return number(cross(C, u + .10, y - 2.36, .09), digits[1:], fill, outline, u - .21, y - 2.38, size)
    if not digits:
        return cross(C, u, y - 2.34, .15 if (kind, name) == ("p", "green") else .10)
    return cross(number(C, digits, fill, outline, u, y - 2.45, size), u, y - 2.15, .085)


COATED = {"Superstructure", "Engine compartment", "Nose", "Sponsons", "Turret", "Front of the turret", "Bulge below the cupola"}


def details(p, name, schemes, teeth):
    """Colours of the parts that differ from those of the Panther, for the painter of that tank. A vehicle on the same hull can borrow it with schemes of its own. teeth: of the sprocket."""
    U, old = p.tank.U, p.kind == "p"
    state, digits, fill, outline = schemes[p.kind][name][:4]
    hull = p.hull
    CX, _, CZ = p.cupola

    def body(C, M, N, rear):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        a = np.abs(z)
        if N[1] > .8:
            C = lines(C, a - 1.275, .008, .3)  # the sides stand beside the roof plates
            C = C * (1 - .35 * np.clip((1.06 - np.hypot(x, z)) / .08, 0, 1))[..., None]
            if not rear:
                C = lines(C, x - 1.60, .010)  # front plate of the roof, bolted for work on the gearbox
                C = bolts(C, z, x - 1.64, .24, 0, .012)
                C = bolts(C, x, a - 1.235, .24, 0, .012)
                return lines(C, x - 2.60, .009)
            C = lines(C, x + 1.155, .010)
            C = lines(C, np.where(a > .47, x + 1.71, 9.), .009)
            C = lines(C, np.where(a > .47, x + 2.56, 9.), .009)
            C = lines(C, a - .475, .010)
            C = bolts(C, x, a - .515, .215, 0, .012)
            C = bolts(C, x + .1, a - 1.235, .24, 0, .012)
            return bolts(C, z, x + 3.10, .25, 0, .012)
        if abs(N[2]) > .6:
            if rear:
                C = lines(C, x - hull.rear(y) - .08, .009)
            else:
                d = x - hull.front(y)  # the glacis interlocks with the sides
                C = lines(C, d + .17, .010)
                C = lines(C, np.where((d > -.17) & (np.abs((y - 1.53) % .24 - .12) < .012), 0., 9.), .009)
            return C * (1 - .25 * np.clip((1.20 + .0535 * (x + 3) - y) / .07, 0, 1))[..., None]
        edge = hull.wide(y) - a
        if N[0] > .4:
            C = lines(C, edge - .06, .010)
            C = lines(C, np.where((edge < .06) & (np.abs((y - 1.53) % .24 - .12) < .012), 0., 9.), .009)
            return lines(C, np.where(y < 1.56, a - .965, 9.), .010)
        if N[0] < -.5:
            C = lines(C, edge - .05, .010)
            return bolts(C, a - .55, y - 1.60, 9., .2, .013)
        return C

    def turret(C, note, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        if note == "Front of the turret":
            return lines(C, np.abs(z) - (.655 - .31 * (x - 1.5) - .59 * (y - 2.3)), .010) if abs(N[2]) < .5 else C
        if N[1] > .8:
            C = C * (1 - .25 * np.clip((.52 - np.hypot(x - CX, z - CZ)) / .06, 0, 1))[..., None]
            for v in (.62 if old else .50, -.55):
                C = lines(C, x - v, .009)
            return bolts(C, z, x - (.67 if old else .55), .21, 0, .012)
        C = C * (1 - .2 * np.clip((BASE + .09 - y) / .08, 0, 1))[..., None]
        if N[0] < -.7:  # the rear plate, toothed into the sides
            return lines(C, np.abs(z) - (p.ring[0][1] - .05 - (y - BASE) * (.497 if old else .28)), .010)
        if N[0] > .8:
            return lines(C, np.abs(z) - (.65 - (y - BASE) * .28), .010)
        s = 1 if N[2] > 0 else -1
        C = lines(C, x - (p.ring[0][0] + .09 + (y - BASE) * (.497 if old else .42)), .009)
        if old:
            C = lines(C, x - 1.36, .010)
        else:
            C = lines(C, x - (1.60 - (y - BASE) * .28), .009)
        return marks(C, p.kind, name, s, x, y)

    def own(C, part, X, V, M, N, e, r, th, flat):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note = part.mat, part.note
        if part.sec.endswith("WheelModels"):
            iron = np.ones(X.shape) * A(112, 106, 98) * (.88 + .25 * fbm(X, .7))[..., None]
            if mt in ("steelwheel", "steelwheel2"):
                C = mix(steel_wheel_face(C, r, th, V, U), iron, (r > .378) * .85) if flat else iron
                return C * (.66 if mt == "steelwheel2" else 1)
            if mt == "sprocket":
                tooth = np.abs(((th / (2 * np.pi) * teeth) % 1) - .5) >= (.36 if teeth == 9 else .25)
                if not flat:
                    return mix(C * 0 + A(66, 62, 58), (24, 22, 20), ~tooth * .9)
                C = mix(C, (24, 22, 20), ((r > .375) & ~tooth) * .9)
                C = mix(C, iron, ((r > .375) & tooth) * .5)
                C = mix(C, C * .5, (np.abs(r - .362) < .009) * .9)
                C = bolts(C, th * .335, r - .335, .335 * 2 * np.pi / 18, 0, .012)
                return mix(C, (28, 25, 22), ((r > .17) & (r < .29) & (np.abs(((th / (2 * np.pi) * 5) % 1) - .5) < .36)) * .9)
            if mt == "idler":
                if not flat:
                    return iron * .75
                C = mix(C, (30, 27, 24), ((r > .10) & (r < .255) & (np.abs(((th / (2 * np.pi) * 6) % 1) - .5) < .40)) * .92)
                C = mix(C, C * 1.2, (np.abs(r - .264) < .010) * .8)
                return mix(C, iron, (r > .29) * .5)
            return None
        if note in ("Superstructure", "Engine compartment"):
            return body(C, M, N, note[0] == "E")
        if note in ("Turret", "Front of the turret"):
            return turret(C, note, M, N)
        if note == "Nose":
            C = lines(C, np.abs(z) - .90, .010)
            return C if ny > 0 else bolts(C, z, y - .56, .28, 0, .013)
        if mt == "hatch" and ny > .5:
            if note.startswith("Hatch above"):
                return bolts(lines(C, e - .03, .008), x + 1.92, np.abs(z) - .345, .24, 0, .013)
            return lines(C, np.where(part.P[:, 2].std() > 0, np.minimum(np.abs(np.abs(z) - .30), np.abs(x - 2.22)), 9.), .007, .3)
        if mt == "rearplate" and nx < -.5:
            return bolts(C, np.abs(z) - .07, np.minimum(e - .035, .2), .165, 0, .014)
        if mt == "reardoor" and nx < -.5:
            return lines(C, e - .03, .009)
        if mt == "bulge":  # the number runs on over it
            return marks(C, p.kind, name, -1, x, y) if nz < -.3 else C
        if mt == "reardoor" and nx < -.5 and part.sec == "turretModel" and (p.kind, name) == ("h", "ambush"):
            C = number(C, digits, fill, outline, z, y - 2.52, .40)
        if mt == "lid2" and flat:
            C = lines(C, r - .215, .010)
            C = bolts(C, th * .235, r - .235, .235 * 2 * np.pi / 8, 0, .012)
            return lines(C, r - .09, .010)
        if mt == "lid" and not flat and ny > .5:
            return lines(C, e - .035, .009)
        if mt == "barrel":
            return mix(C, C * .62, (np.abs(x - 4.30) < .010) * .8) if state == EARLY else C
        if mt == "brake":
            C = mix(C, (38, 35, 33), np.clip((fbm(X + 9, .7) - .30) * 2.6, 0, 1) * (.75 if x.mean() > 6.4 else .35))
            if flat and nx > .8 and x.mean() > 6.6:
                C = mix(C, (12, 12, 12), (r < .047) * 1.)
                C = mix(C, (120, 116, 108), (np.abs(r - .057) < .010) * .8)
            return C
        if note in ("Filler caps", "Domes of the air intake", "Ventilator over the breech", "Port for empty cartridges", "Covers of the track tensioners") and flat:
            return lines(C, r - .62 * part.rad / U, .009)
        if note == "Close defence weapon" and flat:
            return mix(C, (20, 19, 18), (r < .046) * 1.)
        return None

    return own


def painter(p, name):
    """The colour function for vehicle_kit.paint. p: the model of build()."""
    return cat.painter(p, name, SCHEMES, COATED, 2.9 if p.kind == "p" else 4.3, details(p, name, SCHEMES, 9 if SCHEMES[p.kind][name][0] == LATE else 18))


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
