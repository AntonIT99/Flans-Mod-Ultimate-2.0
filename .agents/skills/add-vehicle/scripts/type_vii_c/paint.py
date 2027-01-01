"""Paint of the submarine Type VII C: light grey above, dark anti-fouling paint below the waterline, emblems drawn from simple shapes."""
import numpy as np
from PIL import Image, ImageDraw

from model import boat  # first, since it sets the texture density of ships
from camouflage import A, mix
from markings import bolts, lines
from vehicle_kit import fbm, noise, pack, paint

W = 1024
PX = 1 / 32  # a texture pixel in metres
LIGHT, MEDIUM, DARK, BOTTOM = (158, 163, 160), (112, 120, 124), (66, 76, 86), (58, 63, 68)  # Hellgrau 50, Dunkelgrau 51, blue-grey of the Mediterranean, Schiffsbodenfarbe III grau
# scheme: paint above the waterline, second colour in patches, emblem, yellow band of the training flotillas
SCHEME = {"sawfish": (LIGHT, None, "sawfish", False), "devil": (LIGHT, None, "devil", False), "grey": (MEDIUM, None, None, False),
          "mediterranean": (LIGHT, DARK, None, False), "training": (LIGHT, None, None, True)}
K = 54  # pixels of the emblems per metre


def emblem(kind):
    """Picture with transparency, its bow side to the right, four times too large and then reduced."""
    im = Image.new("RGBA", (72 * 4, 52 * 4))
    g = ImageDraw.Draw(im)
    s = lambda *q: [(x * 4, y * 4) for x, y in q]
    if kind == "sawfish":
        green, dark = (70, 124, 74, 255), (26, 34, 30, 255)
        body = s((3, 12), (11, 20), (20, 14), (34, 10), (48, 13), (55, 20), (71, 15), (70, 20), (56, 27), (50, 35), (36, 41), (22, 37), (12, 28), (3, 38), (7, 25))
        g.polygon(body, fill=green)
        g.line(body + body[:1], fill=dark, width=6)
        for i in range(4):  # teeth of the saw
            x = 57 + i * 3.6
            g.polygon(s((x, 25.5 - i * 1.5), (x + 2.6, 24.4 - i * 1.5), (x + 1.6, 29 - i * 1.5)), fill=(222, 220, 206, 255))
        g.polygon(s((26, 12), (32, 2), (38, 11)), fill=green, outline=dark)
        g.polygon(s((28, 38), (24, 49), (36, 41)), fill=green, outline=dark)
        g.polygon(s((39, 27), (54, 25), (50, 33), (43, 34)), fill=(222, 220, 206, 255), outline=dark)
        for x in (43, 47, 51):
            g.line(s((x, 27), (x, 33)), fill=dark, width=3)
        g.ellipse([42 * 4, 16 * 4, 48 * 4, 22 * 4], fill=(222, 220, 206, 255), outline=dark, width=3)
        g.ellipse([45 * 4, 18 * 4, 47 * 4, 20 * 4], fill=dark)
    else:
        red, dark = (164, 38, 32, 255), (34, 22, 22, 255)
        limb = lambda *q: g.line(s(*q), fill=red, width=18, joint="curve")
        g.polygon(s((28, 20), (42, 20), (40, 36), (30, 36)), fill=red)
        g.ellipse([27 * 4, 6 * 4, 43 * 4, 22 * 4], fill=red)
        for a in (((28, 10), (25, 1), (33, 7)), ((42, 10), (45, 1), (37, 7))):
            g.polygon(s(*a), fill=red)
        limb((31, 34), (25, 41), (29, 50))
        limb((39, 34), (48, 39), (46, 49))
        limb((29, 23), (20, 27), (14, 19))
        limb((41, 23), (50, 24), (56, 16))
        g.line(s((31, 35), (20, 38), (12, 33)), fill=red, width=8)
        g.polygon(s((9, 33), (15, 29), (14, 37)), fill=red)
        g.line(s((56, 30), (56, 8)), fill=(222, 176, 74, 255), width=8)  # torch
        g.polygon(s((52, 10), (56, 0), (60, 10)), fill=(226, 150, 52, 255))
        g.ellipse([31 * 4, 11 * 4, 34 * 4, 14 * 4], fill=(222, 214, 200, 255))
        g.ellipse([36 * 4, 11 * 4, 39 * 4, 14 * 4], fill=(222, 214, 200, 255))
        g.line(s((31, 17), (35, 19), (39, 17)), fill=dark, width=5)
    return np.asarray(im.resize((72, 52), Image.LANCZOS)).astype(float)


EMBLEMS = {k: emblem(k) for k in ("sawfish", "devil")}


def put(C, kind, u, v):
    """u forward, v up, in metres from the middle of the emblem."""
    T = EMBLEMS[kind]
    i, j = np.floor(26 - v * K).astype(int), np.floor(36 + u * K).astype(int)
    ok = (i >= 0) & (i < 52) & (j >= 0) & (j < 72)
    q = T[i.clip(0, 51), j.clip(0, 71)]
    return mix(C, q[..., :3], np.where(ok, q[..., 3] / 255, 0))


