"""Messerschmitt Bf 110 B to G. build(family) returns the model of a family, whose variants are states: parts with `only` show on their skins alone.

Metres, x forward, y up, z to the right; y = 0 is the axis of the propellers of the Bf 110 C. All versions share fuselage, wing and tail. They differ in the engines, which make the families,
and in armament and equipment. Cross-sections are (x, lowest point, highest point, half widths at LEVELS).
"""
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
from plane_kit import Plane  # noqa: E402

FAMILIES = {
    "jumo": ("b1", "b2", "b3"),
    "db601": ("c1", "c2", "c3", "c4", "c4b", "c5", "c6", "c7", "d0", "d1", "d2", "d3", "d4", "e1", "e2", "e3"),
    "late": ("f1", "f2", "f3", "f4", "g2", "g2r3", "g3", "g4"),
}
SIDES = (-1, 1)
LEVELS = (0, .05, .16, .34, .56, .74, .87, .96, 1)
ENGINE = 2.294  # distance of the engines from the middle
GROUND = -1.86  # underside of the main wheels
RADIUS = .45  # of the main wheels
HUB = {"jumo": 0., "db601": 0., "late": .08}
SCREW = {"jumo": 2.66, "db601": 2.69, "late": 2.74}  # plane of the propellers
SILL = .62
NIGHT = ("f4", "g4")  # night fighters with flame dampers and larger rudders
LONG_TAIL = ("d3", "d4", "e2")  # with a dinghy in the tail
CANNON = {"ff": ("b1", "c1", "c2", "c3", "c4", "c4b", "c7", "d0", "d1", "d2", "d3", "e1", "e2", "f1", "f2", "f4"), "mg151": ("g2", "g2r3", "g4")}  # in the floor of the nose
CAMERA = ("b2", "c5", "d4", "e3", "f3", "g3")


def is_early(family):
    """Cockpits in RLM 02, later ones in RLM 66."""
    return family != "late"


def states(family, kinds):
    """The kinds that belong to this family, None if these are all of them."""
    own = tuple(k for k in FAMILIES[family] if k in kinds)
    return None if own == FAMILIES[family] else own


def ring(bottom, top, widths):
    return [(bottom + f * (top - bottom), w) for f, w in zip(LEVELS, widths)]


# ------------------------------------------------------------------ fuselage
NOSE = [(1.50, -.342, .723, (.323, .391, .472, .474, .472, .462, .43, .39, .371)), (2.10, -.340, .825, (.31, .383, .46, .464, .456, .417, .336, .22, .13)),
        (2.50, -.333, .793, (.273, .354, .437, .452, .447, .401, .314, .191, .108)), (3.00, -.276, .707, (.233, .303, .386, .412, .407, .363, .281, .17, .088)),
        (3.45, -.184, .590, (.171, .229, .30, .336, .335, .297, .233, .139, .066)), (3.75, -.068, .487, (.095, .132, .19, .228, .226, .188, .14, .09, .05)),
        (3.95, .100, .320, (.02, .04, .07, .085, .085, .07, .05, .035, .02))]
REAR = [(-4.00, -.175, .908, (.154, .236, .326, .346, .328, .283, .218, .132, .063)), (-3.00, -.230, .959, (.203, .296, .377, .395, .377, .334, .263, .167, .083)),
        (-2.00, -.278, .992, (.28, .369, .443, .431, .418, .377, .307, .2, .1)), (-1.25, -.312, .998, (.321, .47, .446, .449, .435, .394, .326, .211, .108))]
TAIL = [(-7.90, .277, .657, (.046, .065, .087, .089, .095, .098, .09, .07, .05)), (-7.30, .052, .70, (.071, .098, .136, .141, .139, .135, .115, .08, .05)),
        (-6.50, -.002, .724, (.093, .127, .182, .198, .19, .168, .144, .096, .046)), (-5.25, -.095, .823, (.118, .177, .257, .277, .262, .223, .168, .097, .048)), REAR[0]]


def fuselage(m, family):
    m.at("noseModel")
    rings = [(x, ring(a, b, w)) for x, a, b, w in NOSE]
    for i, ((x0, a), (x1, b)) in enumerate(zip(rings, rings[1:])):
        m.loft(x0, a, x1, b, "paint", "nose", ends=("front",) * (i == 0) + ("back",) * (i == len(rings) - 2))
    for section, stations, note in (("bodyModel", REAR, "rear fuselage"), ("tailModel", TAIL, "tail")):
        m.at(section)
        rings = [(x, ring(a, b, w)) for x, a, b, w in stations]
        for i, ((x0, a), (x1, b)) in enumerate(zip(rings, rings[1:])):
            m.loft(x0, a, x1, b, "paint", note, ends=("front",) * (i == 0) + ("back",) * (i == len(rings) - 2))
    only = states(family, LONG_TAIL)
    if only:
        levels = [(-8.42, ring(.40, .60, (.03, .04, .05, .055, .055, .05, .045, .035, .02))), (-7.88, ring(.21, .675, (.05, .07, .095, .10, .105, .105, .095, .075, .055)))]
        m.loft(*levels[0], *levels[1], "paint", "longer tail with a dinghy", ends=("front", "back"), only=only)


def cockpit(m):
    """Hollow hull between the instrument panel and the gunner, in two pieces."""
    m.at("bodyModel")
    heights = (-.342, -.265, -.10, .05, .30, .50, SILL)
    stations = [(-1.28, (-.03, -.02, 0, 0, 0, 0, 0), (.32, .46, .446, .447, .44, .435, .425)), (.10, (0,) * 7, (.42, .45, .446, .446, .446, .447, .445)),
                (1.50, (0,) * 7, (.323, .391, .472, .474, .474, .468, .455))]
    rings = [(x, [(y + d, w) for y, d, w in zip(heights, shift, widths)]) for x, shift, widths in stations]
    for (x0, a), (x1, b) in zip(rings, rings[1:]):
        m.loft(x0, a[:4], x1, b[:4], "paint", "hull below the cockpit")
        m.skin(x0, a[3:], x1, b[3:], .03, "paint", "side walls of the cockpit")
    for s in SIDES:  # the edge of the gunner's place climbs to the back of the fuselage
        m.hexa([(-1.25, .60, s * .395), (-1.25, .60, s * .425), (-1.25, .90, s * .335), (-1.25, .90, s * .305)],
               [(-.62, .60, s * .415), (-.62, .60, s * .445), (-.62, .66, s * .435), (-.62, .66, s * .405)], "paint", "edge of the gunner's place", hide=("top",))


