"""The Panzerjäger I, a 4.7 cm Pak(t) in an open compartment on the Panzer I Ausf. B: x forward, y above the ground, z to the right, in real metres.

build() makes one model with its states, shown by the skins: "early" the first series of 1940 with a shield of five plates, "winter" the same with a spare road wheel on the
shield, "late" the second series with a shield of seven plates, covers over the air openings of the engine and the aerial at the rear, "afrika" the same with jerrycans.
Hull and running gear come from the finished Panzer I, the gun from at_guns.py. Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
sys.path.append(str(HERE.parent / "panzer_i"))
import at_guns
from at_guns import LR, Mount
from open_parts import bin_, can, clear, round_lying, seat, strip, wireless

spec = importlib.util.spec_from_file_location("panzer_i_model", HERE.parent / "panzer_i/model.py")
tank = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tank)

KINDS = ("panzerjaeger1",)
U, HW, FY, FLOOR, ROOF = 16, .635, .957, .56, 1.367
GUN = (-.07, 1.70, .056)  # trunnions, above the axis on which the gun turns
EARLY, LATE = ("early", "winter"), ("late", "afrika")
SY = (1.35, 2.12)  # lower and upper edge of the shield
W = lambda y: .93 - (y - FY) * .14 / (ROOF - FY)
glacis = lambda x: 1.115 - (x - .66) * .358
deck = lambda x: 1.225 - (-.92 - x) * .067
mirror = lambda s, q: [(x, y, s * z) for x, y, z in q]


def hull(m):
    """The tub, open above the floor, and the superstructure of the tank without its roof, as plates."""
    m.section("bodyModel")
    inside = (0., 1.1, 0.)
    m.side([(-1.44, .295), (1.10, .295), (1.10, FLOOR), (-1.44, FLOOR)], -HW, HW, "lower", "Lower hull")
    m.side([(-1.44, FLOOR), (-.60, FLOOR), (-.60, FY), (-1.44, FY)], -HW, HW, "lower", "Lower hull")
    m.side([(-1.86, .59), (-1.44, .295), (-1.44, FY), (-1.97, FY)], -HW, HW, "lower", "Lower hull")
    m.box(-.60, 1.10, FLOOR - .01, FLOOR + .012, -HW + .02, HW - .02, "floor", "Floor")
    for s in LR:
        m.box(-.60, 1.10, FLOOR, FY, *sorted((s * (HW - .02), s * HW)), "lower", "Lower hull", inward=np.array((0, 0, -s)))
        fore = [(.31, FY, W(FY)), (.66, 1.115, .67), (.585, ROOF, .64), (.31, ROOF, W(ROOF))]
        aft = [(-.767, FY, .66), (-.34, FY, W(FY)), (-.34, ROOF, W(ROOF)), (-.60, ROOF, .63)]
        wall = [(-.34, FY, W(FY)), (.31, FY, W(FY)), (.31, ROOF, W(ROOF)), (-.34, ROOF, W(ROOF))]
        fore[0] = (.31, 1.115, W(1.115))
        for q, t in ((fore, .018), (aft, .018), (wall, .018)):
            m.plate(mirror(s, q), t, "paint", "Superstructure", inside)
        m.plate(mirror(s, [(.31, FY, W(FY)), (1.10, FY, .665), (.66, 1.115, .67), (.31, 1.115, W(1.115))]), .016, "paint", "Foot of the superstructure", inside)
        for q, out in ((fore, .125), (aft, .125)):
            q = mirror(s, q)
            m.t.flap(q if s < 0 else [q[1], q[0], q[3], q[2]], -out, out, *((.06, .20) if out and q[0][0] > 0 else (.21, .35)), .025, "visor", "Visors of the superstructure")
        for x in (-.18, .13):  # what is left of the hinges of the hatch
            m.box(x - .03, x + .03, 1.03, 1.10, *sorted((s * (W(1.06) - .005), s * (W(1.06) + .018))), "steel", "Hinges of the former hatch")
    front = [(.66, 1.115, .67), (.66, 1.115, -.67), (.585, ROOF, -.64), (.585, ROOF, .64)]
    m.plate(front, .018, "paint", "Superstructure", inside)
    m.t.flap(front, .20, .585, .015, .165, .035, "cast", "Driver's visor")
    m.t.flap(front, .225, .56, .04, .14, .05, "visor", "Driver's visor")
    m.plate([(1.10, FY, -.665), (1.10, FY, .665), (.66, 1.115, .67), (.66, 1.115, -.67)], .016, "paint", "Foot of the superstructure", inside)
    m.box(-.90, -.62, deck(-.76) - .005, deck(-.76) + .014, -.60, .60, "grille", "Air outlet")
    # a narrow roof carries the shield
    y0, y1 = ROOF - .016, ROOF
    for s in LR:
        for a, b in (((.585, .56), (.31, .70)), ((.31, .70), (-.34, .70)), ((-.34, .70), (-.58, .55))):
            o = {.585: (.76, .57), .31: (.33, .87), -.34: (-.20, .87), -.58: (-.52, .60)}
            p, q = o[a[0]], o[b[0]]
            ring = [(a[0], a[1]), (b[0], b[1]), (q[0], q[1]), (p[0], p[1])]
            m.hexa([(x, y0, s * z) for x, z in ring] + [(x, y1, s * z) for x, z in ring], "paint", "Edge of the roof")
    m.hexa([(x, y0, z) for x, z in ((.53, -.57), (.76, -.57), (.76, .57), (.53, .57))] + [(x, y1, z) for x, z in ((.53, -.57), (.76, -.57), (.76, .57), (.53, .57))], "paint", "Edge of the roof")


def shield(m):
    """The fixed shield: front with the gap for the gun, two corner plates, sides, and in the second series two plates more at the rear."""
    m.section("bodyModel")
    y0, y1 = SY
    inside, t = (-.1, 1.7, 0), .018
    fx = lambda y: .83 - (y - y0) * .35 / (y1 - y0)  # of the front
    fz = lambda y: .55 + (y - y0) * .01
    g0, g1, low, top, notch = GUN[2] - .28, GUN[2] + .28, 1.42, 1.96, -.38

    def front(za, zb, a, b, note=None):
        za, zb = (q if callable(q) else (lambda y, q=q: q) for q in (za, zb))
        m.plate([(fx(a), a, za(a)), (fx(a), a, zb(a)), (fx(b), b, zb(b)), (fx(b), b, za(b))], t, "armour", note, inside)

    front(lambda y: -fz(y), notch, y0, y1, "Shield")
    front(notch, g0, y0, 1.77)
    front(g1, fz, y0, y1)
    front(notch, g1, top, y1)
    front(g0, g1, y0, low)
    for s in LR:
        f = lambda *q: mirror(s, q)
        m.plate(f((fx(y0), y0, fz(y0)), (.33, y0, .90), (.33, y1, .675), (fx(y1), y1, fz(y1))), t, "armour", "Corner plates of the shield", inside)
        m.plate(f((.33, y0, .90), (-.20, y0, .90), (-.18, y1 - .07, .695), (.33, y1, .675)), t, "armour", "Side plates of the shield", inside, only=EARLY)
        m.plate(f((.33, y0, .90), (-.20, y0, .90), (-.20, y1, .675), (.33, y1, .675)), t, "armour", "Side plates of the shield", inside, only=LATE)
        m.plate(f((-.20, y0, .90), (-.58, y0, .61), (-.41, y1, .52), (-.20, y1, .675)), t, "armour", "Rear plates of the shield", inside, only=LATE)
        for x in (-.05, .22):
            m.rod((x, 2.03, s * .707), (x + .05, 2.03, s * .707), .028, "steel", "Hooks of the tarpaulin")
    for z in (-.30, .0, .30):
        m.rod((fx(2.05) + .005, 2.05, z - .025), (fx(2.05) + .005, 2.05, z + .025), .025, "steel", "Hooks of the tarpaulin")
    c, n = np.array((.60, 1.70, .755)), np.array((.66, .30, .69))
    n /= np.linalg.norm(n)
    m.cyl(c + n * .01, c + n * .085, .262, .262, 12, "tyre", "Spare road wheel", up=(0, 1, 0), only="winter")
    m.cyl(c + n * .085, c + n * .12, .06, .045, 8, "steel", only="winter")


def compartment(m):
    """Beam with the gun, seats on the boxes, driver's place, radio set."""
    m.section("bodyModel")
    x, z = GUN[0], GUN[2]
    m.box(x - .13, x + .13, 1.30, 1.37, -.77, .77, "cast", "Beam under the gun")
    m.hexa([(.06, 1.30, z - .10), (.56, 1.27, z - .08), (.56, 1.27, z + .08), (.06, 1.30, z + .10), (.06, 1.37, z - .10), (.56, 1.34, z - .08), (.56, 1.34, z + .08), (.06, 1.37, z + .10)], "cast")
    m.cyl((x, FLOOR, z), (x, 1.30, z), .06, .05, 6, "cast", "Post of the gun")
    for s in LR:
        bin_(m, -.58, -.12, FLOOR + .012, .93, *sorted((s * .21, s * .60)))
        m.box(-.50, -.20, .952, 1.0, *sorted((s * .27, s * .54)), "leather", "Seats of the crew")
        bin_(m, -.30, .24, FY + .012, 1.20, *sorted((s * .64, s * .83)))
    bin_(m, .30, .78, FLOOR + .012, .92, .22, .60)
    for i in range(3):
        round_lying(m, (-.18 + .15 * i, 1.225, .70), (0, 1, 0), .5, .032)
    seat(m, (.28, .80, -.34), floor=FLOOR)
    wireless(m, .62, .84, 1.0, 1.10, .18, .50, 1)
    for z0 in (-.45, -.23):
        m.rod((.74, FLOOR, z0), (.66, .98, z0), .025, "steel", "Steering levers")
    m.box(.58, .61, 1.17, 1.28, -.02, .20, "radio", "Instruments", dials=1)
    m.cyl((-.55, 1.16, -.62), (-.55, 1.38, -.60), .05, .05, 6, "canister", "Gas masks")


