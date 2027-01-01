"""The heavy guns of the open self-propelled guns: 15 cm sFH 18/1, 8.8 cm Pak 43/1, 10.5 cm K 18 and 12.8 cm K 40.

Built like at_guns.py: barrel (recoils), cradle (elevates) and mount with shield (turn with the gun) are functions of their own that take a Mount with its origin on the
trunnions, in real metres: x forward, y up, z to the right. Shapes were measured on reference meshes and checked against published lengths: 4.44 m for the barrel of the
sFH 18, 6.28 m without muzzle brake for the Pak 43, 5.46 m for the K 18 (L/52) and 7.80 m for the K 40 (L/61).
"""
import numpy as np

from at_guns import LR, handwheel

SFH18 = dict(bore=.01, breech=-.53, muzzle=3.85)  # height of the barrel above the trunnions, rear of the breech, front of the muzzle
PAK43 = dict(bore=0., breech=-1.20, muzzle=5.50)
K18 = dict(bore=0., breech=-1.74, muzzle=4.084)
K40 = dict(bore=0., breech=-2.42, muzzle=5.88)


def breech(m, x0, x1, y0, y1, w, cut, bore, note):
    """Breech block whose upper edges are cut off."""
    m.box(x0, x1, y0, y1 - cut, -w, w, "breech", note, bore=bore)
    m.hexa([(x0, y1 - cut, -w), (x1, y1 - cut, -w), (x1, y1, -w + cut), (x0 + .02, y1, -w + cut), (x0, y1 - cut, w), (x1, y1 - cut, w), (x1, y1, w - cut), (x0 + .02, y1, w - cut)], "breech")


def cone_shield(m, low, high, radius, centre, spread, opening, note, steps=5, d=.018):
    """Shield on both sides of the barrel, part of a cone about the axis the gun turns on. radius and spread in degrees: at the lower and the upper edge."""
    m.section("turretModel")
    lo, hi = radius
    for s in LR:
        a, b = (np.linspace(np.arcsin(opening / r), np.radians(g), steps + 1) for r, g in zip(radius, spread))
        at = lambda r, t, y: (centre + np.cos(t) * r, y, s * np.sin(t) * r)
        for i in range(steps):
            m.plate([at(lo, a[i], low), at(lo, a[i + 1], low), at(hi, b[i + 1], high), at(hi, b[i], high)], d, "shield", note if i == 0 else None, (centre - .2, (low + high) / 2, 0),
                    sight=s < 0 and i == 1)


def periscope_sight(m, x, y, z, arm, up, section="barrelModel"):
    """Sight with a panoramic head above the armour. y: of its foot; arm: z of what holds it; up: height of its head.
    In the turretModel it stays upright when the gun is raised."""
    m.section(section)
    m.box(x - .07, x + .07, y - .02, y + .12, z - .05, z + .05, "gun", "Gun sight")
    m.cyl((x, y + .12, z), (x, up - .07, z), .032, .032, 6, "gun")
    m.box(x - .035, x + .055, up - .09, up, z - .035, z + .035, "periscope", front=1)
    m.cyl((x - .14, y + .07, z), (x - .06, y + .07, z), .028, .028, 6, "gun", eye=1)
    m.rod((x, y + .03, z), (x, y + .03, arm), .05, "steel")


# ------------------------------------------------------------------ 15 cm sFH 18/1
def sfh18_barrel(m, brake=False):
    y = SFH18["bore"]
    m.section("animBarrelModel")
    breech(m, -.53, -.10, y - .18, y + .21, .20, .05, y, "Breech of the 15 cm sFH 18/1")
    m.rod((-.50, y - .09, -.215), (-.22, y - .15, -.215), .045, "steel", "Lever of the breech")
    m.cyl((-.10, y, 0), (1.95, y, 0), .140, .137, 12, "barrel", "15 cm sFH 18/1 L/29.6")
    m.cyl((1.95, y, 0), (3.85, y, 0), .111, .100, 10, "barrel", muzzle=.0745)
    if brake:  # of the first prototype
        m.cyl((3.85, y, 0), (3.95, y, 0), .100, .150, 10, "brake", "Muzzle brake", only=brake)
        m.cyl((3.95, y, 0), (4.0, y, 0), .150, .150, 10, "brake", only=brake)
        for s in LR:
            m.box(4.0, 4.14, y - .05, y + .05, *sorted((s * .085, s * .135)), "brake", only=brake)
        m.cyl((4.14, y, 0), (4.20, y, 0), .150, .140, 10, "brake", only=brake)


