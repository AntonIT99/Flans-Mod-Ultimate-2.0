"""Battleship Bismarck as she left for the Atlantic in May 1941.

Metres: x forward from the middle of the ship, y up from the waterline, z to starboard. Published: 250.5 m long, 36 m wide, draught 9.3 m at standard displacement.
The hull is lofted from a table of stations, each with its half breadth at the heights ROWS. All guns are built looking forward, REST turns them.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))
import vehicle_kit as kit  # noqa: E402
from ship_kit import LR, Ship  # noqa: E402

kit.PIXELS = 1  # docs/vehicle-norms.md, ships above 130 m

ship = Ship()

ROWS = (-9., -7., -5., -3., 0., 3.)  # and the deck
# x: keel, deck, half breadth at ROWS and at the deck
HULL = {
    -115.6: (3.6, 7.50, 0, 0, 0, 0, 0, .10, .90), -114.0: (1.87, 7.50, 0, 0, 0, 0, 0, 1.2, 2.40), -110.0: (-1.17, 7.45, 0, 0, 0, 0, 1.76, 3.4, 4.20), -106.0: (-2.32, 7.42, 0, 0, 0, 0, 3.69, 4.95, 5.65),
    -101.0: (-2.95, 7.38, 0, 0, 0, .10, 5.32, 6.5, 6.97), -96.0: (-3.9, 7.27, 0, 0, 0, 2.57, 6.67, 7.7, 8.04), -90.0: (-6.0, 7.15, 0, 0, 1.84, 5.09, 8.12, 8.86, 9.21), -84.0: (-7.6, 7.05, 0, .9, 3.9, 6.94, 9.39, 9.98, 10.15),
    -76.0: (-9.0, 6.90, 0, 3.6, 6.37, 9.07, 10.84, 11.36, 11.46), -68.0: (-9.3, 6.70, 1.34, 5.9, 8.58, 10.85, 12.10, 12.6, 12.70), -60.0: (-9.3, 6.62, 2.51, 7.42, 10.42, 12.23, 13.20, 13.55, 13.75), -50.0: (-9.3, 6.50, 5.04, 9.94, 12.36, 13.65, 14.43, 14.75, 14.92),
    -40.0: (-9.3, 6.40, 8.14, 12.08, 13.94, 14.93, 15.54, 15.77, 15.86), -28.0: (-9.3, 6.35, 11.2, 14.3, 15.6, 16.25, 16.63, 16.75, 16.80), -14.0: (-9.3, 6.25, 13.4, 16.1, 17.1, 17.5, 17.6, 17.68, 17.50), 2.0: (-9.3, 6.18, 14.7, 17.15, 17.78, 17.96, 18.0, 18.0, 17.74),
    16.0: (-9.3, 6.08, 14.6, 16.9, 17.5, 17.72, 17.8, 17.8, 17.5), 30.0: (-9.3, 6.02, 13.3, 16.0, 16.63, 16.94, 17.09, 17.0, 16.80), 40.0: (-9.3, 5.95, 12.2, 14.7, 15.55, 15.97, 16.25, 16.3, 16.10), 50.0: (-9.3, 5.88, 10.5, 13.11, 14.09, 14.65, 15.09, 15.33, 15.40),
    60.0: (-9.3, 5.82, 8.6, 11.23, 12.33, 13.04, 13.66, 14.06, 14.42), 70.0: (-9.3, 5.86, 6.5, 9.09, 10.26, 11.01, 11.78, 12.42, 13.20), 80.0: (-9.3, 5.95, 4.6, 6.95, 8.08, 8.78, 9.52, 10.4, 11.90), 90.0: (-9.3, 6.08, 3.2, 5.05, 6.02, 6.51, 7.14, 8.2, 10.45),
    100.0: (-9.3, 6.28, 2.05, 3.23, 3.65, 3.89, 4.50, 6.0, 8.45), 108.0: (-9.3, 6.52, 1.65, 2.33, 2.40, 2.42, 2.81, 4.3, 7.12), 116.0: (-9.3, 6.85, 1.6, 1.79, 1.51, 1.40, 1.57, 2.75, 5.42), 122.0: (-9.3, 7.15, 1.35, 1.29, .93, .74, .74, 1.65, 3.95),
    126.0: (-9.1, 7.42, .5, .74, .51, .42, .47, 1.03, 3.10), 129.0: (.1, 7.66, 0, 0, 0, 0, 0, .62, 2.38), 131.4: (4.1, 7.90, 0, 0, 0, 0, 0, 0, 1.70), 134.3: (6.7, 8.15, 0, 0, 0, 0, 0, 0, .40)}
XS = sorted(HULL)


def deck(x):
    return float(np.interp(x, XS, [HULL[k][1] for k in XS]))


def half(x):
    return float(np.interp(x, XS, [HULL[k][-1] for k in XS]))


def arc(cx, cz, r, a, b, n):
    """Points (x, half breadth) on a circle, from angle a to b in degrees, counted from ahead to the side."""
    return [(cx + r * np.cos(t), cz + r * np.sin(t)) for t in np.radians(np.linspace(a, b, n))]


def oval(x0, x1, w, n=3, back=None, front=None):
    """Outline with straight sides and round ends, with n points per end."""
    b, f = back or w, front or w
    t = np.radians(np.linspace(0, 90, n))
    return [(x0 + b - b * np.cos(k), max(.01, w * np.sin(k))) for k in t] + [(x1 - f + f * np.cos(k), max(.01, w * np.sin(k))) for k in t[::-1]]


# ------------------------------------------------------------------ outlines of the storeys
AFT1 = [(-55.0, 1.0), (-54.0, 3.6), (-51.0, 7.6), (-46.3, 10.0), (-21.0, 12.3), (-19.6, 10.2), (-17.6, 8.8), (-15.6, 8.4), (-13.4, 8.9), (-11.4, 10.6), (-10.4, 13.5), (.3, 13.5)]
FORE1 = [(1.7, 10.9), (6.7, 10.9), (8.5, 14.0), (13.4, 14.0), (14.8, 11.9), (16.5, 10.2), (18.4, 9.8), (20.4, 10.3), (22.7, 12.6), (28.5, 12.6), (32.9, 10.2), (34.0, 7.3), (35.8, 4.9), (38.4, 4.0), (41.0, 4.9), (43.3, 7.7), (55.5, 6.5)]
AFT2 = [(-39.0, 4.1), (-35.6, 8.3), (-26.4, 8.3), (-24.9, 6.6), (-22.1, 6.1), (-22.0, 4.9), (-15.9, 4.9), (-15.8, 6.3), (-6.3, 6.3)]
AFT3 = [(-34.0, 2.9), (-32.7, 3.9), (-19.0, 3.9), (-18.9, 4.8), (-15.6, 4.8)]

FORE2 = [(9.4, 8.2), (20.8, 8.2), (20.9, 7.6), (24.5, 7.6), (26.5, 7.05), (33.0, 7.05), (34.4, 6.3), (36.0, 4.9), (38.4, 4.0), (40.8, 4.9), (42.4, 6.6), (43.3, 7.6), (45.2, 7.6), (51.6, 3.0)]
FORE3 = [(20.8, 7.6), (24.5, 7.6), (26.5, 7.05), (33.4, 7.05), (33.5, 7.55), (45.2, 7.55), (51.5, 2.95)]
FORE4 = [(20.8, 4.1), (27.2, 4.1), (27.3, 6.8), (32.5, 6.8), (41.6, 5.3), (43.2, 5.0), (44.3, 2.9)]


# ------------------------------------------------------------------ hull
def hull():
    rows = {}
    for x in XS:
        bottom, top, *w = HULL[x]
        rows[x] = [(bottom, 0.)] + [(min(max(y, bottom), top), v) for y, v in zip((*ROWS, top), w)]
    for x0, x1 in zip(XS, XS[1:]):
        a, b = rows[x0], rows[x1]
        for k in range(1, len(a) - 1):
            if max(a[k + 1][0] - a[k][0], b[k + 1][0] - b[k][0]) > .02:
                ship.sides(x0, x1, (a[k], b[k]), (a[k + 1], b[k + 1]), "hull", "Hull, from the keel to the deck")
        (ya, wa), (yb, wb) = a[1], b[1]
        if max(wa, wb) > .3:
            q = [(x0, ya, -wa), (x1, yb, -wb), (x1, yb, wb), (x0, ya, wa)]
            p = ship.corners([(x, y - .25, z * .9) for x, y, z in q] + q, "hull")
            p.hide = frozenset(("back" if p.P[:4, 1].mean() < p.P[4:, 1].mean() else "front", "top", "bottom", "left", "right"))
            ship.fineness = .5
            ship.add(p, "Bottom of the hull")
            ship.fineness = 1
        if x0 > -115:
            ship.fence([(x0, a[-1][0] + .08, a[-1][1] - .12), (x1, b[-1][0] + .08, b[-1][1] - .12)], note="Railings of the deck")
    for under in (AFT1, FORE1):  # the two halves of the deck, without what lies below the superstructure
        ship.deck([(x, half(x)) for x in XS if (x <= 2) == (under is AFT1) or x == 2], lambda x: deck(x) + .08, "planks", "Teak deck", t=.08, under=under)
    ship.side([(125.0, -9.3), (126.6, -9.0), (126.9, 0.), (125.0, 0.)], -.28, .28, "hull", "Stem")
    ship.side([(125.0, 0.), (126.9, 0.), (130.2, 4.2), (126.0, 4.2)], -.25, .25, "hull")
    ship.box(133.9, 134.4, 6.6, 8.2, -.38, .38, "hull")
    for s in LR:
        for x0, x1, z0, z1 in ((-20., 0., 14.9, 15.9), (0., 32., 15.9, 14.6)):
            ship.hexa([(x0, -8.3, s * (z0 - .3)), (x1, -8.3, s * (z1 - .3)), (x1, -9.0, s * (z1 + .8)), (x0, -9.0, s * (z0 + .8)), (x0, -8.1, s * (z0 - .1)), (x1, -8.1, s * (z1 - .1)),
                       (x1, -8.8, s * (z1 + 1.)), (x0, -8.8, s * (z0 + 1.))], "hull", "Bilge keels")


def stern():
    for s in LR:
        ship.side([(-104.9, -6.8), (-99.6, -6.8), (-99.3, -2.3), (-105.9, -2.3)], s * 2.35 - .28, s * 2.35 + .28, "hull", "Two rudders beside each other")
        ship.cyl((-72.0, -6.2, s * 5.2), (-91.0, -6.45, s * 6.15), .45, .40, 6, "hull", "Propeller shafts")
        ship.rod((-88.5, -3.0, s * 5.2), (-88.5, -6.4, s * 6.1), .35, "hull", h=1.3)
    ship.side([(-96.5, -7.6), (-84.0, -8.6), (-84.0, -6.4), (-96.5, -5.9)], -.5, .5, "hull", "Shaft of the middle propeller")
    for x, y, z, in ((-91.6, -6.45, -6.15), (-91.6, -6.45, 6.15), (-98.2, -6.75, 0.)):
        ship.cyl((x - 1.1, y, z), (x + .9, y, z), .18, .50, 6, "bronze", "Propellers of 4.70 m")
        for a in np.radians((90, 210, 330)):
            tip = np.array((0, np.sin(a), np.cos(a)))
            side = np.cross(tip, (1, 0, 0)) + (.55, 0, 0)
            ship.rod(np.array((x, y, z)) + tip * .35, np.array((x, y, z)) + tip * 2.3, 1.5, "bronze", up=np.cross(tip, side), h=.14)


def fore_and_aft_deck():
    for x0, x1, w0, w1 in ((95.0, 88.2, 1.2, 9.4),):
        for s in LR:
            ship.hexa([(x0, deck(x0), s * w0 * 0), (x1, deck(x1), s * w1), (x1, deck(x1) + 1.05, s * w1), (x0 + .25, deck(x0) + 1.25, 0), (x0 - .15, deck(x0), 0), (x1 - .15, deck(x1), s * w1),
                       (x1 - .15, deck(x1) + 1.05, s * w1), (x0 + .10, deck(x0) + 1.25, 0)], "grey", "Breakwater")
    for s in LR:
        ship.cyl((101.5, deck(101) + .05, s * 2.7), (101.5, deck(101) + .95, s * 2.7), .75, .55, 8, "dark", "Capstans")
        ship.rod((102.3, deck(102) + .16, s * 2.6), (121.5, deck(121) + .16, s * 1.9), .34, "dark", "Anchor chains", h=.2)
        ship.cyl((122.0, deck(122) + .05, s * 1.9), (122.0, deck(122) + .4, s * 1.9), .55, .45, 8, "dark", "Hawseholes")
        ship.box(119.6, 121.4, 4.6, 6.2, s * 2.62 - .22 + s * .55, s * 2.62 + .22 + s * .55, "dark", "Bow anchors")
        ship.box(119.0, 122.0, 4.0, 4.6, s * 2.45 - .25 + s * .45, s * 2.45 + .25 + s * .45, "dark")
        for x in (112, 86, 74, 46, 24, -36, -62, -80, -97, -108):
            for k in (-.55, .55):
                ship.cyl((x + k, deck(x) + .05, s * (half(x) - .9)), (x + k, deck(x) + .6, s * (half(x) - .9)), .22, .22, 4, "dark", "Bollards")
        for x, z in ((105, 5.0), (72, 9.0), (-58, 9.9), (-83, 6.5)):
            ship.cyl((x, deck(x) + .05, s * z), (x, deck(x) + .75, s * z), .35, .35, 6, "grey", "Ventilators")
            ship.cyl((x, deck(x) + .75, s * z), (x, deck(x) + 1.0, s * z), .55, .45, 6, "grey")
    ship.box(-93.8, -87.3, 7.1, 7.75, -3.2, 3.2, "grey", "Skylight on the quarterdeck")
    for x in (106.5, 98.2, 88.0, -78.5, -84.5, -100.0):
        ship.box(x, x + 1.5, deck(x), deck(x) + .35, -.7, .7, "grey", "Hatches")
    ship.rod((133.6, 8.1, 0), (133.9, 12.3, 0), .12, "grey", "Jack and ensign staffs")
    ship.rod((-114.6, 7.5, 0), (-118.0, 15.2, 0), .16, "grey")


# ------------------------------------------------------------------ superstructure, storey by storey
def superstructure_aft():
    ship.house(AFT1, 6.3, 8.62, "wall", "Lower storey aft", under=AFT2)
    ship.house(AFT2, 8.68, 11.38, "wall", "Second storey aft", under=AFT3)
    ship.house(AFT3, 11.44, 13.84, "wall", "Third storey aft")
    ship.house(oval(-32.2, -25.4, 2.3, 3, 1.2, 1.6), 13.9, 16.4, "armour", "Aft command post")
    for x, z in ((-23.6, 9.8), (-7.3, 11.2)):
        for s in LR:
            ship.cyl((x, 8.4, s * z), (x, 8.66, s * z), 3.25, 3.25, 10, "roof", "Round platforms of the 10.5 cm guns")
    for s in LR:
        ship.ring(-27.5, s * 6.8, 2.0, 11.44, 12.5, 8, "wall", "Gun tubs of the 3.7 cm guns aft")
        ship.ring(-39.7, s * 6.6, 1.9, 8.7, 9.75, 8, "wall", "Gun tubs of the 3.7 cm guns aft", roof="roof")
    ship.fence([(-54.0, 8.7, 3.4), (-51.0, 8.7, 7.5), (-46.3, 8.7, 9.9), (-26.6, 8.7, 11.7)], note="Railings of the superstructure")
    ship.fence([(-34.9, 11.46, 8.2), (-30.0, 11.46, 8.2)], note="Railings of the superstructure")
    ship.fence([(-25.2, 11.46, 6.7), (-22.1, 11.46, 6.0)], note="Railings of the superstructure")
    ship.fence([(-32.7, 13.9, 3.8), (-25.5, 13.9, 3.8), (-19.1, 13.9, 3.8)], note="Railings of the superstructure")
    for x, top, r in ((-38.0, 14.2, 1.3), (-17.5, 18.6, 1.75)):
        ship.cyl((x, 8.7 if x < -30 else 11.4, 0), (x, top, 0), r, r, 10, "wall", "Posts of the aft directors for the anti-aircraft guns")
        ship.cyl((x, top, 0), (x, top + 1.25, 0), 2.2, 2.25, 10, "wall")
        ship.cyl((x, top + 1.25, 0), (x, top + 1.9, 0), .55, .45, 6, "grey", "Rangefinders of 3 m")
        ship.rod((x, top + 1.65, -1.6), (x, top + 1.65, 1.6), .34, "grey")
    ship.box(-19.2, -15.9, 13.9, 16.2, -4.3, 4.3, "wall", "Searchlight platform aft")
    ship.fence([(-19.2, 16.2, 4.2), (-15.9, 16.2, 4.2)], note="Railings of the superstructure")
    for s in LR:
        searchlight(-17.5, 16.2, s * 3.5)
    for s in LR:
        for k in range(3):
            ship.box(-35.5 + 1.9 * k + 4.2, -34.0 + 1.9 * k + 4.2, 13.95, 14.75, s * 3.0 - .45, s * 3.0 + .45, "raft", "Life rafts")


def searchlight(x, y, z):
    ship.box(x - .25, x + .25, y, y + .7, z - .75, z + .75, "grey", "Searchlights of 1.5 m")
    ship.cyl((x, y + 1.35, z - np.sign(z) * .55), (x, y + 1.35, z + np.sign(z) * .55), .80, .80, 8, "light")


def funnel():
    ship.house([(3.0, .8), (3.6, 2.0), (5.5, 2.9), (17.0, 2.8), (19.4, 2.0), (20.6, 1.0)], 8.7, 13.2, "wall", "Foot of the funnel", roof=None)
    low = [(3.0, .7), (3.8, 2.0), (5.5, 2.85), (11.6, 2.8), (17.4, 2.0), (20.2, .7)]
    mid = [(3.0, .7), (3.8, 2.0), (5.5, 2.85), (11.4, 2.85), (13.1, 2.0), (13.8, .7)]
    ship.house(low, 13.2, 17.4, "wall", roof=None, top=mid)
    ship.house(mid, 17.4, 23.3, "funnel", "Funnel", roof=None)
    wide = [(2.8, .7), (3.6, 2.15), (5.4, 3.05), (11.5, 3.05), (13.3, 2.15), (14.0, .7)]
    ship.house(wide, 23.3, 23.9, "funnel", "Collar below the cap", over=0., roof="soot")
    cap = [(3.9, .7), (4.5, 1.6), (5.8, 2.35), (11.3, 2.35), (12.7, 1.6), (13.2, .7)]
    y = [23.95 + (x - 3.9) / 9.3 * 2.9 for x, _ in cap]
    for (x0, w0), (x1, w1), a, b in zip(cap, cap[1:], y, y[1:]):
        p = ship.corners([(x, h, s * w) for s in LR for x, h, w in ((x0, 23.9, w0), (x1, 23.9, w1), (x1, b, w1), (x0, a, w0))], "soot")
        p.hide, p.d = frozenset(("top", "bottom", "left", "right")), 1
        ship.add(p, "Cap of the funnel, cut slanting")
        ship.plate([(x0, a, -w0), (x1, b, -w1), (x1, b, w1), (x0, a, w0)], .05, "soot")
    ship.hexa([(13.15, 23.9, -.7), (13.15, 23.9, .7), (13.15, y[-1], .7), (13.15, y[-1], -.7), (13.25, 23.9, -.7), (13.25, 23.9, .7), (13.25, y[-1], .7), (13.25, y[-1], -.7)], "soot")
    gallery = [(.7, 3.2), (2.2, 5.3), (7.6, 5.3), (8.6, 2.8)]
    ship.deck(gallery, 18.6, "roof", "Searchlight platform round the funnel", t=.25)
    ship.wall(gallery[:3], 18.55, 19.5, "wall", "Searchlight platform round the funnel")
    ship.rod((.72, 19.05, -3.2), (.72, 19.05, 3.2), .08, "wall", h=.95)
    for s in LR:
        searchlight(2.6, 18.6, s * 4.0)
        for x in (2.6, 6.8):
            ship.rod((x + .6, 15.6, s * 2.6), (x, 18.4, s * 5.0), .22, "grey", "Struts")
        ship.cyl((10.9, 18.2, s * 4.0), (10.9, 20.9, s * 4.0), 2.35, 2.35, 10, "wall", "Searchlight hangars on the funnel")
        ship.cyl((10.9, 20.9, s * 4.0), (10.9, 22.1, s * 4.0), 2.35, 1.75, 10, "wall")
        ship.cyl((10.9, 22.1, s * 4.0), (10.9, 22.8, s * 4.0), 1.75, .60, 10, "wall")
        ship.cyl((10.9, 16.9, s * 3.6), (10.9, 18.2, s * 4.0), .9, 2.35, 10, "wall")
        ship.rod((3.0, 9.0, s * 1.3), (3.0, 23.2, s * 1.3), .28, "funnel", "Steam pipes")


def superstructure_fore():
    ship.house(FORE1, 6.05, 8.62, "wall", "Lower storey forward", under=FORE2)
    ship.house(FORE2, 8.68, 10.9, "wall", "Second storey forward", under=FORE3)
    for s in LR:
        ship.box(9.4, 20.8, 10.96, 13.0, s * 5.2 - 2.0, s * 5.2 + 2.0, "wall", "Aircraft hangars beside the funnel")
    ship.house(FORE3, 10.9, 13.4, "wall", "Third storey forward", under=FORE4)
    ship.wall([(45.2, 7.5), (51.45, 2.9)], 13.4, 14.1, "wall", "Bulwark")
    ship.hexa([(51.4, 13.4, -2.9), (51.4, 13.4, 2.9), (51.4, 14.1, 2.9), (51.4, 14.1, -2.9), (51.5, 13.4, -2.9), (51.5, 13.4, 2.9), (51.5, 14.1, 2.9), (51.5, 14.1, -2.9)], "wall")
    ship.house(FORE4, 13.46, 14.9, "wall", "Fourth storey forward", roof=None)
    ship.house([(20.8, 4.1), (27.2, 4.1), (27.3, 6.8), (32.5, 6.8), (36.6, 6.1)], 14.9, 16.6, "wall")
    ship.house([(36.6, 6.1), (41.8, 5.25), (42.2, 6.1), (43.3, 5.8), (44.3, 2.9)], 14.9, 17.1, "bridge", "Navigation bridge", over=.3)
    for s in LR:
        ship.box(42.9, 44.0, 13.5, 14.6, s * 9.7 - 4.7, s * 9.7 + 4.7, "wall", "Bridge wings")
        ship.rod((43.4, 11.2, s * 7.6), (43.4, 13.5, s * 11.5), .22, "grey", "Struts")
    ship.house(oval(33.5, 42.8, 3.05, 3, 1.8, 2.2), 16.66, 18.9, "armour", "Forward command post, walls of 350 mm", over=0.)
    ship.house([(20.8, 3.45), (31.0, 3.45)], 16.66, 19.3, "wall", "House below the tower mast")
    for s in LR:
        for x, z, r in ((10.3, 12.3, 3.1), (28.2, 10.55, 3.1)):
            ship.cyl((x, 8.4, s * z), (x, 8.66, s * z), r, r, 10, "roof", "Round platforms of the 10.5 cm guns")
        ship.cyl((25.4, 10.9, s * 6.9), (25.4, 16.0, s * 6.9), 1.72, 1.72, 10, "wall", "Spherical directors for the anti-aircraft guns")
        ship.cyl((25.4, 16.0, s * 6.9), (25.4, 16.8, s * 6.9), 1.72, 2.1, 10, "wall")
        ship.cyl((25.4, 16.8, s * 6.9), (25.4, 18.1, s * 6.9), 2.1, 2.1, 10, "grey")
        ship.cyl((25.4, 18.1, s * 6.9), (25.4, 19.1, s * 6.9), 2.1, 1.4, 10, "grey")
        ship.cyl((25.4, 19.1, s * 6.9), (25.4, 19.5, s * 6.9), 1.4, .4, 10, "grey")
        ship.rod((25.4, 18.3, s * 6.9 - 2.5), (25.4, 18.3, s * 6.9 + 2.5), .5, "grey", "Their rangefinders of 4 m")
        ship.ring(52.1, s * 5.55, 1.7, 8.7, 9.7, 8, "wall", "Gun tubs of the 3.7 cm guns forward")
        ship.ring(28.9, s * 2.32, 1.15, 19.36, 20.0, 6, "wall", "Gun tubs of the 3.7 cm guns on the house")
    ship.fence([(20.9, 13.46, 7.5), (26.4, 13.46, 7.0), (33.4, 13.46, 7.0), (41.5, 13.46, 7.4), (45.2, 13.46, 7.5)], note="Railings of the superstructure")
    ship.fence([(8.6, 8.7, 13.9), (1.8, 8.7, 10.8)], note="Railings of the superstructure")
    ship.fence([(43.4, 8.7, 7.6), (50.5, 8.7, 6.9)], note="Railings of the superstructure")
    for k in range(4):
        for s in LR:
            ship.box(35.0 + 2.0 * k, 36.6 + 2.0 * k, 11.3, 12.8, s * 7.75 - .2, s * 7.75 + .2, "raft", "Life rafts")


def tower():
    """Tower mast with its bridges, foretop and rangefinder."""
    core = oval(21.1, 27.1, 1.8, 3)
    ship.house(core, 19.36, 30.2, "tower", "Tower mast", roof=None)
    admiral = [(18.7, 2.4), (19.5, 3.5), (23.5, 3.5), (24.8, 3.0), (28.2, 3.0), (28.5, 1.5)]
    ship.deck(admiral, 21.45, "roof", "Admiral's bridge", t=.25)
    ship.wall(admiral, 21.3, 22.75, "wall", "Admiral's bridge")
    for x, w in ((18.72, 2.4), (28.45, 1.5)):
        ship.box(x - .04, x + .04, 21.3, 22.75, -w, w, "wall")
    ship.house([(24.6, 2.5), (27.9, 2.5), (28.3, 1.3)], 22.0, 24.0, "bridge", "Wheelhouse of the admiral's bridge", over=.25)
    for s in LR:
        ship.ring(24.6, s * 4.9, 1.35, 21.45, 22.75, 8, "wall", "Lookouts beside the bridge", roof="roof")
        ship.cyl((24.6, 21.45, s * 4.9), (24.6, 22.9, s * 4.9), .22, .18, 6, "grey", "Target finders")
        ship.rod((24.6, 18.9, s * 3.0), (24.6, 21.3, s * 5.0), .25, "grey", "Struts")
    nest = [(25.2, 1.8), (29.6, 1.8), (31.0, 1.3), (31.5, .5)]
    ship.deck(nest, 25.15, "roof", "Platform of the 2 cm quadruple guns", t=.25)
    ship.wall(nest, 25.0, 26.3, "wall", "Platform of the 2 cm quadruple guns")
    for s in LR:
        ship.ring(27.25, s * 4.35, 2.25, 25.15, 26.2, 10, "wall", "Platform of the 2 cm quadruple guns", roof="roof")
        ship.rod((26.0, 22.8, s * 1.8), (27.2, 25.0, s * 4.6), .25, "grey", "Struts")
    ship.cyl((30.2, 25.15, 0), (30.2, 26.6, 0), .3, .25, 6, "grey", "Searchlight on the tower")
    ship.cyl((29.7, 27.4, 0), (31.0, 27.4, 0), .9, .9, 8, "light", "Searchlight on the tower")
    top = [(18.6, 1.8), (19.2, 4.5), (19.8, 5.0), (24.0, 5.0), (27.5, 1.95), (29.1, .6)]
    ship.deck(top, 28.0, "roof", "Foretop", t=.25)
    ship.wall(top, 27.85, 29.45, "wall", "Foretop")
    ship.box(18.56, 18.64, 27.85, 29.45, -1.8, 1.8, "wall")
    ship.deck([(19.8, 3.2), (24.0, 3.2), (27.3, 1.95)], 29.5, "roof", "Foretop")
    ship.house(oval(21.1, 27.2, 2.3, 3), 29.5, 30.4, "armour", "Foretop command post")
    for s in LR:
        ship.rod((18.2, 28.6, s * 9.3), (20.0, 28.6, s * 4.9), .16, "grey", "Signal yards of the foretop")
    # pole mast behind the tower
    ship.cyl((17.3, 19.3, 0), (17.3, 33.0, 0), .28, .22, 6, "grey", "Foremast")
    ship.cyl((17.3, 33.0, 0), (17.3, 41.0, 0), .18, .09, 6, "grey")
    ship.rod((17.3, 36.5, -9.4), (17.3, 36.5, 9.4), .22, "grey")
    ship.box(17.3, 21.3, 27.3, 27.5, -.25, .25, "grey")
    for s in LR:
        ship.rod((18.6, 22.6, s * 1.8), (17.5, 31.5, 0), .18, "grey")


def rangefinder(x, y, arm, w, sign=1):
    """Turning cupola with the 10 m or 7 m rangefinder and the mattress of its radar FuMO 23."""
    ship.cyl((x, y - .7, 0), (x, y, 0), w * .95, w * .95, 10, "armour", "Rangefinder cupolas")
    ship.house([(x - 1.9, w * .62), (x - 1.1, w), (x + 1.1, w), (x + 1.9, w * .62)], y, y + 2.1, "armour", "Rangefinder cupolas", over=0.)
    ship.cyl((x, y + 1.0, -arm), (x, y + 1.0, arm), .42, .42, 8, "armour", "Arms of the rangefinder")
    for s in LR:
        ship.cyl((x, y + 1.0, s * arm), (x, y + 1.0, s * (arm - .9)), .55, .55, 6, "armour", "Arms of the rangefinder")
    m = x + sign * 2.35
    p = ship.corners([(m - .03, y + .4, -2.), (m - .03, y + .4, 2.), (m - .03, y + 2.4, 2.), (m - .03, y + 2.4, -2.), (m + .03, y + .4, -2.), (m + .03, y + .4, 2.), (m + .03, y + 2.4, 2.), (m + .03, y + 2.4, -2.)], "mattress")
    ship.add(p, "Aerial of the radar FuMO 23")
    for k in (-1., 1.):
        ship.rod((x + sign * 1.7, y + 1.4, k), (m, y + 1.4, k), .12, "grey")


def masts():
    ship.cyl((-11.1, 8.6, 0), (-11.1, 30.0, 0), .48, .36, 8, "grey", "Mainmast")
    ship.cyl((-11.1, 30.0, 0), (-11.1, 49.0, 0), .30, .12, 6, "grey")
    for s in LR:
        ship.rod((-15.0, 11.4, s * 3.2), (-11.3, 29.5, s * .2), .32, "grey", "Legs of the mainmast")
    ship.rod((-11.1, 36.0, -10.3), (-11.1, 36.0, 10.3), .26, "grey", "Yard")
    ship.cyl((-11.1, 30.0, 0), (-11.1, 31.0, 0), 1.1, 1.2, 8, "wall", "Crow's nest")
    ship.cyl((-27.4, 19.1, 0), (-27.4, 28.0, 0), .2, .1, 6, "grey", "Pole on the aft command post")
    for s in LR:
        for a, b in (((-11.1, 46.5, 0), (17.3, 39.0, 0)), ((-11.1, 36.0, s * 9.8), (17.3, 36.5, s * 9.0)), ((-11.1, 35.8, s * 9.8), (-27.4, 27.5, 0)), ((17.3, 36.5, s * 9.2), (30.5, 13.5, s * 6.9)), ((-11.1, 44., s * .2), (-15., 11.5, s * 4.7))):
            if s > 0 or a[2] or b[2]:
                ship.rod(a, b, .07, "wire", "Aerials and stays")


def cranes():
    for s in LR:
        a, b = np.array((2.6, 9.4, s * 14.3)), np.array((18.0, 22.9, s * 3.3))
        ship.cyl((2.6, 6.2, s * 14.6), (2.6, 8.2, s * 14.6), 1.25, 1.1, 8, "grey", "Cranes for aircraft and boats")
        ship.box(1.7, 3.6, 8.2, 10.2, s * 14.5 - .9, s * 14.5 + .9, "grey")
        side = np.cross((b - a) / np.linalg.norm(b - a), (0, 1, 0))
        up = np.cross(side, (b - a) / np.linalg.norm(b - a))
        for p, q in ((.75, .55), (-.75, .55), (.75, -.55), (-.75, -.55)):
            ship.rod(a + side * p + up * q, b + side * p * .25 + up * q * .3, .22, "grey", "Jibs")
        for k in range(6):
            u, v = k / 6, (k + 1) / 6
            for p in (-1, 1):
                f = lambda t, q: a + (b - a) * t + side * p * .75 * (1 - .75 * t) + up * q * .55 * (1 - .7 * t)
                ship.rod(f(u, -1 if k % 2 else 1), f(v, 1 if k % 2 else -1), .13, "grey", "Jibs")
        ship.rod(b, b - (0, 4.5, 0), .08, "wire")


def motor_boat(x, y, z, length, w, h, cabin=True, material="boat"):
    """Boat with its bow forward, x y z at the middle of the keel."""
    a, b = x - length / 2, x + length / 2
    for x0, x1, k0, k1, w0, w1, u0, u1 in ((a, x + length * .1, .0, .0, .82, 1., .35, .35), (x + length * .1, x + length * .34, .0, .12, 1., .72, .35, .22), (x + length * .34, b, .12, .55, .72, .06, .22, .03)):
        t = lambda v: y + h * (1. + max(0., (v - x) / length) * .35)
        ship.hexa([(xx, yy, z + s * ww * w / 2) for s in LR for xx, yy, ww in ((x0, y + h * k0, u0), (x1, y + h * k1, u1), (x1, t(x1), w1), (x0, t(x0), w0))], material, "Ship's boats")
    if cabin:
        ship.box(x - length * .12, x + length * .20, y + h, y + h * 1.55, z - w * .33, z + w * .33, "cabin", "Ship's boats")
    for k in (-.28, .28):
        ship.box(x + length * k - .15, x + length * k + .15, y - .45, y + .25, z - w * .42, z + w * .42, "grey", "Chocks")


def boats():
    for s in LR:
        motor_boat(-10.3, 12.35, s * 6.7, 11.4, 3.1, 1.9)
        motor_boat(-9.7, 14.3, s * 3.2, 11.0, 2.8, 1.8)
        ship.box(-15.5, -4.9, 11.9, 12.1, s * 5.0 - 3.3, s * 5.0 + 3.3, "roof", "Boat deck")
        for x in (-14.8, -5.6):
            ship.rod((x, 11.4 if x < -6.4 else 8.7, s * 7.8), (x, 11.9, s * 7.8), .25, "grey")
        motor_boat(16.0, 13.5, s * 6.9, 8.2, 2.3, 1.0, False)
        motor_boat(16.0, 13.5, s * 4.1, 8.2, 2.1, 1.0, False)
        motor_boat(17.5, 11.5, s * 10.2, 10.9, 2.6, 1.5)
        ship.rod((13.5, 8.7, s * 10.2), (13.5, 11.1, s * 10.2), .3, "grey", "Posts of the outer boats")
        ship.rod((21.0, 8.7, s * 10.2), (21.0, 11.1, s * 10.2), .3, "grey")


def catapult_and_plane():
    ship.rod((-.7, 7.25, -17.9), (-.7, 7.25, 17.9), 1.8, "grey", "Double catapult across the ship", h=.5)
    for z in np.linspace(-15.5, 15.5, 8):
        ship.box(-1.3, -.1, 6.2, 7.0, z - .25, z + .25, "grey")
    ship.box(-1.5, .1, 7.5, 8.3, 9.4, 11.6, "grey", "Launching carriage")
    # Arado Ar 196 A-3, looking to starboard: 11.0 m long, span 12.4 m
    x, y, z = -.7, 10.9, 9.6
    f = lambda a, b, c: (x + c, y + b, z + a)  # forward, up, left of the plane
    for (a0, r0), (a1, r1) in zip(((-6.2, .12), (-2.2, .52), (1.6, .66)), ((-2.2, .52), (1.6, .66), (3.1, .62))):
        ship.cyl(f(a0, .05 if a0 < -5 else 0, 0), f(a1, 0, 0), r0, r1, 8, "plane", "Arado Ar 196 on the catapult")
    ship.cyl(f(3.1, 0, 0), f(3.9, 0, 0), .28, .05, 6, "dark", "Arado Ar 196 on the catapult")
    ship.rod(f(3.3, -1.45, 0), f(3.3, 1.45, 0), .2, "dark", h=.06)
    ship.hexa([f(-2.0, .45, -.35), f(1.0, .45, -.35), f(.5, 1.15, -.25), f(-1.6, 1.0, -.25), f(-2.0, .45, .35), f(1.0, .45, .35), f(.5, 1.15, .25), f(-1.6, 1.0, .25)], "glass", "Arado Ar 196 on the catapult")
    for s in LR:
        ship.hexa([f(-.5, -.45, s * .5), f(1.6, -.45, s * .5), f(1.6, -.22, s * .5), f(-.5, -.3, s * .5), f(-.3, .05, s * 6.2), f(1.1, .05, s * 6.2), f(1.1, .17, s * 6.2), f(-.3, .12, s * 6.2)], "plane", "Arado Ar 196 on the catapult", wing=1)
        ship.hexa([f(-6.0, .1, s * .1), f(-4.7, .1, s * .1), f(-4.7, .2, s * .1), f(-6.0, .2, s * .1), f(-5.8, .1, s * 2.0), f(-4.9, .1, s * 2.0), f(-4.9, .2, s * 2.0), f(-5.8, .2, s * 2.0)], "plane")
        ship.hexa([f(-3.4, -1.75, s * 1.55), f(2.6, -2.05, s * 1.55), f(3.0, -1.5, s * 1.55), f(-4.2, -1.45, s * 1.55), f(-3.4, -1.75, s * 1.0), f(2.6, -2.05, s * 1.0), f(3.0, -1.5, s * 1.0), f(-4.2, -1.45, s * 1.0)], "plane", "Floats")
        for a in (-.7, 1.4):
            ship.rod(f(a, -.5, s * .45), f(a, -1.5, s * 1.27), .14, "plane")
    ship.hexa([f(-6.3, .1, -.06), f(-4.9, .1, -.06), f(-5.3, 1.45, -.05), f(-6.3, 1.45, -.05), f(-6.3, .1, .06), f(-4.9, .1, .06), f(-5.3, 1.45, .05), f(-6.3, 1.45, .05)], "plane")


def stairs(x0, y0, x1, y1, z, w=.8):
    """Steep steps between two decks, a plate whose texture shows the treads."""
    ship.rod((x0, y0, z), (x1, y1, z), w, "steps", "Steps between the decks", h=.16)


def fittings():
    """What fills the decks: steps, ready ammunition, ventilators, cable reels, winches, hose boxes and paravanes."""
    for s in LR:
        for x0, y0, x1, y1, z in ((-56.6, 6.5, -55.0, 8.6, 3.0), (-40.6, 8.7, -39.1, 11.3, 2.2), (-35.6, 11.4, -34.1, 13.8, 2.0), (-24.6, 8.7, -23.1, 11.3, 5.5), (60.2, 5.9, 58.6, 8.6, 4.6), (53.4, 8.7, 51.9, 13.3, 1.9),
                                  (45.9, 8.7, 44.2, 10.8, 8.0), (34.6, 13.5, 33.0, 16.5, 6.6), (19.2, 13.1, 20.9, 16.5, 3.4), (1.2, 6.2, 2.4, 8.6, 9.0), (-5.0, 8.7, -6.4, 11.3, 5.0), (.9, 8.7, 2.6, 13.1, 1.2)):
            stairs(x0, y0, x1, y1, s * z)
        for x, y, z in ((-44.5, 8.68, 8.4), (-42.3, 8.68, 8.6), (-31.0, 8.68, 10.0), (-28.8, 8.68, 10.2), (-19.4, 8.68, 7.0), (-12.0, 8.68, 8.4), (-2.6, 8.68, 11.9), (5.2, 8.68, 9.6), (14.6, 8.68, 9.6), (22.9, 8.68, 10.6), (32.5, 8.68, 8.4),
                        (47.0, 8.68, 6.2), (-29.6, 11.44, 6.9), (-25.8, 11.44, 5.6), (29.6, 13.46, 6.9), (39.0, 13.46, 6.9), (47.4, 13.46, 4.6), (-20.6, 13.9, 3.0)):
            ship.box(x - .7, x + .7, y, y + .75, s * z - .4, s * z + .4, "locker", "Ready ammunition")
        for x, y, z, r, h in ((-48.0, 8.68, 6.6, .45, 1.1), (-36.8, 8.68, 9.2, .4, 1.3), (-26.0, 8.68, 9.3, .4, 1.2), (-14.4, 11.44, 4.2, .5, 1.0), (3.9, 8.68, 7.0, .55, 1.6), (22.2, 8.68, 8.6, .45, 1.3), (31.2, 8.68, 8.9, .4, 1.0), (56.4, 8.68, 3.4, .5, 1.1),
                              (68.5, 5.9, 7.6, .45, 1.0), (91.5, 6.15, 4.2, .4, .9), (-77.5, 6.95, 5.6, .45, .9), (-104.0, 7.45, 2.6, .35, .7)):
            ship.cyl((x, y, s * z), (x, y + h, s * z), r * .7, r * .7, 6, "grey", "Ventilators")
            ship.cyl((x, y + h, s * z), (x, y + h + .3, s * z), r * 1.25, r, 6, "grey", "Ventilators")
        for x, y, z in ((-52.3, 6.55, 9.6), (-50.0, 6.55, 11.2), (-46.5, 6.5, 12.0), (54.6, 5.92, 8.6), (62.5, 5.9, 9.3), (74.0, 5.95, 8.4), (-70.0, 6.75, 8.6)):
            ship.cyl((x - .55, y + .6, s * z), (x + .55, y + .6, s * z), .55, .55, 8, "reel", "Cable reels")
        for x in (-34.0, -4.0, 4.5, 26.0, 33.5, 56.0):
            ship.box(x - .5, x + .5, deck(x) + .06, deck(x) + .7, s * (half(x) - 1.6) - .3, s * (half(x) - 1.6) + .3, "locker", "Hose boxes")
        ship.cyl((49.5, 9.3, s * 4.3), (46.2, 9.3, s * 5.4), .32, .22, 6, "raft", "Paravanes")
        ship.rod((6.0, 6.3, s * 16.0), (17.5, 6.3, s * 15.9), .35, "grey", "Boat booms at the side")
        ship.rod((72.0, 6.0, s * 12.3), (62.0, 5.95, s * 13.6), .35, "grey", "Boat booms at the side")
        for x in (103.8, -88.0, -100.5):
            ship.cyl((x, deck(x) + .05, s * 1.5), (x, deck(x) + .55, s * 1.5), .5, .4, 6, "dark", "Winches")
        for x, y, z in ((12.0, 13.1, 6.0), (18.6, 13.1, 2.6), (-22.6, 13.9, 2.2), (-30.8, 13.9, 2.9)):
            ship.box(x - 1.0, x + 1.0, y, y + .55, s * z - .5, s * z + .5, "raft", "Life rafts")
        ship.rod((20.6, 16.6, s * 3.9), (20.6, 21.3, s * 3.0), .2, "grey", "Posts below the admiral's bridge")
        ship.fence([(-30.8, 16.5, 2.1), (-26.8, 16.5, 2.1)], note="Railings of the superstructure")
        ship.fence([(21.0, 19.4, 3.3), (30.8, 19.4, 3.3)], note="Railings of the superstructure")
        ship.fence([(9.6, 13.1, 7.1), (20.6, 13.1, 7.1)], note="Railings of the superstructure")
        ship.fence([(36.8, 17.2, 6.1), (42.2, 17.2, 6.0)], note="Railings of the superstructure")
        ship.fence([(-15.6, 11.46, 6.2), (-6.4, 11.46, 6.2)], note="Railings of the superstructure")
    ship.box(62.5 - 7.5, 62.5 - 7.0, 8.7, 9.9, -2.4, 2.4, "wall", "Shelter behind the barbette")
    for x in (97.0, 99.0):
        ship.box(x, x + .9, deck(x) + .06, deck(x) + .75, -1.3, 1.3, "dark", "Chain stoppers")


# ------------------------------------------------------------------ guns: section of what turns, section of what also pitches
TURRETS = {}  # name: (kind, pivot with the height of the barrels, direction at rest in degrees to starboard)


def begin(name, kind, pivot, rest):
    TURRETS[name] = kind, pivot, rest
    ship.sections[name + "Mount"], ship.sections[name + "Gun"] = [], []
    ship.section(name + "Mount")


def main_turret(name, x, base, rest, arms):
    """38 cm SK C/34 in Drh LC/34. base: lower edge of the gunhouse."""
    y = base + 1.52
    ship.section("bodyModel")
    ship.fineness = 1
    ship.ring(x, 0, 5.25, deck(x) - .1, base, 16, "armour", "Barbettes of the 38 cm turrets")
    ship.cyl((x, base - .16, 0), (x, base - .04, 0), 5.2, 5.2, 8, "dark", "Barbettes of the 38 cm turrets")
    begin(name, "38 cm", (x, y, 0.), rest)
    def h(q, hide=(), **k):
        p = ship.corners([(x + a, base + b, s * c) for s in LR for a, b, c in q], "turret")
        p.hide = frozenset(hide)
        ship.add(p, "Turret of the 38 cm guns", **k)

    # of a box, "top" is its lower and "bottom" its upper side, "left" its front and "right" its rear
    h([(-8.9, .12, 2.0), (-7.5, .05, 4.3), (-7.5, 1.9, 4.3), (-8.9, 1.9, 2.0)], ("bottom", "left"))
    h([(-7.5, .05, 4.3), (1.95, 0, 4.3), (1.95, 1.9, 4.3), (-7.5, 1.9, 4.3)], ("bottom", "left", "right"))
    h([(1.95, 0, 4.3), (5.25, 0, 3.9), (4.75, 1.9, 3.95), (1.95, 1.9, 4.3)], ("bottom", "right"))
    h([(-8.9, 1.9, 2.0), (-7.5, 1.9, 4.3), (-6.9, 3.65, 3.05), (-6.95, 3.65, 2.6)], ("top", "left"))
    h([(-7.5, 1.9, 4.3), (1.95, 1.9, 4.3), (1.95, 3.65, 3.05), (-6.9, 3.65, 3.05)], ("top", "left", "right"))
    h([(1.95, 1.9, 4.3), (4.75, 1.9, 3.95), (4.5, 2.6, 3.55), (1.95, 3.65, 3.05)], ("top", "right"))
    h([(1.95, 2.6, 3.05), (4.5, 2.6, 3.55), (2.8, 3.65, 3.05), (1.95, 3.65, 3.05)], ("top", "right"))
    for s in LR:
        ship.cyl((x + .15, base + 2.3, s * 3.75), (x + .15, base + 3.45, s * 3.75), .38, .38, 8, "turret", "Periscopes")
        ship.box(x - 8.3, x - 7.9, base + .5, base + 2.0, s * 2.6 - .4, s * 2.6 + .4, "turret", "Ventilators")
        if arms:
            ship.side([(x - 5.9, base + 1.25), (x - 3.5, base + 1.25), (x - 3.5, base + 2.6), (x - 5.5, base + 2.6)], s * 4.2 if s > 0 else -5.35, 5.35 if s > 0 else s * 4.2, "turret", "Rangefinder of 10.5 m")
    ship.section(name + "Gun")
    ship.fineness = 2
    for s in LR:
        z = s * 1.87
        for a, b, r0, r1 in ((4.0, 6.6, .66, .60), (6.6, 12.0, .50, .42), (12.0, 17.9, .42, .33)):
            ship.cyl((x + a, y, z), (x + b, y, z), r0, r1, 10, "barrel", "Barrels of the 38 cm SK C/34", muzzle=int(b > 17))
        ship.box(x + 3.6, x + 5.0, y - .8, y + .8, z - .72, z + .72, "barrel", "Shield of the gun ports")
    ship.section("bodyModel")
    ship.fineness = 1


def medium_turret(name, x, base, z, rest):
    """15 cm SK C/28 in Drh LC/34."""
    y = base + 1.42
    ship.section("bodyModel")
    ship.ring(x, z, 2.45, deck(x) - .1, base, 12, "armour", "Barbettes of the 15 cm turrets")
    begin(name, "15 cm", (x, y, z), rest)
    ship.fineness = 2
    def h(q, hide):
        p = ship.corners([(x + a, base + b, z + s * c) for s in LR for a, b, c in q], "turret")
        p.hide = frozenset(hide)
        ship.add(p, "Turrets of the 15 cm guns")

    h([(-4.1, .05, 1.1), (-3.6, .05, 2.07), (-3.6, 1.95, 2.07), (-4.1, 1.95, 1.1)], ("bottom", "left"))
    h([(-3.6, .05, 2.07), (-1.0, .05, 2.42), (-1.0, 1.95, 2.42), (-3.6, 1.95, 2.07)], ("bottom", "left", "right"))
    h([(-1.0, .05, 2.42), (2.55, 0, 2.42), (2.25, 1.95, 2.42), (-1.0, 1.95, 2.42)], ("bottom", "right"))
    h([(-4.1, 1.95, 1.1), (-3.6, 1.95, 2.07), (-3.45, 2.3, 1.58), (-3.9, 2.25, 1.0)], ("top", "left"))
    h([(-3.6, 1.95, 2.07), (-1.0, 1.95, 2.42), (-1.0, 2.62, 1.58), (-3.45, 2.3, 1.58)], ("top", "left", "right"))
    h([(-1.0, 1.95, 2.42), (2.25, 1.95, 2.42), (2.2, 2.1, 2.2), (-1.0, 2.62, 1.58)], ("top", "right"))
    ship.cyl((x - 2.35, base + 2.4, z), (x - 2.35, base + 3.1, z), .22, .2, 6, "turret", "Periscopes")
    ship.box(x + .25, x + .75, base + 2.3, base + 2.65, z + .9, z + 1.3, "turret", "Periscopes")
    ship.box(x - 4.0, x - 3.2, base + 2.2, base + 2.6, z - .4, z + .5, "turret", "Ventilators")
    ship.section(name + "Gun")
    for s in LR:
        c = z + s * .83
        for a, b, r0, r1 in ((1.9, 4.3, .24, .21), (4.3, 8.1, .17, .125)):
            ship.cyl((x + a, y, c), (x + b, y, c), r0, r1, 8, "barrel", "Barrels of the 15 cm SK C/28", muzzle=int(b > 8))
        ship.box(x + 1.7, x + 2.5, y - .42, y + .42, c - .33, c + .33, "barrel", "Shield of the gun ports")
    ship.section("bodyModel")
    ship.fineness = 1


def heavy_flak(name, x, y0, z, rest):
    """10.5 cm SK C/33 in twin mounting C/31 or C/37, stabilised about three axes, open at the rear."""
    y = y0 + 1.85
    ship.section("bodyModel")
    ship.cyl((x, y0, z), (x, y0 + .18, z), .6, .6, 8, "dark", "Pedestals of the 10.5 cm guns")
    begin(name, "10.5 cm", (x, y, z), rest)
    ship.fineness = 2
    ship.cyl((x, y0 + .18, z), (x, y0 + .62, z), .42, .22, 8, "dark", "Mounts of the 10.5 cm guns")
    h = lambda q, n="Shields of the 10.5 cm guns": ship.hexa([(x + a, y0 + b, z + c) for a, b, c in q], "turret", n)
    for s in LR:
        h([(2.15, .38, s * .35), (2.15, .38, s * .95), (1.4, 1.9, s * .95), (1.4, 1.9, s * .35), (2.07, .38, s * .35), (2.07, .38, s * .95), (1.3, 1.9, s * .95), (1.3, 1.9, s * .35)])
        h([(2.1, .38, s * .95), (1.3, .5, s * 1.15), (1.1, 1.9, s * 1.15), (1.35, 1.9, s * .95), (2.0, .38, s * .9), (1.3, .5, s * 1.08), (1.1, 1.9, s * 1.08), (1.3, 1.9, s * .9)])
        h([(1.3, .5, s * 1.15), (-1.75, .5, s * 1.15), (-1.75, 1.95, s * 1.15), (1.1, 1.9, s * 1.15), (1.3, .5, s * 1.08), (-1.75, .5, s * 1.08), (-1.75, 1.95, s * 1.08), (1.1, 1.9, s * 1.08)])
        h([(1.35, 1.88, s * .50), (1.35, 1.88, s * 1.15), (1.35, 1.96, s * 1.15), (1.35, 1.96, s * .50), (-.7, 2.0, s * .58), (-.7, 2.0, s * 1.15), (-.7, 2.08, s * 1.15), (-.7, 2.08, s * .58)])
        ship.box(x - .3, x + .2, y0 + 1.0, y0 + 1.5, z + s * 1.25 - .12, z + s * 1.25 + .12, "dark", "Sights")
    h([(-.7, 2.0, -1.15), (-.7, 2.0, 1.15), (-.9, 2.62, .9), (-.9, 2.62, -.9), (-1.75, 1.95, -1.15), (-1.75, 1.95, 1.15), (-1.75, 2.72, .9), (-1.75, 2.72, -.9)])
    ship.box(x - 2.3, x + 1.9, y0 + .42, y0 + .52, z - 1.05, z + 1.05, "roof", "Platforms of the 10.5 cm guns")
    ship.section(name + "Gun")
    ship.box(x - .7, x + .7, y - .45, y - .12, z - .45, z + .45, "dark", "Cradles of the 10.5 cm guns")
    for s in LR:
        c = z + s * .27
        ship.box(x - 1.35, x - .5, y - .2, y + .2, c - .2, c + .2, "dark", "Breeches")
        for a, b, r0, r1 in ((-.5, 1.5, .17, .13), (1.5, 5.1, .095, .075)):
            ship.cyl((x + a, y, c), (x + b, y, c), r0, r1, 6, "barrel", "Barrels of the 10.5 cm SK C/33", muzzle=int(b > 5))
    ship.section("bodyModel")
    ship.fineness = 1


def medium_flak(name, x, y0, z, rest):
    """3.7 cm SK C/30 in twin mounting C/30."""
    y = y0 + 1.5
    begin(name, "3.7 cm", (x, y, z), rest)
    ship.fineness = 2
    ship.cyl((x, y0, z), (x, y0 + .1, z), .5, .5, 6, "dark", "Twin mounts of the 3.7 cm guns")
    ship.box(x - .35, x + 1.2, y0 + .1, y0 + .16, z - .95, z + .95, "roof", "Platforms")
    ship.hexa([(x + a, y0 + b, z + s * c) for s in LR for a, b, c in ((-.35, .1, .35), (.35, .1, .35), (.3, 1.25, .28), (-.3, 1.25, .28))], "turret", "Twin mounts of the 3.7 cm guns")
    for s in LR:
        ship.box(x - .22, x + .22, y0 + .4, y0 + 1.1, z + s * .44 - .1, z + s * .44 + .1, "turret")
        ship.box(x + .30, x + .62, y0 + .55, y0 + .62, z + s * .75 - .16, z + s * .75 + .16, "dark", "Seats")
        ship.rod((x + .46, y0 + .16, z + s * .75), (x + .46, y0 + .55, z + s * .75), .08, "dark")
    ship.rod((x + .6, y0 + 1.15, z - .8), (x + .6, y0 + 1.15, z + .8), .06, "dark", "Sights")
    ship.section(name + "Gun")
    ship.box(x - .55, x + .25, y - .28, y - .08, z - .3, z + .3, "turret", "Cradles")
    for s in LR:
        c = z + s * .2
        ship.box(x - 1.0, x + .2, y - .1, y + .12, c - .1, c + .1, "dark", "Breeches")
        ship.rod((x + .2, y, c), (x + 2.0, y, c), .085, "barrel", "Barrels of the 3.7 cm SK C/30")
    ship.section("bodyModel")
    ship.fineness = 1


def light_flak(name, x, y0, z, rest):
    """2 cm C/30 on its pedestal, as on the submarine Type VII C."""
    y = y0 + 1.25
    ship.cyl((x, y0, z), (x, y0 + .85, z), .28, .12, 6, "dark", "Pedestals of the 2 cm guns")
    begin(name, "2 cm", (x, y, z), rest)
    ship.fineness = 2
    ship.box(x - .1, x + .1, y0 + .85, y + .05, z - .12, z + .12, "dark", "2 cm C/30")
    ship.section(name + "Gun")
    ship.box(x - .55, x + .6, y - .08, y + .08, z - .07, z + .07, "dark", "2 cm C/30")
    ship.rod((x + .6, y, z), (x + 1.6, y, z), .06, "barrel")
    ship.box(x - .1, x + .12, y - .03, y + .05, z - .33, z - .07, "dark")
    ship.rod((x - .55, y, z), (x - .95, y - .12, z), .08, "dark")
    ship.section("bodyModel")
    ship.fineness = 1


def quad_flak(name, x, y0, z, rest):
    """2 cm C/38 in the quadruple mounting C/38, put aboard in Gotenhafen in spring 1941."""
    y = y0 + 1.42
    ship.cyl((x, y0, z), (x, y0 + .45, z), .5, .42, 8, "dark", "Pedestals of the quadruple guns")
    begin(name, "2 cm quad", (x, y, z), rest)
    ship.fineness = 2
    ship.box(x - .85, x + .35, y0 + .45, y0 + .52, z - 1.0, z + 1.0, "roof", "2 cm quadruple mounting")
    ship.hexa([(x + a, y0 + b, z + s * c) for s in LR for a, b, c in ((-.4, .52, .30), (.45, .52, .30), (.35, 1.35, .24), (-.35, 1.35, .24))], "turret", "2 cm quadruple mounting")
    ship.box(x - 1.15, x - .8, y0 + .8, y0 + .88, z - .2, z + .2, "dark", "Seats")
    ship.rod((x - .95, y0 + .52, z), (x - .95, y0 + .8, z), .1, "dark")
    for s in LR:
        ship.box(x - .15, x + .35, y0 + .6, y0 + 1.1, z + s * .55 - .14, z + s * .55 + .14, "dark", "Boxes of magazines")
        ship.hexa([(x + a, y0 + b, z + s * c) for a, b, c in ((.75, .6, .3), (.75, .6, 1.0), (.55, 1.75, 1.0), (.55, 1.75, .3), (.70, .6, .3), (.70, .6, 1.0), (.50, 1.75, 1.0), (.50, 1.75, .3))], "turret", "Shields of the quadruple guns")
    ship.section(name + "Gun")
    for s in LR:
        for k in (-.13, .13):
            ship.box(x - .6, x + .4, y + k - .06, y + k + .07, z + s * .36 - .06, z + s * .36 + .06, "dark", "Guns 2 cm C/38")
            ship.rod((x + .4, y + k, z + s * .36), (x + 1.78, y + k, z + s * .36), .05, "barrel")
    ship.section("bodyModel")
    ship.fineness = 1


def armament():
    main_turret("anton", 80.3, 6.80, 0, False)
    main_turret("bruno", 62.0, 10.22, 0, True)
    main_turret("caesar", -49.3, 10.78, 180, True)
    main_turret("dora", -67.65, 7.58, 180, True)
    for side, s in (("Port", -1), ("Starboard", 1)):
        medium_turret("fore15" + side, 39.0, 6.75, s * 9.89, 0)
        medium_turret("middle15" + side, 18.35, 6.42, s * 14.26, 0)
        medium_turret("aft15" + side, -15.75, 7.40, s * 13.95, 180)
        for name, x, z in (("flakA", 28.1, 10.6), ("flakB", 10.2, 12.5), ("flakC", -7.3, 11.24), ("flakD", -23.56, 9.92)):
            heavy_flak(name + side, x, 8.66, s * z, s * 90)
        for name, x, y, z in (("lightA", 52.1, 8.7, 5.55), ("lightB", 28.9, 19.38, 2.32), ("lightC", -27.5, 11.44, 6.8), ("lightD", -39.7, 8.72, 6.6)):
            medium_flak(name + side, x, y, s * z, s * 90)
        quad_flak("quad" + side, 27.25, 25.15, s * 4.35, s * 90)
        for name, x, y, z in (("singleA", 57.2, 5.95, 9.6), ("singleB", 32.9, 16.7, 5.2), ("singleC", 6.6, 18.6, 4.55), ("singleD", -33.5, 11.44, 6.2), ("singleE", -32.9, 13.9, 2.9), ("singleF", -57.3, 6.7, 10.9)):
            light_flak(name + side, x, y, s * z, s * 90)


for build in (hull, stern, fore_and_aft_deck, superstructure_aft, funnel, superstructure_fore, tower, masts, cranes, boats, catapult_and_plane, fittings, armament):
    build()
ship.fineness = 1
rangefinder(23.6, 31.1, 5.5, 1.55)
rangefinder(35.2, 19.7, 4.0, 1.5)
rangefinder(-27.5, 17.1, 5.5, 1.55, -1)


def at_rest():
    """All parts with the guns in the direction they rest in, for pictures and comparisons."""
    import copy
    done = []
    for name, parts in ship.sections.items():
        gun = next((v for k, v in TURRETS.items() if name in (k + "Mount", k + "Gun")), None)
        if gun is None or not gun[2]:
            done += parts
            continue
        c, a = ship.units([gun[1]])[0], np.radians(gun[2])
        R = np.array(((np.cos(a), 0, -np.sin(a)), (0, 1, 0), (np.sin(a), 0, np.cos(a))))
        for p in parts:
            q = copy.copy(p)
            q.P = (p.P - c) @ R.T + c
            done.append(q)
    return done


if __name__ == "__main__":
    ship.report(("wire",))
