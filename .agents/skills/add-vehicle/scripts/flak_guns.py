"""The anti-aircraft guns 2 cm Flak 38, alone or four of them as the Flakvierling 38, 3 cm Flakvierling 103/38 and 3.7 cm Flak 43, for self-propelled mounts and towed
carriages.

Each gun is made of functions of its own: gun and magazine, cradle (both elevate) and mount with seat, handwheels and sight (turns). They take a Mount of at_guns.py, a
frame with its origin on the axis of the trunnions: real metres, x forward, y up, z to the right. The single gun lies on that axis, its turntable turns on the axis
at FLAK38["turntable"]. Its base and its trailer Sd.Ah. 51 know the stances "firing" and "travelling". Shapes were measured on reference meshes and checked against
published lengths: barrel of 1.30 m, 2.25 m from the rear to the flash hider of the Flak 38; barrel of 2.11 m, 3.30 m in all of the Flak 43; 2.34 m from the rear to
the muzzle brake of the MK 103.
"""
import numpy as np

from at_guns import LR, handwheel
from vehicle_kit import POSITIONS, TRAILER_WHEELS

FLAK38 = dict(breech=-.514, muzzle=1.757, turntable=-.37, floor=-.56)  # rear of the gun, front of the flash hider, axis of the turntable, underside of the turntable
VIERLING = dict(z=.323, low=-.093, high=.166, back=-.10, muzzle=1.657, floor=-.70)  # the four guns beside, below, above and behind the trunnions, underside of the mount
MK103 = dict(z=.33, low=-.235, high=.235, muzzle=2.13, drum=.295)  # the four guns beside, below and above the trunnions; axis of a drum above or below its gun
FLAK43 = dict(breech=-.50, muzzle=2.80, floor=-1.0)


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


def flak38_shield(m, sight=False, **extra):
    """The shield of the single gun: two wings that slope back to the sides and the narrow plate between them, with the slot for the barrel. It turns with the mount.

    sight: the right wing ends lower, so that the gunner sees over it, as on the towed gun. extra: attributes of the boxes, such as only.
    """
    m.section("turretModel")
    for s in LR:
        x, y, z = (.17, .38, .60) if s < 0 or not sight else (.34, .20, .625)  # upper edge
        m.hexa([(.34, -.47, s * .13), (.52, .02, s * .13), (.52, .02, s * .66), (.34, -.47, s * .66),
                (.325, -.465, s * .13), (.505, .02, s * .13), (.505, .02, s * .66), (.325, -.465, s * .66)], "shield", "Shield of the 2 cm Flak 38", wing=1, **extra)
        m.hexa([(.52, .02, s * .13), (x, y, s * .13), (x, y, s * z), (.52, .02, s * .66),
                (.505, .01, s * .13), (x - .015, y - .01, s * .13), (x - .015, y - .01, s * z), (.505, .01, s * .66)], "shield", wing=1, **extra)
        m.rod((.05, .02, s * .15), (.44, .07, s * .15), .025, "steel", **extra)
    m.box(.44, .455, -.47, -.11, -.13, .13, "shield", wing=1, **extra)


def flak38_rack(m, side=-1, n=3):
    """Magazines ready on the turntable beside the gun."""
    for i in range(n):
        flak38_magazine(m, -.36, -.48 + .062 * i, side * .16, side, "turretModel", lying=True)


def flak38_mount(m, seat=True):
    """Turntable with the two cheeks of the single gun, the gunner's seat on the right, handwheels and the sight on its arm. seat: False for none, or the height of its top
    above the trunnions if a player has to see over the shield from it."""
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
    if seat is not True and seat is not False:
        m.rod((-.62, low + .075, .42), (-.40, low + .075, .42), .07, "paint", "Seat of the gunner")
        m.rod((-.64, low + .06, .42), (-.80, seat - .045, .42), .05, "steel")
        m.box(-.97, -.65, seat - .04, seat, .27, .57, "leather", "Seat of the gunner")
        m.side([(-1.04, seat + .09), (-1.01, seat + .09), (-1.05, seat + .27), (-1.08, seat + .27)], .29, .55, "leather")
        m.rod((-.96, seat - .01, .42), (-1.04, seat + .12, .42), .03, "steel")
        m.rod((-.40, low + .10, .35), (-.18, low + .16, .35), .08, "steel", "Pedals", h=.02)
    elif seat:
        m.rod((-.64, low + .075, .42), (-.40, low + .075, .42), .07, "paint", "Seat of the gunner")
        m.rod((-.66, low + .075, .42), (-.80, low + .15, .42), .04, "steel")
        m.box(-.96, -.64, low + .125, low + .155, .27, .57, "leather")
        m.side([(-1.03, -.22), (-1.00, -.22), (-1.04, -.06), (-1.07, -.06)], .29, .55, "leather")


