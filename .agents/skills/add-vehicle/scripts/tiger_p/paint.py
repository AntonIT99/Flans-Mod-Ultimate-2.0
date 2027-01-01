"""Paint of the Porsche Tiger and its descendants: the painter of the Panther for surfaces and wear, the plates, patterns and markings of these vehicles."""
import importlib.util
from pathlib import Path

import numpy as np

from camouflage import A, BRN, GRN, YEL, camouflage, mix, ramp
from cat_parts import steel_wheel_face
from markings import bolts, cross, lines, number
from model import BACK, TURRET, build, script  # of this folder
from vehicle_kit import fbm, noise, pack, paint

W = 512  # texture width in units
WHITE, BLACK, DUST, MUD = (222, 219, 206), (34, 34, 34), (150, 128, 96), (104, 94, 80)
# scheme: state, number, its colour, its outline, height of its field, dust, how much of it, camouflage, Zimmerit
SCHEMES = {
    "vk": {
        "grey": (None, "", None, None, .6, (128, 118, 100), .40, "grey", False),  # trials in summer 1942, one even colour without markings
        "first": (None, "1", WHITE, None, .74, (128, 118, 100), .30, "grey", False),  # the first tank, shown on 20 April 1942
    },
    "command": {
        "bands": (None, "003", BLACK, WHITE, .54, DUST, .40, "bands", True),  # Hptm. Grillenberger, Galicia, summer 1944
        "blotches": (None, "", None, None, .54, DUST, .40, "blotches", True),  # on the train at Lemberg, April 1944
    },
    "ferdinand": {
        "branches": (None, "501", WHITE, None, .80, DUST, .42, "branches", False),  # 5./s.Pz.Jg.Abt. 654, Kursk, July 1943
        "net": (None, "723", WHITE, None, .80, DUST, .42, "lines", False),  # 7./654
        "mottled": (None, "II03", WHITE, None, .80, DUST, .42, "mottled", False),  # staff of 654
        "streaks": (None, "534", WHITE, None, .80, DUST, .42, "streaks", False),  # 5./654
        "clouds": (None, "112", None, (52, 50, 44), .62, DUST, .44, "clouds", False),  # 1./653, Kursk
        "flames": (None, "", None, None, .62, MUD, .38, "flames", False),  # 653, Ukraine, autumn 1943
        "winter": (None, "", None, None, .62, MUD, .42, "winter", False),  # 653, Nikopol, winter 1943/44
    },
    "elefant": {
        "italy": (None, "102", WHITE, None, .62, DUST, .42, "faint", True),  # 1./653, Cisterna, May 1944
        "yellow": (None, "124", WHITE, None, .62, DUST, .52, "dusty", True),  # 1./653, Soriano, June 1944
        "patches": (None, "301", WHITE, None, .62, DUST, .40, "patches", True),  # 3./653, Galicia, summer 1944
        "dark": (None, "", None, None, .62, DUST, .36, "dark_clouds", True),  # 653, southern Poland, summer 1944
        "squiggles": (None, "", None, None, .62, MUD, .38, "squiggles", True),  # s.H.Pz.Jg.Kp. 614, spring 1945
    },
}
COATED = {"Superstructure", "Engine compartment", "Nose", "Lower hull", "Driver's plate and cut corners", "Armour bolted on the front", "Rear plate", "Turret, one bent plate", "Casemate"}


def cells(M, size):
    """How much further the second nearest of scattered points is than the nearest, 0 on the borders between their fields."""
    q = M / size
    c, best, second = np.floor(q), np.full(M.shape[:-1], 9.), np.full(M.shape[:-1], 9.)
    for i in np.ndindex(3, 3, 3):
        k = c + np.array(i) - 1
        h = (k * A(12.9898, 78.233, 37.719)).sum(-1)
        point = k + .15 + .7 * np.stack([np.modf(np.abs(np.sin(h + j)) * 43758.5453)[0] for j in (0, 1.7, 3.1)], -1)
        d = np.sqrt(((q - point) ** 2).sum(-1))
        best, second = np.minimum(best, d), np.maximum(best, np.minimum(second, d))
    return (second - best) * size


