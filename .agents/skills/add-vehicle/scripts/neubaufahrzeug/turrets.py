"""The two main turrets of the Neubaufahrzeug, in the coordinates of model.py: x from the middle of the hull."""
import numpy as np

from parts import LR, unit

X0, RING = .51, 1.895


def lids(tank, c, y, r, turn):
    """The cover of the cupola in two leaves that meet on a line through its middle and open to both sides. turn: direction of that line in degrees."""
    k = np.radians(turn)
    along, out = np.array((np.cos(k), 0, np.sin(k))), np.array((-np.sin(k), 0, np.cos(k)))
    for name, lift in (("turretDoorCloseModel", 0), ("turretDoorOpenModel", 100)):
        tank.section(name)
        a = np.radians(lift)
        for s in LR:
            def at(u, v, h):
                """u along the line, v away from it, h above the lid: swung up about the outer edge."""
                d, h = r - v, h
                return np.array((c[0], y, c[1])) + along * u + out * s * (r - d * np.cos(a) + h * np.sin(a)) + (0, d * np.sin(a) + h * np.cos(a), 0)

            for q in ([(-r, 0), (r, 0), (r * .72, r * .72), (-r * .72, r * .72)], [(-r * .72, r * .72), (r * .72, r * .72), (r * .38, r), (-r * .38, r)]):
                tank.hexa([at(u, v, -.004) for u, v in q], [at(u, v, .025) for u, v in q], "hatch", "Cupola hatch")
            tank.rod(at(-.06, .10, .04), at(.06, .10, .04), .022, "steel", "Handles")
            tank.rod(at(-.06, r, .01), at(.06, r, .01), .035, "steel", "Hinges")


def machine_gun(tank, m, length=.50):
    """The ball mount beside the guns with its machine gun, which a crewman of his own aims."""
    tank.section("gunModel")
    m = np.array(m, float)
    tank.cyl(m, m + (.085, 0, 0), .145, .115, 10, "cast", "Ball of the turret machine gun")
    tank.cyl(m + (.085, 0, 0), m + (.135, 0, 0), .115, .05, 10, "cast")
    tank.cyl(m + (.10, 0, 0), m + (length - .09, 0, 0), .021, .021, 6, "jacket", "Machine gun")
    tank.cyl(m + (length - .09, 0, 0), m + (length, 0, 0), .014, .022, 6, "gun", "Machine gun", muzzle=1)
    return tuple(m)


