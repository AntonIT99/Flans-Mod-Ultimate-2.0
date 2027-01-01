"""Carriages of towed guns: spoked wheels, axle, split trails with spades and fixed lower shield, for the 7.5 cm Pak 40 and the 10.5 cm leFH 18.

They belong to the guns of at_guns.py and howitzers.py and are drawn on a Model in real metres: x forward from the axis on which the gun traverses, y up from the ground, z to
the right. Every trail takes a stance and fills its array (POSITIONS): FIRING has its trails spread and its spades on the ground, TRAVELLING has the trails closed and the spades out of the way.
Trails are drawn as if they ran straight back and are then turned about their hinges, so another stance needs nothing but another angle.
Each wheel fills an array of its own (WHEELS) and turns about its axle. Shapes were measured on reference meshes and checked against published dimensions.
"""
import numpy as np

from at_guns import LR, Mount, pak40_shield
from vehicle_kit import POSITIONS

FIRING, TRAVELLING = "firing", "travelling"
WHEELS = {-1: "leftBackWheelModel", 1: "rightBackWheelModel"}  # these arrays spin without steering; the game draws them with the parts backLeftWheel and backRightWheel
PAK40_CARRIAGE = dict(axle=(.325, .47), wheel=.47, trunnion=.806, hinge=(-.12, .44, .428), spread=33., closed=-5.)
LEFH18_CARRIAGE = dict(axle=(.0, .642), wheel=.642, trunnion=(-.19, 1.217), hinge=(-.03, .62, .40), spread=23.5, closed=-2.5)


class Turned(Mount):
    """A Mount turned by degrees about its vertical axis: outwards for a trail on the side s that runs towards -x. tilt: turns about the axis across it first, rear end up."""

    def __init__(self, t, at, degrees, s=1, tilt=0.):
        super().__init__(t, at)
        a, b = np.radians((degrees, tilt))
        c, d = np.cos(a), np.sin(a) * s
        self.R = np.array([(c, 0, d), (0, 1, 0), (-d, 0, c)]) @ np.array([(np.cos(b), np.sin(b), 0), (-np.sin(b), np.cos(b), 0), (0, 0, 1)])

    def p(self, x, y, z=0.):
        return self.at + self.R @ np.array((x, y, z), float)


def spoked_wheel(t, s, axle, rings, z, spokes, hub, segments=16):
    """A wheel with real gaps between its spokes. rings: outer, and inner radius of the tyre, inner radius of the rim; z: inner and outer side; spokes: number, width at the hub
    and at the rim, and how far they stand out at the hub; hub: (z0, z1, r0, r1, sides) of its round parts from the inside outwards."""
    t.section(WHEELS[s])
    c, (r0, r1, r2), (z0, z1) = np.array((*axle, 0.)), rings, z
    extra = dict(pivot=t.units([c])[0], centre=c, rim=r1)
    at = lambda r, a, w: c + (r * np.cos(a), r * np.sin(a), s * w)
    step, k = 2 * np.pi / segments, 1 / np.cos(np.pi / segments)
    for i in range(segments):
        a, b = (i - .5) * step, (i + .5) * step
        ring = [at(r, q, z0) for r, q in ((r2 * k, a), (r0 * k, a), (r0 * k, b), (r2 * k, b))] + [at(r, q, z1) for r, q in ((r2 * k, a), (r0 * k, a), (r0 * k, b), (r2 * k, b))]
        t.add(t.corners(ring, "tyre"), "Rim with its solid rubber tyre", **extra)
    n, w0, w1, out = spokes
    m, inner = (z0 + z1) / 2, min(h[2] for h in hub) * .6
    for i in range(n):
        a = (i + .5) * 2 * np.pi / n
        u, v = np.array((np.cos(a), np.sin(a), 0)), np.array((-np.sin(a), np.cos(a), 0))
        q = [c + u * r + v * w * e + (0, 0, s * d) for r, w, d0, d1 in ((inner, w0 / 2, m - .045, m + out), (r2 + .01, w1 / 2, m - .025, m + .025)) for e, d in ((-1, d0), (1, d0), (1, d1), (-1, d1))]
        t.add(t.corners(q, "spoke"), "Spokes", **extra)
    for h0, h1, a, b, sides in hub:
        t.cyl(c + (0, 0, s * h0), c + (0, 0, s * h1), a, b, sides, "hub", "Hub", pivot=extra["pivot"], centre=c, rim=r1)


