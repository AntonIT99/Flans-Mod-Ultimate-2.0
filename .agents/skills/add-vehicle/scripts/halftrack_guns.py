"""Weapons of the armoured half-tracks: 8 cm Granatwerfer 34, 7.5 cm K 51, 3.7 cm Pak 36, the floating mount of the 2 cm Flak 38, the triple mount of the MG 151 and the
flame gun on its pivot.

Each weapon takes a Mount of at_guns.py whose origin is the point it pitches about: real metres, x forward, y up, z to the right. Shapes were measured on reference meshes
and checked against published lengths: 1.14 m of the mortar's barrel, 1.77 m (L/24) of the K 51, 1.665 m (L/45) of the Pak 36, 1.92 m of the MG 151/20.
"""
import numpy as np

from at_guns import LR, handwheel
from flak_guns import flak38_gun

GRW34 = dict(muzzle=1.14, lean=65.)  # the legs are drawn for this elevation
K51 = dict(muzzle=1.257, coax=(.38, .19, .35))
PAK36 = dict(muzzle=1.243)
TRIPLE = dict(z=.305, outer=1.43, middle=1.36)


def pairz(s, a, b):
    return min(s * a, s * b), max(s * a, s * b)


# ------------------------------------------------------------------ 8 cm Granatwerfer 34
def grw34_tube(m):
    """The barrel lies along x from its ball; the game pitches it about that ball."""
    m.section("animBarrelModel")
    m.cyl((.0, 0, 0), (.07, 0, 0), .045, .062, 8, "barrel", "8 cm Granatwerfer 34")
    m.cyl((.07, 0, 0), (1.12, 0, 0), .0475, .0475, 8, "barrel")
    m.cyl((1.10, 0, 0), (1.14, 0, 0), .054, .054, 8, "barrel", mouth=.041)
    m.section("barrelModel")
    m.cyl((.70, 0, 0), (.80, 0, 0), .066, .066, 8, "steel", "Collar of the barrel")
    m.box(.71, .79, -.10, -.05, -.09, .09, "steel")
    m.rod((.75, -.02, -.07), (.75, -.02, -.20), .03, "steel", "Sight of the mortar")
    m.box(.71, .79, -.03, .09, -.24, -.18, "gun")
    m.cyl((.66, .03, -.21), (.71, .03, -.21), .02, .02, 6, "gun", eye=1)


def grw34_base(m, floor):
    """Base plate and bipod, which turn with the barrel. floor: y of the ground below the ball."""
    m.section("turretModel")
    m.side([(-.28, floor), (.27, floor), (.27, floor + .05), (-.28, floor + .10)], -.27, .27, "cast", "Base plate of the mortar")
    m.side([(-.24, floor + .085), (.02, floor + .06), (.02, -.02), (-.10, -.02)], -.06, .06, "cast", "Base plate of the mortar")
    for s in LR:
        m.rod((-.24, floor + .11, s * .17), (.24, floor + .07, s * .17), .035, "steel", "Ribs of the base plate")
    a = np.radians(GRW34["lean"])
    c = np.array((.75 * np.cos(a) + .07 * np.sin(a), .75 * np.sin(a) - .07 * np.cos(a), 0.))  # below the collar
    hub = c + (.10, -.14, 0)
    foot = .62
    m.rod(c + (.01, -.01, 0), hub, .045, "steel", "Bipod of the mortar")
    m.rod(c + (.02, -.03, -.16), c + (.02, -.03, .16), .035, "steel", "Traversing screw")
    m.cyl(c + (.02, -.03, .16), c + (.02, -.03, .18), .06, .06, 8, "handwheel", "Handwheels", flat=1)
    m.rod(hub + (0, .02, -.05), hub + (0, .02, .05), .06, "steel")
    for s in LR:
        m.rod(hub + (0, 0, s * .03), (foot, floor + .03, s * .38), .038, "paint", "Legs of the bipod")
        m.cyl((foot, floor, s * .38), (foot, floor + .025, s * .38), .055, .045, 6, "steel", flat=1)
    m.rod(hub * .5 + np.array((foot, floor + .03, -.38)) * .5, hub * .5 + np.array((foot, floor + .03, .38)) * .5, .02, "steel", "Brace of the legs")