def krupp(tank):
    """Nos. 2 to 5: flat plates, the 3.7 cm gun to the left of the 7.5 cm gun."""
    box, side, sside, hexa, slab, rod, cyl = (getattr(tank, k) for k in ("box", "side", "sside", "hexa", "slab", "rod", "cyl"))
    tank.section("turretModel")
    T = 2.67
    cyl((X0, RING, 0), (X0, 2.06, 0), .93, .93, 16, "paint", "Turret ring")
    ring = lambda xa, ya, wa, xb, yb, wb: [(xa, ya, -wa), (xa, ya, wa), (xb, yb, wb), (xb, yb, -wb)]
    rear, mid, front = ring(-.975, 2.06, .755, -.86, T, .66), ring(.50, 1.985, 1.03, .50, T, .865), ring(1.475, 1.965, .775, 1.355, 2.52, .69)
    hexa(rear, mid, "paint", "Turret")
    hexa(mid, front, "paint", "Turret")
    for s in LR:
        q = [(-.975, 2.06, s * .755), (.50, 1.985, s * 1.03), (.50, T, s * .865), (-.86, T, s * .66)]
        a, b = np.array(q[0]), np.array(q[1])
        N = np.cross(b - a, np.array(q[3]) - a)
        N = unit(N if N[2] * s > 0 else -N)
        on = lambda x, y: np.array((x, y, s * (.865 + (T - y) * .241 - (.50 - x) * .175)))
        c = on(.01, 2.33)
        cyl(c - N * .02, c + N * .022, .235, .235, 12, "hatch", "Side hatches")
        slab([on(.01, 2.10), on(.40, 2.10), on(.40, 2.555), on(.01, 2.555)], N, -.02, .022, "hatch", "Side hatches")
        slab([on(.02, 2.34), on(.25, 2.34), on(.25, 2.41), on(.02, 2.41)], N, .0, .05, "visor", "Visors of the side hatches")
        for y in (2.19, 2.47):
            rod(on(.40, y - .04) + N * .03, on(.40, y + .04) + N * .03, .04, "steel", "Hinges")
        rod((-.06, T + .065, s * .74), (.24, T + .065, s * .78), .022, "steel", "Handrails")
        for x, z in ((-.05, .742), (.23, .778)):
            rod((x, T - .01, s * z), (x, T + .07, s * z), .022, "steel")
        for p in ((-.45, 2.58), (1.02, 2.53)):
            m = on(*p) if p[0] < .5 else np.array((1.02, 2.53, s * .805))
            rod(m - N * .01, m + N * .05, .05, "steel", "Lifting eyes")
    # cupola, periscope, ventilator
    cyl((-.47, T - .01, 0), (-.47, 2.955, 0), .345, .335, 12, "cupola", "Commander's cupola")
    for t in range(0, 360, 60):
        d = np.array((np.cos(np.radians(t + 20)), 0, np.sin(np.radians(t + 20))))
        rod(np.array((-.47, 2.85, 0)) + d * .31, np.array((-.47, 2.85, 0)) + d * .35, .13, "visor", "Visors of the cupola", h=.05)
    cyl((-.16, T - .01, .31), (-.16, 2.96, .31), .075, .07, 8, "paint", "Periscope of the commander")
    cyl((-.16, 2.96, .31), (-.16, 3.055, .31), .03, .03, 6, "steel", "Periscope of the commander")
    cyl((.57, T - .01, -.37), (.57, 2.87, -.37), .085, .055, 8, "cast", "Ventilator")
    cyl((.57, T - .005, -.37), (.57, T + .02, -.37), .11, .11, 8, "cast", "Ventilator")
    lids(tank, (-.47, 0), 2.958, .345, 45)
    tank.section("turretModel")
    rod((1.25, 2.50, -.72), (1.25, 2.72, -.72), .025, "steel", "Gunner's vane")
    cyl((-.78, 2.58, -.64), (-.70, 2.62, -.78), .035, .035, 6, "lamp", "Signal lamp")

    # the drum in front with both guns
    tank.section("barrelModel")
    TX, TY, Z75, Z37 = 1.44, 2.29, .085, -.114
    R = .255
    cyl((TX, TY, -.24), (TX, TY, .24), R, R, 12, "mantlet", "Mantlet")
    for s in LR:
        cyl((TX, TY, s * .24), (TX, TY, s * .38), R, .14, 12, "mantlet", "Mantlet")
    side([(1.60, 2.165), (2.13, 2.165), (2.13, 2.42), (1.60, 2.42)], -.19, .185, "sleeve", "Housing of the two guns")
    side([(1.60, 2.42), (2.13, 2.42), (2.04, 2.515), (1.60, 2.515)], -.165, .16, "sleeve", "Housing of the two guns")
    cyl((2.12, 2.268, Z75), (2.375, 2.268, Z75), .094, .088, 10, "sleeve", "Sleeve of the 7.5 cm KwK 37")
    cyl((2.12, 2.255, Z37), (2.375, 2.255, Z37), .076, .070, 8, "sleeve", "Sleeve of the 3.7 cm gun")
    cyl((2.36, 2.255, Z37), (2.755, 2.255, Z37), .041, .036, 8, "barrel", "3.7 cm gun", muzzle=1)
    tank.section("animBarrelModel")
    cyl((2.30, 2.268, Z75), (2.755, 2.268, Z75), .061, .058, 10, "barrel", "7.5 cm KwK 37 L/24", muzzle=1)
    mg = machine_gun(tank, (1.41, 2.285, .50), .60)
    return dict(trunnion=(TX, TY), cupola=(-.47, T, 0.), mg=mg, muzzle=(2.755, 2.268, Z75), muzzle37=(2.755, 2.255, Z37))