def equipment(m):
    m.section("bodyModel")
    # baggage rack of sheet metal over the engine
    xa, xb, top, z = -1.76, -1.28, 1.47, .60
    m.box(xa, xa + .014, deck(xa), top, -z, z, "paint", "Baggage rack")
    for s in LR:
        m.side([(xa, deck(xa)), (xb, deck(xb)), (xb, top - .03), (xa, top)], *sorted((s * (z - .014), s * z)), "paint", "Baggage rack")
    m.rod((-1.66, deck(-1.66) + .075, -.52), (-1.66, deck(-1.66) + .075, .50), .13, "rodcase", "Rolled tarpaulin")
    m.box(-1.56, -1.30, 1.24, 1.38, .22, .52, "bin", "Boxes with belongings", only=("early", "winter", "late"))
    m.box(-1.53, -1.33, 1.24, 1.34, -.50, -.12, "wood", only=("early", "winter", "late"))
    for z0, z1 in ((-.42, -.02), (.02, .42)):  # armoured covers of the second series
        m.hexa([(-1.20, 1.255, z0), (-.97, 1.265, z0), (-.97, 1.265, z1), (-1.20, 1.255, z1), (-1.18, 1.335, z0 + .02), (-.99, 1.335, z0 + .02), (-.99, 1.335, z1 - .02), (-1.18, 1.335, z1 - .02)],
               "paint", "Covers over the air openings", only=LATE)
    for i in range(4):
        can(m, (-1.66 + .172 * i, FY + .012, -.83), 1)
        can(m, (-1.66 + .172 * i, FY + .012, .83), 1)
    for p in m.t.sections["bodyModel"][-16:]:
        p.only = "afrika"
    m.box(-1.72, -1.06, FY + .45, FY + .62, -.97, -.68, "bin", "Box on the jerrycans", only="afrika")
    can(m, (-1.50, 1.235, .30))
    can(m, (-1.50, 1.235, .10))
    can(m, (-1.50, 1.235, -.10))
    can(m, (-1.50, 1.235, -.30))
    for p in m.t.sections["bodyModel"][-8:]:
        p.only = "afrika"
    # spare links across the bow
    for x in (.86, 1.05):
        a, b = x, x + .115
        m.hexa([(a, glacis(a), -.48), (b, glacis(b), -.48), (b, glacis(b), .48), (a, glacis(a), .48), (a + .012, glacis(a) + .034, -.48), (b + .012, glacis(b) + .034, -.48),
                (b + .012, glacis(b) + .034, .48), (a + .012, glacis(a) + .034, .48)], "spare", "Spare track links")
    # aerial of the second series; that of the first lies in its trough on the track guard
    m.cyl((-.50, ROOF, -.78), (-.50, ROOF + .09, -.78), .045, .03, 6, "cast", "Aerial", only=LATE)
    m.box(-.54, -.34, ROOF - .02, ROOF, -.82, -.66, "cast", only=LATE)
    m.rod((-.50, ROOF + .09, -.78), (-.50, 2.75, -.78), .016, "rod", only=LATE)


