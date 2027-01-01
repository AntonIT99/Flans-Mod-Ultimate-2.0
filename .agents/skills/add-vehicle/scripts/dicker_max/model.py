"""Dicker Max, the 10.5 cm K 18 on the hull of the Panzer IV, in the metres of our Panzer IV: x forward from the axis of its turret, y above the ground, z to the right.

Running gear, guards and the lower hull come from the finished Ausf. E. States: factory (first muzzle brake with two swollen chambers), front (changed brake, boxes for
ammunition beside both compartments in front), rebuilt (spare links beside the gun and new headlights, the second vehicle only).
Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import heavy_guns
from at_guns import LR, Mount
from open_parts import bin_, clear, keep, round_lying, seat, wireless

spec = importlib.util.spec_from_file_location("panzer_iv_early_model", HERE.parent / "panzer_iv_early/model.py")
early = importlib.util.module_from_spec(spec)
spec.loader.exec_module(early)

KINDS = ("dicker_max",)
STATES = ("factory", "front", "rebuilt")
SHIFT = (-.10, -.015, 0.)  # the upper works were measured from another origin
GUN = (.546, 1.919, 0.)
HW, FY, DY = .925, 1.235, .885


def both(m, points, d, material, note, inside, **extra):
    for s in LR:
        m.plate([(x, y, s * z) for x, y, z in points], d, material, note, inside, **extra)


def hull(t, m):
    """Hull in the metres of the Panzer IV."""
    m.side([(-1.66, .395), (2.02, .395), (2.02, DY), (-1.66, DY)], -HW, HW, "paint", "Lower hull", seam=1)
    m.side([(-2.135, .49), (-1.66, .395), (-1.66, DY), (-2.155, DY)], -HW, HW, "paint", "Lower hull")
    m.side([(2.02, .395), (2.62, .395), (2.80, .50), (2.02, .80)], -HW, HW, "paint", "Nose")
    m.side([(2.02, .80), (2.80, .50), (2.895, 1.15), (2.02, 1.20)], -HW, HW, "paint", "Nose")
    m.side([(2.02, 1.20), (2.895, 1.15), (2.88, 1.225), (2.02, 1.29)], -HW, HW, "paint", "Deck over the gearbox")
    m.side([(.90, DY), (2.02, DY), (2.02, 1.29), (.90, 1.335)], -HW, HW, "paint", "Deck over the gearbox")
    m.box(-.85, .90, DY, 1.32, -HW, HW, "deck3", "Engine compartment", engine=1)
    m.pair([(-2.155, DY), (-.85, DY), (-.85, FY), (-2.175, FY)], HW - .025, HW, "paint", "Sides of the tub")
    m.box(-2.16, -.85, DY, DY + .015, -HW + .025, HW - .025, "floor", "Floor")
    for s in LR:
        m.box(-2.34, .70, FY + .012, FY + .024, *sorted((s * (HW - .03), s * 1.0)), "floor", "Floor over the tracks")
        m.box(-2.34, -.15, FY + .012, FY + .024, *sorted((s * 1.0, s * 1.185)), "floor")
        m.hexa([(x, y, s * z) for y in (FY + .012, FY + .024) for x, z in ((-.15, .99), (.50, .99), (.50, 1.0), (-.15, 1.185))], "floor")
        m.box(-.62, -.20, 1.32, 1.335, *sorted((s * .36, s * .80)), "grille", "Hatches of the engine deck")
        m.side([(2.10, 1.272), (2.74, 1.225), (2.74, 1.245), (2.10, 1.292)], *sorted((s * .50, s * .88)), "paint", "Hatches over the brakes")
        for x in (2.25, 2.58):
            m.rod((x - .05, 1.30 - (x - 2.02) * .075, s * .49), (x + .05, 1.30 - (x - 2.02) * .075, s * .49), .04, "steel", "Hinges", h=.03)
        m.side([(2.80, .60), (2.98, .68), (2.99, .80), (2.84, .86)], *sorted((s * .70, s * .77)), "cast", "Towing eyes")
        m.rod((2.94, .74, s * .65), (2.94, .74, s * .82), .05, "steel")


def upper(t, b, m):
    """Upper works, in the metres of the reference."""
    inside, d = (-1.0, 1.7, 0), .020
    for s in LR:  # both compartments in front: the driver on the left, a dummy on the right
        m.hexa([(.80, 1.30, s * .33), (1.60, 1.30, s * .33), (1.50, 1.73, s * .33), (.80, 1.73, s * .33), (.80, 1.25, s * .925), (1.61, 1.25, s * .925), (1.50, 1.73, s * .925), (.80, 1.73, s * .925)], "paint",
               "Compartment of the driver")
        m.box(.92, 1.39, 1.725, 1.752, *sorted((s * .41, s * .85)), "hatch", "Hatches of the driver")
        m.rod((1.02, 1.765, s * .46), (1.02, 1.765, s * .64), .03, "steel", "Handles")
        m.side([(1.55, 1.42), (1.66, 1.42), (1.62, 1.54), (1.53, 1.54)], *sorted((s * .38, s * .88)), "visor", "Visors")
        m.box(1.0, 1.26, 1.48, 1.60, *sorted((s * .92, s * .955)), "visor", "Visors")
    m.side([(1.53, 1.52), (1.68, 1.50), (1.66, 1.53), (1.52, 1.57)], -.90, -.36, "visor")
    # lower plates stand upright, the upper ones lean in
    both(m, [(-2.25, 1.25, 1.20), (0, 1.25, 1.20), (0, 1.73, 1.20), (-2.28, 1.73, 1.20)], d, "armour", "Lower side plates", inside, riv="b")
    both(m, [(0, 1.25, 1.20), (.81, 1.25, .92), (.81, 1.73, .92), (0, 1.73, 1.20)], d, "armour", None, inside, riv="b")
    both(m, [(-2.28, 1.73, 1.20), (0, 1.73, 1.20), (-.10, 2.50, .90), (-2.15, 2.13, 1.04)], d, "armour", "Upper side plates", inside)
    both(m, [(0, 1.73, 1.20), (.82, 1.73, .92), (.68, 2.40, .71), (-.10, 2.50, .90)], d, "armour", None, inside)
    both(m, [(.82, 1.73, .30), (.82, 1.73, .92), (.68, 2.40, .71), (.68, 2.40, .30)], d, "armour", "Front plate", inside)
    m.plate([(.71, 2.27, -.30), (.71, 2.27, .30), (.68, 2.40, .30), (.68, 2.40, -.30)], d, "armour", None, inside)
    m.plate([(.82, 1.28, -.33), (.82, 1.28, .33), (.82, 1.73, .33), (.82, 1.73, -.33)], d, "armour", None, inside)
    for s in LR:  # the sides of the opening for the gun, up to the mantlet
        m.side([(.80, 1.60), (1.02, 1.60), (.84, 2.22), (.70, 2.27)], *sorted((s * .285, s * .305)), "armour", "Frame of the gun opening")
    m.hexa([(.70, 2.255, -.305), (.84, 2.20, -.305), (.84, 2.22, -.305), (.70, 2.275, -.305), (.70, 2.255, .305), (.84, 2.20, .305), (.84, 2.22, .305), (.70, 2.275, .305)], "armour")
    m.plate([(-.10, 2.50, -.90), (.68, 2.40, -.71), (.68, 2.40, .71), (-.10, 2.50, .90)], d, "armour", "Roof", (0, 1, 0), roof=1)
    both(m, [(-.10, 2.50, .90), (-.10, 2.50, .40), (-.76, 2.36, .78), (-.76, 2.38, .97)], .012, "armour", None, (0, 1, 0), roof=1)
    m.plate([(-2.23, .88, -.925), (-2.23, .88, .925), (-2.25, 1.25, .925), (-2.25, 1.25, -.925)], d, "armour", "Rear plates", inside)
    m.plate([(-2.25, 1.25, -1.20), (-2.25, 1.25, 1.20), (-2.28, 1.73, 1.20), (-2.28, 1.73, -1.20)], d, "armour", None, inside)
    m.plate([(-2.28, 1.73, -1.20), (-2.28, 1.73, 1.20), (-2.15, 2.13, 1.04), (-2.15, 2.13, -1.04)], d, "armour", None, inside)
    for s in LR:
        m.plate([(-2.252, .92, s * .42), (-2.252, .92, s * .86), (-2.275, 1.50, s * .86), (-2.275, 1.50, s * .42)], .015, "door", "Rear doors", inside, leaf=s)
        for y in (1.05, 1.38):
            m.rod((-2.285, y - .05, s * .87), (-2.285, y + .05, s * .87), .05, "steel", "Hinges of the rear doors")
        m.rod((-2.285, 1.25, s * .48), (-2.285, 1.35, s * .48), .03, "steel", "Handles of the rear doors")
    # box with a spare wheel between the doors, rolled tarpaulin above
    m.box(-2.60, -2.25, .84, 1.30, -.30, .30, "toolbox", "Box at the rear")
    for a, e in ((.02, .10), (.12, .20)):
        t.cyl(m.p(-2.60 - a, 1.06, 0), m.p(-2.60 - e, 1.06, 0), .235, .235, 12, "tyre", "Spare road wheels")
    t.cyl(m.p(-2.80, 1.06, 0), m.p(-2.82, 1.06, 0), .085, .06, 6, "hub")
    m.cyl((-2.36, 1.92, -.98), (-2.36, 1.92, .98), .13, .13, 8, "canvas", "Rolled tarpaulin", flat=1)
    for z in (-.70, 0, .70):
        m.rod((-2.36, 1.785, z), (-2.36, 2.055, z), .28, "leather", "Straps", h=.03)
    for y in (1.79, 1.86):
        m.rod((-2.52, y, -.82), (-2.52, y, .70), .035, "rodcase", "Cleaning rods")
    for s in LR:
        m.rod((-2.27, 1.76, s * .62), (-2.55, 1.76, s * .62), .035, "steel", "Holders of the tarpaulin")
    # right guard: silencer, jack, box, towing cable on the plate; left guard: tools
    m.cyl((-2.0, 1.345, 1.31), (-.36, 1.345, 1.31), .088, .088, 8, "exhaust", "Silencer", flat=1)
    m.rod((-2.0, 1.345, 1.31), (-2.14, 1.33, 1.31), .06, "exhaust")
    m.box(-.30, -.06, 1.25, 1.43, 1.20, 1.40, "exhaust", "Box of the exhaust")
    for x in (-1.78, -.52):
        m.rod((x, 1.25, 1.31), (x, 1.44, 1.31), .20, "steel", "Brackets of the silencer", h=.03)
    m.box(.03, .14, 1.25, 1.42, 1.24, 1.38, "steel", "Jack")
    m.rod((.14, 1.33, 1.31), (.62, 1.33, 1.31), .12, "tool")
    m.rod((.62, 1.33, 1.31), (.78, 1.33, 1.31), .15, "steel")
    m.box(.92, 1.26, 1.25, 1.35, 1.02, 1.36, "toolbox", "Tool box", only=("factory", "rebuilt"))
    for (xa, ya), (xb, yb) in (((-.16, 2.36), (-1.0, 2.05)), ((-1.0, 2.05), (-2.10, 1.98)), ((-2.10, 1.98), (-2.16, 1.88)), ((-2.16, 1.88), (-1.1, 1.93)), ((-1.1, 1.93), (-.16, 2.20)), ((-.16, 2.20), (-.16, 2.36))):
        z = lambda x, y: 1.20 - (y - 1.73) * (.39 if x > -1 else .40) + .035
        m.rod((xa, ya, z(xa, ya)), (xb, yb, z(xb, yb)), .045, "cable", "Towing cable")
    m.rod((-1.30, 1.275, -1.31), (.0, 1.275, -1.31), .035, "steel", "Track tool")
    m.cyl((-.98, 1.262, -1.31), (-.98, 1.30, -1.31), .06, .06, 6, "steel", flat=1)
    m.rod((.12, 1.275, -1.35), (.72, 1.275, -1.35), .035, "wood", "Axe")
    m.box(.72, .82, 1.25, 1.29, -1.40, -1.22, "steel")
    m.rod((-2.05, 1.275, -1.36), (-1.40, 1.275, -1.36), .04, "wood", "Hammer")
    m.rod((-1.0, 1.44, -1.225), (.10, 1.44, -1.225), .035, "wood", "Shovel")
    m.box(-.02, .22, 1.34, 1.54, -1.235, -1.205, "steel")
    m.rod((1.02, 1.32, -1.06), (1.42, 1.32, -1.06), .10, "extinguisher", "Fire extinguisher", only=("factory", "rebuilt"))
    for s in LR:  # sheet metal boxes for more ammunition, two on each other
        for y in (1.25, 1.43):
            m.box(.95, 1.72, y, y + .165, *sorted((s * .98, s * 1.41)), "toolbox", "Boxes for ammunition", only="front")
            m.box(1.30, 1.36, y + .05, y + .13, *sorted((s * 1.41, s * 1.425)), "steel", only="front")
    # lights
    m.rod((2.52, 1.24, -1.18), (2.52, 1.35, -1.18), .035, "paint", "Headlight", only=("factory", "front"))
    m.cyl((2.45, 1.41, -1.18), (2.52, 1.41, -1.18), .045, .08, 8, "lamp", only=("factory", "front"))
    m.cyl((2.52, 1.41, -1.18), (2.60, 1.41, -1.18), .08, .08, 8, "lamp", lens=1, only=("factory", "front"))
    for s in LR:
        m.rod((2.52, 1.24, s * 1.18), (2.52, 1.33, s * 1.18), .035, "paint", "Armoured headlights", only="rebuilt")
        m.box(2.44, 2.56, 1.32, 1.43, s * 1.18 - .05, s * 1.18 + .05, "paint", only="rebuilt")
        m.cyl((2.56, 1.375, s * 1.18), (2.60, 1.375, s * 1.18), .042, .042, 6, "lamp", lens=1, only="rebuilt")
    m.hexa([(2.72, 1.25, -.52), (2.96, 1.24, -.50), (2.90, 1.33, -.48), (2.74, 1.36, -.50), (2.72, 1.25, -.34), (2.96, 1.24, -.36), (2.90, 1.33, -.38), (2.74, 1.36, -.36)], "notek", "Notek light")
    # travel lock, lowered on the deck
    for s in LR:
        m.rod((2.86, 1.295, s * .27), (1.98, 1.385, s * .13), .05, "steel", "Travel lock", h=.04)
        m.box(2.80, 2.92, 1.24, 1.32, *sorted((s * .22, s * .32)), "steel")
        m.rod((1.98, 1.385, s * .13), (1.78, 1.40, s * .10), .04, "steel")
    m.rod((2.28, 1.36, -.18), (2.28, 1.36, .18), .035, "steel")
    m.rod((1.98, 1.385, -.13), (1.98, 1.385, .13), .04, "steel")
    m.rod((1.78, 1.40, -.11), (1.78, 1.40, .11), .04, "steel")
    # spare links of the rebuilt vehicle on both sides of the gun and on the guards
    before = len(t.sections["bodyModel"])
    for s in LR:
        b.spare(tuple(m.p(.785, 2.04, s * .575)), (-.14, .67, 0), (.67, .14, 0), 4, wide=.36, step=.133)
        b.spare(tuple(m.p(2.02, 1.25, s * 1.18)), (1, 0, 0), (0, 1, 0), 3, wide=.38, step=.13)
    for p in t.sections["bodyModel"][before:]:
        p.only = "rebuilt"
    # roof: periscopes of gunner and commander, covers
    m.rod((.25, 2.45, -.43), (.25, 2.53, -.43), .18, "steel", "Opening of the gun sight", h=.02)
    for z in (.50, .57):
        m.cyl((.26, 2.44, z), (.26, 2.53, z), .035, .035, 6, "periscope", "Periscopes", front=1)
    m.rod((-.12, 2.50, -.88), (-.12, 2.50, .88), .035, "steel", "Edge of the roof")
    for s in LR:
        m.rod((-2.13, 2.12, s * 1.01), (-.12, 2.49, s * .875), .03, "steel", "Tarpaulin rail", h=.02)
        for x in (-1.75, -.95):
            m.rod((x, 1.27, s * 1.165), (x, 1.73, s * 1.165), .045, "paint", "Ribs", h=.045)
            m.rod((x, 1.73, s * 1.165), (x, 2.13 + (x + 2.15) * .18, s * (1.03 - (x + 2.15) * .068 - .03)), .045, "paint", h=.045)
    # inside: the shells lie on the right, the cartridges beside them stand in a rack at the left rear
    for i in range(4):
        for k in range(2):
            round_lying(m, (-1.95 + .62 * k, 1.34 + .14 * i, 1.07 - (.03 * (i - 2) if i > 2 else 0)), (1, 0, 0), .56, .056)
    for x in (-1.90, -1.42, -.84):
        m.rod((x, 1.27, .97), (x, 1.84, .97), .03, "steel", "Rack of the rounds", h=.05)
    for i in range(5):
        x = -2.02 + .14 * i
        m.cyl((x, 1.262, -1.07), (x, 1.74, -1.05), .058, .055, 8, "case", "Cartridges")
    m.rod((-2.14, 1.55, -.985), (-1.36, 1.55, -.985), .02, "steel", "Rack of the cartridges", h=.06)
    bin_(m, -1.20, -.70, 1.262, 1.58, -1.15, -.93, "Ammunition bins")
    bin_(m, -2.18, -1.84, .90, 1.28, -.88, -.42, "Box for the magazines")
    wireless(m, -.45, -.08, 1.86, 2.06, .84, 1.04, -1)
    m.box(-.50, -.02, 1.84, 1.86, .80, 1.10, "steel", "Shelf of the radio set")
    for z in (.44, .58):  # scissors telescope of the commander
        m.cyl((-.78, 2.12, .51), (-.78, 2.60, z), .035, .035, 6, "gun", "Scissors telescope")
        m.box(-.83, -.71, 2.58, 2.68, z - .045, z + .045, "periscope", front=1)
    m.rod((-.78, 1.32, .51), (-.78, 2.14, .51), .035, "steel", "Stand of the telescope")
    seat(m, (-.62, 1.66, -.62), floor=1.335, note="Gunner's seat")
    seat(m, (-.80, 1.875, .74), floor=1.262)
    m.cyl((-2.20, 1.262, .84), (-2.20, 1.56, .84), .05, .05, 6, "extinguisher", "Fire extinguisher")
    m.cyl((-.06, 2.30, 1.02), (-.06, 2.46, 1.0), .045, .03, 6, "cast", "Aerial")
    m.rod((-.06, 2.46, 1.0), (-.06, 4.05, 1.0), .02, "rod")


def build(kind="dicker_max"):
    v = early.build("e")
    t = v.tank
    clear(t, "turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel", "gunModel")
    keep(t, "bodyModel", "Track guards", "Tow coupling", "Track tensioners", "Bogies", "Leaf springs", "Bump stops", "Final drives")
    t.section("bodyModel")
    spare = importlib.util.spec_from_file_location("panzer_iv_spare", HERE.parent / "panzer_iv_ausf_h/model.py")
    b = importlib.util.module_from_spec(spare)
    spare.loader.exec_module(b)
    b.rod.__self__.sections = t.sections  # its rows of spare links go into this model
    b.rod.__self__.section("bodyModel")
    hull(t, Mount(t, (0, 0, 0)))
    upper(t, b, Mount(t, SHIFT))
    gun = Mount(t, GUN)
    heavy_guns.k18_mount(gun)
    heavy_guns.k18_cradle(gun)
    heavy_guns.k18_barrel(gun, "factory", ("front", "rebuilt"))
    return SimpleNamespace(kind=kind, tank=t, units=t.U, parts=t.parts(), path=early.TR, links=v.links, trunnion=GUN, mg=None, bow=None, bore=gun.p(heavy_guns.K18["muzzle"], 0), gunscale=1., base=v)


if __name__ == "__main__":
    v = build()
    print("muzzle", v.bore.round(3))
    v.tank.report(ignore=("rod",))