def flak38_details(m, **extra):
    """What is only worth drawing on a gun that stands alone: gears, springs of the balance, toothed arc, hoops of the net, frame of the shield. extra: as for the shield."""
    low = FLAK38["floor"]
    m.section("turretModel")
    for s in LR:
        z = lambda a, b: sorted((s * a, s * b))
        m.cyl((-.27, -.27, s * .130), (-.27, -.27, s * .175), .105, .095, 8, "cast", "Gears of the laying drives")
        m.cyl((-.27, -.27, s * .175), (-.27, -.27, s * .190), .035, .030, 6, "steel")
        m.rod((.06, -.46, s * .155), (.30, -.26, s * .155), .045, "paint", "Springs of the balance")
        m.rod((.30, -.26, s * .155), (.36, -.21, s * .155), .025, "steel")
        m.side([(-.70, low + .035), (-.64, low + .035), (-.56, -.18), (-.61, -.18)], *z(.130, .145), "paint", "Ribs of the cheeks")
        m.side([(.16, low + .035), (.23, low + .035), (.10, -.17), (.05, -.17)], *z(.130, .145), "paint")
        m.box(-.72, .24, low + .035, low + .060, *z(.130, .165), "cast", "Feet of the cheeks")
        # angle irons that stiffen the shield from behind
        for a in (.19, .60):
            m.rod((.325, -.44, s * a), (.492, .0, s * a), .022, "paint", "Frame of the shield", h=.014, **extra)
        m.rod((.402, -.25, s * .15), (.402, -.25, s * .64), .022, "paint", h=.014, **extra)
        m.rod((.20, -.46, s * .15), (.335, -.40, s * .30), .025, "steel", "Stays of the shield", **extra)
    m.rod((-.56, -.09, .18), (-.56, -.27, .18), .022, "steel", "Shaft of the elevating gear")
    m.rod((-.72, .09, .18), (-.58, .22, .30), .018, "steel", "Linkage of the sight")
    m.rod((-.90, .10, .05), (-.90, .10, -.12), .020, "steel", "Handles of the sight column")
    m.box(-.90, -.74, .02, .12, -.03, .05, "gun", "Battery of the sight")
    m.box(-.24, .06, low + .035, low + .25, -.40, -.16, "ammobin", "Chest for magazines")
    m.box(-.25, .07, low + .25, low + .27, -.41, -.15, "ammolid")
    m.section("barrelModel")
    a = np.radians([212, 238, 264, 290])
    for p, q in zip(a, a[1:]):
        f = lambda t, r: (r * np.cos(t), -.084 + r * np.sin(t))
        m.side([f(p, .26), f(q, .26), f(q, .21), f(p, .21)], -.055, -.030, "steel", "Toothed arc")
    for x in (-.25, .215):
        m.box(x, x + .018, -.21, .21, .125, .140, "steel", "Hoops of the net")
        m.box(x, x + .018, -.21, .21, .350, .365, "steel", "Hoops of the net")
        m.box(x, x + .018, .195, .210, .125, .365, "steel", "Hoops of the net")
    m.rod((.0, -.09, .09), (.0, .0, .15), .020, "steel", "Arm of the net")