def plate(m, a, b, c, d, note, material="glass", **extra):
    """Pane of four points of its outer side, going round; the inner side lies towards the middle of the cockpit."""
    q = [np.array(p, float) for p in (a, b, c, d)]
    n = np.cross(q[2] - q[0], q[3] - q[1])
    n = n / np.linalg.norm(n) * .02
    if n @ (sum(q) / 4 - (.4, .6, 0)) > 0:
        n = -n
    m.hexa(q, [p + n for p in q], material, note, hide=("left", "right", "top", "bottom"), flat="d", **extra)


# x, height and half width of the sill, of the edge between side and upper side, and of the roof
HOOD = [(1.75, .67, .452, .865, .365, 1.10, .22), (.58, SILL, .447, .860, .367, 1.200, .240), (-.02, SILL, .446, .860, .366, 1.215, .240), (-.62, SILL, .445, .860, .364, 1.230, .245)]


def canopy(m, family):
    """Long hood with many frames. The piece above the pilot is the door; behind the gunner it is open."""
    m.at("bodyModel")
    x, y0, w0, y1, w1, y2, w2 = HOOD[0]
    plate(m, (2.10, .815, -.17), (2.10, .815, .17), (x, y2, w2), (x, y2, -w2), "front pane", kind="front")
    for s in SIDES:
        plate(m, (2.10, .80, s * .18), (x, y0, s * w0), (x, y1, s * w1), (x, y2, s * w2), "side pane of the windscreen", kind="windscreen")
        m.hexa([(1.50, .60, s * .42), (1.50, .60, s * .455), (1.50, .655, s * .455), (1.50, .655, s * .42)], [(1.95, .60, s * .42), (1.95, .60, s * .458), (1.95, .72, s * .44), (1.95, .72, s * .40)],
               "paint", "rail below the windscreen")
    for i, ((x0, *a), (x1, *b)) in enumerate(zip(HOOD, HOOD[1:])):
        m.at("bodyModel")
        for s in SIDES:
            plate(m, (x0, a[0], s * a[1]), (x1, b[0], s * b[1]), (x1, b[2], s * b[3]), (x0, a[2], s * a[3]), "side pane", kind=f"side{i}")
        if i == 0:
            m.at("doorAnimModel", (x1, b[4], 0))
        for s in SIDES:
            plate(m, (x0, a[2], s * a[3]), (x1, b[2], s * b[3]), (x1, b[4], s * b[5]), (x0, a[4], s * a[5]), "upper pane", kind=f"upper{i}")
        plate(m, (x0, a[4], -a[5]), (x0, a[4], a[5]), (x1, b[4], b[5]), (x1, b[4], -b[5]), "roof pane", kind=f"roof{i}")
    m.at("bodyModel")
    x, y0, w0, y1, w1, y2, w2 = HOOD[-1]
    for s in SIDES:  # bow at the open end
        m.rod((x, y0, s * (w0 - .02)), (x, y1, s * (w1 - .02)), .04, "paint", "bow of the hood")
        m.rod((x, y1, s * (w1 - .02)), (x, y2, s * (w2 - .02)), .04, "paint", "bow of the hood")
    m.rod((x, y2 - .01, -w2), (x, y2 - .01, w2), .04, "paint", "bow of the hood")
    # mast for the aerials, on the roof
    m.hexa([(.22, 1.19, -.022), (.22, 1.19, .022), (.34, 1.19, .022), (.34, 1.19, -.022)], [(.26, 2.02, -.010), (.26, 2.02, .010), (.31, 2.02, .010), (.31, 2.02, -.010)], "paint", "aerial mast")


def interior(m, family):
    m.at("bodyModel")
    f = .05
    m.box(-1.25, 1.46, f - .03, f, -.435, .435, "interior", "floor of the cockpit")
    m.box(.70, 1.08, f + .05, f + .10, -.20, .20, "seat", "pilot's seat")
    for s in SIDES:
        m.box(.72, 1.04, f + .10, f + .20, s * .20 - .012, s * .20 + .012, "seat", "pilot's seat")
        m.box(1.36, 1.42, f + .03, f + .13, s * .13 - .05, s * .13 + .05, "metal", "rudder pedals")
    m.side([(.69, f + .08), (.73, f + .08), (.66, f + .66), (.62, f + .66)], -.20, .20, "seat", "seat back")
    m.box(.61, .65, f + .66, f + .88, -.12, .12, "dark", "head armour")
    m.rod((1.16, f, 0), (1.13, f + .34, 0), .03, "dark", "stick")
    m.box(1.09, 1.15, f + .34, f + .44, -.07, .07, "dark", "stick")
    m.box(1.455, 1.495, .24, .74, -.41, .41, "panel", "instrument panel")
    m.box(1.43, 1.54, .74, .92, -.045, .045, "dark", "gun sight")
    m.box(.85, 1.30, .28, .40, -.43, -.37, "interior", "throttle quadrant")
    for z in (-.40, -.36):
        m.rod((1.12, .38, z), (1.16, .49, z), .02, "dark", "throttles")
    # radio sets behind the pilot, then the place of the radio operator, who faces backwards
    m.box(.08, .34, f, .62, -.40, .40, "interior", "rack of the radio")
    m.box(.05, .09, .18, .60, -.37, .37, "radio", "radio sets")
    m.box(-.62, -.30, .17, .22, -.17, .17, "seat", "seat of the gunner")
    m.side([(-.30, .19), (-.26, .19), (-.22, .64), (-.26, .64)], -.17, .17, "seat", "seat of the gunner")
    m.box(-.52, -.40, f, .17, -.06, .06, "metal", "seat of the gunner")
    crew = states(family, NIGHT)
    if crew:  # the third man works the radar
        m.box(-.19, .02, .17, .21, -.17, .17, "seat", "seat of the radar operator", only=crew)
    for s in SIDES:
        m.box(-1.10, -.66, .22, .56, s * .38 - .05, s * .38 + .05, "ammo", "ammunition of the gunner")


# ------------------------------------------------------------------ tail
FIN = 2.245
HINGE = -7.20
LEAD = [(.04, -6.99, .012), (.15, -6.86, .036), (.60, -6.84, .047), (.95, -6.83, .045), (1.22, -6.95, .034), (1.43, -7.14, .018), (1.515, -7.20, .010)]  # height, leading edge, half thickness
RUDDER = [(.04, -7.80), (.15, -7.87), (.60, -7.965), (.95, -7.91), (1.22, -7.82), (1.43, -7.64), (1.515, -7.44)]
LARGE = [(.04, -7.84), (.15, -7.95), (.60, -8.03), (.95, -8.02), (1.22, -7.97), (1.43, -7.78), (1.515, -7.50)]