def flat_plate(m, x, y0, y1, half, d=.02, note=None, lean=0., material="shield"):
    """An upright plate across the carriage, lean: how far its lower edge lies further back."""
    return m.hexa([(x - d - lean, y0, -half), (x - lean, y0, -half), (x, y1, -half), (x - d, y1, -half), (x - d - lean, y0, half), (x - lean, y0, half), (x, y1, half), (x - d, y1, half)],
                  material, note, inward=np.array((-1., 0, 0)))


# ------------------------------------------------------------------ 7.5 cm Pak 40
def pak40_wheels(t):
    for s in LR:
        spoked_wheel(t, s, PAK40_CARRIAGE["axle"], (.47, .385, .335), (.755, .915), (8, .075, .050, .050), ((.70, .80, .19, .19, 8), (.80, .915, .095, .080, 8), (.915, 1.0, .068, .055, 6)))


def pak40_trail(t, s, stance):
    """One of the two tubes with its bracket, spade, handles and the rod that it carries. The right one has the towing eye."""
    c = PAK40_CARRIAGE
    (x, y, z), a = c["hinge"], c["spread"] if stance == FIRING else c["closed"]
    m = Turned(t, (x, y, s * z), a, s)
    m.section(POSITIONS[stance])
    m.side([(-.26, -.075), (.05, -.085), (.05, .17), (-.24, .09)], -.075, .075, "cast", "Brackets of the trails")
    m.cyl((0, -.11, 0), (0, .20, 0), .05, .05, 6, "cast", "Hinges of the trails")
    fall = lambda u: -.005 - .325 * (-u / 2.72)
    m.cyl((-.20, fall(-.2), 0), (-2.72, fall(-2.72), 0), .068, .062, 8, "paint", "Trails")
    # spade: a blade that bites into the ground and a wide plate that leans back above it
    b, w = -2.70, .26
    m.hexa([(b - .05, -.62, -w * .8), (b + .00, -.62, -w * .8), (b + .03, -.36, -w), (b - .02, -.36, -w), (b - .05, -.62, w * .8), (b + .00, -.62, w * .8), (b + .03, -.36, w), (b - .02, -.36, w)], "spade", "Spades")
    m.hexa([(b - .02, -.36, -w), (b + .03, -.36, -w), (b - .15, -.17, -w * .9), (b - .19, -.17, -w * .9), (b - .02, -.36, w), (b + .03, -.36, w), (b - .15, -.17, w * .9), (b - .19, -.17, w * .9)], "spade")
    m.side([(b - .02, -.36), (b + .26, -.33), (b + .16, -.26), (b - .11, -.21)], -.02, .02, "cast", "Ribs of the spades")
    # handles for the crew, one in the middle and one at the end
    for u, h in ((-1.35, .085), (-2.30, .10)):
        for e in (-.10, .10):
            m.rod((u + e, fall(u + e) + .04, 0), (u + e * .8, fall(u) + .06 + h, 0), .022, "steel", "Handles of the trails")
        m.rod((u - .09, fall(u) + .06 + h, 0), (u + .09, fall(u) + .06 + h, 0), .024, "steel")
    m.rod((-2.44, fall(-2.44) + .05, 0), (-2.52, fall(-2.5) + .17, 0), .024, "steel", "Lever of the trail lock")
    m.rod((-2.52, fall(-2.5) + .17, 0), (-2.25, fall(-2.2) + .22, 0), .024, "steel")
    for u, e in ((-.38, .088), (-1.55, .088)):
        m.box(u - .03, u + .03, fall(u) - .035, fall(u) + .035, *sorted((s * .05, s * (e + .02))), "steel", "Holders of the rod")
    m.rod((-.28, fall(-.28) + .01, s * .09), (-1.70, fall(-1.70) + .01, s * .09), .032, "wood", "Rod of the barrel brush")
    if s > 0:
        y = fall(-2.1)
        m.hexa([(-2.50, fall(-2.5) - .03, -.13), (-2.50, fall(-2.5) - .03, -.08), (-2.50, fall(-2.5) + .03, -.08), (-2.50, fall(-2.5) + .03, -.13),
                (-1.88, y - .025, -.15), (-1.88, y - .025, -.11), (-1.88, y + .035, -.11), (-1.88, y + .035, -.15)], "steel", "Towing eye, folded against the trail")
        m.box(-1.88, -1.77, y - .02, y + .03, -.175, -.085, "steel")