def flak_sight(m, x, y, z, arm=None, section="turretModel"):
    """The Flakvisier: computing box with the tube of its telescope and the glass of the reflector, on an arm that starts at the point arm."""
    m.section(section)
    m.box(x - .09, x + .09, y - .06, y + .07, z - .075, z + .075, "gun", "Flakvisier 38")
    m.cyl((x - .20, y + .03, z - .05), (x + .12, y + .03, z - .05), .024, .020, 6, "gun", eye=1)
    m.box(x - .02, x + .09, y + .07, y + .17, z - .004, z + .075, "gun")
    if arm:
        m.rod(arm, (x - .04, y - .03, z), .045, "paint", "Arm of the sight")


LIFT38 = .36  # how high the trailer lifts the carriage


def flak38_carriage(m):
    """The three-legged base of the single gun, which lies flat on the ground. m: a Mount with its origin on the ground below the axis of the turntable."""
    m.section("bodyModel")
    m.cyl((0, .055, 0), (0, .128, 0), .50, .50, 12, "cast", "Base with three feet")
    m.plan([(-.94, -.075), (-.30, -.27), (-.30, .27), (-.94, .075)], .060, .122, "paint", "Base with three feet")
    for s in LR:
        m.plan([(.06, s * .47), (.78, s * .78), (.93, s * .68), (.44, s * .20)], .062, .118, "paint", "Base with three feet")
        for a, b in (((-.72, s * .15), (-.72, s * .30)), ((-.72, s * .30), (-.50, s * .30)), ((-.50, s * .30), (-.50, s * .22))):
            m.rod((a[0], .095, a[1]), (b[0], .095, b[1]), .026, "steel", "Handles")
    m.box(.60, .70, .065, .125, -.66, .66, "paint", "Cross beam with the lugs of the trailer")
    for s in LR:
        m.box(.56, .74, .118, .175, *sorted((s * .58, s * .65)), "steel", "Cross beam with the lugs of the trailer")
    low = 0.
    for x, z in ((-.84, 0.), (.86, .74), (.86, -.74)):
        m.cyl((x, low, z), (x, low + .024, z), .115, .105, 8, "cast", "Foot plates")
        m.cyl((x, low + .024, z), (x, low + .205, z), .022, .022, 6, "steel", "Spindles of the feet")
        m.rod((x - .06, low + .19, z), (x + .06, low + .19, z), .020, "steel")
    m.side([(-1.12, .0), (-1.04, .0), (-.90, .115), (-.96, .125)], -.11, .11, "steel", "Spade")


def sdah51(m):
    """Trailer Sd.Ah. 51: a tube bent to a U that takes the base of the gun between its two wheels. It pulls at the rear of the gun, whose barrel points backwards on the
    road. m: with its origin on the ground below the trailer, LIFT38 below that of the base. It shows only in the travelling position."""
    r, z = .44, .735
    for s in LR:
        m.section(TRAILER_WHEELS)
        m.cyl((0, r, s * (z + .02)), (0, r, s * (z + .215)), r, r, 16, "tyre", "Wheels of the Sd.Ah. 51")
        m.cyl((0, r, s * (z + .20)), (0, r, s * (z + .228)), r * .64, r * .60, 12, "rim", "Wheels of the Sd.Ah. 51")
        m.cyl((0, r, s * (z + .228)), (0, r, s * (z + .26)), .07, .06, 8, "cast", "Hubs")
        m.section(POSITIONS["travelling"])
        t = np.radians([15, 52, 90, 128, 168])
        for a, b in zip(t, t[1:]):
            f = lambda q, d: (d * np.cos(q), r + d * np.sin(q))
            m.side([f(a, r + .045), f(b, r + .045), f(b, r + .062), f(a, r + .062)], *sorted((s * (z + .005), s * (z + .235))), "paint", "Mudguards")
        m.rod((-.70, .60, s * .66), (.62, .60, s * .66), .075, "paint", "Frame of the Sd.Ah. 51")
        m.rod((.62, .60, s * .66), (.66, .50, s * .62), .060, "steel", "Hooks")
        m.rod((-.70, .60, s * .66), (-.98, .60, s * .42), .075, "paint", "Frame of the Sd.Ah. 51")
        m.rod((0, r, s * .76), (0, .58, s * .66), .085, "cast", "Cranks of the axle", h=.10)
        m.rod((-1.02, .60, s * .20), (-1.45, .58, s * .06), .050, "paint", "Drawbar")
    m.rod((-.98, .60, -.43), (-.98, .60, .43), .075, "paint", "Frame of the Sd.Ah. 51")
    m.box(-.99, -.90, .46, .58, -.13, .13, "steel", "Lock of the spade")
    m.rod((-1.40, .58, 0), (-1.58, .58, 0), .055, "steel", "Drawbar")
    m.cyl((-1.63, .555, 0), (-1.63, .605, 0), .060, .060, 8, "steel", "Towing eye")
    m.rod((-1.22, .57, .12), (-1.22, .12, .12), .040, "steel", "Prop")


