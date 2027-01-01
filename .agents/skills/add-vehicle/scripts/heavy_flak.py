"""The 8.8 cm Flak 18/36/37 with its cross-shaped carriage and the trailer Sd.Ah. 202, in two stances: "firing", on the ground with the arms of the cross down, and
"travelling", hung between the two bogies of the trailer with the side arms folded up.

Each group is made by a function of its own: barrel (recoils), cradle (elevates), mount with fuze setter and crew seats (turns), shield, carriage, side arms, trailer. They
take a Mount of at_guns.py with its origin on the ground below the axis of the turntable: real metres, x forward, y up, z to the right. Shapes were measured on reference
meshes and checked against published figures: barrel of 4.93 m, 5.79 m over the spades of the side arms, trailer 2.30 m wide, top of the recuperator at 2.10 m.
"""
import numpy as np

from at_guns import LR, handwheel

FLAK36 = dict(trunnion=(-.68, 1.68), breech=-.98, muzzle=3.95, hinge=.76, tip=2.84, axle=2.50, wheel=.475)
STANCES = ("firing", "travelling")
LIFT = {"firing": 0., "travelling": .31}  # how high the trailer lifts the carriage


def both(s, a, b):
    return min(s * a, s * b), max(s * a, s * b)


# ------------------------------------------------------------------ gun
def flak36_barrel(m):
    """Breech and barrel of two parts with the joint rings, all that recoils."""
    y = FLAK36["trunnion"][1]
    m.section("animBarrelModel")
    m.box(-.98, -.60, y - .165, y + .135, -.155, .155, "breech", "Breech of the 8.8 cm Flak 36", bore=y, chamber=.060)
    m.hexa([(-.98, y + .135, -.155), (-.60, y + .135, -.155), (-.60, y + .195, -.10), (-.95, y + .195, -.10),
            (-.98, y + .135, .155), (-.60, y + .135, .155), (-.60, y + .195, .10), (-.95, y + .195, .10)], "breech")
    m.rod((-.93, y + .215, .12), (-.70, y + .215, .03), .035, "steel", "Lever of the breech")
    m.box(-.80, -.62, y + .195, y + .29, -.05, .05, "steel", "Piston rods")
    m.cyl((-.60, y, 0), (1.68, y, 0), .142, .142, 12, "barrel", "8.8 cm Flak 36 L/56")
    for x in (1.68, 1.77):
        m.cyl((x, y, 0), (x + .035, y, 0), .157, .157, 12, "cast", "Rings of the barrel joint")
    m.cyl((1.715, y, 0), (1.77, y, 0), .142, .142, 8, "barrel", "Barrel")
    m.cyl((1.805, y, 0), (2.08, y, 0), .142, .138, 12, "barrel", "Barrel")
    m.cyl((2.08, y, 0), (2.52, y, 0), .138, .098, 12, "barrel", "Barrel")
    m.cyl((2.52, y, 0), (3.95, y, 0), .098, .066, 12, "barrel", "Barrel", mouth=.044)