def pak40_carriage(t):
    """Everything below the turntable. Draw it before or after the gun of at_guns.py, whose trunnions stand at x = 0 and PAK40_CARRIAGE['trunnion'] above the ground."""
    m = Mount(t, (0, 0, 0))
    ax, ay = PAK40_CARRIAGE["axle"]
    m.section("bodyModel")
    m.box(-.20, .20, .385, .450, -.34, .34, "cast", "Saddle below the turntable")
    m.hexa([(-.20, .385, -.34), (-.02, .385, -.34), (-.02, .450, -.34), (-.20, .450, -.34), (-.17, .375, -.50), (-.06, .375, -.50), (-.06, .405, -.50), (-.17, .405, -.50)], "cast", "Lugs of the trails")
    m.hexa([(-.20, .385, .34), (-.02, .385, .34), (-.02, .450, .34), (-.20, .450, .34), (-.17, .375, .50), (-.06, .375, .50), (-.06, .405, .50), (-.17, .405, .50)], "cast")
    m.box(ax - .075, ax + .075, ay - .065, ay + .065, -.60, .60, "cast", "Axle with the torsion bars")
    for s in LR:
        m.cyl((ax, ay, s * .60), (ax, ay, s * .71), .06, .06, 6, "cast", "Ends of the axle")
        m.side([(ax - .30, ay - .05), (ax - .05, ay - .045), (ax - .05, ay + .045), (ax - .30, ay + .05)], *sorted((s * .56, s * .62)), "cast", "Arms of the springs")
        m.box(.17, .715, .485, .535, *sorted((s * .36, s * .43)), "cast", "Arms of the lower shield")
    m.box(.18, .26, .39, .46, -.33, .33, "cast")
    flat_plate(m, .735, .445, .625, .735, note="Fixed lower shield")
    flat_plate(m, .735, .165, .435, .725, lean=.03, note="Apron, hinged to the lower shield")
    for z in (-.55, -.19, .19, .55):
        m.box(.735, .752, .415, .465, z - .035, z + .035, "steel", "Hinges of the apron")
    m.rod((.72, .62, -.62), (.76, .67, -.62), .03, "steel", "Marker lamp")
    m.cyl((.73, .69, -.62), (.80, .69, -.62), .055, .055, 6, "lamp")


# ------------------------------------------------------------------ 10.5 cm leFH 18
def lefh18_wheels(t):
    for s in LR:
        spoked_wheel(t, s, LEFH18_CARRIAGE["axle"], (.642, .585, .545), (.775, .935), (12, .105, .060, .055), ((.72, .80, .27, .27, 8), (.80, .905, .265, .235, 8), (.905, .955, .11, .095, 6), (.955, 1.0, .06, .05, 6)))