def mortar_boxes(m, x0, y0, z, side, rows=3, note="Boxes with three mortar rounds each"):
    """Steel boxes stacked against the wall, each layer farther out as the wall leans."""
    for i in range(rows):
        y, k = y0 + i * .165, z + i * .085
        m.box(x0, x0 + .50, y, y + .155, *pairz(side, k, k + .13), "ammobin", note if i == 0 else None)
        m.box(x0 + .12, x0 + .38, y + .06, y + .10, *pairz(side, k - .012, k), "steel")


def mortar_round(m, x, y, z, d=(0, 1, 0), note="Ready mortar rounds"):
    c, d = np.array((x, y, z), float), np.array(d, float)
    m.cyl(c, c + d * .10, .022, .018, 6, "steel", note)
    m.cyl(c + d * .10, c + d * .24, .024, .040, 6, "mortar")
    m.cyl(c + d * .24, c + d * .31, .040, .022, 6, "mortar")


# ------------------------------------------------------------------ 7.5 cm K 51
def mg42(m, x, y, z, section="barrelModel"):
    """A fixed MG 42 with its belt drum, x, y, z: muzzle."""
    m.section(section)
    m.cyl((x - .09, y, z), (x, y, z), .018, .028, 6, "gun", "Coaxial MG 42")
    m.box(x - .62, x - .09, y - .025, y + .030, z - .024, z + .024, "gun")
    m.box(x - 1.00, x - .62, y - .045, y + .035, z - .030, z + .030, "gun")
    m.side([(x - 1.25, y - .075), (x - 1.00, y - .030), (x - 1.00, y + .022), (x - 1.25, y + .025)], z - .022, z + .022, "gun")
    m.box(x - .96, x - .91, y - .15, y - .045, z - .016, z + .016, "gun")
    m.cyl((x - .76, y - .085, z + .02), (x - .76, y - .085, z + .14), .075, .075, 8, "gun", "Drum of the machine gun")


def k51_gun(m):
    """Barrel and breech recoil; the cradle with the armoured box in front, the guard, sight and machine gun pitch."""
    m.section("animBarrelModel")
    m.box(-.58, -.20, -.115, .110, -.115, .115, "breech", "7.5 cm K 51 L/24", bore=0.)
    m.rod((-.50, .125, .05), (-.26, .125, .05), .035, "steel", "Lever of the breech")
    m.cyl((.30, 0, 0), (1.02, 0, 0), .080, .080, 8, "barrel")
    m.cyl((1.02, 0, 0), (1.07, 0, 0), .080, .058, 8, "barrel")
    m.cyl((1.07, 0, 0), (1.257, 0, 0), .058, .056, 8, "barrel", mouth=.0375)
    m.section("barrelModel")
    m.box(.06, .64, -.125, .115, -.23, .23, "shield", "Armoured box before the cradle", plain=1)
    m.box(.64, .655, -.10, .10, -.12, .12, "cast")
    m.box(-.20, .30, -.095, .095, -.10, .10, "cradle", "Cradle of the 7.5 cm K 51")
    m.cyl((0, 0, -.25), (0, 0, .25), .05, .05, 6, "cast", "Trunnions")
    for s in LR:
        m.box(-.98, -.20, -.13, .09, *pairz(s, .17, .19), "paint", "Guard of the breech")
    m.box(-1.0, -.98, -.13, .09, -.19, .19, "paint")
    m.side([(-.90, -.58), (-.52, -.58), (-.47, -.13), (-.96, -.13)], -.16, .16, "canvasbag", "Bag for the empty cases")
    # sight on the left, seen over the shield
    m.box(-.16, .02, -.02, .10, -.42, -.32, "gun", "Sight Sfl.Z.F. 1b")
    m.rod((-.07, .02, -.19), (-.07, .02, -.33), .035, "steel")
    m.cyl((-.08, .10, -.37), (-.08, .20, -.37), .025, .025, 6, "gun")
    m.box(-.13, -.02, .17, .235, -.40, -.34, "gun")
    m.cyl((-.20, .03, -.37), (-.16, .03, -.37), .028, .022, 6, "gun", eye=1)
    mg42(m, *K51["coax"])
    m.rod((-.18, .03, .18), (-.18, .145, .35), .035, "steel", "Arm of the machine gun")
    m.rod((.10, .09, .22), (.10, .165, .35), .03, "steel")


def k51_mount(m, low):
    """Pedestal that turns on the roof. low: y of the roof."""
    m.section("turretModel")
    m.cyl((0, low, 0), (0, low + .04, 0), .22, .20, 8, "cast", "Pivot of the gun")
    m.pair([(-.12, low + .03), (.12, low + .03), (.06, .05), (-.06, .05)], .115, .155, "cast", "Fork of the gun")
    m.rod((-.10, low + .03, -.15), (-.34, -.38, -.34), .04, "paint", "Arm of the handwheels")
    handwheel(m, (-.40, -.36, -.37), (1, 0, 0), .09)
    handwheel(m, (-.28, -.24, -.42), (1, 0, 0), .08)


