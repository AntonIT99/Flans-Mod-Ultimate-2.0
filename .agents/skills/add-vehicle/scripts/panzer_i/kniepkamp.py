"""The late Panzer I with interleaved wheels: the fast Ausf. C (VK 6.01), its planned successor Ausf. D (VK 6.02) and the heavy Ausf. F (VK 18.01).

Ausf. C and F follow reference meshes, photographs and published dimensions. The Ausf. D stayed on paper: it is the Ausf. C with the larger engine
compartment that its stronger engine would have needed, which is our own reconstruction.
"""
from types import SimpleNamespace

import numpy as np

from parts import LR, Tank, track


def interleaved(tank, AX, wy, wr, sprocket, rs, idler, ri, TZ, half):
    """Five twin wheels: the discs of the first, third and fifth run between those of the others. half: half width of the guide horn with its gap."""
    thick = .045
    for s, name in ((1, "rightTrackWheelModels"), (-1, "leftTrackWheelModels")):
        tank.section(name)

        def w(c, z0, z1, r0, r1, n, mat, note=None):
            tank.wheel(c, s * (TZ + z0), s * (TZ + z1), r0, r1, n, mat, note, face=s)

        for i, x in enumerate(AX):
            a = half if i % 2 == 0 else half + thick + .008
            mat = "spoked" if i % 2 == 0 else "dish"
            w((x, wy), -a - thick, -a, wr, wr, 12, "drum", "Road wheels")
            w((x, wy), a, a + thick, wr, wr, 12, mat, "Road wheels")
            w((x, wy), a + thick, a + thick + .04, .075, .05, 8, "hub", "Road wheels")
        w(idler, -half - thick, -half, ri, ri, 12, "drum", "Idler")
        w(idler, half, half + thick, ri, ri, 12, "spoked", "Idler")
        w(idler, half + thick, half + thick + .04, .07, .05, 8, "hub", "Idler")
        w(sprocket, -half - .05, half + .03, rs, rs, 12, "sprocket", "Drive sprocket")
        w(sprocket, half + .03, half + .09, rs * .86, rs * .55, 12, "drive", "Drive sprocket")


def fenders(tank, points, z0, z1, drop=.05, note="Fenders", t=.012):
    """Plates on both sides along a line of points from front to rear, with a turned-down outer border."""
    for s in LR:
        for (xa, ya), (xb, yb) in zip(points, points[1:]):
            tank.sside(s, [(xb, yb - t), (xa, ya - t), (xa, ya), (xb, yb)], z0, z1, "guard", note)
            if drop and abs(xa - xb) > abs(ya - yb) * 1.5:
                tank.sside(s, [(xb, yb - drop), (xa, ya - drop), (xa, ya - t), (xb, yb - t)], z1 - t, z1, "guard")


def ring(tank, half, TZ0, note="Turret"):
    """Turret walls from rows of x, half width and height, lowest row first."""
    for low, high in zip(half, half[1:]):
        for a, b, c, d in zip(low, low[1:], high[1:], high):
            q = [(x, y, w) for x, w, y in (a, b, c, d)]
            tank.hexa([(x, y, TZ0 - z) for x, y, z in q], [(x, y, TZ0 + z) for x, y, z in q], "paint", note, tw=1)


def doors(tank, hinge, angle, make):
    """Draws the hatch of the turret twice, closed and turned by angle about the hinge (x, y)."""
    for name, a in (("turretDoorCloseModel", 0), ("turretDoorOpenModel", angle)):
        tank.section(name)
        k = np.radians(a)

        def turn(x, y, z):
            dx, dy = x - hinge[0], y - hinge[1]
            return hinge[0] + dx * np.cos(k) - dy * np.sin(k), hinge[1] + dx * np.sin(k) + dy * np.cos(k), z

        make(turn)


def links(tank, width, pitch, horn):
    """A link with one guide horn in the middle, as on all late German light tanks."""
    w, p = width / 2, pitch / 2
    tank.link((-p * .88, p * .10, -.30, .22, -w, w), "link", "Track link")
    tank.link((p * .10, p * .88, -.22, .32, -w * .94, w * .94), "linkbar")
    tank.link((-p * .45, p * .45, -horn, -.20, -.28, .28), "horn", "Guide horn")


def build(kind):
    return heavy() if kind == "f" else fast(kind)