# ------------------------------------------------------------------ 2 cm Flakvierling 38
def vierling_guns(m):
    """The four guns with the frames that join them in pairs. Their magazines point outwards."""
    V = VIERLING
    for s in LR:
        for y, buffer in ((V["low"], -1), (V["high"], 1)):
            flak38_gun(m, V["back"], y, s * V["z"], s, buffer)
        z = lambda a, b: (min(s * a, s * b), max(s * a, s * b))
        m.side([(-.36, V["low"] - .050), (.06, V["low"] - .050), (.06, V["high"] + .046), (-.24, V["high"] + .046)], *z(.255, .277), "cradle", "Frames of the gun pairs")
        m.side([(.10, V["low"] - .062), (.24, V["low"] - .062), (.24, V["high"] + .062), (.10, V["high"] + .062)], *z(.262, .276), "cradle")
        m.cyl((0, 0, s * .17), (0, 0, s * .262), .075, .075, 6, "cast", "Trunnions")


def vierling_mount(m, floor=VIERLING["floor"], racks=True):
    """Housing between the gun pairs, turntable, the gunner's seat behind them, handwheels and the sight on its arm. floor: underside of the turntable."""
    m.section("turretModel")
    m.cyl((.0, floor, 0), (.0, floor + .035, 0), .60, .60, 12, "cast", "Turntable of the 2 cm Flakvierling 38")
    m.side([(-.40, floor + .035), (.52, floor + .035), (.36, -.16), (-.34, -.16)], -.165, .165, "paint", "Housing of the mount")
    m.cyl((.03, .02, -.165), (.03, .02, .165), .33, .33, 10, "paint", flat=1)
    for s in LR:
        m.cyl((.03, .02, s * .165), (.03, .02, s * .195), .20, .17, 8, "cast", flat=1)
    m.box(-.62, -.30, -.10, .22, -.12, .12, "paint", "Gearbox with the pedals")
    m.rod((-.60, -.04, 0), (-.90, -.24, 0), .07, "paint", "Seat of the gunner")
    m.box(-1.03, -.72, -.235, -.20, -.17, .17, "leather")
    m.side([(-1.06, -.16), (-1.03, -.16), (-1.10, .08), (-1.13, .08)], -.17, .17, "leather")
    m.rod((-.96, -.22, 0), (-1.07, -.10, 0), .04, "steel")
    handwheel(m, (-.67, .12, -.25), (1, 0, 0), .12)
    handwheel(m, (-.67, .05, .25), (1, 0, 0), .12)
    m.rod((-.60, .05, -.25), (-.60, .05, .25), .045, "steel")
    for s in LR:
        m.rod((-.42, .20, s * .09), (-.80, .30, s * .09), .035, "paint", "Arm of the sight")
    m.rod((-.80, .30, -.11), (-.80, .30, .11), .04, "paint")
    m.rod((-.79, .30, 0), (-.66, .38, 0), .045, "paint")
    m.rod((-.50, .42, .11), (.28, .30, .20), .022, "steel", "Link of the sight")
    flak_sight(m, -.60, .42, 0)
    if racks:
        for s in LR:
            m.side([(-.14, floor + .035), (.36, floor + .035), (.36, floor + .055), (-.14, floor + .055)], min(s * .20, s * .62), max(s * .20, s * .62), "paint", "Racks of the magazines")
            for x in (.005, .235):
                for i in range(4):
                    flak38_magazine(m, x, floor + .09 + .070 * i, s * .22, s, "turretModel", lying=True)
            m.rod((.355, floor + .05, s * .58), (.355, floor + .36, s * .58), .025, "steel")
            m.rod((-.135, floor + .05, s * .58), (-.135, floor + .36, s * .58), .025, "steel")


