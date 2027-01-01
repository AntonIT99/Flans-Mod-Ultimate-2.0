"""Paint of the Sturmtiger: the painter of the Tiger Ausf. E for hull, running gear and wear, the casemate with its bolted plates, and schemes of 1943 to 1945."""
import importlib.util
import sys
from pathlib import Path

import numpy as np

import model  # of this folder
from camouflage import A, camouflage, mix
from markings import bolts, cross, lines
from model import B0, F, GZ, MUZZLE, N as FRONT, PLAIN, PROTO, RH, RING, ROOF, RY, TY, G, U, parts, wide
from vehicle_kit import fbm, noise, pack, paint


def tank_painter():
    """The painter of the Tiger Ausf. E. It and that of the H1 below it import "model" and mean the one of their own tank."""
    own, sys.modules["model"] = sys.modules["model"], model.tiger
    try:
        spec = importlib.util.spec_from_file_location("tiger_e_paint", Path(__file__).resolve().parents[1] / "tiger_ausf_e/paint.py")
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
    finally:
        sys.modules["model"] = own
    return module


tank = tank_painter()
W = 512  # texture width in units
DUST, MUD = (150, 128, 94), (116, 100, 78)
# scheme: state of the vehicle, dust, how much of it, camouflage, Zimmerit on the hull
SCHEMES = {
    "proto_yellow": (PROTO, DUST, .36, "yellow", False),  # shown in October 1943
    "proto_dust": (PROTO, (168, 158, 140), .85, "yellow", False),  # Warsaw, August 1944, in the dust of the ruins
    "stripes": (PLAIN, DUST, .42, "stripes", True),  # from the works, August and September 1944
    "ambush": (RING, DUST, .40, "ambush", True),  # Sturmmoerserkompanie 1001 or 1002, Reichswald, early 1945
    "yellow": (PLAIN, DUST, .48, "yellow", True),
    "patches": (RING, MUD, .40, "patches", True),
    "winter": (RING, MUD, .42, "winter", True),  # Sturmmoerserkompanie 1001, winter 1944/45
}
for k, (_, dust, amount, _, _) in SCHEMES.items():
    tank.SCHEMES[k] = (tank.LATE, "", None, None, dust, amount)
    tank.h1.SCHEME[k] = ("", None, None, dust, amount)
    tank.h1.TXT[k] = (np.zeros((200, 380)),) * 2
tank.h1.cross = lambda C, *_: C  # the cross of the tank lies under the casemate
SHIFT = {"stripes": 4.4, "ambush": 2.1, "patches": 7.3}


def base(name, M):
    return camouflage(SCHEMES[name][3], M, SHIFT.get(name, 0.))


tank.h1.base = tank.base = base


def plates(C, x, y, z, n):
    """Joints and bolts of the casemate, whose 80 mm sides interlock with the front plate."""
    a, w = np.abs(z), wide(y)
    if n[1] > .8:
        C = lines(C, np.where(x < 1.1, x + .40, 9.), .009)  # the rear part comes off for the rounds and the mortar
        C = bolts(C, x - .1, a - RH + .07, .24, 0, .013)
        return bolts(C, z, np.minimum(np.abs(x + .74), np.abs(x - 1.19)), .26, 0, .013)
    if n[0] < -.5:
        C = lines(C, w - a - .08, .010)
        return bolts(C, y - 2.0, w - a - .15, .22, 0, .016)
    d = x - (F - y)  # from the front edge
    step = np.floor((y - 1.78) / .22) % 2
    C = lines(C, d + .10 + .14 * step, .010)
    C = lines(C, np.where((d > -.24) & (d < -.10), np.abs((y - 1.78) % .22 - .11) - .11, 9.), .010)
    C = bolts(C, np.minimum(np.abs(x + .41), np.minimum(np.abs(x - .44), np.abs(x - 1.45))) - .05, y - 1.95, 9., 0, .030)  # conical heads of the bolts that hold the casemate
    C = C * (1 - .22 * np.clip((1.84 - y) / .06, 0, 1))[..., None]
    return cross(C, np.sign(n[2]) * (x + .55), y - 2.13, .11)


def front_plate(C, M, e):
    y, z = M[..., 1], M[..., 2]
    up = (y - 1.43) * 1.414
    C = lines(C, e - .03, .010)
    C = bolts(C, up, np.abs(z) - wide(y) + .10, .26, 0, .018)
    for q in (.05, 1.62):
        C = bolts(C, z, up - q, .32, 0, .018)
    return C * (1 - .25 * np.clip((.74 - np.hypot(z - GZ, up - .90)) / .08, 0, 1))[..., None]


