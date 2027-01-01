"""The Grille, a 15 cm sIG 33 on the Panzer 38(t), in the metres of our Panzer 38(t): x forward from the axis of its turret, y above the ground, z to the right.

build("h") is the Ausf. H with the engine at the rear, build("k") the later Ausf. K with the engine in the middle and the fighting compartment behind it. Hulls and running gear come
from the finished Marder III of the same chassis, the gun from howitzers.py. The Ausf. H was measured on photographs of 1945 from the side.
Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import howitzers
from at_guns import LR, Mount
from czech_parts import spare_links
from open_parts import bin_, clear, seat, strip, wireless

spec = importlib.util.spec_from_file_location("marder_iii_model", HERE.parent / "marder_iii/model.py")
marder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(marder)
tank, both, aerial = marder.tank, marder.both, marder.aerial

U, G, HW = tank.U, tank.G, tank.HW
KINDS = ("h", "k")
GUN = {"h": (.40, 1.96, 0.), "k": (-1.43, 2.19, 0.)}  # trunnions


def shell_standing(m, c, lean=(0, 0), note="Ready rounds"):
    """A 15 cm shell that stands on its base at c; lean: how far its tip lies off in x and z."""
    x, y, z = c
    a, b = lean
    m.cyl((x, y, z), (x + a * .6, y + .36, z + b * .6), .075, .075, 6, "shellhe", note)
    m.cyl((x + a * .6, y + .36, z + b * .6), (x + a, y + .59, z + b), .072, .022, 6, "shellhe")


def bow_shield(m, x0, x1, y0, y1, w):
    """Plates on both sides of the barrel that turn with the gun and close the gap in front. x0, x1: behind and ahead at the lower edge."""
    m.section("turretModel")
    for s in LR:
        m.hexa([(x, y, s * z) for x, y, z in ((x0, y0, w), (x1, y0, w), (x1 - .09, y1, w), (x0 - .06, y1, w), (x0, y0, w + .02), (x1, y0, w + .02), (x1 - .09, y1, w + .02), (x0 - .06, y1, w + .02))],
               "shield", "Plates beside the barrel")
    m.hexa([(x1 - .02, y0, -w), (x1, y0, -w), (x1 - .03, y0 + .34, -w), (x1 - .05, y0 + .34, -w), (x1 - .02, y0, w), (x1, y0, w), (x1 - .03, y0 + .34, w), (x1 - .05, y0 + .34, w)],
           "shield", "Plate under the cradle")


# ------------------------------------------------------------------ Ausf. H
def ausf_h(t, m):
    marder.old_hull(t, m, "h")
    strip(t, "Crew compartment", "Sides of the crew compartment", "Visors of the front", "Ball mount of the bow MG", "Visor in the right side", "Box at the rear")
    inside, top = (-.2, 1.6, 0), 2.40
    # corners of the compartment: x and half width at the lower and the upper edge, heights of both edges
    A, B, C, D = (1.17, .70, 1.02, .665), (.56, 1.05, .53, .945), (-.70, 1.05, -.70, .96), (-1.44, .99, -1.42, .915)
    ya, yb, yc, yd = 1.10, 1.19, 1.20, 1.23
    ua, ub, uc, ud = top, 2.33, 2.16, 2.03
    lo = lambda c, y: (c[0], y, c[1])
    up = lambda c, y: (c[2], y, c[3])
    both(m, [lo(B, yb), lo(A, yb), up(A, ua), up(B, ub)], .022, "armour", "Side plates", inside, riv="tbfk")
    both(m, [lo(C, yc), lo(B, yb), up(B, ub), up(C, uc)], .022, "armour", "Middle side plates", inside, riv="tbfk", marks=1)
    both(m, [lo(D, yd), lo(C, yc), up(C, uc), up(D, ud)], .022, "armour", "Rear side plates", inside, riv="tbfk")
    # front plate: two halves beside the gun, the left one with the opening for the sight
    slot = .285
    fx = lambda y: 1.17 - (y - ya) * .15 / (top - ya)
    m.plate([(fx(ya), ya, slot), (fx(ya), ya, .70), (fx(ua), ua, .665), (fx(ua), ua, slot)], .025, "armour", "Front plates", inside, riv="tbk")
    m.plate([(fx(ya), ya, -.70), (fx(ya), ya, -slot), (fx(2.22), 2.22, -slot), (fx(2.22), 2.22, -.67)], .025, "armour", "Front plates", inside, riv="bk")
    m.plate([(fx(2.22), 2.22, -.67), (fx(2.22), 2.22, -.56), (fx(ua), ua, -.56), (fx(ua), ua, -.665)], .025, "armour", None, inside)
    m.plate([(fx(2.22), 2.22, -.40), (fx(2.22), 2.22, -slot), (fx(ua), ua, -slot), (fx(ua), ua, -.40)], .025, "armour", None, inside)
    m.plate([(fx(ya), ya, -slot), (fx(ya), ya, slot), (fx(1.50), 1.50, slot), (fx(1.50), 1.50, -slot)], .025, "armour", None, inside)
    z0, z1 = .36, .63  # the driver sits on the right, with a visor ahead and a slit to the side
    m.side([(fx(1.34) - .01, 1.34), (fx(1.34) + .05, 1.34), (fx(1.47) + .05, 1.47), (fx(1.47) - .01, 1.47)], z0, z1, "visor", "Visor of the driver")
    m.rod((.94, 1.37, .855), (.82, 1.37, .925), .05, "visor", "Visor in the right side", h=.10)
    # floor over the track guards and its edge on the hull
    for s in LR:
        q = [(-1.44, 1.19, HW - .02), (1.14, 1.11, HW - .02), (1.14, 1.13, HW - .02), (-1.44, 1.21, HW - .02), (-1.44, 1.19, .98), (.56, 1.15, 1.03), (.56, 1.17, 1.03), (-1.44, 1.21, .98)]
        m.hexa([(x, y, s * z) for x, y, z in q], "floor", "Floor over the tracks")
        m.box(-.73, 1.10, 1.05, 1.16, *sorted((s * (HW - .03), s * HW)), "paint", "Edge of the hull")
    # rear: two hatches hinged on the side plates and a fixed plate with spare links between them
    for s in LR:
        q = [(-1.44, yd, .99), (-1.50, 1.43, .93), (-1.68, 1.52, .36), (-1.72, 1.52, .25), (-1.64, 1.99, .25), (-1.42, ud, .915)]
        m.plate([(x, y, s * z) for x, y, z in (q[1], q[2], (-1.60, 2.00, .36), q[5])], .020, "door", "Rear hatches", inside)
        m.plate([(x, y, s * z) for x, y, z in (q[0], q[1], (-1.50, 1.43, .90), (-1.49, yd, .86))], .020, "armour", None, inside)
        for y in (1.36, 1.86):
            m.rod((-1.45, y, s * .965), (-1.45, y + .10, s * .955), .05, "steel", "Hinges of the rear hatches")
    m.plate([(-1.68, 1.45, -.36), (-1.68, 1.45, .36), (-1.60, 2.00, .36), (-1.60, 2.00, -.36)], .020, "armour", "Plate between the hatches", inside, riv="fk")
    spare_links(t, (-1.665, 1.70, 0), (0, 0, 1), (-.99, .14, 0), 5)
    # inside
    m.box(-.14, .84, 1.09, 1.13, -.27, .27, "cast", "Base of the gun")
    bin_(m, -1.30, -.52, 1.44, 1.72, -.25, .25, "Box with six rounds")
    m.box(-1.14, -.80, 1.742, 1.80, -.16, .16, "toolbox", "Box for spare parts")
    for z, h in ((.56, .30), (.70, .24)):  # the charges stand on the right behind the front plate
        m.box(.28, .86 - (z - .56), 1.13, 1.13 + .48 + h, z - .065, z + .065, "ammobin", "Boxes of the charges")
    for i in range(4):
        shell_standing(m, (.14 - .17 * i, 1.19, .895), (0, -.035))
        shell_standing(m, (-.60 - .17 * i, 1.215, .880), (0, -.030)) if i < 3 else None
    for i in range(2):
        shell_standing(m, (.62 - .18 * i, 1.15, -.80 - .05 * i), (0, .02))
    m.rod((.22, 1.58, .945), (-1.05, 1.60, .925), .02, "steel", "Rack of the rounds", h=.05)
    wireless(m, -.44, -.04, 1.42, 1.66, -.94, -.70, 1)
    m.box(-.48, 0, 1.40, 1.42, -.97, -.68, "steel", "Shelf of the radio set")
    m.box(-.44, -.04, 1.66, 1.75, -.94, -.72, "toolbox", "Converters")
    for s in LR:  # platforms on both sides of the engine deck
        m.box(-1.46, -.74, 1.235, 1.255, *sorted((s * .28, s * .96)), "floor", "Platforms beside the engine")
    for x, y, z in ((-.20, 1.62, -.52), (-.34, 1.62, .52), (-1.10, 1.70, -.60)):
        seat(m, (x, y, z), floor=1.09)
    m.box(.62, .86, 1.72, 1.80, .30, .50, "radio", "Instruments of the driver", dials=1)
    # bar that carries the canvas, aerials
    for s in LR:
        m.rod((-.06, 2.20, s * .93), (-.06, 2.50, s * .80), .03, "steel", "Bar over the compartment")
        m.rod((.30, 2.28, s * .935), (.30, 2.62, s * .92), .028, "steel", "Posts of the canvas")
    m.rod((-.06, 2.50, -.81), (-.06, 2.50, .81), .03, "steel", "Bar over the compartment")
    m.rod((-1.60, 1.98, 0), (-1.60, 2.42, 0), .03, "steel", "Posts of the canvas")
    aerial(m, (.02, 2.16, -1.0), 1.55)
    # outside: support of the barrel on the bow
    x = 1.50
    for s in LR:
        m.rod((x, 1.0, s * .15), (x + .04, 1.66, s * .10), .045, "steel", "Travel lock")
        m.rod((x - .10, .99, s * .44), (x + .01, 1.36, s * .13), .035, "steel")
    m.rod((x - .10, .99, -.50), (x - .10, .99, .50), .04, "steel", "Travel lock")
    m.rod((x + .02, 1.38, -.13), (x + .02, 1.38, .13), .035, "steel")
    m.box(x - .02, x + .10, 1.64, 1.685, -.16, .16, "steel")
    for a, x0 in ((-1, -1.90), (1, -1.90)):
        spare_links(t, (x0, tank.guard_y(x0) + .005, a * .90), (1, 0, 0), (0, 1, 0), 3)


# ------------------------------------------------------------------ Ausf. K
def ausf_k(t, m):
    marder.ausf_m(t, m)
    strip(t, "Upper side plates", "Front plates", "Rear plates", "Rear door", "Hinges of the rear door", "Bolts of the rear door", "Base of the gun", "Ready rounds", "Rack of the rounds",
          "Ammunition bins", "Box for the magazines", "Radio set", "Shelf of the radio set", "Seats of the crew", "Periscopes", "Bar over the compartment", "Travel lock", "Star aerial",
          "Aerial", "Cleaning rods")
    strip(t, "Spare links", where={"Spare links": lambda lo, hi: hi[0] < 0})
    inside, W, top = (-1.9, 1.7, 0), 1.075, 2.44
    F, H, K, L, Q = (-.72, 1.50, W), (-.88, top, .83), (-1.74, top, .865), (-2.60, 2.08, .95), (-2.69, 1.93, .975)
    slot = .285
    both(m, [(-1.60, 1.50, W), F, H, (-1.60, top, .862)], .022, "armour", "Upper side plates", inside, riv="tbfk")
    both(m, [(-2.78, 1.50, W), (-1.60, 1.50, W), (-1.60, top, .862), K], .022, "armour", None, inside, riv="b")
    both(m, [(-2.78, 1.50, W), K, L, Q], .022, "armour", None, inside)
    both(m, [F, (-.38, 1.50, slot), (-.62, top, slot), H], .022, "armour", "Front plates", inside, riv="tbfk")
    both(m, [(-1.12, 1.48, W), (-.72, 1.48, W), (-.38, 1.48, slot), (-1.12, 1.48, slot)], .03, "paint", "Deck before the compartment", (0, 1, 0))
    both(m, [(-1.12, 1.09, W), (-.72, 1.14, W - .02), (-.72, 1.50, W), (-1.12, 1.50, W)], .022, "armour", "Side plates", inside)
    both(m, [(-.72, 1.14, W - .02), (-.60, 1.14, .74), (-.60, 1.50, .74), (-.72, 1.50, W)], .022, "armour", None, inside)
    m.plate([(-2.78, 1.05, -W), (-2.78, 1.05, W), (-2.78, 1.50, W), (-2.78, 1.50, -W)], .022, "armour", "Rear plates", inside)
    both(m, [(-2.78, 1.50, .72), (-2.78, 1.50, W), Q, (-2.69, 1.93, .72)], .022, "armour", None, inside)
    m.plate([(-2.78, 1.50, -.71), (-2.78, 1.50, .71), (-2.69, 1.93, .71), (-2.69, 1.93, -.71)], .020, "door", "Rear door", inside)
    for s in LR:
        m.rod((-2.795, 1.50, s * .56), (-2.795, 1.50, s * .38), .05, "steel", "Hinges of the rear door")
        m.rod((-2.76, 1.60, s * .76), (-2.72, 1.80, s * .76), .045, "steel", "Bolts of the rear door")
    # inside
    m.box(-2.06, -.98, .80, .85, -.27, .27, "cast", "Base of the gun")
    for i in range(6):
        shell_standing(m, (-1.18 - .17 * i, 1.105, .935), (0, -.035))
    for z in (-.36, -.18, 0, .18, .36):
        shell_standing(m, (-2.62, .80, z), (.02, 0))
    m.rod((-1.10, 1.50, .985), (-2.12, 1.50, .985), .02, "steel", "Rack of the rounds", h=.05)
    m.rod((-2.53, 1.20, -.46), (-2.53, 1.20, .46), .02, "steel", h=.05)
    for x0, x1, y in ((-1.54, -.98, 2.10), (-2.14, -1.58, 2.04)):  # charges in boxes along the upper edge
        m.box(x0, x1, y, y + .19, .70, .84, "ammobin", "Boxes of the charges")
    m.box(-2.56, -2.26, 1.105, 1.42, .74, 1.02, "ammobin", "Boxes of the charges")
    wireless(m, -2.02, -1.62, 1.56, 1.80, -.96, -.72, 1)
    wireless(m, -2.02, -1.62, 1.82, 2.02, -.92, -.72, 1)
    m.box(-2.06, -1.58, 1.54, 1.56, -1.02, -.70, "steel", "Shelf of the radio set")
    bin_(m, -2.60, -2.14, 1.105, 1.38, -1.03, -.74, "Tool box inside")
    m.cyl((-1.20, 1.11, -.93), (-1.20, 1.46, -.93), .055, .055, 6, "extinguisher", "Fire extinguisher")
    for x, z in ((-1.98, -.52), (-2.02, .52), (-2.42, 0)):
        seat(m, (x, 1.74 if z else 1.60, z), floor=.80)
    x = -1.95
    for s in LR:
        m.rod((x, 2.28, s * .88), (x, 2.56, s * .80), .03, "steel", "Bar over the compartment")
        m.rod((-1.05, top - .04, s * .80), (-1.05, 2.60, s * .78), .028, "steel", "Posts of the canvas")
    m.rod((x, 2.56, -.81), (x, 2.56, .81), .03, "steel", "Bar over the compartment")
    # outside
    for s in LR:
        m.rod((.28, 1.53, s * .36), (.46, 1.62, s * .06), .035, "steel", "Travel lock")
        m.rod((.42, 1.62, s * .05), (.52, 1.86, s * .13), .04, "steel")
    m.rod((.28, 1.53, -.44), (.28, 1.53, .44), .04, "steel")
    m.rod((-.56, 1.535, -.92), (.16, 1.545, -.62), .05, "rodcase", "Cleaning rods")
    aerial(m, (-1.30, 2.36, -.90), 1.5)


def build(kind):
    v = tank.build("g")
    t = v.tank
    clear(t, "turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel", "gunModel")
    body, gun = Mount(t, (0, 0, 0)), Mount(t, GUN[kind])
    body.section("bodyModel")
    {"h": ausf_h, "k": ausf_k}[kind](t, body)
    floor = {"h": 1.13, "k": .85}[kind] - GUN[kind][1]
    howitzers.sig33_mount(gun, floor=floor, rear=-.50)
    howitzers.sig33_cradle(gun)
    howitzers.sig33_barrel(gun)
    if kind == "h":
        bow_shield(gun, .60, .80, -.46, .36, .225)
    else:
        bow_shield(gun, .72, 1.02, -.68, .16, .225)
    data = howitzers.SIG33
    return SimpleNamespace(kind=kind, tank=t, units=U, parts=t.parts(), path=v.path, links=v.links, trunnion=GUN[kind], mg=None, bow=None, bore=gun.p(data["muzzle"], data["bore"]),
                           gunscale=1., base=v)


if __name__ == "__main__":
    for kind in sys.argv[1:] or KINDS:
        v = build(kind)
        print("Grille", kind, "muzzle", v.bore.round(3))
        v.tank.report(ignore=("rod",))