def tail(m, family):
    thick = [q[0] for q in LEAD], [q[2] for q in LEAD]
    for s in SIDES:
        m.at("tailModel")
        for n, ((y0, x0, t0), (y1, x1, t1)) in enumerate(zip(LEAD[:-1], LEAD[1:])):
            lid = (() if n == 0 else ("top",)) + (() if n == len(LEAD) - 2 else ("bottom",))
            q = [[(x, y, s * FIN - t * k), (x, y, s * FIN + t * k), (w, v, s * FIN + r * k), (w, v, s * FIN - r * k)]
                 for x, w, y, v, t, r, k in ((x0, x1, y0, y1, t0, t1, .25), (x0 + .45 * (HINGE - x0), x1 + .45 * (HINGE - x1), y0, y1, t0, t1, 1), (HINGE, HINGE, y0, y1, t0, t1, .8))]
            for a, b, hide in ((q[0], q[1], "back"), (q[1], q[2], "front")):
                if np.linalg.norm(np.array(a) - b) > .05:
                    m.hexa(a, b, "paint", "fin", hide=(hide, *lid), flat="w" if len(lid) == 2 else "")
        m.at("yawFlapModel", (HINGE, .7, 0))
        axis = m.units([(HINGE, .7, s * FIN)])[0]
        large = states(family, NIGHT)
        for outline, only in ((RUDDER, tuple(k for k in FAMILIES[family] if k not in NIGHT) if large else None), (LARGE, large)):
            if outline is LARGE and not large:
                continue
            for n, ((y0, x0), (y1, x1)) in enumerate(zip(outline, outline[1:])):
                lid = (() if n == 0 else ("top",)) + (() if n == len(outline) - 2 else ("bottom",))
                t0, t1 = (np.interp(y, *thick) * .8 for y in (y0, y1))
                m.hexa([(HINGE, y0, s * FIN - t0), (HINGE, y0, s * FIN + t0), (HINGE, y1, s * FIN + t1), (HINGE, y1, s * FIN - t1)],
                       [(x0, y0, s * FIN - .008), (x0, y0, s * FIN + .008), (x1, y1, s * FIN + .008), (x1, y1, s * FIN - .008)], "paint", "rudder", hide=("front", *lid),
                       flat="w" if len(lid) == 2 else "", only=only, pivot=axis)
    # tailplane between the fins
    y, turn = .63, -7.31
    span = [(0, -6.64, .088), (.90, -6.72, .078), (2.20, -6.83, .058)]
    rear = [(.14, -8.02), (.24, -8.068), (1.72, -8.02), (2.00, -7.84), (2.16, -7.62)]
    for s in SIDES:
        m.at("tailModel")
        for (z0, x0, t0), (z1, x1, t1) in zip(span, span[1:]):
            k0, k1 = (x + .35 * (turn - x) for x in (x0, x1))
            m.wing(((x0, y + .008, y - .008), (k0, y + t0, y - t0), s * z0), ((x1, y + .008, y - .008), (k1, y + t1, y - t1), s * z1), "paint", "tailplane", hide=("left",))
            m.wing(((k0, y + t0, y - t0), (turn, y + t0 * .72, y - t0 * .72), s * z0), ((k1, y + t1, y - t1), (turn, y + t1 * .72, y - t1 * .72), s * z1), "paint", "tailplane", hide=("right",))
        m.at("pitchFlapRightModel" if s > 0 else "pitchFlapLeftModel", (turn, y, s * 1.1))
        for i, ((z0, x0), (z1, x1)) in enumerate(zip(rear, rear[1:])):
            t0, t1 = (np.interp(z, [q[0] for q in span], [q[2] * .70 for q in span]) for z in (z0, z1))
            m.wing(((turn, y + t0, y - t0), (x0, y + .006, y - .006), s * z0), ((turn, y + t1, y - t1), (x1, y + .006, y - .006), s * z1), "paint", "elevator",
                   ends=("front",) * (i == 0) + ("back",) * (i == len(rear) - 2))
    m.at("tailModel")
    m.at("tailAnimWheelModel", (-7.12, .10, 0))
    wheel = np.array((-7.37, -.34, 0))
    for s in SIDES:
        m.rod(wheel + (0, 0, s * .088), wheel + (.10, .27, s * .06), .03, "gear", "fork of the tail wheel")
    m.rod(wheel + (.10, .26, 0), (-7.20, .10, 0), .07, "gear", "leg of the tail wheel")
    m.round([(wheel + (0, 0, -.065), .19), (wheel + (0, 0, .065), .19)], 12, "tyre", "tail wheel", caps=(True, True))
    m.round([(wheel + (0, 0, -.073), .09), (wheel + (0, 0, .073), .09)], 6, "hub", "tail wheel", caps=(True, True))


# ------------------------------------------------------------------ wings
SHARES = (0, .05, .20, .38, .58, .745)  # of the chord; the last one is the hinge line of flaps and ailerons
# distance from the middle; leading and trailing edge as (x, y); upper and lower side at SHARES without the first
WING = [(.70, (1.27, -.03), (-2.03, -.16), (.14, .26, .28, .20, .085), (-.19, -.29, -.30, -.285, -.25)),
        (1.70, (1.16, .04), (-1.85, -.08), (.17, .26, .28, .22, .135), (-.10, -.18, -.20, -.19, -.165)),
        (4.00, (.91, .16), (-1.46, .11), (.28, .35, .35, .32, .26), (.08, .03, .01, .02, .05)),
        (5.50, (.74, .27), (-1.20, .23), (.37, .42, .42, .385, .335), (.21, .17, .16, .165, .18)),
        (7.00, (.58, .37), (-.94, .35), (.44, .49, .49, .46, .43), (.33, .31, .30, .305, .315)),
        (7.95, (.475, .43), (-.775, .42), (.49, .53, .53, .505, .48), (.41, .40, .39, .39, .395))]


class Airfoil:
    def station(self, z):
        """The columns (x, top, bottom) at the distance z from the middle, from the leading to the trailing edge."""
        at = [q[0] for q in WING]
        z = max(z, .40)
        flat = np.array([[q[1][0], q[1][1], q[2][0], q[2][1], *q[3], *q[4]] for q in WING])
        v = [np.interp(z, at, flat[:, i]) for i in range(flat.shape[1])]
        lead, trail = v[0], v[2]
        x = [lead + c * (trail - lead) for c in SHARES]
        return [(x[0], v[1] + .010, v[1] - .010), *((a, t, b) for a, t, b in zip(x[1:], v[4:9], v[9:14])), (trail, v[3] + .007, v[3] - .007)]


AIR = Airfoil()


def _side(x, z, i):
    q = AIR.station(z)[::-1]
    return float(np.interp(x, [p[0] for p in q], [p[i] for p in q]))


def over(x, z):
    return _side(x, z, 1)


def under(x, z):
    return _side(x, z, 2)