def vierling_loaders(m):
    """Seats and foot boards of the two loaders, for a mount that stands free."""
    m.section("turretModel")
    for s in LR:
        m.side([(-.78, -.66), (-.22, -.66), (-.22, -.63), (-.78, -.63)], min(s * .28, s * .86), max(s * .28, s * .86), "floor", "Foot boards of the loaders")
        m.rod((-.34, -.63, s * .80), (-.34, -.22, s * .98), .04, "steel", "Seats of the loaders")
        m.box(-.49, -.20, -.215, -.18, s * .98 - .15, s * .98 + .15, "leather")


def vierling_shield(m):
    """Shield of the Flakvierling: two wide wings, bent back above, and the strips beside the guns, which rise with them."""
    m.section("turretModel")
    for s in LR:
        m.hexa([(.58, -.65, s * .42), (.60, .12, s * .42), (.60, .12, s * 1.15), (.58, -.65, s * 1.02),
                (.565, -.65, s * .42), (.585, .12, s * .42), (.585, .12, s * 1.15), (.565, -.65, s * 1.02)], "shield", "Shield of the 2 cm Flakvierling 38", wing=1)
        m.hexa([(.60, .12, s * .42), (.13, .72, s * .42), (.13, .72, s * .98), (.60, .12, s * 1.15),
                (.585, .11, s * .42), (.115, .71, s * .42), (.115, .71, s * .98), (.585, .11, s * 1.15)], "shield", wing=1)
        m.rod((.05, -.30, s * .20), (.57, -.20, s * .50), .030, "steel")
        m.rod((.20, -.55, s * .20), (.57, -.50, s * .50), .030, "steel")
    m.box(.60, .615, -.65, -.02, -.24, .24, "shield", wing=1)
    m.section("barrelModel")
    for s in LR:
        for (x0, y0), (x1, y1) in (((.52, -.25), (.62, .02)), ((.62, .02), (.50, .34))):
            for a, b in ((.17, .288), (.358, .41)):
                m.hexa([(x0, y0, s * a), (x1, y1, s * a), (x1, y1, s * b), (x0, y0, s * b), (x0 - .012, y0, s * a), (x1 - .012, y1, s * a), (x1 - .012, y1, s * b), (x0 - .012, y0, s * b)],
                       "shield", "Strips of the shield beside the guns", wing=1)


def vierling(m):
    """The complete Flakvierling as it stood on the ground or on a platform."""
    vierling_guns(m)
    vierling_mount(m)
    vierling_loaders(m)
    vierling_shield(m)


# ------------------------------------------------------------------ 3 cm Flakvierling 103/38
def mk103_gun(m, y, z, side):
    """An MK 103: receiver with the cover of the belt feed on the outside, jacket with the gas cylinder on the inside, barrel and the long muzzle brake full of holes."""
    at = lambda a, b=0., c=0.: (a, y + b, z + side * c)
    w = lambda a, b: (min(z + side * a, z + side * b), max(z + side * a, z + side * b))
    m.section("barrelModel")
    m.box(-.15, .46, y - .052, y + .052, *w(-.060, .055), "gun", "Gun 3 cm MK 103")
    m.box(.06, .44, y - .078, y + .078, *w(-.030, .090), "cradle", "Covers of the belt feed")
    m.box(-.05, .06, y - .045, y + .045, *w(.055, .135), "gun")
    m.box(.46, .62, y - .035, y + .035, *w(-.040, .040), "gun")
    m.cyl(at(.62), at(1.02), .050, .050, 8, "gun", "Jacket")
    m.cyl(at(1.02), at(1.10), .054, .054, 8, "gun")
    m.cyl(at(.70, 0, -.073), at(1.08, 0, -.073), .020, .020, 6, "gun", "Gas cylinder")
    m.section("animBarrelModel")
    m.cyl(at(1.02), at(1.16), .046, .031, 8, "gun", "Barrel")
    m.cyl(at(1.16), at(1.87), .029, .029, 8, "gun")
    m.cyl(at(1.79), at(1.87), .036, .036, 8, "hider", "Muzzle brake")
    m.cyl(at(1.87), at(MK103["muzzle"]), .044, .044, 8, "hider", pepper=1, hole=1)


