"""The Flakpanzer 38(t), a 2 cm Flak 38 on the Panzer 38(t), in the metres of our Panzer 38(t): x forward from the axis of its turret, y above the ground, z to the right.

Hull and running gear are those of the finished Marder III Ausf. M with the engine in the middle; the eight-sided fighting compartment at the rear is its own and was measured on the
photographs of the School of Tank Technology. Its upper walls are doors: closed they stand up and protect the crew, open they hang outwards and the gun fires level all round. The front
wall lies forward in both positions, or the level barrel would pass through it. Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import flak_guns
from at_guns import LR, Mount
from flak_guns import FLAK38, flak38_magazine
from open_parts import bin_, clear, seat, strip, wireless

spec = importlib.util.spec_from_file_location("marder_iii_model", HERE.parent / "marder_iii/model.py")
marder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(marder)
tank, both, aerial = marder.tank, marder.both, marder.aerial

U, HW = tank.U, tank.HW
KINDS = ("flakpanzer38t",)
AXIS = -2.08  # of the turntable
GUN = (AXIS - FLAK38["turntable"], 1.92, 0.)  # trunnions
W, LOW, FOLD, TOP = 1.01, 1.09, 1.74, 2.08  # half width of the upright walls, their lower edge, the hinges, upper edge


def turned(points, degrees):
    """The plate with these corners, turned outwards about its first two, the hinges."""
    P = np.array(points, float)
    a = (P[1] - P[0]) / np.linalg.norm(P[1] - P[0])
    r = P - P[0]
    best = None
    for sign in (-1, 1):
        w = np.radians(degrees) * sign
        Q = P[0] + r * np.cos(w) + np.cross(a, r) * np.sin(w) + np.outer(r @ a, a) * (1 - np.cos(w))
        out = np.linalg.norm((Q[2] + Q[3])[[0, 2]] / 2 - (AXIS, 0))
        if best is None or out > best[0]:
            best = out, Q
    return [tuple(q) for q in best[1]]


def walls(m):
    """The hinged upper walls in both positions."""
    F, S, R, B = (-.94, FOLD, .695), (-1.71, FOLD, 1.09), (-2.88, FOLD, 1.09), (-3.29, FOLD, .55)
    f, s, r, b = (-1.05, TOP, .66), (-1.69, TOP, .93), (-2.81, TOP, .93), (-3.17, TOP, .50)
    flip = lambda p: (p[0], p[1], -p[2])
    plates = [([flip(F), F, f, flip(f)], 142, "Front wall"), ([B, flip(B), flip(b), b], 192, "Rear wall")]
    for k in (lambda p: p, flip):
        plates += [([k(F), k(S), k(s), k(f)], 150, "Front corners"), ([k(S), k(R), k(r), k(s)], 192, "Side walls"), ([k(R), k(B), k(b), k(r)], 192, "Rear corners")]
    for section, lowered in (("bodyDoorCloseModel", False), ("bodyDoorOpenModel", True)):
        m.t.sections.setdefault(section, [])
        m.section(section)
        for points, angle, note in plates:
            P, down = np.array(points), lowered or note == "Front wall"
            m.plate(turned(points, angle) if down else points, .020, "armour", f"{note}, {'lowered' if down else 'raised'}", (AXIS, -2. if down else 1.9, 0), riv="tb")
            for u in (.22, .78):  # hinges
                c, d = P[0] + (P[1] - P[0]) * u, (P[1] - P[0]) / np.linalg.norm(P[1] - P[0])
                n = np.cross(d, (0, 1, 0))
                n *= np.sign(n @ (c - (AXIS, FOLD, 0))) * .018
                m.rod(c + n - d * .05, c + n + d * .05, .045, "steel", "Hinges of the walls", h=.035)
    m.section("bodyModel")


def compartment(t, m):
    """Floor, lower walls and what stands inside."""
    inside = (AXIS, 1.8, 0)
    for s in LR:
        m.box(-2.80, -.80, LOW - .005, LOW + .015, *sorted((s * (HW - .03), s * W)), "floor", "Floor over the tracks")
    both(m, [(-2.80, LOW, W), (-.80, LOW, W), (-.80, 1.48, W), (-2.84, 1.48, W)], .022, "armour", "Side plates", inside, riv="tbfk")
    both(m, [(-2.84, 1.48, W), (-1.35, 1.48, W), (-1.71, FOLD, 1.09), (-2.88, FOLD, 1.09)], .022, "armour", "Lower walls, leaning outwards", inside, riv="t")
    both(m, [(-.86, 1.49, .72), (-1.35, 1.48, W), (-1.71, FOLD, 1.09), (-.94, FOLD, .695)], .022, "armour", None, inside, riv="bf")
    m.plate([(-.86, 1.49, -.72), (-.86, 1.49, .72), (-.94, FOLD, .695), (-.94, FOLD, -.695)], .022, "armour", "Front plate of the compartment", inside, riv="b")
    both(m, [(-1.35, 1.47, W), (-.80, 1.47, W), (-.80, 1.47, .70), (-.90, 1.47, .70)], .03, "paint", "Deck before the compartment", (0, 1, 0))
    m.box(-.92, -.74, 1.44, 1.50, -.72, .72, "paint", "Deck before the compartment")
    both(m, [(-.80, LOW, W), (-.80, LOW, HW), (-.80, 1.48, HW), (-.80, 1.48, W)], .022, "paint", "Front of the lower walls", inside)
    m.plate([(-2.80, 1.05, -.72), (-2.80, 1.05, .72), (-3.29, FOLD, .55), (-3.29, FOLD, -.55)], .022, "armour", "Rear plate", inside, riv="tbfk")
    both(m, [(-2.80, 1.05, .70), (-2.80, 1.05, W), (-2.88, FOLD, 1.09), (-3.29, FOLD, .55)], .022, "armour", None, inside, riv="tb")
    # the gun stands on a low hexagonal base
    floor = GUN[1] + FLAK38["floor"]
    m.cyl((AXIS, .80, 0), (AXIS, floor, 0), .40, .34, 6, "cast", "Base of the gun")
    for a in np.linspace(0, 2 * np.pi, 4)[:-1]:
        m.rod((AXIS + np.cos(a) * .58, .81, np.sin(a) * .58), (AXIS + np.cos(a) * .36, 1.02, np.sin(a) * .36), .05, "cast", "Feet of the base")
    # 52 magazines in boxes along the walls, two of them open
    for s in LR:
        z = lambda a, b: sorted((s * a, s * b))
        for x in (-2.72, -2.30):
            bin_(m, x, x + .38, LOW + .015, 1.43, *z(.76, .98), "Boxes of the magazines")
        x0, x1 = -1.88, -1.50
        m.box(x0, x1, LOW + .015, 1.30, *z(.76, .98), "ammobin", "Boxes of the magazines")
        flak38_magazine(m, x0 + .20, 1.32, s * .63, s, "bodyModel", lying=True)
        m.box(x0, x1, 1.30, 1.345, *z(.77, .80), "ammobin")
    for i in range(3):  # ready magazines before the gun
        flak38_magazine(m, -1.02, 1.14 + .065 * i, -.30, 1, "bodyModel", lying=True)
    m.box(-1.16, -.84, 1.07, 1.11, -.34, .10, "ammobin", "Rack of the magazines")
    wireless(m, -1.34, -1.00, LOW + .035, 1.34, .74, .96, -1)
    for s in LR:
        seat(m, (-2.70, 1.28, s * .54), floor=.80)  # below the seat of the gunner, which turns over them
    m.cyl((-1.20, LOW + .015, -.90), (-1.20, 1.44, -.90), .055, .055, 6, "extinguisher", "Fire extinguisher")
    for x in (-1.16, -1.06):
        m.rod((x, 1.13, -.66), (x, 1.44, -.66), .045, "can", "Cans of the barrel oil")


def outside(t, m):
    for s in LR:  # the deck widens towards the compartment, over an opening
        for y0, y1, w, mat in ((1.23, 1.50, 0., "paint"), (1.10, 1.23, .05, "grille")):
            q = [(-.80, y0, .70), (.28, y0, .70), (.28, y1, .70), (-.80, y1, .70), (-.80, y0, W - w), (.28, y0, .75 - w), (.28, y1, .73 - w), (-.80, y1, W - w)]
            m.hexa([(x, y, s * z) for x, y, z in q], mat, "Air ducts beside the engine")
    m.box(-1.92, -.84, 1.12, 1.44, W + .006, W + .014, "grille", "Air grille on the right")
    for i, x in enumerate((-1.92, -1.92, -1.70, -1.70)):
        y = 1.40 - .085 * i
        m.box(x, -.82, y, y + .022, W + .01, W + .06, "steel", "Slats of the air grille")
    for x in (-1.93, -.84):
        m.box(x, x + .02, 1.11, 1.45, W + .01, W + .055, "steel", "Slats of the air grille")
    # exhaust: along the right wall down to a silencer under the rear
    m.rod((-1.66, 1.18, W + .08), (-1.90, 1.14, W + .09), .075, "exhaust", "Exhaust")
    m.rod((-1.88, 1.145, W + .09), (-2.74, .80, W + .09), .075, "exhaust")
    m.rod((-2.72, .805, W + .09), (-2.90, .80, W - .08), .075, "exhaust")
    m.rod((-2.90, .80, W - .06), (-2.93, .90, .44), .075, "exhaust")
    m.cyl((-2.93, .91, -.46), (-2.93, .91, .46), .100, .100, 8, "exhaust", "Silencer")
    m.rod((-2.93, .91, -.46), (-3.02, .93, -.60), .06, "exhaust")
    for z in (-.30, .30):
        m.rod((-2.93, 1.01, z), (-2.80, 1.06, z), .04, "steel", "Brackets of the silencer", h=.02)
    m.rod((-2.50, .62, 0), (-2.72, .62, 0), .08, "cast", "Tow coupling", h=.06)
    m.rod((-2.70, .70, 0), (-2.70, .54, 0), .045, "steel")
    # track guards
    m.box(.32, .84, 1.145, 1.35, -1.03, -.76, "gripbox", "Box of perforated sheet metal")
    m.rod((.34, 1.185, .88), (1.02, 1.215, .86), .032, "wood", "Shovel")
    m.rod((1.00, 1.22, .86), (1.22, 1.225, .86), .17, "steel", h=.02)
    # the support of the barrel on the engine deck
    m.box(-.56, -.44, 1.505, 1.53, -.12, .12, "steel", "Travel lock")
    for s in LR:
        m.rod((-.50, 1.52, s * .07), (-.50, 1.77, s * .055), .035, "steel", "Travel lock")
    aerial(m, (-.90, 1.56, -.80), 1.45)


def shield(m):
    """A shield narrower than that of the towed gun, so that it turns between the walls."""
    m.section("turretModel")
    for s in LR:
        for a, b, x, y, u, v, wa, wb in ((.27, -.28, 0, 0, .41, .06, .54, .54), (.41, .06, 0, 0, .12, .38, .54, .46)):
            outer = [(a, b, s * .12), (u, v, s * .12), (u, v, s * wb), (a, b, s * wa)]
            m.hexa(outer + [(p - .014, q - .006, z) for p, q, z in outer], "shield", "Shield of the 2 cm Flak 38", wing=1)
        m.rod((.05, .0, s * .15), (.37, .08, s * .15), .025, "steel", "Struts of the shield")
    m.box(.28, .294, -.28, -.11, -.12, .12, "shield", "Shield of the 2 cm Flak 38", wing=1)


def high_seat(m):
    """Seat of the gunner on an arm of the turntable, high enough to look over the shield."""
    low = FLAK38["floor"]
    m.section("turretModel")
    m.rod((-.62, low + .075, .42), (-.40, low + .075, .42), .07, "paint", "Seat of the gunner")
    m.rod((-.64, low + .06, .42), (-.80, -.15, .42), .05, "steel")
    m.box(-.97, -.65, -.145, -.105, .27, .57, "leather", "Seat of the gunner")
    m.side([(-1.04, -.02), (-1.01, -.02), (-1.05, .16), (-1.08, .16)], .29, .55, "leather")
    m.rod((-.96, -.12, .42), (-1.04, .02, .42), .03, "steel")
    m.rod((-.40, low + .10, .35), (-.18, low + .16, .35), .08, "steel", "Pedals", h=.02)


def build(kind):
    v = tank.build("g")
    t = v.tank
    clear(t, "turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel", "gunModel")
    body, gun = Mount(t, (0, 0, 0)), Mount(t, GUN)
    body.section("bodyModel")
    marder.ausf_m(t, body)
    strip(t, "Floor over the tracks", "Side plates", "Front of the compartment", "Upper side plates", "Front plates", "Rear plates", "Rear door", "Hinges of the rear door",
          "Bolts of the rear door", "Edge of the engine deck", "Base of the gun", "Ready rounds", "Rack of the rounds", "Ammunition bins", "Box for the magazines", "Radio set",
          "Shelf of the radio set", "Seats of the crew", "Periscopes", "Bar over the compartment", "Travel lock", "Star aerial", "Aerial", "Silencer", "Brackets of the silencer",
          "Tow coupling", "Step", "Air ducts beside the engine", "Tool box", "Box of the ice grips", "Shovel and pickaxe", "Cleaning rods")
    strip(t, "Spare links", where={"Spare links": lambda lo, hi: hi[0] < 0})
    compartment(t, body)
    outside(t, body)
    walls(body)
    flak_guns.flak38_mount(gun, seat=False)
    shield(gun)
    high_seat(gun)
    flak_guns.flak38_rack(gun, -1, 3)
    flak_guns.flak38_cradle(gun)
    flak_guns.flak38_net(gun)
    flak_guns.flak38_gun(gun)
    return SimpleNamespace(kind=kind, tank=t, units=U, parts=t.parts(), path=v.path, links=v.links, trunnion=GUN, mg=None, bow=None, bore=gun.p(FLAK38["muzzle"], 0.),
                           gunscale=1., base=v)


if __name__ == "__main__":
    v = build(KINDS[0])
    print("Flakpanzer 38(t) muzzle", v.bore.round(3))
    v.tank.report(ignore=("rod",))
    print("wrong corners", [p.note for p in v.parts if len(p.P) != 8])