def wings(m, family):
    bays = [.42, .74, 1.78, 2.81, 4.00, 4.74, 6.30, 7.95]
    n = len(SHARES) - 1
    for s in SIDES:
        side = "right" if s > 0 else "left"
        m.at(f"{side}WingModel")
        for k, (z0, z1) in enumerate(zip(bays, bays[1:])):
            a, b = AIR.station(z0), AIR.station(z1)
            for i in range(n):
                m.wing((a[i], a[i + 1], s * z0), (b[i], b[i + 1], s * z1), "paint", "wing", ends=("front",) * (k == 0), hide=("right",) * (i > 0) + ("left",) * (i < n - 1))
        a, b = AIR.station(.42), AIR.station(.605)
        m.wing((a[n], a[n + 1], s * .42), (b[n], b[n + 1], s * .605), "paint", "wing root", ends=("front",), hide=("right",))
        for name, cuts, note in ((f"{side}AnimWingFlapModel", (.615, 1.9, 3.3, 4.715), "landing flap"), (f"pitchFlap{side.capitalize()}WingModel", (4.735, 6.30, 7.94), "aileron")):
            c = AIR.station((cuts[0] + cuts[-1]) / 2)
            m.at(name, (c[n][0], (c[n][1] + c[n][2]) / 2, s * (cuts[0] + cuts[-1]) / 2))
            for z2, z3 in zip(cuts, cuts[1:]):
                a, b = AIR.station(z2), AIR.station(z3)
                m.wing((a[n], a[n + 1], s * z2), (b[n], b[n + 1], s * z3), "paint", note, ends=("front",) * (z2 == cuts[0]) + ("back",) * (z3 == cuts[-1]))
        m.at(f"{side}WingModel")
        base = [AIR.station(7.95)[i] for i in (0, 2, 4, 6)]
        columns, before = base, 7.95
        outline = [(8.07, .43, -.72, .75), (8.14, .33, -.60, .30)]
        for k, (z1, lead, trail, thick) in enumerate(outline):
            new = [(lead + c * (trail - lead), (p[1] + p[2]) / 2 + .008 + max((p[1] - p[2]) / 2 * thick, .007), (p[1] + p[2]) / 2 + .008 - max((p[1] - p[2]) / 2 * thick, .007))
                   for c, p in zip((0, .20, .58, 1), base)]
            for i in range(3):
                m.wing((columns[i], columns[i + 1], s * before), (new[i], new[i + 1], s * z1), "paint", "wing tip", ends=("back",) * (k == len(outline) - 1),
                       hide=("right",) * (i > 0) + ("left",) * (i < 2))
            columns, before = new, z1
        for z in (5.6, 7.1):
            x = AIR.station(z)[n][0] - .08
            m.rod((x, under(x, z) + .01, s * z), (x, under(x, z) - .13, s * z), .02, "metal", "mass balance of the aileron")
        if family != "jumo":  # coolant radiators
            z0, z1, drop = 2.80, 3.72, .15 if family == "db601" else .19

            def quad(x, d):
                return [(x, under(x, z0) - d, s * z0), (x, under(x, z1) - d, s * z1), (x, under(x, z1) + .03, s * z1), (x, under(x, z0) + .03, s * z0)]
            m.hexa(quad(-.02, drop * .88), quad(-.16, drop), "paint", "coolant radiator", hide=("back", "bottom"), intake=True)
            m.hexa(quad(-.16, drop), quad(-.78, drop), "paint", "coolant radiator", hide=("front", "back", "bottom"))
            m.hexa(quad(-.78, drop), quad(-1.03, drop * .75), "paint", "coolant radiator", hide=("front", "bottom"), intake=True)
    m.at("rightWingModel")
    a = AIR.station(7.0)[0]
    m.rod((a[0] - .03, a[1] - .02, 7.0), (a[0] + .75, a[1] - .02, 7.0), .02, "metal", "pitot tube")


# ------------------------------------------------------------------ engines
BAY = [(.84, -.50, .585, (.33, .345, .385, .42, .424, .409, .326, .199, .10)), (-.10, -.50, .49, (.33, .345, .38, .42, .424, .42, .32, .18, .085)),
       (-1.07, -.52, .20, (.28, .30, .33, .37, .40, .42, .40, .26, .11)), (-1.98, -.16, -.04, (.008, .012, .018, .022, .022, .018, .014, .010, .006))]
COWL = {
    "db601": [(2.50, -.279, .279, (.074, .12, .204, .264, .276, .244, .185, .108, .053)), (2.28, -.40, .45, (.155, .21, .31, .373, .378, .343, .276, .17, .085)),
              (1.90, -.50, .554, (.20, .26, .345, .405, .411, .371, .302, .189, .093)), (1.30, -.656, .600, (.155, .231, .348, .42, .423, .398, .318, .194, .094)),
              (.84, -.698, .585, (.152, .228, .345, .416, .424, .409, .326, .199, .10))],
    "late": [(2.50, -.303, .461, (.101, .163, .278, .361, .378, .334, .255, .147, .074)), (2.10, -.428, .564, (.151, .231, .34, .405, .411, .36, .273, .168, .086)),
             (1.70, -.621, .624, (.20, .26, .329, .414, .42, .395, .308, .188, .096)), (1.10, -.677, .637, (.152, .234, .351, .421, .428, .416, .324, .187, .091)),
             (.84, -.699, .615, (.155, .231, .348, .418, .424, .41, .313, .163, .081))],
    "jumo": [(2.50, -.290, .290, (.08, .13, .215, .27, .28, .25, .19, .11, .055)), (2.25, -.40, .44, (.15, .205, .30, .36, .365, .335, .27, .165, .08)),
             (1.80, -.47, .53, (.20, .25, .33, .39, .395, .36, .295, .185, .09)), (1.25, -.50, .575, (.24, .29, .36, .41, .415, .39, .315, .19, .092)),
             (.84, -.50, .585, (.33, .345, .385, .42, .424, .409, .326, .199, .10))],
}


def hull(m, zc, stations, note, **extra):
    """Loft of (x, lowest, highest, widths) about a line beside the middle."""
    rings = [(x, ring(a, b, w)) for x, a, b, w in stations]
    n = len(LEVELS) - 1
    for k, ((x0, r), (x1, q)) in enumerate(zip(rings, rings[1:])):
        for i in range(n):
            quads = [[(x, g[i][0], zc - g[i][1]), (x, g[i][0], zc + g[i][1]), (x, g[i + 1][0], zc + g[i + 1][1]), (x, g[i + 1][0], zc - g[i + 1][1])] for x, g in ((x0, r), (x1, q))]
            hide = ([] if k == 0 else ["front"]) + ([] if k == len(rings) - 2 else ["back"]) + ["top"] * (i > 0) + ["bottom"] * (i < n - 1)
            m.hexa(*quads, "paint", note, hide=hide, flat="w" if len(hide) == 4 else "", **extra)