def mk103_drum(m, x, y, z, side, section="barrelModel", handle=True):
    """Drum with a belt of about 40 rounds, which lie along it. x, y, z: middle of its rear end."""
    m.section(section)
    m.cyl((x, y, z), (x + .345, y, z), .140, .140, 10, "belt_drum", "Drums of the ammunition belts")
    if handle:
        m.rod((x + .11, y, z + side * .155), (x + .235, y, z + side * .155), .018, "steel")


def mk103_guns(m):
    """The four guns with the plates that join them in pairs, and their drums: above the upper and below the lower guns."""
    V = MK103
    for s in LR:
        z = lambda a, b: (min(s * a, s * b), max(s * a, s * b))
        m.section("barrelModel")
        m.side([(-.15, -.37), (.70, -.37), (.70, .37), (-.15, .37)], *z(.215, .240), "cradle", "Plates of the gun pairs")
        m.side([(.70, -.30), (.78, -.16), (.78, .16), (.70, .30)], *z(.215, .240), "cradle")
        m.cyl((0, 0, s * .14), (0, 0, s * .215), .10, .10, 8, "cast", "Trunnions")
        for y in (V["low"], V["high"]):
            mk103_gun(m, y, s * V["z"], s)
            k = 1 if y > 0 else -1
            m.box(-.05, .52, y - .016 - .068, y + .016 - .068, *z(.240, .300), "cradle", "Beds of the guns")
            c = y + k * V["drum"]
            mk103_drum(m, .105, c, s * .375, s)
            for x in (.070, .450):  # brackets of the drum
                m.box(x, x + .035, min(y + k * .078, c + k * .03), max(y + k * .078, c + k * .03), *z(.325, .415), "cradle", "Brackets of the drums")
            # curved strip of armour in front of the receiver, above or below the barrel
            for a, b in ((.24, .272), (.385, .43)):
                m.hexa([(.845, 0, s * a), (.700, k * .44, s * a), (.700, k * .44, s * b), (.845, 0, s * b),
                        (.830, 0, s * a), (.685, k * .44, s * a), (.685, k * .44, s * b), (.830, 0, s * b)], "shield", "Strips of armour before the guns", wing=1)


def mk103_mount(m, floor, sight=.44):
    """Housing between the gun pairs, turntable, the gunner's seat behind them, handwheels and the sight, which hangs on two arms and follows the guns through a link.
    floor: underside of the turntable; sight: height of the sight."""
    m.section("turretModel")
    m.cyl((0, floor, 0), (0, floor + .035, 0), .50, .50, 12, "cast", "Turntable of the 3 cm Flakvierling 103/38")
    m.side([(-.38, floor + .035), (.44, floor + .035), (.30, -.20), (-.30, -.20)], -.135, .135, "paint", "Housing of the mount")
    m.cyl((.02, .0, -.135), (.02, .0, .135), .30, .30, 10, "paint", flat=1)
    m.box(-.60, -.24, -.12, .20, -.11, .11, "paint", "Gearbox with the pedals")
    m.rod((-.56, -.06, 0), (-.84, -.18, 0), .07, "paint", "Seat of the gunner")
    m.box(-1.02, -.72, -.175, -.14, -.17, .17, "leather")
    m.side([(-1.05, -.10), (-1.02, -.10), (-1.09, .14), (-1.12, .14)], -.17, .17, "leather")
    m.rod((-.95, -.16, 0), (-1.06, -.04, 0), .04, "steel")
    handwheel(m, (-.66, .12, -.23), (1, 0, 0), .13)
    handwheel(m, (-.66, .03, .23), (1, 0, 0), .12)
    m.rod((-.59, .07, -.23), (-.59, .07, .23), .045, "steel")
    for s in LR:
        m.rod((-.40, .18, s * .09), (-.70, sight - .10, s * .09), .035, "paint", "Arms of the sight")
    m.rod((-.70, sight - .10, -.11), (-.70, sight - .10, .11), .04, "paint")
    m.rod((-.69, sight - .10, 0), (-.62, sight - .03, 0), .045, "paint")
    m.rod((-.69, sight - .10, .12), (-.58, sight + .28, .15), .030, "paint", "Link of the sight")
    m.rod((-.58, sight + .28, .15), (.45, .40, .18), .024, "steel")
    flak_sight(m, -.60, sight, 0)


