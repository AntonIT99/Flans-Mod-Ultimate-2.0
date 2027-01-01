"""Paint of the Pz.Kpfw. 38(t): the painter of the Panzer IV Ausf. H with the rivets, wheels and visors of this tank, and schemes of 1939 to 1943."""
import importlib.util
from pathlib import Path

import numpy as np

import model
from camouflage import A, mix
from markings import bolts, cross, lines, number
from model import G, U, build
from vehicle_kit import FACES, face_normal, fbm, noise, pack, paint

model.parts = []  # the painter of the H asks for the parts of its own model
spec = importlib.util.spec_from_file_location("panzer_iv_h_paint", Path(__file__).resolve().parents[1] / "panzer_iv_ausf_h/paint.py")
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)
h.RUNNING |= {"wheel38", "dish", "sprocket38", "idler38", "roller38"}
W = 512  # texture width in units
RED, WHITE, BLACK, YELLOW = h.RED, h.WHITE, h.BLACK, (196, 164, 70)
EARTH, MUD, CLAY = (112, 100, 82), (104, 94, 80), (150, 128, 94)

OUTLINE = (58, 62, 66)  # number of which only the outline was painted
CROSSES, HULL = "white crosses", "number on the hull"

# scheme: state of the tank, number, its colour, its outline, dust, how much of it, camouflage, and another place for the markings: CROSSES is Poland in
# September 1939, with solid white crosses on the turret and the number on a small plate on the hull
SCHEMES = {
    "a": {
        "brown": (None, "404", WHITE, None, EARTH, .42, "grey_brown", CROSSES),
        "grey": (None, "515", RED, WHITE, EARTH, .42, "grey"),
    },
    "b": {
        "grey": (None, "134", RED, WHITE, EARTH, .45, "grey"),
        "brown": (None, "322", WHITE, None, EARTH, .42, "grey_brown"),
        "winter": (None, "211", RED, WHITE, MUD, .40, "grey_winter"),
    },
    "c": {
        "grey": (None, "524", RED, WHITE, EARTH, .45, "grey"),
        "winter": (None, "631", RED, WHITE, MUD, .40, "grey_winter"),
    },
    "d": {
        "grey": (None, "714", WHITE, None, EARTH, .45, "grey"),
        "winter": (None, "225", RED, WHITE, MUD, .40, "grey_winter"),
    },
    "e": {
        "grey": (None, "535", WHITE, None, EARTH, .45, "grey"),
        "winter": (None, "243", OUTLINE, WHITE, MUD, .40, "grey_winter"),
    },
    "f": {
        "grey": (None, "442", OUTLINE, WHITE, EARTH, .45, "grey"),
        "winter": (None, "543", RED, WHITE, MUD, .40, "grey_winter"),
    },
    "s": {
        "grey": (None, "9", WHITE, None, EARTH, .45, "grey"),
        "winter": (None, "621", RED, WHITE, MUD, .40, "grey_winter"),
    },
    "g": {
        "grey": (None, "833", RED, WHITE, EARTH, .45, "grey"),
        "winter": (None, "522", RED, WHITE, MUD, .40, "grey_winter"),
    },
}
SHIFT = dict(zip(SCHEMES, (2.7, 9.1, 13.3, 19.9, 27.1, 33.7, 41.3, 5.9)))  # another part of the pattern for every version
RIVET, STEP = .0125, .098  # radius and spacing of the rivet heads


def edges(p, N):
    """Edges of the face with the normal N: letter, start, end. t and b run along the top and bottom of an upright face, f and k along the front and
    back of a side or a roof, s along the left and right border of a front, rear or roof."""
    idx = max((i for _, i in FACES), key=lambda i: face_normal(p, i)[0] @ N)
    q = p.P[list(idx)] / U - A(0, G / U, 0)
    c, out = q.mean(0), []
    for a, b in zip(q, np.roll(q, -1, 0)):
        d = (a + b) / 2 - c
        if abs(N[1]) > .7:
            out.append(("s" if abs(d[2]) * np.ptp(q[:, 0]) > abs(d[0]) * np.ptp(q[:, 2]) else "f" if d[0] > 0 else "k", a, b, c))
        else:
            wide, along = (2, "s") if abs(N[0]) > .7 else (0, "f" if d[0] > 0 else "k")
            level = abs(d[1]) * np.ptp(q[:, wide]) > abs(d[wide]) * np.ptp(q[:, 1])
            out.append((("t" if d[1] > 0 else "b") if level else along, a, b, c))
    return out