def build(kind="panzerjaeger1"):
    v = tank.build("b")
    t = v.tank
    strip(t, "Superstructure", "Foot of the superstructure", "Driver's door", "Driver's visor", "Visors of the superstructure", "Roof above the air outlet", "Air outlet", "Lower hull", "Hinges",
          where={"Hinges": lambda a, b: a[0] < 1.3})
    for p in t.sections["bodyModel"]:  # the jerrycans stand where these lie
        if p.note in ("Tool box", "Fire extinguisher", "Jack", "Jack block"):
            p.only = ("early", "winter", "late")
    note = None
    for p in t.sections["bodyModel"]:
        note = p.note or note
        if note == "Jack":
            p.only = ("early", "winter", "late")
    clear(t, "turretModel", "barrelModel", "animBarrelModel", "turretDoorCloseModel", "turretDoorOpenModel")
    body, gun = Mount(t, (0, 0, 0)), Mount(t, GUN)
    hull(body)
    compartment(body)
    shield(body)
    equipment(body)
    at_guns.pak47t_mount(gun)
    at_guns.pak47t_shield(gun)
    at_guns.pak47t_cradle(gun)
    at_guns.pak47t_barrel(gun)
    bore = gun.p(at_guns.PAK47T["muzzle"], 0)
    return SimpleNamespace(kind=kind, tank=t, units=U, parts=t.parts(), TR=v.TR, pitch=v.PITCH, tz=v.TZ, base=v, trunnion=GUN, mg=None, bore=bore, gunscale=1., links=v.links)


if __name__ == "__main__":
    v = build()
    print("Panzerjäger I, muzzle", v.bore.round(3))
    v.tank.report(ignore=("rod",))
    P = np.array(v.TR + v.TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(v.links()) / len(v.tank.sections["fancyTrackModel"]) / 2, 1))