# ------------------------------------------------------------------ 3.7 cm Flak 43
def flak43_clip(m, x, y, z, side, section="turretModel", n=8):
    """A clip of 8 rounds side by side, the points forward. x, y, z: base of the round next to the gun; the others lie towards side."""
    m.section(section)
    for i in range(n):
        c = z + side * .048 * i
        m.cyl((x, y, c), (x + .265, y, c), .023, .023, 4, "case", "Clips of 8 rounds", flat=0)
        m.cyl((x + .265, y, c), (x + .365, y, c), .018, .006, 4, "shell", flat=0)
    a, b = sorted((z - side * .026, z + side * (.048 * (n - 1) + .026)))
    m.box(x + .005, x + .035, y - .028, y + .010, a, b, "steel")


def flak43_gun(m, z=0., side=-1, strip=.15, loaded=True):
    """Receiver with the tray that feeds the clips from side, barrel with its large flash hider, cradle, and the curved strip of armour that closes the slot of a turret.
    strip: half its width, 0 without it."""
    at = lambda a, b=0.: (a, b, z)
    m.section("barrelModel")
    m.box(-.50, .22, -.085, .075, z - .085, z + .085, "gun", "Gun 3.7 cm Flak 43")
    m.side([(-.44, .075), (.14, .075), (.08, .125), (-.38, .125)], z - .060, z + .060, "gun")
    m.box(.22, .62, -.070, .065, z - .070, z + .070, "gun")
    m.cyl(at(-.56), at(-.50), .045, .055, 8, "gun")
    m.cyl(at(.62), at(.72), .060, .046, 8, "gun")
    m.box(-.40, .80, -.150, -.085, z - .060, z + .060, "cradle", "Cradle with the recoil brake")
    m.cyl(at(.80, -.117), at(.90, -.117), .032, .032, 6, "steel")
    m.cyl((0, -.04, z - .15), (0, -.04, z + .15), .045, .045, 6, "cast", "Trunnions")
    w = lambda a, b: (min(z + side * a, z + side * b), max(z + side * a, z + side * b))
    m.box(-.44, -.02, -.045, -.030, *w(.085, .50), "gun", "Tray for the clips")
    m.box(-.455, -.44, -.045, .030, *w(.085, .50), "gun")
    m.box(-.38, .02, -.02, .04, *w(-.085, -.13), "gun")
    if loaded:
        flak43_clip(m, -.42, -.005, z + side * .115, side, "barrelModel")
    m.section("animBarrelModel")
    m.cyl(at(.68), at(1.20), .036, .034, 8, "barrel", "Barrel")
    m.cyl(at(1.20), at(2.42), .032, .028, 8, "barrel")
    m.cyl(at(2.42), at(2.52), .042, .042, 8, "hider", "Flash hider")
    m.cyl(at(2.52), at(2.80), .040, .078, 8, "hider", slots=1, hole=1)
    if strip:
        m.section("barrelModel")
        r, a = .80, np.radians((-24, -8, 8, 24, 40))
        for i, (p, q) in enumerate(zip(a, a[1:])):
            for u, v in ((-strip, -.05), (.05, strip)) if i == 1 else ((-strip, strip),):
                P = [(k * np.cos(b), k * np.sin(b), z + e) for k in (r, r - .014) for b, e in ((p, u), (q, u), (q, v), (p, v))]
                m.hexa(P, "shield", "Strip of armour behind the slot", wing=1)
        for e in (-strip * .75, strip * .75):
            m.rod((.45, -.05, z + e * .6), (.785, .05, z + e), .028, "steel")