def flak36_cradle(m):
    """Cradle with the recuperator above and the recoil brake below the barrel, loading tray, toothed arc of the elevation."""
    x0, y = FLAK36["trunnion"]
    m.section("barrelModel")
    m.box(-.60, 1.12, 1.33, 1.50, -.095, .095, "cradle", "Cradle of the 8.8 cm Flak")
    for s in LR:
        m.box(-.55, 1.12, 1.50, 1.53, *both(s, .055, .125), "cradle")
        m.side([(-.94, 1.30), (-.18, 1.30), (-.18, 1.60), (-.94, 1.62)], *both(s, .165, .285), "paint", "Sides of the cradle")
        m.cyl((x0, y, s * .285), (x0, y, s * .43), .085, .085, 8, "cast", "Trunnions", flat=1)
    m.cyl((.88, 1.415, 0), (1.42, 1.415, 0), .083, .083, 8, "paint", "Recoil brake")
    # collar that joins barrel and recuperator
    for s in LR:
        m.hexa([(-.53, 1.60, s * .165), (-.15, 1.60, s * .165), (-.15, 1.60, s * .245), (-.53, 1.60, s * .245),
                (-.53, 1.97, s * .085), (-.15, 1.97, s * .085), (-.15, 1.97, s * .130), (-.53, 1.97, s * .130)], "cast", "Collar of the recuperator")
    m.cyl((-.53, 1.985, 0), (.96, 1.985, 0), .115, .115, 10, "paint", "Recuperator")
    m.cyl((.96, 1.985, 0), (1.04, 1.985, 0), .075, .070, 8, "steel")
    m.cyl((-.62, 1.985, 0), (-.53, 1.985, 0), .070, .075, 8, "steel")
    for s in LR:  # strap that hangs the recuperator on the cradle
        m.rod((.755, 1.95, s * .11), (.755, 1.66, s * .175), .030, "paint", "Strap of the recuperator")
        m.rod((.755, 1.66, s * .175), (.755, 1.42, s * .105), .030, "paint")
    # loading tray behind the breech
    m.box(-1.52, -.60, 1.335, 1.365, -.085, .085, "trough", "Loading tray")
    for s in LR:
        m.side([(-1.52, 1.365), (-.94, 1.345), (-.94, 1.48), (-1.52, 1.49)], *both(s, .080, .105), "paint", "Loading tray")
    m.rod((-1.48, 1.45, .17), (-1.10, 1.44, .17), .035, "steel", "Rammer")
    m.rod((-1.10, 1.44, .17), (-.94, 1.44, .22), .030, "steel")
    # toothed arc, struck about the trunnions
    a = np.radians([197, 228, 262, 296, 322])
    for p, q in zip(a, a[1:]):
        f = lambda t, r: (x0 + r * np.cos(t), y + r * np.sin(t))
        m.side([f(p, .62), f(q, .62), f(q, .54), f(p, .54)], -.022, .022, "steel", "Toothed arc")


