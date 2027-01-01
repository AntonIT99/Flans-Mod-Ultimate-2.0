"""The heavy infantry gun 15 cm sIG 33 and the light field howitzer 10.5 cm leFH 18 with muzzle brake, for self-propelled mounts, assault guns and a towed carriage.

Made like the guns of at_guns.py: functions of their own for the barrel (recoils), the cradle (elevates) and the mount (turns with the gun), all drawn on a Mount with its
origin on the axis of the trunnions. Shapes and lengths were measured on reference meshes and checked against the published 1.65 m of the barrel.
"""
from at_guns import LR, handwheel

SIG33 = dict(bore=0., breech=.28, muzzle=1.93)  # height of the barrel above the trunnions, rear of the breech, muzzle: the trunnions lie behind the breech
LEFH18 = dict(bore=0., breech=-.47, muzzle=2.97)  # the barrel without its muzzle brake is the published 2.94 m long


def panorama(m, x, y, z, arm):
    """Panoramic telescope on its bracket. arm: z of the part that holds it."""
    m.box(x - .05, x + .05, y - .16, y - .04, z - .05, z + .05, "gun", "Panoramic telescope")
    m.rod((x, y - .04, z), (x, y + .13, z), .045, "gun")
    m.box(x - .035, x + .05, y + .12, y + .18, z - .03, z + .03, "gun")
    m.rod((x - .02, y - .01, z), (x - .11, y - .01, z), .04, "gun")
    m.rod((x, y - .11, z), (x, y - .11, arm), .04, "steel")


# ------------------------------------------------------------------ 15 cm sIG 33
def sig33_barrel(m, sleeve=True):
    """Barrel and breech, the parts that recoil. sleeve: the claw that runs on the cradle, hidden where armour surrounds the gun."""
    y = SIG33["bore"]
    m.section("animBarrelModel")
    m.box(.28, .57, y - .115, y + .165, -.158, .158, "breech", "Breech of the 15 cm sIG 33", bore=y, chamber=.088)
    m.rod((.33, y + .18, .05), (.54, y + .18, .05), .04, "steel", "Lever of the breech", h=.03)
    m.rod((.52, y + .165, .05), (.52, y + .25, .05), .03, "steel")
    m.cyl((.57, y, 0), (.72, y, 0), .158, .158, 8, "barrel", "15 cm sIG 33 L/11")
    m.cyl((.72, y, 0), (.77, y, 0), .145, .140, 8, "barrel")
    m.cyl((.77, y, 0), (1.40, y, 0), .113, .096, 8, "barrel")
    m.cyl((1.40, y, 0), (1.93, y, 0), .096, .096, 8, "barrel", mouth=.075)
    if sleeve:
        m.hexa([(1.40, -.125, -.15), (1.64, -.125, -.15), (1.64, -.06, -.085), (1.40, -.06, -.085), (1.40, -.125, .15), (1.64, -.125, .15), (1.64, -.06, .085), (1.40, -.06, .085)],
               "steel", "Claw on the cradle")


def sig33_cradle(m, arcs=True):
    """Long trough with the recoil brake, open behind, where the breech slides back; the arms of the trunnions and the toothed arcs of the elevation."""
    m.section("barrelModel")
    m.box(.26, 1.85, -.275, -.126, -.142, .142, "cradle", "Cradle of the 15 cm sIG 33")
    m.box(1.85, 1.91, -.29, -.105, -.142, .142, "cradle")
    m.box(-.767, .26, -.275, -.250, -.142, .142, "cradle")
    m.pair([(-.767, -.25), (.26, -.25), (.26, -.126), (-.767, -.126)], .115, .142, "cradle")
    m.pair([(-.14, -.27), (.33, -.27), (.05, .07), (-.06, .07)], .143, .185, "cast", "Arms of the trunnions")
    m.cyl((0, .0, -.25), (0, .0, -.185), .055, .055, 6, "cast", "Trunnions")
    m.cyl((0, .0, .185), (0, .0, .25), .055, .055, 6, "cast")
    if arcs:
        for s in LR:
            for (xa, ya), (xb, yb) in zip(((-.33, -.36), (-.15, -.47), (.15, -.47)), ((-.15, -.47), (.15, -.47), (.31, -.37))):
                m.rod((xa, ya, s * .165), (xb, yb, s * .165), .035, "steel", "Toothed arcs of the elevation", h=.06)
            m.rod((-.33, -.36, s * .165), (-.14, -.25, s * .165), .035, "steel")
            m.rod((.31, -.37, s * .165), (.25, -.25, s * .165), .035, "steel")
    panorama(m, -.10, .33, -.34, -.185)


def sig33_mount(m, floor=-.80, rear=-.62):
    """The two side walls of the carriage that carry the trunnions, the balancing springs and the handwheels. floor: height of what it stands on; rear: where its foot ends."""
    m.section("turretModel")
    m.pair([(rear, floor), (.42, floor), (.34, floor + .30), (-.36, floor + .30)], .205, .235, "cast", "Walls of the carriage")
    m.pair([(-.36, floor + .30), (.34, floor + .30), (.08, .07), (-.08, .07)], .205, .235, "cast")
    m.box(rear, .42, floor, floor + .05, -.205, .205, "cast", "Base of the carriage")
    for s in LR:
        m.cyl((-.02, -.16, s * .285), (-.70, -.44, s * .285), .055, .055, 6, "paint", "Balancing springs")
        m.rod((-.70, -.44, s * .285), (-.80, -.48, s * .285), .05, "steel")
    handwheel(m, (-.36, -.18, -.40), (1, 0, 0), .11)
    handwheel(m, (-.30, -.36, -.42), (0, 0, -1), .10)