def pattern(kind, M, shift=0.):
    """Patterns seen on photographs of these vehicles; all others are the shared ones."""
    o, y = np.ones(M.shape), M[..., 1]
    N = M + .07 * (np.stack([noise(M + 3, 3.), noise(M + 13, 3.), noise(M + 23, 3.)], -1) - .5)
    q = M + np.stack([y * .7, y * 0, y * 0], -1)
    if kind == "branches":  # thick branching bands that leave rounded islands
        return mix(o * YEL, GRN, ramp(cells(N + 2.3, .66), .175, -22))
    if kind == "lines":  # a net of lines as wide as a hand, like cracked earth
        return mix(o * YEL, GRN, ramp(cells(N + 7.1, .74), .060, -24))
    if kind == "mottled":  # small dark upright patches close to each other
        return mix(o * YEL, GRN, ramp(noise(M * A(1, .5, 1) + 5.7, 5.6) + .2 * noise(M + 9, 11.), .59, 9))
    if kind == "streaks":  # large soft clouds and slanting streaks
        a = ramp(noise(q * A(1, .8, 1) + 17.2, 1.15) + .1 * noise(M + 3, 4.), .62, 6)
        return mix(o * YEL, GRN, np.maximum(a, ramp(noise(q * A(1, .18, 1) + 31., 2.3), .70, 8)) * .9)
    if kind == "clouds":  # few large pale clouds with very soft edges
        return mix(o * YEL, GRN, ramp(noise(M + 4.4, .95), .62, 4) * .62)
    if kind == "flames":  # upright patches that run out upwards
        return mix(o * YEL, GRN, ramp(noise(M * A(1, .28, 1) + 12.8, 3.3) - .10 * (y - 1.4), .56, 8) * .9)
    if kind == "faint":
        return mix(o * YEL, GRN, ramp(noise(M + 9.6, 1.05) + .10 * np.clip(M[..., 0], -1, 1), .56, 4) * .48)
    if kind == "dusty":
        return mix(o * YEL * 1.03, GRN, ramp(noise(M + 2.2, 1.1), .68, 4) * .20)
    if kind == "dark_clouds":  # green and brown in large soft clouds, yellow in the minority
        C = mix(o * GRN, BRN, ramp(noise(M + 21.3, 1.05), .54, 7))
        return mix(C, YEL, ramp(noise(M + 47.9, 1.1), .66, 7))
    if kind == "squiggles":  # short curved strokes of green, some of them with brown along them
        v, keep = noise(N + 15.1, 3.3), ramp(noise(M + 55., 3.1), .50, 14)
        C = mix(o * YEL, GRN, ramp(np.abs(v - .50), .070, -36) * keep)
        return mix(C, BRN, ramp(np.abs(v - .63), .050, -40) * keep * ramp(noise(M + 75., 1.4), .45, 14))
    if kind == "blotches":
        C = mix(o * YEL, GRN, ramp(noise(M + 30.2, 1.35), .64, 5) * .55)
        return mix(C, BRN, ramp(noise(M + 61.7, 1.3), .69, 5) * .50)
    if kind == "bands":  # broad, almost upright dark bands
        b = M * A(1, .14, .30)
        C = mix(o * YEL, GRN, ramp(noise(b + 3.9, 1.75) + .08 * noise(M + 3, 4.), .58, 14))
        return mix(C, BRN, ramp(noise(b + 44.6, 1.7) + .08 * noise(M + 8, 4.), .64, 14))
    return camouflage(kind, M, shift)