def rivets(C, p, M, N, letters, inset=.035, step=STEP):
    """Rows of rivets beside those edges of the face that letters name. p.rows: how many, by letter, where that is known."""
    rows = getattr(p, "rows", {})
    for letter, a, b, c in edges(p, N):
        size = np.linalg.norm(b - a)
        if letter not in letters or size < .12:
            continue
        along = (b - a) / size
        inward = np.cross(N, along)
        inward *= np.sign((c - a) @ inward)
        n = max(1, round((size - 2 * inset) / step))
        if letter in rows and abs(N[0]) > .6:
            n = max(1, rows[letter] - 1)
        gap = (size - 2 * inset) / n
        u, v = (M - a) @ along - inset, (M - a) @ inward - inset
        dot = np.hypot(np.where((u < -gap / 2) | (u > size - 2 * inset + gap / 2), 9., (u + gap / 2) % gap - gap / 2), v)
        C = mix(C, C * 1.30, (dot < RIVET) * .85)
        C = mix(C, C * .60, ((dot >= RIVET) & (dot < RIVET + .010)) * .45)
    return C


def painter(v, name, rivet=None):
    """Colour for the parts of version v: the painter of the H first, then the details of this tank."""
    kind, schemes = v.kind, SCHEMES[v.kind]
    base = h.fn(name, {name: (*schemes[name][:7], False)}, SHIFT[kind])
    return details(v, base, schemes[name])


