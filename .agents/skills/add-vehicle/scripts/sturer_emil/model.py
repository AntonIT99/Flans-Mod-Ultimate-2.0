"""Sturer Emil, the 12.8 cm K 40 on the lengthened hull of the VK 30.01 (H), in real metres: x forward from the pivot of the gun, y above the ground, z to the right.

The interleaved wheels are built like those of our Tiger, smaller and with return rollers. States: factory (dummy compartment on the right, big headlights, rack of smoke
candles), front (without the dummy, spare links on the nose and beside the gun, armoured headlights, boxes).
Run this file to print box count, size and links.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import heavy_guns
from at_guns import LR, Mount
from cat_parts import spare_links
from open_parts import bin_, can, seat, wireless
from vehicle_kit import Model, Part

KINDS = ("sturer_emil",)
STATES = ("factory", "front")
GUN = (-.107, 2.217, 0.)
HW, GW, GY, FY = .95, 1.58, 1.42, 1.16  # half width of hull and vehicle, height of the guards and of the floor
AX = [1.79 - .5006 * i for i in range(8)]
WY, WR = .426, .33
SP, RS, ID, RI = (2.56, .845), .415, (-2.81, .69), .345
ROLLERS, RR = [(1.49, 1.107), (.10, 1.103), (-1.32, 1.066)], .157
PITCH, TZ, TH = 2.56, 1.32, .045  # links of 160 mm
SILL = lambda x: GY if x > -1.5 else GY - (-1.5 - x) * .106  # the guards fall towards the rear


def both(m, points, d, material, note, inside, **extra):
    for s in LR:
        m.plate([(x, y, s * z) for x, y, z in points], d, material, note, inside, **extra)


def wheels(t, s):
    def w(c, z0, z1, r0, r1, n, mat, note=None):
        t.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0))

    for i, x in enumerate(AX):
        c = (x, WY)
        if i % 2 == 0:
            w(c, 1.50, 1.575, WR, WR, 14, "tyre", "Road wheels")
            w(c, 1.06, 1.135, WR, WR, 10, "drum")
        else:
            w(c, 1.415, 1.49, WR, WR, 12, "tyre2")
            w(c, 1.145, 1.22, WR, WR, 8, "drum")
    w(SP, 1.47, 1.525, RS, RS, 12, "sprocket", "Sprocket")
    w(SP, 1.17, 1.47, .26, .26, 8, "dark")
    w(SP, 1.115, 1.17, RS, RS, 12, "sprocket")
    w(SP, 1.525, 1.58, .22, .14, 8, "hub2")
    w(ID, 1.46, 1.535, RI, RI, 12, "idler", "Idler")
    w(ID, 1.535, 1.58, .11, .09, 6, "hub")
    w(ID, 1.21, 1.46, .13, .13, 6, "dark")
    w(ID, 1.135, 1.21, RI, RI, 12, "idler")
    for c in ROLLERS:
        w(c, 1.40, 1.47, RR, RR, 8, "roller", "Return rollers")
        w(c, .95, 1.40, .05, .05, 6, "dark")
        w(c, 1.20, 1.27, RR, RR, 8, "roller")


def link(t):
    """One link, left side: inwards is +z, the wheels are at -y (see Model.links)."""
    t.section("fancyTrackModel")
    w = .26 * t.U
    q = [(-1.16, -.66, -w), (1.16, -.66, -w), (1.0, .78, -w + .5), (-1.0, .78, -w + .5), (-1.16, -.66, w), (1.16, -.66, w), (1.0, .78, w - .5), (-1.0, .78, w - .5)]
    t.add(Part(q, "link", 1), "Track link: the narrow outer face is the web that grips the ground")
    for z in (-1.15, 1.15):
        q = [(-.28, -2.0, z - .14), (.28, -2.0, z - .14), (.7, -.56, z - .28), (-.7, -.56, z - .28), (-.28, -2.0, z + .14), (.28, -2.0, z + .14), (.7, -.56, z + .28), (-.7, -.56, z + .28)]
        t.add(Part(q, "horn", 1))


def track():
    """Path of the track: from the sprocket round the front, over the ground to the idler and back over the return rollers."""
    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    top = [(x, y + RR + TH) for x, y in ROLLERS]
    gy = WY - WR - TH + .004
    g0, g1 = (AX[0] + .08, gy), (AX[-1] - .08, gy)
    rs = RS - .006
    pts = arc(SP, rs, tan(SP, rs, top[0], -1) % 360, (tan(SP, rs, g0, 1) + 180) % 360 - 180, 12) + [g0, g1]
    pts += arc(ID, RI + TH, tan(ID, RI + TH, g1, -1) % 360 - 360, tan(ID, RI + TH, top[-1], 1) % 360 - 360, 11)
    for a, b in zip(top[::-1], top[-2::-1]):
        pts += [a] + [(a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f - .05 * f * (1 - f) * 4) for f in (.25, .5, .75)]
    return pts + [top[0]]


def hull(m):
    m.side([(-2.88, .44), (2.55, .44), (2.55, FY), (-2.88, FY)], -HW, HW, "paint", "Lower hull", seam=1)
    m.side([(-3.50, 1.14), (-2.88, .44), (-2.88, FY), (-3.55, FY)], -HW, HW, "paint", "Lower hull")
    m.side([(2.55, .44), (2.72, .50), (2.86, .66), (2.55, FY)], -HW, HW, "paint", "Nose")
    m.side([(2.55, FY), (2.86, .66), (2.95, 1.30), (2.55, GY)], -HW, HW, "paint", "Nose")
    m.side([(2.55, 1.30), (2.95, 1.30), (2.86, 1.41), (2.55, GY)], -HW, HW, "paint", "Nose")
    m.box(.20, 2.55, FY, GY, -HW, HW, "deck3", "Engine compartment", engine=1)
    m.box(-3.45, .20, FY, FY + .015, -HW + .02, HW - .02, "floor", "Floor")
    m.box(-3.73, -3.45, FY, FY + .015, -.47, .47, "floor")
    for s in LR:
        m.hexa([(x, y, s * z) for y in (FY, FY + .015) for x, z in ((-3.45, .46), (-3.73, .46), (-3.45, .76), (-3.45, .75))], "floor")
    for s in LR:
        z = sorted((s * (HW - .02), s * GW))
        m.box(-1.5, 2.82, GY - .012, GY + .012, *z, "guard", "Track guards")
        m.side([(-3.15, SILL(-3.15) - .012), (-1.5, GY - .012), (-1.5, GY + .012), (-3.15, SILL(-3.15) + .012)], *z, "guard")
        m.side([(-3.62, 1.02), (-3.15, SILL(-3.15) - .012), (-3.15, SILL(-3.15) + .012), (-3.64, 1.035)], *sorted((s * 1.03, s * GW)), "guard")
        m.side([(2.82, GY - .012), (3.05, 1.21), (3.065, 1.225), (2.82, GY + .012)], *z, "guard")
        m.box(-1.5, 2.82, GY - .06, GY - .012, *sorted((s * (GW - .012), s * GW)), "guard")
        for x in (2.0, .25, -1.5, -3.0):
            m.box(x, x + .03, SILL(x) + .01, SILL(x) + .035, *sorted((s * 1.02, s * 1.57)), "steel", "Supports of the track guards")
        m.pair([(-3.45, FY), (.20, FY), (.20, GY), (-3.40, SILL(-3.4))], HW - .02, HW, "paint", "Sides of the tub") if s > 0 else None
        # hatches over the brakes, air intakes of the engine deck
        m.box(2.02, 2.42, GY, GY + .02, *sorted((s * .38, s * .80)), "paint", "Hatches over the brakes")
        m.rod((2.10, GY + .03, s * .36), (2.34, GY + .03, s * .36), .035, "steel", "Hinges", h=.03)
        m.box(.42, .95, GY, GY + .02, *sorted((s * .14, s * .80)), "grille", "Hatches of the engine deck")
        m.side([(2.86, .68), (3.02, .74), (3.03, .88), (2.90, .94)], *sorted((s * .76, s * .84)), "cast", "Towing eyes")
        m.rod((2.99, .81, s * .72), (2.99, .81, s * .89), .05, "steel")
        m.cyl((SP[0], SP[1], s * .94), (SP[0], SP[1], s * 1.05), .36, .33, 10, "cast", "Final drives")
        m.cyl((ID[0], ID[1], s * .94), (ID[0], ID[1], s * 1.10), .15, .11, 8, "cast", "Track tensioners")
        for i, x in enumerate(AX):  # torsion bars with their arms
            m.rod((x + (.22 if i < 7 else -.22), .60, s * .98), (x, WY, s * .98), .09, "cast", "Swing arms", h=.13)
            m.rod((x, WY, s * .96), (x, WY, s * (1.50 if i % 2 == 0 else 1.42)), .09, "dark", "Axles")
        for x in (1.84, -1.74):
            m.rod((x + .05, .74, s * .98), (x + .05, .92, s * .98), .14, "cast", "Bump stops", h=.07)
    # ---- the driver sits on the left, the same box on the right was empty
    for s, states in ((-1, None), (1, "factory")):
        q = [(1.02, GY, .33), (1.85, GY, .33), (1.79, 1.735, .33), (1.18, 1.735, .33), (1.02, GY, .945), (1.85, GY, .945), (1.79, 1.735, .92), (1.18, 1.735, .92)]
        m.hexa([(x, y, s * z) for x, y, z in q], "paint", "Compartment of the driver" if s < 0 else "Dummy compartment", only=states)
        m.box(1.24, 1.62, 1.73, 1.757, *sorted((s * .41, s * .86)), "hatch", "Hatches of the driver", only=states)
        m.rod((1.32, 1.77, s * .50), (1.32, 1.77, s * .70), .03, "steel", "Handles", only=states)
        m.side([(1.82, 1.50), (1.90, 1.50), (1.89, 1.60), (1.80, 1.60)], *sorted((s * .38, s * .88)), "visor", "Visors", only=states)
        m.side([(1.80, 1.585), (1.95, 1.56), (1.93, 1.595), (1.79, 1.64)], *sorted((s * .36, s * .90)), "visor", only=states)
        m.box(1.36, 1.64, 1.53, 1.64, *sorted((s * .92, s * .965)), "visor", "Visors", only=states)
    # lights
    for s in LR:
        m.rod((2.50, GY, s * 1.24), (2.50, 1.52, s * 1.24), .04, "paint", "Headlights", only="factory")
        m.cyl((2.41, 1.585, s * 1.24), (2.48, 1.585, s * 1.24), .05, .088, 8, "lamp", only="factory")
        m.cyl((2.48, 1.585, s * 1.24), (2.58, 1.585, s * 1.24), .088, .088, 8, "lamp", lens=1, only="factory")
        m.rod((2.44, GY, s * 1.20), (2.44, 1.49, s * 1.20), .035, "paint", "Armoured headlights", only="front")
        m.box(2.37, 2.49, 1.475, 1.585, s * 1.20 - .055, s * 1.20 + .055, "paint", only="front")
        m.cyl((2.49, 1.53, s * 1.20), (2.53, 1.53, s * 1.20), .044, .044, 6, "lamp", lens=1, only="front")
    m.rod((2.46, GY, -1.04), (2.46, 1.54, -1.04), .03, "paint", "Notek light")
    m.hexa([(2.36, 1.54, -1.12), (2.60, 1.53, -1.10), (2.54, 1.62, -1.08), (2.38, 1.63, -1.09), (2.36, 1.54, -.96), (2.60, 1.53, -.98), (2.54, 1.62, -1.0), (2.38, 1.63, -.99)], "notek")
    m.cyl((2.44, 1.50, 1.05), (2.56, 1.50, 1.05), .03, .055, 6, "steel", "Horn", only="factory")
    # two rows of spare links on the nose
    for y in (.90, 1.14):
        x = 2.86 + (y - .66) * .14
        spare_links(m, (x, y, 0), (0, 0, 1), (.99, -.14, 0), 9, .20, .165, only="front")


def casemate(m):
    inside, d = (-1.6, 1.9, 0), .020
    zs = lambda y: 1.10 - (y - GY) * .178  # the side plates lean in
    yr = lambda x: 2.67 + (-.05 - x) * .054 if x > -.98 else 2.72 - (-.98 - x) * .198
    p = lambda x, y: (x, y, zs(y))
    both(m, [p(-.98, GY), p(.25, GY), p(-.05, 2.67), p(-.98, 2.72)], d, "armour", "Side plates", inside, riv="t")
    both(m, [p(-3.10, 1.24), p(-.98, 1.24), p(-.98, 2.72), p(-3.20, yr(-3.20))], d, "armour", None, inside, riv="t")
    both(m, [(.25, GY, .45), p(.25, GY), p(-.05, 2.67), (-.05, 2.67, .45)], d, "armour", "Front plates", inside)
    m.plate([(.25, GY, -.45), (.25, GY, .45), (.185, 1.70, .45), (.185, 1.70, -.45)], d, "armour", None, inside)
    for s in LR:  # the sides of the opening, up to the mantlet
        m.side([(.18, 1.66), (.47, 1.66), (.06, 2.60), (-.04, 2.62)], *sorted((s * .452, s * .472)), "armour", "Frame of the gun opening")
    m.hexa([(-.05, 2.62, -.45), (.07, 2.625, -.45), (.06, 2.645, -.45), (-.05, 2.68, -.45), (-.05, 2.62, .45), (.07, 2.625, .45), (.06, 2.645, .45), (-.05, 2.68, .45)], "armour")
    # rear corners are cut, a door in the middle
    both(m, [(-3.10, 1.24, zs(1.24)), (-3.74, 1.18, .46), (-3.48, 2.25, .55), (-3.20, yr(-3.2), zs(2.28))], d, "armour", "Rear plates", inside)
    m.plate([(-3.74, 1.18, -.46), (-3.74, 1.18, .46), (-3.48, 2.25, .55), (-3.48, 2.25, -.55)], d, "armour", None, inside)
    for s in LR:  # ledges below the cut corners
        q = [(-3.10, 1.20, 1.11), (-3.82, 1.20, 1.11), (-3.74, 1.20, .46), (-3.10, 1.20, .94)]
        m.hexa([(x, y, s * z) for x, y, z in q] + [(x, 1.245 + .17 * (z > 1), s * z) for x, _, z in q], "paint", "Ledges at the rear")
    m.plate([(-3.755, 1.18, -.24), (-3.755, 1.18, .24), (-3.60, 1.83, .24), (-3.60, 1.83, -.24)], .018, "door", "Rear door", inside, leaf=1)
    for y in (1.32, 1.68):
        x = -3.77 + (y - 1.18) * .24
        m.rod((x, y - .05, .25), (x, y + .05, .25), .05, "steel", "Hinges of the rear door")
    m.rod((-3.73, 1.44, -.17), (-3.70, 1.58, -.17), .03, "steel", "Handles of the rear door")
    for s in LR:
        m.rod((-3.64, 1.14, s * .17), (-3.90, .48, s * .17), .035, "steel", "Ladder")
    for x, y in ((-3.73, .86), (-3.88, .50)):
        m.box(x - .10, x + .06, y, y + .02, -.19, .19, "steel", "Steps")
    # roof over gunner and commander, open behind
    m.plate([(-.05, 2.67, -.88), (-.05, 2.67, .88), (-.36, yr(-.36), .875), (-.36, yr(-.36), -.875)], d, "armour", "Roof", (-.5, 1, 0), roof=1)
    both(m, [(-.36, yr(-.36), .40), (-.36, yr(-.36), .875), (-.98, 2.72, .87), (-.90, 2.715, .62)], d, "armour", None, (-.5, 1, 0), roof=1)
    for s in LR:
        for a, e in zip((-.98,), (-3.20,)):
            m.rod((a, 2.72, s * .855), (e, yr(e), s * .93), .035, "steel", "Tarpaulin rail", h=.02)
        m.rod((-3.20, yr(-3.2), s * .92), (-3.48, 2.245, s * .54), .035, "steel", h=.02)
        for x in (-1.35, -2.25, -3.02):
            m.rod((x, 1.27, s * (zs(1.27) - .04)), (x, yr(x) - .03, s * (zs(yr(x)) - .04)), .05, "paint", "Ribs", h=.05)
        m.box(-3.05, -.10, FY + .015, 1.25, *sorted((s * (HW - .02), s * 1.10)), "floor", "Floor over the tracks")
    m.cyl((-.50, 2.69, .55), (-.50, 2.715, .55), .17, .17, 10, "hatch", "Hatch in the roof", flat=1)
    for z in (.49, .61):  # scissors telescope and sight
        m.cyl((-.42, 2.05, .55), (-.40, 2.80, z), .032, .032, 6, "gun", "Scissors telescope")
        m.box(-.45, -.34, 2.79, 2.87, z - .042, z + .042, "periscope", front=1)
    # spare links beside the gun
    for s in LR:
        spare_links(m, (.10, 2.20, s * .675), (-.237, .97, 0), (.97, .237, 0), 5, .40, .165, only="front")
    # rolled tarpaulin around the rear
    q = [(-3.28, 2.10, -1.09), (-3.72, 2.13, -.54), (-3.76, 2.13, .54), (-3.28, 2.10, 1.09)]
    for a, e in zip(q, q[1:]):
        m.cyl(a, e, .125, .125, 8, "canvas", "Rolled tarpaulin", flat=1)
    for z in (-.55, .55):
        m.rod((-3.74, 1.99, z), (-3.74, 2.27, z), .28, "leather", "Straps", h=.04)


def outfit(m):
    """What lies on the track guards and at the rear."""
    m.cyl((-3.56, .90, -.62), (-3.56, .90, .62), .135, .135, 10, "exhaust", "Silencer", flat=1)
    m.rod((-3.54, .98, .36), (-3.42, 1.16, .44), .09, "exhaust")
    for z in (-.44, .44):
        m.rod((-3.56, .75, z), (-3.56, 1.05, z), .29, "steel", "Brackets of the silencer", h=.03)
    for s in LR:
        m.cyl((-3.30, .88, s * .78), (-3.48, .88, s * .78), .07, .07, 6, "cast", "Towing eyes")
        m.box(.46, .85, GY, 1.535, *sorted((s * .99, s * 1.51)), "toolbox", "Tool lockers")
        m.rod((.655, 1.50, s * 1.525), (.655, 1.42, s * 1.525), .05, "steel", "Catches")
    # cleaning rods in tubes on the right
    for z in (1.18, 1.25, 1.32):
        m.cyl((-1.35, 1.475, z), (-.20, 1.475, z), .032, .032, 6, "rodcase", "Cleaning rods")
        m.rod((-2.58, SILL(-2.58) + .045, z), (-1.42, SILL(-1.42) + .045, z), .055, "rodcase")
    for x in (-.45, -1.15, -1.75, -2.40):
        m.rod((x, SILL(x) + .055, 1.14), (x, SILL(x) + .055, 1.36), .03, "steel", "Straps of the cleaning rods", h=.085)
    # tools on the left
    m.rod((-.95, 1.455, -1.22), (-.28, 1.455, -1.22), .035, "wood", "Axe")
    m.box(-.34, -.22, 1.435, 1.475, -1.34, -1.20, "steel")
    m.rod((-1.28, 1.455, -1.34), (-.42, 1.455, -1.34), .04, "steel", "Crowbar")
    m.rod((-1.25, 1.455, -1.48), (-.25, 1.455, -1.48), .035, "steel", "Track tool")
    m.cyl((-1.25, 1.435, -1.48), (-1.25, 1.475, -1.48), .06, .06, 6, "steel", flat=1)
    m.rod((-2.55, SILL(-2.55) + .035, -1.40), (-1.62, SILL(-1.62) + .035, -1.40), .035, "wood", "Shovel")
    m.hexa([(-2.90, SILL(-2.9) + .02, -1.50), (-2.55, SILL(-2.55) + .02, -1.50), (-2.55, SILL(-2.55) + .045, -1.50), (-2.90, SILL(-2.9) + .045, -1.50),
            (-2.90, SILL(-2.9) + .02, -1.30), (-2.55, SILL(-2.55) + .02, -1.30), (-2.55, SILL(-2.55) + .045, -1.30), (-2.90, SILL(-2.9) + .045, -1.30)], "steel")
    m.cyl((-2.72, 1.37, -1.19), (-2.34, 1.40, -1.19), .055, .055, 6, "extinguisher", "Fire extinguisher")
    for y, z in ((2.35, .955), (2.20, .985)):  # towing cable hung on the left side
        m.rod((-2.95, y - .33, -z - .085), (-.55, y, -z - .02), .045, "cable", "Towing cable")
    m.rod((-2.95, 2.02, -1.04), (-2.95, 1.87, -1.07), .045, "cable")
    m.rod((-.55, 2.20, -1.0), (-.38, 2.17, -1.01), .07, "steel", "Eyes of the towing cable", h=.035)
    m.rod((-.55, 2.35, -.975), (-.38, 2.33, -.98), .07, "steel", h=.035)
    # jack upright at the rear right, block, smoke candles of the first state
    m.box(-4.06, -3.86, 1.22, 1.50, .55, 1.06, "paint", "Rack of the smoke candles", only="factory")
    for i in range(5):
        m.rod((-3.96, 1.14, .60 + .10 * i), (-3.96, 1.22, .60 + .10 * i), .07, "smoke", "Smoke candles", only="factory")
    m.box(-3.88, -3.72, 1.26, 1.42, .60, 1.0, "steel", "Holder of the smoke candles", only="factory")
    m.box(-3.05, -2.72, SILL(-2.9) + .01, SILL(-2.9) + .13, 1.14, 1.40, "block", "Jack block")
    m.box(-.15, -.02, GY + .01, GY + .17, 1.20, 1.36, "steel", "Jack")
    m.rod((-.02, 1.50, 1.28), (.24, 1.50, 1.28), .12, "tool")
    m.rod((.24, 1.50, 1.28), (.40, 1.50, 1.28), .15, "steel")
    # stowage of the front: boxes where the dummy had been and on the guards, two cans
    m.box(1.05, 1.75, GY, 1.66, .36, .92, "toolbox", "Stowage box", only="front")
    m.box(1.04, 1.76, 1.66, 1.69, .35, .93, "toolbox", only="front")
    for z in (.50, .78):
        m.rod((1.03, 1.55, z), (1.77, 1.55, z), .05, "leather", "Straps", h=.02, only="front")
    m.cyl((-.28, 2.50, .935), (-.28, 2.66, .915), .045, .03, 6, "cast", "Aerial")
    m.rod((-.28, 2.66, .915), (-.28, 4.25, .915), .02, "rod")


def inside(m):
    # eight armour-piercing rounds stand on the left, seven high-explosive ones on the right
    for s, n in ((-1, 8), (1, 7)):
        for i in range(n):
            x = -3.05 + .205 * i
            m.cyl((x, FY + .02, s * .84), (x, 1.90, s * .84), .088, .084, 8, "case", "Rounds of 12.8 cm")
            m.cyl((x, 1.90, s * .84), (x, 2.03, s * .84), .064, .062, 8, "shell")
            m.cyl((x, 2.03, s * .84), (x, 2.20, s * .84), .060, .016, 8, "shell", tip=1)
        x1 = -3.05 + .205 * (n - 1) + .12
        for y in (1.36, 1.82):
            m.rod((-3.16, y, s * .735), (x1, y, s * .735), .025, "steel", "Racks of the rounds", h=.07)
        m.rod((x1, FY, s * .735), (x1, 1.86, s * .735), .04, "steel")
    for i in range(7):  # slats of the floor
        z = -.54 + .18 * i
        m.box(-3.30, -1.15, FY + .015, FY + .04, z - .065, z + .065, "floor", "Slatted floor")
    wireless(m, -.98, -.60, 1.72, 1.94, .74, .98, -1)
    wireless(m, -.55, -.22, 1.72, 1.92, .74, .98, -1)
    m.box(-1.02, -.18, 1.695, 1.72, .70, 1.02, "steel", "Shelf of the radio set")
    seat(m, (-.95, 1.70, -.66), floor=FY + .015, note="Gunner's seat")
    seat(m, (-.95, 2.15, .58), floor=FY + .015)
    bin_(m, -.62, -.18, FY + .02, 1.50, .56, .90, "Box for the magazines")
    m.cyl((-3.30, 1.30, .70), (-3.30, 1.62, .70), .05, .05, 6, "extinguisher", "Fire extinguisher")
    for z in (.36, .46):
        m.rod((-3.56, 1.55, z), (-3.48, 1.90, z), .035, "wood", "Machine pistols")


def build(kind="sturer_emil"):
    t = Model(units=16., ground=-10.)
    m = Mount(t, (0, 0, 0))
    hull(m)
    casemate(m)
    outfit(m)
    inside(m)
    for z in (-1.50, -1.28):  # two cans of 20 l on the left guard
        before = len(t.sections["bodyModel"])
        can(m, (1.20, GY + .01, z + .03))
        for p in t.sections["bodyModel"][before:]:
            p.only = "front"
    gun = Mount(t, GUN)
    heavy_guns.k40_mount(gun)
    heavy_guns.k40_cradle(gun)
    heavy_guns.k40_barrel(gun)
    for s, name in ((1, "rightTrackWheelModels"), (-1, "leftTrackWheelModels")):
        t.section(name)
        wheels(t, s)
    link(t)
    path = track()
    return SimpleNamespace(kind=kind, tank=t, units=t.U, parts=t.parts(), path=path, links=lambda: t.links(path, PITCH, TZ), trunnion=GUN, mg=None, bow=None,
                           bore=gun.p(heavy_guns.K40["muzzle"], 0), gunscale=1.)


if __name__ == "__main__":
    v = build()
    print("muzzle", v.bore.round(3))
    v.tank.report(ignore=("rod",))
    print("links per side", round(len(v.links()) / 3 / 2, 1))