def k51_shield(m, low):
    """The box on the roof, which stands still: sloped front with the opening for the gun, drawn-in sides, and low plates on the rim behind them."""
    m.section("bodyModel")
    inside = (-.2, -.1, 0)
    top = .105
    f = lambda y: .32 - (y - low) / (top - low) * .22  # x of the front at a height
    w = lambda y: .60 - (y - low) / (top - low) * .05
    for s in LR:
        m.plate([(f(low), low, s * .28), (f(low), low, s * w(low)), (f(top), top, s * w(top)), (f(top), top, s * .28)], .022, "shield", "Shield of the 7.5 cm K 51", inside)
        m.plate([(f(low), low, s * w(low)), (-.43, low, s * .70), (-.50, top - .01, s * .635), (f(top), top, s * w(top))], .020, "shield", None, inside, wing=1)
        m.plate([(-.43, low, s * .70), (-1.20, low, s * .70), (-1.20, low + .12, s * .68), (-.48, top - .08, s * .645)], .018, "shield", None, inside, wing=1)
        m.plate([(f(top), top, s * .28), (f(top), top, s * w(top)), (-.12, top + .012, s * .60), (-.12, top + .012, s * .30)], .016, "shield", None, inside, plain=1)
    m.plate([(f(low), low, -.28), (f(low), low, .28), (f(low + .04), low + .05, .28), (f(low + .04), low + .05, -.28)], .022, "shield", None, inside, plain=1)


# ------------------------------------------------------------------ 3.7 cm Pak 36
def pak36_gun(m):
    """Barrel and breech recoil in the trough with the recoil brake below them."""
    m.section("animBarrelModel")
    m.box(-.42, -.16, -.075, .065, -.070, .070, "breech", "Breech of the 3.7 cm Pak 36", bore=0., chamber=.030)
    m.rod((-.34, .0, .08), (-.24, .09, .09), .025, "steel", "Lever of the breech")
    m.cyl((-.16, 0, 0), (.16, 0, 0), .058, .055, 8, "barrel", "3.7 cm Pak 36 L/45")
    m.cyl((.16, 0, 0), (.66, 0, 0), .045, .040, 8, "barrel")
    m.cyl((.66, 0, 0), (1.21, 0, 0), .034, .027, 8, "barrel")
    m.cyl((1.20, 0, 0), (1.243, 0, 0), .034, .034, 8, "barrel", mouth=.0185)
    m.section("barrelModel")
    m.box(-.34, .62, -.150, -.060, -.065, .065, "cradle", "Cradle of the 3.7 cm Pak 36")
    m.hexa([(.62, -.060, -.065), (.62, -.150, -.065), (.62, -.150, .065), (.62, -.060, .065), (.70, -.070, -.030), (.70, -.120, -.030), (.70, -.120, .030), (.70, -.070, .030)], "cradle")
    m.cyl((0, -.09, -.14), (0, -.09, .14), .038, .038, 6, "cast", "Trunnions")
    m.side([(-.68, -.10), (-.18, -.10), (-.18, .08), (-.68, .05)], -.135, -.120, "paint", "Breech guard", holes=(-.55, .0))
    m.box(-.30, -.18, -.11, -.07, -.120, -.065, "steel")
    m.box(-.10, .03, .03, .13, -.24, -.17, "gun", "Gun sight")
    m.cyl((-.24, .095, -.205), (.07, .095, -.205), .026, .022, 6, "gun", eye=1)
    m.rod((-.03, .04, -.18), (-.03, -.08, -.10), .035, "steel")


def pak36_mount(m, low):
    """Pedestal and fork on the roof. low: y of the roof."""
    m.section("turretModel")
    m.cyl((0, low, 0), (0, low + .03, 0), .17, .15, 8, "cast", "Pedestal of the 3.7 cm Pak 36")
    m.box(-.09, .09, low + .02, -.16, -.13, .13, "cast")
    m.pair([(-.08, low + .03), (.08, low + .03), (.045, -.04), (-.045, -.04)], .10, .13, "cast", "Fork of the gun")
    handwheel(m, (-.36, -.20, -.30), (1, 0, 0), .085)
    handwheel(m, (-.27, -.02, -.34), (1, 0, 0), .075)
    m.rod((-.06, -.17, -.13), (-.30, -.20, -.30), .03, "steel")