def sfh18_cradle(m):
    """Box cradle with the recoil brake, its rear half the rails on which the shell is pushed in; the recuperator lies above the barrel."""
    m.section("barrelModel")
    m.box(-.50, 1.48, -.43, -.20, -.14, .14, "cradle", "Cradle of the 15 cm sFH 18/1")
    m.box(-1.60, -.50, -.43, -.40, -.14, .14, "cradle")
    m.pair([(-1.60, -.43), (-.50, -.43), (-.50, -.20), (-1.60, -.20)], .105, .14, "cradle")
    m.cyl((1.48, -.32, 0), (1.60, -.32, 0), .108, .108, 10, "steel", "Recoil brake", flat=1)
    m.cyl((1.60, -.32, 0), (1.67, -.32, 0), .108, .05, 10, "steel")
    m.box(1.02, 1.29, -.20, -.12, -.10, .10, "cradle", "Guide of the barrel")
    m.pair([(-.10, -.30), (.30, -.30), (.30, .15), (-.10, .15)], .14, .20, "cradle", "Ring of the cradle")
    for a, b in ((.15, .24),):
        m.hexa([(-.05, a, -.20), (.28, a, -.20), (.28, b + .05, -.09), (-.05, b + .05, -.09), (-.05, a, .20), (.28, a, .20), (.28, b + .05, .09), (-.05, b + .05, .09)], "cradle")
    m.cyl((-.20, .335, 0), (1.16, .335, 0), .112, .112, 10, "recuperator", "Recuperator")
    m.cyl((1.16, .335, 0), (1.28, .315, 0), .085, .035, 8, "steel")
    m.cyl((-.44, .335, 0), (-.20, .335, 0), .05, .07, 8, "steel")
    m.box(-.40, -.34, .20, .36, -.055, .055, "steel", "Holder of the recuperator")
    m.cyl((0, .0, -.30), (0, .0, .30), .06, .06, 8, "cast", "Trunnions")
    m.pair([(-1.58, -.50), (-1.46, -.50), (-1.46, -.22), (-1.58, -.22)], .14, .21, "steel", "Rollers of the loading tray")
    for (xa, ya), (xb, yb) in zip(((-.34, -.45), (-.02, -.52), (.36, -.52)), ((-.02, -.52), (.36, -.52), (.70, -.45))):
        m.rod((xa, ya, 0), (xb, yb, 0), .07, "steel", "Toothed arc of the elevation", h=.07)
    periscope_sight(m, -.42, -.13, -.46, -.30, .25, "turretModel")


def sfh18_mount(m):
    """Upper carriage of the field howitzer on a base plate, its two balancing springs, hand wheels."""
    m.section("turretModel")
    m.box(-.06, .84, -.64, -.58, -.38, .38, "cast", "Base of the gun")
    m.cyl((.16, -.70, 0), (.16, -.63, 0), .36, .36, 12, "cast", "Turntable")
    m.pair([(-.06, -.58), (.80, -.58), (.62, -.40), (-.02, -.16)], .27, .33, "cast", "Cheeks of the carriage", riv="b")
    m.pair([(-.02, -.18), (.34, -.34), (.14, .10), (-.08, .10)], .27, .33, "cast")
    for s in LR:
        m.cyl((.36, .13, s * .32), (.66, -.17, s * .32), .11, .11, 8, "paint", "Balancing springs")
        m.cyl((.66, -.17, s * .32), (.86, -.37, s * .32), .05, .05, 6, "steel")
        m.cyl((.30, .19, s * .32), (.36, .13, s * .32), .05, .11, 8, "steel")
        m.rod((.02, -.50, s * .35), (.66, .0, s * .48), .035, "steel", "Struts of the shield")
    m.rod((-.72, -.37, -.345), (-.04, -.35, -.345), .06, "steel", "Shaft of the elevating gear")
    handwheel(m, (-.75, -.37, -.44), (0, 0, 1), .20)
    m.box(-.14, .08, -.47, -.25, .35, .46, "cast", "Traversing gear")
    m.rod((-.11, -.43, .46), (-.11, -.43, .56), .03, "steel")
    m.rod((-.11, -.43, .54), (-.11, -.30, .54), .03, "steel")
    m.cyl((-.11, -.30, .54), (-.11, -.30, .66), .022, .022, 6, "handle")
    m.cyl((.085, -.38, -.44), (.085, -.18, -.44), .085, .085, 8, "canister", "Box of the sight")