def fn(name):
    old, winter, coat = tank.fn(name), SCHEMES[name][3] == "winter", SCHEMES[name][4]
    tank.ZIMMERIT = {"Superstructure", "Nose"} if coat else set()
    coated = tank.coated
    tank.coated = lambda p, n: coat and p.note != "Casemate" and p.mat == "paint" and coated(p, n)

    def f(p, X, n, e):
        M = X / U - A(0, G / U, 0)
        x, y, z = M[..., 0], M[..., 1], M[..., 2]
        mt, note, E = p.mat, p.note, e / U
        o = np.ones(X.shape)
        if mt == "sighthole":
            return o * A(18, 18, 20)
        flat = hasattr(p, "cen") and abs(n @ p.axis) > .8
        C = old(p, X, n, e)
        if flat or hasattr(p, "cen"):
            D = X - p.cen
            V = D - (D @ p.axis)[..., None] * p.axis
            r = np.sqrt((V ** 2).sum(-1)) / U
            u0 = np.cross(p.axis, (0, 1, 0.) if abs(p.axis[1]) < .9 else (1, 0, 0.))
            u0 /= np.linalg.norm(u0)
            th = np.arctan2(V @ np.cross(u0, p.axis), V @ u0)
        if note == "Casemate":
            C = plates(C, x, y, z, n)
        if note == "Superstructure" and abs(n[2]) > .8:
            C = bolts(C, np.minimum(np.abs(x + .46), np.minimum(np.abs(x - .39), np.abs(x - 1.40))) - .05, y - 1.72, 9., 0, .030)
        if note == "Front plate" and n @ FRONT > .9:
            C = front_plate(C, M, E)
        if note == "Plate of 50 mm on the nose" and n[0] > .5:
            C = lines(C, E - .03, .010)
            for q in (.80, 1.14):
                C = bolts(C, z, y - q, .24, 0, .020)
        if mt in ("ball", "cast") and p.sec in ("turretModel", "barrelModel") or note == "Ring around the ball mantlet":
            C = C * (.92 + .16 * (fbm(X + 7, .8) - .5) * 2)[..., None]
            if mt == "ball":  # slot in which the barrel swings up
                C = mix(C, C * .45, ((np.abs(np.abs(z - GZ) - .345) < .012) & (y > TY)) * .9)
        if mt == "visor" and n @ FRONT > .8:
            C = mix(C, (20, 20, 22), ((np.abs(z - model.VZ) < .13) & (np.abs(y - model.VY + .03) < .012)) * 1.)
            C = lines(C, np.where(np.abs(y - model.VY) < .07, z - model.VZ, 9.), .008)
        if note == "Ball mount of the bow MG" and flat:
            C = bolts(C, th * .17, r - .17, .17 * 2 * np.pi / 8, 0, .012)
        if mt == "rearhatch" and flat:
            C = lines(C, r - .22, .010)
            C = bolts(C, th * .235, r - .235, .235 * 2 * np.pi / 12, 0, .012)
            C = lines(C, r - .05, .010)
        if mt == "lid2" and flat:
            C = lines(C, r - .24, .010)
        if mt == "barrel":
            if note.startswith("Counterweight"):
                C = mix(C, C * .7, (np.abs(x - MUZZLE + .05) < .008) * .6)
                if flat:
                    C = bolts(C, th * .325, r - .325, .325 * 2 * np.pi / 12, 0, .014)
            elif not flat:
                C = lines(C, x - 2.52, .010, .35)
        if mt == "muzzle":
            # steel of the tube with its rifling, the ring of vents, the bore
            C = o * A(92, 88, 82) * (.88 + .25 * fbm(X, .7))[..., None]
            C = mix(C, base(name, M) * .9, (r > .262) * 1.)
            vent = np.abs((th / (2 * np.pi) * 31) % 1 - .5) * 2 * np.pi * .232 / 31
            C = mix(C, (14, 14, 15), (np.hypot(vent, r - .232) < .0155) * 1.)
            C = mix(C, C * .55, (np.abs(r - .200) < .008) * .9)
            C = mix(C, (20, 20, 21), (r < .190) * 1.)
            C = mix(C, (44, 42, 40), ((r > .172) & (r < .190) & (np.abs((th / (2 * np.pi) * 18) % 1 - .5) < .25)) * 1.)
        if winter and mt not in ("hole", "cable", "steel", "eye", "gun", "exhaust", "grille", "muzzle", "link", "horn") and not p.sec.endswith("WheelModels"):
            wash = np.clip((fbm(X + 5, .22) - .40) * 5 + .55, 0, 1) * np.clip((y - .85) * 1.6, .1, 1)
            wash = wash * (1 - .75 * np.clip((noise(X + 41, .9) - .70) * 8, 0, 1)) * (1 - .6 * (E < .016))
            C = mix(C, (206, 208, 206), wash * .86)
        return C
    return f


HEIGHT = -(-pack(parts, W) // 16) * 16


def skin(name):
    return paint(parts, W, HEIGHT, fn(name), SCHEMES[name][0])