def pak36_low_shield(m, low=-.215, high=.115):
    """The low shield of the later vehicles: two thin plates with a gap between them, drawn back at the sides, open behind the gun."""
    m.section("turretModel")
    inside = (-1., .0, 0)
    for d, t, note in ((0., .010, "Low shield of two plates with a gap"), (-.045, .010, "Low shield, inner plate")):
        x = lambda y, k: .28 + d - (y - low) * .42 - k
        for s in LR:
            m.plate([(x(low, 0), low, s * .075), (x(low, 0), low, s * .30), (x(high, 0), high, s * .30), (x(high, 0), high, s * .075)], t, "shield", note, inside, sight=s < 0)
            m.plate([(x(low, 0), low, s * .30), (x(low, .22), low, s * .66), (x(high, .22), high - .02, s * .63), (x(high, 0), high, s * .30)], t, "shield", None, inside)
    m.plate([(.26, low, -.075), (.26, low, .075), (.235, -.165, .075), (.235, -.165, -.075)], .010, "shield", None, inside, plain=1)
    for s in LR:
        for y in (low + .05, high - .06):
            a = .28 - (y - low) * .42
            m.rod((a - .050, y, s * .24), (a + .004, y, s * .24), .03, "steel", "Spacers and stays of the shield")
        m.rod((0, -.12, s * .11), (.22, -.13, s * .24), .03, "steel")


# ------------------------------------------------------------------ 2 cm Flak 38 in the floating mount, Schwebelafette
FLOAT = dict(gun=.22, muzzle=1.977)


def short_magazine(m, x, y, z, side, section="bodyModel"):
    """Magazine of ten rounds, its open end at z."""
    m.section(section)
    m.hexa([(x - .115, y - .0275, z), (x + .105, y - .0275, z), (x + .115, y - .0275, z + side * .15), (x - .100, y - .0275, z + side * .17),
            (x - .115, y + .0275, z), (x + .105, y + .0275, z), (x + .115, y + .0275, z + side * .15), (x - .100, y + .0275, z + side * .17)], "magazine", "Magazines of ten rounds")


def float38_gun(m):
    """The gun lies forward in a light frame that two springs balance."""
    x = FLOAT["gun"]
    flak38_gun(m, x=x, magazine=False)
    short_magazine(m, x, 0., -.045, -1, "barrelModel")
    m.box(-.24, .52, -.098, -.070, -.072, .072, "cradle", "Cradle of the 2 cm Flak 38")
    for s in LR:
        m.side([(-.10, -.16), (.10, -.16), (.06, .03), (-.06, .03)], *pairz(s, .075, .10), "cradle")
    m.cyl((0, 0, -.16), (0, 0, .16), .030, .030, 6, "cast", "Trunnions")
    m.rod((.46, -.09, 0), (.98, -.035, 0), .030, "steel", "Stay of the barrel")
    m.side([(.06, -.42), (.30, -.42), (.36, -.10), (.02, -.10)], .09, .22, "canvasbag", "Bag for the empty cases")


def float38_mount(m, floor):
    """Column on the floor, arms, springs, seat, handwheels and ring sight. floor: y of the floor."""
    m.section("turretModel")
    m.cyl((0, floor, 0), (0, floor + .05, 0), .30, .26, 8, "cast", "Column of the floating mount")
    m.cyl((0, floor + .05, 0), (0, -.34, 0), .060, .050, 8, "paint")
    m.box(-.12, .12, -.36, -.28, -.20, .20, "cast", "Arms of the floating mount")
    for s in LR:
        m.side([(-.10, -.32), (.10, -.32), (.04, .04), (-.04, .04)], *pairz(s, .165, .20), "paint")
        m.cyl((.06, -.60, s * .23), (.06, -.26, s * .23), .042, .042, 6, "paint", "Springs that balance the gun")
        m.rod((.06, -.58, s * .23), (.0, -.66, s * .05), .035, "steel")
    m.rod((0, -.84, 0), (-.34, -.84, -.06), .05, "steel", "Seat of the gunner")
    m.box(-.50, -.20, -.80, -.76, -.20, .12, "leather")
    m.rod((-.44, -.80, -.04), (-.54, -.58, -.04), .035, "steel")
    m.side([(-.56, -.62), (-.53, -.62), (-.57, -.44), (-.60, -.44)], -.17, .09, "leather")
    handwheel(m, (-.24, -.16, .25), (0, 0, 1), .09)
    handwheel(m, (-.34, -.30, -.22), (1, 0, 0), .09)
    m.rod((.04, .0, -.19), (.00, .20, -.06), .025, "steel", "Arm of the ring sight")
    m.rod((.0, .18, 0), (.0, .23, 0), .020, "steel", up=(1, 0, 0))
    m.cyl((-.006, .29, 0), (.006, .29, 0), .065, .065, 8, "ring", "Ring sight", flat=1)


