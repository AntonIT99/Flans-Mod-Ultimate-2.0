"""Messerschmitt Bf 109 A to K. build(family) returns the model of a family, whose variants are states: parts with `only` show on their skins alone.

Metres, x forward from a quarter of the wing chord, y up from the thrust line, z to the right. The dimensions follow the references named in the skill.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parents[1]))
from plane_kit import Plane  # noqa: E402

FAMILIES = {
    "jumo": ("a0", "b1", "b2", "c1", "d1"),
    "emil": ("e1", "e3", "e4", "e5", "e6", "e7", "e8", "e9"),
    "fritz": ("f1", "f2", "f3", "f4", "f5", "f6", "g1", "g2", "g3", "g4"),
    "gustav": ("g5", "g6", "g6late", "g6u4", "g8", "g14", "g14u4"),
    "late": ("g6as", "g14as", "g10", "g10u4"),
    "trainer": ("g12",),
    "high": ("h1",),
    "kurfuerst": ("k4",),
}
SIDES = (-1, 1)
GROUND = -1.68  # underside of the main wheels
CAMBER = np.radians(15)  # of the main wheels; the leg splays by 24 degrees

# levels of a cross-section as shares of its height, and half widths as shares of the greatest one
LEVELS = (0, .05, .16, .34, .56, .74, .87, .96, 1)
REAR = (.42, .76, .97, 1, .94, .79, .59, .35, .12)
COWL = (.45, .68, .88, .99, 1, .96, .84, .56, .28)
FULL = (.45, .68, .88, .99, 1, 1, .93, .68, .36)  # the smooth cowling over the larger supercharger
CHIN = (.90, .97, 1, 1, 1, .95, .83, .54, .26)
ROUND = (.12, .44, .74, .95, 1, .88, .68, .40, .10)


def ring(bottom, top, width, shape):
    return [(bottom + f * (top - bottom), s * width) for f, s in zip(LEVELS, shape)]


def between(a, b, t):
    return [((1 - t) * p[0] + t * q[0], (1 - t) * p[1] + t * q[1]) for p, q in zip(a, b)]


def is_early(family):
    """Airframe of the A to E: square wing tips, braced tailplane, narrower rear fuselage."""
    return family in ("jumo", "emil")


# ------------------------------------------------------------------ fuselage
def rear_fuselage(m, early, two_seats=False):
    if early:
        rings = [(-5.60, ring(.205, .56, .055, REAR)), (-5.05, ring(.06, .63, .135, REAR)), (-4.40, ring(-.08, .655, .205, REAR)), (-3.70, ring(-.21, .692, .272, REAR)),
                 (-3.00, ring(-.325, .745, .328, REAR)), (-2.45, ring(-.40, .78, .364, REAR)), (-1.95, ring(-.46, .80, .395, REAR))]
    else:
        rings = [(-5.70, ring(.325, .655, .045, REAR)), (-5.05, ring(.135, .71, .120, REAR)), (-4.40, ring(.035, .748, .190, REAR)), (-3.70, ring(-.099, .795, .268, REAR)),
                 (-3.00, ring(-.215, .842, .328, REAR)), (-2.45, ring(-.298, .88, .364, REAR)), (-1.95, ring(-.36, .90, .398, REAR))]
    if two_seats:
        rings.pop()
    for i, ((x0, a), (x1, b)) in enumerate(zip(rings, rings[1:])):
        m.at("tailModel" if x1 < -2.9 else "bodyModel")
        m.loft(x0, a, x1, b, "paint", "rear fuselage", ends=("front",) * (i in (0, 3)) + ("back",) * (i == 2 or i == len(rings) - 2))
    return rings


def cockpit(m, early, two_seats=False):
    """Lower hull below the sill, hollow between seat and instrument panel, with the front decking up to the windscreen."""
    m.at("bodyModel")
    sill = .40 if early else .47
    low = -.46 if early else -.36

    def tub(bottom, sill_width, width):
        heights = (bottom, bottom + .05, bottom + .14, -.20, .05, .26, sill)
        return [(y, w * width) for y, w in zip(heights, (.50, .78, .96, 1, 1, .965))] + [(sill, sill_width)]

    a, b, c = tub(low, .345, .398), tub(low - (.10 if early else .06), .368, .424), tub(low - (.135 if early else .116), .385, .434)
    floor = 3  # slabs below the floor of the cockpit
    if two_seats:
        e, d = tub(-.298, .30, .366), tub(-.318, .31, .375)
        m.loft(-2.45, e, -2.32, d, "paint", "hull behind the seats", ends=("back",))
        m.loft(-2.32, d[:floor + 1], -1.40, b[:floor + 1], "paint", "hull below the rear cockpit")
        m.skin(-2.32, d[floor:], -1.40, b[floor:], .03, "paint", "side walls of the rear cockpit")
    else:
        m.loft(-1.95, a, -1.40, b, "paint", "hull behind the seat", ends=("back",))
    m.loft(-1.40, b[:floor + 1], -.60, c[:floor + 1], "paint", "hull below the cockpit")
    m.skin(-1.40, b[floor:], -.60, c[floor:], .03, "paint", "side walls of the cockpit")
    return c, sill


def front_deck(m, c, sill, early, family):
    """From the instrument panel to the firewall."""
    top0, top1, top2 = (.545, .605, .60) if early else (.60, .69, .70)
    low = c[0][0]
    shape = FULL if family in ("late", "kurfuerst") else COWL
    rings = [(-.60, ring(low, top0, .434, COWL)), (-.28, ring(low - .004, top1, .440, COWL)), (.20, ring(-.58 if early else -.484, top2, .440 if early else .452, shape))]
    for i, ((x0, r), (x1, q)) in enumerate(zip(rings, rings[1:])):
        m.loft(x0, r, x1, q, "paint", "front decking", ends=("front",) * (i == 0))
    return rings[-1]


def nose(m, family, start):
    x, r = start
    if family == "jumo":
        rings = [(.55, ring(-.575, .585, .428, CHIN)), (.62, ring(-.64, .58, .428, CHIN)), (1.00, ring(-.645, .548, .424, CHIN)), (1.44, ring(-.64, .498, .405, CHIN))]
        front = [(1.44, ring(-.462, .498, .402, COWL)), (1.78, ring(-.415, .462, .380, COWL)), (1.99, ring(-.372, .425, .350, COWL)), (2.14, ring(-.285, .335, .292, ROUND))]
    elif family == "emil":
        rings = [(.62, ring(-.57, .58, .428, COWL)), (1.00, ring(-.535, .545, .424, COWL)), (1.50, ring(-.492, .492, .402, COWL))]
        front = [(1.50, rings[-1][1]), (1.80, ring(-.447, .46, .380, COWL)), (2.00, ring(-.389, .424, .350, COWL)), (2.06, ring(-.35, .38, .335, ROUND))]
    elif family in ("late", "kurfuerst"):
        rings = [(.62, ring(-.482, .655, .456, FULL)), (1.00, ring(-.475, .62, .456, FULL)), (1.50, ring(-.450, .545, .436, FULL))]
        front = [(1.50, rings[-1][1]), (1.82, ring(-.430, .48, .425, FULL)), (2.02, ring(-.412, .432, .416, COWL)), (2.20, ring(-.383, .383, .382, ROUND))]
    else:
        rings = [(.62, ring(-.480, .662, .453, COWL)), (1.00, ring(-.455, .62, .452, COWL)), (1.50, ring(-.401, .562, .433, COWL))]
        front = [(1.50, rings[-1][1]), (1.82, ring(-.360, .522, .420, COWL)), (2.02, ring(-.333, .490, .410, COWL)), (2.20, ring(-.304, .455, .379, ROUND))]
    m.at("noseModel")
    everything = [(x, r)] + rings
    for i, ((x0, a), (x1, b)) in enumerate(zip(everything, everything[1:])):
        m.loft(x0, a, x1, b, "paint", "engine cowling", ends=("front",) * (i == 0) + ("back",) * (family == "jumo" and i == len(rings) - 1))
    for i, ((x0, a), (x1, b)) in enumerate(zip(front, front[1:])):
        m.loft(x0, a, x1, b, "paint", "front of the cowling", ends=("back",) * (i == len(front) - 2))


def canopy(m, early, sill, family):
    """Windscreen, hinged hood and the glazing behind it. Plates of glass whose frames are painted on them."""
    roof = .82 if early else .905
    deck = .605 if early else .69

    def plate(a, b, c, d, note, material="glass", inwards=(0, 0, 0), **extra):
        """Four points of the outer side, going round; the inner side lies inwards."""
        q = [np.array(p, float) for p in (a, b, c, d)]
        n = np.cross(q[1] - q[0], q[3] - q[0]) if np.linalg.norm(np.cross(q[1] - q[0], q[3] - q[0])) > 1e-6 else np.cross(q[2] - q[1], q[0] - q[1])
        n = n / np.linalg.norm(n) * .02
        centre = np.array((-1.0, .4, 0))
        if n @ (sum(q) / 4 - centre) > 0:
            n = -n
        m.hexa(q, [p + n for p in q], material, note, hide=("left", "right", "top", "bottom"), flat="d", **extra)

    low, mid, high = .375, .325 if early else .345, .185 if early else .205
    shoulder = sill + (roof - sill) * .50
    m.at("bodyModel")
    front = [(-.60, sill + .0), (-.27, deck - .005)]
    for s in SIDES:
        plate((front[0][0], sill, s * low), (-.30, deck - .04, s * .235), (-.515, roof - .03, s * high), (front[0][0], shoulder + .02, s * mid), "side pane of the windscreen", kind="windscreen")
    plate((-.27, deck - .02, -.20), (-.27, deck - .02, .20), (-.515, roof - .01, high), (-.515, roof - .01, -high), "armoured front pane", kind="front")
    plate((-.515, roof - .01, -high), (-.515, roof - .01, high), (-.60, roof, high), (-.60, roof, -high), "bow above the windscreen", "paint")
    hood_end = -1.36
    m.at("doorAnimModel", (-.98, sill, 0))

    def hood(x0, x1, kind, only=None):
        for s in SIDES:
            plate((x0, sill, s * low), (x1, sill, s * (low if x1 > -1.5 else .345)), (x1, shoulder, s * (mid if x1 > -1.5 else .315)), (x0, shoulder, s * mid), "hood", kind=kind, only=only)
            plate((x0, shoulder, s * mid), (x1, shoulder, s * (mid if x1 > -1.5 else .315)), (x1, roof, s * high), (x0, roof, s * high), "hood", kind=kind, only=only)
        plate((x0, roof, -high), (x0, roof, high), (x1, roof, high), (x1, roof, -high), "hood", kind=kind, only=only)

    def back(only=None):
        m.at("bodyModel")
        for s in SIDES:
            plate((hood_end, sill, s * low), (-1.95, sill, s * .345), (-1.95, shoulder, s * .315), (hood_end, shoulder, s * mid), "fixed rear glazing", kind="rear", only=only)
            plate((hood_end, shoulder, s * mid), (-1.95, shoulder, s * .315), (-1.95, roof - .005, s * .10), (hood_end, roof, s * high), "fixed rear glazing", kind="rear", only=only)
        plate((hood_end, roof, -high), (hood_end, roof, high), (-1.95, roof - .005, .10), (-1.95, roof - .005, -.10), "fixed rear glazing", "paint", only=only)
        m.at("doorAnimModel")

    clear = {"gustav": ("g6late", "g14", "g14u4"), "late": None, "kurfuerst": None}.get(family, ())
    framed = tuple(v for v in FAMILIES[family] if clear is not None and v not in clear)
    if family == "trainer":
        hood(-.60, hood_end, "square")
        m.at("bodyModel")
        stations = [(hood_end, sill, low, mid, high), (-1.58, sill, .372, .350, .205), (-1.72, sill, .375, .400, .225), (-2.28, sill, .365, .395, .215), (-2.45, sill, .345, .330, .15), (-2.78, .80, .20, .13, .06)]
        for (x0, y0, l0, c0, h0), (x1, y1, l1, c1, h1) in zip(stations, stations[1:]):
            last = x1 < -2.5
            kind = "trainer" if not last else "paint"
            s0, s1, t1 = y0 + (roof - y0) * .5, y1 + (roof - y1) * .5, roof - .035 * last
            for s in SIDES:
                plate((x0, y0, s * l0), (x1, y1, s * l1), (x1, s1, s * c1), (x0, s0, s * c0), "hood of the instructor", "paint" if last else "glass", kind=kind)
                plate((x0, s0, s * c0), (x1, s1, s * c1), (x1, t1, s * h1), (x0, roof, s * h0), "hood of the instructor", "paint" if last else "glass", kind=kind)
            plate((x0, roof, -h0), (x0, roof, h0), (x1, t1, h1), (x1, t1, -h1), "hood of the instructor", "paint" if last else "glass", kind=kind)
        return plate, (low, mid, high, shoulder, roof)
    if clear is None or clear:
        hood(-.60, -1.935, "erla", clear or None)
    if framed:
        every = framed if clear else None
        square = {"emil": ("e4", "e6", "e7", "e9"), "jumo": ()}.get(family)
        if square is None:
            hood(-.60, hood_end, "square", every)
        else:
            if square:
                hood(-.60, hood_end, "square", square)
            hood(-.60, hood_end, "rounded", tuple(v for v in framed if v not in square) if square else None)
        back(every)
    return plate, (low, mid, high, shoulder, roof)


def interior(m, x=0., floor=-.22, early=False):
    """Seat, stick, instruments and gun sight of a cockpit whose panel stands at -0.62 + x."""
    m.at("bodyModel")
    m.box(-1.36 + x, -.62 + x, floor - .02, floor + .01, -.30, .30, "interior", "cockpit floor")
    m.box(-1.24 + x, -.90 + x, floor + .03, floor + .07, -.19, .19, "seat", "seat")
    for s in SIDES:
        m.box(-1.24 + x, -.92 + x, floor + .07, floor + .17, s * .19 - .012, s * .19 + .012, "seat", "seat")
    m.side([(-1.25 + x, floor + .05), (-1.21 + x, floor + .05), (-1.29 + x, floor + .46), (-1.33 + x, floor + .46)], -.19, .19, "seat", "seat back")
    m.rod((-.80 + x, floor, 0), (-.83 + x, floor + .30, 0), .03, "dark", "stick")
    m.box(-.85 + x, -.81 + x, floor + .30, floor + .42, -.022, .022, "dark", "stick")
    m.box(-.64 + x, -.605 + x, floor + .16, (.47 if early else .54), -.33, .33, "panel", "instrument panel")
    m.box(-.66 + x, -.58 + x, (.53 if early else .60), (.62 if early else .695), .02, .09, "dark", "gun sight")
    for s in SIDES:
        m.box(-.68 + x, -.62 + x, floor + .03, floor + .12, s * .13 - .05, s * .13 + .05, "metal", "rudder pedals")
    m.box(-1.20 + x, -.75 + x, .04, .16, -.385, -.335, "interior", "throttle quadrant")
    m.rod((-.90 + x, .14, -.35), (-.86 + x, .24, -.35), .025, "dark", "throttle")


# ------------------------------------------------------------------ tail
def tail(m, early, family):
    m.at("tailModel")
    tall = {"kurfuerst": None, "late": None, "gustav": ("g6late", "g14", "g14u4")}.get(family, ())
    low = None if not tall and tall is not None else tuple(v for v in FAMILIES[family] if v not in (tall or ()))

    def fin(levels, hinge, only=None):
        """levels: height, leading edge, half thickness"""
        for (y0, x0, t0), (y1, x1, t1) in zip(levels, levels[1:]):
            k0, k1 = (x + .28 * (hinge - x) for x in (x0, x1))
            last = y1 == levels[-1][0]
            lid = () if last else ("bottom",)
            m.hexa([(x0, y0, -.008), (x0, y0, .008), (x1, y1, .008), (x1, y1, -.008)], [(k0, y0, -t0), (k0, y0, t0), (k1, y1, t1), (k1, y1, -t1)], "paint", "fin",
                   hide=("back", "top", *lid), flat="w" if not last else "", only=only)
            m.hexa([(k0, y0, -t0), (k0, y0, t0), (k1, y1, t1), (k1, y1, -t1)], [(hinge, y0, -t0 * .7), (hinge, y0, t0 * .7), (hinge, y1, t1 * .7), (hinge, y1, -t1 * .7)], "paint", "fin",
                   hide=("front", "top", *lid), flat="w" if not last else "", only=only)

    def rudder(levels, hinge, only=None):
        """levels: height, trailing edge, half thickness at the hinge"""
        for (y0, x0, t0), (y1, x1, t1) in zip(levels, levels[1:]):
            k0, k1 = (hinge + .55 * (x - hinge) for x in (x0, x1))
            first, last = y0 == levels[0][0], y1 == levels[-1][0]
            lid = (() if first else ("top",)) + (() if last else ("bottom",))
            flat = "w" if len(lid) == 2 else ""
            m.hexa([(hinge, y0, -t0), (hinge, y0, t0), (hinge, y1, t1), (hinge, y1, -t1)], [(k0, y0, -t0 * .62), (k0, y0, t0 * .62), (k1, y1, t1 * .62), (k1, y1, -t1 * .62)],
                   "paint", "rudder", hide=("back", *lid), flat=flat, only=only)
            m.hexa([(k0, y0, -t0 * .62), (k0, y0, t0 * .62), (k1, y1, t1 * .62), (k1, y1, -t1 * .62)], [(x0, y0, -.008), (x0, y0, .008), (x1, y1, .008), (x1, y1, -.008)],
                   "paint", "rudder", hide=("front", *lid), flat=flat, only=only)

    if early:
        hinge = -5.60
        fin([(.56, -4.42, .06), (.72, -4.72, .062), (.95, -4.92, .054), (1.15, -5.06, .044), (1.34, -5.19, .03)], hinge)
        fin([(1.34, -5.19, .03), (1.46, -5.28, .014)], -5.42)
        m.at("yawFlapModel", (hinge, .8, 0))
        rudder([(.21, -5.63, .034), (.36, -6.17, .044), (.52, -6.245, .046), (.80, -6.20, .043), (1.05, -6.115, .036), (1.22, -6.015, .030), (1.34, -5.90, .024)], hinge)
        m.hexa([(-5.43, 1.345, -.014), (-5.43, 1.345, .014), (-5.43, 1.455, .012), (-5.43, 1.455, -.012)], [(-5.90, 1.34, -.01), (-5.90, 1.34, .01), (-5.72, 1.45, .01), (-5.72, 1.45, -.01)],
               "paint", "horn balance of the rudder")
    else:
        hinge = -5.70
        if low is None or low:
            fin([(.60, -4.50, .06), (.80, -4.78, .062), (1.00, -4.915, .056), (1.22, -5.055, .046), (1.42, -5.19, .032)], hinge, low)
            fin([(1.42, -5.19, .032), (1.57, -5.30, .014)], -5.42, low)
            m.at("yawFlapModel", (hinge, .9, 0))
            rudder([(.33, -5.73, .034), (.48, -6.24, .042), (.60, -6.268, .045), (.85, -6.225, .043), (1.10, -6.12, .038), (1.30, -6.02, .031), (1.42, -5.94, .024)], hinge, low)
            m.hexa([(-5.43, 1.425, -.014), (-5.43, 1.425, .014), (-5.43, 1.58, .012), (-5.43, 1.58, -.012)],
                   [(-5.94, 1.42, -.01), (-5.94, 1.42, .01), (-5.74, 1.565, .01), (-5.74, 1.565, -.01)], "paint", "horn balance of the rudder", only=low)
        if tall is None or tall:
            m.at("tailModel")
            fin([(.60, -4.50, .06), (.80, -4.78, .062), (1.00, -4.915, .056), (1.25, -5.07, .048), (1.50, -5.23, .040), (1.64, -5.33, .032), (1.72, -5.46, .016)], hinge, tall)
            m.at("yawFlapModel", (hinge, .9, 0))
            rudder([(.33, -5.73, .034), (.48, -6.315, .042), (.60, -6.335, .045), (.90, -6.30, .043), (1.20, -6.19, .038), (1.45, -6.085, .032), (1.62, -5.95, .024), (1.72, -5.78, .014)], hinge, tall)

    # tailplane: stations z, leading edge, trailing edge, half thickness
    m.at("tailModel")
    y, hinge = (.75, -5.58) if early else (.87, -5.62)
    span = [(.04, -4.93, .046), (.50, -4.985, .044), (.95, -5.05, .037), (1.28, -5.115, .029), (1.42, -5.20, .019), (1.49, -5.32, .007)]
    rear = [(.06, -5.66), (.27, -5.885), (.75, -5.872), (1.10, -5.835), (1.32, -5.775), (1.44, -5.68), (1.49, -5.60)]
    if not early:
        rear = [(z, x - .03 * (z > .1)) for z, x in rear]
    for s in SIDES:
        m.at("tailModel")
        for (z0, x0, t0), (z1, x1, t1) in zip(span, span[1:]):
            k0, k1 = (x + .22 * (hinge - x) for x in (x0, x1))
            tip = ("back",) if z1 == 1.49 else ()
            m.wing(((x0, y + .006, y - .006), (k0, y + t0, y - t0), s * z0), ((x1, y + .006, y - .006), (k1, y + t1, y - t1), s * z1), "paint", "tailplane", hide=("left",), ends=tip)
            m.wing(((k0, y + t0, y - t0), (hinge, y + t0 * .62, y - t0 * .62), s * z0), ((k1, y + t1, y - t1), (hinge, y + t1 * .62, y - t1 * .62), s * z1), "paint", "tailplane",
                   hide=("right",), ends=tip)
        m.at("pitchFlapRightModel" if s > 0 else "pitchFlapLeftModel", (hinge, y, s * .7))
        for i, ((z0, x0), (z1, x1)) in enumerate(zip(rear, rear[1:])):
            t0, t1 = (np.interp(z, [q[0] for q in span], [q[2] * .6 for q in span]) for z in (z0, z1))
            m.wing(((hinge, y + t0, y - t0), (x0, y + .006, y - .006), s * z0), ((hinge, y + t1, y - t1), (x1, y + .006, y - .006), s * z1), "paint", "elevator",
                   ends=("front",) * (i == 0) + ("back",) * (i == len(rear) - 2))
        m.at("tailModel")
        if early or family == "high":
            m.rod((-5.18, .13 if early else .24, s * .12), (-5.42, y - .03, s * .68), .03, "paint", "strut of the tailplane", h=.055)


# ------------------------------------------------------------------ wings
CHORD = (0, .03, .10, .26, .46, .66)  # shares of the chord in front of the hinge line


class Airfoil:
    """Wing between two stations. early: with square tips and flat underside; panel: width of a parallel inner piece."""

    def __init__(self, early, panel=0.):
        self.early, self.panel = early, panel
        if early:
            self.root = .62, .65, -1.51, -.395, -.465, (0, .080, .140, .187, .168, .085), (0, -.055, -.095, -.135, -.130, -.090)
            self.tip = 4.70, .33, -.76, .020, -.010, (0, .030, .052, .072, .066, .040), (0, -.022, -.034, -.050, -.050, -.032)
        else:
            self.root = .62, .62, -1.54, -.335, -.480, (0, .090, .160, .218, .212, .135), (0, -.055, -.080, -.110, -.090, -.060)
            self.tip = 4.30, .355, -.84, .055, .025, (0, .032, .058, .082, .078, .045), (0, -.025, -.043, -.062, -.056, -.034)

    def station(self, z):
        """Leading and trailing edge and the columns (x, top, bottom) at the distance z from the middle."""
        inner = max(.62, z - self.panel) if z > .62 else z
        t = (inner - self.root[0]) / (self.tip[0] - self.root[0])
        lead, trail, ly, ty = (self.root[i] + t * (self.tip[i] - self.root[i]) for i in (1, 2, 3, 4))
        if self.panel and z > .62:
            rise = min(z - .62, self.panel) * .11
            ly, ty = ly + rise, ty + rise
        columns = []
        for i, c in enumerate(CHORD):
            up, down = (self.root[k][i] + t * (self.tip[k][i] - self.root[k][i]) for k in (5, 6))
            y = ly + c * (ty - ly)
            columns.append((lead + c * (trail - lead), y + max(up, .012), y + min(down, -.012)))
        columns.append((trail, ty + .007, ty - .007))
        return columns


def wings(m, early, family):
    air = Airfoil(early, 1.0 if family == "high" else 0.)
    shift = air.panel
    bays = [.36, .62] + ([1.62] if shift else []) + [1.46 + shift, 2.30 + shift, 3.14 + shift, 4.00 + shift, 4.70 + shift] if early else \
        [.36, .62] + ([1.62] if shift else []) + [1.46 + shift, 2.15 + shift, 2.84 + shift, 3.60 + shift, 4.30 + shift]
    for s in SIDES:
        side = "right" if s > 0 else "left"
        m.at(f"{side}WingModel")
        for n, (z0, z1) in enumerate(zip(bays, bays[1:])):
            a, b = air.station(z0), air.station(z1)
            for i in range(len(CHORD) - 1):
                m.wing((a[i], a[i + 1], s * z0), (b[i], b[i + 1], s * z1), "paint", "wing", ends=("front",) * (n == 0), hide=("right",) * (i > 0) + ("left",) * (i < len(CHORD) - 2))
        a = air.station(.36)
        b = air.station(.62)
        m.wing((a[5], a[6], s * .36), (b[5], b[6], s * .62), "paint", "wing root", ends=("front",), hide=("right",))
        # fillet behind the wing, ending on the side of the hull
        y = a[6][1]
        m.hexa([(-1.50, y - .025, s * .30), (-1.50, y - .025, s * .60), (-1.50, y + .012, s * .60), (-1.50, y + .18, s * .36)],
               [(-1.98, -.27, s * .30), (-1.98, -.27, s * .36), (-1.98, -.24, s * .375), (-1.98, -.10, s * .36)], "paint", "fillet of the wing root", hide=("front",))
        tip(m, air, early, s, bays[-1], shift)
        # landing flaps and ailerons behind the hinge line
        aileron = (3.14 + shift, 4.70 + shift) if early else (2.84 + shift, 4.30 + shift)
        for name, z0, z1, parts, note in ((f"{side}AnimWingFlapModel", .62, aileron[0], 3, "landing flap"), (f"pitchFlap{side.capitalize()}WingModel", *aileron, 2, "aileron")):
            c = air.station((z0 + z1) / 2)
            m.at(name, (c[5][0], (c[5][1] + c[5][2]) / 2, s * (z0 + z1) / 2))
            cuts = np.linspace(z0 + .008, z1 - .008, parts + 1) if note == "aileron" else [z0 + .008, 1.46 + shift * (family == "high"), 2.1 + shift, z1 - .008]
            for z2, z3 in zip(cuts, cuts[1:]):
                a, b = air.station(z2), air.station(z3)
                m.wing((a[5], a[6], s * z2), (b[5], b[6], s * z3), "paint", note, ends=("front",) * int(z2 == cuts[0]) + ("back",) * int(z3 == cuts[-1]))
        m.at(f"{side}WingModel")
        m.rod((air.station(aileron[1] - .25)[3][0] - .1, air.station(aileron[1] - .25)[3][2] + .01, s * (aileron[1] - .25)),
              (air.station(aileron[1] - .25)[3][0] - .1, air.station(aileron[1] - .25)[3][2] - .12, s * (aileron[1] - .25)), .018, "metal", "mass balance of the aileron")
    return air


def tip(m, air, early, s, z, shift):
    base = air.station(z)
    if early:
        outline = [(4.84, .300, -.735, .8), (4.92, .215, -.62, .35)]
    else:
        outline = [(4.50, .300, -.690, .82), (4.70, .195, -.530, .55), (4.84, .030, -.350, .30), (4.90, -.07, -.22, .12)]
    middle = lambda p: (p[1] + p[2]) / 2  # noqa: E731
    rise = .1125 if not early else .11
    columns, before = [base[0], base[2], base[4], base[6]], z
    for n, (z1, lead, trail, thick) in enumerate(outline):
        z1 += shift
        new = []
        for c, p in zip((0, .12, .55, 1), (base[0], base[2], base[4], base[6])):
            y = middle(p) + (z1 - z) * rise * (.9 if early else 1)
            half = max((p[1] - p[2]) / 2 * thick, .007)
            new.append((lead + c * (trail - lead), y + half, y - half))
        for i in range(3):
            m.wing((columns[i], columns[i + 1], s * before), (new[i], new[i + 1], s * z1), "paint", "wing tip", ends=("back",) * (n == len(outline) - 1), hide=("right",) * (i > 0) + ("left",) * (i < 2))
        columns, before = new, z1


def belly(z, air, c):
    """Height of the underside of the wing at the distance z and the share c of the chord."""
    q = air.station(z)
    x = [p[0] for p in q][::-1]
    want = q[0][0] + c * (q[-1][0] - q[0][0])
    return want, float(np.interp(want, x, [p[2] for p in q][::-1])), float(np.interp(want, x, [p[1] for p in q][::-1]))


def under(x, z, air):
    q = air.station(z)
    return float(np.interp(x, [p[0] for p in q][::-1], [p[2] for p in q][::-1]))


def over(x, z, air):
    q = air.station(z)
    return float(np.interp(x, [p[0] for p in q][::-1], [p[1] for p in q][::-1]))


def radiators(m, air, family):
    """Coolant radiators under the wings. The Jumo engine has one chin radiator and a small oil cooler under the left wing."""
    def duct(s, x0, x1, z0, z1, drop, note, front=.16, back=.3):
        m.at("rightWingModel" if s > 0 else "leftWingModel")
        lead, trail = x1 - front, x0 + back

        def quad(x, d):
            return [(x, under(x, z0, air) - d, s * z0), (x, under(x, z1, air) - d, s * z1), (x, under(x, z1, air) + .03, s * z1), (x, under(x, z0, air) + .03, s * z0)]
        m.hexa(quad(x1, drop * .86), quad(lead, drop), "paint", note, hide=("back", "bottom"), intake=True)
        m.hexa(quad(lead, drop), quad(trail, drop), "paint", note, hide=("front", "back", "bottom"))
        m.hexa(quad(trail, drop), quad(x0, drop * .72), "paint", note, hide=("front", "bottom"), intake=True)

    if family == "jumo":
        duct(-1, -.05, .30, 1.00, 1.19, .13, "oil cooler", .06, .08)
    elif family == "emil":
        for s in SIDES:
            duct(s, -1.02, -.42, .60, 1.24, .17, "coolant radiator")
    else:
        for s in SIDES:
            duct(s, -1.10, -.47, .60, 1.45 if family != "high" else 1.45, .10, "coolant radiator")


def nose_fittings(m, family):
    """Oil cooler, supercharger intake, exhausts, guns and their fairings."""
    m.at("noseModel")
    early = is_early(family)
    if family == "emil":
        m.hexa([(1.42, -.50, -.20), (1.42, -.50, .20), (1.42, -.46, .22), (1.42, -.46, -.22)], [(1.28, -.615, -.235), (1.28, -.615, .235), (1.28, -.47, .27), (1.28, -.47, -.27)],
               "paint", "oil cooler", intake=True, hide=("back", "bottom"))
        m.hexa([(1.28, -.615, -.235), (1.28, -.615, .235), (1.28, -.47, .27), (1.28, -.47, -.27)], [(.92, -.62, -.235), (.92, -.62, .235), (.92, -.50, .27), (.92, -.50, -.27)],
               "paint", "oil cooler", hide=("front", "back", "bottom"))
        m.hexa([(.92, -.62, -.235), (.92, -.62, .235), (.92, -.50, .27), (.92, -.50, -.27)], [(.62, -.575, -.20), (.62, -.575, .20), (.62, -.53, .22), (.62, -.53, -.22)],
               "paint", "oil cooler", hide=("front", "bottom"), intake=True)
        # supercharger intake on the left
        m.hexa([(1.18, .03, -.42), (1.18, .03, -.52), (1.18, .17, -.52), (1.18, .17, -.41)], [(.98, .03, -.42), (.98, .03, -.52), (.98, .17, -.52), (.98, .17, -.41)], "paint", "supercharger intake",
               intake=True, hide=("back",))
        m.hexa([(.98, .03, -.42), (.98, .03, -.52), (.98, .17, -.52), (.98, .17, -.41)], [(.72, .07, -.42), (.72, .07, -.445), (.72, .13, -.445), (.72, .13, -.41)], "paint", "supercharger intake", hide=("front",))
    elif not early:
        deep = .075 if family in ("late", "kurfuerst") else 0
        half = .235
        m.hexa([(1.42, -.43 - deep * .6, -.19), (1.42, -.43 - deep * .6, .19), (1.42, -.39 - deep * .5, .21), (1.42, -.39 - deep * .5, -.21)],
               [(1.30, -.52 - deep, -half), (1.30, -.52 - deep, half), (1.30, -.40, half + .03), (1.30, -.40, -half - .03)], "paint", "oil cooler", intake=True, hide=("back", "bottom"))
        m.hexa([(1.30, -.52 - deep, -half), (1.30, -.52 - deep, half), (1.30, -.40, half + .03), (1.30, -.40, -half - .03)],
               [(.92, -.545 - deep, -half), (.92, -.545 - deep, half), (.92, -.43, half + .03), (.92, -.43, -half - .03)], "paint", "oil cooler", hide=("front", "back", "bottom"))
        m.hexa([(.92, -.545 - deep, -half), (.92, -.545 - deep, half), (.92, -.43, half + .03), (.92, -.43, -half - .03)],
               [(.66, -.505 - deep * .5, -.21), (.66, -.505 - deep * .5, .21), (.66, -.46, .23), (.66, -.46, -.23)], "paint", "oil cooler", hide=("front", "bottom"), intake=True)
        # round supercharger intake on the left, on a stalk that runs into the cowling
        r, z = (.105, -.655) if family in ("late", "kurfuerst") else (.088, -.60)
        m.round([((1.07, .13, z), r * .92), ((.96, .13, z), r), ((.74, .13, z + .05), r * .98)], 8, "paint", "supercharger intake", caps=(True, False), intake=True)
        m.hexa([(.98, .05, z), (.98, .05, -.40), (.98, .21, -.40), (.98, .21, z)], [(.50, .07, -.47), (.50, .07, -.40), (.50, .19, -.40), (.50, .19, -.47)], "paint", "supercharger intake")
    # exhausts
    if family == "jumo":
        for s in SIDES:
            for i in range(6):
                x = 1.02 + i * .152
                w = np.interp(x, (1.0, 1.44, 1.8, 2.0), (.424, .402, .38, .35))
                m.rod((x, -.085, s * (w - .03)), (x - .045, -.085, s * (w + .035)), .07, "exhaust", "exhaust stubs", h=.055)
    else:
        lo, hi, y = (.78, 1.95, -.10) if family == "emil" else (.80, 1.95, -.085)
        for s in SIDES:
            for i in range(6):
                x = lo + (hi - lo) * (i + .7) / 6
                w = np.interp(x, (.8, 1.5, 1.8, 2.0), (.428, .402, .385, .35) if family == "emil" else (.452, .433, .42, .41))
                m.hexa([(x + .035, y - .04, s * (w - .04)), (x + .035, y - .04, s * (w + .012)), (x + .035, y + .04, s * (w + .012)), (x + .035, y + .04, s * (w - .04))],
                       [(x - .085, y - .045, s * (w - .01)), (x - .085, y - .045, s * (w + .062)), (x - .085, y + .03, s * (w + .062)), (x - .085, y + .03, s * (w - .01))], "exhaust", "exhaust stubs")
    # guns on the engine, with the troughs painted on the cowling
    heavy = family not in ("jumo", "emil", "fritz")
    top = {"jumo": .515, "emil": .50}.get(family, .555)
    for s in SIDES:
        z = s * (.155 if early else .19)
        m.rod((.80, top + .02, z), (1.34, top - .012, z), .034 if heavy else .028, "gun", "muzzles of the guns on the engine")
    if heavy and family not in ("late", "kurfuerst"):
        # bulges over the breeches of the MG 131
        for s in SIDES:
            rings = [(.64, .02, .10), (.56, .065, .135), (.30, .085, .15), (.08, .065, .135), (-.02, .015, .09)]
            for (x0, h0, w0), (x1, h1, w1) in zip(rings, rings[1:]):
                def quad(x, h, w):
                    c, n = np.array((x, .525, s * .315)), np.array((0, .62, s * .785))
                    t = np.array((0, .785, -s * .62))
                    return [c - t * w - n * .03, c + t * w - n * .03, c + t * w * .62 + n * h, c - t * w * .62 + n * h]
                m.hexa(quad(x0, h0, w0), quad(x1, h1, w1), "paint", "bulge over the breech of the MG 131", hide=("top", *(("front",) if x0 < .64 else ()), *(("back",) if x1 > 0 else ())))


def propeller(m, family):
    early = is_early(family)
    hub = .0 if family in ("jumo", "late", "kurfuerst") else .025 if family == "emil" else .078
    radius = 1.55 if early else 1.50
    x = 2.36 if not early else 2.30
    blades = 2 if family == "jumo" else 3
    m.propeller((x, hub, 0), blades)
    if family == "jumo":
        shape = [(2.13, .290), (2.22, .275), (2.34, .215), (2.46, .145), (2.52, .11)]
        sections = [(.20, .055, .050, 48), (.42, .085, .045, 42), (.80, .105, .032, 30), (1.20, .090, .022, 22), (1.46, .060, .014, 18), (1.53, .025, .008, 17)]
    elif family == "emil":
        shape = [(2.05, .335), (2.20, .315), (2.36, .260), (2.48, .195), (2.545, .145)]
        sections = [(.26, .050, .050, 58), (.46, .085, .045, 50), (.85, .110, .030, 36), (1.20, .100, .020, 27), (1.46, .070, .013, 22), (1.55, .030, .008, 20)]
    else:
        wide = 1.18 if family in ("late", "kurfuerst") else 1.
        shape = [(2.203, .378), (2.38, .360), (2.54, .300), (2.68, .205), (2.77, .11)]
        sections = [(.28, .060, .055, 60), (.46, .100 * wide, .048, 52), (.82, .135 * wide, .032, 38), (1.15, .125 * wide, .021, 29), (1.40, .090 * wide, .013, 23), (1.50, .040, .008, 21)]
    m.round([((a, hub, 0), r) for a, r in shape], 12, "spinner", "spinner", caps=(False, True))
    if family not in ("jumo",):
        m.round([((shape[-1][0], hub, 0), .09 if family == "emil" else .034), ((shape[-1][0] + .008, hub, 0), .09 if family == "emil" else .034)], 6, "dark", "muzzle in the spinner", caps=(False, True))

    def quad(r, c, t, angle):
        """Across a blade at the radius r: half chord, half thickness, pitch. The right edge leads, since the propeller turns to the right."""
        a = np.radians(angle)
        along, across = np.array((np.sin(a), 0, np.cos(a))), np.array((np.cos(a), 0, -np.sin(a)))
        o = np.array((x, hub + r, 0))
        return [o - along * c - across * t * .5, o + along * c - across * t * .5, o + along * c + across * t * .5, o - along * c + across * t * .5]
    for (r0, c0, t0, a0), (r1, c1, t1, a1) in zip(sections, sections[1:]):
        m.hexa(quad(r0, c0, t0, a0), quad(r1, c1, t1, a1), "blade", "blade", hide=("front", *(("back",) if r1 < radius else ())), blade=True)


def gear(m, family):
    """Legs swing outwards into the wings. Parts are built with the gear down; GEAR holds the rotation of the retracted state."""
    early = is_early(family)
    big = family not in ("jumo", "emil", "fritz")
    r, half = (.33, .085) if big or family == "fritz" else (.325, .078)
    shift = .95 if family == "high" else 0  # the H has its legs at the ends of the inner panel
    pivot = np.array((.36, -.42 if early else -.37, .56 + shift))
    axle = np.array((.70, GROUND + r, 1.0 + shift))
    for s in SIDES:
        flip = np.array((1, 1, s))
        side = "right" if s > 0 else "left"
        m.at(f"{side}AnimWingWheelModel", pivot * flip)
        c = axle * flip
        d = np.array((0, -np.sin(CAMBER), -s * np.cos(CAMBER)))  # the inner side of the wheel, whose foot stands further out than its top
        up = np.array((0, np.cos(CAMBER), -s * np.sin(CAMBER)))
        a, b = pivot * flip, c + d * (half + .015)
        knee = a + (b - a) * .58
        m.round([(a + (a - b) * .02, .045), (knee, .043)], 6, "gear", "leg")
        m.round([(knee, .030), (b, .030)], 6, "metal", "piston of the leg")
        m.rod(knee + (-.05, .04, 0), b + (-.06, .03, 0), .02, "gear", "scissors of the leg")
        m.rod(b, c, .05, "metal", "axle")
        m.round([(c - d * half, r * .80), (c - d * half * .55, r), (c + d * half * .55, r), (c + d * half, r * .80)], 12, "tyre", "tyre", caps=(True, True))
        m.round([(c - d * (half + .012), r * .52), (c + d * (half + .012), r * .52)], 8, "hub", "hub", caps=(True, True))
        # cover of the leg and of half of the wheel: on the inner side, which looks down when the leg has swung outwards
        u, face = np.array((.17, 0, 0)), d * (half + .055)
        top, mid, low = a + d * .06 + (0, -.03, 0), c + (-.07, 0, 0) + up * .44 + face, c + (-.01, 0, 0) + up * .06 + face
        for (k0, u0), (k1, u1) in (((mid, u), (top, u * .75)), ((low, u * 1.25), (mid, u))):
            m.hexa([k0 - u0, k0 + u0, k1 + u1, k1 - u1], [q + d * .015 for q in (k0 - u0, k0 + u0, k1 + u1, k1 - u1)], "paint", "door of the leg")
        if family == "kurfuerst":
            # hangs at the outer end of the well; the closed one is painted on the wing, and the game hides this one with the gear up
            m.at(f"{side}WingWheelModel")
            air = Airfoil(False)
            z = 1.90
            q = [[(x, under(x, z, air) - .30, s * (z + .05) - .008), (x, under(x, z, air) - .30, s * (z + .05) + .008), (x, under(x, z, air) + .01, s * z + .008), (x, under(x, z, air) + .01, s * z - .008)]
                 for x in (-.22, .34)]
            m.hexa(*q, "paint", "outer wheel door")
    # tail wheel
    m.at("tailAnimWheelModel", (-5.00, .12 if early else .20, 0))
    long = family == "kurfuerst" or family == "late"
    wheel = np.array((-5.22, -.135, 0)) if early else np.array((-5.25, -.20 if long else -.08, 0))
    top = np.array((-4.98, .10 if early else .18, 0))
    for s in SIDES:
        m.rod(wheel + (0, 0, s * .062), wheel + (.05, .17, s * .05), .022, "gear", "fork of the tail wheel")
    m.rod(wheel + (.05, .17, 0), top, .05, "gear", "leg of the tail wheel")
    m.round([(wheel + (0, 0, -.045), .135), (wheel + (0, 0, .045), .135)], 10, "tyre", "tail wheel", caps=(True, True))
    m.round([(wheel + (0, 0, -.052), .065), (wheel + (0, 0, .052), .065)], 6, "hub", "tail wheel", caps=(True, True))


def retraction(m, family):
    """Rotation X, Y, Z and shift (units, frame of the game) of the left leg that lay it into the wing, for WingWheelRotation2 and WingWheelPosition2.

    The well is paint on the closed wing, so the lower face of the wheel ends just below the skin."""
    pivot = m.points["leftAnimWingWheelModel"] / 16
    shift = .95 if family == "high" else 0
    air = Airfoil(is_early(family), 1.0 if family == "high" else 0.)
    half = .078 if family in ("jumo", "emil") else .085
    z = 1.58 + shift
    axle = np.array((.70, GROUND + (.325 if family in ("jumo", "emil") else .33), -1.0 - shift))
    goal = np.array((.08, under(.08, z, air) + half - .012, -z))
    slope = (under(.08, z + .2, air) - under(.08, z - .2, air)) / .4
    T = np.array((-1, 1, -1.))

    def frame(out, along):
        along = along - out * (along @ out)
        along = along / np.linalg.norm(along)
        return np.stack([out, along, np.cross(out, along)], 1)
    old = frame(np.array((0, np.sin(CAMBER), -np.cos(CAMBER))) * T, (axle - pivot) * T)
    new = frame(np.array((0, 1, slope)) / np.hypot(1, slope) * T, (goal - pivot) * T)
    R = new @ old.T
    angles = np.degrees([np.arctan2(-R[1, 2], R[2, 2]), np.arcsin(R[0, 2]), np.arctan2(-R[0, 1], R[0, 0])])
    return angles.round(1), (((goal - pivot) * T - R @ ((axle - pivot) * T)) * 16).round(2)


def aerials(m, family):
    m.at("bodyModel")
    early = is_early(family)
    if early:
        m.hexa([(-1.68, .80, -.014), (-1.68, .80, .014), (-1.72, 1.46, .008), (-1.72, 1.46, -.008)], [(-1.80, .80, -.014), (-1.80, .80, .014), (-1.76, 1.46, .008), (-1.76, 1.46, -.008)],
               "paint", "aerial mast")
        m.rod((-1.74, 1.44, 0), (-5.28, 1.47, 0), .012, "wire", "aerial wire")
    elif family == "kurfuerst" or family == "late":
        m.rod((-2.00, .90, 0), (-5.40, 1.70, 0), .012, "wire", "aerial wire")
    else:
        back = -.95 if family == "trainer" else 0  # behind the second cockpit
        start = len(m.sections["bodyModel"])
        m.hexa([(-1.70, .895, -.014), (-1.70, .895, .014), (-1.73, 1.20, .008), (-1.73, 1.20, -.008)], [(-1.81, .895, -.014), (-1.81, .895, .014), (-1.77, 1.20, .008), (-1.77, 1.20, -.008)],
               "paint", "aerial mast")
        for p in m.sections["bodyModel"][start:]:
            p.P = p.P + (back * 16, 0, 0)
        m.rod((-1.75 + back, 1.19, 0), (-5.32, 1.56, 0), .012, "wire", "aerial wire")


def wing_guns(m, air, family):
    """MG 17 of the C, D and E-1, MG FF with the bulge over its drum on the E-3, E-4, E-6, E-7."""
    light = {"jumo": ("c1", "d1"), "emil": ("e1", "e8")}[family]
    for s in SIDES:
        m.at("rightWingModel" if s > 0 else "leftWingModel")
        x, y = air.station(2.31)[0][0], (air.station(2.31)[0][1] + air.station(2.31)[0][2]) / 2
        m.rod((x - .05, y, s * 2.31), (x + .03, y, s * 2.31), .034, "gun", "MG 17 in the wing", only=light)
        if family == "emil":
            guns = ("e3", "e4", "e7")
            m.round([((x - .05, y, s * 2.31), .028), ((x + .30, y, s * 2.31), .022)], 6, "gun", "MG FF in the wing", caps=(False, True), only=guns)
            for (x0, h0, w0), (x1, h1, w1) in zip([(.02, .01, .10), (-.12, .055, .17), (-.40, .055, .17)], [(-.12, .055, .17), (-.40, .055, .17), (-.58, .01, .10)]):
                q = [[(x, under(x, 2.16, air) - h, s * 2.16 - w * .7), (x, under(x, 2.16, air) - h, s * 2.16 + w * .7), (x, under(x, 2.16, air) + .03, s * 2.16 + w),
                      (x, under(x, 2.16, air) + .03, s * 2.16 - w)] for x, h, w in ((x0, h0, w0), (x1, h1, w1))]
                m.hexa(*q, "paint", "bulge over the drum of the MG FF", hide=("bottom", *(("front",) if x0 < 0 else ()), *(("back",) if x1 > -.5 else ())), only=guns)


def wheel_bulges(m, air, family):
    """Blisters on the wings over the larger wheels: short on the G-4 to G-14, long and rectangular on the G-10 and K."""
    only = ("g3", "g4") if family == "fritz" else None
    shift = .95 if family == "high" else 0
    wide = {"late": ("g10", "g10u4"), "kurfuerst": None}.get(family, ())
    small = tuple(v for v in FAMILIES[family] if v not in (wide or ())) if wide is not None else ()
    for s in SIDES:
        m.at("rightWingModel" if s > 0 else "leftWingModel")

        def bump(stations, z, note, states):
            for (x0, h0, w0), (x1, h1, w1) in zip(stations, stations[1:]):
                q = [[(x, over(x, z - w, air) - .02, s * (z - w)), (x, over(x, z + w, air) - .02, s * (z + w)), (x, over(x, z + w * .7, air) + h, s * (z + w * .7)),
                      (x, over(x, z - w * .7, air) + h, s * (z - w * .7))] for x, h, w in ((x0, h0, w0), (x1, h1, w1))]
                m.hexa(*q, "paint", note, hide=("top", *(("front",) if (x0, h0, w0) != stations[0] else ()), *(("back",) if (x1, h1, w1) != stations[-1] else ())), only=states)
        if small:
            bump([(.36, .004, .10), (.22, .038, .15), (-.02, .04, .15), (-.30, .004, .05)], 1.48 + shift, "blister over the wheel", only if only else small if family == "late" else None)
        if wide is None or wide:
            bump([(.44, .004, .27), (.30, .05, .29), (-.45, .05, .29), (-.62, .004, .27)], 1.68, "long blister over the wheel", wide)


# ------------------------------------------------------------------ attachments
def attachments(m, family):
    """Field conversion sets and other fittings. Those of one airframe are the same in every family and lie at the same place of the texture."""
    early = is_early(family)
    air = Airfoil(early, 0.)
    low = -.585 if early else -.50
    if family == "jumo":
        return []
    names = []

    def start(name):
        m.attachment(name, {name: "bodyModel"})
        m.at(name)
        names.append(name)

    start("bombrack")  # ETC 500 under the fuselage
    m.side([(-.78, low - .10), (-.02, low - .10), (.16, low + .04), (-.95, low + .04)], -.10, .10, "paint", "ETC 500")
    for x in (-.62, -.10):
        for s in SIDES:
            m.rod((x, low - .08, s * .08), (x, low - .15, s * .16), .03, "metal", "sway braces of the rack")
    m.box(-.50, -.26, low - .125, low - .10, -.03, .03, "metal", "hook of the rack")

    start("bombrack50")  # ETC 50 for four bombs
    m.side([(-1.27, low - .11), (.36, low - .11), (.50, low + .04), (-1.42, low + .04)], -.20, .20, "paint", "ETC 50")
    for x in (.10, -1.02):  # bombs of 1.09 m one behind the other
        for s in SIDES:
            m.box(x - .16, x + .12, low - .14, low - .11, s * .135 - .02, s * .135 + .02, "metal", "hooks of the rack")

    start("droptank")  # 300 l
    y = low - .40
    m.round([((.72, y, 0), .03), ((.62, y, 0), .13), ((.42, y, 0), .225), ((.10, y, 0), .28), ((-.52, y, 0), .28), ((-.95, y, 0), .215), ((-1.28, y, 0), .11), ((-1.46, y, 0), .02)], 12, "tank",
            "drop tank of 300 l")
    m.side([(-.62, low - .13), (.0, low - .13), (.10, low + .04), (-.72, low + .04)], -.055, .055, "paint", "rack of the drop tank")
    for x in (-.50, -.10):
        m.box(x - .02, x + .02, y + .27, low - .10, -.16, .16, "metal", "braces of the tank")
    m.box(-.42, -.18, y - .295, y - .27, -.02, .02, "metal", "keel of the tank")

    if not early:
        start("gunpods")  # MG 151/20 under the wings
        for s in SIDES:
            z = 2.22
            u = lambda x: under(x, z, air)  # noqa: E731
            stations = [(.50, .03, .05), (.30, .17, .10), (-.05, .19, .125), (-.45, .17, .115), (-.80, .02, .05)]
            for (x0, h0, w0), (x1, h1, w1) in zip(stations, stations[1:]):
                q = [[(x, u(x) - h, s * z - w * .6), (x, u(x) - h, s * z + w * .6), (x, u(x) + .03, s * z + w), (x, u(x) + .03, s * z - w)] for x, h, w in ((x0, h0, w0), (x1, h1, w1))]
                m.hexa(*q, "paint", "gondola of the MG 151/20", hide=("bottom", *(("front",) if x0 < .5 else ()), *(("back",) if x1 > -.8 else ())))
            m.round([((.36, u(.3) - .095, s * z), .036), ((.66, u(.3) - .095, s * z), .034), ((1.17, u(.3) - .095, s * z), .018)], 6, "gun", "barrel of the MG 151/20", caps=(False, True))
            for (z0, z1) in ((z - .30, z - .12),):
                m.box(-.30, .05, u(-.1) - .03, u(-.1) + .02, s * z0 if s > 0 else s * z1, s * z1 if s > 0 else s * z0, "paint", "cover of the belt")

        start("rocketTubes")  # 21 cm Wurfgranate 42
        for s in SIDES:
            z = 2.40
            y0 = under(0, z, air) - .27
            a, b = np.array((-.66, y0 - .055, s * z)), np.array((.64, y0 + .055, s * z))
            m.round([(a, .125), (b, .125)], 10, "paint", "launching tube for the 21 cm rocket", caps=(True, True), tube=True)
            for x, dz in ((.30, .10), (.30, -.10), (-.28, .10), (-.28, -.10)):
                m.rod((x, y0 + .10, s * z + dz * .7), (x - .03, under(x, z, air) + .02, s * z + dz * 1.3), .028, "metal", "struts of the tube")

    start("dustfilter")  # tropical filter in front of the supercharger intake
    z = -.53 if early else -.60
    y = .10 if early else .13
    m.round([((1.07 if not early else 1.17, y, z), .10), ((1.16 if not early else 1.25, y, z), .125), ((1.46 if not early else 1.52, y, z), .125), ((1.56 if not early else 1.62, y, z), .075)], 10,
            "paint", "tropical dust filter", caps=(False, True), intake=True)
    m.rod((1.3, y, z + .1), (1.3, y, -.38), .05, "paint", "bracket of the filter")
    return names


# ------------------------------------------------------------------ everything
def build(family):
    m = Plane()
    early = is_early(family)
    m.names = attachments(m, family)
    two = family == "trainer"
    rear_fuselage(m, early, two)
    c, sill = cockpit(m, early, two)
    nose(m, family, front_deck(m, c, sill, early, family))
    canopy(m, early, sill, family)
    interior(m, early=early)
    if two:
        interior(m, x=-.95)
    tail(m, early, family)
    air = wings(m, early, family)
    radiators(m, air, family)
    nose_fittings(m, family)
    if early:
        wing_guns(m, air, family)
    else:
        wheel_bulges(m, air, family)
    propeller(m, family)
    gear(m, family)
    aerials(m, family)
    return m


if __name__ == "__main__":
    for f in sys.argv[1:] or FAMILIES:
        print("==", f)
        q = build(f)
        q.report(FAMILIES[f])