def flak43_mount(m, floor=-.50, half=.0, drum=True, loaders=True, sight=.30):
    """Turntable, cheeks, the drum of the equilibrator on the right, the gunner's seat beside the gun on the right with handwheels and sight.
    floor: underside of the turntable; half: half the distance of two guns on one mount; drum: without it a second gun can be fed from the right;
    sight: height of the sight, low enough that the eye of a seated player looks over it."""
    m.section("turretModel")
    k = .155 + half
    m.cyl((0, floor, 0), (0, floor + .04, 0), .62 + half, .62 + half, 12, "cast", "Turntable of the 3.7 cm Flak 43")
    z = lambda s, a, b: (min(s * (k + a), s * (k + b)), max(s * (k + a), s * (k + b)))
    for s in LR:
        m.side([(-.42, floor + .04), (.46, floor + .04), (.14, .05), (-.14, .05)], *z(s, 0, .030), "paint", "Cheeks of the mount")
    m.box(-.40, .44, floor + .04, floor + .14, -k, k, "paint")
    if drum:
        m.cyl((.02, -.03, k + .03), (.02, -.03, k + .13), .27, .27, 10, "paint", "Drum of the equilibrator", flat=1)
        m.cyl((.02, -.03, k + .13), (.02, -.03, k + .155), .11, .09, 8, "cast", flat=1)
    m.cyl((.02, -.03, -k - .03), (.02, -.03, -k - .07), .15, .13, 8, "cast", flat=1)
    g = k + .36  # the gunner's place
    m.box(.02, .58, floor + .05, floor + .08, k + .03, g + .18, "floor", "Seat of the gunner")
    m.rod((.20, floor + .08, g), (.20, -.33, g), .05, "steel")
    m.box(.05, .35, -.335, -.30, g - .15, g + .15, "leather")
    m.side([(.0, -.26), (.03, -.26), (-.01, -.02), (-.04, -.02)], g - .15, g + .15, "leather")
    m.rod((.08, -.31, g), (.005, -.20, g), .035, "steel")
    m.rod((.44, floor + .08, k + .10), (.44, .10, k + .10), .07, "paint", "Column of the sight")
    handwheel(m, (.50, -.12, g - .02), (1, 0, 0), .115)
    m.rod((.44, -.12, k + .10), (.44, -.12, g), .04, "steel")
    handwheel(m, (.44, -.27, k + .22), (0, 0, 1), .10)
    flak_sight(m, .46, sight, g - .03, arm=(.44, .08, k + .10))
    if loaders:
        x, z, r = -.52 + half, -k - .30 + half / 3, .17 - half / 5  # in the narrower turret of the twin gun nearer to the middle, or the seat reaches through the wall
        m.cyl((x, floor + .28, z), (x, floor + .32, z), r, r + .01, 8, "leather", "Seat of the loader", flat=1)
        m.rod((x, floor + .02, z), (x, floor + .28, z), .045, "steel")


def flak43_shield(m, low=-.62, high=.37):
    """Shield of the free mount: two plates with rounded upper corners, the one on the gunner's side narrower, and a strip over the slot that rises with the gun."""
    m.section("turretModel")
    x = lambda y: .78 - max(y, 0) * .45
    for s, w in ((-1, .80), (1, .74)):
        mid = high - .22
        for (y0, a0), (y1, a1) in (((low, w - .10), (0, w)), ((0, w), (mid, w)), ((mid, w), (high - .07, w - .10)), ((high - .07, w - .10), (high, w - .25))):
            i = .16
            P = [(x(y) - e, y, s * v) for e in (0, .018) for y, v in ((y0, i), (y1, i), (y1, a1), (y0, a0))]
            m.hexa(P, "shield", "Shield of the 3.7 cm Flak 43", wing=1)
        m.rod((.14, -.20, s * .20), (.76, -.10, s * .40), .035, "steel")
    m.box(.765, .78, low, -.16, -.16, .16, "shield", wing=1)


def flak43(m):
    """The gun on a free mount with its shield."""
    flak43_gun(m)
    flak43_mount(m)
    flak43_shield(m)