def float38_shield(m, low=-.29, high=.17):
    """Narrow shield round the gun: two sloped front plates with the slot for the gun, long sides, and short wings behind the gunner's shoulders."""
    m.section("turretModel")
    inside = (-.1, 0, 0)
    x = lambda y: .46 - (y - low) * .33
    w = lambda y: np.interp(y, (low, high), (.34, .27))
    u = lambda y: np.interp(y, (low, high), (.47, .36))
    for s in LR:
        m.plate([(x(low), low, s * .085), (x(low), low, s * w(low)), (x(high), high, s * w(high)), (x(high), high, s * .085)], .018, "shield", "Shield of the floating mount", inside)
        m.plate([(x(low), low, s * w(low)), (-.20, low, s * u(low)), (-.20, high, s * u(high)), (x(high), high, s * w(high))], .018, "shield", None, inside, wing=1)
        m.plate([(-.20, low, s * u(low)), (-.42, low, s * .27), (-.38, high, s * .22), (-.20, high, s * u(high))], .018, "shield", None, inside, plain=1)
        m.rod((-.02, -.30, s * .20), (.10, -.24, s * .41), .03, "steel", "Stays of the shield")


# ------------------------------------------------------------------ three MG 151 on the pedestal of the navy
def mg151(m, z, muzzle, section="barrelModel", y=0.):
    m.section(section)
    x = muzzle - 1.92
    m.box(x + .10, x + .94, y - .055, y + .060, z - .050, z + .050, "gun", "MG 151")
    m.cyl((x, y, z), (x + .10, y, z), .036, .046, 6, "gun")
    m.box(x + .38, x + .74, y + .060, y + .090, z - .065, z + .065, "gun")
    m.cyl((x + .94, y, z), (x + 1.10, y, z), .036, .028, 8, "gun")
    m.cyl((x + 1.10, y, z), (muzzle, y, z), .020, .017, 6, "gun", hole=1)


def triple_guns(m):
    """The three guns with their bridge, the curved feed chutes, the sight and the shield, which all pitch together."""
    for z, muzzle in ((-TRIPLE["z"], TRIPLE["outer"]), (0, TRIPLE["middle"]), (TRIPLE["z"], TRIPLE["outer"])):
        mg151(m, z, muzzle)
    m.section("barrelModel")
    m.box(-.34, .12, -.13, -.058, -.38, .38, "cradle", "Cradle of the three guns")
    m.cyl((0, -.12, -.24), (0, -.12, .24), .05, .05, 6, "cast", "Trunnions")
    for z in (-.17, .13, .405):
        m.side([(-.10, -.20), (.04, -.20), (.04, .075), (-.10, .075)], z - .030, z + .030, "steel", "Chutes of the belts")
    # handles and the plate that covers the gunner's head
    m.rod((-.52, -.02, -.16), (-.52, -.02, .16), .03, "steel", "Handles of the gunner")
    for s in LR:
        m.rod((-.34, -.08, s * .15), (-.53, -.02, s * .15), .03, "steel")
        m.rod((-.53, -.10, s * .15), (-.53, .08, s * .15), .032, "gripwood")
    m.box(-.40, -.20, .12, .19, -.045, .045, "gun", "Telescope 3 x 8 and ring sight")
    m.cyl((-.46, .155, 0), (-.40, .155, 0), .026, .022, 6, "gun", eye=1)
    m.cyl((.06, .23, 0), (.07, .23, 0), .06, .06, 8, "ring", flat=1)
    m.rod((.065, .05, 0), (.065, .18, 0), .018, "steel", up=(1, 0, 0))
    inside = (-.2, -.05, 0)
    for s in LR:
        m.plate([(.57, -.26, s * .44), (-.32, -.31, s * .585), (-.47, .17, s * .50), (.33, .13, s * .405)], .016, "shield", "Shield of the triple mount", inside, wing=1)
    m.plate([(.57, -.26, -.44), (.57, -.26, .44), (.33, .13, .405), (.33, .13, -.405)], .016, "shield", None, inside, plain=1)
    m.plate([(-.24, .10, -.27), (-.24, .10, .27), (-.38, .29, .18), (-.38, .29, -.18)], .014, "shield", "Plate before the gunner's head", (-.6, .1, 0), plain=1, slit=1)
    for s in LR:
        m.rod((-.20, .05, s * .25), (-.27, .13, s * .22), .025, "steel")