def flak36_mount(m, old="", new=""):
    """Turntable, the two cheeks that carry the trunnions far back, the cylinders that balance the gun, drives on the right, fuze setter on the left, seats.

    old, new: the states with the fuze setter with two cups of the Flak 36 and with the one of the Flak 37.
    """
    m.section("turretModel")
    m.cyl((0, .87, 0), (0, .93, 0), .36, .36, 12, "cast", "Turntable of the 8.8 cm Flak")
    m.box(-.30, .44, .93, 1.02, -.32, .32, "cast", "Upper mount")
    m.side([(.06, 1.02), (.44, 1.02), (.50, 1.26), (.22, 1.26)], -.20, .20, "paint", "Upper mount")
    for s in LR:
        z = both(s, .315, .395)
        m.side([(-.30, .93), (.44, .93), (.52, 1.30), (-.32, 1.27)], *z, "paint", "Cheeks of the mount")
        m.side([(-.32, 1.27), (.52, 1.30), (.27, 1.54), (-.45, 1.48)], *z, "paint")
        m.side([(-.45, 1.48), (.27, 1.54), (-.25, 1.70), (-.62, 1.80)], *z, "paint")
        m.side([(-.62, 1.545), (-.40, 1.43), (-.60, 1.80), (-.80, 1.66)], *z, "paint")
        m.cyl((-.68, 1.68, s * .395), (-.68, 1.68, s * .425), .115, .10, 8, "cast", "Caps of the trunnions")
        # cylinders with the springs that balance the weight of the barrel
        m.cyl((-.02, 1.285, s * .205), (1.20, 1.285, s * .205), .088, .088, 10, "paint", "Spring cylinders of the balance")
        m.cyl((1.20, 1.285, s * .205), (1.33, 1.285, s * .205), .070, .066, 8, "paint", "Spring cylinders of the balance")
        m.rod((-.60, 1.285, s * .205), (-.02, 1.285, s * .205), .045, "steel", "Rods of the balance")
        m.rod((.49, .98, s * .195), (.49, 1.22, s * .195), .070, "cast")
    # right side: drives, handwheels, data receivers of elevation and azimuth
    m.box(-.44, -.04, .96, 1.20, .395, .455, "paint", "Gear of the elevation")
    m.box(.12, .42, .96, 1.20, .395, .455, "paint", "Gear of the traverse")
    for x in (-.48, .32):
        handwheel(m, (x, .99, .56), (0, 0, 1), .155)
    for x in (-.52, -.13):
        m.box(x, x + .27, 1.37, 1.57, .40, .53, "dials", "Data receivers of elevation and azimuth")
        m.cyl((x + .135, 1.57, .465), (x + .135, 1.605, .465), .045, .045, 6, "paint")
    m.rod((-.28, 1.60, .47), (-.28, 1.72, .47), .05, "paint", "Gun sight ZF 20 E")
    m.box(-.38, -.20, 1.70, 1.81, .43, .53, "gun", "Gun sight ZF 20 E")
    m.cyl((-.50, 1.775, .48), (-.02, 1.775, .48), .030, .026, 6, "gun", eye=1)
    # seats: azimuth in front, elevation and sight behind it and higher, fuze setter on the left
    for (x, y, z), (a, b, c) in (((.0, .70, .78), (.0, .96, .40)), ((-.74, 1.05, .70), (-.42, 1.02, .42)), ((.28, .66, -.84), (.20, .94, -.34))):
        m.rod((a, b, c), (x, y - .03, z), .05, "steel", "Seats of the crew", h=.035)
        m.cyl((x, y, z), (x, y + .035, z), .165, .17, 8, "seat", "Seats of the crew")
    # left side: fuze setter
    m.box(-.42, .14, .97, 1.20, -.47, -.395, "paint", "Bracket of the fuze setter")
    m.side([(-.24, .62), (.10, .62), (.14, 1.16), (-.24, 1.16)], -.67, -.47, "paint", "Fuze setter")
    m.hexa([(-.24, 1.16, -.67), (.14, 1.16, -.67), (.14, 1.16, -.42), (-.24, 1.16, -.42),
            (-.18, 1.36, -.58), (.08, 1.36, -.58), (.08, 1.36, -.42), (-.18, 1.36, -.42)], "dials", "Fuze setter", only=old)
    m.box(-.50, -.24, .66, .90, -.74, -.44, "paint", "Fuze setter", only=old)
    for z in (-.66, -.52):
        m.cyl((-.37, .90, z), (-.37, .97, z), .055, .050, 8, "cup", "Cups for the noses of the shells", only=old)
    m.box(-.20, .10, 1.16, 1.42, -.64, -.44, "dials", "Fuze setter of the Flak 37", only=new)
    m.box(-.46, -.24, .78, 1.02, -.66, -.46, "paint", "Fuze setter of the Flak 37", only=new)
    m.cyl((-.35, 1.02, -.56), (-.35, 1.10, -.56), .062, .056, 8, "cup", "Cup for the nose of the shell", only=new)
    handwheel(m, (.05, .90, -.74), (0, 0, -1), .12)