def fast(kind):
    """Ausf. C and D. Built about the middle of the reference mesh and moved to the turret axis at the end."""
    big = kind == "d"
    tank = Tank(units=16., ground=-10.)
    box, sbox, side, sside, hexa, flap, rod, cyl, plan, rope = (getattr(tank, k) for k in ("box", "sbox", "side", "sside", "hexa", "flap", "rod", "cyl", "plan", "rope"))
    HW, FY, roof, TZ0, AXIS = .56, 1.06, 1.40, .135, .065
    # ------------------------------------------------------------------ hull
    glacis = lambda x: 1.085 - (x - 1.165) * .362
    side([(-1.15, .215), (1.165, .215), (1.165, 1.085), (-1.15, 1.085)], -HW, HW, "lower", "Lower hull")
    side([(1.165, .215), (1.39, .215), (1.39, glacis(1.39)), (1.165, 1.085)], -HW, HW, "paint", "Nose")
    side([(1.39, .215), (1.755, .35), (1.925, .81), (1.39, glacis(1.39))], -HW, HW, "paint", "Nose")
    side([(-1.50, .355), (-1.15, .215), (-1.15, .90), (-1.70, .675)], -HW, HW, "lower", "Lower hull")
    rear = (-2.11, .78) if big else (-2.07, .77)
    high = (-1.99, 1.33) if big else (-1.95, 1.245)  # upper edge of the tail
    side([rear, (-.65, .50), (-.65, roof), high], -HW, HW, "paint", "Engine compartment")
    deck = lambda x: roof - (-.65 - x) * (roof - high[1]) / (-.65 - high[0])
    oct_ = lambda x0, w0, x1, w1: [(x0, FY, -w0), (x0, FY, w0), (x1, roof, w1), (x1, roof, -w1)]
    hexa(oct_(-.01, .79, -.01, .79), oct_(1.165, .66, 1.11, .66), "paint", "Superstructure")
    hexa(oct_(-.65, .70, -.65, .70), oct_(-.01, .79, -.01, .79), "paint", "Superstructure")
    front = [(1.165, FY, .66), (1.165, FY, -.66), (1.11, roof, -.66), (1.11, roof, .66)]
    flap(front, .09, .50, .055, .175, .055, "cast", "Driver's visor")
    flap(front, .13, .46, .075, .155, .07, "visor", "Driver's visor")
    for s in LR:
        q = [(-.01, FY, .79), (1.165, FY, .66), (1.11, roof, .66), (-.01, roof, .79)]
        q = [(x, y, s * z) for x, y, z in (q if s < 0 else [q[1], q[0], q[3], q[2]])]
        flap(q, *sorted((-s * .10 - .11, -s * .10 + .11)), .13, .25, .022, "visor", "Visors of the superstructure")
    # dome of the steering gear on the glacis, splash guard on the roof
    cyl((1.33, 1.00, .11), (1.33, 1.17, .11), .085, .075, 8, "paint", "Ventilator dome")
    side([(.99, roof - .005), (1.07, roof - .005), (1.035, roof + .04), (1.025, roof + .04)], -.64, .64, "paint", "Splash guard")
    rod((.02, roof + .012, -.58), (.50, roof + .012, -.58), .30, "hatch", "Driver's hatch", h=.025)
    for x in (.10, .42):
        rod((x - .04, roof + .03, -.735), (x + .04, roof + .03, -.735), .03, "steel", "Hinges")
    # engine deck, air intakes on its sides
    on = lambda x0, x1, z0, z1, t, mat, note: side([(x0, deck(x0) - .01), (x1, deck(x1) - .01), (x1, deck(x1) + t), (x0, deck(x0) + t)], z0, z1, mat, note)
    if big:
        on(-1.20, -.74, -.48, .48, .05, "grille", "Air outlet")
        on(-1.74, -1.26, -.48, -.03, .05, "louvre", "Hatches of the engine deck")
        on(-1.74, -1.26, .03, .48, .05, "louvre", "Hatches of the engine deck")
    else:
        on(-1.46, -.80, -.48, .48, .018, "grille", "Air outlet")
        on(-1.86, -1.67, -.40, .40, .018, "louvre", "Louvres of the engine deck")
    x0 = -1.62 if big else -1.34
    for s in LR:
        sside(s, [(x0, 1.15), (-.65, 1.23), (-.65, roof), (x0, deck(x0) + .02)], HW, .70, "louvre", "Air intakes")
        for x in (-1.25, -.88) if not big else (-1.50, -1.25, -.97):
            on(x - .05, x + .05, *sorted((s * .47, s * .55)), .03, "steel", "Hinges")
    y = lambda x, z: np.array((x, deck(x) + .035, z))
    loop = [(-1.55, .36), (-1.60, .44), (-1.78, .50), (-1.90, .40), (-1.93, 0), (-1.90, -.40), (-1.78, -.50), (-1.60, -.44), (-1.55, -.36)]
    rope([y(x, z) for x, z in loop], .03)
    # fenders
    edge = [(2.085, .83), (2.02, .925), (1.92, .99), (1.78, 1.03), (1.17, FY + .003), (-1.70, FY + .003)]
    fenders(tank, edge, HW, .97)
    fenders(tank, [(-1.69, FY), (-1.84, .90), (-2.02, .69)], HW + .07, .95, 0, "Rear flaps")
    # lamps, smoke dischargers, hooks
    for s in LR:
        tank.lamp((1.70, 1.03, s * .76), .15, .068, .13)
        rod((1.80, .84, s * .42), (1.97, .85, s * .42), .05, "steel", "Tow hooks", h=.09)
        rod((1.975, .78, s * .42), (1.975, .88, s * .42), .035, "steel")
        cyl((-1.55, .55, s * .60), (-1.69, .44, s * .60), .045, .045, 8, "steel", "Tensioner of the track")
    rod((1.60, .98, -.57), (1.72, 1.15, -.60), .025, "paint", "Notek lamp")
    hexa([(1.66, 1.13, -.66), (1.66, 1.13, -.53), (1.90, 1.16, -.53), (1.90, 1.16, -.66)], [(1.68, 1.215, -.645), (1.68, 1.215, -.545), (1.88, 1.20, -.54), (1.88, 1.20, -.65)], "notek", "Notek lamp")
    rod((1.50, 1.07, .75), (1.56, 1.24, .75), .05, "paint", "Smoke dischargers")
    for z, dz in ((.62, -.05), (.75, 0), (.88, .05)):
        cyl((1.50, 1.24, z), (1.67, 1.33, z + dz), .048, .048, 8, "launcher", "Smoke dischargers")
    rod((1.54, 1.25, .62), (1.54, 1.25, .88), .03, "paint")
    # boxes, cans and tools
    yy = FY + .006
    for x0, x1 in ((.60, .95), (.99, 1.42)):
        sbox(1, x0, x1, yy, 1.29, .71, .925, "bin", "Tool boxes")
    for s, x0 in ((-1, -.63), (1, -.87)):
        sbox(s, x0, x0 + .45, yy, yy + .33, .785, .945, "can", "Fuel cans")
        sbox(s, x0 + .05, x0 + .40, yy + .33, yy + .36, .84, .89, "can", "Fuel cans")
        for x in (x0 + .12, x0 + .33):
            sbox(s, x - .015, x + .015, yy, yy + .345, .78, .95, "steel", "Straps")
    box(.10, .36, yy, yy + .12, .80, .93, "steel", "Jack")
    rod((.16, yy + .15, .865), (.34, yy + .15, .865), .08, "steel", "Jack")
    rod((1.45, yy + .03, -.80), (.10, yy + .03, -.86), .028, "steel", "Crowbar")
    rod((.95, yy + .03, -.93), (.05, yy + .03, -.93), .03, "wood", "Shovel")
    plan([(.95, -.97), (1.17, -.97), (1.17, -.87), (.95, -.90)], yy, yy + .02, "steel")
    cyl((-.92, yy + .07, -.80), (-1.20, yy + .07, -.80), .06, .06, 8, "bottle", "Fire extinguisher")
    rod((-1.60, yy + .02, -.91), (-.95, yy + .02, -.93), .026, "wood", "Pickaxe")
    rod((-1.58, yy + .03, -.98 + .03), (-1.58, yy + .03, -.78), .05, "steel")
    # tail
    for z0, z1 in ((-.52, .52),) if not big else ((-.54, -.04), (.04, .54)):
        cyl((-1.80, .60, z0), (-1.80, .60, z1), .085, .085, 10, "muffler", "Mufflers")
        rod((-1.80, .58, z0 + .16), (-1.97, .54, z0 + .10), .055, "exhaust", "Exhaust pipe")
    (xl, yl), (xh, yh) = rear, high
    for a, b in ((.10, .46), (.54, .90)):  # spare links in two rows
        lo, hi = ((xl + (xh - xl) * k, yl + (yh - yl) * k) for k in (a, b))
        side([(lo[0] - .05, lo[1]), lo, hi, (hi[0] - .05, hi[1])], -.47, .47, "spare", "Spare links")
    for z in (-.30, .30):
        rod((xl - .05, yl + .02, z), (xh - .045, yh - .02, z), .03, "steel", "Holders of the spare links")
    rod((-1.55, .48, 0), (-1.72, .42, 0), .13, "steel", "Tow coupling", h=.05)
    sbox(-1, -1.72, -1.68, yy, yy + .09, .70, .80, "lamp", "Tail lamp")
    # ------------------------------------------------------------------ turret
    tank.section("turretModel")
    B, M, T = roof + .005, 1.61, 1.825
    half = [[(.62, .42, B), (.15, .60, B), (-.23, .60, B), (-.625, .40, B)], [(.595, .478, M), (.15, .52, M), (-.23, .52, M), (-.60, .47, M)],
            [(.565, .415, 1.75), (.15, .425, T), (-.23, .42, T), (-.565, .385, T)]]
    ring(tank, half, TZ0)
    cyl((-AXIS, roof - .01, TZ0), (-AXIS, roof + .006, TZ0), .58, .58, 12, "hole", "Turret ring")
    box(-.73, -.58, 1.47, 1.77, TZ0 - .15, TZ0 + .15, "bin", "Box on the turret")
    for s in LR:
        rod((.50, 1.68, TZ0 + s * .44), (.50, 1.70, TZ0 + s * .50), .05, "steel", "Lifting hooks")
        rod((-.50, 1.68, TZ0 + s * .42), (-.50, 1.70, TZ0 + s * .48), .05, "steel", "Lifting hooks")
        a, b, c, d = ((x, yh, TZ0 + s * w) for x, w, yh in (half[1][1], half[1][0], half[2][0], half[2][1]))
        q = [a, b, c, d] if s < 0 else [b, a, d, c]
        flap(q, -.08, .08, .03, .12, .02, "visor", "Vision ports of the turret")
    CX = -.20
    cyl((CX, T - .005, TZ0 + .02), (CX, T + .025, TZ0 + .02), .315, .315, 12, "cupola", "Cupola")
    cyl((CX, T + .025, TZ0 + .02), (CX, T + .075, TZ0 + .02), .20, .20, 8, "dark", "Cupola")
    for i in range(8):
        a = np.radians(22.5 + 45 * i)
        c, out = np.array((CX, T + .05, TZ0 + .02)), np.array((np.cos(a), 0, np.sin(a)))
        rod(c + out * .19, c + out * .275, .14, "periscope", "Periscopes of the cupola", h=.05)
    cyl((CX, T + .073, TZ0 + .02), (CX, T + .09, TZ0 + .02), .31, .31, 12, "cupola", "Cupola")
    cyl((CX, T + .09, TZ0 + .02), (CX, T + .093, TZ0 + .02), .19, .19, 10, "hole", "Cupola")

    def lid(turn):
        c, e = np.array((CX, T + .095, TZ0 + .02)), np.array((CX, T + .115, TZ0 + .02))
        u = np.array(turn(CX + 1, c[1], 0)) - turn(CX, c[1], 0)
        cyl(turn(*c), turn(*e), .205, .205, 12, "lid", "Hatch of the cupola", up=u)
        rod(turn(CX - .21, e[1], TZ0 - .05), turn(CX - .21, e[1], TZ0 + .09), .04, "steel", "Hinges", up=u)
        rod(turn(CX + .08, e[1] + .02, TZ0 - .03), turn(CX + .08, e[1] + .02, TZ0 + .07), .02, "steel", "Handle", up=u)

    doors(tank, (CX - .21, T + .10), 95, lid)
    tank.section("turretModel")
    a = np.array((-.50, T - .02, TZ0 - .33))
    cyl(a, a + (0, .08, 0), .04, .025, 6, "steel", "Foot of the aerial")
    rod(a + (0, .08, 0), a + (-.02, 1.35, 0), .016, "rod", "Aerial")
    # mantlet: a roller, thicker in the middle, with the EW 141 on the right and the MG 34 in its armoured sleeve on the left
    TX, TY = .585, 1.595
    tank.section("barrelModel")
    for r, z0, z1, n in ((.11, -.405, .405, 4), (.165, -.20, .21, 5)):
        arc = [(TX + r * np.cos(t), TY + r * np.sin(t)) for t in np.radians(np.linspace(-72, 72, n + 1))]
        for a, b in zip(arc, arc[1:]):
            side([(TX - .03, a[1]), a, b, (TX - .03, b[1])], TZ0 + z0, TZ0 + z1, "mantlet", "Mantlet")
    g, m = np.array((TX, TY, TZ0 + .085)), np.array((TX, TY, TZ0 - .10))
    cyl(g + (.14, 0, 0), g + (.215, 0, 0), .05, .035, 8, "mantlet", "Collar of the EW 141")
    cyl(m + (.14, 0, 0), m + (.34, 0, 0), .038, .036, 8, "sleeve", "Armoured sleeve of the MG 34")
    cyl(m + (.34, 0, 0), m + (.40, 0, 0), .018, .020, 6, "gun", "MG 34", muzzle=1)
    rod(m + (.13, .065, .06), m + (.17, .065, .06), .04, "mantlet", "Gunsight")
    tank.section("animBarrelModel")
    cyl(g + (.17, 0, 0), g + (.62, 0, 0), .025, .021, 8, "gun", "EW 141")
    cyl(g + (.62, 0, 0), g + (.93, 0, 0), .018, .018, 6, "gun", "EW 141")
    cyl(g + (.93, 0, 0), g + (1.05, 0, 0), .027, .027, 8, "gun", "Muzzle of the EW 141", muzzle=1)
    # ------------------------------------------------------------------ running gear
    tank.section("bodyModel")
    AX, WY, WR, TH, TZ = [.955, .515, .085, -.355, -.80], .372, .325, .019, .795
    SP, ID = (1.67, .585), (-1.475, .442)
    for s in LR:
        for x in AX:
            rod((x - .33, .32, s * .61), (x, WY, s * .61), .07, "paint", "Swing arms", h=.09)
        for x in (.56, -1.22):
            cyl((x, .87, s * .605), (x + .32, .43, s * .605), .05, .05, 8, "paint", "Shock absorbers")
        sside(s, [(1.53, .40), (1.80, .45), (1.84, .72), (1.53, .78)], HW, .66, "paint", "Final drives")
    interleaved(tank, AX, WY, WR, SP, .275, ID, .27, TZ, .022)
    top = [(.955, .735), (.515, .725), (.085, .722), (-.355, .722), (-.80, .728)]
    TR = track(SP, .30, ID, .27 + TH, (AX[0] + .05, AX[-1] - .05), WY - WR - TH, top, .004)
    P = np.array(TR + TR[:1])
    PITCH = round(np.hypot(*np.diff(P, axis=0).T).sum() * 16 / 89, 2)  # the late track had 89 links a side
    tank.section("fancyTrackModel")
    links(tank, .29 * 16, PITCH, .95)
    tank.shift(AXIS)
    TR = [(x + AXIS, yh) for x, yh in TR]
    return SimpleNamespace(kind=kind, tank=tank, parts=tank.parts(), TR=TR, PITCH=PITCH, TZ=TZ, TZ0=TZ0, trunnion=(TX + AXIS, TY), turret=half, roof=roof, deck=deck,
                           links=lambda: tank.links(TR, PITCH, TZ))