def sfh18_shield(m):
    cone_shield(m, -.555, .232, (.99, .565), .164, (48, 80), .165, "Shield of the 15 cm sFH 18/1")


# ------------------------------------------------------------------ 8.8 cm Pak 43/1
def pak43_barrel(m):
    """The barrel of the 8.8 cm KwK 43 with the breech of the anti-tank gun."""
    m.section("animBarrelModel")
    breech(m, -1.20, -.62, -.18, .17, .155, .045, 0., "Breech of the 8.8 cm Pak 43/1")
    m.rod((-1.09, .185, -.02), (-.80, .185, .02), .045, "steel", "Lever of the breech")
    m.cyl((-.62, 0, 0), (.50, 0, 0), .130, .122, 10, "barrel", "8.8 cm Pak 43/1 L/71")
    m.cyl((.50, 0, 0), (2.68, 0, 0), .112, .108, 10, "barrel")
    m.cyl((2.68, 0, 0), (4.93, 0, 0), .092, .066, 10, "barrel")
    m.cyl((4.91, 0, 0), (5.06, 0, 0), .082, .084, 10, "brake", "Muzzle brake")
    m.cyl((5.06, 0, 0), (5.24, 0, 0), .086, .140, 10, "brake")
    m.cyl((5.24, 0, 0), (5.27, 0, 0), .140, .132, 10, "brake")
    m.cyl((5.39, 0, 0), (5.45, 0, 0), .120, .120, 10, "brake")
    m.cyl((5.45, 0, 0), (5.50, 0, 0), .116, .092, 10, "brake", muzzle=.044)
    for s in LR:
        m.box(5.26, 5.40, s * .092 - .02, s * .092 + .02, -.065, .065, "brake")
    m.box(5.25, 5.41, -.072, .072, -.012, .012, "hole")


def pak43_cradle(m):
    m.section("barrelModel")
    m.box(-.60, 1.88, -.33, -.18, -.11, .11, "cradle", "Cradle of the 8.8 cm Pak 43/1")
    m.box(-1.22, -.60, -.33, -.30, -.11, .11, "cradle")
    m.pair([(-1.22, -.33), (-.60, -.33), (-.60, -.18), (-1.22, -.18)], .085, .11, "cradle")
    m.box(1.64, 1.87, -.18, -.08, -.10, .10, "cradle", "Guide of the barrel")
    m.cyl((1.88, -.25, 0), (1.91, -.25, 0), .05, .05, 6, "steel", "Recoil brake", flat=1)
    m.pair([(-.10, -.26), (.14, -.26), (.14, .13), (-.10, .13)], .125, .18, "cradle", "Ring of the cradle")
    m.hexa([(-.10, .13, -.18), (.14, .13, -.18), (.14, .20, -.08), (-.10, .20, -.08), (-.10, .13, .18), (.14, .13, .18), (.14, .20, .08), (-.10, .20, .08)], "cradle")
    m.cyl((-.32, .245, 0), (.64, .245, 0), .085, .085, 8, "recuperator", "Recuperator")
    m.cyl((-.50, .245, 0), (-.32, .245, 0), .05, .06, 8, "steel")
    m.cyl((-1.16, .165, -.185), (-.50, .165, -.185), .045, .045, 6, "recuperator", "Cylinder of the breech")
    m.cyl((0, 0, -.25), (0, 0, .25), .05, .05, 6, "cast", "Trunnions")
    m.side([(-.82, -.20), (-.24, -.20), (-.24, -.03), (-.82, -.03)], -.255, -.238, "paint", "Breech guard")
    m.box(-.34, -.24, -.16, -.08, -.238, -.11, "steel")
    periscope_sight(m, -.20, .04, -.52, -.18, .49)