def scoop(m, zc, stations, half, top, note, **extra):
    """Open duct below an engine: stations of (x, lowest point, share of the half width) from the intake to the outlet."""
    for k, ((x0, y0, w0), (x1, y1, w1)) in enumerate(zip(stations, stations[1:])):
        q = [[(x, y, zc - half * w * .72), (x, y, zc + half * w * .72), (x, top, zc + half * w), (x, top, zc - half * w)] for x, y, w in ((x0, y0, w0), (x1, y1, w1))]
        m.hexa(*q, "paint", note, hide=("bottom", *(("front",) if k else ()), *(("back",) if k < len(stations) - 2 else ())), intake=True, **extra)


def engines(m, family):
    for s in SIDES:
        c = s * ENGINE
        m.at("rightWingModel" if s > 0 else "leftWingModel")
        hull(m, c, COWL[family], "engine cowling")
        hull(m, c, BAY, "nacelle with the wheel bay")
        if family == "jumo":  # the large coolant bath of the Bf 110 B
            scoop(m, c, [(2.12, -.80, .94), (1.90, -.90, 1), (1.20, -.90, 1), (.86, -.74, .90)], .36, -.25, "coolant bath")
        elif family == "db601":
            scoop(m, c, [(1.58, -.70, .9), (1.45, -.735, 1), (1.05, -.72, .8)], .23, -.50, "oil cooler")
        else:
            scoop(m, c, [(1.66, -.70, .9), (1.55, -.735, 1), (1.20, -.735, 1), (.98, -.70, .7)], .27, -.50, "oil cooler")
        # six exhaust stubs on each side; night fighters hide them in flame dampers
        damped = states(family, NIGHT)
        plain = None if not damped else tuple(k for k in FAMILIES[family] if k not in NIGHT)
        for e in SIDES:
            for i in range(6):
                x = 1.30 + i * .145
                y = np.interp(x, (1.30, 2.03), (.045, -.07)) + HUB[family] * .8
                if family == "jumo":
                    y = .17 - (x - 1.3) * .07
                w = np.interp(x, (1.3, 1.9, 2.1), (.418, .405, .385) if family != "jumo" else (.405, .38, .365))
                m.hexa([(x + .045, y - .045, c + e * (w - .05)), (x + .045, y - .045, c + e * (w + .012)), (x + .045, y + .035, c + e * (w + .012)), (x + .045, y + .035, c + e * (w - .05))],
                       [(x - .085, y - .02, c + e * (w - .01)), (x - .085, y - .02, c + e * (w + .085)), (x - .085, y + .055, c + e * (w + .085)), (x - .085, y + .055, c + e * (w - .01))],
                       "exhaust", "exhaust stubs", only=plain)
            if damped:
                for (x0, y0, w0, r0), (x1, y1, w1, r1) in (((2.05, .02, .43, .06), (1.20, .10, .49, .085)), ((1.20, .10, .49, .085), (.30, .30, .50, .085))):
                    m.hexa(*[[(x, y - r, c + e * (w - r)), (x, y - r, c + e * (w + r * .8)), (x, y + r, c + e * (w + r * .8)), (x, y + r, c + e * (w - r))] for x, y, w, r in ((x0, y0, w0, r0), (x1, y1, w1, r1))],
                           "exhaust", "flame damper", only=damped)
        # The superchargers breathe on the left: the right engine beside its nacelle, the left one through the leading edge of the outer wing.
        if family == "jumo":
            continue
        if s > 0:
            r, y = (.085, .24) if family == "db601" else (.10, .36)
            m.round([((1.55 if family == "late" else 1.24, y, c - .50), r), ((1.30 if family == "late" else 1.10, y, c - .50), r * 1.12), ((.90, y, c - .46), r)], 8, "paint", "supercharger intake",
                    caps=(True, False), intake=True)
        else:
            m.hexa(*[[(x, under(x - .12, 4.06) + d, -4.19), (x, under(x - .12, 4.06) + d, -3.93), (x, under(x - .12, 4.06) + h, -3.97), (x, under(x - .12, 4.06) + h, -4.15)] for x, d, h in ((.945, -.045, .09), (.45, -.01, .08))],
                   "paint", "supercharger intake", hide=("back",), intake=True)


def propellers(m, family):
    x, hub = SCREW[family], HUB[family]
    m.propeller((x, hub, -ENGINE), 3, (x, hub, ENGINE))
    shape = {"db601": [(2.50, .285), (2.66, .265), (2.82, .205), (2.93, .125), (2.985, .05)], "late": [(2.505, .385), (2.70, .355), (2.87, .265), (2.99, .155), (3.055, .055)],
             "jumo": [(2.50, .29), (2.64, .265), (2.78, .20), (2.88, .125), (2.92, .07)]}[family]
    wide, tip = {"jumo": (.88, 1.55), "db601": (1., 1.575), "late": (1.22, 1.67)}[family]
    m.round([((a, hub, -ENGINE), r) for a, r in shape], 12, "spinner", "spinner", caps=(False, True))
    sections = [(.22, .055, .055, 60), (.48, .095 * wide, .046, 50), (.86, .125 * wide, .031, 37), (1.20, .112 * wide, .021, 28), (tip - .10, .078 * wide, .013, 23), (tip, .032 * wide, .008, 21)]

    def quad(r, c, t, angle):
        """Across a blade at the radius r: half chord, half thickness, pitch. The right edge leads, since the propeller turns to the right."""
        a = np.radians(angle)
        along, across = np.array((np.sin(a), 0, np.cos(a))), np.array((np.cos(a), 0, -np.sin(a)))
        o = np.array((x, hub + r, -ENGINE))
        return [o - along * c - across * t * .5, o + along * c - across * t * .5, o + along * c + across * t * .5, o - along * c + across * t * .5]
    for n, ((r0, c0, t0, a0), (r1, c1, t1, a1)) in enumerate(zip(sections, sections[1:])):
        m.hexa(quad(r0, c0, t0, a0), quad(r1, c1, t1, a1), "blade", "blade", hide=("front", *(("back",) if n < len(sections) - 2 else ())), blade=True)


# ------------------------------------------------------------------ landing gear
PIVOT, AXLE = np.array((.50, -.28, ENGINE - .19)), np.array((.62, GROUND + RADIUS, ENGINE - .19))
STOWED = np.array((-.625, -.235))