def heavy():
    """Ausf. F: 80 mm in front, wide tracks, two MG 34."""
    tank = Tank(units=16., ground=-10.)
    box, sbox, side, sside, hexa, slab, flap, rod, cyl, plan = (getattr(tank, k) for k in ("box", "sbox", "side", "sside", "hexa", "slab", "flap", "rod", "cyl", "plan"))
    HW, roof = .65, 1.60
    # ------------------------------------------------------------------ hull: a plain box of thick plates, without sponsons
    side([(-1.24, .34), (1.155, .34), (1.155, 1.25), (-1.24, 1.25)], -HW, HW, "lower", "Lower hull")
    side([(1.155, .34), (1.49, .34), (1.49, 1.161), (1.155, 1.25)], -HW, HW, "paint", "Nose")
    side([(1.49, .34), (1.765, .50), (1.98, 1.03), (1.49, 1.161)], -HW, HW, "paint", "Nose")
    side([(-.62, 1.25), (1.155, 1.25), (1.03, roof), (-.62, roof)], -HW, HW, "paint", "Superstructure")
    side([(-2.06, .81), (-.62, .81), (-.62, roof), (-1.96, 1.40)], -HW, HW, "paint", "Engine compartment")
    side([(-1.735, .515), (-1.24, .34), (-1.24, .90), (-1.87, .81)], -HW, HW, "lower", "Lower hull")
    deck = lambda x: roof - (-.62 - x) * .1493
    on = lambda x0, x1, z0, z1, t, mat, note: side([(x0, deck(x0) - .01), (x1, deck(x1) - .01), (x1, deck(x1) + t), (x0, deck(x0) + t)], z0, z1, mat, note)
    side([(-1.52, deck(-1.52) - .01), (-.76, deck(-.76) - .01), (-.83, deck(-.83) + .085), (-1.50, deck(-1.50) + .10)], -HW, HW, "hood", "Hood above the engine")
    for i in range(4):
        z = -.45 + .30 * i
        rod((-.80, 1.632, z - .10), (-.80, 1.632, z + .10), .035, "steel", "Hinges")
        rod((-1.525, 1.53, z - .10), (-1.525, 1.53, z + .10), .03, "dark", "Air outlets", h=.06)
    on(-1.90, -1.60, -.52, .52, .018, "louvre", "Louvres of the engine deck")
    # front plate with the large visor of the driver
    hexa([(1.15, 1.25, -.56), (1.27, 1.225, -.53), (1.19, 1.44, -.53), (1.06, 1.50, -.56)], [(1.15, 1.25, -.39), (1.27, 1.225, -.39), (1.19, 1.44, -.39), (1.06, 1.50, -.39)], "cast", "Armour of the driver's visor")
    hexa([(1.15, 1.25, -.03), (1.27, 1.225, -.03), (1.19, 1.44, -.03), (1.06, 1.50, -.03)], [(1.15, 1.25, .13), (1.27, 1.225, .10), (1.19, 1.44, .10), (1.06, 1.50, .13)], "cast", "Armour of the driver's visor")
    hexa([(1.13, 1.23, -.39), (1.235, 1.23, -.39), (1.15, 1.46, -.39), (1.04, 1.48, -.39)], [(1.13, 1.23, -.03), (1.235, 1.23, -.03), (1.15, 1.46, -.03), (1.04, 1.48, -.03)], "visor", "Driver's visor")
    sbox(1, .69, .79, roof - .005, roof + .07, -.55, .45, "paint", "Splash guard")
    for s in LR:
        # round hatches in the sides, grab rails and the armoured shock absorbers
        cyl((.21, 1.20, s * HW), (.21, 1.20, s * (HW + .055)), .27, .235, 12, "door", "Side hatches", up=(0, 1, 0))
        rod((.21 - .04, 1.20, s * (HW + .07)), (.21 + .10, 1.20, s * (HW + .07)), .03, "steel", "Handles")
        rod((-.03, 1.49, s * (HW + .08)), (.48, 1.49, s * (HW + .08)), .028, "steel", "Grab rails")
        rod((-.03, 1.38, s * (HW + .08)), (-.03, 1.50, s * (HW + .08)), .028, "steel", "Grab rails")
        rod((.48, 1.49, s * HW), (.48, 1.49, s * (HW + .09)), .028, "steel", "Grab rails")
        rod((-.03, 1.38, s * HW), (-.03, 1.38, s * (HW + .09)), .028, "steel", "Grab rails")
        for x0, x1, yt in ((.86, .91, 1.21), (-.655, -.74, 1.18)):
            rod((x0, yt, s * (HW + .065)), (x0 + (x1 - x0) * .45, yt - .22, s * (HW + .065)), .13, "cast", "Armoured shock absorbers", h=.15)
            cyl((x0 + (x1 - x0) * .4, yt - .2, s * (HW + .065)), (x1, .55, s * (HW + .065)), .042, .042, 8, "paint", "Shock absorbers")
        tank.eye((1.985, .99, s * .61 - .05), (1.985, .99, s * .61 + .05), (.02, -.17, 0), .03)
        rod((1.93, 1.0, s * .61 - .08), (1.93, 1.0, s * .61 + .08), .08, "steel", "Tow shackles")
        sside(s, [(1.50, .38), (1.84, .46), (1.90, .80), (1.50, .88)], HW, .76, "paint", "Final drives")
    # fenders in two pieces: the gap leaves room for the side hatches
    z0, z1 = HW + .005, 1.32
    fenders(tank, [(2.155, .90), (2.11, .99), (2.045, 1.055), (1.93, 1.105), (1.15, 1.262), (.80, 1.285)], z0, z1, .05, "Front fenders")
    fenders(tank, [(-.06, 1.265), (-.32, 1.21), (-1.84, 1.11), (-2.02, .86), (-2.19, .62)], z0, z1, .05, "Rear fenders")
    yr = lambda x: 1.21 - (-.32 - x) * .0658
    yf = lambda x: 1.262 - (x - 1.15) * .2
    for s in LR:
        for x, h in ((.85, 1.285), (-.40, yr(-.40)), (-1.78, yr(-1.78))):
            sside(s, [(x - .03, h - .01), (x + .03, h - .01), (x + .005, h + .055), (x - .005, h + .055)], z0, z1, "guard", "Ribs of the fenders")
        tank.lamp((1.62, yf(1.62), s * 1.0), .16, .078, .12)
    rod((1.88, 1.10, -.72), (1.88, 1.19, -.72), .03, "paint", "Notek lamp")
    hexa([(1.79, 1.15, -.80), (1.79, 1.15, -.64), (2.0, 1.15, -.64), (2.0, 1.15, -.80)], [(1.82, 1.215, -.775), (1.82, 1.215, -.665), (1.95, 1.205, -.665), (1.95, 1.205, -.775)], "notek", "Notek lamp")
    cyl((1.17, yf(1.17) + .085, .76), (1.50, yf(1.50) + .085, .76), .07, .07, 8, "bottle", "Fire extinguisher")
    u = lambda x, z, h=.03: (x, yr(x) + h, z)
    rod(u(-1.50, -.93), u(-.50, -.93), .03, "steel", "Crank of the starter")
    rod(u(-1.37, -.93), u(-1.37, -1.09), .03, "steel", "Crank of the starter")
    rod(u(-1.55, -.86), u(-.45, -.86), .035, "steel", "Crowbar")
    rod(u(-1.50, 1.01), u(-.70, 1.01), .03, "wood", "Shovel")
    plan([(-.72, .93), (-.48, .96), (-.48, 1.06), (-.72, 1.09)], yr(-.6), yr(-.6) + .025, "steel")
    rod(u(-1.20, 1.20), u(-.50, 1.20), .03, "wood", "Axe")
    rod(u(-.55, 1.24), u(-.55, 1.10), .07, "steel", "Axe", h=.03)
    sbox(-1, -1.45, -1.0, yr(-1.0) - .02, yr(-1.0) + .13, 1.05, 1.27, "bin", "Tool box")
    # tail: muffler, jack, tow coupling
    R = lambda y: -2.06 + (y - .81) * .17
    side([(R(1.0) - .22, .98), (R(1.0), 1.0), (R(1.30), 1.30), (R(1.30) - .20, 1.31)], -.06, .46, "muffler", "Muffler")
    rod((R(1.1) - .10, 1.05, .46), (R(1.1) - .10, .99, .58), .06, "exhaust", "Exhaust pipe")
    side([(R(1.12) - .13, 1.10), (R(1.12), 1.12), (R(1.26), 1.26), (R(1.26) - .12, 1.27)], -.52, -.25, "steel", "Jack")
    rod((R(.95) - .05, .96, -.56), (R(1.42) - .05, 1.42, -.56), .05, "steel", "Jack")
    for s in LR:
        tank.eye((-2.05, .92, s * .58 - .04), (-2.05, .92, s * .58 + .04), (-.05, -.13, 0), .03)
    rod((-2.0, .87, 0), (-2.17, .86, 0), .14, "steel", "Tow coupling", h=.06)
    sbox(-1, -1.87, -1.83, 1.11, 1.20, .78, .88, "lamp", "Tail lamp")
    # ------------------------------------------------------------------ turret
    tank.section("turretModel")
    B, T = roof + .004, 1.965
    low = [(.43, .515), (.13, .625), (-.10, .615), (-.36, .48), (-.53, .24), (-.58, .06)]
    up = [(.43, .485), (.13, .54), (-.08, .53), (-.31, .41), (-.455, .20), (-.495, .05)]
    half = [[(x, w, B) for x, w in low], [(x, w, T) for x, w in up]]
    ring(tank, half, 0.)
    cyl((0, roof - .01, 0), (0, roof + .006, 0), .47, .47, 12, "hole", "Turret ring")
    for s in LR:
        sside(s, [(.42, B), (.57, B), (.585, 1.94), (.42, T)], .475, .512, "paint", "Cheeks of the turret front")
        rod((.30, 1.90, s * .53), (.30, 1.96, s * .56), .05, "steel", "Lifting hooks")
    rod((-.50, 1.90, 0), (-.57, 1.91, 0), .05, "steel", "Lifting hooks")
    box(-.48, -.33, T - .005, T + .03, -.13, .13, "paint", "Ventilator")
    for x, z, a in ((.12, 0, 0), (.06, -.33, -38), (.06, .33, 38), (-.20, -.41, -80), (-.20, .41, 80)):
        d = np.array((np.cos(np.radians(a)), 0, np.sin(np.radians(a))))
        c = np.array((x, T + .03, z))
        rod(c - d * .045, c + d * .045, .15, "periscope", "Periscopes of the turret", h=.07)
        rod(c - d * .06 + (0, .045, 0), c + d * .07 + (0, .045, 0), .19, "paint", "Guards of the periscopes", h=.018)
    box(-.29, -.03, T - .003, T + .001, -.22, .22, "hole", "Hatch opening")

    def lid(turn):
        q = [(-.31, -.235), (-.01, -.235), (-.01, .235), (-.31, .235)]
        hexa([turn(a, T + .001, b) for a, b in q], [turn(a, T + .03, b) for a, b in q], "hatch", "Turret hatch")
        for z in (-.15, .15):
            rod(turn(-.31, T + .03, z - .05), turn(-.31, T + .03, z + .05), .04, "steel", "Hinges")
        rod(turn(-.08, T + .05, -.07), turn(-.08, T + .05, .07), .02, "steel", "Handle")

    doors(tank, (-.31, T + .01), 100, lid)
    TX, TY = .44, 1.785
    tank.section("barrelModel")
    r = .17
    arc = [(TX + r * np.cos(t), TY + r * np.sin(t)) for t in np.radians(np.linspace(-75, 75, 6))]
    for a, b in zip(arc, arc[1:]):
        side([(TX - .03, a[1]), a, b, (TX - .03, b[1])], -.47, .47, "mantlet", "Mantlet")
    for z in (-.235, .215):
        m = np.array((TX, TY, z))
        cyl(m + (.14, 0, 0), m + (.34, 0, 0), .055, .05, 8, "sleeve", "Armoured sleeves of the MG 34")
        cyl(m + (.34, 0, 0), m + (.48, 0, 0), .022, .022, 6, "jacket", "MG 34")
        cyl(m + (.48, 0, 0), m + (.545, 0, 0), .016, .022, 6, "gun", "MG 34", muzzle=1)
    rod((TX + .14, TY + .07, -.01), (TX + .19, TY + .07, -.01), .05, "mantlet", "Gunsight")
    # ------------------------------------------------------------------ running gear
    tank.section("bodyModel")
    AX, WY, WR, TH, TZ = [.865, .425, -.02, -.46, -.90], .41, .35, .03, 1.05
    SP, ID = (1.655, .625), (-1.595, .61)
    for s in LR:
        for x in AX:
            rod((x - .30, .42, s * .72), (x, WY, s * .72), .12, "paint", "Swing arms", h=.10)
            rod((x, WY, s * .76), (x, WY, s * .90), .10, "steel", "Axles")
    interleaved(tank, AX, WY, WR, SP, .30, ID, .275, TZ, .03)
    top = [(.865, .815), (.425, .792), (-.02, .79), (-.46, .792), (-.90, .815)]
    TR = track(SP, .325, ID, .275 + TH, (AX[0] + .05, AX[-1] - .05), WY - WR - TH, top, .003)
    PITCH = 2.08
    tank.section("fancyTrackModel")
    links(tank, .54 * 16, PITCH, 1.25)
    return SimpleNamespace(kind="f", tank=tank, parts=tank.parts(), TR=TR, PITCH=PITCH, TZ=TZ, TZ0=0., trunnion=(TX, TY), turret=half, roof=roof, deck=deck,
                           links=lambda: tank.links(TR, PITCH, TZ))