def pak43_mount(m):
    m.section("turretModel")
    m.box(-.02, .78, -.59, -.53, -.25, .25, "cast", "Base of the gun")
    m.cyl((.20, -.62, 0), (.20, -.58, 0), .30, .30, 12, "cast", "Turntable")
    m.pair([(-.14, -.55), (.60, -.55), (.14, .07), (-.10, .07)], .20, .245, "cast", "Cheeks of the carriage", riv="b")
    m.box(-.24, -.02, -.44, -.24, -.60, -.25, "cast", "Elevating gear")
    handwheel(m, (-.12, -.31, -.66), (0, 0, 1), .155)
    m.rod((-.34, -.40, -.38), (-.06, -.40, -.38), .05, "steel")
    handwheel(m, (-.36, -.40, -.42), (1, 0, .35), .13)
    m.box(-.20, -.02, -.42, -.26, .25, .42, "cast", "Traversing gear")
    handwheel(m, (-.12, -.33, .46), (0, 0, 1), .15)
    for (xa, ya, za), (xb, yb, zb) in zip(((.58, -.55, -.24), (.14, -.57, -.50), (-.32, -.63, -.50)), ((.14, -.57, -.50), (-.32, -.63, -.50), (-.79, -.63, -.50))):
        m.rod((xa, ya, za), (xb, yb, zb), .05, "steel", "Arm of the gunner's seat", h=.04)
    m.rod((-.79, -.64, -.50), (-.79, -.30, -.62), .04, "steel")
    m.hexa([(-.94, -.30, -.81), (-.66, -.30, -.71), (-.66, -.26, -.71), (-.94, -.25, -.81), (-.94, -.30, -.45), (-.66, -.30, -.55), (-.66, -.26, -.55), (-.94, -.25, -.45)], "leather", "Gunner's seat")
    for s in LR:
        m.rod((.02, -.45, s * .24), (.50, .05, s * .44), .03, "steel", "Struts of the shield")


def pak43_shield(m):
    cone_shield(m, -.535, .256, (.99, .595), .208, (77, 108), .14, "Shield of the 8.8 cm Pak 43/1")
    inside = (-.5, .2, 0)
    m.plate([(.84, .10, -.14), (.84, .10, .14), (.765, .256, .14), (.765, .256, -.14)], .018, "shield", None, inside)
    m.plate([(.765, .256, -.13), (.765, .256, .13), (.60, .545, .13), (.60, .545, -.13)], .018, "shield", None, inside)
    for a, b in (((.66, .25, -.17), (.52, .50, -.17)), ((.52, .50, -.17), (.49, .55, -.10)), ((.49, .55, -.10), (.49, .55, .10)), ((.49, .55, .10), (.52, .50, .17)), ((.52, .50, .17), (.66, .25, .17))):
        m.rod(a, b, .035, "steel", "Bow behind the shield")


# ------------------------------------------------------------------ 10.5 cm K 18
def k18_barrel(m, first=None, later=None):
    """first, later: the states with the first and with the changed muzzle brake."""
    m.section("animBarrelModel")
    breech(m, -1.74, -1.34, -.15, .17, .17, .03, 0., "Breech of the 10.5 cm K 18")
    m.cyl((-1.34, 0, 0), (-1.05, 0, 0), .15, .15, 8, "barrel")
    m.cyl((.985, 0, 0), (1.655, 0, 0), .130, .126, 10, "barrel", "10.5 cm K 18 L/52")
    m.cyl((1.655, 0, 0), (3.474, 0, 0), .100, .088, 10, "barrel")
    # the first brake: two swollen chambers
    for x0, x1, x2, x3 in ((3.44, 3.56, 3.68, 3.76), (3.76, 3.86, 3.97, 4.05)):
        m.cyl((x0, 0, 0), (x1, 0, 0), .096, .150, 10, "brake", "Muzzle brake", only=first)
        m.cyl((x1, 0, 0), (x2, 0, 0), .150, .150, 10, "brake", only=first)
        m.cyl((x2, 0, 0), (x3, 0, 0), .150, .100, 10, "brake", only=first, muzzle=.0525 if x3 > 4 else 0)
        for s in LR:
            m.box(x1 + .015, x2 - .015, -.05, .05, s * .1425 - .004, s * .1425 + .004, "hole", only=first)
    # the later one: a round head with big windows
    m.cyl((3.474, 0, 0), (3.66, 0, 0), .092, .138, 10, "brake", "Muzzle brake", only=later)
    m.cyl((3.66, 0, 0), (3.70, 0, 0), .140, .140, 10, "brake", only=later)
    m.cyl((3.79, 0, 0), (3.84, 0, 0), .138, .138, 10, "brake", only=later)
    m.cyl((3.98, 0, 0), (4.05, 0, 0), .140, .140, 10, "brake", only=later)
    m.cyl((4.05, 0, 0), (4.084, 0, 0), .140, .105, 10, "brake", muzzle=.0525, only=later)
    for s in LR:
        m.box(3.69, 3.99, *sorted((s * .085, s * .130)), -.07, .07, "brake", only=later)
    m.box(3.68, 4.0, -.085, .085, -.012, .012, "hole", only=later)