def sign_653(C, u, v, name):
    """Sign on the rear wall. In 1943 a rectangle in the colour of the company with the square of the platoon, in the east of 1944 a sword over waves in a broken circle."""
    a, b = np.abs(u), np.abs(v)
    if name == "clouds":  # 112: 1st company white, 1st platoon
        C = mix(C, WHITE, ((a < .13) & (b < .075)) * 1.)
        return mix(C, WHITE, ((a < .035) & (np.abs(v - .125) < .035)) * 1.)
    if name == "italy":  # a gothic U for Hptm. Ulbricht
        stem = (np.abs(a - .060) < .020) & (b < .09)
        foot = (np.abs(v + .085 - .3 * (a - .03)) < .020) & (a < .08)
        return mix(C, WHITE, (stem | foot | ((np.abs(u - .085) < .022) & (np.abs(v + .09) < .016)) | ((np.abs(u + .080) < .022) & (np.abs(v - .085) < .016))) * 1.)
    r = np.hypot(u, v)
    ring = (np.abs(r - .125) < .013) & (np.abs(np.sin(2 * np.arctan2(v, u))) > .30)
    sword = ((a < .010) & (v > -.05) & (v < .11)) | ((np.abs(v - .055) < .010) & (a < .035))
    waves = np.abs((v + .065) % .042 - .021 - .009 * np.sin(u * 62)) < .009
    return mix(C, WHITE, (ring | sword | (waves & (v < -.03) & (v > -.10) & (a < .075))) * 1.)


def noak(C, u, v, t):
    """White N of s.Pz.Jg.Abt. 654 after its commander Noak, with the company."""
    n = ((np.abs(np.abs(u) - .055) < .013) & (np.abs(v) < .07)) | ((np.abs(u + v * .78) < .015) & (np.abs(v) < .07))
    return number(mix(C, WHITE, n * 1.), t, WHITE, None, u - .15, v, .17)


def fresh(name):
    """A painter of the Panther of its own, since its pattern and its Zimmerit are exchanged."""
    spec = importlib.util.spec_from_file_location("panther_paint_" + name, Path(__file__).resolve().parents[1] / "panther/paint.py")
    cat = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(cat)
    return cat