def flak36_shield(m, **extra):
    """Two plates that lean back on both sides of the slot for the barrel, narrow wings, and on the right the opening for the sight. Its flap hangs
    down in front. The opening reaches the upper edge, higher than it was: a player who sits there has to see aircraft."""
    m.section("turretModel")
    low, top = (.80, .47), (.30, 2.22)
    at = lambda y: low[0] + (top[0] - low[0]) * (y - low[1]) / (top[1] - low[1])
    half = lambda y: 1.0 - .03 * (y - low[1]) / (top[1] - low[1])

    def plate(y0, y1, z0, z1, name="Shield of the 8.8 cm Flak"):
        m.hexa([(at(y0), y0, z0(y0)), (at(y1), y1, z0(y1)), (at(y1), y1, z1(y1)), (at(y0), y0, z1(y0)),
                (at(y0) - .012, y0, z0(y0)), (at(y1) - .012, y1, z0(y1)), (at(y1) - .012, y1, z1(y1)), (at(y0) - .012, y0, z1(y0))], "shield", name, wing=1, **extra)

    k = lambda v: lambda y: v
    plate(.47, 1.15, k(-1.0), k(1.0))
    plate(1.15, 2.22, lambda y: -half(y), k(-.31))
    plate(1.15, 1.42, k(.31), half)  # around the opening of the sight
    plate(1.42, 2.22, k(.31), k(.44))
    plate(1.42, 2.22, k(.90), half)
    for s in LR:
        for y0, y1 in ((.47, 1.30), (1.30, 2.22)):
            a, b, c, d = s * half(y0), s * half(y1), .20 * (1 - (y0 - .47) / 2.4), .20 * (1 - (y1 - .47) / 2.4)
            m.hexa([(at(y0), y0, a), (at(y1), y1, b), (at(y1) - d, y1, b + s * .10), (at(y0) - c * 1.6, y0, a + s * .13),
                    (at(y0) - .012, y0, a - s * .010), (at(y1) - .012, y1, b - s * .010), (at(y1) - d, y1, b + s * .088), (at(y0) - c * 1.6, y0, a + s * .118)], "shield", "Shield of the 8.8 cm Flak", wing=1, **extra)
        m.rod((.05, 1.50, s * .40), (at(1.90) - .01, 1.90, s * .62), .030, "steel", "Stays of the shield", **extra)
        m.rod((.35, 1.10, s * .39), (at(1.05) - .01, 1.05, s * .50), .035, "steel", **extra)
    m.hexa([(at(y) + d, y, z) for d in (.030, .018) for y, z in ((.98, .46), (1.40, .46), (1.40, .88), (.98, .88))], "shield", "Flap of the sight", **extra)
    for z in (.52, .82):
        m.rod((at(1.41) + .02, 1.41, z - .05), (at(1.41) + .02, 1.41, z + .05), .035, "steel", "Hinges of the flap", **extra)


# ------------------------------------------------------------------ carriage
def jack(m, p, up, r=.21):
    """Levelling jack: spindle, nut and foot plate. p: point on the beam, up: direction away from the ground. Raised for the road."""
    c, u = np.array(p, float), np.array(up, float)
    f = lambda d: tuple(c + u * d)
    m.cyl(f(-.20), f(-.165), r, r * .92, 8, "cast", "Foot plates")
    m.cyl(f(-.165), f(.27), .040, .040, 6, "steel", "Spindles")
    m.cyl(f(.11), f(.17), .075, .070, 6, "cast")