def k18_cradle(m):
    """Jacket around the barrel, two cylinders above it, guard rails behind the breech."""
    m.section("barrelModel")
    m.box(-1.05, -.40, -.145, .155, -.15, .15, "cradle", "Jacket of the 10.5 cm K 18")
    m.cyl((-.40, 0, 0), (.985, 0, 0), .180, .176, 12, "cradle")
    m.cyl((.985, 0, 0), (1.17, 0, 0), .156, .150, 12, "cradle")
    for s in LR:
        m.cyl((-1.50, .225, s * .07), (-.28, .225, s * .07), .052, .052, 8, "recuperator", "Recoil brake and recuperator")
        m.cyl((-1.60, .225, s * .07), (-1.50, .225, s * .07), .035, .045, 6, "steel")
        m.rod((-1.05, -.11, s * .17), (-1.45, -.13, s * .24), .03, "steel", "Guard rails")
        m.rod((-1.45, -.13, s * .24), (-2.42, -.13, s * .24), .03, "steel")
    for x in (-1.05, -.46):
        m.hexa([(x - .02, .10, -.165), (x + .02, .10, -.165), (x + .02, .285, -.125), (x - .02, .285, -.125), (x - .02, .10, .165), (x + .02, .10, .165), (x + .02, .285, .125), (x - .02, .285, .125)], "cradle", "Clamps")
    m.rod((-2.42, -.13, -.24), (-2.42, -.13, .24), .03, "steel", "Guard rails")
    m.hexa([(-2.0, -.20, -.10), (-1.30, -.20, -.16), (-1.30, -.18, -.16), (-2.0, -.18, -.10), (-2.0, -.20, .10), (-1.30, -.20, .16), (-1.30, -.18, .16), (-2.0, -.18, .10)], "cradle", "Loading tray")
    for x in (-1.86, -1.55, -1.30):
        m.rod((x, -.17, -.24), (x, -.17, .24), .06, "steel", "Holders of the loading tray", h=.03)
    m.cyl((0, 0, -.27), (0, 0, .27), .05, .05, 6, "cast", "Trunnions")
    # boxed mantlet that moves with the gun
    for s in LR:
        m.hexa([(.404, -.324, s * .10), (.574, -.244, s * .10), (.434, .266, s * .10), (.184, .316, s * .10), (.404, -.324, s * .24), (.574, -.244, s * .22), (.434, .266, s * .28), (.184, .316, s * .345)], "mantlet", "Mantlet", dm=1)
    m.hexa([(.404, -.324, -.10), (.574, -.244, -.10), (.434, .266, -.10), (.184, .316, -.10), (.404, -.324, .10), (.574, -.244, .10), (.434, .266, .10), (.184, .316, .10)], "mantlet", dm=1)
    m.cyl((.40, 0, 0), (.60, 0, 0), .215, .195, 12, "cast", "Collar of the mantlet")
    periscope_sight(m, -.32, .18, -.43, -.15, .57)


def k18_mount(m):
    m.section("turretModel")
    m.pair([(-.66, -.44), (.0, -.44), (.10, .06), (-.10, .10)], .19, .245, "cast", "Cheeks of the carriage", riv="b")
    m.pair([(-.66, -.44), (-.10, -.44), (-.10, .10), (-.62, -.12)], .19, .245, "cast", riv="b")
    m.box(-.66, .0, -.44, -.38, -.19, .19, "cast", "Base of the gun")
    m.cyl((.05, -.60, 0), (.05, -.30, 0), .055, .055, 8, "cast", "Pivot")
    m.cyl((-.34, .06, .27), (.02, .06, .27), .045, .045, 6, "recuperator", "Balancing spring")
    m.box(-.46, -.28, -.20, -.06, -.58, -.245, "cast", "Elevating gear")
    handwheel(m, (-.32, -.09, -.67), (0, 0, 1), .105)
    handwheel(m, (-.36, -.155, -.49), (0, 1, 0), .105)