def colour(scheme):
    base, patch, sign, band = SCHEME[scheme]
    U = boat.U

    def f(p, X, N, e):
        M, mt, E = X / U, p.mat, e / U
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        o = np.ones(X.shape)
        grain = np.modf(np.abs(np.sin((np.floor(X * 2 + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        g = (1 + .07 * grain)[..., None]
        flat = hasattr(p, "axis") and abs(N @ p.axis) > .8
        if mt == "planks":  # wood under black preservative, worn where the crew walks
            C = o * A(60, 57, 54) * (.80 + .36 * noise(X * A(.10, 1, 2.2), .9))[..., None] * g
            if ny > .5:
                C = mix(C, (34, 30, 28), (np.abs((z / .125) % 1 - .5) > .36) * .75)
                C = mix(C, C * .7, ((np.abs(((x + np.floor(z / .125) * 1.3) / 4.0) % 1 - .5) < .006)) * .7)
            if band:  # across the deck behind the capstan and on the aft deck
                C = mix(C, (206, 170, 52), (np.abs(np.abs(x - 2.6) - 23.0) < .25) * .9)
            return mix(C, (104, 94, 80), np.clip(fbm(X + 5, .05) * 2 - .95, 0, 1) * .5)
        if mt == "bronze":
            return o * A(150, 116, 62) * (.84 + .3 * fbm(X, .3))[..., None] * g
        if mt == "leather":
            return o * A(66, 50, 40) * (.84 + .3 * fbm(X, .6))[..., None] * g
        if mt == "buoy":
            return o * (A(176, 52, 40) if int(abs(p.P[:, 1].mean() + p.P[:, 0].mean()) * 1.3) % 2 else A(214, 208, 194)) * g
        if mt == "lamp":
            return o * (A(44, 122, 66) if p.P[:, 2].mean() > 0 else A(160, 40, 34)) * g
        if mt == "wire":
            return o * A(58, 58, 58) * g
        if mt == "insulator":
            return o * A(176, 172, 158) * g
        if mt == "gun":
            C = o * A(*base) * .66 * (.90 + .24 * fbm(X, .5))[..., None] * g
            if getattr(p, "muzzle", 0) and flat and nx > 0:
                r = np.hypot(y - p.cen[1] / U, z)
                C = mix(C, (12, 12, 12), (r < p.rad / U * .55) * 1.)
            return mix(C, C * 1.28, (E < PX) * .45)
        C = o * A(*base)
        if patch:
            C = mix(C, patch, np.clip((fbm(X * A(.8, 1, .8) + 11, .05) - .52) * 60, 0, 1))
        C = C * (.91 + .18 * fbm(X, .12))[..., None] * g
        if mt == "rail":
            return C * .86
        side = abs(nz) > .45
        if mt in ("hull", "casing"):
            tanks = -.35 + .99 * np.sqrt(np.clip(1 - ((x + .3) / 14.6) ** 2, 0, 1))  # the saddle tanks wore the lower colour up to their top
            wet = np.clip((tanks + .04 * (fbm(X + 3, .2) - .5) - y) * 40, 0, 1)
            C = mix(C, A(*BOTTOM) * (.88 + .24 * fbm(X + 9, .15))[..., None] * g, wet)
            C = mix(C, (82, 94, 76), np.clip((fbm(X * A(1, .6, 1) + 21, .14) - .53) * 6, 0, 1) * np.clip(1 - np.abs(y + .55) / .6, 0, 1) * .6)  # weed at the waterline
            if side or ny < -.3:  # plates of the hull
                C = lines(C, (x / 2.4 % 1 - .5) * 2.4, PX * .55, .30)
                C = lines(C, np.minimum(np.abs(y + 1.5), np.abs(y + 2.9)), PX * .55, .24)
            if mt == "casing" or abs(y.mean() - .9) < .5:
                slot = (x / .42 % 1 - .5) * .42
                for a, b, h in ((-27.5, -4.5, .98), (11.5, 28.0, 1.02), (12.5, 27.0, .80), (-3.5, 9.0, .78)):  # openings through which the casing floods
                    C = mix(C, (22, 24, 26), ((x > a) & (x < b) & (np.abs(y - h) < .055) & (np.abs(slot) < .135)) * .95 * side)
                C = lines(C, y - y.max() + .05, PX * .6, .25) if side else C
            if getattr(p, "door", 0):
                C = lines(C, E - .04, PX * .6, .5)
            rust = np.clip((noise(X * A(1, .12, 1) + 17, .55) - .66) * 5, 0, 1) * np.clip((fbm(X + 31, .05) - .42) * 5, 0, 1)
            C = mix(C, (120, 78, 54), rust * .55 * side)
        if mt == "tower":
            if side or abs(nx) > .5:
                C = lines(C, np.minimum(np.abs(y - 2.42), np.abs(y - 3.42)), PX * .5, .28)
                rust = np.clip((noise(X * A(1, .15, 1) + 17, .8) - .68) * 5, 0, 1)
                C = mix(C, (124, 84, 60), rust * .40)
            C = mix(C, (44, 46, 48), (y < 1.52) * .9)  # dark strip round the base
            if band and np.ptp(y) > .3:
                C = mix(C, (206, 170, 52), ((y > 3.22) & (y < 3.72)) * .95)
            if sign and y.min() > 3.4 and abs(nz) > .5 and nz * p.P[:, 2].mean() > 0:
                C = put(C, sign, x - 2.88, y - 4.04)
        return mix(C, C * 1.14, (E < PX) * (.35 if mt == "tower" else .12))

    return f


parts = boat.parts()
H = 2 ** int(np.ceil(np.log2(pack(parts, W, 2048))))


def skin(name):
    return paint(parts, W, H, colour(name))
