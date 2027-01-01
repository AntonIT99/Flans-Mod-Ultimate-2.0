"""The heavy infantry gun 15 cm sIG 33, for self-propelled mounts, assault guns and a towed carriage.

Made like the guns of at_guns.py: functions of their own for the barrel (recoils), the cradle (elevates) and the mount (turns with the gun), all drawn on a Mount with its
origin on the axis of the trunnions. Shapes and lengths were measured on reference meshes and checked against the published 1.65 m of the barrel.
"""
from at_guns import LR, handwheel

SIG33 = dict(bore=0., breech=.28, muzzle=1.93)  # height of the barrel above the trunnions, rear of the breech, muzzle: the trunnions lie behind the breech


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