def lefh18_trail(t, s, stance):
    """A box girder that tapers to the rear, with a broad spade on a hinge, folded up on the trail for the march. The left one has the towing eye."""
    c = LEFH18_CARRIAGE
    (x, y, z), a = c["hinge"], c["spread"] if stance == FIRING else c["closed"]
    m = Turned(t, (x, y, s * z), a, s)
    m.section(POSITIONS[stance])
    low, high = (lambda u: -.165 + .080 * u), (lambda u: .165 + .132 * u)
    m.cyl((0, -.20, 0), (0, .20, 0), .065, .065, 6, "cast", "Hinges of the trails")
    w = .065
    for (u0, w0), (u1, w1) in (((.06, .055), (-.35, w)), ((-.35, w), (-1.80, w * .95)), ((-1.80, w * .95), (-3.25, w * .85))):
        m.hexa([(u0, low(u0), -w0), (u0, high(u0), -w0), (u0, high(u0), w0), (u0, low(u0), w0), (u1, low(u1), -w1), (u1, high(u1), -w1), (u1, high(u1), w1), (u1, low(u1), w1)], "trail", "Trails")
    e = -3.25
    m.hexa([(e, low(e), -.055), (e, high(e), -.055), (e, high(e), .055), (e, low(e), .055), (e - .18, -.60, -.05), (e - .18, -.42, -.05), (e - .18, -.42, .05), (e - .18, -.60, .05)], "trail")
    m.box(e - .19, e - .04, -.615, -.545, -.085, .085, "cast", "Feet of the trails")
    # spade
    hinge = (-2.92, high(-2.92) + .035)
    k = Turned(t, m.p(*hinge), a, s, 0. if stance == FIRING else -162.)
    k.section(POSITIONS[stance])
    k.cyl((0, 0, -.10), (0, 0, .10), .035, .035, 6, "steel", "Hinges of the spades")
    o, b, half = s * .17, -.72, .40  # its middle lies outside the trail
    for q in (-.085, .085):
        k.rod((0, 0, q), (b + .02, -.10, q + o * .6), .045, "cast", "Arms of the spades", h=.07)
    k.hexa([(b - .07, -.62, o - half * .88), (b - .03, -.62, o - half * .88), (b + .02, -.27, o - half), (b - .02, -.27, o - half),
            (b - .07, -.62, o + half * .88), (b - .03, -.62, o + half * .88), (b + .02, -.27, o + half), (b - .02, -.27, o + half)], "spade", "Spades")
    k.hexa([(b - .02, -.27, o - half), (b + .02, -.27, o - half), (b + .00, -.08, o - half), (b - .04, -.08, o - half), (b - .02, -.27, o + half), (b + .02, -.27, o + half), (b + .00, -.08, o + half), (b - .04, -.08, o + half)], "spade")
    for z0, z1 in ((-half, -.10), (.10, half)):
        k.hexa([(b - .04, -.08, o + z0), (b + .00, -.08, o + z0), (b - .25, .04, o + z0 * .96), (b - .28, .04, o + z0 * .96), (b - .04, -.08, o + z1), (b + .00, -.08, o + z1), (b - .25, .04, o + z1 * .96), (b - .28, .04, o + z1 * .96)], "spade")
    for q in (-.13, .13):
        k.side([(b - .02, -.56), (b + .10, -.20), (b + .06, -.10), (b - .02, -.10)], o + q - .015, o + q + .015, "cast", "Ribs of the spades")
    k.rod((b - .05, -.03, o + s * .25), (b - .42, .09, o + s * .25), .03, "steel", "Handle of the spade")
    # what the trails carry
    m.box(-1.05, -.62, high(-.62) - .03, high(-.84) + .05, -.055, .055, "bin", "Box on the trail")
    for u in (-2.45, -2.62):
        m.rod((u, high(u) - .05, s * .06), (u, high(u) - .03, s * .17), .024, "steel", "Handles of the trails")
    m.rod((-2.43, high(-2.43) - .04, s * .17), (-2.64, high(-2.64) - .04, s * .17), .026, "steel")
    for u0, u1, h, r in ((-.45, -2.35, .02, .035), (-.50, -1.70, -.075, .030)):
        m.rod((u0, (low(u0) + high(u0)) / 2 + h, s * .095), (u1, (low(u1) + high(u1)) / 2 + h, s * .085), r, "wood", "Aiming stakes and rammer")
    for u in (-.55, -1.45):
        m.box(u - .025, u + .025, low(u) + .08, high(u) - .07, *sorted((s * .06, s * .12)), "steel", "Holders of the rods")
    if s < 0:
        m.box(e - .06, e + .20, high(e) - .11, high(e) - .05, .045, .13, "steel", "Towing eye")
        m.box(e - .18, e - .06, high(e) - .12, high(e) - .04, .025, .15, "steel")


def lefh18_carriage(t):
    """Everything below the top carriage. The trunnions stand at LEFH18_CARRIAGE['trunnion'], a little behind the axle on which the gun traverses."""
    m = Mount(t, (0, 0, 0))
    ax, ay = LEFH18_CARRIAGE["axle"]
    m.section("bodyModel")
    m.box(-.16, .30, .47, .72, -.33, .33, "cast", "Carriage between the trails")
    m.cyl((.0, .72, 0), (.0, .775, 0), .30, .28, 8, "cast", "Turntable")
    for s in LR:
        m.hexa([(-.14, .44, s * .33), (.06, .44, s * .33), (.06, .47, s * .33), (-.14, .47, s * .33), (-.10, .44, s * .47), (.03, .44, s * .47), (.03, .47, s * .47), (-.10, .47, s * .47)], "cast", "Lugs of the trails")
        m.hexa([(-.14, .785, s * .33), (.06, .785, s * .33), (.06, .825, s * .33), (-.14, .825, s * .33), (-.10, .795, s * .47), (.03, .795, s * .47), (.03, .825, s * .47), (-.10, .825, s * .47)], "cast")
        m.box(.04, .42, .50, .70, *sorted((s * .33, s * .60)), "cast", "Arms of the axle")
        m.cyl((ax, ay, s * .56), (ax, ay, s * .70), .075, .075, 6, "cast", "Ends of the axle")
        m.cyl((ax, ay, s * .685), (ax, ay, s * .72), .275, .275, 8, "drum", "Brake drums")
        m.rod((.38, .70, s * .53), (.38, .80, s * .53), .035, "steel", "Hooks for the drag ropes")
        m.rod((.38, .80, s * .53), (.44, .80, s * .53), .035, "steel")
    m.box(.30, .42, .50, .70, -.33, .33, "cast", "Spring across the carriage")
    flat_plate(m, .42, .49, .73, .595, note="Fixed lower shield")
    flat_plate(m, .42, .095, .48, .585, d=.018, lean=.025, note="Apron, hinged to the lower shield")
    for z in (-.50, 0., .50):
        m.box(.42, .437, .455, .515, z - .045, z + .045, "steel", "Hinges of the apron")