def gear(m, family):
    """One leg beside the wheel, which swings backwards into the nacelle. A cover on the outer side closes the bay; the inner one shows only with the gear down."""
    for s in SIDES:
        flip = np.array((1, 1, s))
        side = "right" if s > 0 else "left"
        a, c = PIVOT * flip, AXLE * flip
        m.at(f"{side}AnimWingWheelModel", a)
        knee = a + (c - a) * .56
        m.round([(a + (a - c) * .02, .075), (knee, .068)], 8, "gear", "leg")
        m.round([(knee, .046), (c + (c - a) * .03, .046)], 6, "metal", "piston of the leg")
        m.rod(knee + (-.09, .05, 0), knee + (c - knee) * .5 + (-.17, 0, 0), .03, "gear", "scissors of the leg")
        m.rod(knee + (c - knee) * .5 + (-.17, 0, 0), c + (-.05, .06, 0), .03, "gear", "scissors of the leg")
        m.rod(a + (-.36, .06, 0), a + (c - a) * .42, .045, "gear", "strut of the leg")
        wheel = np.array((c[0], c[1], s * (ENGINE + .03)))
        m.rod(c - (0, 0, s * .03), wheel, .07, "metal", "axle")
        o = np.array((0, 0, 1.))
        half = .135
        m.round([(wheel - o * half, RADIUS * .82), (wheel - o * half * .5, RADIUS), (wheel + o * half * .5, RADIUS), (wheel + o * half, RADIUS * .82)], 14, "tyre", "tyre", caps=(True, True))
        m.round([(wheel - o * (half + .012), RADIUS * .50), (wheel + o * (half + .012), RADIUS * .50)], 8, "hub", "hub", caps=(True, True))
        # covers, drawn open
        m.at(f"bodyAnimCoverModel{2 if s > 0 else 1}", (-.10, -.345, s * (ENGINE + .165)))
        m.hexa([(-1.06, -.84, s * 2.625), (-1.06, -.18, s * 2.625), (-1.06, -.34, s * 2.755), (-1.06, -.68, s * 2.755)], [(.83, -.84, s * 2.625), (.83, -.18, s * 2.625), (.83, -.34, s * 2.795), (.83, -.68, s * 2.795)],
               "paint", "outer cover of the wheel bay")
        m.at(f"{side}WingWheelModel")
        m.hexa([(-1.06, -.84, s * 1.945), (-1.06, -.84, s * 1.965), (-1.06, -.48, s * 1.965), (-1.06, -.48, s * 1.945)], [(.83, -.84, s * 1.925), (.83, -.84, s * 1.945), (.83, -.48, s * 1.965), (.83, -.48, s * 1.945)],
               "paint", "inner cover of the wheel bay")


def retraction(m):
    """Rotation about Z that lays the legs into the nacelles, for WingWheelRotation2, and that about X which closes the covers, for WheelCoverRotation2."""
    down, up = (AXLE - PIVOT)[:2], STOWED - PIVOT[:2]
    turn = np.arctan2(up[1], -up[0]) - np.arctan2(down[1], -down[0])
    return round(float(np.degrees(turn) % 360), 1), 90


# ------------------------------------------------------------------ armament
def guns(m, family):
    m.at("noseModel")
    r3 = states(family, ("g2r3",))
    rest = tuple(k for k in FAMILIES[family] if k != "g2r3") if r3 else None
    for s in SIDES:
        m.rod((3.55, .455, s * .115), (4.02, .455, s * .115), .030, "gun", "upper MG 17", only=rest)
        m.rod((3.30, .345, s * .255), (3.80, .345, s * .255), .030, "gun", "lower MG 17", only=rest)
        if r3:
            m.round([((3.20, .40, s * .175), .055), ((3.74, .40, s * .175), .050)], 8, "gun", "MK 108", caps=(False, True), only=r3)
    for key, reach, r in (("ff", 3.60, .026), ("mg151", 3.80, .022)):
        only = states(family, CANNON[key])
        if only == ():
            continue
        for s in SIDES:  # they shoot through troughs in the floor
            m.round([((2.95, -.225, s * .15), .050), ((3.36, -.205, s * .15), .050)], 6, "dark", "trough of the cannon", caps=(False, True), only=only)
            m.round([((3.30, -.205, s * .15), r), ((reach, -.205, s * .15), r * .85)], 6, "gun", "barrel of the cannon", caps=(False, True), only=only)
    only = states(family, CAMERA)
    if only:
        m.at("bodyModel")
        m.round([((.85, -.325, 0), .15), ((.85, -.372, 0), .15)], 10, "metal", "window of the camera", caps=(False, True), only=only)
        m.round([((.85, -.36, 0), .10), ((.85, -.378, 0), .10)], 8, "dark", "lens of the camera", caps=(False, True), only=only)
    only = states(family, ("c6",))
    if only:  # MK 101 in a fairing below the fuselage
        m.at("bodyModel")
        stations = [(1.95, -.38, .07), (1.45, -.60, .17), (-.45, -.62, .19), (-1.15, -.36, .08)]
        for k, ((x0, y0, w0), (x1, y1, w1)) in enumerate(zip(stations, stations[1:])):
            q = [[(x, y, -w * .7), (x, y, w * .7), (x, -.30, w), (x, -.30, -w)] for x, y, w in ((x0, y0, w0), (x1, y1, w1))]
            m.hexa(*q, "paint", "fairing of the MK 101", hide=("bottom", *(("front",) if k else ()), *(("back",) if k < 2 else ())), only=only)
        m.round([((1.50, -.48, 0), .050), ((2.60, -.48, 0), .040)], 8, "gun", "barrel of the MK 101", only=only)
        m.round([((2.60, -.48, 0), .033), ((3.45, -.48, 0), .028)], 8, "gun", "barrel of the MK 101", only=only)
        m.round([((3.43, -.48, 0), .048), ((3.66, -.48, 0), .048)], 8, "gun", "muzzle brake of the MK 101", caps=(True, True), only=only)


POST = np.array((-1.02, 1.075, 0))  # about which the gunner's weapon turns
REAR_GUNS = {"mg15": ("b1", "b2", "b3", *FAMILIES["db601"], "f1"), "mg81": ("f2", "f3", "f4"), "mg81z": ("g2", "g2r3", "g3", "g4")}
REAR_REACH = {"mg15": .72, "mg81": .62, "mg81z": .62}  # from the post to the muzzle


