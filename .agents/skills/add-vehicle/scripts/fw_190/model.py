"""Focke-Wulf Fw 190 A, D, F and G. build(family) returns the model of a family, whose variants are states: parts with `only` show on their skins alone.

Metres, x forward, y up from the reference line of the fuselage, z to the right. All versions share cockpit, rear fuselage of the radial types and wing; they differ in the nose, and the D in a
longer tail. Cross-sections are (x, lowest point, highest point, half widths at LEVELS).
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from plane_kit import Plane  # noqa: E402

spec = importlib.util.spec_from_file_location("bf_109_model", HERE.parent / "bf_109/model.py")
bf = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bf)

FAMILIES = {
    "short": ("a1", "a2", "a3", "a4", "f1", "g1"),
    "long": ("a5", "a6", "a6r1", "a7", "a8", "a8late", "a8r2", "a9", "f2", "f3", "f8", "f9", "g2", "g3", "g8"),
    "dora": ("d9", "d9late", "d11", "d13"),
}
SIDES = (-1, 1)
LEVELS = bf.LEVELS
GROUND = -2.14  # underside of the main wheels
RADIUS = .35  # of the main wheels, 700 x 175 mm
LEAN = np.radians(7)  # the legs stand closer together at the ground
HUB = {"short": -.107, "long": -.107, "dora": -.027}
SCREW = {"short": 2.06, "long": 2.215, "dora": 2.88}  # plane of the propeller
HEAVY = ("a7", "a8", "a8late", "a8r2", "a9", "f8", "f9", "d9", "d9late")  # MG 131 in front of the windscreen
BLOWN = ("a8late", "a9", "f8", "f9", "g8", "d9late", "d11", "d13")  # bulged hood
OUTER = {"ff": ("a1", "a2", "a3", "a4", "a5"), "mg151": ("a6", "a7", "a8", "a8late", "a9"), "mk108": ("a8r2", "d11")}


def is_early(family):
    """Asked by the painter of the Bf 109."""
    return False


def states(family, kinds):
    """The kinds that belong to this family, None if these are all of them."""
    own = tuple(k for k in FAMILIES[family] if k in kinds)
    return None if own == FAMILIES[family] else own


def ring(bottom, top, widths):
    return [(bottom + f * (top - bottom), w) for f, w in zip(LEVELS, widths)]


# ------------------------------------------------------------------ fuselage
REAR = [(-2.70, -.552, .493, (.14, .278, .377, .376, .373, .341, .304, .242, .17)), (-2.20, -.592, .50, (.15, .31, .425, .428, .414, .382, .34, .27, .20)),
        (-1.70, -.623, .502, (.19, .35, .455, .467, .446, .41, .352, .29, .22)), (-1.35, -.643, .504, (.20, .378, .525, .492, .471, .437, .369, .30, .24))]
TAIL = [(-5.64, -.205, .33, (.05, .085, .09, .088, .08, .075, .068, .06, .04)), (-5.00, -.322, .425, (.09, .151, .158, .159, .155, .145, .115, .08, .04)),
        (-4.30, -.396, .419, (.10, .193, .213, .218, .212, .203, .175, .117, .06)), (-3.44, -.482, .485, (.13, .244, .293, .293, .285, .267, .236, .169, .08))]
LONG_TAIL = [(-6.19, -.200, .31, (.05, .073, .077, .072, .068, .063, .056, .05, .04)), (-5.60, -.300, .36, (.09, .136, .141, .140, .130, .118, .095, .07, .04)),
             (-5.00, -.371, .39, (.10, .181, .195, .196, .195, .187, .140, .09, .04)), (-4.30, -.438, .375, (.11, .213, .246, .253, .256, .239, .212, .152, .06)),
             (-3.44, -.493, .454, (.13, .257, .310, .311, .304, .284, .244, .175, .08))]


def rear_fuselage(m, family):
    rings = [(x, ring(lo, hi, w)) for x, lo, hi, w in (LONG_TAIL if family == "dora" else TAIL) + REAR]
    joint = next(i for i, r in enumerate(rings) if r[0] == -3.44)
    for i, ((x0, a), (x1, b)) in enumerate(zip(rings, rings[1:])):
        m.at("tailModel" if x1 <= -3.4 else "bodyModel")
        m.loft(x0, a, x1, b, "paint", "rear fuselage", ends=("front",) * (i in (0, joint)) + ("back",) * (i in (joint - 1, len(rings) - 2)))


SILL = .39


def cockpit(m):
    """Lower hull below the sill, hollow between seat and instrument panel."""
    m.at("bodyModel")

    def tub(bottom, widths):
        return list(zip((bottom, bottom + .05, bottom + .17, -.22, .05, .25, SILL, SILL), widths))
    a, b = tub(-.643, (.20, .378, .525, .492, .474, .447, .405, .35)), tub(-.683, (.30, .555, .545, .522, .490, .450, .410, .36))
    m.loft(-1.35, a[:4], -.62, b[:4], "paint", "hull below the cockpit")
    m.skin(-1.35, a[3:], -.62, b[3:], .03, "paint", "side walls of the cockpit")


def front_deck(m, family):
    """From the instrument panel to the firewall, with the covers of the guns on top."""
    rings = [(-.62, ring(-.683, .62, (.30, .55, .545, .527, .490, .440, .320, .25, .20))), (-.10, ring(-.711, .655, (.28, .566, .570, .579, .516, .451, .354, .215, .15))),
             (.40, ring(-.735, .630, (.22, .45, .560, .610, .510, .468, .395, .225, .14))), (.80, ring(-.745, .605, (.20, .34, .500, .610, .535, .475, .405, .23, .13)))]
    for i, ((x0, r), (x1, q)) in enumerate(zip(rings, rings[1:])):
        m.loft(x0, r, x1, q, "paint", "front decking", ends=("front",) * (i == 0) + ("back",) * (i == 2))
    only = states(family, HEAVY)
    if only is None or only:
        # raised cover over the breeches of the MG 131, a hump on each side of the middle
        for s in SIDES:
            stations = [(-.28, .645, .002, .06), (-.02, .645, .042, .10), (.42, .622, .050, .11), (.78, .600, .034, .08), (1.02, .588, .002, .05)]
            for (x0, y0, h0, w0), (x1, y1, h1, w1) in zip(stations, stations[1:]):
                q = [[(x, y - .07, s * .17 - w * 1.25), (x, y - .07, s * .17 + w * 1.25), (x, y + h - .012, s * .17 + w * .7), (x, y + h, s * .17 - w * .7)] if s > 0 else
                     [(x, y - .07, s * .17 - w * 1.25), (x, y - .07, s * .17 + w * 1.25), (x, y + h, s * .17 + w * .7), (x, y + h - .012, s * .17 - w * .7)]
                     for x, y, h, w in ((x0, y0, h0, w0), (x1, y1, h1, w1))]
                m.hexa(*q, "paint", "cover of the MG 131", hide=("top", *(("front",) if x0 > -.28 else ()), *(("back",) if x1 < 1.02 else ())), only=only)


def collar(m, stations, centre, inner, material, note, sides=16, **extra):
    """Ring around the air intake: stations of (x, outer radius) from the rear to the front, open inside."""
    def point(x, r, a):
        return x, centre + r * np.sin(a), r * np.cos(a)
    angles = np.linspace(0, 2 * np.pi, sides + 1) + np.pi / sides
    for n, ((x0, r0), (x1, r1)) in enumerate(zip(stations, stations[1:])):
        last = n == len(stations) - 2
        for a, b in zip(angles, angles[1:]):
            q = [[point(x, inner, a), point(x, r, a), point(x, r, b), point(x, inner, b)] for x, r in ((x0, r0), (x1, r1))]
            m.hexa(*q, material, note, hide=("top", "bottom", "front") + (() if last else ("back", "right")), flat="" if last else "w", **extra)


def nose(m, family):
    m.at("noseModel")
    c = HUB[family]
    if family == "dora":
        rings = [(.80, -.738, .625, (.20, .34, .500, .630, .600, .505, .395, .21, .12)), (1.00, -.712, .602, (.22, .420, .541, .655, .640, .545, .409, .239, .11)),
                 (1.40, -.663, .575, (.17, .375, .541, .612, .600, .531, .400, .25, .11)), (1.80, -.613, .547, (.13, .289, .478, .559, .571, .509, .392, .236, .09)),
                 (2.17, -.580, .530, (.13, .245, .440, .527, .549, .487, .375, .222, .09))]
        ring_cowl, core = [(2.36, .535), (2.44, .553), (2.56, .545), (2.70, .482), (2.741, .435)], 2.64
    else:
        d = 0 if family == "long" else -.153
        mid = [(1.20, -.787, .585, (.18, .305, .523, .655, .644, .560, .440, .25, .09))]
        rings = [(.78, -.792, .612, (.20, .308, .480, .625, .652, .556, .434, .235, .10)), *mid, (1.60 + d * .5, -.768, .545, (.14, .268, .490, .655, .630, .557, .430, .25, .10)),
                 (1.80 + d, -.734, .520, (.14, .273, .480, .594, .620, .549, .419, .243, .10)), (1.95 + d, -.665, .453, (.14, .239, .411, .527, .553, .488, .373, .216, .09))]
        ring_cowl, core = [(1.915 + d, .586), (2.00 + d, .532), (2.06 + d, .482), (2.109 + d, .425)], 2.02 + d
    rings = [(x, ring(lo, hi, w)) for x, lo, hi, w in rings]
    for i, ((x0, a), (x1, b)) in enumerate(zip(rings, rings[1:])):
        m.loft(x0, a, x1, b, "paint", "engine cowling", ends=("front",) * (i == 0) + ("back",) * (i == len(rings) - 2))
    collar(m, ring_cowl, c, .385, "paint", "ring of the cowling")
    m.round([((core - .03, c, 0), .42), ((core, c, 0), .42)], 12, "core", "cooler behind the intake", caps=(False, True))
    if family == "dora":
        m.round([((2.15, c, 0), .46), ((2.37, c, 0), .46)], 12, "dark", "gap behind the annular radiator")
        for a in np.arange(16) * np.pi / 8 + np.pi / 16:  # cooling flaps, slightly open
            u, t = np.array((0, np.sin(a), np.cos(a))), np.array((0, np.cos(a), -np.sin(a)))
            p = [np.array((x, c, 0)) + u * r + t * w for x, r in ((2.20, .562), (2.39, .535)) for w in (-.098, .098)]
            m.hexa([p[0], p[0] + u * .012, p[1] + u * .012, p[1]], [p[2], p[2] + u * .012, p[3] + u * .012, p[3]], "paint", "cooling flaps", hide=("back",))


def plate(m, a, b, c, d, note, material="glass", **extra):
    """Pane of four points of its outer side, going round; the inner side lies towards the middle of the cockpit."""
    q = [np.array(p, float) for p in (a, b, c, d)]
    n = np.cross(q[2] - q[0], q[3] - q[1])
    n = n / np.linalg.norm(n) * .02
    if n @ (sum(q) / 4 - (-1.4, .45, 0)) > 0:
        n = -n
    m.hexa(q, [p + n for p in q], material, note, hide=("left", "right", "top", "bottom"), flat="d", **extra)


# x, height of the lower edge, half width there, height and half width of the middle edge, height and half width of the roof
FLAT = [(-.80, .39, .374, .645, .245, .940, .158), (-1.28, .395, .374, .650, .245, .915, .155), (-1.72, .40, .345, .600, .222, .792, .130), (-2.20, .405, .295, .535, .185, .668, .100),
        (-2.70, .42, .215, .478, .135, .555, .070), (-3.16, .46, .100, .475, .060, .492, .030)]
BULGED = [(-.80, .39, .374, .665, .285, .945, .160), (-1.12, .395, .376, .690, .325, .985, .170), (-1.50, .40, .364, .660, .305, .925, .150), (-2.10, .405, .305, .560, .225, .735, .110),
          (-2.70, .42, .215, .482, .145, .570, .070), (-3.16, .46, .100, .475, .060, .492, .030)]


def canopy(m, family):
    """Windscreen and the hood, which slides back with its long rear glazing."""
    m.at("bodyModel")
    for s in SIDES:
        plate(m, (-.80, SILL, s * .374), (-.33, .615, s * .215), (-.765, .930, s * .158), (-.80, .645, s * .245), "side pane of the windscreen", kind="windscreen")
    plate(m, (-.315, .635, -.19), (-.315, .635, .19), (-.765, .935, .158), (-.765, .935, -.158), "armoured front pane", kind="front")
    plate(m, (-.765, .935, -.158), (-.765, .935, .158), (-.80, .940, .158), (-.80, .940, -.158), "bow above the windscreen", "paint")
    m.at("doorAnimModel", (-1.2, SILL, 0))
    flat = states(family, [k for k in FAMILIES[family] if k not in BLOWN])
    for stations, kind, only in ((FLAT, "flat", flat), (BULGED, "blown", states(family, BLOWN))):
        if only == ():
            continue
        for (x0, *a), (x1, *b) in zip(stations, stations[1:]):
            # the lower edge dips into the spine behind the cockpit
            for s in SIDES:
                plate(m, (x0, a[0], s * a[1]), (x1, b[0], s * b[1]), (x1, b[2], s * b[3]), (x0, a[2], s * a[3]), "hood", kind=kind, only=only)
                plate(m, (x0, a[2], s * a[3]), (x1, b[2], s * b[3]), (x1, b[4], s * b[5]), (x0, a[4], s * a[5]), "hood", kind=kind, only=only)
            plate(m, (x0, a[4], -a[5]), (x0, a[4], a[5]), (x1, b[4], b[5]), (x1, b[4], -b[5]), "hood", kind=kind, only=only)
    # armour behind the head hangs in the hood
    m.side([(-1.38, .50), (-1.34, .50), (-1.42, .84), (-1.46, .84)], -.11, .11, "dark", "head armour")
    m.rod((-1.44, .78, 0), (-1.95, .56, 0), .03, "dark", "strut of the head armour")


# ------------------------------------------------------------------ tail
def tail(m, family):
    d = family == "dora"
    hinge = -6.19 if d else -5.64
    m.at("tailModel")
    fin = [(.34, -4.84, .11), (.50, -5.14, .098), (.80, -5.37, .077), (1.10, -5.58, .057), (1.38, -5.79, .039), (1.475, -5.93, .018)] if d else \
        [(.34, -4.44, .11), (.50, -4.74, .098), (.80, -4.96, .077), (1.10, -5.16, .057), (1.36, -5.34, .039), (1.455, -5.45, .018)]
    for n, ((y0, x0, t0), (y1, x1, t1)) in enumerate(zip(fin, fin[1:])):
        k0, k1 = (x + .30 * (hinge - x) for x in (x0, x1))
        lid = () if n == len(fin) - 2 else ("bottom",)
        front = [[(x0, y0, -.008), (x0, y0, .008), (x1, y1, .008), (x1, y1, -.008)], [(k0, y0, -t0), (k0, y0, t0), (k1, y1, t1), (k1, y1, -t1)],
                 [(hinge, y0, -t0 * .72), (hinge, y0, t0 * .72), (hinge, y1, t1 * .72), (hinge, y1, -t1 * .72)]]
        m.hexa(front[0], front[1], "paint", "fin", hide=("back", "top", *lid), flat="w" if lid else "")
        m.hexa(front[1], front[2], "paint", "fin", hide=("front", "top", *lid), flat="w" if lid else "")
    rudder = [(-.175, -6.24, .03), (-.06, -6.52, .05), (.05, -6.735, .062), (.35, -6.82, .066), (.52, -6.79, .068), (.80, -6.71, .055), (1.10, -6.62, .041), (1.33, -6.50, .030), (1.475, -6.33, .016)] if d else \
        [(-.175, -5.70, .03), (-.06, -5.98, .05), (.05, -6.21, .062), (.35, -6.27, .066), (.52, -6.26, .068), (.80, -6.18, .055), (1.10, -6.11, .041), (1.30, -6.02, .030), (1.455, -5.80, .016)]
    m.at("yawFlapModel", (hinge, .6, 0))
    for n, ((y0, x0, t0), (y1, x1, t1)) in enumerate(zip(rudder, rudder[1:])):
        k0, k1 = (hinge + .5 * (x - hinge) for x in (x0, x1))
        lid = (() if n == 0 else ("top",)) + (() if n == len(rudder) - 2 else ("bottom",))
        flat = "w" if len(lid) == 2 else ""
        q = [[(hinge, y0, -t0), (hinge, y0, t0), (hinge, y1, t1), (hinge, y1, -t1)], [(k0, y0, -t0 * .62), (k0, y0, t0 * .62), (k1, y1, t1 * .62), (k1, y1, -t1 * .62)],
             [(x0, y0, -.008), (x0, y0, .008), (x1, y1, .008), (x1, y1, -.008)]]
        m.hexa(q[0], q[1], "paint", "rudder", hide=("back", *lid), flat=flat)
        m.hexa(q[1], q[2], "paint", "rudder", hide=("front", *lid), flat=flat)
    # mast of the aerial on the fin since the A-4
    m.at("tailModel")
    mast = None if family != "short" else ("a4", "f1", "g1")
    m.hexa([(hinge + .02, 1.43, -.012), (hinge + .02, 1.43, .012), (hinge + .045, 1.67, .007), (hinge + .045, 1.67, -.007)],
           [(hinge + .13, 1.43, -.012), (hinge + .13, 1.43, .012), (hinge + .085, 1.67, .007), (hinge + .085, 1.67, -.007)], "paint", "aerial mast on the fin", only=mast)
    # tailplane
    shift = -.43 if d else 0
    y, turn = .20, -5.235 + shift
    span = [(.05, -4.75, .056), (.60, -4.79, .047), (1.20, -4.83, .033), (1.62, -4.865, .020), (1.76, -4.93, .012), (1.815, -5.06, .007)]
    rear = [(.13, -5.60), (.22, -5.665), (.90, -5.665), (1.50, -5.64), (1.72, -5.57), (1.815, -5.42)]
    for s in SIDES:
        m.at("tailModel")
        for (z0, x0, t0), (z1, x1, t1) in zip(span, span[1:]):
            x0, x1 = x0 + shift, x1 + shift
            k0, k1 = (x + .30 * (turn - x) for x in (x0, x1))
            tip = ("back",) if z1 == span[-1][0] else ()
            m.wing(((x0, y + .006, y - .006), (k0, y + t0, y - t0), s * z0), ((x1, y + .006, y - .006), (k1, y + t1, y - t1), s * z1), "paint", "tailplane", hide=("left",), ends=tip)
            m.wing(((k0, y + t0, y - t0), (turn, y + t0 * .70, y - t0 * .70), s * z0), ((k1, y + t1, y - t1), (turn, y + t1 * .70, y - t1 * .70), s * z1), "paint", "tailplane", hide=("right",), ends=tip)
        m.at("pitchFlapRightModel" if s > 0 else "pitchFlapLeftModel", (turn, y, s * .9))
        for i, ((z0, x0), (z1, x1)) in enumerate(zip(rear, rear[1:])):
            t0, t1 = (np.interp(z, [q[0] for q in span], [q[2] * .68 for q in span]) for z in (z0, z1))
            m.wing(((turn, y + t0, y - t0), (x0 + shift, y + .006, y - .006), s * z0), ((turn, y + t1, y - t1), (x1 + shift, y + .006, y - .006), s * z1), "paint", "elevator",
                   ends=("front",) * (i == 0) + ("back",) * (i == len(rear) - 2))


# ------------------------------------------------------------------ wings
SHARES = (0, .05, .20, .40, .60)  # of the chord, in front of the hinge line
# distance from the middle, leading edge, trailing edge, hinge line, height of the upper and the lower side at SHARES, the hinge line and the trailing edge
ROOT = 1.0, .87, -1.33, -.664, (-.46, -.35, -.28, -.305, -.350, -.385, -.472), (-.50, -.62, -.635, -.620, -.590, -.570, -.490)
TIP = 4.9, .44, -.86, -.480, (.010, .050, .090, .078, .055, .043, .078), (-.015, -.050, -.062, -.055, -.040, -.020, .062)


class Airfoil:
    def station(self, z):
        """The columns (x, top, bottom) at the distance z from the middle, from the leading to the trailing edge."""
        t = (z - ROOT[0]) / (TIP[0] - ROOT[0])
        lead, trail, hinge = (ROOT[i] + t * (TIP[i] - ROOT[i]) for i in (1, 2, 3))
        lead += max(0, 1.0 - z) * .34  # the leading edge bends forward at the root
        hinge = -.664 if z <= 2.95 else np.interp(z, (2.95, 4.9), (-.664, -.480))
        up, down = ([a + t * (b - a) for a, b in zip(ROOT[i], TIP[i])] for i in (4, 5))
        return [(x, a, b) for x, a, b in zip([lead + c * (trail - lead) for c in SHARES] + [hinge, trail], up, down)]


AIR = Airfoil()
under, over = (lambda x, z: bf.under(x, z, AIR)), (lambda x, z: bf.over(x, z, AIR))  # noqa: E731


def wings(m, family):
    bays = [.48, .74, 1.0, 1.72, 2.95, 3.95, 4.9]
    for s in SIDES:
        side = "right" if s > 0 else "left"
        m.at(f"{side}WingModel")
        for n, (z0, z1) in enumerate(zip(bays, bays[1:])):
            a, b = AIR.station(z0), AIR.station(z1)
            for i in range(len(SHARES)):
                m.wing((a[i], a[i + 1], s * z0), (b[i], b[i + 1], s * z1), "paint", "wing", ends=("front",) * (n == 0), hide=("right",) * (i > 0) + ("left",) * (i < len(SHARES) - 1))
        a, b = AIR.station(.44), AIR.station(.62)
        m.wing((a[5], a[6], s * .44), (b[5], b[6], s * .62), "paint", "wing root", ends=("front",), hide=("right",))
        y = a[6][1]
        m.hexa([(-1.44, y - .05, s * .36), (-1.44, y - .05, s * .62), (-1.44, y + .012, s * .62), (-1.44, y + .20, s * .46)],
               [(-1.98, -.52, s * .34), (-1.98, -.52, s * .40), (-1.98, -.48, s * .42), (-1.98, -.34, s * .44)], "paint", "fillet of the wing root", hide=("front",))
        for name, cuts, note in ((f"{side}AnimWingFlapModel", (.628, 1.3, 2.1, 2.942), "landing flap"), (f"pitchFlap{side.capitalize()}WingModel", (2.958, 3.9, 4.892), "aileron")):
            c = AIR.station((cuts[0] + cuts[-1]) / 2)
            m.at(name, (c[5][0], (c[5][1] + c[5][2]) / 2, s * (cuts[0] + cuts[-1]) / 2))
            for z2, z3 in zip(cuts, cuts[1:]):
                a, b = AIR.station(z2), AIR.station(z3)
                m.wing((a[5], a[6], s * z2), (b[5], b[6], s * z3), "paint", note, ends=("front",) * (z2 == cuts[0]) + ("back",) * (z3 == cuts[-1]))
        m.at(f"{side}WingModel")
        base = [AIR.station(4.9)[i] for i in (0, 2, 4, 6)]
        columns, before = base, 4.9
        outline = [(5.06, .385, -.77, .85), (5.17, .285, -.60, .55), (5.25, .09, -.33, .22)]
        for n, (z1, lead, trail, thick) in enumerate(outline):
            new = []
            for k, p in zip((0, .20, .60, 1), base):
                mid, half = (p[1] + p[2]) / 2 * .6 + .018, max((p[1] - p[2]) / 2 * thick, .007)
                new.append((lead + k * (trail - lead), mid + half, mid - half))
            for i in range(3):
                m.wing((columns[i], columns[i + 1], s * before), (new[i], new[i + 1], s * z1), "paint", "wing tip", ends=("back",) * (n == len(outline) - 1),
                       hide=("right",) * (i > 0) + ("left",) * (i < 2))
            columns, before = new, z1


def guns(m, family):
    """Guns on the engine, in the wing roots and in the wings, with the covers of the larger ones."""
    m.at("noseModel")
    light = states(family, [k for k in FAMILIES[family] if k not in HEAVY and k not in ("d11", "d13")])
    heavy = states(family, HEAVY)
    for only, w, x in ((light, .026, 1.30), (heavy, .034, 1.34)):
        if only != ():
            for s in SIDES:
                m.rod((.72, .590, s * .172), (x, .548, s * .172), w, "gun", "muzzles of the guns on the engine", only=only)
    for s in SIDES:
        m.at("rightWingModel" if s > 0 else "leftWingModel")

        def barrel(z, reach, r0, r1, note, only=None):
            a = AIR.station(z)[0]
            y = (a[1] + a[2]) / 2 - .02
            m.round([((a[0] - .08, y, s * z), r0 * 1.5), ((a[0] + .05, y, s * z), r0 * 1.5)], 6, "gun", note, caps=(False, True), only=only)
            m.round([((a[0] + .04, y, s * z), r0), ((reach, y, s * z), r1)], 6, "gun", note, caps=(False, True), only=only)
        barrel(.975, 1.17, .024, .018, "MG 151/20 in the wing root", None if family != "short" else tuple(k for k in FAMILIES[family] if k != "a1"))
        if family == "short":
            a = AIR.station(.975)[0]
            m.round([((a[0] - .05, (a[1] + a[2]) / 2 - .02, s * .975), .026), ((a[0] + .035, (a[1] + a[2]) / 2 - .02, s * .975), .026)], 6, "gun", "MG 17 in the wing root", caps=(False, True), only=("a1",))
        for key, reach, r0, r1, note in (("ff", .867, .024, .019, "MG FF/M in the wing"), ("mg151", 1.172, .024, .018, "MG 151/20 in the wing"), ("mk108", .80, .034, .030, "MK 108 in the wing")):
            only = states(family, OUTER[key])
            if only == ():
                continue
            barrel(2.44, reach, r0, r1, note, only)
            # cover below the wing: small for the drum of the MG FF/M, long and flat for the belts since the A-6
            stations = [(.12, .006, .08), (-.02, .042, .12), (-.30, .042, .12), (-.48, .006, .07)] if key == "ff" else [(.16, .006, .15), (.04, .030, .17), (-.42, .030, .17), (-.56, .006, .15)]
            for (x0, h0, w0), (x1, h1, w1) in zip(stations, stations[1:]):
                q = [[(x, under(x, 2.5) - h, s * 2.5 - w * .75), (x, under(x, 2.5) - h, s * 2.5 + w * .75), (x, under(x, 2.5) + .03, s * 2.5 + w), (x, under(x, 2.5) + .03, s * 2.5 - w)]
                     for x, h, w in ((x0, h0, w0), (x1, h1, w1))]
                m.hexa(*q, "paint", "bulge below the gun in the wing", hide=("bottom", *(("front",) if (x0, h0, w0) != stations[0] else ()), *(("back",) if (x1, h1, w1) != stations[-1] else ())), only=only)
    # pitot tube: in the middle of the right wing, at its tip since the A-8
    tip = {"short": (), "dora": None}.get(family, ("a8", "a8late", "a8r2", "a9", "f8", "f9", "g8"))
    m.at("rightWingModel")
    for z, only in ((3.10, None if tip == () else tuple(k for k in FAMILIES[family] if k not in (tip or FAMILIES[family]))), (4.86, tip)):
        if only != ():
            a = AIR.station(z)[0]
            m.rod((a[0] - .03, (a[1] + a[2]) / 2, z), (a[0] + .34, (a[1] + a[2]) / 2, z), .016, "metal", "pitot tube", only=only)


def nose_fittings(m, family):
    """Exhausts, air intakes of the supercharger and the loop aerial."""
    m.at("noseModel")
    if family == "dora":
        for s in SIDES:
            for i in range(6):
                x = 1.00 + i * .182
                w = np.interp(x, (1.0, 1.4, 1.8, 2.1), (.648, .605, .568, .545))
                m.hexa([(x + .05, -.235, s * (w - .05)), (x + .05, -.235, s * (w + .010)), (x + .05, -.150, s * (w + .010)), (x + .05, -.150, s * (w - .05))],
                       [(x - .09, -.240, s * (w - .01)), (x - .09, -.240, s * (w + .065)), (x - .09, -.160, s * (w + .065)), (x - .09, -.160, s * (w - .01))], "exhaust", "exhaust stubs")
        # round intake of the supercharger on the right, in a fairing that runs out on the side of the hull; larger on the D-11 and D-13
        for r, only in ((.118, ("d9", "d9late")), (.148, ("d11", "d13"))):
            m.round([((1.24, .17, .735), r * .9), ((1.16, .17, .735), r), ((.92, .17, .700), r)], 10, "paint", "supercharger intake", caps=(True, False), intake=True, only=only)
            m.hexa([(.93, .17 - r * .9, .50), (.93, .17 - r * .7, .70 + r * .72), (.93, .17 + r * .7, .70 + r * .72), (.93, .17 + r * .9, .46)],
                   [(.10, .11, .49), (.10, .11, .53), (.10, .19, .52), (.10, .19, .47)], "paint", "fairing of the intake", only=only)
    else:
        d = 0 if family == "long" else -.10
        for s in SIDES:
            # flat bulges of the cowling over the air ducts to the supercharger
            rings = [(1.80 + d, -.30, .002, .05), (1.62 + d, -.30, .050, .085), (1.30 + d, -.285, .042, .075), (1.00 + d, -.27, .002, .04)]
            wide = (1.80 + d, 1.62 + d, 1.30 + d, 1.00 + d), (.600, .655, .655, .655)
            for (x0, y0, h0, w0), (x1, y1, h1, w1) in zip(rings, rings[1:]):
                q = [[(x, y - w * 1.2, s * (np.interp(x, wide[0][::-1], wide[1][::-1]) - .06)), (x, y - w * .7, s * (np.interp(x, wide[0][::-1], wide[1][::-1]) + h - .012)),
                      (x, y + w * .7, s * (np.interp(x, wide[0][::-1], wide[1][::-1]) + h)), (x, y + w * 1.2, s * (np.interp(x, wide[0][::-1], wide[1][::-1]) - .06))]
                     for x, y, h, w in ((x0, y0, h0, w0), (x1, y1, h1, w1))]
                m.hexa(*q, "paint", "bulge over the air duct", hide=("right", *(("front",) if x0 < 1.79 + d else ()), *(("back",) if x1 > 1.01 + d else ())))
            # exhausts in the gap behind the cowling: four on each side above the wing root, two below
            for i in range(4):
                y = -.27 + i * .095
                m.rod((.86, y, s * .605), (.66, y - .012, s * (.648 - .012 * i)), .072, "exhaust", "exhaust stubs", h=.060)
            for z in (.13, .24):
                m.rod((.86, -.735, s * z), (.64, -.775, s * z), .075, "exhaust", "exhaust stubs", h=.060)
    only = None if family == "dora" else () if family == "short" else tuple(k for k in FAMILIES["long"] if k not in ("a5", "f2", "g2"))
    if only != ():
        m.at("bodyModel")
        for a, b in (((-2.94, -.53, 0), (-2.90, -.66, 0)), ((-2.90, -.66, 0), (-3.00, -.72, 0)), ((-3.00, -.72, 0), (-3.10, -.66, 0)), ((-3.10, -.66, 0), (-3.06, -.52, 0))):
            m.rod(a, b, .022, "metal", "loop aerial", only=only)


def propeller(m, family):
    x, hub = SCREW[family], HUB[family]
    d = family == "dora"
    m.propeller((x, hub, 0), 3)
    shape = [(2.66, .315), (2.90, .300), (3.10, .235), (3.25, .145), (3.33, .060)] if d else [(x - .17, .262), (x + .02, .245), (x + .18, .190), (x + .30, .110), (x + .375, .030)]
    sections = [(.26, .070, .070, 60), (.50, .120, .052, 50), (.90, .155, .034, 36), (1.25, .145, .022, 28), (1.58, .100, .013, 23), (1.75, .040, .008, 21)] if d else \
        [(.20, .060, .062, 62), (.45, .100, .048, 51), (.85, .130, .032, 37), (1.20, .120, .021, 29), (1.50, .085, .013, 23), (1.65, .035, .008, 21)]
    m.round([((a, hub, 0), r) for a, r in shape], 12, "spinner", "spinner", caps=(False, True))
    if d:
        m.round([((3.33, hub, 0), .034), ((3.338, hub, 0), .034)], 6, "dark", "muzzle in the spinner", caps=(False, True))
    else:
        for a in np.arange(12) * np.pi / 6:  # cooling fan, which turns with the propeller here
            u, t = np.array((0, np.cos(a), np.sin(a))), np.array((0, -np.sin(a), np.cos(a)))
            o = np.array((x - .135, hub, 0))
            q = [[o + u * r - t * w + (e, 0, 0), o + u * r + t * w - (e, 0, 0), o + u * r + t * w - (e - .012, 0, 0), o + u * r - t * w + (e + .012, 0, 0)] for r, w, e in ((.22, .030, .030), (.378, .048, .018))]
            m.hexa(*q, "fan", "cooling fan", hide=("front", "back"))

    def quad(r, c, t, angle):
        """Across a blade at the radius r: half chord, half thickness, pitch. The right edge leads, since the propeller turns to the right."""
        a = np.radians(angle)
        along, across = np.array((np.sin(a), 0, np.cos(a))), np.array((np.cos(a), 0, -np.sin(a)))
        o = np.array((x, hub + r, 0))
        return [o - along * c - across * t * .5, o + along * c - across * t * .5, o + along * c + across * t * .5, o - along * c + across * t * .5]
    for n, ((r0, c0, t0, a0), (r1, c1, t1, a1)) in enumerate(zip(sections, sections[1:])):
        m.hexa(quad(r0, c0, t0, a0), quad(r1, c1, t1, a1), "blade", "blade", hide=("front", *(("back",) if n < len(sections) - 2 else ())), blade=True)


# ------------------------------------------------------------------ landing gear
PIVOT, AXLE = np.array((.44, -.42, 1.92)), np.array((.80, GROUND + RADIUS, 1.72))
STOWED = .50, .50  # x and z of the wheel in the belly
HALF = .088


def gear(m, family):
    """Long legs that swing inwards, so that the wheels lie in front of the spar on both sides of the middle."""
    for s in SIDES:
        flip = np.array((1, 1, s))
        side = "right" if s > 0 else "left"
        m.at(f"{side}AnimWingWheelModel", PIVOT * flip)
        a, c = PIVOT * flip, AXLE * flip
        out = np.array((0, np.sin(LEAN) * -1, s * np.cos(LEAN)))  # the outer side of the wheel, which looks down when the leg is up
        up = np.array((0, np.cos(LEAN), s * np.sin(LEAN)))
        b = c + out * (HALF + .035)
        knee = a + (b - a) * .55
        m.round([(a + (a - b) * .03, .062), (knee, .056)], 8, "gear", "leg")
        m.round([(knee, .038), (b + up * .02, .038)], 6, "metal", "piston of the leg")
        m.rod(knee + (-.07, .05, 0), knee + (b - knee) * .5 + (-.15, 0, 0), .025, "gear", "scissors of the leg")
        m.rod(knee + (b - knee) * .5 + (-.15, 0, 0), b + (-.05, .06, 0), .025, "gear", "scissors of the leg")
        m.rod(b + out * .02, c, .06, "metal", "axle")
        m.round([(c - out * HALF, RADIUS * .80), (c - out * HALF * .5, RADIUS), (c + out * HALF * .5, RADIUS), (c + out * HALF, RADIUS * .80)], 14, "tyre", "tyre", caps=(True, True))
        m.round([(c - out * (HALF + .012), RADIUS * .54), (c + out * (HALF + .012), RADIUS * .54)], 8, "hub", "hub", caps=(True, True))
        # cover in two pieces on the outer side: the leg, and below it the upper half of the wheel
        face = out * (HALF + .088)
        u = np.array((.17, 0, 0))
        top, mid, low = a + out * .07 + (0, -.05, 0), c + (-.13, 0, 0) + up * .52 + face, c + up * .02 + face
        for (k0, u0), (k1, u1) in (((mid, u * 1.05), (top, u * .85)), ((low, u * 2.0), (mid + up * -.015, u * 1.15))):
            m.hexa([k0 - u0, k0 + u0, k1 + u1, k1 - u1], [q + out * .018 for q in (k0 - u0, k0 + u0, k1 + u1, k1 - u1)], "paint", "door of the leg")
    # tail wheel, half of which stays outside in flight
    x = -.386 if family == "dora" else 0
    y = -.124 if family == "dora" else 0
    wheel, top = np.array((-5.60 + x, GROUND + 1.52, 0)), np.array((-5.40 + x, -.12 + y * .4, 0))
    m.at("tailAnimWheelModel", (-5.40 + x, -.10 + y * .4, 0))
    for s in SIDES:
        m.rod(wheel + (0, 0, s * .068), wheel + (.07, .22, s * .055), .026, "gear", "fork of the tail wheel")
    m.rod(wheel + (.07, .22, 0), top, .062, "gear", "leg of the tail wheel")
    m.round([(wheel + (0, 0, -.05), .168), (wheel + (0, 0, .05), .168)], 12, "tyre", "tail wheel", caps=(True, True))
    m.round([(wheel + (0, 0, -.057), .08), (wheel + (0, 0, .057), .08)], 6, "hub", "tail wheel", caps=(True, True))


def retraction(m):
    """Rotation X, Y, Z and shift (units, frame of the game) of the left leg that lay it into the wing, for WingWheelRotation2 and WingWheelPosition2."""
    flip, T = np.array((1, 1, -1)), np.array((-1, 1, -1.))
    pivot, axle = PIVOT * flip, AXLE * flip
    x, z = STOWED
    goal = np.array((x, -.735 + HALF, -z))  # its outer side is flush with the belly
    slope = (under(x, .75) - under(x, .55)) / .2

    def frame(out, along):
        along = along - out * (along @ out)
        along = along / np.linalg.norm(along)
        return np.stack([out, along, np.cross(out, along)], 1)
    # the outer side looks down and a little inwards, as the underside of the wing does
    old = frame(np.array((0, -np.sin(LEAN), -np.cos(LEAN))) * T, (axle - pivot) * T)
    new = frame(np.array((0, -1, -slope)) / np.hypot(1, slope) * T, (goal - pivot) * T)
    R = new @ old.T
    angles = np.degrees([np.arctan2(-R[1, 2], R[2, 2]), np.arcsin(R[0, 2]), np.arctan2(-R[0, 1], R[0, 0])])
    return angles.round(1), (((goal - pivot) * T - R @ ((axle - pivot) * T)) * 16).round(2)


def aerials(m, family):
    m.at("bodyModel")
    start = (-1.62, .835, 0)
    if family == "short":
        m.rod(start, (-5.60, 1.455, 0), .012, "wire", "aerial wire", only=("a1", "a2", "a3"))
        m.rod(start, (-5.58, 1.66, 0), .012, "wire", "aerial wire", only=("a4", "f1", "g1"))
    else:
        m.rod(start, (-6.13 if family == "dora" else -5.58, 1.66, 0), .012, "wire", "aerial wire")


# ------------------------------------------------------------------ attachments
BELLY = -.735


def attachments(m, family):
    """Field conversion sets and racks, at the same place of the texture in every family."""
    names = []

    def start(name):
        m.attachment(name, {name: "bodyModel"})
        m.at(name)
        names.append(name)

    def rack():
        """ETC 501: a deep streamlined beam below the fuselage."""
        front, rear = [(.30, BELLY - .17), (.47, BELLY - .07), (.50, BELLY + .07), (.30, BELLY + .07)], [(-1.10, BELLY - .02), (-.84, BELLY - .17), (-.84, BELLY + .08), (-1.10, BELLY + .10)]
        for outline in (front, [(-.84, BELLY - .17), (.30, BELLY - .17), (.30, BELLY + .07), (-.84, BELLY + .08)], rear):
            m.side(outline, -.085, .085, "paint", "ETC 501")

    start("bombrack")
    rack()
    for x in (-.62, .06):
        for s in SIDES:
            m.rod((x, BELLY - .13, s * .07), (x, BELLY - .24, s * .19), .035, "metal", "sway braces of the rack")
    m.box(-.40, -.14, BELLY - .20, BELLY - .17, -.03, .03, "metal", "hook of the rack")

    start("bombrack50")  # adapter ER 4 on the ETC 501
    rack()
    m.side([(-.95, BELLY - .27), (.55, BELLY - .27), (.62, BELLY - .17), (-1.02, BELLY - .17)], -.13, .13, "paint", "ER 4")
    for x in (.28, -.85):  # bombs of 1.09 m one behind the other
        for s in SIDES:
            m.box(x - .16, x + .12, BELLY - .30, BELLY - .27, s * .15 - .02, s * .15 + .02, "metal", "hooks of the rack")

    def tank(x, y, z, note):
        m.round([((x + 1.09, y, z), .03), ((x + .99, y, z), .13), ((x + .79, y, z), .225), ((x + .47, y, z), .28), ((x - .15, y, z), .28), ((x - .58, y, z), .215), ((x - .91, y, z), .11), ((x - 1.09, y, z), .02)],
                12, "tank", note)
    start("droptank")
    rack()
    y = BELLY - .21 - .28
    tank(-.12, y, 0, "drop tank of 300 l")
    for x in (-.55, .05):
        m.box(x - .02, x + .02, y + .26, BELLY - .14, -.16, .16, "metal", "braces of the tank")

    def beam(s, z, x0, x1, drop, half, note):
        q = [[(x, under(x, z) - drop * k, s * z - half), (x, under(x, z) - drop * k, s * z + half), (x, under(x, z) + .03, s * z + half), (x, under(x, z) + .03, s * z - half)]
             for x, k in ((x0, .35), (x0 + .16, 1), (x1 - .14, 1), (x1, .35))]
        for n, (a, b) in enumerate(zip(q, q[1:])):
            m.hexa(a, b, "paint", note, hide=("bottom", *(("front",) if n else ()), *(("back",) if n < 2 else ())))

    start("wingracks")  # ETC 50 or ETC 71, two under each wing
    for s in SIDES:
        for z in (2.37, 2.74):
            beam(s, z, -.34, .34, .11, .04, "ETC 50")
            for x in (-.15, .14):
                m.rod((x, under(x, z) - .08, s * z - .03), (x, under(x, z) - .15, s * z - .10), .02, "metal", "sway braces of the rack")
                m.rod((x, under(x, z) - .08, s * z + .03), (x, under(x, z) - .15, s * z + .10), .02, "metal", "sway braces of the rack")

    start("wingbombs")  # a rack for 250 kg under each wing
    for s in SIDES:
        beam(s, 2.35, -.62, .48, .17, .07, "ETC 503")
        for x in (-.38, .22):
            for e in SIDES:
                m.rod((x, under(x, 2.35) - .13, s * 2.35 + e * .05), (x, under(x, 2.35) - .23, s * 2.35 + e * .17), .03, "metal", "sway braces of the rack")

    start("wingtanks")
    for s in SIDES:
        beam(s, 2.35, -.62, .48, .17, .07, "ETC 503")
        y = under(0, 2.35) - .19 - .28
        tank(-.05, y, s * 2.35, "drop tank of 300 l under the wing")

    start("rocketTubes")
    for s in SIDES:
        z = 2.62
        y = under(0, z) - .27
        m.round([((-.66, y - .055, s * z), .125), ((.64, y + .055, s * z), .125)], 10, "paint", "launching tube for the 21 cm rocket", caps=(True, True), tube=True)
        for x, dz in ((.30, .10), (.30, -.10), (-.28, .10), (-.28, -.10)):
            m.rod((x, y + .10, s * z + dz * .7), (x - .03, under(x, z) + .02, s * z + dz * 1.3), .028, "metal", "struts of the tube")

    start("rockets")  # Panzerblitz 1: a grid with six rockets under each wing
    for s in SIDES:
        for z in (2.20, 2.48, 2.76):
            for dz in (-.06, .06):
                u = under(0, z)
                m.box(-.42, .36, u - .135, u - .11, s * z + dz - .012, s * z + dz + .012, "metal", "rails of the rockets")
        for x in (-.28, .22):
            m.box(x - .02, x + .02, under(x, 2.48) - .11, under(x, 2.48) - .075, s * 2.48 - .38, s * 2.48 + .38, "metal", "beams of the rails")
            for dz in (-.25, .25):
                m.rod((x, under(x, 2.48) - .08, s * 2.48 + dz), (x, under(x, 2.48 + dz * s) + .02, s * 2.48 + dz), .03, "metal", "struts of the rails")

    start("mk103pods")
    for s in SIDES:
        z = 2.62
        stations = [(.98, .17, .30, .06), (.70, .08, .37, .12), (-.35, .03, .42, .135), (-.74, .05, .22, .05)]
        for n, ((x0, u0, d0, w0), (x1, u1, d1, w1)) in enumerate(zip(stations, stations[1:])):
            q = [[(x, under(0, z) - d, s * z - w * .7), (x, under(0, z) - d, s * z + w * .7), (x, under(0, z) - u, s * z + w), (x, under(0, z) - u, s * z - w)] for x, u, d, w in ((x0, u0, d0, w0), (x1, u1, d1, w1))]
            m.hexa(*q, "paint", "pod of the MK 103", hide=(("front",) if n else ()) + (("back",) if n < 2 else ()))
        m.side([(-.40, under(-.4, z) + .03), (.34, under(.34, z) + .03), (.34, under(0, z) - .09), (-.40, under(0, z) - .09)], s * z - .04, s * z + .04, "paint", "strut of the pod")
        y = under(0, z) - .235
        m.round([((.95, y, s * z), .034), ((1.60, y, s * z), .024)], 8, "gun", "barrel of the MK 103")
        m.round([((1.58, y, s * z), .045), ((1.83, y, s * z), .045)], 8, "gun", "muzzle brake of the MK 103", caps=(True, True))

    start("dustfilter")  # air intakes with filters on both sides of the cowling
    d = {"short": -.10, "long": 0, "dora": 0}[family]
    for s in SIDES:
        stations = [(1.72 + d, .05, .07), (1.62 + d, .12, .115), (1.10 + d, .12, .115), (.86 + d, .01, .08)]
        for (x0, h0, w0), (x1, h1, w1) in zip(stations, stations[1:]):
            q = [[(x, .10 - w, s * .56), (x, .10 - w, s * (.60 + h)), (x, .10 + w, s * (.585 + h)), (x, .10 + w, s * .54)] for x, h, w in ((x0, h0, w0), (x1, h1, w1))]
            m.hexa(*q, "paint", "tropical dust filter", hide=("right", *(("front",) if x0 < 1.7 + d else ()), *(("back",) if x1 > .9 + d else ())), intake=True)

    m.attachment("armour", {"armour": "bodyModel", "armourHood": "doorAnimModel"})  # plates beside the cockpit and thick panes on the hood
    names.append("armour")
    m.at("armour")
    for s in SIDES:
        outline = [(-1.55, .16), (-.50, .16), (-.50, .372), (-1.55, .372)]
        m.hexa([(x, y, s * np.interp(y, (.05, .25, .39), (.475, .452, .41))) for x, y in outline], [(x, y, s * (np.interp(y, (.05, .25, .39), (.475, .452, .41)) + .016)) for x, y in outline], "paint",
               "armour plate beside the cockpit")
    m.at("armourHood", (-1.2, SILL, 0))
    for s in SIDES:
        q = [(-.84, .415, s * .366), (-1.26, .420, s * .366), (-1.26, .635, s * .256), (-.84, .630, s * .256)]
        n = np.array((0, .46, s * .89))
        m.hexa([np.array(p) + n * .012 for p in q], [np.array(p) + n * .045 for p in q], "glass", "armoured side pane", kind="armour")
    return names


# ------------------------------------------------------------------ gun pods of the A-6/R1
def gun_pods(m):
    for s in SIDES:
        m.at("rightWingModel" if s > 0 else "leftWingModel")
        z, only = 2.60, ("a6r1",)
        stations = [(.62, .05, .10), (.46, .15, .20), (-.30, .17, .27), (-.72, .03, .18)]
        for (x0, h0, w0), (x1, h1, w1) in zip(stations, stations[1:]):
            q = [[(x, under(min(x, .6), z) - h, s * z - w * .8), (x, under(min(x, .6), z) - h, s * z + w * .8), (x, under(min(x, .6), z) + .03, s * z + w), (x, under(min(x, .6), z) + .03, s * z - w)]
                 for x, h, w in ((x0, h0, w0), (x1, h1, w1))]
            m.hexa(*q, "paint", "gondola of the two MG 151/20", hide=("bottom", *(("front",) if x0 < .6 else ()), *(("back",) if x1 > -.7 else ())), only=only)
        for dz in (-.13, .13):
            y = under(.5, z) - .08
            m.round([((.44, y, s * z + dz), .034), ((.72, y, s * z + dz), .032), ((1.28, y, s * z + dz), .018)], 6, "gun", "barrels of the MG 151/20 below the wing", caps=(False, True), only=only)


def build(family):
    m = Plane()
    m.names = attachments(m, family)
    rear_fuselage(m, family)
    cockpit(m)
    front_deck(m, family)
    nose(m, family)
    canopy(m, family)
    m.points["armourHood"] = m.points["doorAnimModel"]
    bf.interior(m)
    tail(m, family)
    wings(m, family)
    guns(m, family)
    nose_fittings(m, family)
    if family == "long":
        gun_pods(m)
    propeller(m, family)
    gear(m, family)
    aerials(m, family)
    return m


if __name__ == "__main__":
    for f in sys.argv[1:] or FAMILIES:
        print("==", f)
        q = build(f)
        q.report(FAMILIES[f])
        print("retraction", *retraction(q))