def triple_mount(m, floor):
    """Pedestal, which stands still, head with fork, seat on its arm and the three chests for the belts, which turn. floor: y of the floor."""
    m.section("bodyModel")
    m.cyl((0, floor, 0), (0, floor + .035, 0), .38, .38, 8, "cast", "Pedestal of the triple mount", flat=1)
    m.cyl((0, floor + .035, 0), (0, -.56, 0), .25, .105, 8, "paint")
    m.section("turretModel")
    m.cyl((0, -.56, 0), (0, -.40, 0), .125, .145, 8, "cast", "Head of the triple mount")
    m.box(-.14, .14, -.42, -.35, -.27, .27, "cast")
    for s in LR:
        m.side([(-.12, -.37), (.12, -.37), (.06, -.07), (-.06, -.07)], *pairz(s, .24, .28), "cast", "Fork of the triple mount")
    low, high = floor + .09, -.47
    m.box(.17, .44, low, high, -.155, .155, "ammobin", "Chests for the belts")
    m.box(.16, .45, high, high + .025, -.17, .17, "ammolid", lid=1)
    for s in LR:
        m.box(-.24, .22, low, high, *pairz(s, .27, .46), "ammobin")
        m.box(-.25, .23, high, high + .025, *pairz(s, .26, .47), "ammolid", lid=1)
        m.rod((0, high - .10, s * .10), (0, high - .10, s * .28), .05, "steel", "Arms of the chests")
        m.rod((.02, high + .02, s * .37), (.0, -.20, s * .44), .07, "steel", "Chutes of the belts", h=.05)
    m.rod((.18, high + .02, .02), (-.02, -.18, .13), .07, "steel", h=.05)
    m.rod((-.10, -.44, 0), (-.24, -.46, 0), .05, "paint", "Seat of the gunner")
    m.rod((-.24, -.44, 0), (-.30, -.80, 0), .05, "paint")
    m.rod((-.28, -.80, 0), (-.55, -.80, 0), .05, "paint")
    m.cyl((-.55, -.80, 0), (-.55, -.76, 0), .16, .17, 8, "leather", flat=1)


# ------------------------------------------------------------------ flame gun on its pivot at the side
FLAME = dict(muzzle=.84)


def side_flame(t, c, section, pitching):
    """Projector of 14 mm with its two-winged shield. Like all guns of a seat it is drawn pointing forward. c: pivot in metres; section turns, pitching also elevates."""
    x, y, z = c
    at = lambda a, b, d: (x + a, y + d, z + b)  # a: along the gun, b: across, d: up
    t.section(section)
    t.rod(at(0, 0, -.145), at(0, 0, -.03), .05, "steel", "Pivot of the flame gun", up=(1, 0, 0))
    for k in LR:
        t.rod(at(0, k * .065, -.06), at(0, k * .065, .03), .022, "steel", up=(1, 0, 0))
        q = [at(.17, k * .055, -.20), at(-.06, k * .34, -.20), at(-.10, k * .32, .20), at(.11, k * .055, .20)]
        q += [np.array(p) - (.012, 0, 0) for p in q]
        t.add(t.corners(q, "shield"), "Shield of the flame gun", plain=1, inward=np.array((-1., 0, 0)))
        t.rod(at(0, k * .05, -.05), at(.06, k * .18, -.05), .022, "steel")
    t.section(pitching)
    t.cyl(at(-.30, 0, 0), at(.16, 0, 0), .040, .040, 6, "gun", "Flame gun")
    t.cyl(at(.16, 0, 0), at(.74, 0, 0), .050, .050, 8, "barrel", "Flame gun")
    t.cyl(at(.74, 0, 0), at(.84, 0, 0), .058, .058, 8, "barrel", mouth=.032)
    t.box(x - .30, x - .16, y - .075, y + .045, z - .035, z + .035, "gun", "Valve of the flame gun")
    for k in LR:
        t.rod(at(-.28, 0, 0), at(-.40, k * .10, .03), .024, "steel", "Handles of the flame gun")