def details(v, base, scheme):
    kind = v.kind
    _, text, fill, outline, dust, amount, paints = scheme[:7]
    place = scheme[7] if len(scheme) > 7 else None
    dust, white = A(*dust), paints.endswith("winter")
    (cx, cz), marks = v.cupola, v.marks

    def colour(p, X, N, e):
        mt, note = p.mat, p.note
        M, e = X / U - A(0, G / U, 0), e / U
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        if mt == "links38":  # a row of spare links: pins between them, two pockets in each
            n, c = p.count, p.middle
            C = np.ones(X.shape) * A(90, 78, 67) * (.84 + .3 * fbm(X + 7, .9) + .14 * grain)[..., None]
            C = mix(C, (104, 70, 50), np.clip((fbm(X + 51, .5) - .47) * 5, 0, 1) * .6)
            t, w = (M - c) @ p.row / p.step + n / 2, (M - c) @ p.across
            cell = np.abs(t % 1 - .5)
            C = mix(C, C * .40, (cell > .43) * .9)
            C = mix(C, C * .45, ((np.abs(np.abs(w) - .05) < .022) & (cell < .25)) * .85)
            return mix(C, C * 1.22, (e < .014) * .6)
        if mt in ("fins", "blued"):  # blued steel of the machine gun, as on the handheld MG 37(t), with the cooling fins as rings
            C = np.ones(X.shape) * A(58, 60, 66) * (.90 + .16 * fbm(X, .35) + .10 * grain)[..., None]
            if mt == "fins" and abs(nx) < .7:
                C = mix(C, C * .50, (np.modf(np.floor(X[..., 0] * 4 + .01) / 2)[0] % 1 > .25) * .9)
            return mix(C, C * 1.35, (e < .004) * .4) * (1 + .14 * ny)
        # joints inside the turret wall and its add-on plates are no edges
        C = base(p, X, N, e * 0 + 99 if getattr(p, "shell", None) is not None or hasattr(p, "seam") else e * U)
        if mt == "exhaust":  # darker than rust: burnt
            C = mix(C, C.mean(-1, keepdims=True) * A(1.05, .98, .92), np.full(x.shape, .45)) * .86
        if mt in ("wood", "block"):  # handled and weathered
            C = mix(C, C.mean(-1, keepdims=True) * A(1.10, .98, .80), np.full(x.shape, .5)) * .88
        if mt == "redlamp":
            return mix(np.ones(X.shape) * A(132, 30, 26), (190, 70, 60), (e > .012) * .5)
        r = th = None
        flat = False
        if hasattr(p, "cen"):
            r, th, V, flat = disc(p, X, N)
        if mt == "steel" and white and ny <= .7:
            return C
        if getattr(p, "riv", ""):
            C = rivets(C, p, M, N, p.riv)
        # ---------------- hull
        if mt == "ehatch":
            if ny > .5:
                C = lines(C, e - .012, .006, .35)
            C = bolts(C, x - .03, y - 1.19, .26, 0, .010) if abs(nz) > .7 else C
            if ny > .8 and note == "Engine hatches":  # rivets along the hinge, on the G only at its ends
                on = np.abs(np.abs(x + 1.19) - .42) < .07 if kind == "g" else np.abs(x + 1.19) < .48
                C = bolts(C, x - .03, np.where(on, np.abs(z) - .305, 9.), .14, 0, .011)
        if note in getattr(v, "plates", ("Crew compartment", "Add-on plates")) and abs(nz) > .7:
            for s, (mx, my, size) in marks:
                if nz * s > 0 and place == CROSSES:
                    C = plate(C, text, s * (x - mx), y - my)
                elif nz * s > 0:
                    C = cross(C, x - mx, y - my, size)
            for s, (mx, my, size) in getattr(v, "hull_number", ()):
                if nz * s > 0 and place == HULL:
                    C = number(C, text, fill, outline, s * (x - mx), y - my, size)
        if mt == "grille" and nx < 0:  # slats over the outlet
            C = mix(C, (26, 25, 24), ((np.abs(((z + .01) / .055) % 1 - .5) < .26) & (e > .03)) * .9)
        if mt == "cover38" and ny > .5:
            C = mix(C, C * 1.16, (e < .016) * .7)
            C = lines(C, e - .022, .006)
            if "radio" in note:  # two leaves
                C = lines(C, z - z.mean(), .009)
        if mt == "toolbox":
            C = mix(C, C * 1.15, (e < .014) * .6)
            if nz > .7:
                C = lines(C, y - 1.215, .007)
                C = mix(C, C * .55, ((np.abs(np.abs(x + .39) - .16) < .016) & (np.abs(y - 1.20) < .03)) * .8)
        if mt == "gripbox":  # perforated sheet
            u, w = (x, z) if ny > .5 else (x if abs(nz) > .5 else z, y)
            C = mix(C, C * .35, ((np.hypot(u % .05 - .025, w % .05 - .025) < .012) & (e > .012)) * .9)
        if mt == "fan38" and flat:
            C = bolts(C, th * .255, r - .255, .255 * 2 * np.pi / 16, 0, .012)
            C = lines(C, r - .10, .007)
        if mt == "spring":  # the leaves lie one on the other
            if abs(nz) > .5:
                C = lines(C, (y * 1.0 + .004) % .018 - .009, .003, .5)
            C = C * .78
        if mt == "ring" and flat:
            R0 = p.rad / U
            C = bolts(C, th * (R0 - .028), r - (R0 - .028), (R0 - .028) * 2 * np.pi / 12, 0, .010)
            C = mix(C, C * .45, ((r > .096) & (r < .112)) * .8)
        if mt == "collar" and abs(ny) < .5:
            C = C * .72
        if mt == "smoke":
            return lines(C, y - y.mean(), .008) * .78
        # ---------------- visors with their slits
        if mt == "visor":
            C = mix(C, C * 1.18, (e < .012) * .8)
            upright = max(abs(nx), abs(nz)) > .6
            if upright and np.ptp(y) > .07:
                wide = x if abs(nz) > .6 else z
                level = y.mean() + (.016 if "gunner" in note else .0)
                C = mix(C, (20, 20, 22), ((np.abs(y - level) < .010) & (np.abs(wide - wide.mean()) < .30 * np.ptp(wide))) * .95)
        if mt == "slit" and N @ p.out > .6:
            C = mix(C, C * 1.15, (e < .014) * .7)
            w = z if abs(p.out[0]) else x
            y0 = getattr(v, "slit", (2.085, 2.055))[p.out[0] <= 0]
            C = mix(C, (22, 28, 34), ((np.abs(y - y0) < .026) & (np.abs(w - w.mean()) < .30 * np.ptp(w))) * 1.)
            C = mix(C, (92, 112, 124), ((np.abs(y - y0 - .006) < .008) & (np.abs(w - w.mean()) < .28 * np.ptp(w))) * .55)
        # ---------------- turret
        if getattr(p, "shell", None) is not None:
            if ny > .8:
                C = lines(C, x - getattr(v, "crease", -.20), .007, .4)
                C = C * (1 - .25 * np.clip((.37 - np.hypot(x - cx, z - cz)) / .06, 0, 1))[..., None]
            elif nx < .7:
                C = C * (1 - .18 * np.clip((v.low + .07 - y) / .07, 0, 1))[..., None]
                s = 1 if nz > 0 else -1
                if place == CROSSES and abs(nz) > .6:
                    a, b = np.abs(x - v.number[0]), np.abs(y - v.number[1])
                    C = mix(C, WHITE, (np.minimum(a, b) < .062) & (np.maximum(a, b) < .185))
                elif text and not place and abs(nz) > .6:  # the number runs over the plates of the side, along their outline from above
                    C = number(C, text, fill, outline, s * (x - v.number[0]), y - v.number[1], v.number[2])
                elif text and not place and nx < -.9:
                    C = number(C, text, fill, outline, z, y - v.number[1], v.number[2] * .72)
        if mt == "cupola38" and abs(ny) < .7:
            C = bolts(C, th * .31, y - 2.02, .31 * 2 * np.pi / 20, 0, .010)
        if mt == "lid38" and flat:
            C = lines(C, r - .252, .010, .4)
            C = bolts(C, th * .275, r - .275, .275 * 2 * np.pi / 14, 0, .010)
        if mt == "barrel" and getattr(p, "bore", 0) and nx > .8:
            C = mix(C, (14, 14, 14), (r < .0195) * 1.)
        # ---------------- running gear
        if p.sec.endswith("WheelModels") and r is not None:
            rubber = np.ones(X.shape) * A(58, 56, 54) * (.92 + .16 * fbm(X, .7) + .12 * grain)[..., None]
            iron = np.ones(X.shape) * A(112, 106, 98) * (.88 + .25 * fbm(X, .7) + .12 * grain)[..., None]
            shade = (1 - .22 * np.clip(V[..., 1] / U / .25, -1, 1) * np.clip((r - .08) / .06, 0, 1))[..., None]
            if mt == "wheel38":
                if flat:
                    C = bolts(C, th * .332, r - .332, .332 * 2 * np.pi / 16, 0, .011)
                    C = mix(C, C * .5, (np.abs(r - .349) < .010) * .8)
                    C = mix(C, rubber, (r > .355) * 1.)
                else:
                    C = rubber
            if mt == "dish":
                C = C * shade
                C = mix(C, C * .55, (np.abs(r - .296) < .010) * .8)
                C = mix(C, C * .7, (np.abs(r - .145) < .010) * .5)
                if nx ** 2 + ny ** 2 > .002 and r.max() > .15:
                    C = bolts(C, th * .17, r - .17, .17 * 2 * np.pi / 12, 0, .009)
            if mt == "roller38":
                C = mix(C, rubber, (r > .088) * 1.) if flat else rubber
                if flat:
                    C = mix(C, C * .55, (np.abs(r - .05) < .007) * .9)
            if mt == "sprocket38":
                tooth = np.abs(((th / (2 * np.pi) * 19) % 1) - .5) >= .25
                if flat:
                    C = mix(C, (24, 22, 20), ((r > .280) & ~tooth) * .9)
                    C = mix(C, iron, ((r > .280) & tooth) * .5)
                    C = mix(C, C * .5, (np.abs(r - .268) < .008) * .9)
                    C = bolts(C, th * .245, r - .245, .245 * 2 * np.pi / 12, 0, .010)
                    C = mix(C, (28, 25, 22), (np.hypot(r - .195, (th / (2 * np.pi) * 8 % 1 - .5) * 2 * np.pi * .195 / 8) < .027) * .95)
                else:
                    C = mix(np.ones(X.shape) * A(66, 62, 58), (24, 22, 20), ~tooth * .9)
            if mt == "idler38":
                if flat:
                    C = mix(C, (30, 27, 24), (np.hypot(r - .175, (th / (2 * np.pi) * 12 % 1 - .5) * 2 * np.pi * .175 / 12) < .030) * .95)
                    C = mix(C, C * 1.2, (np.abs(r - .215) < .008) * .7)
                    C = mix(C, iron, (r > .250) * .5)
                else:
                    C = iron * .75
            C = mix(C, dust, np.clip(fbm(X + 37, .30) * 1.7 - .42, 0, 1) * amount * .5)
        return C

    return colour


def plate(C, text, u, v):
    """Small rhomboid plate with the number, as worn on the hull until 1940."""
    a, b = np.abs(u - v * .45), np.abs(v)
    C = mix(C, WHITE, (a < .175) & (b < .082))
    C = mix(C, (52, 54, 58), (a < .160) & (b < .066))
    return number(C, text, WHITE, None, u, v, .20)


def disc(p, X, N):
    """Distance from the axis of a round part, angle about it, offset, and whether the face is one of its ends."""
    D = X - p.cen
    V = D - (D @ p.axis)[..., None] * p.axis
    u0 = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1]) < .9 else (1, 0, 0.))
    u0 /= np.linalg.norm(u0)
    return np.sqrt((V ** 2).sum(-1)) / U, np.arctan2(V @ np.cross(u0, p.axis), V @ u0), V, abs(N @ p.axis) > .8


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
