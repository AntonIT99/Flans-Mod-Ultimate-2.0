"""Hummel and Nashorn on the Geschützwagen III/IV, in real metres: x forward from the middle of the vehicle, y above the ground, z to the right.

build("hummel") carries the 15 cm sFH 18/1, build("nashorn") the 8.8 cm Pak 43/1. Both stand on one hull: the running gear of our finished Panzer IV on a longer hull with the
engine in the middle, and the sprocket of our Panzer III. Their states are production stages with the same values, see STATES.
Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import heavy_guns
from at_guns import LR, Mount
from open_parts import bin_, round_lying, seat, strip, wireless

KINDS = ("hummel", "nashorn")
GUN = {"hummel": (-.503, 2.285, 0.), "nashorn": (-.284, 2.249, 0.)}  # trunnions
MG = (-1.55, 2.335, 1.085)  # loose machine gun of the Nashorn
# proto: muzzle brake, sprocket of the Panzer IV. early: silencer at the rear, two headlights. mid: without silencer, spare wheels at the rear. late: compartment of the crew
# in front over the full width. last: also covers over the air intakes
STATES = {"hummel": ("proto", "early", "mid", "late", "last"), "nashorn": ("early", "late")}
HW, GW = .925, 1.475  # half width of the lower hull and of the vehicle
FY, EY, DY = 1.235, 1.69, .885  # track guards, deck over the engine, floor of the fighting compartment
AX = [1.67 - .4886 * i for i in range(8)]
SP, RS, ID = (2.425, .735), .36, (-2.50, .585)
ROLLERS = [(1.50, .925), (.50, .92), (-.52, .91), (-1.62, .885)]
glacis = lambda x: 1.07 + (2.83 - x) * .3316


def base():
    """A fresh Panzer IV with its running gear set out for the longer hull."""
    spec = importlib.util.spec_from_file_location("panzer_iv_model", HERE.parent / "panzer_iv_ausf_h/model.py")
    b = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(b)
    t = b.tank
    t.attachments.clear()
    for name in ("leftPlates", "rightPlates"):
        del t.sections[name]
    for name in t.sections:
        if name != "fancyTrackModel":
            t.sections[name] = []
    b.AX, b.SP, b.ID, b.ROLLERS = AX, SP, ID, ROLLERS
    return b


def both(m, points, d, material, note, inside, **extra):
    for s in LR:
        m.plate([(x, y, s * z) for x, y, z in points], d, material, note, inside, **extra)


def tagged(t, states, draw):
    """Gives the boxes that draw() adds to these states only."""
    before = {k: len(v) for k, v in t.sections.items()}
    draw()
    for k, v in t.sections.items():
        for p in v[before.get(k, 0):]:
            p.only = states


def hull(b, m, kind):
    """What both share: hull, engine compartment, track guards, suspension, compartment of the driver."""
    t, late = b.tank, ("late", "last") if kind == "hummel" else ()
    box_cab = tuple(s for s in STATES[kind] if s not in late)
    only = box_cab if late else None
    m.side([(-2.03, .41), (2.02, .41), (2.02, DY), (-2.03, DY)], -HW, HW, "paint", "Lower hull", seam=1)
    m.side([(-2.94, .63), (-2.03, .41), (-2.03, DY), (-2.99, DY)], -HW, HW, "paint", "Lower hull")
    m.side([(2.02, .41), (2.35, .41), (2.62, .52), (2.02, DY)], -HW, HW, "paint", "Nose")
    m.side([(2.02, DY), (2.62, .52), (2.83, 1.07), (2.02, glacis(2.02))], -HW, HW, "paint", "Nose")
    m.side([(.96, DY), (2.02, DY), (2.02, glacis(2.02)), (.96, EY)], -HW, HW, "paint", "Superstructure")
    m.box(-1.09, .96, DY, 1.09, -HW, HW, "paint", "Engine compartment")
    m.side([(-1.09, 1.09), (.96, 1.09), (.96, EY), (-.47, EY)], -HW, HW, "deck3", "Engine compartment", engine=1)
    m.pair([(-2.99, DY), (-1.09, DY), (-1.09, FY), (-3.05, FY)], HW - .025, HW, "paint", "Sides of the tub")
    m.side([(-3.0, DY), (-2.97, DY), (-3.03, FY), (-3.06, FY)], -HW, HW, "paint", "Rear plate", rear=1)
    m.box(-2.97, -1.09, DY, DY + .015, -HW + .025, HW - .025, "floor", "Floor")
    m.box(-3.03, -2.80, FY - .02, FY, -HW, HW, "floor", "Floor")
    for s in LR:
        m.box(-3.02, -.80, FY + .012, FY + .024, *sorted((s * (HW - .03), s * 1.44)), "floor", "Floor over the tracks")
        q = [(-.80, FY, HW), (.50, FY, HW), (.50, EY - .03, HW), (-.80, EY - .03, HW), (-.80, FY, 1.445), (.50, FY, 1.445), (.25, EY - .03, 1.325), (-.80, EY - .03, 1.325)]
        m.hexa([(x, y, s * z) for x, y, z in q], "paint", "Air ducts beside the engine")
        # track guards
        z = sorted((s * .92, s * GW))
        m.box(-3.05, 2.52, FY - .012, FY + .012, *z, "guard", "Track guards")
        m.box(-3.05, 2.52, FY - .055, FY - .012, *sorted((s * (GW - .012), s * GW)), "guard")
        m.side([(2.52, FY - .012), (2.78, 1.155), (2.78, 1.18), (2.52, FY + .012)], *z, "guard")
        m.side([(2.77, 1.16), (2.99, .93), (3.005, .945), (2.79, 1.18)], *z, "guard")
        m.side([(-3.38, .70), (-3.05, FY - .012), (-3.04, FY + .01), (-3.395, .71)], *z, "guard", "Rear mud flaps", only=("proto", "early"))
    # the gun stands on the engine: lids on both sides of it, catches
    for x in (.64, .84):
        m.rod((x, EY + .01, -.55), (x, EY + .01, .55), .03, "steel", "Edge of the engine deck", h=.02)
    for s in LR:
        m.box(-.36, .10, EY, EY + .018, *sorted((s * .50, s * .86)), "grille", "Hatches of the engine deck")
        m.box(.14, .50, EY, EY + .018, *sorted((s * .50, s * .86)), "paint", "Hatches of the engine deck")
    # compartment of the driver on the left, its front sloped back
    y = EY - .03
    for z0, z1, states in ((-.79, -.21, only),) + (((-HW, HW, late),) if late else ()):
        bent = .11 if states != late else 0
        q = [(1.0, 1.35, z0), (2.05, glacis(2.05) - .03, z0 + bent), (1.82, y - .03, z0 + bent * .9), (1.0, y + .03, z0), (1.0, 1.35, z1), (2.05, glacis(2.05) - .03, z1 - bent), (1.82, y - .03, z1 - bent * .9),
             (1.0, y + .03, z1)]
        m.hexa(q, "paint", "Compartment of the driver" if bent else "Compartment over the full width", only=states)
    n = np.array((.28, .23, 0)) / np.hypot(.28, .23)
    visor = lambda f, out: tuple(np.array((2.05 - .23 * f, glacis(2.05) - .03 + (y - glacis(2.05)) * f, 0)) + n * out)[:2]
    def front_visor(z0, z1, states):
        m.side([visor(.30, 0), visor(.30, .055), visor(.55, .055), visor(.55, 0)], z0, z1, "visor", "Visors", only=states)
        m.side([visor(.58, 0), visor(.58, .06), visor(.86, .035), visor(.86, 0)], z0 - .02, z1 + .02, "visor", only=states)
    front_visor(-.65, -.35, None)
    if late:
        front_visor(.35, .65, late)
        m.box(1.45, 1.68, 1.50, 1.60, HW, HW + .035, "visor", "Visors", only=late)
        m.box(1.45, 1.68, 1.50, 1.60, -HW - .035, -HW, "visor", "Visors", only=late)
    for z in ((-.79, -.81), (-.21, -.19)):
        m.box(1.45, 1.68, 1.48, 1.57, min(z), max(z), "visor", "Visors", only=only)
    lid = lambda x0, x1, z0, z1, f, states: m.side([(x0, f(x0) - .02), (x1, f(x1) - .02), (x1, f(x1) + .022), (x0, f(x0) + .022)], z0, z1, "hatch", "Hatches of driver and radio operator", only=states)
    roof = lambda x: y + .03 - (x - 1.0) * .0732
    lid(1.14, 1.64, -.72, -.25, roof, None)
    if late:
        lid(1.14, 1.64, .25, .72, roof, late)
    lid(1.10, 1.56, .33, .82, glacis, box_cab if kind == "nashorn" else ("early", "mid"))
    m.rod((1.56, roof(1.56) + .035, -.62), (1.56, roof(1.56) + .035, -.35), .035, "steel", "Handles")
    # brakes: hatches with air intakes on the glacis
    for s in LR:
        m.side([(2.30, glacis(2.30) - .02), (2.60, glacis(2.60) - .02), (2.60, glacis(2.60) + .018), (2.30, glacis(2.30) + .018)], *sorted((s * .42, s * .74)), "paint", "Hatches over the brakes")
        m.hexa([(2.56, glacis(2.56) - .01, s * .68), (2.79, glacis(2.79) - .01, s * .70), (2.73, glacis(2.73) + .095, s * .72), (2.58, glacis(2.58) + .085, s * .70),
                (2.56, glacis(2.56) - .01, s * .92), (2.79, glacis(2.79) - .01, s * .90), (2.73, glacis(2.73) + .095, s * .88), (2.58, glacis(2.58) + .085, s * .90)], "cast", "Brake cowls")
        m.side([(2.68, .58), (2.86, .66), (2.90, .80), (2.75, .88)], *sorted((s * .74, s * .81)), "cast", "Towing eyes")
        m.rod((2.84, .72, s * .69), (2.84, .72, s * .86), .05, "steel")
    # left guard: headlight, jack; right guard: box, headlight of the first ones
    for s in LR:
        states = ("proto", "early") if s > 0 else None
        m.rod((2.28, FY, s * 1.13), (2.28, 1.36, s * 1.13), .045, "paint", "Headlight", only=states)
        m.cyl((2.20, 1.42, s * 1.13), (2.27, 1.42, s * 1.13), .05, .088, 8, "lamp", only=states)
        m.cyl((2.27, 1.42, s * 1.13), (2.38, 1.42, s * 1.13), .088, .088, 8, "lamp", lens=1, only=states)
    m.box(1.25, 1.38, FY, 1.46, -1.24, -1.10, "steel", "Jack")
    m.rod((1.38, 1.35, -1.17), (1.74, 1.35, -1.17), .12, "tool")
    m.rod((1.74, 1.35, -1.17), (1.88, 1.35, -1.17), .15, "steel")
    m.box(1.25, 1.64, FY, 1.385, 1.10, 1.40, "toolbox", "Tool box")
    m.box(1.38, 1.52, 1.385, 1.40, 1.18, 1.32, "steel")
    m.box(1.25, 1.52, FY, 1.33, -1.42, -1.28, "block", "Jack block")
    m.rod((1.75, 1.265, 1.16), (2.12, 1.265, 1.16), .035, "wood", "Shovel")
    m.box(2.10, 2.32, 1.25, 1.27, .97, 1.06, "steel")
    m.rod((1.72, 1.265, 1.38), (2.34, 1.265, 1.38), .03, "steel", "Crowbar")
    # rear plate
    m.box(-3.17, -2.97, .60, .72, -.09, .09, "cast", "Tow coupling")
    m.rod((-3.13, .66, 0), (-3.13, .50, 0), .06, "steel")
    m.box(-3.05, -2.96, .70, .735, -.37, .37, "steel")
    for s in LR:
        m.cyl((ID[0], .605, s * .62), (ID[0], .605, s * .95), .085, .085, 6, "cast", "Track tensioners")
        m.side([(-2.98, .66), (-3.08, .66), (-3.09, .80), (-3.0, .80)], *sorted((s * .78, s * .84)), "cast", "Towing eyes")
        for (x0, y0, z0), (x1, y1, z1) in zip(((-.85, 1.165, .975), (-2.55, 1.165, .975), (-2.96, .99, .99)), ((-2.55, 1.165, .975), (-2.96, .99, .99), (-3.12, .94, 1.17))):
            last = x1 < -3
            m.rod((x0, y0, s * z0), (x1, y1, s * z1), .075, "exhaust", "Exhaust pipes", only=("mid", "late", "last") if last else None)
        m.box(-1.05, -.77, 1.10, FY - .012, *sorted((s * HW, s * 1.01)), "exhaust", "Exhaust pipes")
        m.rod((-2.96, .99, s * .99), (-3.12, .86, s * .93), .075, "exhaust", "Silencer", only=("proto", "early"))
        m.rod((-3.12, .86, s * .95), (-3.14, .86, s * .34), .075, "exhaust", only=("proto", "early"))
        m.rod((-3.14, .84, s * .36), (-3.18, .98, s * .36), .075, "exhaust", only=("proto", "early"))
        m.rod((-3.20, 1.02, s * .42), (-3.02, 1.02, s * .42), .05, "steel", only=("proto", "early"), h=.03)
    m.cyl((-3.215, 1.08, -.55), (-3.215, 1.08, .55), .145, .145, 8, "exhaust", "Silencer", flat=1, only=("proto", "early"))
    m.rod((-3.215, 1.20, .18), (-3.20, 1.33, .28), .08, "exhaust", only=("proto", "early"))
    # suspension
    b.WY = .305
    for s in LR:
        for i in range(0, 8, 2):
            c = (AX[i] + AX[i + 1]) / 2
            m.side([(c - .13, .33), (c + .13, .33), (c + .10, .62), (c - .10, .62)], *sorted((s * HW, s * 1.03)), "cast", "Bogies")
            m.rod((AX[i + 1], .31, s * .99), (AX[i], .31, s * .99), .075, "cast", h=.12)
            m.side([(AX[i + 1] - .02, .39), (c, .37), (c, .46), (AX[i + 1] - .02, .42)], *sorted((s * .95, s * 1.02)), "steel", "Leaf springs")
            m.side([(AX[i] - .07, .52), (AX[i] + .07, .52), (AX[i] + .045, .66), (AX[i] - .045, .66)], *sorted((s * HW, s * 1.0)), "cast", "Bump stops")
        m.cyl((SP[0], SP[1], s * .92), (SP[0], SP[1], s * .99), .28, .26, 10, "cast", "Final drives")
        m.cyl((SP[0], SP[1], s * .99), (SP[0], SP[1], s * 1.06), .25, .19, 8, "cast")


def sprockets(b, kind):
    """The Panzer III sprocket in its two forms; the prototype of the Hummel still had that of the Panzer IV."""
    t, first = b.tank, ("proto",) if kind == "hummel" else ()
    for s, name in ((1, "rightTrackWheelModels"), (-1, "leftTrackWheelModels")):
        t.section(name)
        b.wheels(s)
        parts = t.sections[name]
        start = next(i for i, p in enumerate(parts) if p.note == "Sprocket")
        end = next(i for i, p in enumerate(parts) if p.note == "Idler")
        if first:
            for p in parts[start:end]:
                p.only = first
        else:
            del parts[start:end]

        def w(z0, z1, r0, r1, n, mat, states):
            t.cyl((*SP, s * z0), (*SP, s * z1), r0, r1, n, mat, "Sprocket", only=states)

        drum = tuple(x for x in STATES[kind] if x not in first) if first else None
        new = tuple(x for x in STATES[kind] if x not in ("proto", "early"))
        w(1.30, 1.36, RS, RS, 12, "sprocket8", ("early",))
        w(1.30, 1.36, RS, RS, 12, "sprocket6", new)
        w(1.07, 1.13, RS, RS, 12, "sprocket8", drum)
        w(1.13, 1.30, .25, .25, 8, "dark", drum)
        w(1.36, 1.385, .17, .12, 8, "hub2", drum)
    t.section("bodyModel")


def track(b):
    """Path of the track over the sprocket of the Panzer III, drawn for the bigger radius."""
    grow = (RS + .02) / .355
    b.SP = SP
    path = b.path(ROLLERS)
    return [(SP[0] + (x - SP[0]) * grow, SP[1] + (y - SP[1]) * grow) if np.hypot(x - SP[0], y - SP[1]) < .36 else (x, y) for x, y in path]


def spare_wheel(t, c, out, states=None, up=(0, 1, 0)):
    """A double road wheel hung up, out points away from the plate; c lies on the plate."""
    c, out = np.array(c, float), np.array(out, float) / np.linalg.norm(out)
    for a, e, mat in ((.02, .11, "tyre"), (.13, .22, "tyre")):
        t.cyl(c + out * a, c + out * e, .235, .235, 12, mat, "Spare road wheels", up=up, only=states)
    t.cyl(c + out * .22, c + out * .24, .085, .06, 6, "hub", up=up, only=states)


def cable_ring(m, at, states=None):
    """The towing cable, laid in a ring on the right half of the glacis, with its two eyes."""
    q = [(at[0] + np.cos(a) * .30, at[1] + np.sin(a) * .25) for a in np.linspace(.4, 2 * np.pi + .1, 10)]
    for (xa, za), (xb, zb) in zip(q, q[1:]):
        m.rod((xa, glacis(xa) + .03, za), (xb, glacis(xb) + .03, zb), .045, "cable", "Towing cable", only=states)
    for (x, z), d in ((q[0], .16), (q[-1], .22)):
        m.rod((x, glacis(x) + .035, z), (x + d, glacis(x + d) + .035, z + .05), .06, "steel", "Eyes of the towing cable", h=.035, only=states)


def air_intakes(m, side, covers=None):
    """Slats in the side plates, side(x, y, out) gives a point on the plate; covers: the state with plates hung in front of them."""
    for s in LR:
        at = lambda x, y, o: tuple(np.array(side(x, y, o)) * (1, 1, s))
        for i in range(3):
            y = 1.285 + .112 * i
            m.hexa([at(-.80, y, 0), at(.36, y, 0), at(.36, y + .03, .03), at(-.80, y + .03, .03), at(-.80, y + .085, 0), at(.36, y + .085, 0), at(.36, y + .10, .012), at(-.80, y + .10, .012)], "slat",
                   "Air intakes")
        for x in (-.82, -.51, -.215, .08, .37):
            m.hexa([at(x - .012, 1.27, 0), at(x + .012, 1.27, 0), at(x + .012, 1.615, 0), at(x - .012, 1.615, 0), at(x - .012, 1.27, .034), at(x + .012, 1.27, .034), at(x + .012, 1.615, .034), at(x - .012, 1.615, .034)],
                   "paint", "Frame of the air intakes")
        if covers:
            m.hexa([at(-.86, 1.27, .035), at(.41, 1.27, .035), at(.41, 1.66, .13), at(-.86, 1.66, .13), at(-.86, 1.27, .047), at(.41, 1.27, .047), at(.41, 1.66, .142), at(-.86, 1.66, .142)], "paint",
                   "Covers of the air intakes", only=covers)
            for x in (-.855, .405):
                m.hexa([at(x - .005, 1.27, 0), at(x + .005, 1.27, 0), at(x + .005, 1.66, 0), at(x - .005, 1.66, 0), at(x - .005, 1.27, .035), at(x + .005, 1.27, .035), at(x + .005, 1.66, .13), at(x - .005, 1.66, .13)], "paint", only=covers)


def compartment(m, kind):
    """Plates of the fighting compartment. side: the plane of its side plates."""
    up = -.035 if kind == "hummel" else .03
    v = lambda *points: [(x, y + up, z) for x, y, z in points]
    inside = (-1.2, 1.6, 0)
    d = .018
    if kind == "hummel":
        low, slope, y0 = 1.47, .285, 1.262
        both(m, v((-1.04, 1.262, 1.47), (.71, 1.262, 1.47), (-.17, 2.56, 1.10), (-1.04, 2.56, 1.10)), d, "armour", "Side plates", inside, riv="bfk", hooks=1)
        both(m, v((-3.05, 1.262, 1.47), (-1.04, 1.262, 1.47), (-1.04, 2.56, 1.10), (-2.86, 2.22, 1.197)), d, "armour", None, inside, riv="bk")
        both(m, v((1.07, 1.262, .96), (.05, 2.56, .79), (-.17, 2.56, 1.10), (.71, 1.262, 1.47)), d, "armour", "Front plates", inside, riv="bs")
        both(m, v((.72, 1.72, .46), (.72, 1.72, .90), (.05, 2.56, .79), (.05, 2.56, .46)), d, "armour", None, inside, riv="s")
        rear = lambda y: -3.05 + (y - 1.262) * .198
        rz = lambda y: 1.47 - (y - 1.262) * .285
        top, door = 2.20, (1.54, .66)
    else:
        low, slope, y0 = 1.43, .278, 1.21
        both(m, v((-1.02, 1.21, 1.43), (.71, 1.21, 1.43), (-.11, 2.47, 1.08), (-1.02, 2.47, 1.08)), d, "armour", "Side plates", inside, riv="bfk", hooks=1)
        both(m, v((-2.97, 1.21, 1.43), (-1.02, 1.21, 1.43), (-1.02, 2.47, 1.08), (-2.72, 2.16, 1.166)), d, "armour", None, inside, riv="bk")
        both(m, v((1.10, 1.21, .94), (.02, 2.47, .93), (-.11, 2.47, 1.08), (.71, 1.21, 1.43)), d, "armour", "Front plates", inside, riv="bs")
        both(m, v((.73, 1.64, .70), (.73, 1.64, .935), (.02, 2.47, .93), (.02, 2.47, .60)), d, "armour", None, inside, riv="s")
        rear = lambda y: -2.97 + (y - 1.21) * .26
        rz = lambda y: 1.43 - (y - 1.21) * .278
        top, door = 2.13, (1.48, .63)
    ym, zd = door
    m.plate(v((rear(y0), y0, -rz(y0)), (rear(y0), y0, rz(y0)), (rear(ym), ym, rz(ym)), (rear(ym), ym, -rz(ym))), d, "armour", "Rear plates", inside, riv="bs")
    both(m, v((rear(ym), ym, zd), (rear(ym), ym, rz(ym)), (rear(top), top, rz(top)), (rear(top), top, zd)), d, "armour", None, inside, riv="k")
    for s in LR:
        q = [(rear(ym), ym, s * .005), (rear(ym), ym, s * (zd - .005)), (rear(top), top, s * (zd - .005)), (rear(top), top, s * .005)]
        m.plate(v(*q), d, "door", "Rear doors", inside, leaf=s)
        for y in (ym + .12, top - .12):
            m.rod((rear(y) - .012, y + up - .045, s * zd), (rear(y) - .012, y + up + .045, s * zd), .05, "steel", "Hinges of the rear doors")
    m.rod((rear(1.9) - .015, 1.84 + up, .05), (rear(1.96) - .015, 1.98 + up, .05), .03, "steel", "Handles of the rear doors")
    # edge of the upper rim
    rim = [(x, y, z) for x, y, z in (v((-2.86, 2.22, 1.19), (-1.04, 2.56, 1.095), (-.17, 2.56, 1.095)) if kind == "hummel" else v((-2.72, 2.16, 1.16), (-1.02, 2.47, 1.075), (-.11, 2.47, 1.075)))]
    for s in LR:
        for a, e in zip(rim, rim[1:]):
            m.rod((a[0], a[1], s * (a[2] - .025)), (e[0], e[1], s * (e[2] - .025)), .035, "steel", "Tarpaulin rail", h=.02)
        for x, y in ((-1.06, 1.9), (-2.0, 1.8)):  # ribs inside
            z = lambda q: low - (q - y0) * slope - .035
            m.rod((x, 1.27 + up, s * z(1.27)), (x, 2.45 if x > -1.5 else 2.25, s * z(2.45 if x > -1.5 else 2.25)), .05, "paint", "Ribs", h=.05)
    return lambda x, y, out: (x, y + out * slope, low - (y - up - y0) * slope + out)


def hummel(b, m):
    t = b.tank
    hull(b, m, "hummel")
    side = compartment(m, "hummel")
    air_intakes(m, side, ("last",))
    # spare links on nose and glacis
    nose = lambda f: (2.62 + .21 * f, .52 + .55 * f, 0)
    b.spare(nose(.50), (0, 0, 1), (.934, -.357, 0), 11, wide=.38, step=.133)
    tagged(t, ("early", "mid"), lambda: b.spare((1.48, glacis(1.48) + .005, .12), (.949, -.3147, 0), (.3147, .949, 0), 5, wide=.38, step=.13))
    tagged(t, ("late", "last"), lambda: b.spare((2.30, glacis(2.30) + .005, .02), (0, 0, 1), (.3147, .949, 0), 5, wide=.36, step=.133))
    # travel lock, lowered on the glacis
    for s in LR:
        m.rod((2.66, glacis(2.66) + .05, s * .52), (1.98, 1.50, s * .10), .05, "steel", "Travel lock", h=.035)
        m.box(2.60, 2.73, glacis(2.66) - .01, glacis(2.66) + .08, *sorted((s * .47, s * .57)), "steel")
    m.box(1.92, 2.02, 1.46, 1.55, -.14, .14, "steel")
    m.rod((2.32, 1.36, -.33), (2.32, 1.36, .33), .03, "steel")
    # spare wheels: beside the gun, later at the rear
    for s in LR:
        spare_wheel(t, (.47, 1.97 - .035, s * 1.125), (.70, .42, s * .58), ("proto", "early"))
        spare_wheel(t, (-2.962, 1.69, s * 1.02), (-1, .198, 0), ("mid", "late", "last"))
    # towing cable on the glacis, aiming stakes below the rear doors, cleaning rods
    cable_ring(m, (2.06, .55), ("proto", "early", "mid"))
    for i in range(3):
        m.rod((-3.08 + .012 * i, 1.33 + .065 * i, -1.02), (-3.08 + .012 * i, 1.33 + .065 * i, 1.02), .035, "aim", "Aiming stakes")
    for z in (-.70, .70):
        m.rod((-3.075, 1.27, z), (-3.045, 1.50, z), .04, "steel", "Holders of the aiming stakes", h=.03)
    m.rod((-3.06, .90, -.74), (-3.12, .90, -.74), .025, "steel", "Step")
    m.rod((-3.12, .90, -.90), (-3.12, .90, -.58), .03, "steel")
    m.rod((-3.06, .90, -.90), (-3.12, .90, -.90), .025, "steel")
    m.rod((-3.06, .90, -.58), (-3.12, .90, -.58), .025, "steel")
    # inside: shells stand on the left, the cartridges lie in the bin on the right
    for i in range(8):
        x = -2.50 + .185 * i
        m.cyl((x, 1.26, -1.17), (x, 1.66, -1.10), .075, .075, 8, "shell15", "Shells of 15 cm")
        m.cyl((x, 1.66, -1.10), (x, 1.90, -1.06), .070, .022, 8, "shell15", tip=1)
    m.rod((-2.62, 1.52, -1.03), (-1.10, 1.52, -1.03), .02, "steel", "Rack of the shells", h=.06)
    m.rod((-2.62, 1.34, -1.06), (-1.10, 1.34, -1.06), .02, "steel", h=.06)
    bin_(m, -2.45, -1.48, FY + .024, 1.93, .93, 1.23, "Bin of the cartridges")
    bin_(m, -1.40, -1.02, FY + .024, 1.62, .93, 1.30, "Ammunition bins")
    bin_(m, -2.84, -2.50, DY + .015, 1.62, .30, .88, "Ammunition bins")
    bin_(m, -2.84, -2.56, DY + .015, 1.42, -.88, -.40, "Ammunition bins")
    wireless(m, -.86, -.48, 1.90, 2.12, .88, 1.12, -1)
    wireless(m, -.44, -.14, 1.90, 2.10, .88, 1.10, -1)
    m.box(-.90, -.10, 1.875, 1.90, .86, 1.17, "steel", "Shelf of the radio set")
    for x, z in ((-.62, .80), (-.66, -1.14), (-.30, -1.16)):
        m.cyl((x, EY - .03, z), (x, EY + .16, z), .07, .07, 8, "canister", "Canisters")
    m.cyl((-2.72, FY + .03, 1.14), (-2.72, FY + .33, 1.10), .05, .05, 6, "extinguisher", "Fire extinguisher")
    seat(m, (-1.02, 1.94, -.62), floor=DY + .015, note="Gunner's seat")
    for x in (-1.95, -1.84):  # rifles at the rib
        m.rod((x, 1.30, .88), (x + .02, 2.28, .92), .035, "wood", "Rifles")
        m.rod((x + .01, 1.95, .905), (x + .025, 2.42, .925), .025, "gun")
    m.cyl((-2.60, 2.20, 1.235), (-2.60, 2.34, 1.20), .045, .03, 6, "cast", "Aerial")
    m.rod((-2.60, 2.34, 1.20), (-2.60, 3.95, 1.20), .02, "rod")


def nashorn(b, m):
    t = b.tank
    hull(b, m, "nashorn")
    side = compartment(m, "nashorn")
    air_intakes(m, side)
    nose = lambda f: (2.62 + .21 * f, .52 + .55 * f, 0)
    b.spare(nose(.50), (0, 0, 1), (.934, -.357, 0), 11, wide=.38, step=.133)
    # travel lock: crossed rods at first, then a tripod released from inside
    for s in LR:
        m.rod((2.66, glacis(2.66) + .05, s * .52), (1.98, 1.50, s * .10), .05, "steel", "Travel lock", h=.035, only="early")
        m.rod((2.66, glacis(2.66) + .05, s * .52), (1.90, 1.52, s * .11), .06, "steel", "Travel lock", h=.05, only="late")
        m.box(2.60, 2.73, glacis(2.66) - .01, glacis(2.66) + .08, *sorted((s * .47, s * .57)), "steel")
    m.box(1.92, 2.02, 1.46, 1.55, -.14, .14, "steel", only="early")
    m.hexa([(1.80, 1.46, -.16), (1.92, 1.42, -.16), (1.96, 1.56, -.16), (1.84, 1.60, -.16), (1.80, 1.46, .16), (1.92, 1.42, .16), (1.96, 1.56, .16), (1.84, 1.60, .16)], "steel", only="late")
    m.rod((2.28, 1.37, -.30), (2.28, 1.37, .30), .03, "steel")
    m.rod((1.84, 1.50, .10), (.78, EY + .05, .42), .022, "cable", "Cable of the travel lock", only="late")
    for s in LR:
        spare_wheel(t, (.47, 1.90, s * 1.10), (.74, .45, s * .50), ("early",))
        spare_wheel(t, (-3.01, .90, s * .51), (-1, .17, 0), ("late",))
    cable_ring(m, (2.06, .55))
    for i in range(3):
        m.rod((-3.0 + .012 * i, 1.33 + .06 * i, -.76), (-3.0 + .012 * i, 1.33 + .06 * i, .76), .035, "rodcase", "Cleaning rods")
    for z in (-.70, .70):
        m.rod((-3.0, 1.27, z), (-2.955, 1.52, z), .04, "steel", "Holders of the cleaning rods", h=.03)
    # inside: rounds lie along both walls, their noses to the front
    for s in LR:
        for i in range(4):
            y, z = 1.335 + .15 * i, 1.235 - .035 * i
            round_lying(m, (-2.28, y, s * z), (1, 0, 0), 1.12, .066)
            if i < 2:
                round_lying(m, (-2.28, y, s * (z - .16)), (1, 0, 0), 1.12, .066)
        for x in (-2.10, -1.42):
            m.rod((x, FY + .02, s * 1.03), (x, 1.90, s * 1.03), .035, "steel", "Rack of the rounds", h=.05)
            for y in (1.41, 1.56, 1.71):
                m.rod((x, y, s * 1.03), (x, y, s * 1.24), .05, "steel", h=.018)
        q = [(-2.36, 1.915, 1.0), (-1.04, 1.915, 1.0), (-1.04, 1.93, 1.0), (-2.36, 1.93, 1.0), (-2.36, 1.975, 1.20), (-1.04, 1.975, 1.20), (-1.04, 1.99, 1.20), (-2.36, 1.99, 1.20)]
        m.hexa([(x, y, s * z) for x, y, z in q], "ammolid", "Lids of the ammunition bins", lid=1)
        m.box(-2.40, -2.34, FY + .024, 1.95, *sorted((s * .98, s * 1.205)), "ammobin", "Ammunition bins")
        m.box(-1.06, -1.0, FY + .024, 1.95, *sorted((s * .98, s * 1.205)), "ammobin")
        m.box(-1.30, -1.10, DY + .015, 1.20, *sorted((s * .40, s * .86)), "ammobin")
    wireless(m, -.80, -.42, 1.95, 2.17, .86, 1.10, -1)
    wireless(m, -.38, -.12, 1.95, 2.15, .86, 1.08, -1)
    m.box(-.84, -.08, 1.925, 1.95, .84, 1.17, "steel", "Shelf of the radio set")
    for x, z in ((-.60, .84), (-.66, -1.12)):
        m.cyl((x, EY - .03, z), (x, EY + .16, z), .07, .07, 8, "canister", "Canisters")
    m.cyl((-2.60, FY + .03, -1.14), (-2.60, FY + .33, -1.10), .05, .05, 6, "extinguisher", "Fire extinguisher")
    bin_(m, -2.84, -2.52, DY + .015, 1.34, -.88, -.50, "Box for the magazines")
    m.cyl((-.95, 2.20, .98), (-.95, 2.40, .98), .05, .05, 6, "canister", "Canisters")
    m.cyl((-2.50, 2.13, -1.215), (-2.50, 2.28, -1.18), .045, .03, 6, "cast", "Aerial")
    m.rod((-2.50, 2.28, -1.18), (-2.50, 3.90, -1.18), .02, "rod")
    # mount of the loose machine gun
    t.sections.setdefault("mountModel", [])
    x, y, z = MG
    m.rod((x, 1.98, z - .01), (x, y, z), .045, "steel", "Mount of the machine gun")
    t.section("mountModel")
    m.cyl((x, y, z), (x, y + .045, z), .035, .03, 6, "steel", "Mount of the machine gun")
    for s in LR:
        m.rod((x, y + .04, z + s * .028), (x, y + .11, z + s * .028), .014, "steel", h=.03)
    t.section("bodyModel")


def build(kind):
    b = base()
    t = b.tank
    body, gun = Mount(t, (0, 0, 0)), Mount(t, GUN[kind])
    body.section("bodyModel")
    {"hummel": hummel, "nashorn": nashorn}[kind](b, body)
    if kind == "hummel":
        heavy_guns.sfh18_mount(gun)
        heavy_guns.sfh18_shield(gun)
        heavy_guns.sfh18_cradle(gun)
        heavy_guns.sfh18_barrel(gun, "proto")
        data = heavy_guns.SFH18
    else:
        heavy_guns.pak43_mount(gun)
        heavy_guns.pak43_shield(gun)
        heavy_guns.pak43_cradle(gun)
        heavy_guns.pak43_barrel(gun)
        data = heavy_guns.PAK43
    sprockets(b, kind)
    path = track(b)
    return SimpleNamespace(kind=kind, tank=t, units=t.U, parts=t.parts(), path=path, links=lambda: t.links(path, b.PITCH, b.TZ), trunnion=GUN[kind], mg=MG if kind == "nashorn" else None, bow=None,
                           bore=gun.p(data["muzzle"], data["bore"]), gunscale=1., base=b)


if __name__ == "__main__":
    for kind in sys.argv[1:] or KINDS:
        v = build(kind)
        print(kind, "muzzle", v.bore.round(3))
        v.tank.report(ignore=("rod",))
        P = np.array(v.path + v.path[:1])
        print("links per side", round(np.hypot(*np.diff(P, axis=0).T).sum() * 16 / v.base.PITCH, 1))
