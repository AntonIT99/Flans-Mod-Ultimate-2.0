"""Pz.Kpfw. III in metres: x forward from the turret axis, y above the ground, z to the right.

One hull and one turret for the whole series. build(kind) makes the version out of them: each block names the production changes it stands for.
Shapes were measured on reference meshes and checked against published dimensions. The Ausf. A to D have the same turret on a hull and running gear of their own. The Ausf. K has the hull of the M and a turret like that of the Panzer IV.
Run this file to print the box count and size of every version.
"""
import copy
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, Part

KINDS = ("a", "b", "c", "d", "e", "f", "g", "h", "j", "j1", "k", "l", "m", "n")  # j1: the Ausf. J with the long gun, also called J1 today
LR = (-1, 1)
PITCH = 1.92  # length of a track link in units, 120 mm
PLATES = "plates"
HW, SW = .93, .95  # half width of the lower hull and of the superstructure
RY = 1.58  # roof of the crew compartment, the turret stands on it
TX, TY = 1.18, 1.85  # trunnions
CX = -.14  # cupola
TZ, TH = 1.215, .031  # middle of the track, half its thickness
GUNS = {"37": "3.7 cm KwK 36 L/46.5", "50": "5 cm KwK 38 L/42", "50l": "5 cm KwK 39 L/60", "75": "7.5 cm KwK 37 L/24"}
SKIRTED = ("j", "j1", "l", "m", "n")
EARLY, LATE = "early", "late"  # states of the Ausf. N: on the hull of the L, and on that of the M with its muffler for deep water
U, G, CZ, TZ0, parts = 16., -10., 0., 0., []  # the painters of the older tanks expect these; the parts of each version come from build


def gun_of(kind):
    return "37" if kind in "abcdef" else "50" if kind in "ghj" else "75" if kind == "n" else "50l"


