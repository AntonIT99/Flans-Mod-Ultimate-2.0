"""Paint of the Sd.Kfz. 251 Ausf. D with heavy weapons: the painter of the 251/1 for the vehicle and the shared one of the guns for what it carries.

The Ausf. D was built from September 1943 on, so all schemes start from dark yellow. Whitewash lies over dark yellow here, not over grey as on the 251/1.
"""
import sys
from functools import lru_cache
from types import SimpleNamespace

import numpy as np

import model
from model import base, load

own = sys.modules.get("model")
sys.modules["model"] = base  # the painter of the 251/1 imports the model that it belongs to
hull = load("half_track_251_paint", "sdkfz_251_ausf_d", "paint.py")
sys.modules["model"] = own

from camouflage import A, camouflage, mix
from gun_paint import painter
from vehicle_kit import fbm, pack, paint

G, U, W = base.G, base.U, 512
WHITE, BLACK, RED = hull.WHITE, hull.BLACK, hull.RED
DIRT, SAND, MUD = (146, 126, 96), (176, 152, 110), (118, 104, 84)
LOOKS = {  # camouflage, number, outline, inside, dust, how much of it
    "yellow": ("yellow", BLACK, WHITE, hull.YEL, SAND, .50),
    "stripes": ("stripes", WHITE, BLACK, hull.YEL, DIRT, .45),
    "net": ("net", WHITE, BLACK, hull.YEL, DIRT, .45),
    "patches": ("patches", WHITE, BLACK, hull.YEL, DIRT, .45),
    "green": ("green_stripes", WHITE, BLACK, hull.YEL, DIRT, .45),
    "ambush": ("ambush", WHITE, BLACK, hull.YEL, DIRT, .42),
    "winter": ("grey_winter", RED, None, hull.YEL, MUD, .40),  # the painter of the hull knows whitewash by this name
}
# the first scheme of a kind is its default skin; the state is the name of the variant for parts that not all have
SCHEMES = {kind: {k: (None, k) for k in names.split()} for kind, names in {
    "2": "yellow stripes ambush winter", "9": "stripes yellow net winter", "10": "yellow green patches winter", "16": "patches yellow ambush winter",
    "17": "ambush yellow stripes winter", "21": "ambush stripes net winter", "22": "green yellow ambush winter"}.items()}
NUMBERS = {"2": "341", "9": "821", "10": "211", "16": "912", "17": "014", "21": "653", "22": "425"}
SHIFTS = {"2": 24.5, "9": 31.2, "10": 47.9, "16": 12.6, "17": 24.5, "21": 63.4, "22": 39.1}
hull.STENCIL.update({
    "0": ("11111", "10001", "10001", "10001", "10001", "10001", "10001", "10001", "11111"), "1": ("00100", "01100", "00100", "00100", "00100", "00100", "00100", "00100", "01110"),
    "3": ("11111", "00001", "00001", "00001", "01111", "00001", "00001", "00001", "11111"), "4": ("10001", "10001", "10001", "10001", "11111", "00001", "00001", "00001", "00001"),
    "8": ("11111", "10001", "10001", "10001", "11111", "10001", "10001", "10001", "11111"), "9": ("11111", "10001", "10001", "10001", "11111", "00001", "00001", "00001", "11111")})
hull.FONT.update({"0": ("111", "101", "101", "101", "111"), "3": ("111", "001", "011", "001", "111"), "4": ("101", "101", "111", "001", "001"), "9": ("111", "101", "111", "001", "111")})
glyphs = hull.glyphs
hull.glyphs = lambda word, font, gap=1: glyphs(word.replace("265", hull.NUMBER), font, gap)  # the number plates
hull.camouflage = lambda kind, M, shift=0.: camouflage("yellow" if kind == "grey_winter" else kind, M, shift)


