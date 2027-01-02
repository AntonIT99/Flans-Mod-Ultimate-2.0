"""Paint of the Bismarck: the schemes of her nine months of service. National emblems on the decks are left out."""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from model import TURRETS, ship  # noqa: E402  first, since it sets the texture density of ships
from camouflage import A, mix  # noqa: E402
from markings import lines  # noqa: E402
from ship_kit import shelves, twins  # noqa: E402
from vehicle_kit import fbm, noise, paint  # noqa: E402

W = 4096
PX = 1 / 16  # a texture pixel of the hull in metres
BOTTOM, BOOT = (104, 50, 40), (55, 63, 67)  # Schiffsbodenfarbe III red, RAL 7016 at the waterline
STEEL_DECK, TEAK, WHITE, BLACK = (80, 86, 90), (154, 137, 112), (222, 224, 220), (44, 46, 48)
# scheme: superstructure, hull, colour of the dark ends, false waves at bow and stern, stripes, roofs of the turrets, cap of the funnel
SCHEME = {"rheinuebung": dict(upper=(143, 153, 159), hull=(124, 136, 143), ends=None, waves=(1,), stripes=False, ghosts=True, roof=(143, 153, 159), cap=(150, 153, 152)),
          "baltic": dict(upper=(174, 179, 175), hull=(145, 151, 153), ends=(92, 97, 100), waves=(1, -1), stripes=True, ghosts=False, roof=(71, 74, 80), cap=(150, 153, 152)),
          "trials": dict(upper=(172, 179, 181), hull=(152, 161, 165), ends=None, waves=(), stripes=False, ghosts=False, roof=(172, 179, 181), cap=(150, 153, 152))}
# Stripes of the Baltic scheme after the drawings of M. P. Gonzalez Lopez, starboard side, which the port side repeats: line between black and white as (height, x), width of the black
# and of the white band in metres, side of the black one (1 forward). Hull first, then superstructure.
HULL_STRIPES = ((((1.2, -30.6), (6.3, -27.7)), 4.0, 4.0, -1), (((1.2, -6.4), (3.7, -8.7), (6.3, -6.7)), 4.5, 5.9, -1), (((1.2, 41.6), (6.3, 44.7)), 5.4, 6.1, 1))
UPPER_STRIPES = ((((6.3, -27.7), (19., -31.0)), 4.0, 4.0, -1), (((6.3, -6.7), (24., 6.2)), 4.6, 5.0, -1), (((6.0, 44.7), (20.9, 27.5)), 5.0, 6.0, 1), (((21.0, 25.5), (34., 18.5)), 4.0, 5.0, 1))


def rows(x, pitch, width):
    """Distance from the nearest of evenly spaced places."""
    return np.abs((x / pitch % 1 - .5) * pitch) - width


def striped(C, x, y, stripes, strength=1.):
    for line, black, white, ahead in stripes:
        d = (x - np.interp(y, *zip(*line))) * ahead
        on = strength if len(stripes) == 3 else strength * ((y > line[0][0] - 1) & (y < line[-1][0]))
        C = mix(mix(C, BLACK, ((d >= 0) & (d < black)) * on), WHITE, ((d < 0) & (d > -white)) * on)
    return C