def lefh18_shield(m, note="Shield of the 10.5 cm leFH 18"):
    """The tall sloping shield that turns with the gun, narrow between the wheels, its sides bent back, a hood above the recuperator. m: Mount on the trunnions."""
    m.section("turretModel")
    oy = -LEFH18_CARRIAGE["trunnion"][1]
    ox = -LEFH18_CARRIAGE["trunnion"][0]
    front = lambda y: ox + np.interp(y, (.73, 1.0, 1.2, 1.35, 1.6, 1.88), (.50, .385, .27, .15, .005, -.155))
    inside = (-.8, .2, 0)
    bent = lambda y, z: front(y) - max(0., z - .47) * .42  # the sides run back

    def piece(low, high, s, **extra):
        """A plate between two heights. low, high: (y, inner z, outer z)."""
        (ya, a0, a1), (yb, b0, b1) = low, high
        q = [(bent(ya, a0), ya + oy, s * a0), (bent(ya, a1), ya + oy, s * a1), (bent(yb, b1), yb + oy, s * b1), (bent(yb, b0), yb + oy, s * b0)]
        m.plate(q, .014, "shield", note, inside, **extra)

    for s in LR:
        piece((.73, 0, .365), (.82, 0, .425), s)
        piece((.82, .18, .425), (.98, .18, .385), s, wing=1)
        piece((.98, .18, .385), (1.10, .18, .385), s, wing=1)
        piece((1.10, .18, .47), (1.38, .18, .47), s)
        piece((1.10, .47, .58), (1.38, .47, .645), s, wing=1)
        piece((1.38, .18, .47), (1.70, .13, .47), s, window=s < 0)
        piece((1.38, .47, .645), (1.72, .47, .73), s, wing=1)
        piece((1.72, .47, .73), (1.775, .47, .69), s, wing=1)
        piece((1.70, .13, .47), (1.79, .13, .45), s, wing=1)
        piece((1.79, 0, .45), (1.88, 0, .17), s, wing=1)
    piece((1.58, 0, .135), (1.79, 0, .135), -1, wing=1)
    piece((1.58, 0, .135), (1.79, 0, .135), 1, wing=1)
    for s in LR:
        x = lambda y: bent(y, .42)
        m.cyl((x(1.19) + .045, 1.19 + oy, s * .41), (x(1.52) + .045, 1.52 + oy, s * .41), .04, .04, 6, "paint", "Cases on the shield")
        m.rod((-.02, -.18, s * .20), (bent(1.60, .60) - .03, 1.60 + oy, s * .60), .026, "steel", "Struts of the shield")
        m.rod((.02, -.28, s * .20), (bent(1.15, .50) - .03, 1.15 + oy, s * .50), .026, "steel")
        m.hexa([(bent(1.70, .10) + .0, 1.70 + oy, s * .135), (bent(1.70, .1) - .19, 1.70 + oy, s * .125), (bent(1.52, .1) - .30, 1.53 + oy, s * .125), (bent(1.55, .1), 1.55 + oy, s * .135),
                (bent(1.80, .0) + .0, 1.80 + oy, s * .0), (bent(1.80, .0) - .17, 1.80 + oy, s * .0), (bent(1.80, .0) - .17, 1.785 + oy, s * .0), (bent(1.80, 0), 1.785 + oy, s * .0)], "paint", "Hood over the recuperator")


def pak40_double_shield(m):
    """The two spaced plates of the towed Pak 40: the shield of at_guns.py and the same once more behind it, 25 mm of air between them."""
    pak40_shield(m)
    k = Mount(m.t, m.at - (.047, 0, 0))
    k.section("turretModel")
    before = len(m.t.sections["turretModel"])
    pak40_shield(k, low=-.30, high=.43)
    del m.t.sections["turretModel"][-2:]  # the struts are there already
    for p in m.t.sections["turretModel"][before:]:
        p.note = "Second plate of the shield"
