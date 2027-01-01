"""The anti-aircraft gun 2 cm Flak 38, alone or four of them as the Flakvierling 38, for self-propelled mounts and towed carriages.

Each gun is made of functions of its own: gun and magazine, cradle (both elevate) and mount with seat, handwheels and sight (turns). They take a Mount of at_guns.py, a
frame with its origin on the axis of the trunnions: real metres, x forward, y up, z to the right. The single gun lies on that axis, its turntable turns on the axis
at FLAK38["turntable"]. Shapes were measured on reference meshes and checked against published lengths: barrel of 1.30 m, 2.25 m from the rear to the flash hider.
"""
import numpy as np

from at_guns import LR, handwheel

FLAK38 = dict(breech=-.514, muzzle=1.757, turntable=-.37, floor=-.56)  # rear of the gun, front of the flash hider, axis of the turntable, underside of the turntable


def flak38_magazine(m, x=0., y=0., z=0., side=-1, section="barrelModel", lying=False):
    """Curved magazine with 20 rounds. side: to the left (-1) or right of the gun, whose axis is at x, y, z. lying: as ready ammunition, x, y, z is then its open end."""
    m.section(section)
    a = 0. if lying else .045
    w = lambda d: z + side * (a + d)
    rows = [(0., -.115, .105), (.17, -.100, .115), (.325, -.065, .150)]  # distance from the gun, rear, front
    for i, ((d0, r0, f0), (d1, r1, f1)) in enumerate(zip(rows, rows[1:])):
        lean = .045 if i else 0.  # the bottom stands square to the curve
        p = [(x + r0, w(d0)), (x + f0, w(d0)), (x + f1, w(d1 - lean)), (x + r1, w(d1))]
        m.hexa([(u, y - .0275, v) for u, v in p] + [(u, y + .0275, v) for u, v in p], "magazine", "Magazines of 20 rounds")
    r, f = (x + rows[2][1], w(rows[2][0])), (x + rows[2][2], w(rows[2][0] - .045))
    out = side * .014
    p = [(r[0] - .006, r[1]), (f[0] + .006, f[1]), (f[0] + .010, f[1] + out), (r[0] - .002, r[1] + out)]
    m.hexa([(u, y - .033, v) for u, v in p] + [(u, y + .033, v) for u, v in p], "magazine")


def flak38_gun(m, x=0., y=0., z=0., side=-1, buffer=1, magazine=True, section="barrelModel"):
    """Receiver, jacket, barrel and flash hider. buffer: the tube of the recoil spring above (1) or below (-1) the gun."""
    m.section(section)
    at = lambda a, b=0.: (x + a, y + b, z)
    m.cyl(at(-.514), at(-.42), .022, .022, 6, "gun", "Gun 2 cm Flak 38")
    m.box(x - .42, x + .115, y - .050, y + .046, z - .046, z + .046, "gun")
    m.cyl(at(.115), at(.37), .049, .049, 8, "gun")
    m.cyl(at(.37), at(.475), .053, .053, 8, "gun")
    m.cyl(at(.475), at(.62), .046, .044, 8, "gun")
    m.cyl(at(.62), at(1.53), .024, .021, 8, "gun", "Barrel")
    m.cyl(at(1.53), at(1.665), .026, .025, 8, "hider", "Flash hider", slots=1)
    m.cyl(at(1.665), at(1.757), .025, .037, 8, "hider", hole=1)
    b = .078 * buffer
    m.cyl(at(-.42, b), at(.17, b), .020, .020, 6, "gun", "Recoil spring and cocking handle")
    m.box(x + .17, x + .29, y + b - .024, y + b + .024, z - .026, z + .026, "gun")
    m.rod((x - .45, y + b, z - .045), (x - .45, y + b, z + .045), .016, "steel")
    m.box(x - .135, x + .130, y - .036, y + .036, min(z + side * .046, z + side * .062), max(z + side * .046, z + side * .062), "gun", "Magazine well")
    if magazine:
        flak38_magazine(m, x, y, z, side, section)


def flak38_cradle(m):
    """The bed of the single gun, on which it slides, with the trunnions."""
    m.section("barrelModel")
    m.box(-.335, .30, -.098, -.070, -.072, .072, "cradle", "Cradle of the 2 cm Flak 38")
    m.side([(.12, -.070), (.29, -.070), (.235, .012), (.175, .012)], -.085, -.058, "cradle")
    m.side([(.12, -.070), (.29, -.070), (.235, .012), (.175, .012)], .058, .085, "cradle")
    m.cyl((0, -.084, -.150), (0, -.084, .150), .030, .030, 6, "cast", "Trunnions")