# ------------------------------------------------------------------ 12.8 cm K 40
def k40_barrel(m):
    m.section("animBarrelModel")
    breech(m, -2.42, -1.70, -.15, .245, .245, .05, 0., "Breech of the 12.8 cm K 40")
    m.cyl((-1.70, 0, 0), (-1.50, 0, 0), .205, .205, 8, "barrel")
    m.cyl((1.157, 0, 0), (1.90, 0, 0), .152, .150, 12, "barrel", "12.8 cm K 40 L/61")
    m.cyl((1.90, 0, 0), (5.06, 0, 0), .118, .092, 12, "barrel")
    m.cyl((5.06, 0, 0), (5.36, 0, 0), .100, .100, 12, "brake", "Muzzle brake")
    m.cyl((5.36, 0, 0), (5.50, 0, 0), .105, .165, 12, "brake")
    m.cyl((5.50, 0, 0), (5.55, 0, 0), .165, .160, 12, "brake")
    m.cyl((5.67, 0, 0), (5.72, 0, 0), .150, .150, 12, "brake")
    m.cyl((5.82, 0, 0), (5.88, 0, 0), .150, .125, 12, "brake", muzzle=.064)
    for s in LR:
        m.box(5.54, 5.83, *sorted((s * .095, s * .140)), -.08, .08, "brake")
    m.box(5.54, 5.83, -.09, .09, -.012, .012, "hole")


def k40_cradle(m):
    m.section("barrelModel")
    m.cyl((-1.50, 0, 0), (.93, 0, 0), .215, .215, 12, "cradle", "Jacket of the 12.8 cm K 40")
    m.cyl((.93, 0, 0), (1.157, 0, 0), .200, .190, 12, "cradle")
    for z in (-.13, 0, .13):
        m.cyl((-1.35, .262, z), (-.32, .262, z), .052, .052, 8, "recuperator", "Recoil brake and recuperators")
        m.cyl((-1.72, .262, z), (-1.35, .262, z), .028, .034, 6, "steel")
    for x0, x1 in ((-1.24, -1.17), (-.42, -.28)):
        m.hexa([(x0, .10, -.235), (x1, .10, -.235), (x1, .32, -.195), (x0, .32, -.195), (x0, .10, .235), (x1, .10, .235), (x1, .32, .195), (x0, .32, .195)], "cradle", "Clamps")
    m.box(-1.37, -1.33, -.24, .22, -.33, .33, "cradle", "Frame of the guard rails")
    for s in LR:
        m.side([(-2.55, -.23), (-1.33, -.23), (-1.33, -.15), (-2.55, -.19)], *sorted((s * .255, s * .32)), "steel", "Guard rails")
        m.side([(-2.0, -.17), (-1.37, -.17), (-1.37, .06), (-1.60, -.02)], *sorted((s * .30, s * .32)), "paint")
    m.cyl((0, 0, -.33), (0, 0, .33), .10, .10, 8, "cast", "Trunnions")
    # curved mantlet that moves with the gun
    out = [(.27, .41), (.46, .385), (.62, .20), (.885, -.17), (.885, -.27), (.68, -.56)]
    back = [(.18, .41), (.29, .25), (.40, -.02), (.50, -.25), (.54, -.35), (.62, -.56)]
    for i in range(5):
        m.side([back[i + 1], out[i + 1], out[i], back[i]], -.44, .44, "mantlet", "Mantlet" if i == 0 else None, em=1)
    m.cyl((.60, 0, 0), (.93, 0, 0), .225, .222, 12, "cast", "Collar of the mantlet")
    periscope_sight(m, -.19, .24, -.57, -.22, .66)


def k40_mount(m):
    m.section("turretModel")
    m.pair([(-.96, -.64), (-.10, -.64), (-.10, -.30), (-.96, -.18)], .25, .36, "cast", "Cheeks of the carriage", riv="b")
    m.pair([(-.60, -.30), (.10, -.34), (.06, .10), (-.16, .10)], .25, .36, "cast", riv="b")
    m.box(-.96, .16, -.72, -.60, -.40, .40, "cast", "Base of the gun")
    for s in LR:
        m.cyl((-.80, -.41, s * .36), (-.80, -.41, s * .40), .10, .09, 8, "cast", "Bearings")
    m.box(-.44, -.22, -.14, .06, -.62, -.36, "cast", "Elevating gear")
    handwheel(m, (-.33, -.06, -.72), (0, 0, 1), .15)
    handwheel(m, (-.33, .0, -.52), (0, 1, 0), .145)