def rear_gun(m, family):
    """The gunner's weapon, drawn aiming backwards."""
    m.passenger_gun("PassengerGun1", POST)
    x, y, _ = POST
    m.at("gunTurnModel")
    m.box(x - .03, x + .03, y - .19, y - .045, -.03, .03, "metal", "mount of the gun")
    m.box(x - .05, x + .05, y - .20, y - .17, -.34, .34, "metal", "arch of the mount")
    m.at("gunRaiseModel")
    for kind, z in (("mg15", (0,)), ("mg81", (0,)), ("mg81z", (-.055, .055))):
        only = states(family, REAR_GUNS[kind])
        if only == ():
            continue
        reach = REAR_REACH[kind]
        for c in z:
            m.box(x - .12, x + .34, y - .035, y + .035, c - .026, c + .026, "gun", "receiver", only=only)
            m.round([((x - .12, y, c), .026), ((x - reach + .10, y, c), .024)], 8, "gun", "jacket of the barrel", only=only)
            m.round([((x - reach + .11, y, c), .030), ((x - reach, y, c), .020)], 6, "gun", "flash hider", caps=(False, True), only=only)
        m.rod((x + .30, y - .03, 0), (x + .33, y - .15, 0), .030, "dark", "grip", only=only)
        m.rod((x - .05, y + .035, 0), (x - .05, y + .11, 0), .014, "dark", "sight", only=only)
        if kind == "mg15":  # saddle drum and the bag for empty cases
            for s in SIDES:
                m.round([((x + .10, y + .05, s * .035), .075), ((x + .10, y + .05, s * .115), .070)], 10, "gun", "saddle drum", caps=(True, True), only=only)
            m.box(x + .05, x + .15, y + .045, y + .115, -.035, .035, "gun", "saddle drum", only=only)
        else:
            w = max(map(abs, z)) + .03
            m.box(x + .02, x + .10, y - .16, y + .01, w, w + .035, "ammo", "belt", only=only)
            if kind == "mg81z":
                m.box(x + .02, x + .10, y - .16, y + .01, -w - .035, -w, "ammo", "belt", only=only)
                m.box(x - .10, x + .24, y - .020, y + .020, -.03, .03, "gun", "bridge between the guns", only=only)


def aerials(m, family):
    m.at("bodyModel")
    for s in SIDES:
        m.rod((.28, 2.01, 0), (-7.05, 1.40, s * 2.23), .012, "wire", "aerial wire")
    if family != "late":  # loop of the direction finder, later a flush housing
        m.rod((-2.72, -.22, 0), (-2.72, -.32, 0), .03, "metal", "loop aerial")
        corners = [(-2.72, -.48 - .17 * np.cos(a), .17 * np.sin(a)) for a in np.radians(np.arange(22.5, 360, 45))]
        for a, b in zip(corners, corners[1:] + corners[:1]):
            m.rod(a, b, .024, "metal", "loop aerial")
    m.rod((-1.55, -.28, .12), (-1.66, -.78, .12), .03, "metal", "mast of the trailing aerial")


# ------------------------------------------------------------------ attachments
BELLY = -.342