def colour(name):
    s = SCHEME[name]

    def f(p, X, N, e):
        M, mt, E = X / 16, p.mat, e / 16
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        nx, ny, nz = N
        px = PX / max(1, round(2 * (p.sec != "bodyModel" and "38 cm guns" not in p.note)))
        o = np.ones(X.shape)
        grain = np.modf(np.abs(np.sin((np.floor(X + .01) * A(12.9898, 78.233, 37.719)).sum(-1)) * 43758.5453))[0] - .5
        g = (1 + .05 * grain)[..., None]
        flat = hasattr(p, "axis") and abs(N @ p.axis) > .8
        side = abs(ny) < .5
        if mt == "fence":  # posts every 1.6 m, two rails and a foot, holes between
            a, b = (q / 16 for q in p.run)
            along = np.hypot(x - a[0], z - a[2])
            up = y - (a[1] + (b[1] - a[1]) * np.clip(along / max(np.hypot(b[0] - a[0], b[2] - a[2]), .1), 0, 1))
            n = max(1, round(np.hypot(b[0] - a[0], b[2] - a[2]) / 1.6))
            step = np.hypot(b[0] - a[0], b[2] - a[2]) / n
            bar = (np.abs((along / step + .5) % 1 - .5) * step < .035) | (up > 1.03) | (np.abs(up - .55) < .035)
            return np.concatenate([o * A(*s["upper"]) * .86, np.where(bar, 255., 0.)[..., None]], -1)
        if mt == "mattress":
            bar = (np.abs(z / .5 % 1 - .5) > .42) | (np.abs(y / .34 % 1 - .5) > .40)
            return np.concatenate([o * A(96, 100, 102), np.where(bar, 255., 0.)[..., None]], -1)
        if mt == "wire":
            return o * A(52, 52, 52) * g
        if mt == "bronze":
            return o * A(158, 122, 64) * (.84 + .3 * fbm(X, .1))[..., None] * g
        if mt == "planks":
            C = o * A(*(TEAK if ny > .5 else s["hull"])) * (.86 + .22 * noise(X * A(.05, 1, 1.4), .6))[..., None] * g
            if ny > .5:
                C = mix(C, (104, 88, 66), (np.floor(z * 16 + .01) % 3 < 1) * .5)  # seams, every third pixel
                C = mix(C, C * .78, (np.abs(((x + np.floor(z * 16 / 3) * 2.3) / 7.) % 1 - .5) < .006) * 1.)
                C = mix(C, (122, 112, 98), np.clip(fbm(X + 5, .02) * 2.2 - .95, 0, 1) * .6)
                C = mix(C, STEEL_DECK, ((x > 118) | (x < -112.5)) * 1.)
            return C
        if mt == "glass":
            return o * A(66, 84, 92) * g
        if mt == "light":
            C = o * A(*s["upper"]) * .9 * g
            if flat:
                r = np.linalg.norm(X - p.cen - ((X - p.cen) @ p.axis)[..., None] * p.axis, axis=-1) / p.rad
                C = mix(C, (206, 216, 220), (r < .82) * .95)
                C = lines(C, (r - .82) * .8, px, .5)
            return C
        if mt in ("dark", "reel"):
            C = o * A(70, 74, 77) * (.86 + .28 * fbm(X, .12))[..., None] * g
            return mix(C, (104, 84, 58), (np.floor(x * 16 + .01) % 2 < 1) * .7) if mt == "reel" and not flat else C
        if mt == "raft":
            C = o * A(150, 140, 116) * (.88 + .24 * fbm(X, .12))[..., None] * g
            return lines(C, rows(x, .8, 0), px * .6, .35)
        if mt == "steps":
            tread = np.linalg.norm(X - p.P[0], axis=-1) / 16
            return mix(o * A(*s["upper"]) * .62 * g, A(*s["upper"]) * 1.0, (tread / .30 % 1 < .45) * 1.)
        if mt == "boat":
            C = o * A(*(s["upper"] if ny < .6 else (150, 128, 98))) * (.95 + .1 * fbm(X, .1))[..., None] * g
            return lines(C, E - px * 1.5, px * .6, .25) if side else lines(C, rows(z, .25, 0), px * .4, .3)
        if mt == "cabin":
            C = o * A(126, 90, 58) * (.9 + .2 * fbm(X, .1))[..., None] * g
            return mix(C, (52, 66, 74), side * (rows(x, .9, .22) < 0) * (E > .28) * 1.)
        if mt == "plane":
            C = o * A(*((74, 88, 78) if ny > .2 else (132, 152, 160))) * (.92 + .16 * fbm(X, .1))[..., None] * g
            if getattr(p, "wing", 0) and ny > .2:  # Balkenkreuz on the wings
                far = np.abs(x + .7)
                u, v = far - 4.6, z - 10.1
                white = (np.abs(u) < .62) & (np.abs(v) < .25) | (np.abs(v) < .62) & (np.abs(u) < .25)
                black = (np.abs(u) < .62) & (np.abs(v) < .13) | (np.abs(v) < .62) & (np.abs(u) < .13)
                C = mix(mix(C, (216, 216, 210), white * 1.), (30, 30, 32), black * 1.)
            return C

        if mt == "roof":
            C = o * A(*(STEEL_DECK if ny > .5 else s["upper"])) * (.90 + .2 * fbm(X, .05))[..., None] * g
            return mix(C, (110, 100, 86), np.clip(fbm(X + 9, .03) * 3 - 1.7, 0, 1) * .35)
        if mt == "soot":
            return mix(o * A(*s["cap"]) * g, (62, 62, 62), np.clip(fbm(X * A(1, .4, 1), .07) * 1.9 - .55, 0, 1) * .8)
        if mt == "barrel":
            C = o * A(*s["upper"]) * (.92 + .16 * fbm(X, .1))[..., None] * g
            if getattr(p, "muzzle", 0) and flat and nx > 0:
                r = np.hypot(y - p.cen[1] / 16, z - p.cen[2] / 16)
                C = mix(C, (14, 14, 14), (r < p.rad / 16 * .62) * 1.)
            return mix(C, C * .84, ((X[..., 1] - p.cen[1]) / p.rad < -.35) * 1.) if hasattr(p, "axis") else C

        hull = mt == "hull"
        C = o * A(*s["hull" if hull else "upper"])
        if s["stripes"] and side and abs(nz) > .35 and mt != "turret" and (mt != "grey" or y.min() > 15 and np.ptp(x) < 9):
            C = striped(C, x, y, HULL_STRIPES if hull else UPPER_STRIPES)
        if hull:
            if s["ghosts"] and side and abs(nz) > .35:  # the stripes showed through the thin coat of 21 May
                C = striped(C, x, y, HULL_STRIPES, .10)
            if s["ends"]:
                C = mix(C, s["ends"], ((x > 101 + 3 * np.clip(y / 6.3, 0, 1) ** 2) | (x < -92.5)) * 1.)
            if 1 in s["waves"]:  # low hump behind the dark bow
                C = mix(C, WHITE, ((x > 90.5) & (x < 101.6) & (y < 1.1 + 3.0 * np.sin(np.pi * np.clip((x - 90.5) / 12.2, 0, 1)) ** .8)) * .96)
            if -1 in s["waves"]:  # tapers off towards the bow
                C = mix(C, WHITE, ((x > -92.5) & (x < -74) & (y < 1.1 + 3.2 * np.clip((-74 - x) / 18.5, 0, 1) ** 1.3)) * .96)
            C = C * (.94 + .12 * fbm(X, .03))[..., None] * g
            if side or ny < -.3:
                C = lines(C, rows(x, 8.0, 0), px * .5, .16)
                C = lines(C, np.minimum(np.abs(y - 1.9), np.abs(y - 3.9)), px * .5, .14)
                if side and abs(nz) > .5:
                    C = mix(C, (30, 33, 36), ((rows(x, 3.2, .17) < 0) & (np.abs(y - 5.05) < .17) & ((x < -30) | (x > 34))) * .9)  # portholes of the crew's quarters
                    C = mix(C, (30, 33, 36), ((rows(x, 3.2, .17) < 0) & (np.abs(y - 2.9) < .17) & ((x < -74) | (x > 78))) * .9)
                rust = np.clip((noise(X * A(1, .06, 1) + 17, .22) - .70) * 5, 0, 1) * np.clip((fbm(X + 31, .02) - .44) * 5, 0, 1) * (y > .5)
                C = mix(C, (118, 84, 62), rust * .45)
            C = mix(C, A(*BOOT) * g, (y < 1.15) * 1.)
            C = mix(C, A(*BOTTOM) * (.88 + .24 * fbm(X + 9, .04))[..., None] * g, (y < -.95) * 1.)
            return mix(C, (82, 96, 78), np.clip((fbm(X * A(1, .6, 1) + 21, .05) - .50) * 6, 0, 1) * np.clip(1 - np.abs(y + .1) / .7, 0, 1) * .5)

        C = C * (.93 + .14 * fbm(X, .05))[..., None] * g
        if mt == "turret":
            if ny > .45 or (getattr(p, "top", 0) and ny > .3):
                C = o * A(*s["roof"]) * (.93 + .14 * fbm(X, .05))[..., None] * g
            C = mix(C, C * 1.16, (E < px) * .6)
            return lines(C, E - px * 2.5, px * .5, .16) if E.max() > .8 else C
        if ny > .5:
            return o * A(*STEEL_DECK) * (.9 + .2 * fbm(X, .05))[..., None] * g if mt in ("wall", "armour", "tower", "bridge") and E.max() > .3 else C
        if side and mt in ("wall", "bridge", "tower", "funnel", "armour"):
            low, high = y.min(), y.max()
            C = mix(C, C * .82, np.clip(1 - (y - low) / .35, 0, 1) * .8)  # dirt at the foot, shadow below the deck above
            C = mix(C, C * .80, ((high - y) < .13) * 1.)
            if E.max() > .8 and mt == "wall" and abs(ny) < .2:
                along = x if abs(nz) > abs(nx) else z
                C = mix(C, (34, 38, 42), ((rows(along, 2.4, .16) < 0) & (np.abs(y - low - 1.55) < .16) & (E > .5)) * .92)  # portholes with their rims
                C = lines(C, np.maximum(rows(along, 2.4, .16), np.abs(y - low - 1.55) - .16), px * .6, .2)
                door = np.maximum(rows(along + 3.1, 9.6, .40), np.abs(y - low - 1.05) - .95)
                C = mix(C, C * .90, (door < 0) * (E > .05) * 1.)
                C = lines(C, door, px * .7, .45)
                louvre = (rows(along - 1.2, 14.4, .9) < 0) & (np.abs(y - low - 1.6) < .5) & (E > .2)
                C = mix(C, (58, 63, 66), (louvre & (np.floor(y * 16 + .01) % 3 < 2)) * .85)
            if mt == "bridge":
                along = x if abs(nz) > abs(nx) else z
                C = mix(C, (40, 52, 60), ((rows(along, .9, .33) < 0) & (np.abs(y - high + .85) < .30) & (E > .06)) * .95)
            if mt == "armour" and E.max() > .6 and p.note.startswith(("Forward", "Aft", "Foretop")):
                along = x if abs(nz) > abs(nx) else z
                C = mix(C, (26, 28, 30), ((rows(along, 1.3, .30) < 0) & (np.abs(y - high + .55) < .07)) * 1.)  # sight slits
            if mt == "funnel":
                C = lines(C, rows(y, 2.3, 0), px * .5, .18)
                C = mix(C, (60, 62, 62), np.clip((y - 20.5) / 4, 0, .5) * (.4 + .9 * fbm(X * A(1, .2, 1), .1)))
            if mt == "tower":
                C = lines(C, rows(y, 2.6, 0), px * .5, .18)
                C = mix(C, (34, 38, 42), ((rows(x, 2.0, .15) < 0) & (rows(y - .8, 2.6, .15) < 0)) * .9)
            rust = np.clip((noise(X * A(1, .1, 1) + 17, .35) - .74) * 5, 0, 1)
            C = mix(C, (126, 92, 70), rust * .35)
        return mix(C, C * 1.10, (E < px) * .5)

    return f


parts, copies = twins(ship.sections, {name + kind: ship.units([pivot])[0] for name, (_, pivot, _) in TURRETS.items() for kind in ("Mount", "Gun")})
USED = shelves(parts, W)
H = -(-USED // 128) * 128
for p, q in copies:
    p.uv = q.uv


def skin(name):
    T = paint(parts, W, H, colour(name))
    T[..., :3] = np.minimum(T[..., :3] // 3 * 3 + 1, 255)  # fewer shades keep the files small
    return T


if __name__ == "__main__":
    print(W, H, USED, "units of texture used,", len(copies), "boxes share a place")