def flak36_carriage(m, stance="firing"):
    """Pedestal, lengthwise beam with its two jacks, the stubs that carry the hinges of the side arms."""
    m.section("bodyModel")
    m.cyl((0, .315, 0), (0, .36, 0), .53, .53, 12, "cast", "Flange of the pedestal")
    m.cyl((0, .36, 0), (0, .87, 0), .43, .29, 12, "cast", "Pedestal")
    for i in range(6):
        t = np.pi / 6 + i * np.pi / 3
        m.rod((.50 * np.cos(t), .37, .50 * np.sin(t)), (.36 * np.cos(t), .66, .36 * np.sin(t)), .030, "cast", "Ribs of the pedestal", h=.05)
    m.box(-.50, .50, .085, .315, -.42, .42, "paint", "Carriage in the shape of a cross")
    for s in LR:
        m.plan([(-.27, s * .42), (.27, s * .42), (.25, s * .74), (-.25, s * .74)], .10, .30, "paint", "Carriage in the shape of a cross")
        m.plan([(s * .50, -.30), (s * 1.60, -.155), (s * 1.60, .155), (s * .50, .30)], .085, .315, "paint", "Beams of the carriage")
        m.hexa([(s * 1.60, .085, -.155), (s * 2.80, .135, -.10), (s * 2.80, .135, .10), (s * 1.60, .085, .155),
                (s * 1.60, .315, -.155), (s * 2.80, .285, -.10), (s * 2.80, .285, .10), (s * 1.60, .315, .155)], "paint", "Beams of the carriage")
        m.box(*both(s, 1.50, 1.58), .15, .29, -.55, .55, "paint", "Lugs for the trailer")
        for q in LR:
            m.box(*both(s, 1.47, 1.61), .17, .36, *both(q, .47, .53), "steel", "Lugs for the trailer")
        jack(m, (s * 2.45, .205, 0) if stance == "firing" else (s * 2.45, .30, 0), (0, 1, 0))
        spade(m, (s * 2.72, .21, 0), (0, 1, 0), stance)
    handwheel(m, (.42, .24, .46), (0, 0, 1), .125, "bodyModel")
    handwheel(m, (-.42, .24, -.46), (0, 0, -1), .125, "bodyModel")
    m.box(-.75, -.52, .315, .40, -.11, .11, "paint", "Cable box")


def spade(m, p, up, stance):
    """Stake that nails the arm to the ground. Its point is in the ground or, on the road, drawn up."""
    c, u = np.array(p, float), np.array(up, float)
    low, high = (-.205, .26) if stance == "firing" else (-.12, .50)
    m.rod(c + u * low, c + u * high, .080, "steel", "Ground spikes", h=.050)
    m.rod(c + u * high, c + u * (high + .04), .115, "steel", h=.075)


def flak36_arms(m, stance="firing"):
    """The two side arms on their hinges: flat on the ground, or folded up beside the gun."""
    m.section("bodyModel")
    hx, hy, tip = FLAK36["hinge"], .20, FLAK36["tip"]
    for s in LR:
        out, up = (np.array((0, 0, s * 1.)), np.array((0, 1., 0))) if stance == "firing" else (np.array((0, 1., 0)), np.array((0, 0, -s * 1.)))
        o = np.array((0, hy, s * hx)) + (0 if stance == "firing" else np.array((0, .06, s * .11)))
        f = lambda x, d, h: tuple(o + np.array((x, 0, 0)) + out * d + up * h)
        L = tip - hx
        for a, b, w0, w1, l0, l1, t0, t1 in ((.0, 1.10, .155, .125, -.10, -.09, .10, .095), (1.10, L, .125, .085, -.09, -.055, .095, .075)):
            m.hexa([f(-w0, a, l0), f(w0, a, l0), f(w0, a, t0), f(-w0, a, t0), f(-w1, b, l1), f(w1, b, l1), f(w1, b, t1), f(-w1, b, t1)], "paint", "Side arms of the cross")
        for q in LR:
            m.hexa([f(q * .165, -.10, -.06), f(q * .215, -.10, -.06), f(q * .215, -.10, .07), f(q * .165, -.10, .07),
                    f(q * .165, .22, -.06), f(q * .215, .22, -.06), f(q * .215, .22, .07), f(q * .165, .22, .07)], "cast", "Hinges of the side arms")
            m.rod(f(q * .15, .35, .11), f(q * .10, 1.65, .09), .022, "steel", "Locking rods")
        m.rod(f(-.23, .03, 0), f(.23, .03, 0), .05, "steel", "Hinges of the side arms")
        jack(m, f(0, 1.68, .005 if stance == "firing" else .09), up)
        spade(m, f(0, L - .06, .01), up, stance)