@lru_cache(None)
def vehicle(kind):
    v = model.build(kind)
    v.height = -(-pack(v.parts, W) // 16) * 16
    v.rings, v.crosses, v.numbers = 0., (), ()
    return v


def weapon(v, name):
    """Colour of the parts that carry the mark weapon."""
    hull.SCHEMES.update(LOOKS)
    body, clean = hull.fn(name), hull.fn("yellow" if name == "winter" else name)
    gun = painter(SimpleNamespace(**{**vars(v), "trunnion": v.trunnion or (0, 0, 0)}), body, clean, ("", None, None, 0))

    def colour(p, X, N, e):
        o, E, mt = np.ones(X.shape), e / U, p.mat
        g = (.90 + .2 * fbm(X, .5))[..., None]
        if mt == "canvasbag":
            C = o * A(118, 110, 82) * (.82 + .32 * fbm(X * A(1, .4, 1) + 7, .7))[..., None]
            return mix(C, C * .7, (E < .012) * .6)
        if mt == "mortar":  # the rounds were painted red brown
            return o * A(122, 62, 46) * g
        if mt == "gripwood":
            return o * A(106, 72, 46) * g
        if mt == "ring":  # seen through between its two circles and the cross
            D = X - p.cen
            r = np.sqrt((D ** 2).sum(-1) - (D @ p.axis) ** 2) / U
            on = (np.abs(r - p.rad / U + .010) < .012) | (np.abs(r - .030) < .007) | (np.minimum(np.abs(D[..., 1]), np.abs(D[..., 2])) < .28)
            C = o * A(46, 46, 48) * g
            return np.concatenate([C, np.where(on | (abs(N @ p.axis) < .8), 255., 0.)[..., None]], -1)
        if mt == "tank":
            C = o * hull.YEL * (.86 + .2 * fbm(X + 5, .4))[..., None]
            if hasattr(p, "cen") and abs(N @ p.axis) < .8:
                along = (X - p.cen) @ p.axis / U
                C = mix(C, C * .58, (np.abs((along + .2) % .40 - .2) < .008) * .9)
                return mix(C, A(150, 40, 34), (np.abs(along) < .030) * .85)
            return C
        if mt == "ammobin":
            C = o * A(104, 104, 78) * (.90 + .2 * fbm(X + 9, .5))[..., None]
            C = mix(C, C * 1.25, (E < .016) * .8)
            return mix(C, C * .6, ((np.abs(E - .035) < .008) & (min(np.ptp(p.P, axis=0)) > 2)) * .6)
        if mt in ("steel", "inside", "rubber", "box"):
            return clean(p, X, N, e)
        C = gun(p, X, N, e)
        if v.kind == "16" and getattr(p, "mouth", 0) and N[0] > .8:
            C = mix(C, (14, 14, 15), (np.hypot(*(X - p.cen)[..., 1:].T).T / U < p.mouth) * 1.)
        if getattr(p, "slit", 0) and abs(N[0]) > .5:
            z = X[..., 2] / U
            C = mix(C[..., :3], (44, 60, 66), ((np.abs(X[..., 1] - X[..., 1].mean()) < .55) & (np.abs(z) < .12)) * 1.)
        return C
    return body, colour


def skin(kind, name):
    v = vehicle(kind)
    hull.SCHEMES.update(LOOKS)
    hull.SHIFT = SHIFTS[kind]
    hull.DIGITS = np.kron(glyphs(NUMBERS[kind], hull.STENCIL, 2), np.ones((2, 2), int))
    hull.NUMBER = NUMBERS[kind]
    body, gun = weapon(v, name)
    return paint(v.parts, W, v.height, lambda p, X, N, e: (gun if getattr(p, "weapon", 0) else body)(p, X, N, e))


def swing(parts, yaw=72, pitch=4):
    """The flame guns rest pointing forward in the model, but the game turns them outwards. Call it with copies of the parts."""
    for name, (x, y, z, _) in model.FLAMES.items():
        c, a, b = np.array((x * U, y * U + G, z * U)), np.radians(yaw * np.sign(z)), np.radians(pitch)
        R = np.array([[np.cos(a), 0, -np.sin(a)], [0, 1, 0], [np.sin(a), 0, np.cos(a)]])
        up = R @ np.array([[np.cos(b), -np.sin(b), 0], [np.sin(b), np.cos(b), 0], [0, 0, 1]])
        for p in parts:
            if p.sec in (name, name[:-5] + "GunModel"):
                turn = R if p.sec == name else up
                p.P = (p.P - c) @ turn.T + c
                for k in ("cen", "axis"):
                    if hasattr(p, k):
                        setattr(p, k, (getattr(p, k) - c) @ turn.T + c if k == "cen" else getattr(p, k) @ turn.T)
    return parts


def icon_parts(v, parts):
    """For the icon the guns are raised a little and drawn thicker, so that the version can be told."""
    lift = {"2": 62, "9": 6, "10": 8, "17": 25, "21": 25, "22": 5}.get(v.kind, 0)
    parts = [p for p in parts if p.mat not in ("rod", "rubber")]
    if not lift:
        return swing(parts, 10, 14)
    a = np.radians(lift)
    pivot = np.array((v.trunnion[0] * U, v.trunnion[1] * U + G, 0.))
    R = np.array([[np.cos(a), -np.sin(a), 0], [np.sin(a), np.cos(a), 0], [0, 0, 1.]])
    for p in parts:
        if p.sec in ("barrelModel", "animBarrelModel"):
            if hasattr(p, "cen") and p.rad < 1.2:
                along = (p.P - p.cen) @ p.axis
                p.P = p.cen + along[:, None] * p.axis + (p.P - p.cen - along[:, None] * p.axis) * (1.25 / p.rad)
            p.P = (p.P - pivot) @ R.T + pivot
    return parts