# ------------------------------------------------------------------ 10.5 cm leFH 18 M
def lefh18_barrel(m):
    """Barrel and breech, the parts that recoil; the muzzle brake is a function of its own."""
    m.section("animBarrelModel")
    m.box(-.47, -.08, -.145, .150, -.145, .145, "breech", "Breech of the 10.5 cm leFH 18", bore=0., chamber=.062)
    m.side([(-.30, .150), (-.12, .150), (-.12, .22), (-.16, .22)], -.03, .03, "steel", "Hook of the recuperator")
    for x in (-.585, -.50):
        m.rod((x, -.16, .11), (x, -.05, .11), .025, "steel", "Lever of the breech")
    m.rod((-.585, -.05, .11), (-.40, -.05, .155), .025, "steel")
    m.cyl((-.08, 0, 0), (.10, 0, 0), .140, .128, 8, "barrel", "10.5 cm leFH 18 L/28")
    m.cyl((.10, 0, 0), (1.35, 0, 0), .112, .103, 8, "barrel")
    m.cyl((1.35, 0, 0), (2.46, 0, 0), .094, .080, 8, "barrel")
    m.box(1.30, 1.50, -.17, -.06, -.085, .085, "steel", "Claw on the cradle")


def lefh18_brake(m, size=1., note="Muzzle brake", **extra):
    """A pear with one large window on each side and a rib across it. size: the brake of the first guns was larger."""
    m.section("animBarrelModel")
    r, x0, x1, end = .118 * size, 2.46, 2.60, 2.97 + (size - 1) * .35
    m.cyl((x0 - .12, 0, 0), (x0, 0, 0), .088, .088, 8, "brake", note, **extra)
    m.cyl((x0, 0, 0), (x1, 0, 0), .088, r, 8, "brake", **extra)
    for s in LR:
        m.hexa([(x1, s * .068, -r * .62), (end - .045, s * .068, -r * .62), (end - .045, s * r * .95, -r * .42), (x1, s * r * .95, -r * .42),
                (x1, s * .068, r * .62), (end - .045, s * .068, r * .62), (end - .045, s * r * .95, r * .42), (x1, s * r * .95, r * .42)], "brake", **extra)
    m.box(x1 + .10, x1 + .125, -r * .8, r * .8, -r * .78, r * .78, "brake", **extra)
    m.cyl((end - .045, 0, 0), (end, 0, 0), r, r * .97, 8, "brake", hole=1, caliber=.0525, **extra)


def lefh18_cradle(m):
    """Long trough with the recoil brake, open behind, where the breech slides back; the recuperator above the barrel and the arms that carry both."""
    m.section("barrelModel")
    m.box(-.02, 1.65, -.29, -.155, -.125, .125, "cradle", "Cradle of the 10.5 cm leFH 18")
    m.box(1.65, 1.68, -.30, -.145, -.14, .14, "cradle")
    m.cyl((1.68, -.222, 0), (1.80, -.222, 0), .058, .048, 6, "steel", "Recoil brake")
    m.box(-1.29, -.02, -.29, -.265, -.125, .125, "cradle")
    m.pair([(-1.29, -.265), (-.02, -.265), (-.02, -.155), (-1.29, -.155)], .100, .125, "cradle")
    m.cyl((.0, .285, 0), (1.42, .285, 0), .050, .050, 8, "cradle", "Recuperator")
    m.cyl((-.08, .285, 0), (.05, .285, 0), .066, .066, 8, "cradle")
    m.cyl((1.40, .285, 0), (1.50, .285, 0), .066, .058, 8, "cradle")
    for s in LR:
        m.rod((.0, .02, s * .165), (.0, .27, s * .06), .075, "cast", "Arms of the recuperator", h=.030, up=(0, .3, s))
        m.side([(-.10, -.22), (.12, -.22), (.08, .07), (-.08, .07)], *sorted((s * .142, s * .178)), "cast", "Arms of the trunnions")
        m.cyl((0, 0, s * .175), (0, 0, s * .235), .055, .055, 6, "cast", "Trunnions")
        # hoop that holds the front of the recuperator
        m.rod((1.28, -.30, s * .145), (1.28, .05, s * .145), .022, "steel", "Hoop of the recuperator")
        m.rod((1.28, .05, s * .145), (1.28, .22, s * .05), .022, "steel")
        m.box(1.22, 1.33, -.355, -.29, *sorted((s * .09, s * .17)), "steel")
    panorama(m, .0, .20, -.34, -.20)


def lefh18_mount(m, floor=-.45):
    """Walls of the top carriage, the balancing springs on both sides and the handwheels. floor: height of the turntable."""
    m.section("turretModel")
    for s in LR:
        z = sorted((s * .182, s * .212))
        m.side([(-.12, floor), (.52, floor), (.50, floor + .19), (-.10, floor + .19)], *z, "cast", "Walls of the carriage")
        m.side([(-.10, floor + .19), (.44, floor + .19), (.07, .07), (-.07, .07)], *z, "cast")
        m.cyl((.52, floor + .13, s * .255), (.18, .28, s * .255), .048, .048, 6, "paint", "Balancing springs")
        m.rod((.58, floor + .02, s * .255), (.52, floor + .13, s * .255), .05, "steel")
    m.box(-.12, .54, floor, floor + .05, -.182, .182, "cast", "Base of the carriage")
    handwheel(m, (-.20, -.30, -.40), (1, 0, 0), .11)
    m.rod((-.18, -.30, -.40), (.20, -.30, -.40), .05, "steel")
    handwheel(m, (-.22, -.30, .40), (0, 0, 1), .125)
    m.rod((-.22, -.30, .38), (-.05, -.30, .20), .07, "steel")