# ------------------------------------------------------------------ trailer Sd.Ah. 202
def sdah202_bogie(m, side, drawbar=False):
    """One of the two bogies with twin wheels, which carry the carriage between them. side: in front (1) or behind (-1) the gun. Drawn on the ground, apart from the lift."""
    X = lambda x: side * (FLAK36["axle"] + x)
    r, r1 = FLAK36["wheel"], FLAK36["wheel"] * .62
    m.section("bodyModel")
    pl = lambda q: q if side > 0 else q[::-1]
    for s in LR:
        for z0, z1 in ((.60, .83), (.87, 1.10)):
            m.cyl((X(0), r, s * z0), (X(0), r, s * z1), r, r, 16, "tyre", "Wheels of the Sd.Ah. 202")
        m.cyl((X(0), r, s * 1.085), (X(0), r, s * 1.108), r1, r1, 12, "rim", "Wheels of the Sd.Ah. 202")
        m.cyl((X(0), r, s * 1.108), (X(0), r, s * 1.145), .085, .07, 8, "cast", "Hubs")
        t = np.radians([18, 55, 92, 130, 165])
        for a, b in zip(t, t[1:]):
            f = lambda q, d: (X(d * np.cos(q)), r + d * np.sin(q))
            m.side(pl([f(a, r + .055), f(b, r + .055), f(b, r + .080), f(a, r + .080)]), *both(s, .57, 1.12), "paint", "Mudguards")
        m.cyl((X(0), 1.165, s * .68), (X(0), 1.165, s * .98), .135, .135, 8, "paint", "Cable drums")
        m.rod((X(.25), .80, s * .36), (X(-.90), .52, s * .50), .075, "paint", "Arms that lift the carriage", h=.11)
        m.box(*both(side, FLAK36["axle"] - 1.0, FLAK36["axle"] - .86), .44, .66, *both(s, .44, .56), "cast", "Hooks")
        m.rod((X(-.45), .56, s * .30), (X(.45), .56, s * .30), .06, "steel", "Leaf springs", h=.10)
        m.rod((X(.40), .82, s * .26), (X(.40), 1.0, s * .26), .09, "paint", "Brake cylinders")
    m.rod((X(0), r, -.60), (X(0), r, .60), .10, "cast", "Axle", h=.12)
    m.plan([(X(-.34), -.36), (X(.46), -.30), (X(.46), .30), (X(-.34), .36)], .72, .84, "paint", "Frame of the Sd.Ah. 202")
    m.cyl((X(.06), .98, -.34), (X(.06), .98, .34), .10, .10, 8, "paint", "Winch")
    for s in LR:
        m.side(pl([(X(-.10), .84), (X(.22), .84), (X(.12), 1.08), (X(.0), 1.08)]), *both(s, .34, .38), "paint", "Winch")
    if drawbar:
        m.rod((X(.40), .74, 0), (X(1.95), .64, 0), .085, "paint", "Drawbar", h=.10)
        for s in LR:
            m.rod((X(.42), .74, s * .30), (X(1.05), .69, 0), .055, "paint", "Drawbar")
        m.cyl((X(2.05), .60, 0), (X(2.05), .67, 0), .095, .095, 8, "steel", "Towing eye")
        m.cyl((X(.34), .95, .55), (X(.34), .98, .55), .18, .17, 8, "seat", "Seat of the brakeman")
        m.rod((X(.34), .95, .55), (X(.30), .80, .32), .05, "steel")


def flak36(t, mount, stance="firing", shield=None, old="", new=""):
    """The whole gun on the model t. mount: the class Mount of at_guns.py. shield: the states with the shield, None for all of them, False for no shield."""
    assert stance in STANCES, stance
    m = mount(t, (0, LIFT[stance], 0))
    flak36_carriage(m, stance)
    flak36_arms(m, stance)
    flak36_mount(m, old or None, new or None)
    if shield is not False:
        flak36_shield(m, only=shield)
    flak36_cradle(m)
    flak36_barrel(m)
    if stance == "travelling":
        ground = mount(t, (0, 0, 0))
        sdah202_bogie(ground, 1)
        sdah202_bogie(ground, -1, drawbar=True)
    return m
