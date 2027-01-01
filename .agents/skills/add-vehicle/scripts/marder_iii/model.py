"""Marder III in the metres of our Panzer 38(t): x forward from the axis of its turret, y above the ground, z to the right.

build("139") is the Sd.Kfz. 139 with the 7.62 cm Pak 36(r), build("h") the Ausf. H with the 7.5 cm Pak 40 and the engine still at the rear, build("m") the Ausf. M with the engine
in the middle and the fighting compartment behind it. Hull and running gear come from the finished Panzer 38(t) Ausf. G, of which the Ausf. M keeps the running gear only.
Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import at_guns
from at_guns import LR, Mount
from czech_parts import spare_links
from open_parts import bin_, clear, keep, round_lying, seat, strip, wireless

spec = importlib.util.spec_from_file_location("panzer_38t_model", HERE.parent / "panzer_38t/model.py")
tank = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tank)

U, G, HW, RY = tank.U, tank.G, tank.HW, tank.RY
KINDS = ("139", "h", "m")
GUN = {"139": (-.397, 1.895, 0.), "h": (.163, 1.748, 0.), "m": (-1.245, 1.93, 0.)}  # trunnions
MG = (-1.60, 2.57, .36)  # mount for the loose machine gun of the Ausf. M, on the bar over its compartment


def both(m, points, d, material, note, inside, **extra):
    for s in LR:
        m.plate([(x, y, s * z) for x, y, z in points], d, material, note, inside, **extra)


def cable_coil(m, x, y, z, r=.20):
    """Towing cable hung up in a ring on the rear plate."""
    a = np.linspace(0, 2 * np.pi, 9)
    for i in range(8):
        p, q = ((x - .02 - (y + np.sin(b) * r - .7) * -.20, y + np.sin(b) * r * 1.15, z + np.cos(b) * r) for b in a[i:i + 2])
        m.rod(p, q, .035, "cable", "Towing cable")


def travel_lock(m, y, tip):
    """Triangular support of the barrel, lowered forward over the nose. y: height of its hinge on the front plate; tip: height of its ring."""
    for s in LR:
        m.rod((1.03, y, s * .25), (1.84, tip - .09, s * .05), .045, "steel", "Travel lock", h=.03)
        m.rod((1.84, tip - .09, s * .05), (1.95, tip - .05, s * .115), .035, "steel")
        m.rod((1.95, tip - .05, s * .115), (2.07, tip, s * .085), .03, "steel")
    m.rod((1.34, (y * 1.6 + tip - .09) / 2.6, -.16), (1.34, (y * 1.6 + tip - .09) / 2.6, .16), .035, "steel")
    m.rod((1.14, 1.22, 0), (1.62, tip - .12, 0), .035, "steel")


def basket(m, x0, x1, y0, y1, w0, w1):
    """Wire basket at the rear. x0, x1: front and rear; y0, y1: floor and rim; w0, w1: half width in front and behind."""
    m.hexa([(x1, y0 - .01, -w1), (x0, y0 - .01, -w0), (x0, y0, -w0), (x1, y0, -w1), (x1, y0 - .01, w1), (x0, y0 - .01, w0), (x0, y0, w0), (x1, y0, w1)], "mesh", "Basket at the rear")
    m.plate([(x1, y0, -w1), (x1, y0, w1), (x1 - .07, y1, w1), (x1 - .07, y1, -w1)], .008, "mesh", None, (0, 1, 0))
    both(m, [(x1, y0, w1), (x0, y0, w0), (x0, y1, w0), (x1 - .07, y1, w1)], .008, "mesh", None, (0, 1, 0))
    m.rod((x1 - .07, y1, -w1), (x1 - .07, y1, w1), .03, "steel")
    for s in LR:
        m.rod((x1 - .07, y1, s * w1), (x0, y1, s * w0), .03, "steel")
        m.rod((x1, y0, s * w1), (x1 - .07, y1, s * w1), .025, "steel")
        m.rod((x0, 1.12, s * w0 * .9), (x0, y1, s * w0), .03, "steel")


def old_hull(t, m, kind):
    """What the Sd.Kfz. 139 and the Ausf. H share: the hull of the tank with an open compartment in place of the turret."""
    strip(t, "Crew compartment", "Add-on plates", "Hatch of the radio operator", "Guard around the hatch", "Guard of the turret ring", "Towing cable", "Holder on the left side",
          "Jack", "Wooden block for the jack", "Armoured box of the smoke candles", "Foot of the aerial", "Cover of the cable", "Lamp on the right", "Pickaxe")
    rear = .12 if kind == "139" else -.10
    m.side([(rear, 1.07), (1.215, 1.04), (1.06, RY), (rear, RY)], -HW, HW, "paint", "Crew compartment", riv="tbfs", rows=dict(t=3, b=3))
    m.pair([(-.73, 1.07), (rear, 1.07), (rear, RY), (-.69, RY)], HW - .03, HW, "paint", "Sides of the crew compartment", riv="tb")
    m.side([(-.73, 1.07), (-.70, 1.07), (-.66, RY), (-.69, RY)], -HW + .03, HW - .03, "paint", "Wall before the engine")
    x, y, _ = GUN[kind]
    m.box(-.60, min(rear, -.02) if kind == "139" else rear, 1.07, 1.09, -HW + .03, HW - .03, "floor", "Floor")
    cable_coil(m, -2.28, .70, 0)
    m.box(-2.46, -2.27, .80, 1.02, -.60, -.14, "paint", "Box at the rear", riv="tb")
    for s in LR:  # a smaller lamp on the nose, left with a cover
        m.rod((1.72, 1.10, s * .88), (1.72, 1.18, s * .88), .03, "steel", "Width lamps")
        m.cyl((1.68, 1.215, s * .88), (1.77, 1.215, s * .88), .035, .05, 6, "lamp", lens=1)


# ------------------------------------------------------------------ Sd.Kfz. 139
def sdkfz139(t, m):
    old_hull(t, m, "139")
    strip(t, "Engine hatches", "Hinges", "Catches", "Engine deck")
    inside = (-.6, 1.6, 0)
    m.box(-1.66, -.69, 1.10, 1.43, -.92, .92, "deck38", "Engine deck", riv="tbfk")
    both(m, [(-1.86, 1.21, 1.04), (-.70, 1.21, 1.04), (-.66, 1.40, 1.02), (-1.82, 1.40, 1.02)], .022, "armour", "Side plates", inside, riv="bk")
    both(m, [(-1.82, 1.40, 1.02), (-.66, 1.40, 1.02), (-.62, 1.78, .98), (-1.78, 1.65, .985)], .022, "armour", None, inside, riv="tk")
    both(m, [(-.66, 1.40, 1.02), (.21, 1.40, .87), (.21, 1.78, .84), (-.62, 1.78, .98)], .022, "armour", None, inside, riv="tbk")
    both(m, [(.21, 1.40, .87), (1.03, 1.43, .72), (.64, 1.67, .77), (.21, 1.78, .84)], .022, "armour", None, inside, riv="tb")
    both(m, [(-2.03, 1.21, .58), (-1.86, 1.21, 1.04), (-1.78, 1.65, .985), (-1.93, 1.58, .62)], .022, "armour", "Rear plates", inside, riv="f")
    m.plate([(1.03, 1.44, -.72), (1.03, 1.44, .72), (.64, 1.67, .77), (.64, 1.67, -.77)], .022, "armour", "Front plate", inside, riv="tbs")
    both(m, [(.64, 1.67, .40), (.64, 1.67, .77), (.21, 1.78, .84), (.21, 1.78, .52)], .020, "armour", "Roof beside the gun", (0, 1., 0), riv="s")
    for s in LR:  # floor over the tracks
        m.hexa([(-1.96, 1.21, s * HW), (-.70, 1.21, s * HW), (-.70, 1.235, s * HW), (-1.96, 1.235, s * HW), (-1.86, 1.21, s * 1.03), (-.70, 1.21, s * 1.03), (-.70, 1.235, s * 1.03), (-1.86, 1.235, s * 1.03)], "floor", "Floor over the tracks")
        m.hexa([(-.70, 1.40, s * HW), (1.0, 1.42, s * (HW - .005)), (1.0, 1.44, s * (HW - .005)), (-.70, 1.42, s * HW), (-.70, 1.40, s * 1.01), (1.0, 1.42, s * .715), (1.0, 1.44, s * .715), (-.70, 1.42, s * 1.01)], "floor")
        bin_(m, -.64, -.04, 1.09, 1.52, *sorted((s * .34, s * .67)))
        seat(m, (-1.12, 2.08, s * .58), floor=1.43)  # high enough to look over the shield
        for i in range(3):  # three ready rounds on each side
            round_lying(m, (-.80, 1.485 + .095 * i, s * (.93 - .008 * i)), (1, 0, -s * .165), .92, .043)
        for x, z in ((-.62, .855), (-.25, .795)):
            m.rod((x, 1.44, s * z), (x, 1.72, s * (z - .025)), .02, "steel", "Clips of the rounds", h=.04)
    m.box(-.66, .02, 1.09, GUN["139"][1] - .40, -.27, .27, "cast", "Base of the gun")
    wireless(m, .26, .56, 1.45, 1.62, -.70, -.44, 1)
    m.cyl((-1.90, 1.24, -1.0), (-1.90, 1.55, -.98), .05, .05, 6, "extinguisher", "Fire extinguisher")
    basket(m, -1.90, -2.34, 1.44, 1.68, .58, .44)
    travel_lock(m, 1.42, 1.62)
    for a, b in ((-1.15, -.05), (-.95, .10)):
        m.rod((a, 1.30 if a > -1 else 1.17, -.985 if a < -1 else -.84), (b, 1.33 if a > -1 else 1.20, -1.02 if a < -1 else -.80), .03, "wood", "Cleaning rods")
    aerial(m, (.36, 1.44, -.84), 1.28)


def aerial(m, c, height=1.7):
    x, y, z = c
    m.cyl((x, y, z), (x, y + .14, z), .045, .03, 6, "cast", "Aerial")
    m.rod((x, y + .14, z), (x, y + .14 + height, z), .018, "rod")


# ------------------------------------------------------------------ Ausf. H
def ausf_h(t, m):
    old_hull(t, m, "h")
    inside = (-.4, 1.6, 0)
    both(m, [(-1.06, 1.38, 1.05), (.38, 1.37, 1.03), (.305, 1.60, .955), (-1.06, 1.60, .98)], .022, "armour", "Side plates", inside, riv="bkf")
    both(m, [(-1.06, 1.60, .98), (.305, 1.60, .955), (.07, 2.345, .70), (-.36, 2.36, .70)], .022, "armour", None, inside, riv="tkf")
    both(m, [(.38, 1.37, 1.03), (.83, 1.45, .50), (.43, 2.315, .34), (.07, 2.345, .70)], .022, "armour", "Front plates", inside, riv="tbks")
    m.plate([(-.36, 2.36, -.70), (.07, 2.345, -.70), (.07, 2.345, .70), (-.36, 2.36, .70)], .020, "armour", "Roof", (0, 1, 0), riv="s")
    m.plate([(.07, 2.345, -.70), (.43, 2.315, -.34), (.43, 2.315, .34), (.07, 2.345, .70)], .020, "armour", None, (0, 1, 0), riv="k")
    m.plate([(.43, 2.315, -.34), (.60, 2.295, -.09), (.60, 2.295, .09), (.43, 2.315, .34)], .020, "armour", None, (0, 1, 0))
    for s in LR:
        q = [(-.73, 1.38, HW), (.69, 1.38, HW), (.69, 1.40, HW), (-.73, 1.40, HW), (-1.04, 1.38, 1.03), (.38, 1.37, 1.01), (.38, 1.39, 1.01), (-1.04, 1.40, 1.03)]
        m.hexa([(x, y, s * z) for x, y, z in q], "floor", "Floor over the tracks")
        # troughs on both sides of the engine deck, on which the crew stands or kneels
        m.plate([(-1.66, 1.455, s * .28), (-.92, 1.455, s * .28), (-.92, 1.53, s * .66), (-1.72, 1.53, s * .66)], .016, "trough", "Platforms of the crew", (-1, 1, 0))
        m.plate([(-1.72, 1.53, s * .66), (-.92, 1.53, s * .66), (-.90, 1.66, s * .88), (-1.76, 1.64, s * .86)], .016, "trough", None, (-1, 1, 0))
        m.rod((-1.45, 1.21, s * .80), (-1.45, 1.58, s * .78), .035, "steel", "Legs of the platforms")
        for i in range(4):  # rounds clipped to the side plates
            y = 1.52 + .115 * i
            round_lying(m, (-.76 + .01 * i, y, s * (.925 - .040 * i)), (1, -.02 * i, -s * .025), .95, .046)
        for x in (-.60, -.16):
            m.rod((x, 1.45, s * .885), (x, 1.93, s * .725), .025, "steel", "Clips of the rounds", h=.045)
        m.box(-.36, -.20, 2.26, 2.44, *sorted((s * .42, s * .56)), "periscope", "Periscopes", front=1)
        m.rod((-.34, 2.36, s * .62), (-.34, 2.50, s * .60), .03, "steel", "Rail over the shield")
        m.rod((-.52, 2.13, s * .80), (-.72, 2.70, s * .88), .018, "rod", "Aerials")
        m.cyl((-.50, 2.07, s * .80), (-.54, 2.19, s * .81), .035, .028, 6, "cast")
    m.rod((-.34, 2.50, -.60), (-.34, 2.50, .60), .03, "steel", "Rail over the shield")
    m.plate([(.40, 1.98, -.625), (.60, 1.98, -.43), (.53, 2.14, -.40), (.33, 2.14, -.60)], .012, "visor", "Flap of the sight", (2, 1.6, -3), sink=1)
    m.box(-.60, .04, 1.09, 1.40, -.24, .24, "cast", "Base of the gun")
    bin_(m, -.62, -.12, 1.09, 1.37, .30, .66)
    bin_(m, -.62, -.12, 1.09, 1.37, -.66, -.30)
    wireless(m, .10, .40, 1.45, 1.64, .38, .62, -1)
    basket(m, -1.80, -2.16, 1.34, 1.58, .74, .50)
    for s in LR:
        seat(m, (-.87, 2.10, s * .56), floor=1.09)  # high enough to look over the shield
    travel_lock(m, 1.36, 1.56)
    m.box(.20, .66, 1.09, 1.33, .74, 1.06, "toolbox", "Tool box")
    for a, x0 in ((-1, -.05), (1, .78)):  # spare links on the track guards
        spare_links(t, (x0, tank.guard_y(x0) + .035, a * .90), (1, 0, 0), (0, 1, 0), 3)
    m.rod((-1.10, 1.17, -.84), (.30, 1.21, -.84), .03, "wood", "Cleaning rods")


# ------------------------------------------------------------------ Ausf. M
def ausf_m(t, m):
    keep(t, "bodyModel", "Brackets of the springs", "Leaf springs", "Arms of the wheels", "Final drives", "Axles of the return rollers", "Axle of the idler", "Towing hooks",
         where={"Axles of the return rollers": lambda lo, hi: hi[0] < .3})
    inside, W, top = (-1.7, 1.6, 0), 1.075, 2.43
    # hull: solid in front, a tub with a low floor behind
    m.side([(-.74, .42), (1.53, .42), (1.53, 1.06), (-.74, 1.06)], -HW, HW, "paint", "Hull", seam=1)
    m.side([(1.53, .42), (1.81, .53), (1.905, .89), (1.53, 1.06)], -HW, HW, "paint", "Nose")
    m.side([(-2.32, .42), (-.74, .42), (-.74, .80), (-2.65, .80)], -HW, HW, "paint", "Hull")
    m.pair([(-2.65, .80), (-.74, .80), (-.74, 1.10), (-2.78, 1.10)], HW - .03, HW, "paint")
    m.side([(-2.78, .94), (-2.75, .80), (-2.60, .80), (-2.75, 1.10)], -HW, HW, "paint", "Rear of the hull")
    # upper hull with the long sloped bow
    m.side([(-.74, 1.06), (.58, 1.06), (.58, 1.51), (-.74, 1.51)], -HW, HW, "deckm", "Engine deck")
    m.side([(.58, 1.06), (1.53, 1.06), (1.53, 1.068), (.58, 1.51)], -HW, HW, "glacis", "Bow plate")
    for s in LR:  # the sides of the engine compartment reach over the tracks
        q = [(-.74, 1.12, .70), (.20, 1.14, .70), (.20, 1.29, .70), (-.74, 1.29, .70), (-.74, 1.10, 1.03), (.10, 1.14, .87), (.10, 1.29, .87), (-.74, 1.29, 1.03)]
        m.hexa([(x, y, s * z) for x, y, z in q], "paint", "Air ducts beside the engine")
    # driver, on the right
    m.hexa([(.46, 1.10, -.03), (1.12, 1.10, -.03), (1.06, 1.53, -.03), (.46, 1.53, -.03), (.46, 1.10, .72), (1.12, 1.10, .72), (1.06, 1.53, .70), (.46, 1.53, .70)], "paint", "Compartment of the driver")
    m.side([(1.05, 1.31), (1.135, 1.30), (1.12, 1.40), (1.04, 1.41)], .22, .54, "visor", "Visors of the driver")
    m.side([(1.04, 1.40), (1.12, 1.39), (1.085, 1.46), (1.03, 1.47)], .22, .54, "visor")
    m.box(.66, .88, 1.32, 1.41, .70, .745, "visor")
    for z0, z1 in ((.05, .33), (.35, .63)):
        m.box(.46, 1.00, 1.525, 1.55, z0, z1, "lidm", "Hatches of the driver")
    for x in (.56, .90):
        m.rod((x - .03, 1.545, .04), (x + .03, 1.545, .04), .05, "steel", "Hinges", h=.03)
        m.rod((x - .03, 1.545, .64), (x + .03, 1.545, .64), .05, "steel", h=.03)
    for s in LR:
        m.box(-.24, .20, 1.505, 1.53, *sorted((s * .02, s * .67)), "lidm", "Hatches of the engine")
        for z in (.16, .52):
            m.rod((-.26, 1.53, s * z), (-.20, 1.53, s * z), .07, "steel", "Hinges", h=.025)
        m.box(-.62, -.34, 1.505, 1.52, *sorted((s * .10, s * .62)), "grille", "Air outlets")
    m.hexa([(1.16, 1.262, -.35), (1.42, 1.142, -.35), (1.42, 1.155, -.35), (1.17, 1.275, -.35), (1.16, 1.262, .18), (1.42, 1.142, .18), (1.42, 1.155, .18), (1.17, 1.275, .18)], "lidm", "Hatch over the gearbox")
    # track guards
    gy = lambda x: np.interp(x, (-1.12, 1.71, 1.99), (1.075, 1.19, 1.11))
    for s in LR:
        for x0, x1 in ((-1.12, .30), (.30, 1.71), (1.71, 1.99)):
            m.side([(x0, gy(x0) - .018), (x1, gy(x1) - .018), (x1, gy(x1)), (x0, gy(x0))], *sorted((s * HW, s * W)), "guard", "Track guards")
        m.rod((1.72, 1.20, s * .74), (1.72, 1.20, s * 1.06), .03, "steel", "Hinges of the flaps")
        m.side([(.70, 1.06), (1.80, .92), (1.80, 1.17), (.70, 1.15)], *sorted((s * (HW - .012), s * (HW + .008))), "paint", "Plates beside the nose")
    # fighting compartment: floor over the tracks, upright sides, leaning upper plates
    for s in LR:
        m.box(-2.78, -1.12, 1.085, 1.105, *sorted((s * (HW - .03), s * W)), "floor", "Floor over the tracks")
        m.box(-1.12, -.74, 1.085, 1.105, *sorted((s * (HW - .03), s * .72)), "floor")
    both(m, [(-2.78, 1.09, W), (-1.12, 1.09, W), (-1.12, 1.50, W), (-2.78, 1.50, W)], .022, "armour", "Side plates", inside, louvre=1)
    both(m, [(-1.12, 1.09, W), (-1.12, 1.09, HW), (-1.12, 1.50, HW), (-1.12, 1.50, W)], .022, "armour", "Front of the compartment", inside)
    both(m, [(-.74, 1.09, HW), (-1.12, 1.09, HW), (-1.12, 1.50, HW), (-.74, 1.50, HW)], .022, "armour", None, inside)
    both(m, [(-2.78, 1.50, W), (-1.95, 1.50, W), (-1.95, 2.33, .86), (-2.62, 2.08, .935)], .022, "armour", "Upper side plates", inside, hooks=1)
    both(m, [(-1.95, 1.50, W), (-1.12, 1.50, W), (-1.50, top, .82), (-1.95, 2.33, .86)], .022, "armour", None, inside, hooks=1)
    both(m, [(-1.12, 1.50, W), (-.73, 1.50, .71), (-1.04, top, .39), (-1.50, top, .82)], .022, "armour", "Front plates", inside)
    m.plate([(-2.78, 1.05, -W), (-2.78, 1.05, W), (-2.78, 1.50, W), (-2.78, 1.50, -W)], .022, "armour", "Rear plates", inside)
    both(m, [(-2.78, 1.50, .71), (-2.78, 1.50, W), (-2.62, 2.08, .935), (-2.64, 2.00, .71)], .022, "armour", None, inside)
    m.plate([(-2.78, 1.50, -.70), (-2.78, 1.50, .70), (-2.67, 1.88, .70), (-2.67, 1.88, -.70)], .020, "door", "Rear door", inside)
    for s in LR:
        m.rod((-2.795, 1.50, s * .52), (-2.795, 1.50, s * .34), .05, "steel", "Hinges of the rear door")
        m.rod((-2.75, 1.60, s * .74), (-2.70, 1.78, s * .74), .045, "steel", "Bolts of the rear door")
    m.box(-.80, -.74, 1.50, 1.58, -.66, .66, "paint", "Edge of the engine deck")
    # inside
    m.box(-.78, -.74, .80, 1.50, -HW + .03, HW - .03, "paint", "Wall before the engine")
    m.box(-1.52, -.78, .80, 1.44, -.27, .27, "cast", "Base of the gun")
    for i in range(8):  # a rack of rounds on the left
        round_lying(m, (-2.52 + .155 * i, 1.13, -.95), (.06, 1, .13), .90, .046)
    for y, z in ((1.24, -.865), (1.72, -.80)):
        m.rod((-2.60, y, z), (-1.34, y, z), .02, "steel", "Rack of the rounds", h=.055)
    bin_(m, -1.60, -.84, .80, 1.30, -.67, -.32)
    bin_(m, -2.30, -1.50, 1.105, 1.36, .74, 1.04, "Box for the magazines")
    wireless(m, -2.30, -1.94, 1.52, 1.76, .72, .96, -1)
    wireless(m, -1.90, -1.50, 1.52, 1.74, .72, .96, -1)
    m.box(-2.34, -1.46, 1.48, 1.50, .72, 1.02, "steel", "Shelf of the radio set")
    for x, z in ((-1.86, -.50), (-2.52, -.50), (-2.24, .36)):  # high enough to look over the shield
        seat(m, (x, 2.12, z), floor=.80)
    for s in LR:
        for x, y in ((-1.40, top + .05),):
            m.box(x - .08, x + .08, y - .16, y + .03, *sorted((s * .44, s * .58)), "periscope", "Periscopes", front=1)
        m.rod((-1.60, 2.40, s * .82), (-1.60, 2.57, s * .78), .035, "steel", "Bar over the compartment")
    m.rod((-1.60, 2.57, -.78), (-1.60, 2.57, .78), .035, "steel", "Bar over the compartment")
    # outside
    m.cyl((-2.95, 1.29, -.66), (-2.95, 1.29, .24), .105, .105, 8, "exhaust", "Silencer")
    m.rod((-2.95, 1.29, .24), (-2.95, 1.24, .96), .065, "exhaust")
    m.rod((-2.95, 1.24, .94), (-2.80, 1.24, 1.13), .065, "exhaust")
    m.rod((-2.82, 1.24, 1.125), (-1.84, 1.20, 1.125), .065, "exhaust", only="late")
    m.rod((-2.82, 1.24, 1.125), (-1.84, 1.20, 1.125), .065, "exhaust", only="command")
    m.rod((-2.95, 1.30, -.66), (-2.95, 1.40, -.76), .06, "exhaust")
    for z in (-.50, .08):
        m.rod((-2.95, 1.17, z), (-2.77, 1.17, z), .04, "steel", "Brackets of the silencer", h=.02)
    m.rod((-2.76, .88, 0), (-2.86, .88, 0), .08, "cast", "Tow coupling", h=.06)
    m.rod((-2.84, .95, 0), (-2.84, .79, 0), .045, "steel")
    for s in LR:
        m.rod((-2.60, .66, s * .45), (-2.72, .66, s * .45), .04, "paint", "Towing hooks at the rear", h=.07)
        m.rod((-2.70, .69, s * .45), (-2.70, .57, s * .45), .035, "steel")
    m.rod((-2.74, .92, -.84), (-2.74, .60, -.84), .03, "steel", "Step", h=.025)
    m.rod((-2.74, .92, -.96), (-2.74, .60, -.96), .03, "steel", h=.025)
    m.rod((-2.74, .61, -.985), (-2.74, .61, -.815), .03, "steel")
    for s in LR:  # spare links on the front plates of the compartment
        c, n, u = np.array((-1.075, 1.93, s * .775)), np.array((.66, .43, s * .62)), np.array((-.33, .90, -s * .28))
        spare_links(t, tuple(c + n / np.linalg.norm(n) * .035), tuple(u), tuple(n), 4)
    spare_links(t, (1.22, 1.255, -.53), (.42, -.196, 0), (.43, .90, 0), 7)
    spare_links(t, (1.885, .70, 0), (0, 0, 1), (.97, -.25, 0), 6)
    m.box(.20, .66, 1.13, 1.33, -1.04, -.76, "toolbox", "Tool box")
    m.box(.76, 1.20, 1.15, 1.215, -1.05, -.78, "gripbox", "Box of the ice grips")
    for z0, mat in ((.80, "wood"), (.88, "wood")):
        m.rod((-.30, 1.135, z0 + .10), (.85, 1.19, z0), .032, mat, "Shovel and pickaxe")
    m.rod((.84, 1.20, .80), (1.08, 1.205, .80), .17, "steel", h=.02)
    m.rod((.86, 1.215, .78), (.86, 1.215, 1.02), .05, "steel")
    m.rod((-.60, 1.13, 1.045), (.75, 1.18, 1.045), .028, "steel", "Crowbar")
    for z in (-.92, .92):
        m.rod((-.90, 1.53 if z < 0 else 1.535, z * .80), (.32, 1.55, z * .70), .05, "rodcase", "Cleaning rods")
    m.rod((1.72, .99, -.47), (1.80, 1.06, -.47), .035, "steel", "Notek light")
    m.hexa([(1.72, 1.06, -.55), (1.90, 1.05, -.52), (1.86, 1.11, -.50), (1.74, 1.13, -.52), (1.72, 1.06, -.39), (1.90, 1.05, -.42), (1.86, 1.11, -.44), (1.74, 1.13, -.42)], "notek")
    for s in LR:  # the support of the barrel, folded back on the deck
        m.rod((.30, 1.55, -.40 + s * .15), (.60, 1.60, -.34 + s * .05), .035, "steel", "Travel lock")
        m.rod((.60, 1.60, -.34 + s * .05), (.76, 1.57, -.34 + s * .10), .03, "steel")
    aerial(m, (-1.72, 2.36, .87), 1.5)
    x, y, z = -2.55, 2.06, .97  # star aerial of the command version
    m.cyl((x, y - .12, z), (x, y + .03, z), .04, .03, 6, "cast", "Star aerial", only="command")
    m.rod((x, y, z), (x, 3.25, z), .022, "rod", only="command")
    for a in np.linspace(0, 2 * np.pi, 6)[:-1]:
        m.rod((x, 3.24, z), (x + np.cos(a) * .33, 3.52, z + np.sin(a) * .33), .016, "rod", only="command")
    # smooth sprockets and a single return roller
    for name in ("leftTrackWheelModels", "rightTrackWheelModels"):
        t.sections[name] = [p for p in t.sections[name] if not (p.mat == "roller38" and p.P[:, 0].mean() > .3 * U)]
        for p in t.sections[name]:
            p.smooth = p.mat == "sprocket38"


def mg_mount(t, m, at):
    """Arm of the loose machine gun, in a section of its own because it turns with the weapon."""
    t.sections.setdefault("mountModel", [])
    t.section("mountModel")
    x, y, z = at
    m.cyl((x, y, z), (x, y + .045, z), .035, .03, 6, "steel", "Mount of the machine gun")
    for s in LR:
        m.rod((x, y + .04, z + s * .028), (x, y + .11, z + s * .028), .014, "steel", h=.03)
    t.section("bodyModel")


def build(kind):
    v = tank.build("g")
    t = v.tank
    clear(t, "turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel", *(("gunModel",) if kind == "m" else ()))
    body, gun = Mount(t, (0, 0, 0)), Mount(t, GUN[kind])
    body.section("bodyModel")
    {"139": sdkfz139, "h": ausf_h, "m": ausf_m}[kind](t, body)
    if kind == "139":
        at_guns.pak36r_mount(gun)
        at_guns.pak36r_cradle(gun)
        at_guns.pak36r_barrel(gun)
        at_guns.pak36r_shield(gun)
    else:
        at_guns.pak40_mount(gun)
        at_guns.pak40_cradle(gun)
        at_guns.pak40_barrel(gun)
        at_guns.curved_shield(gun)
    if kind == "m":
        mg_mount(t, body, MG)
    data = at_guns.PAK36R if kind == "139" else at_guns.PAK40
    return SimpleNamespace(kind=kind, tank=t, units=U, parts=t.parts(), path=v.path, links=v.links, trunnion=GUN[kind], mg=MG if kind == "m" else None,
                           bow=None if kind == "m" else v.mg, bore=gun.p(data["muzzle"], data["bore"]), gunscale=1., base=v)


if __name__ == "__main__":
    for kind in sys.argv[1:] or KINDS:
        v = build(kind)
        print("Marder III", kind, "muzzle", v.bore.round(3))
        v.tank.report(ignore=("rod",))