def rheinmetall(tank):
    """No. 1: a round, conical turret, the 3.7 cm gun above the 7.5 cm gun. Measured on photographs, as no reference has this turret."""
    box, hexa, slab, rod, cyl = (getattr(tank, k) for k in ("box", "hexa", "slab", "rod", "cyl"))
    tank.section("turretModel")
    B, T = 1.985, 2.53
    cyl((X0, RING, 0), (X0, B, 0), .93, .93, 16, "paint", "Turret ring")
    # half of the outline: x and width at the base, x and width at the roof
    half = [(.95, .44, .76, .36), (.72, .76, .56, .60), (.25, .99, .19, .80), (-.35, 1.01, -.30, .81), (-.82, .77, -.70, .61), (-1.08, .32, -.92, .25)]
    for (x0, w0, u0, v0), (x1, w1, u1, v1) in zip(half, half[1:]):
        q = [(x0, B, w0), (x1, B, w1), (u1, T, v1), (u0, T, v0)]
        hexa([(X0 + a, b, -c) for a, b, c in q], [(X0 + a, b, c) for a, b, c in q], "paint", "Turret", tw=1)

    def wall(i, s):
        """A point on side i of the outline, u from its front to its rear edge and y above the ground, and the way out of it."""
        (x0, w0, u0, v0), (x1, w1, u1, v1) = half[i:i + 2]
        p = [np.array((X0 + x, y, s * z)) for x, y, z in ((x0, B, w0), (x1, B, w1), (u1, T, v1), (u0, T, v0))]
        n = unit(np.cross(p[1] - p[0], p[3] - p[0]))
        n = n if n[2] * s > 0 else -n

        def on(u, y, h=0.):
            k = (y - B) / (T - B)
            return (p[0] * (1 - u) + p[1] * u) * (1 - k) + (p[3] * (1 - u) + p[2] * u) * k + n * h

        return on, n

    for s in LR:
        on, n = wall(2, s)  # doors that open to the rear
        slab([on(.30, 2.05), on(.99, 2.05), on(.99, 2.47), on(.30, 2.47)], n, -.01, .025, "hatch", "Side doors")
        slab([on(.50, 2.33), on(.80, 2.33), on(.80, 2.39), on(.50, 2.39)], n, .0, .05, "visor", "Visors of the side doors")
        for y in (2.14, 2.38):
            rod(on(1, y - .04, .03), on(1, y + .04, .03), .04, "steel", "Hinges")
        on, n = wall(1, s)
        rod(on(.5, 2.43, -.01), on(.5, 2.43, .05), .05, "steel", "Lifting eyes")
        on, n = wall(4, s)
        rod(on(.3, 2.43, -.01), on(.3, 2.43, .05), .05, "steel", "Lifting eyes")
    on, n = wall(0, -1)
    slab([on(.12, 2.16), on(.86, 2.16), on(.86, 2.42), on(.12, 2.42)], n, -.01, .022, "hatch", "Flap of the gunner")
    on, n = wall(4, -1)
    slab([on(.35, 2.12), on(.80, 2.12), on(.80, 2.36), on(.35, 2.36)], n, -.01, .022, "hatch", "Flap in the rear")
    # cupola with its periscope, ventilator
    c = X0 - .42
    cyl((c, T - .01, 0), (c, 2.72, 0), .36, .34, 12, "cupola", "Commander's cupola")
    cyl((c, 2.72, 0), (c, 2.75, 0), .375, .375, 12, "cupola", "Commander's cupola")
    for t in range(0, 360, 60):
        d = np.array((np.cos(np.radians(t)), 0, np.sin(np.radians(t))))
        rod(np.array((c, 2.645, 0)) + d * .32, np.array((c, 2.645, 0)) + d * .36, .12, "visor", "Visors of the cupola", h=.04)
    cyl((c + .30, T - .01, .25), (c + .30, 2.80, .25), .07, .065, 8, "paint", "Periscope of the commander")
    cyl((c + .30, 2.80, .25), (c + .30, 2.90, .25), .03, .03, 6, "steel", "Periscope of the commander")
    cyl((X0 + .30, T - .01, -.42), (X0 + .30, 2.66, -.42), .07, .05, 8, "cast", "Ventilator")
    for name, a in (("turretDoorCloseModel", 0.), ("turretDoorOpenModel", np.radians(100))):  # the lid in one piece opens to the rear
        tank.section(name)
        at = lambda u, h: np.array((c - .31 + u * np.cos(a) - h * np.sin(a), 2.752 + u * np.sin(a) + h * np.cos(a), 0))
        cyl(at(.31, 0), at(.31, .025), .31, .31, 12, "hatch", "Cupola hatch", up=(0, 0, 1))
        rod(at(.50, .045), at(.50, .045) + (0, 0, .12), .022, "steel", "Handle")
        rod(at(0, .012) - (0, 0, .07), at(0, .012) + (0, 0, .07), .04, "steel", "Hinge")
    # the aerial of the first years: a frame around the turret that is open to the front
    tank.section("turretModel")
    Y, loop = 2.60, [(.42, 1.10), (-.35, 1.24), (-.95, 1.02), (-1.34, .50)]
    for s in LR:
        q = [np.array((X0 + x, Y, s * z)) for x, z in loop]
        for a, b in zip(q, q[1:]):
            rod(a, b, .035, "aerial", "Frame aerial", only="aerial")
        for i, u, p in ((1, .62, q[0]), (4, .5, q[3])):
            on, n = wall(i, s)
            for h in (2.12, 2.42):
                rod(on(u, h), p, .030, "aerial", "Supports of the frame aerial", only="aerial")
    rod((X0 - 1.34, Y, -.50), (X0 - 1.34, Y, .50), .035, "aerial", "Frame aerial", only="aerial")

    # the housing of the machine gun and the square mantlet with both guns
    cyl((X0 + .48, 2.25, .44), (X0 + .93, 2.25, .44), .21, .175, 10, "cast", "Housing of the turret machine gun")
    box(X0 + .60, X0 + .95, 2.01, 2.47, -.30, .27, "paint", "Collar of the mantlet")
    tank.section("barrelModel")
    TX, TY, LOW, HIGH, TIP = X0 + .90, 2.22, 2.135, 2.325, 2.68
    box(X0 + .90, X0 + 1.25, 1.985, 2.475, -.265, .235, "mantlet", "Mantlet")
    cyl((X0 + 1.24, LOW, -.02), (X0 + 1.62, LOW, -.02), .085, .080, 10, "sleeve", "Sleeve of the 7.5 cm KwK 37")
    cyl((X0 + 1.24, HIGH, -.02), (X0 + 1.52, HIGH, -.02), .070, .062, 8, "sleeve", "Sleeve of the 3.7 cm gun")
    for y, z, end in ((2.24, -.17, 1.50), (2.06, -.17, 1.50), (2.24, .13, 1.50), (2.06, .13, 1.50)):
        cyl((X0 + 1.24, y, z), (X0 + end, y, z), .050, .050, 8, "brake", "Recoil cylinders")
    cyl((X0 + 1.50, HIGH, -.02), (TIP - .10, HIGH, -.02), .038, .034, 8, "barrel", "3.7 cm gun", muzzle=1)
    tank.section("animBarrelModel")
    cyl((X0 + 1.55, LOW, -.02), (TIP, LOW, -.02), .061, .058, 10, "barrel", "7.5 cm KwK 37 L/24", muzzle=1)
    mg = machine_gun(tank, (X0 + .91, 2.25, .44), .55)
    return dict(trunnion=(TX, TY), cupola=(c, T, 0.), mg=mg, muzzle=(TIP, LOW, -.02), muzzle37=(TIP - .10, HIGH, -.02))