def flak38_net(m):
    """Bag of wire mesh on the right, which catches the empty cases."""
    m.section("barrelModel")
    m.box(-.24, .22, -.20, .20, .13, .36, "mesh", "Net for the empty cases")
    m.side([(-.17, -.35), (.17, -.35), (.22, -.20), (-.24, -.20)], .20, .42, "mesh")


def flak38_shield(m):
    """The shield of the single gun: two wings that slope back to the sides and the narrow plate between them, with the slot for the barrel. It turns with the mount."""
    m.section("turretModel")
    for s in LR:
        m.hexa([(.34, -.47, s * .13), (.52, .02, s * .13), (.52, .02, s * .66), (.34, -.47, s * .66),
                (.325, -.465, s * .13), (.505, .02, s * .13), (.505, .02, s * .66), (.325, -.465, s * .66)], "shield", "Shield of the 2 cm Flak 38", wing=1)
        m.hexa([(.52, .02, s * .13), (.17, .38, s * .13), (.17, .38, s * .60), (.52, .02, s * .66),
                (.505, .01, s * .13), (.155, .37, s * .13), (.155, .37, s * .60), (.505, .01, s * .66)], "shield", wing=1)
        m.rod((.05, .02, s * .15), (.44, .07, s * .15), .025, "steel")
    m.box(.44, .455, -.47, -.11, -.13, .13, "shield", wing=1)


def flak38_rack(m, side=-1, n=3):
    """Magazines ready on the turntable beside the gun."""
    for i in range(n):
        flak38_magazine(m, -.36, -.48 + .062 * i, side * .16, side, "turretModel", lying=True)


def flak38_mount(m, seat=True):
    """Turntable with the two cheeks of the single gun, the gunner's seat on the right, handwheels and the sight on its arm."""
    c, low = FLAK38["turntable"], FLAK38["floor"]
    m.section("turretModel")
    m.cyl((c, low, 0), (c, low + .035, 0), .46, .46, 12, "cast", "Turntable of the 2 cm Flak 38")
    for s in LR:
        z = lambda a, b: (min(s * a, s * b), max(s * a, s * b))
        m.side([(-.72, low + .035), (.24, low + .035), (.10, -.16), (-.62, -.16)], *z(.105, .130), "paint", "Cheeks of the mount")
        m.side([(-.40, -.16), (.10, -.16), (.05, -.045), (-.09, -.045)], *z(.105, .130), "paint")
    m.box(-.72, -.56, low + .035, -.16, -.105, .105, "paint")
    m.box(-.95, -.56, -.16, .0, .04, .17, "paint", "Column of the sight")
    m.side([(-.93, .0), (-.72, .0), (-.72, .20), (-.93, .20)], .08, .16, "paint")
    handwheel(m, (-.49, -.09, .29), (0, 0, 1), .11)
    handwheel(m, (-.83, -.28, .09), (0, 1, 0), .11)
    flak_sight(m, -.60, .25, .36, arm=(-.82, .22, .14))
    if seat:
        m.rod((-.64, low + .075, .42), (-.40, low + .075, .42), .07, "paint", "Seat of the gunner")
        m.rod((-.66, low + .075, .42), (-.80, low + .15, .42), .04, "steel")
        m.box(-.96, -.64, low + .125, low + .155, .27, .57, "leather")
        m.side([(-1.03, -.22), (-1.00, -.22), (-1.04, -.06), (-1.07, -.06)], .29, .55, "leather")


def flak_sight(m, x, y, z, arm=None, section="turretModel"):
    """The Flakvisier: computing box with the tube of its telescope and the glass of the reflector, on an arm that starts at the point arm."""
    m.section(section)
    m.box(x - .09, x + .09, y - .06, y + .07, z - .075, z + .075, "gun", "Flakvisier 38")
    m.cyl((x - .20, y + .03, z - .05), (x + .12, y + .03, z - .05), .024, .020, 6, "gun", eye=1)
    m.box(x - .02, x + .09, y + .07, y + .17, z - .004, z + .075, "gun")
    if arm:
        m.rod(arm, (x - .04, y - .03, z), .045, "paint", "Arm of the sight")
