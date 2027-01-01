"""Pz.Kpfw. I Ausf. A to F in metres: x forward from the turret axis, y above the ground, z to the right.

build("a") is the base, after the factory drawing 1512.35 and reference meshes. The Ausf. B is the same tank with a longer engine compartment, a fifth
road wheel, a raised idler and a muffler across the tail. The Ausf. C, D and F are new designs that share only name and crew: see kniepkamp.py.
Run this file to print the box count, size and links of all five.
"""
from types import SimpleNamespace

import numpy as np

from parts import LR, Tank, track, unit

KINDS = "abcdf"
TZ0 = .20  # the turret stands to the right of the middle
PITCH = 1.44  # length of a track link in units, 90 mm
TX, TY = .53, 1.497  # trunnions
TZ, TH = .835, .018  # middle of the track, half of the height of a link
WY, WR = .305, .265
SP = (1.69, .53)
HW = .635  # half width of the hull


def build(kind):
    """The model of one Ausführung and all that the paint and the class need to know of it."""
    if kind not in "ab":
        import kniepkamp
        return kniepkamp.build(kind)
    long = kind == "b"
    tank = Tank(units=16., ground=-10.)
    box, sbox, side, sside, hexa, slab, flap, rod, cyl, plan = (getattr(tank, k) for k in ("box", "sbox", "side", "sside", "hexa", "slab", "flap", "rod", "cyl", "plan"))

    # ------------------------------------------------------------------ hull
    glacis = lambda x: 1.115 - (x - .66) * .358
    FY = .957  # fenders
    tail = (-1.44, -1.86, .59, -1.97) if long else (-1.33, -1.49, .40, -1.66)  # end of the floor, knee and its height, rear plate
    side([(tail[0], .295), (1.10, .295), (1.10, FY), (tail[0], FY)], -HW, HW, "lower", "Lower hull")
    side([(tail[1], tail[2]), (tail[0], .295), (tail[0], FY), (tail[3], FY)], -HW, HW, "lower", "Lower hull")
    nose = [(1.10, .295), (1.61, .295), (1.80, glacis(1.80)), (1.10, glacis(1.10))]
    side(nose, -.35, .35, "paint", "Nose")
    for s in LR:  # housings of the final drives, which reach further forward than the middle
        outer = [(1.10, .295), (1.82, .36), (1.83, .68), (1.10, glacis(1.10))]
        hexa([(x, y, s * .35) for x, y in nose], [(x, y, s * .53) for x, y in outer], "paint", "Housings of the final drives")
        sside(s, outer, .53, HW)
        sside(s, [(1.82, .36), (1.885, .45), (1.89, .60), (1.83, .68)], .53, HW)
    at = lambda x, z: (x, glacis(x), z)
    N = unit((.358, 1, 0))
    slab([at(1.43, -.30), at(1.71, -.30), at(1.71, .30), at(1.43, .30)], N, -.01, .018, "hatch", "Hatch above the gearbox")
    for z in (-.20, .20):
        rod(at(1.44, z - .04) + N * .02, at(1.44, z + .04) + N * .02, .03, "steel", "Hinges")

    # superstructure: an octagon that leans inwards. Each ring: x, half width
    roof = 1.367
    W = lambda y: .93 - (y - FY) * .14 / (roof - FY)
    ring = lambda x0, w0, y0, x1, w1, y1: [(x0, y0, -w0), (x0, y0, w0), (x1, y1, w1), (x1, y1, -w1)]
    hexa(ring(-.34, W(FY), FY, -.34, W(roof), roof), ring(.31, W(FY), FY, .31, W(roof), roof), "paint", "Superstructure")
    hexa(ring(.31, W(1.115), 1.115, .31, W(roof), roof), ring(.66, .67, 1.115, .585, .64, roof), "paint", "Superstructure")
    hexa(ring(.31, W(FY), FY, .31, W(1.115), 1.115), ring(1.10, .665, FY, .66, .67, 1.115), "paint", "Foot of the superstructure")
    hexa(ring(-.34, W(FY), FY, -.34, W(roof), roof), ring(-.767, .66, FY, -.60, .63, roof), "paint", "Superstructure")
    # its plates as seen from outside: lower left, lower right, upper right, upper left
    front = [(.66, 1.115, -.67)[:2] + (.67,), (.66, 1.115, -.67), (.585, roof, -.64), (.585, roof, .64)]
    flap(front, .20, .585, .015, .165, .035, "cast", "Driver's visor")
    flap(front, .225, .56, .04, .14, .05, "visor", "Driver's visor")
    for s in LR:
        fore = [(.31, 1.115, s * W(1.115)), (.66, 1.115, s * .67), (.585, roof, s * .64), (.31, roof, s * W(roof))]
        aft = [(-.767, FY, s * .66), (-.34, FY, s * W(FY)), (-.34, roof, s * W(roof)), (-.60, roof, s * .63)]
        if s > 0:
            fore, aft = ([q[1], q[0], q[3], q[2]] for q in (fore, aft))
        flap(fore, -.125, .125, .06, .20, .025, "visor", "Visors of the superstructure")
        flap(aft, -.125, .125, .21, .35, .025, "visor", "Visors of the superstructure")
    door = [(-.34, FY, -W(FY)), (.31, FY, -W(FY)), (.31, roof, -W(roof)), (-.34, roof, -W(roof))]
    flap(door, -.255, .255, .03, .43, .018, "hatch", "Driver's door")
    plan([(-.27, -.80), (.24, -.80), (.24, -.46), (-.27, -.46)], roof - .01, roof + .018, "hatch", "Driver's door")
    for x in (-.16, .13):
        rod((x - .04, roof + .02, -.455), (x + .04, roof + .02, -.455), .035, "steel", "Hinges")
        flap(door, x + .015 - .03, x + .015 + .03, .05, .09, .035, "steel", "Hinges")

    # engine compartment
    EW = .645
    if long:
        deck = lambda x: 1.225 - (-.92 - x) * .067
        side([(-1.97, FY - .05), (-.60, FY - .05), (-.60, 1.225), (-1.97, deck(-1.97))], -EW, EW, "paint", "Engine compartment")
        side([(-.92, 1.30), (-.60, 1.30), (-.60, roof), (-.92, 1.342)], -EW, EW, "paint", "Roof above the air outlet")
        box(-.89, -.60, 1.20, 1.31, -EW + .03, EW - .03, "grille", "Air outlet")
        for s in LR:
            sbox(s, -.92, -.60, 1.20, 1.31, EW - .035, EW)
        on = lambda x0, x1, z0, z1, t, mat, note: side([(x0, deck(x0) - .01), (x1, deck(x1) - .01), (x1, deck(x1) + t), (x0, deck(x0) + t)], z0, z1, mat, note)
        for z0, z1 in ((-.40, -.03), (.03, .40)):
            on(-1.53, -.98, z0, z1, .045, "louvre", "Hoods above the engine")
        on(-1.91, -1.62, .10, .56, .012, "grille", "Air intake")
        on(-1.91, -1.62, -.56, -.10, .016, "hatch", "Hatches of the engine deck")
        for s in LR:
            on(-1.50, -1.06, *sorted((s * .44, s * .61)), .016, "hatch", "Hatches of the engine deck")
        cyl((-1.76, deck(-1.76), -.0), (-1.76, deck(-1.76) + .03, .0), .045, .045, 8, "lid", "Filler cap")
    else:
        deck = lambda x: 1.222 - (-.64 - x) * .148
        side([(-1.66, FY - .05), (-.60, FY - .05), (-.60, deck(-.60)), (-1.63, deck(-1.63))], -EW, EW, "paint", "Engine compartment")
        on = lambda x0, x1, z0, z1, t, mat, note: side([(x0, deck(x0) - .01), (x1, deck(x1) - .01), (x1, deck(x1) + t), (x0, deck(x0) + t)], z0, z1, mat, note)
        on(-1.09, -.70, -.33, .33, .02, "hatch", "Hatches of the engine deck")
        on(-1.60, -1.17, -.30, .30, .03, "grille", "Air outlet")
        for s in LR:
            on(-1.09, -.70, *sorted((s * .40, s * .60)), .02, "hatch", "Hatches of the engine deck")
            cyl((-1.53, deck(-1.53) - .01, s * .45), (-1.53, deck(-1.53) + .03, s * .45), .06, .06, 8, "lid", "Filler caps")
    for x, z in ((-.70, -.24), (-.70, .24)):
        if not long:
            rod((x, deck(x) + .03, z - .05), (x, deck(x) + .03, z + .05), .03, "steel", "Hinges")

    # fenders
    FR = -1.98 if long else -1.70
    bow = [(1.76, FY), (1.93, .925), (2.045, .80), (2.105, .615)]
    for s in LR:
        sbox(s, FR, 1.76, FY - .006, FY + .008, HW, 1.01, "guard", "Fenders")
        sbox(s, FR, 1.76, FY - .055, FY - .006, .998, 1.01, "guard")
        for (xa, ya), (xb, yb) in zip(bow, bow[1:]):
            sside(s, [(xa - .012, ya - .012), (xb - .012, yb - .012), (xb, yb), (xa, ya)], HW, 1.01, "guard", "Front fenders")
        sside(s, [(1.76, FY - .055), (1.90, .87), (1.93, .925), (1.76, FY)], .998, 1.01, "guard")
        sside(s, [(1.90, .87), (1.99, .77), (2.045, .80), (1.93, .925)], .998, 1.01, "guard")
        sside(s, [(1.99, .77), (2.05, .615), (2.105, .615), (2.045, .80)], .998, 1.01, "guard")
        end = (-2.28, .63) if long else (-1.92, .56)
        mid = (-2.13, .80) if long else (-1.81, .78)
        sside(s, [(mid[0], mid[1]), (mid[0] + .014, mid[1] - .004), (FR + .01, FY - .006), (FR, FY + .006)], HW + .03, 1.01, "guard", "Rear flaps")
        sside(s, [end, (end[0] + .014, end[1]), (mid[0] + .014, mid[1] - .004), mid], HW + .03, 1.01, "guard", "Rear flaps")

    # front: lamps, horn, tow cable, hooks
    for s in LR:
        tank.lamp((1.70, FY, s * .83), .075, .05, .08, "Side lamps")
        rod((1.84, .50, s * .25), (1.66, .50, s * .25), .05, "steel", "Tow hooks", h=.10)
        rod((1.845, .45, s * .25 - .05), (1.845, .45, s * .25 + .05), .03, "steel")
    tank.lamp(at(1.33, 0), .15, .085, .13)
    rod((1.50, FY + .03, -.93), (1.50, FY + .03, -.80), .07, "steel", "Horn")
    hooks = [at(1.20, z) + N * .03 for z in (-.44, .44)]
    c = lambda x, z: at(x, z) + N * .025
    tank.rope([hooks[0], c(1.45, -.42), c(1.66, -.28), c(1.76, -.10), c(1.76, .10), c(1.66, .28), c(1.45, .42), hooks[1]], .026)
    for h in hooks:
        rod(h - N * .03, h + N * .03, .05, "steel", "Hooks of the tow cable")

    # tools and the aerial, which folds down into a wooden trough on the right fender
    y = FY + .012
    rod((.62, y + .05, .90), (-.66, y + .05, .90), .05, "wood", "Trough of the aerial", h=.05)
    rod((.70, y - .01, .90), (.70, y + .13, .90), .07, "steel", "Foot of the aerial")
    rod((.70, y + .10, .90), (-.62, y + .085, .90), .018, "rod", "Aerial")
    rod((1.50, y + .02, -.96), (.52, y + .02, -.96), .028, "wood", "Shovel")
    plan([(1.48, -1.0), (1.68, -.98), (1.68, -.94), (1.48, -.89)], y, y + .02, "steel")
    rod((1.42, y + .02, .96), (.36 + .5, y + .02, .96), .028, "steel", "Crowbar")
    rod((1.35, y + .035, .74), (1.05, y + .035, .74), .07, "wood", "Hammer", h=.03)
    box(1.05, 1.13, y, y + .06, .68, .80, "steel")
    if long:
        R = .095
        c = np.array((-2.065, 1.045, 0))
        tank.cyl(c + (0, 0, -.10), c + (0, 0, .62), R, R, 10, "muffler", "Muffler")
        tank.cyl(c + (0, 0, -.10), c + (0, 0, -.20), R * 1.12, R * .6, 10, "exhaust", "Muffler")
        rod(c + (0, 0, .60), c + (.0, 0, .72), .07, "exhaust")
        rod(c + (.0, 0, .71), c + (-.06, -.03, .90), .06, "exhaust", "Exhaust pipe")
        rod(c + (.05, .0, -.16), c + (.12, 0, -.16), .07, "exhaust")
        cyl((-1.86, y + .065, -.84), (-1.55, y + .065, -.84), .06, .06, 8, "bottle", "Fire extinguisher")
        box(-1.60, -1.34, y, y + .07, .74, .94, "steel", "Jack")
        rod((-1.47, y + .09, .84), (-1.30, y + .09, .84), .09, "steel", "Jack")
        box(-1.25, -1.0, y, y + .12, .72, .96, "wood", "Jack block")
        box(-1.36, -.98, y, y + .13, -.97, -.72, "bin", "Tool box")
    else:
        for s in LR:
            c = np.array((-1.35, FY + .105, s * .845))
            cyl(c + (.24, 0, 0), c + (-.22, 0, 0), .095, .095, 10, "muffler", "Mufflers")
            cyl(c + (-.22, 0, 0), c + (-.28, 0, 0), .085, .05, 8, "exhaust")
            cyl(c + (-.28, 0, 0), c + (-.34, -.01, s * .0), .03, .03, 6, "exhaust", "Exhaust pipes", flame=1)
            rod(c + (.23, 0, 0), c + (.34, .0, s * -.04), .06, "exhaust")
            rod(c + (.33, 0, s * -.03), c + (.33, .02, s * -.215), .06, "exhaust")
        box(-.94, -.70, y, y + .12, -.96, -.74, "wood", "Jack block")
    # tail
    x = tail[1] + (.10 if long else -.06)
    rod((x + .04, .52, 0), (x - .10, .50, 0), .14, "steel", "Tow coupling", h=.05)
    rod((x - .09, .44, 0), (x - .09, .57, 0), .05, "steel")
    sbox(-1, FR - .01, FR + .04, y, y + .07, .72, .80, "lamp", "Tail lamp")

    # ------------------------------------------------------------------ turret
    tank.section("turretModel")
    B, T = roof + .004, 1.716
    top = lambda u: T - max(0., u - .195) * .195
    half = [(.557, .375, .528, .345), (.13, .545, .12, .435), (-.16, .533, -.12, .415), (-.385, .405, -.295, .315), (-.52, .20, -.40, .155), (-.557, .06, -.427, .045)]
    faces = []
    for (x0, w0, u0, v0), (x1, w1, u1, v1) in zip(half, half[1:]):
        q = [(x0, B, w0), (x1, B, w1), (u1, top(u1), v1), (u0, top(u0), v0)]
        hexa([(a, b, -c + TZ0) for a, b, c in q], [(a, b, c + TZ0) for a, b, c in q], "paint", "Turret", tw=1)
        faces.append(q)
    cyl((0, roof - .01, TZ0), (0, roof + .005, TZ0), .575, .575, 12, "hole", "Turret ring")

    def plate(i, s):
        """Plate i of the ring on side s as seen from outside."""
        a, b, c, d = ((x, y, s * z + TZ0) for x, y, z in faces[i])
        return [b, a, d, c] if s < 0 else [a, b, c, d]

    for s in LR:
        tank.inset(plate(0, s), .28, .72, .28, .64, .024, "visor", "Visors of the turret")
        flap(plate(3, s), -.085, .085, .13, .25, .022, "visor", "Visors of the turret")
        x = .532
        sside(1, [(x, 1.375), (x + .03, 1.375), (x + .015, 1.64), (x - .01, 1.64)], *sorted((TZ0 + s * .315, TZ0 + s * .365)), "paint", "Frame of the mantlet")
    side([(.515, 1.615), (.60, 1.60), (.575, 1.645), (.515, 1.66)], TZ0 - .345, TZ0 + .345, "paint", "Frame of the mantlet")
    side([(.53, 1.373), (.60, 1.373), (.60, 1.39), (.53, 1.395)], TZ0 - .345, TZ0 + .345, "paint", "Frame of the mantlet")
    for z in (-.20, .20):
        rod((.24, T - .01, TZ0 + z), (.24, T + .035, TZ0 + z), .045, "steel", "Vents and eyes of the roof")
    lid = lambda y0, y1: [((.12, .27), (-.20, .27)), ((-.20, .27), (-.37, .13))]
    for name in ("turretDoorCloseModel", "turretDoorOpenModel"):
        tank.section(name)
        k = np.radians(0 if name == "turretDoorCloseModel" else 105)

        def turn(x, y, z):
            """About the hinge in front of the hatch, upwards."""
            dx, dy = x - .12, y - T
            return .12 + dx * np.cos(k) + dy * np.sin(k), T - dx * np.sin(k) + dy * np.cos(k), z + TZ0

        for (x0, w0), (x1, w1) in lid(0, 0):
            q = [(x0, w0), (x1, w1), (x1, -w1), (x0, -w0)]
            hexa([turn(a, T - .006, b) for a, b in q], [turn(a, T + .022, b) for a, b in q], "hatch", "Turret hatch")
        for z in (-.17, .17):
            rod(turn(.12, T + .025, z - .04), turn(.12, T + .025, z + .04), .035, "steel", "Hinges")
        rod(turn(-.26, T + .03, -.06), turn(-.26, T + .03, .06), .02, "steel", "Handle")
        cyl(turn(-.04, T + .02, -.16), turn(-.04, T + .035, -.16), .05, .05, 8, "lid", "Signal port")

    # mantlet with the two machine guns. Their barrels are staggered, so that the gunner can change the magazines of both
    tank.section("barrelModel")
    R = .125
    arc = [(TX + R * np.cos(a), TY + R * np.sin(a)) for a in np.radians((-68, -34, 0, 34, 68))]
    for a, b in zip(arc, arc[1:]):
        side([(TX - .03, a[1]), a, b, (TX - .03, b[1])], TZ0 - .305, TZ0 + .305, "mantlet", "Mantlet")
    for z, tip in ((-.20, 1.07), (.26, .99)):
        m = np.array((TX + R, TY, TZ0 + z))
        cyl(m - (.03, 0, 0), m + (.03, 0, 0), .05, .04, 8, "mantlet", "Ball mounts of the MG 13")
        cyl(m, (tip - .09, TY, TZ0 + z), .0235, .0235, 6, "jacket", "MG 13")
        cyl((tip - .09, TY, TZ0 + z), (tip, TY, TZ0 + z), .014, .024, 6, "gun", "MG 13", muzzle=1)
    rod((TX + R - .02, TY + .02, TZ0 + .03), (TX + R + .025, TY + .02, TZ0 + .03), .05, "mantlet", "Gunsight", h=.05)

    # ------------------------------------------------------------------ running gear
    AX = [1.12, .555, -.105, -.67] + ([-1.32] if long else [])
    ID, IR = ((-1.916, .44), .285) if long else ((-1.385, .340), .300)
    rollers = [(.845, .715), (.215, .70), (-.41, .69), (-.95, .685)] if long else [(.83, .715), (.20, .695), (-.435, .675)]
    tank.section("bodyModel")
    for s in LR:
        for x, yr in rollers:
            tank.wheel((x, yr), s * .62, s * .79, .035, .035, 6, "steel", "Return rollers")
        # the first wheel swings by itself on a coil spring, the others in pairs below quarter springs that hang on an outer girder
        rod((AX[0], WY, s * .73), (.90, .46, s * .73), .06, "paint", "Swing arm of the first wheel", h=.09)
        cyl((1.075, .44, s * .72), (1.02, .74, s * .72), .048, .048, 8, "spring", "Coil spring")
        sbox(s, .96, 1.08, .72, .80, HW, .78)
        last = ID if not long else (AX[4], WY)
        x0, x1 = AX[1] + .02, last[0] - .02
        sbox(s, x1 + .30, x0 - .22, .275, .385, 1.005, 1.03, "girder", "Outer girder")
        sbox(s, x1 + .30, x0 - .22, .373, .385, .985, 1.03, "girder")
        sbox(s, x1 + .30, x0 - .22, .275, .287, .985, 1.03, "girder")
        sside(s, [(x0 - .25, .285), (x0, .26), (x0, .35), (x0 - .25, .375)], .93, 1.005, "girder", "Forks of the girder")
        sside(s, [(x1, last[1] - .045), (x1 + .32, .285), (x1 + .32, .375), (x1, last[1] + .045)], .93, 1.005, "girder", "Forks of the girder")
        pairs = ((AX[1], AX[2]), (AX[3], last[0]))
        for a, b in pairs:
            m = (a + b) / 2
            for z0, z1 in ((.715, .765), (.905, .955)):
                sside(s, [(b + .06, .33), (m, .40), (m, .47), (b + .06, .37)], z0, z1, "leaf", "Leaf springs")
                sside(s, [(m, .40), (a - .06, .33), (a - .06, .37), (m, .47)], z0, z1, "leaf", "Leaf springs")
            sbox(s, m - .05, m + .05, .36, .50, HW, 1.0, "paint", "Axles of the bogies")
    for s, name in ((1, "rightTrackWheelModels"), (-1, "leftTrackWheelModels")):
        tank.section(name)
        w = lambda c, z0, z1, r0, r1, n, mat, note=None: tank.wheel(c, s * z0, s * z1, r0, r1, n, mat, note, face=s)
        for x in AX:
            w((x, WY), .793, .877, WR, WR, 12, "tyre", "Road wheels")
            w((x, WY), .877, .905, .062, .045, 8, "hub", "Road wheels")
        w(ID, .795, .875, IR - TH, IR - TH, 12, "idler" if long else "tyre", "Idler")
        w(ID, .875, .91, .07, .05, 8, "hub", "Idler")
        w(SP, .815, .855, .30, .30, 12, "sprocket", "Drive sprocket")
        w(SP, .855, .905, .235, .195, 12, "drive", "Drive sprocket")
        w(SP, .70, .815, .15, .20, 8, "hub", "Drive sprocket")
        for c in rollers:
            w(c, .79, .87, .095, .095, 8, "roller", "Return rollers")
    tank.section("fancyTrackModel")
    # a skeleton link of cast steel: two bars, joined at the sides, with a pair of guide horns between which the wheels run
    tank.link((-.62, -.10, -.27, .22, -2.24, 2.24), "link", "Track link")
    tank.link((.16, .62, -.22, .30, -2.0, 2.0), "linkbar")
    tank.link((-.20, .24, -.22, .16, -1.55, 1.55), "link")
    for z in (-1.15, .85):
        tank.link((-.40, .30, -1.0, -.20, z, z + .30), "horn", "Guide horns")
    top = [(rollers[0][0] + .0, rollers[0][1] + .095 + TH)] + [(x, yy + .095 + TH) for x, yy in rollers[1:]]
    TR = track(SP, .295, ID, IR, (AX[0] + .05, None if not long else AX[-1] - .06), WY - WR - TH, top)
    return SimpleNamespace(kind=kind, tank=tank, parts=tank.parts(), TR=TR, PITCH=PITCH, TZ=TZ, TZ0=TZ0, trunnion=(TX, TY), turret=half, roof=roof, deck=deck,
                           links=lambda: tank.links(TR, PITCH, TZ))


if __name__ == "__main__":
    import sys
    for k in sys.argv[1] if len(sys.argv) > 1 else KINDS:
        p = build(k)
        P = np.array(p.TR + p.TR[:1])
        print("== Ausf.", k.upper(), "track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m")
        p.tank.report(ignore=("rod",))
        print("links per side", round(len(p.links()) / len(p.tank.sections["fancyTrackModel"]) / 2, 1))