def attachments(m, family):
    """Racks, tanks, guns and radars, at the same place of the texture in every family."""
    names = []

    def start(name):
        m.attachment(name, {name: "bodyModel"})
        m.at(name)
        names.append(name)

    def braces(x, y, z, reach=.13, note="sway braces of the rack"):
        for s in SIDES:
            m.rod((x, y, z + s * .05), (x, y - .09, z + s * reach), .03, "metal", note)

    def body(x, y, z, length, r, material, note, fins=0.):
        """Streamlined tank with its middle at x."""
        k = length / 2
        m.round([((x + k, y, z), r * .10), ((x + k * .90, y, z), r * .48), ((x + k * .70, y, z), r * .84), ((x + k * .42, y, z), r), ((x - k * .15, y, z), r), ((x - k * .58, y, z), r * .74), ((x - k * .86, y, z), r * .35),
                 ((x - k, y, z), r * .08)], 12, material, note)
        if fins:
            m.side([(x - k * 1.02, y - fins), (x - k * .78, y - fins), (x - k * .62, y - r * .6), (x - k, y - r * .1)], z - .012, z + .012, material, "fin of the tank")
            m.side([(x - k, y + r * .1), (x - k * .62, y + r * .6), (x - k * .78, y + fins), (x - k * 1.02, y + fins)], z - .012, z + .012, material, "fin of the tank")

    start("bombrack")  # two ETC 500 side by side
    for s in SIDES:
        z = s * .24
        for (x0, d0), (x1, d1) in zip([(1.30, .03), (1.05, .15), (-.75, .15), (-1.05, .03)], [(1.05, .15), (-.75, .15), (-1.05, .03)]):
            m.hexa(*[[(x, BELLY - d, z - .07), (x, BELLY - d, z + .07), (x, BELLY + .05, z + .085), (x, BELLY + .05, z - .085)] for x, d in ((x0, d0), (x1, d1))], "paint", "ETC 500",
                   hide=("bottom", *(("front",) if x0 < 1.3 else ()), *(("back",) if x1 > -1. else ())))
        for x in (.55, -.25):
            braces(x, BELLY - .12, z)

    def wing_beam(z, x0, x1, drop, half, note):
        q = [[(x, under(x, abs(z)) - drop * k, z - half), (x, under(x, abs(z)) - drop * k, z + half), (x, under(x, abs(z)) + .03, z + half), (x, under(x, abs(z)) + .03, z - half)]
             for x, k in ((x0, .35), (x0 + .14, 1), (x1 - .14, 1), (x1, .35))]
        for n, (a, b) in enumerate(zip(q, q[1:])):
            m.hexa(a, b, "paint", note, hide=("bottom", *(("front",) if n else ()), *(("back",) if n < 2 else ())))

    start("wingracks")  # two ETC 50 outside each engine
    for s in SIDES:
        for z in (4.50, 4.80):
            wing_beam(s * z, -.33, .66, .09, .04, "ETC 50")
            for x in (-.05, .38):
                braces(x, under(x, z) - .06, s * z, .10)

    start("wingtanks")  # 300 l under each outer wing
    for s in SIDES:
        wing_beam(s * 4.05, -.55, .62, .13, .06, "rack of the tank")
        body(.02, under(0, 4.05) - .11 - .28, s * 4.05, 2.20, .28, "tank", "drop tank of 300 l")

    start("largetanks")  # 900 l with stabilising fins
    for s in SIDES:
        wing_beam(s * 4.05, -.70, .70, .13, .07, "rack of the tank")
        body(-.10, under(0, 4.05) - .11 - .36, s * 4.05, 4.20, .36, "tank", "drop tank of 900 l", fins=.42)

    start("bellytank")  # the "dachshund's belly"
    stations = [(2.55, -.50, .06, .15), (2.20, -.72, .22, .30), (1.50, -.95, .32, .42), (-.30, -.98, .34, .44), (-1.60, -.78, .24, .40), (-2.75, -.34, .06, .16)]
    for k, ((x0, y0, v0, w0), (x1, y1, v1, w1)) in enumerate(zip(stations, stations[1:])):
        top = -.24
        q = [[(x, y, -v), (x, y, v), (x, y + .30 * (top - y), w), (x, y + .30 * (top - y), -w)] for x, y, v, w in ((x0, y0, v0, w0), (x1, y1, v1, w1))]
        r = [[(x, y + .30 * (top - y), -w), (x, y + .30 * (top - y), w), (x, top, w * .95), (x, top, -w * .95)] for x, y, v, w in ((x0, y0, v0, w0), (x1, y1, v1, w1))]
        ends = (("front",) if k else ()) + (("back",) if k < len(stations) - 2 else ())
        m.hexa(*q, "paint", "belly tank of 1,050 l", hide=("bottom", *ends))
        m.hexa(*r, "paint", "belly tank of 1,050 l", hide=("top", "bottom", *ends))

    start("bellyguns")  # M1: two MG 151/20
    stations = [(1.90, .05, .36), (1.55, .24, .40), (-.55, .24, .40), (-1.14, .03, .30)]
    for k, ((x0, d0, w0), (x1, d1, w1)) in enumerate(zip(stations, stations[1:])):
        m.hexa(*[[(x, BELLY - d, -w * .85), (x, BELLY - d, w * .85), (x, BELLY + .06, w), (x, BELLY + .06, -w)] for x, d, w in ((x0, d0, w0), (x1, d1, w1))], "paint", "tray of the two MG 151/20",
               hide=("bottom", *(("front",) if k else ()), *(("back",) if k < 2 else ())))
    for s in SIDES:
        m.round([((1.45, BELLY - .15, s * .21), .045), ((2.05, BELLY - .15, s * .21), .038)], 8, "gun", "MG 151/20", caps=(False, True))
        m.round([((2.00, BELLY - .15, s * .21), .022), ((2.62, BELLY - .15, s * .21), .019)], 6, "gun", "barrel of the MG 151/20", caps=(False, True))

    start("bk37")  # R1: BK 3,7 in a large fairing
    stations = [(1.95, .10, .20), (1.50, .44, .32), (-.35, .46, .34), (-1.15, .06, .20)]
    for k, ((x0, d0, w0), (x1, d1, w1)) in enumerate(zip(stations, stations[1:])):
        m.hexa(*[[(x, BELLY - d, -w * .62), (x, BELLY - d, w * .62), (x, BELLY + .06, w), (x, BELLY + .06, -w)] for x, d, w in ((x0, d0, w0), (x1, d1, w1))], "paint", "fairing of the BK 3,7",
               hide=("bottom", *(("front",) if k else ()), *(("back",) if k < 2 else ())))
    y = BELLY - .27
    m.round([((1.55, y, 0), .070), ((2.40, y, 0), .060)], 10, "gun", "recoil cylinder of the BK 3,7", caps=(False, True))
    m.round([((2.38, y, 0), .042), ((3.42, y, 0), .034)], 8, "gun", "barrel of the BK 3,7")
    m.round([((3.40, y, 0), .060), ((3.63, y, 0), .060)], 8, "gun", "muzzle brake of the BK 3,7", caps=(True, True))

    start("rocketTubes")  # two launching tubes for 21 cm rockets under each wing
    for s in SIDES:
        for z in (4.48, 4.82):
            y = under(0, z) - .24
            m.round([((-.61, y - .05, s * z), .125), ((.69, y + .05, s * z), .125)], 10, "paint", "launching tube for the 21 cm rocket", caps=(True, True), tube=True)
            for x, dz in ((.34, .09), (.34, -.09), (-.24, .09), (-.24, -.09)):
                m.rod((x, y + .10, s * z + dz * .7), (x - .03, under(x, z) + .02, s * z + dz * 1.3), .026, "metal", "struts of the tube")

    start("radar")  # four masts with the 32 short dipoles of the FuG 202 and 212
    for s in SIDES:
        for y in (-.30, .62):
            root, end = np.array((3.45, .05 if y < 0 else .30, s * .24)), np.array((4.30, y, s * .44))
            m.rod(root, end, .028, "radar", "arm of the radar aerial")
            m.rod(end, end + (.55, 0, 0), .022, "radar", "arm of the radar aerial")
            for x in (4.38, 4.80):
                m.rod((x, y, s * .44 - .13), (x, y, s * .44 + .13), .018, "radar", "dipoles")
                for dz in (-.12, .12):
                    m.rod((x, y - .17, s * .44 + dz), (x, y + .17, s * .44 + dz), .014, "radar", "dipoles")

    start("radar220")  # eight long dipoles of the FuG 220
    for s in SIDES:
        for y in (-.36, .66):
            root, end = np.array((3.40, .05 if y < 0 else .30, s * .25)), np.array((4.20, y, s * .62))
            m.rod(root, end, .034, "radar", "arm of the radar aerial")
            m.rod(end, end + (.62, 0, 0), .026, "radar", "arm of the radar aerial")
            for x in (4.34, 4.78):
                m.rod((x, y - .46, s * .62), (x, y + .46, s * .62), .018, "radar", "dipoles")

    start("upwardguns")  # oblique armament: two MG FF/M through the roof
    for s in SIDES:
        a = np.array((-.52, .70, s * .13))
        d = np.array((np.cos(np.radians(70)), np.sin(np.radians(70)), 0))
        m.rod(a - d * .25, a + d * .28, .085, "gun", "receiver of the MG FF/M", up=(0, 0, 1), h=.075)
        m.round([(a + d * .28, .026), (a + d * .86, .022)], 8, "gun", "barrel of the MG FF/M", caps=(False, True))
        m.round([(a + d * .02 + (0, 0, s * .05), .085), (a + d * .02 + (0, 0, s * .12), .085)], 10, "gun", "drum", caps=(True, True))

    start("dustfilter")  # in front of the supercharger intakes
    y, x = (.36, .30) if family == "late" else (.24, 0)
    c = ENGINE - .50
    m.round([((1.62 + x, y, c), .085), ((1.55 + x, y, c), .125), ((1.24 + x, y, c), .125), ((1.12 + x, y, c), .10)], 10, "paint", "tropical dust filter", caps=(True, True), intake=True)
    y = under(.8, 4.06) + .03
    m.round([((1.34, y, -4.06), .085), ((1.27, y, -4.06), .125), ((.97, y, -4.06), .125), ((.85, y, -4.06), .10)], 10, "paint", "tropical dust filter", caps=(True, True), intake=True)
    return names


def build(family):
    m = Plane()
    m.names = attachments(m, family)
    fuselage(m, family)
    cockpit(m)
    canopy(m, family)
    interior(m, family)
    tail(m, family)
    wings(m, family)
    engines(m, family)
    propellers(m, family)
    gear(m, family)
    guns(m, family)
    rear_gun(m, family)
    aerials(m, family)
    return m


if __name__ == "__main__":
    for f in sys.argv[1:] or FAMILIES:
        print("==", f)
        q = build(f)
        q.report(FAMILIES[f])
        print("retraction", *retraction(q))