def painter(p, name):
    """The colour function for vehicle_kit.paint. p: the model of build()."""
    U, kind = p.tank.U, p.kind
    state, digits, fill, outline, size = SCHEMES[kind][name][:5]
    turreted = kind in ("vk", "command")
    h1 = script("tiger_ausf_h1")
    X0, base, roof, ring = TURRET[0], h1.B + TURRET[1], h1.R + TURRET[1], h1.rr
    CX, CZ = p.cupola[0], p.cupola[-1]
    of654 = name in ("branches", "net", "mottled", "streaks")
    cat = fresh(kind)
    cat.camouflage = pattern
    combed = cat.zimmerit

    def paste(C, M, X, N):
        """The crews of the Elefant coated the casemate only as far as they could reach from the ground."""
        if kind != "elefant":
            return combed(C, M, X, N)
        edge = 2.24 + .05 * np.sin(M[..., 0] * 3.1 + M[..., 2] * 2.3) + .05 * noise(X + 9, .5)
        D = mix(C, combed(C, M, X, N), (M[..., 1] < edge) * 1.)
        return mix(D, D * .62, (np.abs(M[..., 1] - edge) < .010) * .9)

    cat.zimmerit = paste

    def body(C, M, N):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        a = np.abs(z)
        if N[1] > .8:
            C = lines(C, a - 1.41, .008, .3)  # the sides stand beside the roof plates
            if turreted:
                C = lines(C, x + .03, .010)
                C = lines(C, np.where(x < -.03, a - .95, 9.), .009)
                C = lines(C, np.where(x < -.03, a - .26, 9.), .009)
                C = bolts(C, x, a - .90, .24, 0, .012)
                return C * (1 - .38 * np.clip((1.24 - np.hypot(x - X0, z)) / .10, 0, 1))[..., None]
            C = bolts(C, x, a - 1.36, .26, 0, .012)
            return lines(C, x - 1.72, .010)
        if abs(N[2]) > .6:
            s = 1 if N[2] > 0 else -1
            C = lines(C, x - 1.90, .010)
            C = lines(C, x - (-1.70 if turreted else -1.82), .009, .35)
            if turreted and kind == "vk":  # the escape hatch in the side, welded shut
                C = lines(C, np.hypot(x - 1.66, y - 1.49) - .19, .010, .45)
            if not turreted:
                C = C * (1 - .28 * np.clip((y - 1.70) / .07, 0, 1))[..., None]  # shadow below the casemate
                if name not in ("squiggles", "italy", "yellow"):
                    C = cross(C, x + (.42 if s > 0 else .30), y - 1.45, .125)
            return C * (1 - .2 * np.clip((1.20 - y) / .07, 0, 1))[..., None]
        if N[0] < -.5 and not turreted:
            C = lines(C, a - 1.43, .010)
            C = cross(C, z + .88, y - 1.57, .10) if name not in ("squiggles", "flames", "italy", "yellow") else C
        return C

    def turret(C, M, N):
        x, y, z = M[..., 0] - X0, M[..., 1], M[..., 2]
        if N[1] > .8:
            d = np.where(x < .325, ring - np.hypot(x, z), 9.)
            C = lines(C, d - .085, .010)
            C = bolts(C, np.where(x < .2, np.arctan2(z, -x) * 1.1, 9), d - .05, .23, 0, .012)
            C = lines(C, x - .325, .010)
            return C * (1 - .25 * np.clip((.52 - np.hypot(x + X0 - CX, z - CZ)) / .06, 0, 1))[..., None]
        if N[0] > .8:
            return C
        C = C * (1 - .2 * np.clip((base + .10 - y) / .10, 0, 1))[..., None]
        s = 1 if z.mean() > 0 else -1
        # along the bent plate: 0 at the side of the axis, negative to the rear
        u = np.where(x < 0, -np.arctan2(-x, np.abs(z)) * ring, x)
        if kind == "vk":
            return number(C, digits, fill, outline, s * (u - .05), y - 2.20, size) if digits else C
        if abs(N[2]) < .25:
            return C
        if digits:
            return cross(number(C, digits, fill, outline, s * (u + .14), y - 2.25, size), u + .58, y - 2.20, .085)
        return cross(C, u + .50, y - 2.20, .085)

    def casemate(C, M, N):
        x, y, z = M[..., 0] - BACK, M[..., 1], M[..., 2]
        if abs(N[1]) < .85:  # streaks of rain run down the leaning plates without a break, not across the noise
            along = 0 if abs(N[2]) > .6 else 2
            streak = lambda P: 1 - .13 * np.clip((noise(P + 3, 1.) - .52) * 4, 0, 1)
            X = (M + A(0, p.tank.G / U, 0)) * U * A(1.5, .10, 1.5)
            C = C * (streak(X * np.where(np.arange(3) == 2 - along, 0, 1)) / streak(X))[..., None]
        if N[1] > .8:
            C = lines(C, x + .32, .009)
            C = bolts(C, x + .05, np.abs(z) - .90, .30, 0, .012)
            d = np.hypot(x + 1.26, z - .53)
            return C * (1 - .22 * np.clip((.52 - d) / .06, 0, 1))[..., None] if kind == "elefant" else C
        if abs(N[2]) > .6:
            s = 1 if N[2] > 0 else -1
            d = x - (.28 - (y - 1.73) * .28)
            C = lines(C, d + .20, .010)  # the front plate is toothed into the sides
            C = lines(C, np.where((d > -.20) & (np.abs((y - 1.73) % .34 - .17) < .012), 0., 9.), .009)
            C = lines(C, x - (-3.43 + (y - 1.73) * .40) - .08, .009)
            if digits:
                at, high = (-1.55, 2.28) if of654 else (-2.28, 2.20) if kind == "ferdinand" else (-1.55, 2.36)
                C = number(C, digits, fill, outline, s * (x - at), y - high, size)
            return C
        edge = 1.53 - .53 * (y - 1.73) - np.abs(z)
        C = lines(C, edge - .07, .010)
        if N[0] > .5:
            C = C * (1 - .2 * np.clip((1.80 - y) / .06, 0, 1))[..., None]
            return sign_653(C, z - .78, y - 2.33, name) if name == "patches" else C
        if digits and kind == "ferdinand":  # spare links cover this place on the Elefant
            C = number(C, digits, fill, outline, z + .98, y - 1.94, .50)
        if of654:
            C = noak(C, z + .97, y - 2.25, dict(branches="1", net="3", mottled="St", streaks="1")[name])
        elif name in ("clouds", "italy", "patches"):
            C = sign_653(C, z - .66, y - 2.57, name)
        return C

    def running(C, part, V, r, th, flat, X):
        mt = part.mat
        iron = np.ones(X.shape) * A(112, 106, 98) * (.88 + .25 * fbm(X, .7))[..., None]
        if mt in ("steelwheel", "steelwheel2"):
            k = .40 / .35
            C = mix(steel_wheel_face(C, r * k, th, V * k, U), iron, (r > .328) * .85) if flat else iron
            return C * (.64 if mt == "steelwheel2" else 1)
        if mt == "sprocket":  # two rings with 19 teeth on a disc with long openings, front and rear nearly alike
            tooth = np.abs(((th / (2 * np.pi) * 19) % 1) - .5) >= .25
            if not flat:
                return mix(C * 0 + A(66, 62, 58), (24, 22, 20), ~tooth * .9)
            C = mix(C, (24, 22, 20), ((r > .372) & ~tooth) * .9)
            C = mix(C, iron, ((r > .372) & tooth) * .5)
            C = mix(C, C * .5, (np.abs(r - .360) < .009) * .9)
            C = bolts(C, th * .338, r - .338, .338 * 2 * np.pi / 19, 0, .011)
            return mix(C, (28, 25, 22), ((r > .262) & (r < .306) & (np.abs(((th / (2 * np.pi) * 5) % 1) - .5) < .38)) * .9)
        if mt == "hub2" and flat:
            n = 6 if part.cen[0] > 0 else 12
            C = bolts(C, th * .150, r - .150, .150 * 2 * np.pi / n, 0, .016)
            return lines(C, r - .088, .010)
        return None

    def own(C, part, X, V, M, N, e, r, th, flat):
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        mt, note = part.mat, part.note
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        if part.sec.endswith("WheelModels"):
            return running(C, part, V, r, th, flat, X)
        if mt == "eye":
            return np.ones(X.shape) * A(72, 70, 67) * (1 + .3 * (e < .0156) + .14 * grain)[..., None]
        if mt == "lamp2":
            return np.ones(X.shape) * (A(96, 44, 38) if nx < -.5 else A(66, 68, 66)) * (1 + .12 * grain)[..., None]
        if mt == "shield":
            if name == "branches":  # one dark tone on photographs of 501
                C = np.ones(X.shape) * GRN * (.95 + .12 * fbm(X + 13, .3))[..., None]
            return bolts(C, np.abs(z) - .30, y - 2.29, 9., .12, .012)
        if note == "Superstructure" or note == "" and part.sec == "bodyModel" and mt == "paint" and x.min() < -3.2 and not turreted:
            return body(C, M, N)
        if note == "Casemate":
            return casemate(C, M, N)
        if note == "Turret, one bent plate":
            return turret(C, M, N)
        if note == "Roof raised in the middle":
            C = lines(C, np.abs(z) - .455, .009)
            return bolts(C, x, np.abs(z) - .52, .25, 0, .012)
        if note == "Engine compartment":
            if abs(nz) > .5 or ny > .5:
                return lines(C, e - .05, .009, .35)
            return C
        if note == "Lower hull":
            return C * .55 if abs(nz) > .7 or ny < -.5 else C
        if note == "Nose":
            return lines(C, np.abs(z) - .88, .010) if ny > 0 or nx > .2 else C * .6 if abs(nz) > .7 else C
        if note == "Driver's plate and cut corners":
            if ny > .8:
                return lines(C, np.abs(z) - .93, .009, .3)
            C = C * (1 - .2 * np.clip((1.46 - y) / .07, 0, 1))[..., None]
            return lines(C, np.abs(z) - 1.02, .009) if nx > .9 else C
        if mt == "plate" and note == "Armour bolted on the front" and nx > .4:
            C = lines(C, e - .020, .008, .35)
            if kind == "ferdinand" and of654 and y.min() < 1.0:
                return C
            return C
        if note == "Rear plate" and nx < -.5:
            C = bolts(C, np.abs(z) - .12, y - .62, .24, 0, .014)
            if kind == "command" and digits:  # on the right of the plate after a photograph
                return number(C, digits, fill, outline, z - .62, y - 1.02, .36)
            return C
        if mt == "guard":
            return lines(C, x % 1.2 - .6, .009, .35) if ny > .7 else C
        if mt == "grille" and ny > .6:
            fine = not turreted and np.abs(z).max() > .5
            a = z / .055 if fine else x / (.055 if turreted else .068)
            C = mix(C, (26, 25, 24), ((np.abs(a % 1 - .5) < .27) & (e > .035)) * .92)
            if turreted:
                C = mix(C, C * 1.35 + 10, ((np.abs((z / .30) % 1 - .5) < .05) & (e > .035)) * .7)
            return lines(C, e - .025, .007)
        if note == "Armoured air intakes":
            if ny > .8:
                return C
            return bolts(lines(C, y - 1.795, .007), x, y - 1.83, .17, 0, .014)
        if note == "Hatch of the loaders" and ny > .8:
            return lines(C, e - .03, .008)
        if getattr(part, "door", 0) and flat:
            C = lines(C, r - .415, .010)
            C = lines(C, np.where(r < .42, np.abs(z), 9.), .009, .35)
            return bolts(C, th * .34, r - .34, .34 * 2 * np.pi / 4, 0, .024)
        if note.startswith("Hatches of driver and radio operator") and ny > .5:
            return lines(C, e - .035, .009)
        if note.startswith("Commander's hatch") and ny > .5:
            return lines(C, e - .025, .008)
        if mt == "hatch" and ny > .8 and not flat and not note.startswith("Hatch above"):
            return lines(C, e - .03, .008)
        if mt == "cupola" and th is not None:
            if flat:
                return bolts(lines(C, r - .335, .012), th * .37, r - .37, .29, 0, .014)
            t, v = np.degrees(th) % 72, y - 2.795 - TURRET[1]
            slit = (np.abs(t - 36) < 9.5) & (np.abs(v) < .022)
            C = mix(C, (18, 18, 20), slit * 1.)
            C = mix(C, C * 1.25, ((np.abs(t - 36) < 11.5) & (np.abs(v) < .040) & ~slit) * .9)
            return lines(C, v + .13, .012)
        if mt == "sight" and nx > .5:
            for q in (-.42, -.54):
                C = mix(C, (16, 18, 22), (np.hypot(z - q, y - 2.23) < .028) * 1.)
                C = mix(C, C * 1.25, (np.abs(np.hypot(z - q, y - 2.23) - .040) < .010) * .9)
            return C
        if note == "Round ports" and flat:
            C = lines(C, r - .115, .009)
            return bolts(C, th * .145, r - .145, .145 * 2 * np.pi / 6, 0, .013)
        if note == "Side ports with slits" and flat:
            return mix(C, (16, 16, 18), ((np.abs(y - 2.23) < .014) & (np.abs(x - .53 - X0) < .05)) * 1.)
        if note in ("Round ports in the cut corners", "Pistol plugs") and flat:
            return lines(C, r - .045, .009)
        if mt == "bin":
            if note == "Baggage bin" or part.sec == "turretModel":
                C = lines(C, y - 2.03, .006, .35)
                return cross(C, z, y - 2.20, .10) if nx < -.8 and kind == "command" and digits else C
            return lines(C, x - x.mean(), .010) if abs(nz) > .5 else C
        if mt == "barrel":
            at = 3.62 + X0 if turreted else 2.16 + BACK
            return mix(C, C * .62, (np.abs(x - at) < .012) * .9)
        if mt == "brake":
            tip = p.muzzle - .30
            C = mix(C, (38, 35, 33), np.clip((fbm(X + 9, .7) - .30) * 2.6, 0, 1) * (.75 if x.mean() > tip else .35))
            if flat and nx > .8 and x.mean() > p.muzzle - .05:
                C = mix(C, (12, 12, 12), (r < .047) * 1.)
                C = mix(C, (120, 116, 108), (np.abs(r - .057) < .010) * .8)
            return C
        return None

    return cat.painter(p, name, SCHEMES, COATED, dict(vk=0., command=1.3, ferdinand=2.6, elefant=5.2)[kind], own)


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
