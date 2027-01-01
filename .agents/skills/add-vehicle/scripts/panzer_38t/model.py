"""Pz.Kpfw. 38(t) Ausf. A to G and S in metres: x forward from the turret axis, y above the ground, z to the right.

build(kind) makes one version: everything they share first, then what changed. Shapes were measured on reference meshes and checked against published
descriptions. Run this file to print the box count, size and links of every version.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from czech_parts import LR, machine_gun, spare_links
from vehicle_kit import Model, Part

U, G = 16., -10.
PITCH = 1.664  # length of a track link in units, 104 mm
KINDS = ("a", "b", "c", "d", "e", "f", "s", "g")
HW = .71  # half width of the hull, whose sides stand upright
RY = 1.45  # roof of the crew compartment
B, R = 1.475, 1.985  # lower and upper edge of the turret
TX, TY, GY = .55, 1.77, 1.715  # trunnions of the gun, height of its barrel
CX, CZ = -.065, -.195  # commander's cupola
AX = (1.08, .24, -.709, -1.55)  # axles of the road wheels
WY, WR = .4225, .3875
SP, ID = (1.725, .727), (-2.17, .54)  # sprocket, idler
ROLLERS = [(.673, .864), (-.226, .807)]
TZ = .924  # middle of the track
TH = .020  # from the wheels to the line through the pins
TZ0 = 0.  # the turret stands in the middle, for the painter
GUARD = ((-2.46, .955), (-1.82, .98), (-.68, 1.045), (.30, 1.08), (1.0, 1.125), (1.75, 1.15), (1.95, 1.09))
# turret: x at the lower edge, half width there, x at the upper edge, half width there
RING = [(-.955, .20, -.905, .17), (-.87, .415, -.83, .36), (-.20, .655, -.20, .575), (.0, .685, .0, .607), (.20, .655, .18, .575), (.36, .58, .32, .52), (.46, .505, .38, .495), (.66, .50, .575, .49)]


def guard_y(x):
    return np.interp(x, *zip(*GUARD))


def build(kind):
    t = Model(units=U, ground=G)
    add, P8, box, side, rod, cyl = t.add, t.corners, t.box, t.side, t.rod, t.cyl
    straight = kind in "efsg"  # one straight front plate, 50 mm of front armour
    thick = .03 if straight else 0  # and how far it stands further ahead
    sides = kind in "efg"  # 15 mm plates on the sides of the crew compartment and the turret; the Swedish order went without
    # rivets along the front plate (upper, lower row), the nose (upper row), and the front of the turret (upper row, sides, cheeks beside it)
    front_rows = {"s": (8, 11), "g": (3, 3)}.get(kind, (5, 6))
    nose_row = 11 if sides else 12
    turret_rows = (6, 3 if kind == "g" else 4, 5 if kind == "s" else 4) if straight else (10, 6, 6)

    def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def sside(s, outline, z0, z1, material="paint", note=None, **extra):
        return side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    # ------------------------------------------------------------------ hull
    side([(-2.325, .38), (-.69, .38), (-.69, 1.11), (-2.18, 1.11)], -HW, HW, note="Hull", riv="tbs")
    box(-.69, 1.09, .38, 1.07, -HW, HW, note="Hull", riv="b")
    side([(1.09, .38), (1.475, .38), (1.775 + thick, .51), (1.09, .51)], -HW, HW, note="Nose plates", riv="bs")
    side([(1.09, .51), (1.775 + thick, .51), (1.86 + thick, .85), (1.09, 1.07)], -HW, HW, note="Nose plates", riv="tbsf", rows=dict(t=nose_row))
    # engine compartment: a narrow deck, hatches that fall away to the sides, and a rear that slopes down to the plate
    side([(-1.66, 1.10), (-.69, 1.10), (-.69, 1.43), (-1.65, 1.42)], -.26, .26, note="Engine deck", riv="fks")
    side([(-2.18, 1.10), (-1.65, 1.10), (-1.65, 1.42), (-2.18, 1.112)], -.26, .26, note="Rear slope", riv="fk")
    for s in LR:
        q = [(-2.18, 1.10, .26), (-1.65, 1.10, .26), (-1.65, 1.42, .26), (-2.18, 1.112, .26), (-2.18, 1.10, HW), (-1.77, 1.10, HW), (-1.77, 1.265, HW), (-2.18, 1.112, HW)]
        add(P8([(x, y, s * z) for x, y, z in q], "paint"), "Rear slope", riv="fks")
        q = [(-1.65, 1.38, .255), (-.70, 1.38, .255), (-.70, 1.435, .255), (-1.65, 1.425, .255), (-1.775, 1.22, .765), (-.73, 1.24, .765), (-.73, 1.275, .765), (-1.775, 1.265, .765)]
        add(P8([(x, y, s * z) for x, y, z in q], "ehatch"), "Engine hatches")
        q = [(-1.775, 1.17, .76), (-.73, 1.17, .76), (-.73, 1.275, .765), (-1.775, 1.265, .765), (-1.775, 1.17, .825), (-.73, 1.17, .825), (-.73, 1.215, .815), (-1.775, 1.21, .815)]
        add(P8([(x, y, s * z) for x, y, z in q], "ehatch"))
        sbox(s, -1.775, -.73, 1.115, 1.17, HW - .02, .825, "ehatch")
        for x in (-1.60, -.78):  # hinges
            rod((x - .05, 1.433, s * .25), (x + .05, 1.433, s * .25), .07, "paint", "Hinges", h=.025)
        rod((-1.22, 1.33, s * .60), (-1.22, 1.365, s * .605), .035, "paint", "Catches")
    # outlet of the cooling air
    side([(-2.17, 1.11), (-1.86, 1.11), (-1.84, 1.325), (-2.145, 1.235)], -.42, .02, "grille", "Air outlet")
    for z in (-.44, .02):
        side([(-2.18, 1.11), (-1.85, 1.11), (-1.80, 1.35), (-2.155, 1.25)], z, z + .02, note="Air outlet")
    # crew compartment
    if straight:
        side([(-.73, 1.07), (1.215, 1.04), (1.06, RY), (-.69, RY)], -HW, HW, note="Crew compartment", riv="tbfks", rows=dict(t=front_rows[0], b=front_rows[1]))
    else:  # the plate of the radio operator stands 11 cm ahead of the driver's, and its outer corner is cut off
        side([(-.73, 1.07), (1.10, 1.065), (.95, RY), (-.69, RY)], -HW, HW, note="Crew compartment", riv="tbfks")
        q = [(1.08, 1.06, -HW), (1.20, 1.04, -.56), (1.20, 1.04, -.02), (1.08, 1.06, .17)]
        up = [(.93, RY, -HW), (1.05, RY, -.56), (1.05, RY, -.02), (.93, RY, .17)]
        add(P8([q[0], q[1], up[1], up[0], q[3], q[2], up[2], up[3]], "paint"), "Crew compartment", riv="tbf")
    if sides:  # its lower edge is chamfered
        for s in LR:
            q = [(-.66, 1.10), (.98, 1.16), (1.085, 1.20), (1.01, 1.425), (-.66, 1.425)]
            q0, q1 = [q[0], q[1], (.98, 1.425), q[4]], [q[1], q[2], q[3], (.98, 1.425)]
            sside(s, q0, HW, HW + .015, note="Add-on plates", riv="tbk", seam=0)
            sside(s, q1, HW, HW + .015, note="Add-on plates", riv="tbf", seam=0)
    front = lambda y, z=0: (1.215 if straight else 1.20 if z < 0 else 1.10) - (y - 1.045) * (.378 if straight else .37 if z < 0 else .39)
    # upright plates between the nose and the guards
    for s in LR:
        sside(s, [(1.09, 1.0), (1.80, .86), (1.80, 1.15), (1.09, 1.13)], HW - .012, HW + .008, note="Plates beside the nose")
    # track guards
    for s in LR:
        for (x0, y0), (x1, y1) in zip(GUARD, GUARD[1:]):
            sside(s, [(x0, y0 - .018), (x1, y1 - .018), (x1, y1), (x0, y0)], HW, 1.08, "guard", "Track guards")
            sside(s, [(x0, y0 - .038), (x1, y1 - .038), (x1, y1 - .018), (x0, y0 - .018)], 1.07, 1.08, "guard")
        for x in (-2.10, -1.29, -.30, .98):  # gussets that hold them
            y = guard_y(x)
            q = [(x - .008, y, HW), (x + .008, y, HW), (x + .008, y + .12, HW), (x - .008, y + .12, HW), (x - .008, y, 1.02), (x + .008, y, 1.02), (x + .008, y + .012, 1.02), (x - .008, y + .012, 1.02)]
            add(P8([(a, b, s * c) for a, b, c in q], "guard"), "Gussets of the guards")
    # ------------------------------------------------------------------ front: visors, ball mount, hatches
    visor = lambda z0, z1, y0=1.20, k=0: (side([(front(y0, z0) - .03, y0), (front(y0, z0) + .045, y0), (front(y0 + .10, z0) + .05, y0 + .10), (front(y0 + .10, z0) - .03, y0 + .10)], z0, z1, "visor", "Visors of the front"),
                                         side([(front(y0 + .10, z0) - .03, y0 + .10), (front(y0 + .10, z0) + .05, y0 + .10), (front(y0 + .16, z0) + .012, y0 + .16), (front(y0 + .16, z0) - .03, y0 + .16)], z0, z1, "visor"))
    visor(.24, .51)
    if sides:
        visor(-.65, -.38)
    else:  # the older tanks have a small one for the radio operator
        z0, z1 = (-.62, -.47) if straight else (-.53, -.40)
        side([(front(1.235, z0) - .03, 1.235), (front(1.235, z0) + .035, 1.235), (front(1.325, z0) + .03, 1.325), (front(1.325, z0) - .03, 1.325)], z0, z1, "visor", "Visors of the front")
    MG = np.array((front(1.22, -1), 1.22, -.18))
    n = np.array((.936, .352, 0))
    cyl(MG - n * .02, MG + n * .018, .17, .16, 12, "ring", "Ball mount of the bow MG", flat=1)
    side([(1.335, .99), (1.69, .895), (1.695, .917), (1.34, 1.012)], -.35, .35, "cover38", "Hatch over the gearbox")
    for z in (-.20, .20):
        rod((1.36, 1.018, z), (1.42, 1.002, z), .05, "paint", h=.02)
    box(.70, 1.03, RY - .01, RY + .015, -.69, -.16, "cover38", "Hatch of the radio operator")
    if kind not in "ab":  # a guard against splinters around it
        for a, b in (((.685, -.70), (1.0, -.70)), ((.685, -.145), (1.0, -.145)), ((.685, -.70), (.685, -.145))):
            rod((a[0], RY + .012, a[1]), (b[0], RY + .012, b[1]), .025, "paint", "Guard around the hatch", h=.03)
    for z in (-.60, -.26):
        rod((.68, RY + .012, z), (.77, RY + .012, z), .06, "paint", h=.018)
    for s in LR:
        sside(s, [(1.79 + thick, .56), (1.90 + thick, .60), (1.90 + thick, .68), (1.81 + thick, .72)], .47, .51, "paint", "Towing hooks")
        rod((1.885 + thick, .66, s * .49), (1.885 + thick, .55, s * .49), .035, "steel")
    sbox(1, .62, .82, 1.13, 1.30, HW, .80, "visor", "Visor in the right side")
    sside(1, [(.62, 1.30), (.82, 1.30), (.82, 1.395), (.62, 1.395)], HW, .74, "visor")
    sbox(-1, .44, .78, 1.15, 1.17, HW, .745, "paint", "Holder on the left side")
    # ------------------------------------------------------------------ left side: tools and towing cable
    gy = guard_y
    if kind != "a":
        rod((-1.10, gy(-1.10) + .03, -.845), (.46, gy(.46) + .03, -.985), .04, "wood", "Pickaxe")
        rod((.40, gy(.4) + .035, -1.03), (.52, gy(.5) + .035, -.82), .05, "steel")
        rod((-1.62, gy(-1.62) + .03, -.86), (-.75, gy(-.75) + .03, -.98), .035, "wood", "Shovel")
        rod((-1.90, gy(-1.90) + .03, -.82), (-1.64, gy(-1.64) + .03, -.858), .20, "steel", h=.02)
    rod((-1.15, gy(-1.15) + .02, -1.035), (.20, gy(.2) + .02, -1.035), .028, "steel", "Crowbar")
    rod((-.20, gy(-.2) + .07, -.80), (.38, gy(.38) + .07, -.80), .045, "wood", "Hammer")
    box(.36, .46, gy(.4) + .02, gy(.4) + .12, -.86, -.74, "steel")
    cable = [(.50, 1.37), (.53, 1.22), (.40, 1.13), (-.20, 1.13), (-.42, 1.24), (-.46, 1.37), (-.30, 1.30), (.0, 1.20), (.32, 1.28), (.50, 1.37)]
    for i, (p, q) in enumerate(zip(cable, cable[1:])):
        rod((p[0], p[1], -.735 - .02 * (i > 5)), (q[0], q[1], -.735 - .02 * (i > 5)), .035, "cable", "Towing cable")
    # ------------------------------------------------------------------ right side: tool box with the jack on it, a second box
    side([(-.66, 1.05), (-.125, 1.06), (-.125, 1.24), (-.66, 1.235)], .72, 1.065, "toolbox", "Tool box")
    q = [(-.67, 1.235, .72), (-.115, 1.24, .72), (-.115, 1.315, .72), (-.67, 1.31, .72), (-.67, 1.235, 1.075), (-.115, 1.24, 1.075), (-.115, 1.245, 1.075), (-.67, 1.24, 1.075)]
    add(P8(q, "toolbox"))
    rod((-.72, 1.345, .775), (-.02, 1.35, .775), .085, "steel", "Jack", h=.065)
    cyl((-.34, 1.365, .775), (-.34, 1.43, .775), .055, .045, 6, "steel")
    box(-.02, .09, 1.27, 1.40, .72, .85, "block", "Wooden block for the jack")
    box(-.105, .245, gy(0) - .005, gy(0) + .095, .735, 1.05, "gripbox", "Box of the ice grips")
    # ------------------------------------------------------------------ rear plate
    XR = lambda y: -2.325 + (y - .38) * .1986
    nr = np.array((-.981, .195, 0))
    c = np.array((XR(.68), .68, 0))
    cyl(c, c + nr * .02, .29, .285, 12, "fan38", "Plate over the cooling fan", flat=1)
    for s in LR:
        cyl((XR(.72) + .01, .72, s * .60), (XR(.72) - .075, .72, s * .60), .06, .055, 6, "cast", "Track tensioners", flat=1)
        rod((XR(.55), .56, s * .43), (XR(.55) - .07, .56, s * .43), .04, "paint", "Towing hooks at the rear", h=.07)
        rod((XR(.55) - .065, .58, s * .43), (XR(.55) - .065, .47, s * .43), .035, "steel")
    rod((XR(.56), .555, 0), (XR(.56) - .10, .555, 0), .08, "cast", "Tow coupling", h=.06)
    rod((XR(.56) - .08, .62, 0), (XR(.56) - .08, .46, 0), .045, "steel")
    # ------------------------------------------------------------------ suspension: two leaf springs a side
    for s in LR:
        for m in ((AX[0] + AX[1]) / 2, (AX[2] + AX[3]) / 2):
            sside(s, [(m - .15, .35), (m + .15, .35), (m + .07, .60), (m - .07, .60)], HW, .82, "cast", "Brackets of the springs")
            sbox(s, m - .07, m + .07, .56, .695, HW, .835, "cast")
            for k in LR:
                o = [(m, .585), (m + k * .25, .57), (m + k * .25, .645), (m, .675)], [(m + k * .25, .57), (m + k * .50, .51), (m + k * .50, .54), (m + k * .25, .645)]
                for q in o:
                    sside(s, q if k > 0 else [q[1], q[0], q[3], q[2]], .73, .82, "spring", "Leaf springs")
                sside(s, [(m + k * .20, .33), (m + k * .44, .345), (m + k * .44, .49), (m + k * .20, .47)][::1 if k > 0 else -1], .755, .80, "cast", "Arms of the wheels")
        cyl((SP[0], SP[1], s * HW), (SP[0], SP[1], s * .80), .20, .17, 8, "cast", "Final drives")
        for c in ROLLERS:
            cyl((*c, s * HW), (*c, s * .87), .075, .04, 6, "cast", "Axles of the return rollers")
        cyl((*ID, s * HW), (*ID, s * .79), .09, .08, 6, "cast", "Axle of the idler")

    # ------------------------------------------------------------------ turret
    t.section("turretModel")
    YT = lambda x: R - max(0, -.49 - x) * .195  # the roof falls away behind
    ring = [(x0, w0, x1, w1) if i < 6 else (x0 + thick * (i - 6), w0, x1 + thick * (i - 6), w1) for i, (x0, w0, x1, w1) in enumerate(RING)]
    for i, ((x0, w0, u0, v0), (x1, w1, u1, v1)) in enumerate(zip(ring, ring[1:])):
        q = [(x0, B, -w0), (x1, B, -w1), (u1, YT(u1), -v1), (u0, YT(u0), -v0), (x0, B, w0), (x1, B, w1), (u1, YT(u1), v1), (u0, YT(u0), v0)]
        add(P8(q, "paint"), "Turret walls", shell=i, rows=dict(t=turret_rows[0], b=10, s=turret_rows[1]) if i == 6 else dict(f=turret_rows[2], k=turret_rows[2]) if i == 5 else {}, riv="tbs" + ("k" if i in (1, 2, 5, 6) else "") + ("f" if i == 6 else ""))
    cyl((0, RY - .005, 0), (0, B + .055, 0), .69, .675, 16, "collar", "Turret ring")
    if kind not in "ab":  # keeps splinters out of the gap below the turret
        w = .775 if sides else .755
        t.section("bodyModel")
        cyl((0, RY - .005, 0), (0, RY + .032, 0), w, w - .03, 16, "paint", "Guard of the turret ring", ring38=1)
        t.section("turretModel")
    face = lambda y: .66 + thick - (y - B) * .1667
    # cupola with four visors
    cyl((CX, R - .01, CZ), (CX, 2.175, CZ), .315, .31, 12, "cupola38", "Commander's cupola")
    for k, (dx, dz) in enumerate(((1, 0), (0, 1), (-1, 0), (0, -1))):
        w, d = (.15, .395) if k == 0 else (.105, .385)
        f = lambda r, y, a: (CX + dx * r - dz * a, y, CZ + dz * r + dx * a)
        y1 = 2.175 if k == 0 else 2.115
        q = [f(.20, R - .01, -w), f(d, R - .01, -w), f(d, y1, -w), f(.20, 2.175, -w), f(.20, R - .01, w), f(d, R - .01, w), f(d, y1, w), f(.20, 2.175, w)]
        add(P8(q, "slit"), "Visors of the cupola", out=(dx, 0, dz))
    # periscope
    cyl((.295, R - .005, -.39), (.295, R + .05, -.39), .065, .05, 6, "cast", "Periscope")
    cyl((.295, R + .05, -.39), (.295, 2.16, -.39), .042, .04, 6, "cast")
    if kind == "a":
        cyl((.295, 2.16, -.39), (.295, 2.205, -.39), .02, .02, 4, "steel")
    else:
        cyl((.295, 2.16, -.39), (.295, 2.235, -.39), .055, .055, 6, "cast")
    cyl((.34, R - .005, .10), (.34, R + .012, .10), .06, .055, 6, "paint", "Cover of the signal port", flat=1)
    if kind != "a":
        rod((-.56, 1.99, -.43), (-.38, 1.995, -.475), .025, "paint", "Handle", h=.035)
        side([(face(1.95), 1.945), (face(1.95) + .03, 1.94), (face(1.95) + .03, 1.948), (face(1.95), 1.955)], -.42, .46, "paint", "Rain strip above the sights")
    # front: cheeks of the gun, visor of the gunner, ball mount
    for s in LR:
        for y0, y1, a, b in ((1.595, 1.68, .665, .715), (1.68, 1.84, .715, .715), (1.84, 1.925, .715, .675)):
            sside(s, [(.55, y0), (a + thick, y0), (b + thick, y1), (.55, y1)], .092, .122, "cast", "Cheeks of the gun")
    side([(face(1.69) - .02, 1.69), (face(1.69) + .035, 1.69), (face(1.77) + .035, 1.77), (face(1.77) - .02, 1.77)], -.34, -.18, "visor", "Visor of the gunner")
    side([(face(1.77) - .02, 1.77), (face(1.77) + .035, 1.77), (face(1.81) + .01, 1.81), (face(1.81) - .02, 1.81)], -.34, -.18, "visor")
    cyl((face(1.75) - .03, 1.745, .33), (face(1.75) + .022, 1.753, .33), *((.125, .115) if straight else (.15, .14)), 10, "cast" if straight else "ring", "Ball mount of the coaxial MG", flat=1)
    # ------------------------------------------------------------------ hatch of the commander, hinged at the rear
    t.section("turretDoorCloseModel")
    cyl((CX, 2.17, CZ), (CX, 2.195, CZ), .30, .295, 12, "lid38", "Hatch of the cupola, closed", flat=1)
    box(CX - .25, CX - .15, 2.19, 2.225, CZ - .06, CZ + .06, "paint")
    for x, z in ((.10, -.13), (.06, .15)):
        rod((CX + x - .04, 2.215, CZ + z), (CX + x + .04, 2.215, CZ + z), .022, "paint", h=.035)
    t.section("turretDoorOpenModel")
    cyl((CX - .315, 2.48, CZ), (CX - .34, 2.48, CZ), .30, .295, 12, "lid38", "Hatch of the cupola, open", flat=1)
    box(CX - .36, CX - .28, 2.16, 2.21, CZ - .06, CZ + .06, "paint")
    cyl((CX, 2.165, CZ), (CX, 2.181, CZ), .255, .255, 12, "hole", flat=1)

    # ------------------------------------------------------------------ gun
    t.section("barrelModel")
    k = thick
    for y0, y1, a, b in ((1.63, 1.70, .625, .665), (1.70, 1.83, .665, .665), (1.83, 1.90, .665, .625)):
        side([(.52, y0), (a + k, y0), (b + k, y1), (.52, y1)], -.09, .09, "mantlet", "Mantlet")
    for y0, y1, a, b, w in ((1.645, 1.69, .76, .80, .045), (1.69, 1.79, .80, .775, .068), (1.79, 1.885, .775, .71, .055)):
        side([(.64, y0), (a + k, y0), (b + k, y1), (.64, y1)], -w, w, "cast", "Casing of the gun")
    cyl((.66, 1.835, 0), (.86 + k, 1.835, 0), .052, .052, 8, "cast", "Recoil brake")
    cyl((.86 + k, 1.835, 0), (.90 + k, 1.835, 0), .052, .028, 8, "cast")
    CO = np.array((.655 + k, 1.75, .33))

    machine_gun(t, CO)
    t.section("animBarrelModel")
    collar = kind in "abcd"
    cyl((.74 + k, GY, 0), (1.30, GY, 0), .049, .044, 8, "barrel", "3.7 cm KwK 38(t) L/47.8")
    cyl((1.30, GY, 0), (1.77 if collar else 1.875, GY, 0), .044, .040, 8, "barrel", bore=not collar)
    if collar:
        cyl((1.77, GY, 0), (1.835, GY, 0), .050, .050, 8, "barrel", "Muzzle")
        cyl((1.835, GY, 0), (1.875, GY, 0), .036, .036, 8, "barrel", bore=1)
    # ------------------------------------------------------------------ bow machine gun
    t.section("gunModel")
    machine_gun(t, MG + (.005, 0, 0))
    # ------------------------------------------------------------------ running gear
    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for x in AX:
            w((x, WY), .85, .985, WR, WR, 16, "wheel38", "Road wheels")
            w((x, WY), .985, 1.005, .31, .14, 12, "dish")
            w((x, WY), 1.005, 1.02, .085, .07, 8, "hub")
        for c in ROLLERS:
            w(c, .866, .948, .111, .111, 8, "roller38", "Return rollers")
        w(SP, .975, 1.0, .315, .315, 16, "sprocket38", "Sprocket")
        w(SP, .835, .860, .315, .315, 16, "sprocket38")
        w(SP, .86, .975, .15, .15, 8, "dark")
        w(SP, 1.0, 1.02, .16, .10, 8, "hub2")
        w(ID, 1.0, 1.025, .269, .269, 12, "idler38", "Idler")
        w(ID, .79, .815, .269, .269, 12, "idler38")
        w(ID, .815, 1.04, .09, .08, 8, "hub2")

    t.section("rightTrackWheelModels")
    wheels(1)
    t.section("leftTrackWheelModels")
    wheels(-1)
    # ------------------------------------------------------------------ track link, left side: inwards is +z, the wheels are at -y (see Model.links)
    t.section("fancyTrackModel")
    w = 2.34
    link = lambda q, mat, note="": add(Part(q, mat, 1), note)
    prism = lambda x0, x1, x2, x3, y0, y1, z0, z1: [(x0, y0, z0), (x1, y0, z0), (x2, y1, z0), (x3, y1, z0), (x0, y0, z1), (x1, y0, z1), (x2, y1, z1), (x3, y1, z1)]
    link(prism(-.80, .80, .68, -.68, -.32, .16, -w, w), "link", "Track link: plate, bar that grips the ground, two guide horns")
    link(prism(-.34, .34, .18, -.18, .16, .56, -w + .1, w - .1), "linkbar")
    for z in (-1.36, 1.36):
        link(prism(-.16, .16, .46, -.46, -1.35, -.30, z - .14, z + .14), "horn")

    extras(kind, SimpleNamespace(**{k: v for k, v in locals().items()}))
    tr = path()
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), mg=MG, muzzle=1.875, cupola=(CX, CZ), states=(None,), low=B,
                           number=(-.44, 1.74, .50), marks=((-1, (.84, 1.285, .085)), (1, (.43, 1.285, .085))), path=tr, links=lambda: t.links(tr, PITCH, TZ))


def extras(kind, e):
    """What only some versions had: aerials, lights, silencer, spare links, smoke candles."""
    t, box, side, rod, cyl, sbox, sside, gy = e.t, e.box, e.side, e.rod, e.cyl, e.sbox, e.sside, guard_y
    t.section("bodyModel")
    k = e.thick

    # lamp on the right guard
    cyl((.99, 1.23, .80), (1.06, 1.23, .80), .065, .075, 8, "lamp", "Lamp on the right", lens=1)
    rod((1.02, gy(1.0), .80), (1.02, 1.19, .80), .035, "steel")
    # ---------------- aerials
    if kind == "a":  # a tube along the left side as second aerial
        rod((1.065, 1.29, -.76), (.98, 1.29, -.985), .045, "paint", "Aerial along the side")
        rod((.99, 1.29, -.985), (-2.26, 1.29, -.985), .045, "paint")
        rod((-2.24, 1.29, -.985), (-2.24, .98, -.985), .035, "paint")
    if kind in "abc":
        cyl((1.06, 1.10, -.77), (1.06, 1.24, -.77), .065, .06, 8, "cast", "Foot of the aerial")
        cyl((1.06, 1.24, -.77), (1.06, 1.33, -.77), .06, .02, 8, "cast")
        rod((1.06, 1.33, -.77), (1.06, 4.33, -.77), .018, "rod")
    else:  # German one with a foot of rubber
        x, z = (1.06, -.77) if kind in "ds" else (1.22, -.66)
        box(x - .05, x + .05, 1.215, 1.24, z - .05, z + .05, "steel", "Foot of the aerial")
        if kind in "ds":
            rod((x, 1.235, z), (x, 1.235, -HW), .05, "steel")
        else:
            rod((x, 1.225, z), (1.09, 1.225, z), .05, "steel")
            cyl((1.10, 1.30, -.69), (1.19, 1.30, -.69), .03, .025, 6, "cast", "Cover of the cable")
        cyl((x, 1.24, z), (x, 1.36, z), .04, .022, 8, "dark")
        rod((x, 1.36, z), (x, 3.36, z), .018, "rod")
    # ---------------- rear: silencer, smoke candles, shovel and pickaxe
    low = kind in "abcd"
    x, y = (-2.325, 1.02) if low else (-2.275, 1.205)
    cyl((x, y, -.55), (x, y, .40), .105, .105, 10, "exhaust", "Silencer", flat=1)
    if low:
        rod((x, y, .40), (x, y, .56), .07, "exhaust")
        rod((x, y, .56), (-2.10, 1.0, .64), .08, "exhaust")
        rod((x, y, -.55), (x, y, -.63), .055, "exhaust")
        rod((x, y - .02, -.63), (x - .01, y + .19, -.63), .055, "exhaust")
    else:
        rod((x, y - .05, .33), (x + .03, 1.0, .50), .09, "exhaust")
        cyl((x + .03, 1.0, .47), (-2.13, .97, .68), .065, .065, 6, "exhaust")
        rod((x, y, -.55), (x, y, -.69), .05, "exhaust")
        rod((x, y - .02, -.69), (x, 1.385, -.69), .05, "exhaust")
    for z in (-.42, .28):
        side([(x + .02, y - .14), (-2.17, y - .16), (-2.14, y - .05), (x + .02, y - .09)], z - .02, z + .02, "paint", "Straps of the silencer")
    if not low:
        box(-2.525, -2.385, .83, 1.055, -.66, -.10, "paint", "Armoured box of the smoke candles")
        for z in (-.56, -.20):
            rod((-2.20, .90, z), (-2.39, .92, z), .04, "steel")
        for i in range(5):
            rod((-2.455, .74, -.58 + .10 * i), (-2.455, .83, -.58 + .10 * i), .07, "smoke")
    if kind == "a":
        R = lambda y: -2.325 + (y - .38) * .1986 - .045
        rod((R(.56), .56, -.56), (R(.84), .84, .50), .04, "wood", "Pickaxe")
        rod((R(.75), .75, .56), (R(.93), .93, .44), .05, "steel")
        rod((R(.84), .84, -.44), (R(.62), .62, .28), .04, "wood", "Shovel")
        rod((R(.62), .62, .28), (R(.54), .54, .54), .03, "steel", h=.17)
    # ---------------- lights
    if kind in "abcde":
        for s in LR:
            rod((-2.42, .97, s * .99), (-2.42, 1.11, s * .99), .05, "paint", "Rear lights", h=.05)
            sbox(s, -2.45, -2.43, 1.0, 1.09, .96, 1.02, "redlamp")
    else:
        box(-2.47, -2.40, .975, 1.06, -.98, -.80, "paint", "Convoy light", light=1)
        cyl((-2.42, 1.02, .93), (-2.47, 1.02, .93), .045, .045, 8, "redlamp", "Brake light", flat=1)
    if kind == "g":  # the covered driving light moved to the glacis
        light = (1.815, .868, -.60)
    else:
        light = (1.63, 1.145, -.90)
    if kind != "a":
        a, b, c = light
        cyl((a, b, c), (a, b + .09, c), .03, .03, 6, "paint", "Covered driving light")
        cyl((a, b + .09, c), (a, b + .18, c), .11, .075, 8, "paint", flat=1)
    if kind == "g":  # holders for spare links from November 1941 on
        spare_links(t, (-1.93, gy(-1.93) + .005, .90), (1, 0, 0), (0, 1, 0), 3)
        for s in LR:
            spare_links(t, (1.50, .975, s * .535), (.964, -.265, 0), (.265, .964, 0), 5)
        spare_links(t, (1.855, .675, 0), (0, 0, 1), (.97, -.243, 0), 7)
        for z in (-.34, .22):  # rails of the shutter over the air outlet
            side([(-2.16, 1.255), (-1.82, 1.36), (-1.82, 1.38), (-2.16, 1.275)], z - .015, z + .015, "paint", "Shutter of the air outlet")


def path():
    """Path of the track from front to rear over the ground and back over the return rollers and the rear wheels."""
    pts = []

    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    gy = WY - WR - TH
    up = [(x, y + .111 + TH) for x, y in ROLLERS] + [(x, WY + WR + TH) for x in AX[2:]]
    r, i, w = .315, .269 + TH, WR + TH
    low = lambda c, a: (c[0] + w * np.cos(np.radians(a)), WY + w * np.sin(np.radians(a)))
    front, rear = low((AX[0],), -52), low((AX[3],), -115)
    pts += arc(SP, r, tan(SP, r, up[0], -1) % 360, (tan(SP, r, front, 1) + 180) % 360 - 180, 10)
    pts += [front, low((AX[0],), -71), (AX[0], gy), (AX[3], gy), low((AX[3],), -103), rear]
    pts += arc(ID, i, tan(ID, i, rear, -1) % 360 - 360, tan(ID, i, up[-1], 1) % 360 - 360, 10)
    for a, b in zip(up[::-1], up[-2::-1]):
        sag = .012 * (b[0] - a[0]) ** 2
        pts += [a] + [(a[0] + (b[0] - a[0]) * v, a[1] + (b[1] - a[1]) * v - sag * 4 * v * (1 - v)) for v in (.25, .5, .75)]
    return pts + [up[0]]


if __name__ == "__main__":
    for name in KINDS:
        v = build(name)
        print("Ausf.", name.upper())
        v.tank.report(ignore=("rod",))
    P = np.array(v.path + v.path[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(v.links()) / 4 / 2, 1))
