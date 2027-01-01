"""Paint of the anti-tank guns of at_guns.py and the fighting compartments of open_parts.py, laid over the painter of the tank that carries them."""
from copy import copy

import numpy as np

from camouflage import A, mix
from markings import bolts, cross, lines, number, word
from vehicle_kit import fbm, noise

PX = .0156  # a texture pixel in metres
RING = (206, 200, 184)
SHELL, HIGH_EXPLOSIVE, BRASS = A(52, 54, 60), A(78, 84, 66), A(176, 142, 82)


def painter(v, base, clean, scheme):
    """Colour for the parts of v. base: the painter of the tank; clean: the same without whitewash, for what lies inside. scheme: number, its colour, its outline, and the
    number of rings painted round the barrel. A tuple instead of the number is a name, one word per line. v.crosses and v.numbers place the marks: side, x, y, size. v.face: side and height of a number on the rear."""
    U, G = v.units, v.tank.G
    text, fill, outline, rings = scheme

    def colour(p, X, N, e):
        mt, E = p.mat, e / U
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        o, s = np.ones(X.shape), 1 if nz > 0 else -1
        grain = np.modf(np.abs(np.sin((np.floor(X * 4 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        g = (1 + .10 * grain)[..., None]
        r = th = None
        flat = False
        if hasattr(p, "cen"):
            D = X - p.cen
            V = D - (D @ p.axis)[..., None] * p.axis
            u0 = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1]) < .9 else (1, 0, 0.))
            u0 /= np.linalg.norm(u0)
            r, th, flat = np.sqrt((V ** 2).sum(-1)) / U, np.arctan2(V @ np.cross(u0, p.axis), V @ u0), abs(N @ p.axis) > .8
        q = p.P / U
        wide, tall = (z, y) if abs(nx) > max(abs(nz), abs(ny)) else (x, y) if abs(nz) > abs(ny) else (x, z)
        # ---------------- without the paint of the vehicle
        if mt == "mesh":  # wire, seen through between its strands
            sheet = copy(p)
            sheet.mat = "paint"
            C = clean(sheet, X, N, e) * .80
            i, j = np.indices(x.shape)
            wire = (i % 3 == 0) | (j % 3 == 0) | (E < PX * 1.6) | (min(x.shape) < 5)
            return np.concatenate([C * np.where(E < PX * 1.6, 1.15, .95)[..., None], np.where(wire, 255., 0.)[..., None]], -1)
        if mt == "case":
            C = o * BRASS * (.86 + .22 * fbm(X, .5) + .08 * grain)[..., None]
            return mix(C, C * .62, (np.minimum(np.abs(x - x.mean()), 9) * 0 + (E < .008)) * .7)
        if mt in ("shell", "shellhe"):
            return o * (SHELL if mt == "shell" else HIGH_EXPLOSIVE) * (.9 + .2 * fbm(X, .6))[..., None] * g
        if mt == "leather":
            C = o * A(104, 72, 46) * (.78 + .36 * fbm(X, .5))[..., None] * g
            if flat:  # perforated seat
                C = mix(C, C * .45, (np.hypot((x / .05) % 1 - .5, (z / .05) % 1 - .5) < .22) * (r < .13) * .8)
            return mix(C, C * 1.2, (E < .012) * .5)
        if mt == "radio":
            C = o * A(66, 68, 70) * (.92 + .16 * fbm(X, .5))[..., None] * g
            if abs(nz) > .7 and s == p.dials:
                u, w = x - x.mean(), y - y.mean()
                a, b = np.ptp(x), np.ptp(y)
                C = mix(C, C * 1.35, (E < .014) * .7)
                for c0, d0, rr in ((-.26, .12, .045), (.05, .12, .030), (.28, .12, .030), (-.05, -.24, .022), (.14, -.24, .022), (.32, -.24, .022)):
                    d = np.hypot(u - c0 * a, w - d0 * b)
                    C = mix(C, (186, 182, 164) if rr > .04 else (30, 30, 32), (d < rr) * .95)
                    C = mix(C, (28, 28, 30), (np.abs(d - rr) < .006) * .8)
                C = mix(C, (34, 34, 36), ((np.abs(w + .24 * b) < .05 * 1) & (u < -.16 * a) & ((u / .018) % 1 < .5)) * .9)
            return C
        if mt == "gun":
            C = o * A(50, 50, 52) * (.92 + .2 * fbm(X, .5))[..., None] * g
            if getattr(p, "eye", 0) and flat:
                C = mix(C, (70, 104, 116) if nx > 0 else (22, 24, 28), (r < p.rad / U * .68) * 1.)
            return mix(C, C * 1.35, (E < .006) * .4)
        if mt in ("hider", "magazine"):
            C = o * (A(44, 44, 47) if mt == "hider" else A(66, 69, 74)) * (.92 + .2 * fbm(X, .5))[..., None] * g
            if mt == "magazine":  # pressed ribs along the curve
                C = mix(C, C * 1.30, (E < .007) * .6)
                C = mix(C, C * .66, ((np.abs(np.abs(tall - tall.mean()) - .05) < .006) & (abs(ny) > .7)) * .7)
            elif flat and nx > 0 and getattr(p, "hole", 0):
                C = mix(C, (10, 10, 11), (r < .028) * 1.)
            elif getattr(p, "pepper", 0) and not flat:  # a brake full of holes in staggered rows
                i, j = np.indices(x.shape)
                C = mix(C * 1.25, (10, 10, 11), ((i + j) % 2 == 0) * .9)
            elif getattr(p, "slots", 0) and not flat:  # slots for the gas
                C = mix(C, (14, 14, 15), ((np.abs(x - x.mean()) < .020) & (np.abs(np.sin(th * 2)) > .55)) * .9)
            return C
        if mt == "belt_drum":  # painted sheet with a lid and a hub
            sheet = copy(p)
            sheet.mat = "paint"
            C = clean(sheet, X, N, e)
            if flat:
                C = mix(C, C * .55, (np.abs(r - p.rad / U * .80) < .008) * .8)
                return mix(C, C * .45, (r < .028) * .9)
            return mix(mix(C, C * .66, (np.abs(np.abs(x - x.mean()) - .13) < .008) * .8), C * 1.2, (E < .010) * .6)
        if mt == "handwheel":
            C = o * A(56, 56, 58) * g
            if flat:  # rim, two spokes, and what is seen between them
                R = p.rad / U
                gap = (r < R - .022) & (r > .025) & (np.abs(np.sin(th * 1.5)) > .18)
                return mix(mix(C, C * 1.4, (np.abs(r - R + .010) < .006) * .6), (24, 23, 22), gap * .95)
            return C
        if mt == "canister":
            C = o * A(86, 92, 70) * (.9 + .2 * fbm(X, .5))[..., None] * g
            return lines(C, y - y.max() + .05, .008) if not flat else C
        if mt == "extinguisher":
            C = o * A(96, 42, 34) * (.9 + .2 * fbm(X, .5))[..., None] * g
            return lines(C, y - y.mean(), .010) if not flat else C
        if mt == "rodcase":  # canvas
            return o * A(128, 118, 88) * (.82 + .3 * fbm(X, .7))[..., None] * g
        if mt == "periscope":
            C = clean(p, X, N, e)
            if nx * p.front > .7:
                C = mix(C, (28, 36, 42), ((E > .020) & (y > y.max() - .09)) * 1.)
                C = mix(C, (104, 126, 138), ((E > .020) & (np.abs(y - y.max() + .045) < .010)) * .7)
            return C
        # ---------------- paint, inside without whitewash and in the shade
        inner = hasattr(p, "inward") and N @ p.inward > .7
        C = (clean if inner or mt in ("breech", "cradle", "floor", "ammobin", "ammolid", "trough") else base)(p, X, N, e)
        if inner:
            C = C * .84
        if mt in ("armour", "shield", "door"):
            if not inner and hasattr(p, "inward"):
                if mt == "armour" and abs(nz) > .7:
                    for k, a, b, size in getattr(v, "crosses", ()):
                        if k == s:
                            C = cross(C, x - a, y - b, size)
                    for k, a, b, size in getattr(v, "numbers", ()):
                        if k == s and isinstance(text, tuple):
                            for i, t in enumerate(text):
                                C = word(C, t, fill, s * (x - a), y - b - ((len(text) - 1) / 2 - i) * size * .42, size * .30)
                        elif k == s and text:
                            C = number(C, text, fill, outline, s * (x - a), y - b, size)
                if mt == "door" and text and not isinstance(text, tuple) and getattr(v, "face", None):
                    C = number(C, text, fill, outline, z - v.face[0], y - v.face[1], v.face[2])
                if getattr(p, "louvre", 0) and nz > .7:  # slots for the cooling air
                    on = (np.abs(x + 1.70) < .36) & (np.abs(y - 1.345) < .10)
                    C = mix(C, (26, 25, 24), (on & (np.abs(((y - 1.245) / .050) % 1 - .5) < .24)) * .9)
                if getattr(p, "hooks", 0):  # hooks of the canvas cover
                    C = bolts(C, x + .1, y - y.max() + .07 + (x.max() - x) * .0, .24, 0, .014)
            if getattr(p, "sight", 0) and abs(nx) > .5:  # opening for the sight, with its frame
                a, b = z - z.mean(), y - y.mean() - .06
                if mt == "shield":
                    C = mix(C, C * 1.15, ((np.abs(a) < .075) & (np.abs(b) < .065)) * .8)
                    C = mix(C, (20, 21, 23), ((np.abs(a) < .050) & (np.abs(b) < .040)) * 1.)
            if mt == "shield" and not getattr(p, "wing", 0):
                C = bolts(C, wide - wide.mean(), y - y.min() - .04, .16, 0, .011) if min(np.ptp(wide), np.ptp(y)) > .12 else C
            if getattr(p, "wing", 0) and np.ptp(y) > .3:
                C = bolts(C, x - .0, y - y.min() - .04, .14, 0, .011)
        if mt in ("deck3", "deckm") and ny > .7:
            C = lines(C, np.abs(z) - (.62 if mt == "deckm" else .50), .008)
            C = bolts(C, x, np.abs(z) - (.66 if mt == "deckm" else 1.03), .2, 0, .011)
            C = lines(C, x + (.30 if mt == "deckm" else 1.56), .008)
        if mt == "deck38" and ny > .7:
            C = lines(C, np.abs(z) - .36, .008)
            C = lines(C, np.where(np.abs(z) > .36, x + 1.18, 9.), .008)
        if mt == "deck3" and abs(nz) > .7:
            C = bolts(C, x, y - y.max() + .05, .2, 0, .011)
        if mt == "glacis" and ny > .3:
            C = lines(C, np.abs(z) - .66, .008, .4)
            C = lines(C, z + .18, .007, .3)
        if mt == "grille3" and ny > .7:
            C = mix(C, (26, 25, 24), ((np.abs(((x + 1.25) / .070) % 1 - .5) < .25) & (E > .035)) * .92)
            C = lines(C, E - .028, .007)
        if mt in ("lidm", "hatch3", "door"):
            C = mix(C, C * 1.15, (E < .014) * .7)
            C = lines(C, E - .030, .006, .4)
            C = bolts(C, wide - wide.mean(), tall - tall.mean(), .82 * np.ptp(wide), .82 * np.ptp(tall), .012)
        if mt == "floor":  # ribbed sheet, trodden and dusty
            if ny > .7:
                C = mix(C, C * .80, (np.abs(((x + z) / .07) % 1 - .5) < .14) * .7)
                C = mix(C, C * .80, (np.abs(((x - z) / .07) % 1 - .5) < .14) * .7)
                C = mix(C, (112, 100, 82), np.clip(fbm(X + 9, .3) * 1.7 - .5, 0, 1) * .5)
            C = C * .86
        if mt == "trough":
            C = mix(C, C * .78, (np.abs((x / .16) % 1 - .5) < .07) * .8) if abs(ny) > .5 else C
            C = mix(C, (120, 114, 104), np.clip((noise(X + 9, .4) - .62) * 6, 0, 1) * .5)
        if mt == "ammobin":
            C = lines(C, E - .028, .006, .35)
            if max(abs(nx), abs(nz)) > .7:
                C = mix(C, C * .55, ((np.abs(np.abs(wide - wide.mean()) - .28 * np.ptp(wide)) < .018) & (np.abs(y - y.max() + .05) < .030)) * .9)
        if mt == "ammolid" and ny > .7:
            C = mix(C, C * 1.14, (E < .014) * .7)
            C = lines(C, x - x.mean(), .008)
        if mt == "can" and abs(nz if np.ptp(q[:, 0]) > np.ptp(q[:, 2]) else nx) > .7:  # pressed cross
            a, b = (wide - wide.mean()) / np.ptp(wide), (y - y.mean()) / max(np.ptp(y), .01)
            C = mix(C, C * .66, (np.abs(np.abs(a) - np.abs(b)) < .045) * .8)
            C = mix(C, C * 1.15, (np.abs(np.abs(a) - np.abs(b) + .08) < .030) * .7)
        if mt == "notek":
            C = mix(C, (34, 34, 36), (nx > .5) * (E > .012) * .9)
        # ---------------- gun
        if mt == "breech":
            steel = o * A(112, 110, 106) * (.90 + .2 * fbm(X, .6))[..., None] * g
            C = mix(C, steel, np.full(x.shape, .25 if abs(nz) > .7 or ny > .7 else .8 if nx < -.5 else .4))
            C = mix(C, C * 1.25, (E < .010) * .6)
            if hasattr(p, "bore") and nx < -.7:  # the wedge, with the base of the chamber
                a, b = z - z.mean(), y - (p.bore * v.gunscale + v.trunnion[1])
                chamber = getattr(p, "chamber", .055)
                C = lines(C, np.abs(b) - chamber - .020, .007)
                C = mix(C, C * .55, (np.abs(np.hypot(a, b) - chamber) < .008) * .9)
                C = mix(C, (150, 128, 84), (np.hypot(a, b) < .016) * .8)
        if mt == "cradle":
            C = lines(C, (x + .1) % .52 - .26, .007, .35) if max(abs(nz), abs(ny)) > .7 and np.ptp(x) > .6 else C
        if hasattr(p, "holes") and abs(nz) > .7:
            a, b = p.holes
            X0 = v.trunnion[0] + a * v.gunscale
            for k in range(3):
                C = mix(C, (30, 29, 28), (np.hypot(x - X0 - .15 * k, y - v.trunnion[1] - b * v.gunscale) < .034) * .9)
        if mt == "barrel" and not flat:
            C = mix(C, C * .62, (np.abs(x - x.min() - .025) < .010) * .8)
            if rings and np.ptp(x) > 1.2:
                n = np.round((x - v.rings) / .062)
                C = mix(C, RING, ((n >= 0) & (n < rings) & (np.abs(x - v.rings - n * .062) < .017)) * .95)
        if mt == "barrel" and flat and nx > .7 and getattr(p, "mouth", 0):  # a gun without muzzle brake
            C = mix(C, (120, 116, 108), (np.abs(r - p.mouth * v.gunscale) < .009) * .8)
            C = mix(C, (12, 12, 12), (r < p.mouth * v.gunscale - .004) * 1.)
        if mt == "brake":
            C = mix(C, (40, 37, 35), np.clip((fbm(X + 9, .7) - .30) * 2.6, 0, 1) * .55)
            if getattr(p, "hole", 0) and nx > .7:
                d = np.hypot(z - v.trunnion[2], y - v.bore[1])
                c = getattr(p, "caliber", .040)
                C = mix(C, (12, 12, 12), (d < c) * 1.)
                C = mix(C, (120, 116, 108), (np.abs(d - c - .010) < .010) * .8)
        return C

    return colour