def build(kind):
    t = Model(units=16., ground=-10.)
    U = t.U
    add, P8, box, side, rod, cyl = t.add, t.corners, t.box, t.side, t.rod, t.cyl
    gun, version = gun_of(kind), kind
    kind = kind[0]  # only the gun of the j1 differs from the j
    first, bolted, thick = kind in "ef", kind == "h", kind in "jklmn"  # 30 mm plates, 30 + 30 mm, 50 mm
    wide = kind not in "abcdefg"  # 400 mm track with its sprocket and idler
    spaced = kind in "klmn"  # 20 mm plate in front of the superstructure, on the L and M also in front of the mantlet
    dry, wading = {"k": ((), (None,)), "m": ((), (None,)), "n": ((EARLY,), (LATE,))}.get(kind, ((None,), ()))  # states with the muffler of the M, and without
    oldest = kind in "abcd"
    hot = kind not in "ef"  # cowls over the hatches of the engine deck

    def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def sside(s, outline, z0, z1, material="paint", note=None, **extra):
        return side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def spare(c, along, out, n, width=.40, step=.12):
        """A row of n spare links with the middle c: along is the direction of the row, out points away from the armour."""
        c, along, out = (np.array(v, float) / (1 if k == 0 else np.linalg.norm(v)) for k, v in enumerate((c, along, out)))
        rod(c - along * n * step / 2 + out * .03, c + along * n * step / 2 + out * .03, width, "spare", "Spare links", up=out, h=.045)
        for i in range(n):
            q = c + along * step * (i - (n - 1) / 2)
            rod(q + out * .04, q + out * .11, .06, "sparehorn", up=along, h=.045)

    # ------------------------------------------------------------------ measures of the running gear
    if kind == "a":
        AX, WY, WHEEL = np.array((1.80, 1.03, .26, -.51, -1.28)), .395, .335
    elif oldest:
        AX, WY, WHEEL = np.array((1.89, 1.455, .95, .50, .06, -.39, -.90, -1.33)), .262, .20
    else:
        AX, WY, WHEEL = np.array((1.67, 1.105, .55, -.02, -.585, -1.15)), .322, .26
    if oldest:
        ROLLERS = [(1.72, .95), (.28, .95), (-1.17, .95)] if kind != "a" else [(1.10, .95), (-.62, .95)]
        SP, ID, RS, RI = (2.59, .70), (-1.98, .68), .36, .385
    else:
        ROLLERS = [(1.43 if kind != "e" and kind != "f" else 1.265, .965), (.22, 1.0), (-.785, 1.0)]
        SP, ID, RS, RI = (2.36, .68), (-1.87, .75), .36, .375

    PG = ((-2.25, 1.262), (-1.55, 1.305), (.95, 1.318), (1.80, 1.285), (2.62, 1.21))  # top of the track guards
    gy = lambda x: np.interp(x, *zip(*PG))

    def hull():
        # ------------------------------------------------------------------ lower hull
        side([(-2.05, .73), (-1.53, .39), (-1.53, 1.25), (-2.16, 1.25)], -HW, HW, note="Lower hull")
        box(-1.53, 1.80, .385, 1.25, -HW, HW, note="Lower hull")
        side([(1.80, .385), (2.17, .385), (2.17, 1.15), (1.80, 1.19)], -HW, HW, note="Nose")
        side([(2.17, .385), (2.56, .46), (2.75, .95), (2.17, 1.0)], -HW, HW, note="Nose")
        side([(2.17, 1.0), (2.75, .95), (2.42, 1.125), (2.17, 1.15)], -HW, HW, note="Nose")
        glacis = lambda x: 1.19 - (x - 1.80) * .105 if x < 2.42 else 1.125 - (x - 2.42) * .53
        if bolted:  # 30 mm plates on the nose
            side([(2.585, .50), (2.615, .50), (2.79, .935), (2.755, .95)], -.90, .90, "plate", "Armour bolted on the nose")
            side([(2.44, 1.115), (2.765, .945), (2.78, .97), (2.45, 1.145)], -.90, .90, "plate")
        # ------------------------------------------------------------------ superstructure
        box(-.43, 1.72, 1.25, RY, -SW, SW, note="Superstructure")
        side([(1.72, 1.17), (1.85, 1.17), (1.77, RY), (1.72, RY)], -SW, SW, note="Superstructure")
        for s in LR:
            sbox(s, -.43, 1.72, 1.25, 1.34, SW, 1.015, note="Flange of the superstructure")
        front = lambda y: 1.85 - (y - 1.17) * .195  # x of the driver's plate
        if bolted:
            side([(front(1.2), 1.20), (front(1.2) + .03, 1.20), (front(1.56) + .03, 1.56), (front(1.56), 1.56)], -.14, .46, "plate", "Armour bolted on the front")
            side([(front(1.2), 1.20), (front(1.2) + .03, 1.20), (front(1.27) + .03, 1.27), (front(1.27), 1.27)], -.90, -.14, "plate")
            side([(front(1.5), 1.50), (front(1.5) + .03, 1.50), (front(1.56) + .03, 1.56), (front(1.56), 1.56)], -.90, -.14, "plate")
        # engine compartment: deck, sloping hatches at the back, air intakes on both sides
        side([(-1.50, 1.25), (-.43, 1.25), (-.43, 1.575), (-1.50, 1.55)], -SW, SW, note="Engine compartment")
        xr, yr = (-2.35, 1.365) if wide else (-2.24, 1.325)
        deck = lambda x: 1.55 - (-1.50 - x) * (1.55 - yr) / (-1.50 - xr) if x < -1.50 else 1.575 - (-.43 - x) * .0234
        side([(-2.16, 1.25), (-1.50, 1.25), (-1.50, 1.55), (xr, yr)], -SW, SW, note="Engine compartment")
        for s in LR:
            sbox(s, -1.50, -.43, 1.375, 1.555, SW, 1.16, note="Air intakes")
            sbox(s, -1.47, -.46, 1.30, 1.375, SW, 1.06, "grille")
            for x in (-1.49, -.97, -.45):
                sbox(s, x - .012, x + .012, 1.29, 1.375, SW, 1.15)
        # overhang of the rear plate with the outlet of the cooling air
        if wide:
            side([(-2.55, .93), (-2.10, .93), (-2.10, 1.25), (-2.52, 1.25)], -SW, SW, note="Rear plate")
            side([(-2.52, 1.25), (-2.10, 1.25), (-2.10, 1.43), (xr, yr)], -SW, SW, note="Rear plate")
            cyl((-2.53, 1.13, -.23), (-2.575, 1.13, -.23), .085, .07, 8, "cast", "Cover of the starter crank")
            if bolted or kind == "j":
                side([(-2.575, .95), (-2.545, .95), (-2.52, 1.23), (-2.55, 1.23)], -.90, -.33, "plate", "Bolted rear plate")
                side([(-2.575, .95), (-2.545, .95), (-2.52, 1.23), (-2.55, 1.23)], -.13, .90, "plate")
        else:
            side([(-2.41, 1.03), (-2.10, 1.0), (-2.10, 1.35), (-2.26, 1.31)], -SW, SW, note="Rear plate")
            box(-2.47, -2.36, 1.05, 1.22, -.24, -.08, "cast", "Cover of the starter crank")
        # ------------------------------------------------------------------ track guards
        for s in LR:
            for (xa, ya), (xb, yb) in zip(PG, PG[1:]):
                sside(s, [(xa, ya - .02), (xb, yb - .02), (xb, yb), (xa, ya)], HW, 1.48, "guard", "Track guards")
                sside(s, [(xa, ya - .075), (xb, yb - .06), (xb, yb - .02), (xa, ya - .02)], 1.47, 1.48, "guard")
            sside(s, [(2.62, 1.19), (2.865, 1.0), (2.875, 1.015), (2.62, 1.21)], HW, 1.48, "guard", "Front flaps")
            sside(s, [(-2.50, 1.035), (-2.25, 1.24), (-2.25, 1.262), (-2.515, 1.045)], 1.0, 1.48, "guard", "Rear flaps")
            sside(s, [(-2.42, 1.06), (-2.12, 1.10), (-2.12, 1.25), (-2.25, 1.25)], 1.465, 1.478, "guard")
            for x in (-1.58, -.38, .86, 1.70):
                sbox(s, x - .018, x + .018, gy(x), gy(x) + .028, 1.0, 1.45, "steel", "Braces of the track guards")
        # ------------------------------------------------------------------ driver's plate: visor and bow machine gun
        if first:  # two flaps that close on each other
            side([(1.79, 1.28), (1.90, 1.305), (1.885, 1.37), (1.78, 1.37)], -.75, -.18, "visor", "Driver's visor")
            side([(1.78, 1.372), (1.885, 1.372), (1.86, 1.455), (1.76, 1.47)], -.75, -.18, "visor")
        elif spaced:
            side([(1.79, 1.27), (1.90, 1.27), (1.885, 1.355), (1.78, 1.355)], -.72, -.20, "visor", "Driver's visor")
            side([(1.78, 1.355), (1.96, 1.355), (1.90, 1.47), (1.76, 1.47)], -.70, -.22, "visor")
        else:
            side([(1.79, 1.27), (1.90, 1.27), (1.885, 1.355), (1.78, 1.355)], -.66, -.26, "visor", "Driver's visor")
            side([(1.78, 1.355), (1.955, 1.355), (1.89, 1.465), (1.76, 1.465)], -.72, -.20, "visor")
        rod((front(1.53) + .02, 1.53, -.80), (front(1.53) + .02, 1.53, -.13), .025, "steel", "Drip rail")
        if thick:
            cyl((1.76, 1.415, .635), (1.865, 1.415, .635), .165, .135, 10, "cast", "Ball mount of the bow MG")
        else:
            side([(1.76, 1.275), (1.865, 1.275), (1.835, 1.535), (1.74, 1.535)], .52, .81, "cast", "Ball mount of the bow MG")
        mg = np.array((1.97 if spaced else 1.88, 1.415, .635 if thick else .68))
        if spaced:  # 20 mm plate with openings for visor and machine gun
            x = lambda y: 1.955 - (y - 1.24) * .09
            for y0, y1, z0, z1 in ((1.24, 1.62, -.95, -.74), (1.48, 1.62, -.74, -.18), (1.24, 1.62, -.18, .50), (1.53, 1.62, .50, .77), (1.24, 1.30, .50, .77), (1.24, 1.62, .77, .95)):
                side([(x(y0), y0), (x(y0) + .02, y0), (x(y1) + .02, y1), (x(y1), y1)], z0, z1, "plate", "Spaced armour of the front")
            cyl((1.86, 1.415, .635), (1.975, 1.415, .635), .125, .115, 8, "cast", "Ball mount of the bow MG")
            for z in (-.93, -.46, 0, .46, .93):
                side([(1.74, 1.575), (1.925, 1.60), (1.925, 1.618), (1.74, 1.60)], z - .03, z + .03, "steel", "Braces of the spaced armour")
        # side visors of driver and radio operator
        if kind not in "kmn":
            for s in LR:
                if kind in "hj":
                    add(P8([(x, y, s * z) for z, q in ((.94, ((1.25, 1.36), (1.56, 1.36), (1.56, 1.52), (1.25, 1.52))), (1.0, ((1.30, 1.39), (1.51, 1.39), (1.51, 1.47), (1.30, 1.47)))) for x, y in q], "visor"), "Visors in the sides")
                else:
                    sbox(s, 1.25, 1.55, 1.35, 1.505, SW - .01, SW + .022, "visor", "Visors in the sides")
        # ------------------------------------------------------------------ glacis: hatches over the brakes, cowls, headlights
        for s in LR:
            sside(s, [(1.93, glacis(1.93) - .02), (2.37, glacis(2.37) - .02), (2.37, glacis(2.37) + .018), (1.93, glacis(1.93) + .018)], .25, .78, "hatch", "Hatches over the brakes")
            for x in (1.97, 2.33) if not thick else (2.33,):
                sbox(s, x - .05, x + .05, glacis(x), glacis(x) + .04, .33, .70, "steel", "Hinges")
            if kind != "e":  # the brakes get cooling air
                sside(s, [(2.49, glacis(2.49) - .02), (2.67, glacis(2.67) - .02), (2.66, glacis(2.66) + .09), (2.50, glacis(2.50) + .09)], .54, .71, "cast", "Brake cowls")
                sside(s, [(2.46, glacis(2.46) - .02), (2.71, glacis(2.71) - .02), (2.71, glacis(2.71) + .012), (2.46, glacis(2.46) + .012)], .50, .75, "paint")
            side([(2.70, .76), (2.86, .87), (2.90, .93), (2.72, .97)], min(s * .745, s * .815), max(s * .745, s * .815), "cast", "Towing eyes")
            rod((2.86, .905, s * .70), (2.86, .905, s * .86), .045, "steel")
            z = s * (.80 if kind != "e" else .78)
            for state in dry:
                rod((2.57, glacis(2.57), z), (2.57, 1.16, z), .045, "steel", "Headlights", only=state)
                cyl((2.52, 1.175, z), (2.58, 1.175, z), .05, .085, 8, "lamp", only=state)
                cyl((2.58, 1.175, z), (2.65, 1.175, z), .085, .085, 8, "lamp", only=state, lens=1)
            for state in wading:  # fixed on the guards
                rod((2.13, gy(2.13), s * 1.25), (2.13, 1.33, s * 1.25), .045, "steel", "Headlights", only=state)
                cyl((2.05, 1.365, s * 1.25), (2.12, 1.365, s * 1.25), .05, .085, 8, "lamp", only=state)
                cyl((2.12, 1.365, s * 1.25), (2.20, 1.365, s * 1.25), .085, .085, 8, "lamp", only=state, lens=1)
        for state in dry:
            if not spaced:  # dropped in 1942
                for s in LR:
                    cyl((2.17, 1.285, s * 1.36), (2.24, 1.285, s * 1.36), .04, .04, 6, "lamp", "Side lights", lens=1)
            # covered driving light
            rod((2.12, gy(2.12), -1.17), (2.12, 1.33, -1.17), .035, "steel", "Covered driving light", only=state)
            cyl((2.12, 1.325, -1.17), (2.12, 1.385, -1.17), .115, .075, 8, "paint", only=state, flat=1)
        # ------------------------------------------------------------------ engine deck
        for s in LR:
            q = [(x, z, deck(x)) for x, z in ((-1.57, .07), (xr + .08, .07), (xr + .08, .88), (-1.57, .88))]
            sside(s, [(xr + .07, deck(xr + .07) - .02), (-1.57, deck(-1.57) - .02), (-1.57, deck(-1.57) + .018), (xr + .07, deck(xr + .07) + .018)], .07, .86, "deckhatch", "Rear hatches of the engine deck")
            sbox(s, -1.45, -.62, deck(-1.03) - .02, deck(-1.03) + .018, .18, .80, "deckhatch", "Middle hatches of the engine deck")
            for x in (-1.42, -.68):
                for z in (.32, .66):
                    sbox(s, x - .045, x + .045, deck(x), deck(x) + .035, z - .06, z + .06, "steel", "Hinges")
            for z in (.33, .69):
                sbox(s, -1.84, -1.74, deck(-1.79) - .005, deck(-1.79) + .035, z - .06, z + .06, "steel")
            if hot:  # air outlets under raised covers
                sbox(s, -1.43, -1.10, deck(-1.26), deck(-1.26) + .075, .14, .78, "cowl", "Cowls on the engine deck")
                m = (xr - 1.57) / 2 - .02
                sside(s, [(m - .17, deck(m - .17)), (m + .17, deck(m + .17)), (m + .17, deck(m + .17) + .075), (m - .17, deck(m - .17) + .075)], .18, .80, "cowl")
        if spaced or kind == "j":
            box(-1.06, -.76, deck(-.9), deck(-.9) + .07, -.78, -.48, "cowl", "Cowls on the engine deck")
        # towing cables
        for s in LR:
            q = [(-1.60, .13), (xr + .30, .10), (xr + .04, .22), (xr + .02, .78), (xr + .12, .90), (-1.68, .88), (-1.60, .66), (-1.58, .26 if wide else .13)]
            for (xa, za), (xb, zb) in zip(q, q[1:]):
                rod((xa, deck(xa) + .03, s * za), (xb, deck(xb) + .03, s * zb), .028, "cable", "Towing cables")
        # ------------------------------------------------------------------ tools on the guards
        y = 1.35
        rod((-1.54, y, 1.37), (-.66, y, 1.33), .035, "wood", "Shovel")
        sbox(1, -.68, -.44, y - .012, y + .012, 1.22, 1.42, "steel")
        if kind not in "kmn":
            rod((1.02, y, 1.37), (1.60, y, 1.37), .035, "wood", "Axe")
            sbox(1, .93, 1.06, y - .015, y + .02, 1.17, 1.39, "steel")
        rod((.28, y + .02, 1.15), (.74, y + .02, 1.10), .03, "steel", "Track tool")
        box(-2.05, -.15, 1.445, 1.52, 1.205, 1.285, "trough", "Trough of the aerial")
        for x in (-1.90, -1.05, -.20):
            box(x - .012, x + .012, gy(x), 1.445, 1.22, 1.27, "steel")
        sside(1, [(-.06, 1.42), (.16, 1.42), (.16, 1.52), (-.06, 1.52)], SW, 1.18, "cast", "Aerial")
        cyl((.05, 1.47, 1.245), (.05, 1.56, 1.245), .05, .035, 6, "cast")
        rod((.05, 1.47, 1.17), (.05, 1.47, 1.29), .07, "cast")
        rod((.05, 1.56, 1.245), (.05, 3.45, 1.245), .02, "rod")
        cyl((-1.48, 1.42, -1.27), (-1.12, 1.42, -1.27), .065, .065, 8, "tool", "Fire extinguisher")
        rod((-1.0, 1.405, -1.38), (-.52, 1.405, -1.38), .11, "tool", "Jack")
        rod((-.52, 1.405, -1.38), (-.30, 1.405, -1.38), .07, "steel")
        sbox(-1, -1.06, -.98, 1.31, 1.47, 1.30, 1.45, "steel")
        rod((-.25, y, -1.40), (.76, y, -1.40), .028, "steel", "Crowbar")
        if kind not in "kmn":
            sbox(-1, -2.0, -1.66, gy(-1.8), 1.415, 1.05, 1.40, "box", "Boxes on the track guards")
        if kind not in "klmn":
            rod((1.02, y, -1.12), (1.50, y, -1.08), .03, "steel", "Wire cutter")
            rod((1.02, y, -1.13), (1.50, y, -1.17), .03, "steel")
        sbox(-1, -.08, .43, gy(0), 1.43, 1.03, 1.33, "box", "Boxes on the track guards")
        for x in (.56, .74):
            rod((x, 1.345, -1.05), (x, 1.345, -1.32), .05, "steel", "Shackles", h=.035)
        if thick:
            sbox(1, 1.78, 2.06, gy(1.92), 1.425, .98, 1.46, "box", "Boxes on the track guards")
        if spaced:  # spare road wheels lie on the left guard
            for x in (-1.84, 1.07) if kind != "l" else (1.07,):
                cyl((x, gy(x) + .02, -1.215), (x, gy(x) + .11, -1.215), WHEEL, WHEEL, 12, "tyre", "Spare road wheels", flat=1)
                cyl((x, gy(x) + .11, -1.215), (x, gy(x) + .15, -1.215), .07, .05, 6, "steel", flat=1)
        # spare links on the nose
        if kind in "klmn":
            spare((2.655, .71, 0), (0, 0, 1), (.932, -.361, 0), 11, width=.38, step=.133)
            spare((2.56, glacis(2.56) + .012, 0), (0, 0, 1), (.468, .884, 0), 7, width=.30, step=.133)
        # ------------------------------------------------------------------ rear
        for state in wading:  # one muffler with a flap, high enough for water 1.3 m deep
            cyl((-2.66, 1.24, -.93), (-2.66, 1.24, -.21), .135, .135, 10, "exhaust", "Muffler", only=state)
            for xa, ya, xb, yb in ((-2.62, 1.31, -2.62, .78), (-2.66, 1.27, -2.66, .80)):
                z = .07 if xa > -2.64 else -.04
                rod((xa, ya, -.22), (xa, ya, z + .02), .065, "exhaust", only=state)
                rod((xa, ya + .03, z), (xb, yb, z), .065, "exhaust", only=state)
            rod((-2.63, .79, .07), (-2.20, .74, .05), .065, "exhaust", only=state)
            cyl((-2.66, 1.36, -.84), (-2.66, 1.50, -.84), .06, .075, 8, "exhaust", only=state, flat=1)
        for state in dry:
            for s in LR:
                x = -2.24 if not wide else -2.27
                cyl((x, .80, s * .07), (x, .80, s * .60), .125, .125, 8, "exhaust", "Silencers", only=state)
                rod((x, .84, s * .60), (x - .05, .72, s * .69), .07, "exhaust", only=state)
                rod((x - .05, .74, s * .69), (x - .14, .66, s * .69), .07, "exhaust", only=state)
            if wide:
                side([(-2.50, .70), (-2.48, .70), (-2.47, .93), (-2.49, .93)], -.62, .62, "paint", "Air guide under the rear plate", only=state)
        if kind in "efgh":  # a rack of five smoke candles under an armoured cover
            xc = -2.43 if not wide else -2.58
            side([(xc - .14, 1.29), (xc + .05, 1.31), (xc + .05, 1.33), (xc - .14, 1.31)], .17, .65, "paint", "Cover of the smoke candles")
            side([(xc - .16, 1.17), (xc - .145, 1.17), (xc - .125, 1.31), (xc - .14, 1.31)], .17, .65, "paint")
            for i in range(5):
                rod((xc - .04, 1.06, .225 + .092 * i), (xc - .04, 1.27, .225 + .092 * i), .075, "smoke", "Smoke candles")
        for s in LR:
            sside(s, [(-2.30, .68), (-2.05, .66), (-2.08, .86), (-2.30, .86)], .80, .87, "cast", "Towing eyes at the rear")
            rod((-2.27, .77, s * .74), (-2.27, .77, s * .93), .045, "steel")
            rod((-2.28, .78, s * .835), (-2.32, .62, s * .835), .05, "steel", h=.13)
            cyl((-2.20, gy(-2.2) + .05, s * 1.235), (-2.24, gy(-2.2) + .05, s * 1.235), .05, .05, 6, "taillamp", "Rear lights")
        box(-2.28, -2.05, .58, .70, -.09, .09, "cast", "Tow coupling")
        # ------------------------------------------------------------------ fittings of the suspension on the hull sides
        for s in LR:
            d = 0 if s > 0 else -.11  # the torsion bars lie side by side, so the wheels of the left side stand further back
            for i, x in enumerate(AX + d):
                rod((x, WY, s * 1.02), (x + .31, .43, s * .98), .085, "cast", "Swing arms", h=.07)
                if i in (0, 5):
                    sside(s, [(x - .10, .55), (x + .01, .55), (x - .02, .72), (x - .07, .72)], HW, 1.03, "cast", "Bump stops")
                else:
                    sbox(s, x + .15, x + .23, .55, .60, HW, 1.02, "cast", "Bump stops")
            for x in (1.86, -.96):
                sside(s, [(x - .07, .90), (x + .07, .90), (x + .05, 1.12), (x - .05, 1.12)], HW, 1.05, "cast", "Shock absorbers")
                rod((x, .52 if wide else .62, s * 1.0), (x, .92, s * 1.0), .10 if wide else .06, "paint" if wide else "steel")
            if kind in "efghjl":
                sbox(s, .39, .80, .70, .99, HW, HW + .03, "door", "Escape hatches in the hull")
                sbox(s, .78, .97, .72, .96, HW, HW + .05, "door")
            cyl((2.36, .68, s * HW), (2.36, .68, s * 1.04), .27, .21, 8, "cast", "Final drives")
            cyl((-1.87, .75, s * HW), (-1.87, .75, s * 1.06), .13, .11, 6, "cast", "Track tensioners")
        return mg

    def old_hull():
        """Hull of the Ausf. A to D: 14.5 mm plates, wide superstructure on a narrow tub, engine deck with open grilles."""
        LW, SO, back = .855, .975, {"c": -2.66, "d": -2.70}.get(kind, -2.53)  # the rear of the C and D is longer
        side([(-2.30, .59), (-1.93, .385), (-1.93, .84), (-2.30, .84)], -LW, LW, note="Lower hull")
        box(-1.93, 1.90, .385, .84, -LW, LW, note="Lower hull")
        side([(1.90, .385), (2.69, .385), (2.80, .44), (1.90, .84)], -LW, LW, note="Nose")
        side([(1.90, .84), (2.80, .44), (2.93, .93), (1.90, 1.0)], -SO + .02, SO - .02, note="Nose")
        side([(1.73, .99), (2.93, .93), (2.61, 1.215), (1.73, 1.255)], -SO + .02, SO - .02, note="Nose")
        box(-2.30, 1.73, .83, 1.27, -SO, SO, note="Lower hull")
        side([(-.51, 1.26), (1.77, 1.26), (1.71, RY), (-.51, RY)], -SO, SO, note="Superstructure")
        # engine compartment: level above the engine, then falling to the grille at the rear
        deck = lambda x: RY - (-.51 - x) * .03 if x > -1.55 else 1.549 - (-1.55 - x) * .155
        side([(-1.55, 1.26), (-.51, 1.26), (-.51, RY), (-1.55, deck(-1.55))], -SO, SO, note="Engine compartment")
        side([(-2.30, 1.10), (-1.55, 1.10), (-1.55, deck(-1.55)), (-2.30, deck(-2.30))], -SO, SO, note="Engine compartment")
        if kind in "ab":
            side([(back, 1.215), (-2.30, 1.10), (-2.30, deck(-2.30)), (back, deck(back))], -SO, SO, note="Rear plate")
        else:  # bent rear plate
            side([(back + .10, 1.10), (-2.30, 1.02), (-2.30, deck(-2.30)), (back, deck(back))], -SO, SO, note="Rear plate")
        side([(back + .02, deck(back) - .01), (-2.14, deck(-2.14) - .01), (-2.14, deck(-2.14) + .014), (back + .02, deck(back) + .014)], -.93, .93, "grille", "Grille over the radiators")
        side([(-2.10, deck(-2.10) - .01), (-1.60, deck(-1.60) - .01), (-1.60, deck(-1.60) + .016), (-2.10, deck(-2.10) + .016)], -.93, .93, "deckhatch", "Hatches of the engine deck")
        rows = ((.07, .36), (.58, .84)) if kind == "a" else ((.07, .33), (.60, .74)) if kind in "bc" else ()
        for s in LR:
            for z0, z1 in rows:
                sside(s, [(-1.42, deck(-1.42) - .01), (-.75, deck(-.75) - .01), (-.75, deck(-.75) + .014), (-1.42, deck(-1.42) + .014)], z0, z1, "grille", "Grilles of the engine deck")
            if kind == "d":  # four closed hatches
                for x0, x1 in ((-1.48, -1.06), (-1.02, -.62)):
                    sside(s, [(x0, deck(x0) - .01), (x1, deck(x1) - .01), (x1, deck(x1) + .018), (x0, deck(x0) + .018)], .06, .84, "deckhatch")
            for x in (-1.35, -.85):
                sbox(s, x - .05, x + .05, deck(x), deck(x) + .04, .42, .53, "steel", "Hinges")
            for z in (.35, .76):
                sbox(s, -1.74, -1.66, deck(-1.70), deck(-1.70) + .04, z - .05, z + .05, "steel")
            # air intakes on the sides, narrower outside
            a, b, c, d = (-1.33, -.53, -.67, -1.19) if kind != "d" else (-1.52, -.53, -.60, -1.45)
            q = [(a, SO), (b, SO), (c, 1.185), (d, 1.185)]
            add(P8([(x, yy, s * z) for yy in (1.33, 1.545) for x, z in q], "intake"), "Air intakes")
        # ------------------ track guards, level from end to end
        gy = lambda x: 1.315
        for s in LR:
            sbox(s, -2.24, 2.94, 1.295, 1.315, SO - .03, 1.44, "guard", "Track guards")
            sbox(s, -2.24, 2.94, 1.245, 1.295, 1.43, 1.44, "guard")
            sside(s, [(2.94, 1.28), (3.09, .96), (3.105, .97), (2.94, 1.30)], 1.0, 1.44, "guard", "Front flaps")
            sside(s, [(-2.50, 1.215), (-2.24, 1.295), (-2.24, 1.315), (-2.51, 1.235)], 1.0, 1.44, "guard", "Rear flaps")
            sside(s, [(-2.69, .95), (-2.50, 1.215), (-2.51, 1.235), (-2.705, .96)], 1.0, 1.44, "guard")
            for x in (-1.60, .49, 1.72):
                sbox(s, x - .018, x + .018, 1.315, 1.345, 1.0, 1.42, "steel", "Braces of the track guards")
        # ------------------ driver's plate
        front = lambda y: 1.77 - (y - 1.26) * .18
        side([(1.70, 1.36), (1.815, 1.36), (1.80, 1.50), (1.69, 1.50)], -.76, -.34, "visor", "Driver's visor")
        rod((front(1.34) + .02, 1.34, -.78), (front(1.34) + .02, 1.34, -.32), .03, "steel", "Drip rail")
        cyl((1.66, 1.42, .69), (1.80, 1.42, .69), .175, .14, 10, "cast", "Ball mount of the bow MG")
        for s in LR:
            if s < 0:
                sbox(s, 1.30, 1.50, 1.37, 1.48, SO - .01, SO + .025, "visor", "Visors in the sides")
        # ------------------ glacis
        glacis = lambda x: 1.255 - (x - 1.73) * .0455
        for s in LR:
            sside(s, [(1.90, glacis(1.90) - .01), (2.42, glacis(2.42) - .01), (2.42, glacis(2.42) + .016), (1.90, glacis(1.90) + .016)], .10, .88, "glacishatch", "Hatches over the brakes")
            for x in (2.02, 2.30):
                for z in (.23, .78):
                    sbox(s, x - .06, x + .06, glacis(x), glacis(x) + .04, z - .04, z + .04, "steel", "Hinges")
            sside(s, [(2.72, .80), (3.02, .86), (3.02, .92), (2.72, 1.02)], .84, .88, "cast", "Towing eyes")
            rod((2.97, .89, s * .80), (2.97, .89, s * .93), .045, "steel")
            if kind == "a":
                side([(2.80, .58), (2.835, .58), (2.88, .76), (2.845, .76)], min(s * .22, s * .42), max(s * .22, s * .42), "plate", "Covers on the nose")
            elif kind == "b":
                cyl((2.82, .67, s * .32), (2.865, .66, s * .32), .11, .10, 8, "plate", "Covers on the nose", flat=1)
            else:
                side([(2.80, .60), (2.835, .60), (2.865, .74), (2.83, .74)], min(s * .25, s * .40), max(s * .25, s * .40), "plate", "Covers on the nose")
            rod((2.72, 1.14, s * .80), (2.72, 1.27, s * .80), .045, "steel", "Headlights")
            cyl((2.67, 1.245, s * .80), (2.73, 1.245, s * .80), .05, .09, 8, "lamp")
            cyl((2.73, 1.245, s * .80), (2.81, 1.245, s * .80), .09, .09, 8, "lamp", lens=1)
            cyl((2.43, 1.38, s * 1.37), (2.50, 1.38, s * 1.37), .04, .04, 6, "lamp", "Side lights", lens=1)
            rod((2.46, 1.315, s * 1.37), (2.46, 1.38, s * 1.37), .025, "steel")
        # ------------------ tools
        y = 1.35
        rod((-1.25, y, 1.34), (.20, y, 1.34), .035, "wood", "Shovel")
        sbox(1, .18, .42, y - .012, y + .012, 1.24, 1.44, "steel")
        box(-2.10, -.08, 1.42, 1.49, 1.215, 1.29, "trough", "Trough of the aerial")
        for x in (-1.95, -1.05, -.13):
            box(x - .012, x + .012, 1.315, 1.42, 1.23, 1.275, "steel")
        box(-.02, .14, 1.42, 1.52, SO, 1.20, "cast", "Aerial")
        cyl((.06, 1.47, 1.245), (.06, 1.57, 1.245), .05, .035, 6, "cast")
        rod((.06, 1.57, 1.245), (.06, 3.45, 1.245), .02, "rod")
        cyl((-2.02, 1.38, 1.10), (-1.60, 1.38, 1.10), .065, .065, 8, "tool", "Fire extinguisher")
        box(1.30, 1.62, 1.315, 1.41, 1.05, 1.36, "box", "Boxes on the track guards")
        rod((.95, y, 1.02), (.90, y, 1.38), .03, "steel", "Jack stand")
        rod((1.05, y, 1.02), (1.08, y, 1.38), .03, "steel")
        rod((.60, y + .10, SO + .02), (1.16, y + .02, SO + .02), .03, "steel", "Wire cutter")
        box(-.52, .05, 1.315, 1.43, -1.38, -1.05, "box")
        box(1.78, 2.14, 1.315, 1.40, -1.40, -1.06, "box")
        rod((-1.88, 1.40, -1.33), (-1.15, 1.40, -1.33), .11, "tool", "Jack")
        rod((-1.15, 1.40, -1.33), (-.90, 1.40, -1.33), .07, "steel")
        box(-1.95, -1.50, 1.33, 1.60, -1.13, -.99, "block", "Jack block")
        for x in (.18, .32):
            rod((x, 1.345, -1.06), (x, 1.345, -1.36), .05, "steel", "Shackles", h=.035)
        q = [(-1.62, .88), (-2.06, .84), (-2.10, .30), (-2.06, -.70), (-1.98, -.90), (-1.66, -.88), (-1.60, -.20), (-1.66, .30), (-1.95, .52)]
        for (xa, za), (xb, zb) in zip(q, q[1:]):
            rod((xa, deck(xa) + .03, za), (xb, deck(xb) + .03, zb), .028, "cable", "Towing cable")
        # ------------------ rear
        for s in LR:
            x = back - .11
            cyl((x, 1.25, s * .06), (x, 1.25, s * .84), .115, .115, 8, "exhaust", "Silencers")
            rod((x, 1.27, s * .84), (x + .02, 1.34, s * .95), .07, "exhaust")
            rod((-2.34, .74, s * .17), (-2.34, 1.16, s * .17), .13, "paint", "Air outlets")
            sside(s, [(-2.47, .68), (-2.30, .66), (-2.30, .86), (-2.47, .86)], .78, .84, "cast", "Towing eyes at the rear")
            cyl((-2.28, 1.36, s * 1.26), (-2.32, 1.36, s * 1.26), .05, .05, 6, "taillamp", "Rear lights")
        box(-2.46, -2.28, .60, .72, -.09, .09, "cast", "Tow coupling")
        if kind == "d":
            xc = back - .22
            side([(xc - .13, 1.31), (xc + .05, 1.33), (xc + .05, 1.35), (xc - .13, 1.33)], .10, .58, "paint", "Cover of the smoke candles")
            for i in range(5):
                rod((xc - .03, 1.09, .155 + .092 * i), (xc - .03, 1.30, .155 + .092 * i), .075, "smoke", "Smoke candles")
        # ------------------ suspension on the hull sides
        for s in LR:
            cyl((2.71, .70, s * LW), (2.71, .70, s * 1.06), .27, .20, 8, "cast", "Final drives")
            cyl((-2.08, .68, s * LW), (-2.08, .68, s * 1.06), .12, .10, 6, "cast", "Track tensioners")
            if kind == "a":  # a coil spring in a tube for every wheel
                for x in AX:
                    rod((x, WY, s * 1.03), (x + .28, .50, s * .95), .085, "cast", "Swing arms", h=.07)
                    cyl((x + .08, .44, s * .965), (x + .08, .83, s * .965), .075, .075, 6, "cast", "Coil springs")
                continue
            if kind == "b":
                packs = ((AX[1] + AX[2]) / 2, .62), ((AX[5] + AX[6]) / 2, .62)
            else:
                packs = ((AX[0] + AX[1]) / 2, .34), ((AX[3] + AX[4]) / 2, .66), ((AX[6] + AX[7]) / 2, .34)
            for i, (x, w) in enumerate(packs):
                tilt = (0 if kind != "d" or len(packs) == 2 else (.10, 0, -.10)[i])  # the short packs of the D stand at an angle
                up = np.array((0, .56, s * 1.03))
                for h, k in ((0, 1.), (.045, .72), (.09, .42)):  # leaves that get shorter towards the top
                    rod(up + (x - w * k, h - tilt * k, 0), up + (x + w * k, h + tilt * k, 0), .09, "spring", "Leaf springs", h=.042)
                box(x - .07, x + .07, .54, .72, min(s * .86, s * 1.10), max(s * .86, s * 1.10), "cast", "Brackets of the springs")
                for e in LR:
                    rod((x + e * w * .98, .56 + e * tilt, s * 1.03), (x + e * w * .90, .30, s * 1.03), .06, "steel", "Links of the springs", h=.05)
            for i in range(0, 8, 2):  # two wheels share an arm
                rod((AX[i], WY, s * 1.05), (AX[i + 1], WY, s * 1.05), .085, "cast", "Arms of the wheels", h=.08)
            for i in (0, 2, 4, 6) if kind != "d" else (0, 6):
                x = (AX[i] + AX[i + 1]) / 2 + .10
                cyl((x, .60, s * .965), (x + .03, .82, s * .965), .05, .05, 6, "paint", "Shock absorbers")
        # the reference is longer than the published 5.67 m: nose and tail move inwards
        for p in t.sections["bodyModel"]:
            move = lambda x: x - .12 * np.clip((x - 1.9) / .6, 0, 1) + .10 * np.clip((-1.5 - x) / .5, 0, 1)
            p.P[:, 0] = (move(p.P[:, 0] / U) * U).round(3)
            if hasattr(p, "cen"):
                p.cen[0] = move(p.cen[0] / U) * U
        return np.array((1.81, 1.42, .69))

    def skirts():
        # ------------------------------------------------------------------ skirts of the hull: 5 mm plates on a rail
        if kind in SKIRTED:
            t.attachment(PLATES, {"leftPlates": "leftSkirtModel", "rightPlates": "rightSkirtModel", "turretPlates": "turretSkirtModel"})
            SKX = ((-2.15, 1.60, .80), (-1.70, 1.64, .53), (-.75, 1.655, .53), (.20, 1.655, .53), (1.15, 1.645, .53), (2.16, 1.56, .66), (2.63, 1.48, .86))
            for s in LR:
                t.section("leftPlates" if s < 0 else "rightPlates")
                for i, ((x0, t0, b0), (x1, t1, b1)) in enumerate(zip(SKX, SKX[1:])):
                    z = 1.545 + .014 * (i % 2)
                    lap, bent = (0, .04) if i == 5 else (.02, 0)
                    q = [(x0, b0, z), (x1 + lap, b1, z - bent), (x1 + lap, t1, z - bent), (x0, t0, z)]
                    add(P8([(x, y, s * (w + o)) for o in (0, .012) for x, y, w in q], "skirt"), "Skirts of the hull", plate=i)
                rod((-2.10, 1.555, s * 1.53), (2.20, 1.555, s * 1.53), .02, "paint", "Rail", h=.04)
                for x in (-1.25, -.28, .68, 1.62):
                    rod((x, 1.53, s * (1.15 if x < -.43 else SW)), (x, 1.555, s * 1.52), .035, "paint", h=.02)
                    rod((x, gy(x) - .01, s * 1.46), (x, 1.10, s * 1.54), .035, "paint", h=.02)

    def turret():
        # ------------------------------------------------------------------ turret
        t.section("turretModel")
        B, R = RY, 2.155
        late = kind not in "abef"  # cast cupola with five shutters like that of the Panzer IV
        bulge = kind in "abcdefg"  # the drum of the cupola bulges out of the turret's rear
        RING = [(-.60, .17, *((-.47, .15) if not bulge else (-.33, .17))), (-.53, .46, *((-.40, .33) if not bulge else (-.31, .36))), (-.37, .72, -.25, .50), (.38, .93, .38, .66), (.87, .90, .87, .65)]
        YT = lambda x: R - max(0, x - .38) * .119
        F0, F1, FW0, FW1 = 1.27, 1.18, .77, .64  # front edge below and above, half widths there
        for (x0, w0, u0, v0), (x1, w1, u1, v1) in zip(RING, RING[1:]):
            q = [(x0, B, -w0), (x1, B, -w1), (u1, YT(u1), -v1), (u0, YT(u0), -v0), (x0, B, w0), (x1, B, w1), (u1, YT(u1), v1), (u0, YT(u0), v0)]
            add(P8(q, "paint"), "Turret", tw=1)
        q = [(.87, B, -.90), (F0, B, -.69), (F1, YT(F1), -FW1), (.87, YT(.87), -.65)]  # its lower corners are cut off
        add(P8(q + [(x, y, -z) for x, y, z in q], "paint"), "Turret", tw=1)
        cyl((.08, 1.55, 0), (.08, B + .01, 0), .62, .62, 12, "hole", "Turret ring")

        def wall(i, along, up, s):
            """A point of the turret wall between two corners of its outline, the direction along it, the one up it and the one out of it."""
            (x0, w0, u0, v0), (x1, w1, u1, v1) = RING[i], RING[i + 1]
            low, high = (np.array(v) for v in (((x0, B, w0), (x1, B, w1)), ((u0, YT(u0), v0), (u1, YT(u1), v1))))
            p0, p1 = low[0] + (low[1] - low[0]) * along, high[0] + (high[1] - high[0]) * along
            a, b = low[1] - low[0], p1 - p0
            a, b = a / np.linalg.norm(a), b / np.linalg.norm(b)
            n = np.cross(b, a)
            n = n if n @ np.array((p0[0], 0, p0[2])) > 0 else -n
            m = np.array((1, 1, s))
            return (p0 + (p1 - p0) * up) * m, a * m, b * m, n * m

        def on_wall(i, along, up, s, w, hh, out, mat, note, taper=1.):
            """A plate on the turret wall, w long and hh high."""
            c, a, b, n = wall(i, along, up, s)
            q = [c + a * u * w / 2 * k + b * v * hh / 2 * k + n * o for o, k in ((-.03, 1), (out, taper)) for u, v in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
            add(P8(q, mat), note)

        for s in LR:
            if oldest:
                on_wall(2, .50, .55, s, .54, .42, .028, "door1", "Side doors")
                on_wall(2, .52, .60, s, .24, .07, .055, "visor", "Visors of the doors", .8)
            else:
                on_wall(2, .30, .56, s, .27, .40, .028, "door", "Side doors")
                on_wall(2, .67, .56, s, .27, .40, .028, "door", "Side doors")
                on_wall(2, .27, .58, s, .12, .15, .05, "visor", "Visors of the doors", .8)
                on_wall(2, .69, .58, s, .20, .16, .07, "visor", "Visors of the doors", .75)
            if kind not in "klmn":
                on_wall(3, .50, .56, s, .28, .17, .045, "visor", "Visors of the turret sides", .78)
            on_wall(3, .07, .20, s, .05, .12, .07, "steel", "Door stops")
            c, _, _, n = wall(1, .45, .44, s)
            if oldest:  # square flaps
                on_wall(1, .45, .44, s, .17, .19, .03, "visor", "Pistol ports in the turret rear")
            else:
                cyl(c - n * .02, c + n * .055, .085, .04, 8, "cast", "Pistol ports in the turret rear", flat=1)
            a = np.array((.05, 2.175, s * .52))
            rod(a + (0, .025, 0), a + (.24, .025, s * .075), .022, "steel", "Handles")
            rod((1.02, YT(1.02) - .01, s * .675), (1.10, YT(1.10) + .012, s * .675), .03, "steel", "Lifting hooks", h=.05)
        # roof: covers of the signal ports, fan
        cyl((.28, R - .01, .42), (.28, R + .02, .42), .10, .095, 8, "paint", "Cover of the signal port", flat=1)
        if first or oldest:
            cyl((.28, R - .01, -.42), (.28, R + .175, -.42), .08, .05, 8, "cast", "Spout of the signal port", flat=1)
        else:
            cyl((.28, R - .01, -.42), (.28, R + .02, -.42), .10, .095, 8, "paint", flat=1)
        if not first and not oldest:
            cyl((.57, YT(.57) - .01, .24), (.57, YT(.57) + .05, .24), .135, .135, 10, "paint", "Ventilator", flat=1)
        # ------------------------------------------------------------------ commander's cupola
        if bulge:
            cyl((CX, 1.84, 0), (CX, 2.20, 0), .345, .345, 16, "cast", "Commander's cupola")
        if kind in "ab":  # a plain drum with eight slits
            cyl((CX, 2.19, 0), (CX, 2.455, 0), .345, .345, 16, "drumcupola")
        elif not late:
            cyl((CX, 2.19, 0), (CX, 2.235, 0), .345, .385, 12, "cupola")
            cyl((CX, 2.235, 0), (CX, 2.34, 0), .385, .36, 12, "cupola")
            cyl((CX, 2.34, 0), (CX, 2.455, 0), .345, .345, 12, "cast")
        else:
            cyl((CX, R - .02, 0), (CX, 2.205, 0), .375, .375, 16, "cast", "Commander's cupola")
            cyl((CX, 2.205, 0), (CX, 2.385, 0), .38, .345, 12, "cupola")
            cyl((CX, 2.385, 0), (CX, 2.45, 0), .335, .325, 12, "cast")
        for i in range(5 if kind not in "ab" else 0):
            a = np.radians(i * 72)
            d = np.array((np.cos(a), 0, np.sin(a)))
            c = np.array((CX, 2.285 if not late else 2.295, 0))
            rod(c + d * .30, c + d * .395, .14, "periscope", "Vision blocks", h=.10)
        # ------------------------------------------------------------------ stowage bin behind the turret
        if kind not in "abcdefg":
            for y0, y1, xf, o, mat in ((1.72, 1.97, -.50, 0, "bin"), (1.97, 2.185, -.36, .012, "bin"), (2.185, 2.205, -.36, .022, "binlid")):
                for (xa, wa), (xb, wb) in zip(((-1.17, .24), (-1.03, .47)), ((-1.03, .47), (xf, .47))):
                    rise = lambda x: (x + 1.17) * .055 if y1 > 2 else 0
                    low = rise if y0 > 2 else (lambda x: 0)
                    q = [(xa - o * (wa < .3), y0 + low(xa), wa + o), (xb, y0 + low(xb), wb + o), (xb, y1 + rise(xb), wb + o), (xa - o * (wa < .3), y1 + rise(xa), wa + o)]
                    add(P8([(x, y, -z) for x, y, z in q] + q, mat), "Stowage bin")
        # ------------------------------------------------------------------ smoke dischargers
        if kind in "m":
            for s in LR:
                for i in range(3):
                    c = np.array((1.03 + .03 * i, 1.90 + .075 * i, s * (.84 - .055 * i)))
                    cyl(c, c + (.17, .08, s * (.05 - .03 * i)), .048, .048, 6, "launcher", "Smoke dischargers")
        # ------------------------------------------------------------------ skirts of the turret, open at the front
        if kind in SKIRTED:
            t.section("turretPlates")
            SKT = [(1.22, .97), (.80, 1.10), (.35, 1.15), (-.10, 1.08), (-.55, .90), (-.88, .64), (-1.08, .33), (-1.14, 0)]
            for s in LR:
                for i, ((xa, wa), (xb, wb)) in enumerate(zip(SKT, SKT[1:])):
                    back = .014 if i > 3 else 0
                    o = [(xb, s * wb), (xa, s * wa), (xa - back * (i > 4), s * (wa + .014)), (xb - back, s * (wb + (.014 if i < 6 else 0)))]
                    o = o if s > 0 else [o[3], o[2], o[1], o[0]]
                    top = lambda x: 2.115 - max(0, x - .35) * .07
                    add(P8([(o[0][0], 1.655, o[0][1]), (o[1][0], 1.655, o[1][1]), (o[1][0], top(o[1][0]), o[1][1]), (o[0][0], top(o[0][0]), o[0][1]),
                            (o[3][0], 1.655, o[3][1]), (o[2][0], 1.655, o[2][1]), (o[2][0], top(o[2][0]), o[2][1]), (o[3][0], top(o[3][0]), o[3][1])], "tskirt"), "Skirts of the turret", seg=i, side_=s)
                for x, k, z0, z1 in ((-.28, -.07, .50, 1.04), (.41, 0, .65, 1.14), (.78, .05, .64, 1.10)):
                    rod((x, YT(x) + .01, s * z0), (x + k, 2.10, s * z1), .05, "paint", "Holders of the skirts", h=.02)

        # ------------------------------------------------------------------ hatch covers: two leaves
        top = 2.455 if not late else 2.45
        t.section("turretDoorCloseModel")
        cyl((CX, top, 0), (CX, top + .03, 0), .275, .26, 12, "lid", "Hatch covers, closed", flat=1, leaves=1)
        t.section("turretDoorOpenModel")
        for s in LR:
            side([(CX - .26, top), (CX + .26, top), (CX + .16, top + .25), (CX - .16, top + .25)], s * .29 - .013, s * .29 + .013, "leaf", "Hatch covers, open")
        box(CX - .22, CX + .22, top - .002, top + .007, -.24, .24, "hole")

        # ------------------------------------------------------------------ gun
        t.section("barrelModel")
        GZ = -.10 if gun == "37" else -.02
        # rounded part of the mount that closes the opening of the turret
        for y0, y1, xa, xb in ((-.195, -.11, 1.29, 1.37), (-.11, 0, 1.37, 1.40), (0, .11, 1.40, 1.36), (.11, .205, 1.36, 1.24)):
            side([(1.12, TY + y0), (xa, TY + y0), (xb, TY + y1), (1.12, TY + y1)], -.635, .635, "mantlet", "Mantlet")
        if gun == "37":  # no mantlet outside the turret, two coaxial machine guns
            side([(1.38, TY - .125), (1.43, TY - .125), (1.43, TY + .10), (1.38, TY + .10)], GZ - .17, GZ + .17, "cast", "Collar of the gun")
            for x0, x1, h0, h1 in ((1.43, 1.56, .11, .085),):
                q = lambda x, h, w: [(x, TY - h, GZ - w), (x, TY - h, GZ + w), (x, TY + h, GZ + w), (x, TY + h, GZ - w)]
                a, b = q(x0, h0, .15), q(x1, h1, .10)
                add(P8([a[0], b[0], b[3], a[3], a[1], b[1], b[2], a[2]], "cast"))
            side([(1.36, TY - .11), (1.415, TY - .11), (1.415, TY + .04), (1.32, TY + .17)], .16, .50, "cast", "Plate of the coaxial MGs")
            for z in (.22, .44):
                rod((1.40, TY - .045, z), (1.56, TY - .045, z), .055, "gun", "Coaxial MG 34")
                rod((1.56, TY - .045, z), (1.70, TY - .045, z), .035, "gun")
            side([(1.36, TY - .09), (1.425, TY - .09), (1.425, TY + .07), (1.33, TY + .09)], -.56, -.40, "visor", "Visor of the gunner")
        else:
            xo = 1.40
            if spaced and kind != "n":  # a second plate in front of the mantlet, closed above and below
                xo = 1.55
                for y0, y1, xa, xb in ((-.20, -.09, 1.50, 1.555), (-.09, .09, 1.555, 1.555), (.09, .245, 1.555, 1.49)):
                    side([(xa - .022, TY + y0), (xa, TY + y0), (xb, TY + y1), (xb - .022, TY + y1)], -.73, .73, "plate", "Spaced armour of the mantlet")
                side([(1.22, TY + .225), (1.50, TY + .222), (1.50, TY + .242), (1.22, TY + .245)], -.66, .66, "holed", "Brackets of the spaced armour")
                for s in LR:
                    sside(s, [(1.22, TY - .16), (1.53, TY - .16), (1.50, TY + .225), (1.20, TY + .225)], .62, .635, "paint")
            else:
                for y0, y1, xa, xb in ((-.20, -.09, 1.375, 1.43), (-.09, .09, 1.43, 1.43), (.09, .205, 1.43, 1.37)):
                    side([(xa - .05, TY + y0), (xa, TY + y0), (xb, TY + y1), (xb - .05, TY + y1)], -.645, .645, "mantlet", "Mantlet")
                for s in LR:
                    side([(1.41, TY - .10), (1.455, TY - .08), (1.455, TY + .08), (1.41, TY + .10)], min(s * .40, s * .53), max(s * .40, s * .53), "visor", "Visors of the mantlet")
                xo = 1.43
            # housing of the recoil brakes: a block with cut corners
            x1 = xo + .23 if xo < 1.5 else xo + .13
            side([(xo - .02, TY - .135), (x1, TY - .135), (x1, TY + .125), (xo - .02, TY + .125)], GZ - .17, GZ + .17, "cast", "Housing of the recoil brakes")
            for s in LR:
                q = [(xo - .02, TY + y, GZ + s * z) for y, z in ((-.135, .17), (.125, .17), (.095, .225), (-.10, .225))]
                add(P8(q + [(x1, y, z) for _, y, z in q], "cast"))
            end = 1.98 if gun != "75" else 1.78
            cyl((x1, TY, GZ), (end, TY, GZ), .10, .10, 8, "paint", "Sleeve")
            cyl((end, TY, GZ), (end + .03, TY, GZ), .10, .075, 8, "paint")
            cyl((xo - .02, 1.905, .295), (xo + .06, 1.905, .295), .055, .05, 6, "cast", "Coaxial MG 34")
            rod((xo + .05, 1.905, .295), (xo + .16, 1.905, .295), .05, "gun")
            rod((xo + .16, 1.905, .295), (xo + .26, 1.905, .295), .034, "gun")
        if kind in "fghj" and gun != "37":  # bends the aerial aside when the gun is low
            box(1.72, 2.14, TY - .135, TY - .12, GZ - .03, GZ + .03, "steel", "Deflector of the aerial")
            for z in (-.24, .24):
                rod((1.45, TY - .15, GZ + z), (1.78, TY - .13, GZ), .022, "steel")
        t.section("animBarrelModel")
        if gun == "37":
            cyl((1.55, TY, GZ), (1.81, TY, GZ), .062, .062, 8, "paint", GUNS[gun])
            cyl((1.81, TY, GZ), (2.37, TY, GZ), .042, .029, 8, "barrel")
            muzzle = 2.37
        elif gun == "50":
            cyl((1.99, TY, GZ), (2.12, TY, GZ), .062, .046, 8, "barrel", GUNS[gun])
            cyl((2.12, TY, GZ), (2.75, TY, GZ), .046, .038, 8, "barrel")
            muzzle = 2.75
        elif gun == "50l":
            cyl((1.99, TY, GZ), (2.25, TY, GZ), .066, .050, 8, "barrel", GUNS[gun])
            cyl((2.25, TY, GZ), (2.95, TY, GZ), .050, .045, 8, "barrel")
            cyl((2.95, TY, GZ), (3.66, TY, GZ), .045, .040, 8, "barrel")
            muzzle = 3.66
        else:
            cyl((1.79, TY, GZ), (1.92, TY, GZ), .080, .080, 8, "paint", GUNS[gun])
            cyl((1.92, TY, GZ), (1.98, TY, GZ), .080, .058, 8, "paint")
            cyl((1.98, TY, GZ), (2.20, TY, GZ), .058, .056, 8, "barrel")
            muzzle = 2.20
        return (TX, TY), muzzle, GZ, (CX, 0)

    def command_turret():
        """Turret of the Ausf. K, which Krupp derived from that of the Panzer IV, and its gun. Returns trunnions, muzzle and side of the gun, and the cupola."""
        spec = importlib.util.spec_from_file_location("panzer_iv_early", Path(__file__).resolve().parents[1] / "panzer_iv_early/model.py")
        older = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(older)
        v = older.build("f1")
        shift = np.array((0, RY - 1.64, -older.TZ0))
        for k in ("turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel"):
            t.section(k)
            note = None
            for p in v.tank.sections[k]:
                note = p.note or note
                if note in ("Coaxial MG 34", "Deflector of the aerial", "Sleeve", "Skirts of the turret", "Holders of the skirts") or p.only:
                    continue
                p = copy.copy(p)
                p.P = (p.P + shift * U).round(3)
                if hasattr(p, "cen"):
                    p.cen = p.cen + shift * U
                add(p)
        tx, ty, z = older.TX, older.TY + shift[1], -.10
        t.section("barrelModel")
        cyl((tx + .10, ty + .03, .30), (tx + .16, ty + .03, .30), .075, .055, 8, "visor", "Cover of the observation port", flat=1)
        cyl((1.40, ty, z), (1.90, ty, z), .10, .10, 8, "paint", "Sleeve")
        t.section("animBarrelModel")
        m = tx + 2.48
        cyl((1.89, ty, z), (2.10, ty, z), .066, .050, 8, "barrel", GUNS["50l"])
        cyl((2.10, ty, z), (2.80, ty, z), .050, .045, 8, "barrel")
        cyl((2.80, ty, z), (m, ty, z), .045, .040, 8, "barrel")
        # star-shaped aerial of the medium wave set on the rear deck
        t.section("bodyModel")
        cyl((-2.28, 1.40, .80), (-2.28, 1.53, .80), .055, .04, 6, "cast", "Star-shaped aerial")
        rod((-2.28, 1.53, .80), (-2.28, 3.10, .80), .03, "rod")
        for a in np.radians((0, 60, 120, 180, 240, 300)):
            rod((-2.28, 3.08, .80), (-2.28 + .30 * np.cos(a), 3.34, .80 + .30 * np.sin(a)), .016, "rod")
        return (tx, ty), m, z, (v.cupola[0], v.cupola[1] + shift[2])

    mg = old_hull() if oldest else hull()
    skirts()
    trunnion, muzzle, gun_z, cupola = command_turret() if kind == "k" else turret()
    # ------------------------------------------------------------------ bow machine gun
    t.section("gunModel")
    cyl(mg - (.02, 0, 0), mg + (.065, 0, 0), .085, .05, 8, "cast", "Ball")
    rod(mg + (.06, 0, 0), mg + (.24, 0, 0), .055, "gun", "MG 34")
    rod(mg + (.24, 0, 0), mg + (.34, 0, 0), .035, "gun")
    # ------------------------------------------------------------------ running gear
    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        n = 12 if not oldest or kind == "a" else 10
        for x in AX + (0 if s > 0 or oldest else -.11):
            w((x, WY), 1.245, 1.335, WHEEL, WHEEL, n, "tyre", "Road wheels")
            w((x, WY), 1.095, 1.185, WHEEL, WHEEL, 8, "drum")
            w((x, WY), 1.335, 1.355, .07 if kind != "a" else .10, .05, 6, "hub")
        for c in ROLLERS:
            w(c, 1.25, 1.315, .155, .155, 10, "roller", "Return rollers")
            w(c, 1.12, 1.185, .155, .155, 8, "roller")
            w(c, HW, 1.12, .045, .045, 4, "dark")
        w(SP, 1.30, 1.36, RS, RS, 12, "sprocket6" if wide else "sprocket8", "Sprocket")
        w(SP, 1.07, 1.13, RS, RS, 12, "sprocket8")
        w(SP, 1.13, 1.30, .25, .25, 8, "dark")
        w(SP, 1.36, 1.385, .17, .12, 8, "hub2")
        rim = "idler8" if wide or oldest else "idler"
        w(ID, 1.265, 1.325, RI, RI, 12, rim, "Idler")
        w(ID, 1.105, 1.165, RI, RI, 12, rim)
        w(ID, 1.0, 1.35, .09, .08, 6, "hub")
        if not wide:
            w(ID, 1.325, 1.36, .17 if not oldest else .12, .10, 8, "hub2")

    t.section("rightTrackWheelModels")
    wheels(1)
    t.section("leftTrackWheelModels")
    wheels(-1)
    # ------------------------------------------------------------------ track link, left side: inwards is +z, the wheels are at -y (see Model.links)
    t.section("fancyTrackModel")
    w = 3.2 if wide else 2.88  # 400 or 360 mm
    add(Part([(-.90, -.5, -w), (.90, -.5, -w), (.74, .25, -w), (-.74, .25, -w), (-.90, -.5, w), (.90, -.5, w), (.74, .25, w), (-.74, .25, w)], "link", 1), "Track link: plate, bar that grips the ground, guide horn")
    add(Part([(-.42, .25, -w + .3), (.42, .25, -w + .3), (.26, .70, -w + .5), (-.26, .70, -w + .5), (-.42, .25, w - .3), (.42, .25, w - .3), (.26, .70, w - .5), (-.26, .70, w - .5)], "linkbar", 1))
    add(Part([(-.22, -1.95, -.16), (.22, -1.95, -.16), (.55, -.45, -.32), (-.55, -.45, -.32), (-.22, -1.95, .16), (.22, -1.95, .16), (.55, -.45, .32), (-.55, -.45, .32)], "horn", 1))
    path = track(AX, WY, WHEEL, ROLLERS, .155, SP, RS + .02, ID, RI + TH)
    return SimpleNamespace(version=version, kind=kind, tank=t, parts=t.parts(), gun=gun, mg=mg, muzzle=muzzle, gun_z=gun_z, trunnion=trunnion, cupola=cupola, states=(EARLY, LATE) if kind == "n" else (None,), path=path, links=lambda: t.links(path, PITCH, TZ))


def track(axles, wy, wheel, rollers, roller, sprocket, rs, idler, ri):
    """Path of the track from the sprocket over the ground and the idler back along the return rollers, which are given from front to rear."""
    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tangent(c, r, p, sign):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sign * np.arccos(r / np.hypot(*d)))

    y = wy - wheel - TH
    g0, g1 = (axles[0] + .05, y), (axles[-1] - .13, y)
    up = [(x, v + roller + TH) for x, v in rollers]
    pts = arc(sprocket, rs, tangent(sprocket, rs, up[0], -1) % 360, (tangent(sprocket, rs, g0, 1) + 180) % 360 - 180, 10)
    pts += [g0, g1] + arc(idler, ri, tangent(idler, ri, g1, -1) % 360 - 360, tangent(idler, ri, up[-1], 1) % 360 - 360, 11)
    for a, b in zip(up[::-1], up[-2::-1]):
        sag = .014 * (b[0] - a[0]) ** 2
        pts += [a] + [(a[0] + (b[0] - a[0]) * v, a[1] + (b[1] - a[1]) * v - sag * 4 * v * (1 - v)) for v in (.25, .5, .75)]
    return pts + [up[0]]


if __name__ == "__main__":
    for name in sys.argv[1:] or KINDS:
        v = build(name)
        print("Ausf.", name.upper())
        v.tank.report(ignore=("rod",))
        P = np.array(v.path + v.path[:1])
        print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(v.links()) / 3 / 2, 1))
