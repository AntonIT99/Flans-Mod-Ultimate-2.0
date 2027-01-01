"""The anti-tank guns 7.5 cm Pak 40, 7.62 cm Pak 36(r) and 4.7 cm Pak(t), for self-propelled mounts and towed carriages.

Each gun is made of functions of its own: barrel (recoils), cradle with breech guard and sight (elevates), shield and lower mount (turn with the gun). They take a
Mount, a frame with its origin on the axis of the trunnions: real metres, x forward, y up, z to the right. Its factor fits them to a hull whose metres are not real
ones. Shapes and lengths were measured on reference meshes and checked against published lengths: 3.70 m from the breech to the muzzle brake of the Pak 40, 4.20 m of
the Pak 36(r).
The barrel of the Czech 4.7 cm gun is 2.04 m long without its muzzle brake.
"""
import numpy as np

LR = (-1, 1)
PAK40 = dict(bore=.21, breech=-.58, muzzle=3.13)  # height of the barrel above the trunnions, rear of the breech, front of the muzzle brake
PAK36R = dict(bore=.18, breech=-.31, muzzle=3.894)
PAK47T = dict(bore=0., breech=-.42, muzzle=2.196)


class Mount:
    """Draws on the model t with the origin at the point at, in metres of the vehicle."""

    def __init__(self, t, at, factor=1.):
        self.t, self.at, self.f = t, np.array(at, float), factor

    def p(self, x, y, z=0.):
        return self.at + np.array((x, y, z), float) * self.f

    def section(self, name):
        self.t.section(name)

    def hexa(self, points, material="paint", note=None, **extra):
        """A box from four corners at one end and four at the other."""
        return self.t.add(self.t.corners([self.p(*q) for q in points], material), note, **extra)

    def box(self, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        return self.side([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], z0, z1, material, note, **extra)

    def side(self, outline, z0, z1, material="paint", note=None, **extra):
        return self.hexa([(x, y, z0) for x, y in outline] + [(x, y, z1) for x, y in outline], material, note, **extra)

    def plan(self, outline, y0, y1, material="paint", note=None, **extra):
        """A flat piece from its outline seen from above."""
        return self.hexa([(x, y0, z) for x, z in outline] + [(x, y1, z) for x, z in outline], material, note, **extra)

    def pair(self, outline, z0, z1, material="paint", note=None, **extra):
        """The same piece on both sides, z measured outwards from the middle."""
        for s in LR:
            self.side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def rod(self, a, b, w, material, note=None, h=None, **extra):
        return self.t.rod(self.p(*a), self.p(*b), w * self.f, material, note, h=(h or w) * self.f, **extra)

    def cyl(self, a, b, r0, r1, sides, material, note=None, **extra):
        return self.t.cyl(self.p(*a), self.p(*b), r0 * self.f, r1 * self.f, sides, material, note, **extra)

    def plate(self, points, d, material="paint", note=None, inside=(-.5, 0., 0.), **extra):
        """A plate with four outer corners in order, d thick towards the point inside."""
        q = np.array(points, float)
        n = np.cross(q[2] - q[0], q[3] - q[1])
        n /= np.linalg.norm(n)
        n = -n if n @ (np.array(inside) - q.mean(0)) < 0 else n
        return self.hexa([*q, *(q + n * d)], material, note, inward=n, **extra)

    def brake(self, y, x0, x1, flanges, bars, half):
        """Muzzle brake with two baffles and see-through windows: a collar from x0 to x1, baffles as (rear, front, half width, half height), and the bars that join them
        above and below the windows, half their half width."""
        self.cyl((x0, y, 0), (x1, y, 0), .070, .074, 8, "brake", "Muzzle brake")
        ends = [x1] + [b for _, b, _, _ in flanges]
        for (a, b, w, h), rear, (low, high) in zip(flanges, ends, bars):
            for s in LR:
                self.hexa([(rear, y + s * low, -half), (rear, y + s * .072, -half), (a, y + s * high, -half), (a, y + s * (high - .034), -half),
                           (rear, y + s * low, half), (rear, y + s * .072, half), (a, y + s * high, half), (a, y + s * (high - .034), half)], "brake")
        for i, (a, b, w, h) in enumerate(flanges):
            last = i == len(flanges) - 1
            self.box(a, b, y - h * .42, y + h * .42, -w, w, "brake", hole=last)
            for s in LR:
                self.hexa([(a, y + s * h * .42, -w), (b, y + s * h * .42, -w), (b, y + s * h * .42, w), (a, y + s * h * .42, w),
                           (a, y + s * h, -w * .52), (b, y + s * h, -w * .52), (b, y + s * h, w * .52), (a, y + s * h, w * .52)], "brake")


def handwheel(m, c, axis, r=.10, section="turretModel"):
    """A handwheel on its shaft, turning about axis."""
    m.section(section)
    c, a = np.array(c, float), np.array(axis, float)
    m.cyl(c - a * .012, c + a * .012, r, r, 8, "handwheel", "Handwheels", flat=1)
    m.rod(c - a * .16, c + a * .02, .035, "steel")


def sight(m, x, y, z, arm):
    """Telescopic sight with its bracket. arm: z of the cradle that holds it."""
    m.section("barrelModel")
    m.box(x - .10, x + .02, y - .10, y + .05, z - .03, z + .05, "gun", "Gun sight")
    m.cyl((x - .22, y + .005, z), (x + .04, y + .005, z), .032, .026, 6, "gun", eye=1)
    m.rod((x - .05, y - .07, z), (x - .05, y - .07, arm), .04, "steel")


# ------------------------------------------------------------------ 7.5 cm Pak 40
def pak40_barrel(m):
    """Barrel, breech and muzzle brake, the parts that recoil."""
    y = PAK40["bore"]
    m.section("animBarrelModel")
    m.box(-.58, -.05, y - .135, y + .075, -.135, .135, "breech", "Breech of the 7.5 cm Pak 40", bore=y)
    m.hexa([(-.58, y + .075, -.135), (-.05, y + .075, -.135), (-.05, y + .13, -.10), (-.56, y + .13, -.10), (-.58, y + .075, .135), (-.05, y + .075, .135),
            (-.05, y + .13, .10), (-.56, y + .13, .10)], "breech")
    m.rod((-.34, y + .145, .06), (-.10, y + .145, .03), .035, "steel", "Lever of the breech")
    m.cyl((-.05, y, 0), (.05, y, 0), .115, .105, 8, "barrel", "7.5 cm Pak 40 L/46")
    m.cyl((.05, y, 0), (.99, y, 0), .090, .078, 8, "barrel")
    m.cyl((.99, y, 0), (2.65, y, 0), .067, .057, 8, "barrel")
    m.brake(y, 2.65, 2.82, ((2.905, 2.955, .148, .118), (3.06, 3.13, .149, .112)), ((.045, .108), (.045, .100)), .058)


def pak40_cradle(m, guard=True):
    """Trough with the recoil brake, the cylinder that closes the breech, breech guard and sight."""
    m.section("barrelModel")
    m.box(-.05, 1.0, -.075, .085, -.118, .118, "cradle", "Cradle of the 7.5 cm Pak 40")
    m.hexa([(1.0, .085, -.118), (1.0, -.075, -.118), (1.0, -.075, .118), (1.0, .085, .118), (1.03, .085, -.10), (1.10, .0, -.012), (1.10, .0, .012), (1.03, .085, .10)], "cradle")
    m.box(-1.02, -.05, -.075, -.045, -.10, .10, "cradle")
    m.pair([(-1.02, -.075), (-.05, -.075), (-.05, .065), (-1.02, .055)], .093, .118, "cradle")
    m.box(.80, .96, .085, .135, -.10, .10, "cradle", "Guide of the barrel")
    m.cyl((0, .0, -.19), (0, .0, .19), .055, .055, 6, "cast", "Trunnions")
    m.cyl((-.57, .37, -.15), (-.21, .37, -.15), .046, .046, 6, "paint", "Cylinder of the breech")
    m.box(-.21, -.07, .16, .37, -.17, -.13, "steel")
    if guard:
        m.side([(-.84, -.04), (-.12, -.04), (-.12, .15), (-.84, .21)], -.212, -.195, "paint", "Breech guard", holes=(-.72, .07))
        m.box(-.30, -.10, -.02, .05, -.195, -.118, "steel")
        m.side([(-.55, -.03), (-.12, -.03), (-.12, .13), (-.55, .13)], .195, .21, "paint")
        m.box(-.30, -.10, -.02, .05, .118, .195, "steel")
    sight(m, .0, .22, -.42, -.19)


def pak40_mount(m):
    """Fork that carries the trunnions, its turntable, handwheels."""
    m.section("turretModel")
    m.pair([(-.16, -.30), (.15, -.30), (.07, .06), (-.07, .06)], .15, .185, "cast", "Fork of the gun")
    m.cyl((0, -.36, 0), (0, -.28, 0), .24, .22, 8, "cast", "Turntable")
    m.box(-.18, .16, -.30, -.24, -.185, .185, "cast")
    handwheel(m, (-.34, -.02, -.30), (1, 0, 0), .10)
    handwheel(m, (-.24, -.17, -.34), (1, 0, 0), .09)


def pak40_shield(m, low=-.31, high=.44):
    """Shield of the towed gun: two thin plates, the middle sloped, wings drawn back, a lip along the lower edge."""
    m.section("turretModel")
    inside, lip, top = (-1., .2, 0), low + .12, high
    x = lambda y: .50 - (y - lip) * .62 if y > lip else .50  # of the middle
    h = .28
    for s in LR:
        a, b = ((s * .13, s * h), (s * h, s * .75))
        for (z0, z1), (d0, d1), note in ((a, (0, 0), "Shield of the 7.5 cm Pak 40"), (b, (0, -.44), None)):
            m.plate([(x(lip) + d0, lip, z0), (x(lip) + d1, lip, z1), (x(top) + d1 * .72, top, z1 * (1 if d1 == 0 else .97)), (x(top) + d0, top, z0)], .022, "shield", note, inside, sight=s < 0 and d1 < 0)
            m.plate([(x(lip) + d0, low, z0), (x(lip) + d1, low, z1), (x(lip) + d1, lip, z1), (x(lip) + d0, lip, z0)], .022, "shield", None, inside)
    y = .40
    m.plate([(x(y), y, -.13), (x(y), y, .13), (x(top), top, .13), (x(top), top, -.13)], .022, "shield", None, inside)
    for s in LR:  # struts that hold it
        m.rod((-.05, -.20, s * .19), (x(.18) - .04, .18, s * .30), .035, "steel", "Struts of the shield")


def curved_shield(m, low=-.27, high=.52, radius=(.833, .455), centre=-.03, spread=78, opening=.13, top=.42, note="Shield of the 7.5 cm Pak 40, bent round"):
    """The round shield of the self-propelled guns: part of a cone about the axis the gun turns on. radius: at the lower and upper edge; spread: degrees to each side."""
    m.section("turretModel")
    lo, hi = radius
    at = lambda a, y: (centre + np.cos(a) * np.interp(y, (low, high), radius), y, np.sin(a) * np.interp(y, (low, high), radius))
    for s in LR:
        first = [np.arcsin(opening / lo), np.arcsin(opening / hi)]
        bottom, upper = np.linspace(first[0], np.radians(spread), 5), np.linspace(first[1], np.radians(spread), 5)
        for i in range(4):
            m.plate([at(s * bottom[i], low), at(s * bottom[i + 1], low), at(s * upper[i + 1], high), at(s * upper[i], high)], .018, "shield", note if i == 0 else None,
                    (centre - .2, .1, 0), sight=s < 0 and i == 1)
    a, b = np.arcsin(opening / np.interp(top, (low, high), radius)), np.arcsin(opening / hi)
    m.plate([at(-a, top), at(a, top), at(b, high), at(-b, high)], .018, "shield", None, (centre - .2, .1, 0))
    for s in LR:
        m.rod((-.05, -.20, s * .19), np.array(at(s * .62, .1)) - (.03, 0, 0), .035, "steel", "Struts of the shield")


# ------------------------------------------------------------------ 7.62 cm Pak 36(r)
def pak36r_barrel(m):
    y = PAK36R["bore"]
    m.section("animBarrelModel")
    m.box(-.31, .12, y - .13, y + .06, -.125, .125, "breech", "Breech of the 7.62 cm Pak 36(r)", bore=y)
    m.hexa([(-.31, y + .06, -.125), (.12, y + .06, -.125), (.12, y + .13, -.10), (-.24, y + .13, -.10), (-.31, y + .06, .125), (.12, y + .06, .125), (.12, y + .13, .10), (-.24, y + .13, .10)], "breech")
    m.rod((-.24, y + .14, .135), (.02, y + .02, .135), .035, "steel", "Lever of the breech")
    m.cyl((.12, y, 0), (1.43, y, 0), .082, .077, 8, "barrel", "7.62 cm Pak 36(r) L/51.5")
    m.cyl((1.43, y, 0), (3.42, y, 0), .068, .058, 8, "barrel")
    m.brake(y, 3.42, 3.57, ((3.67, 3.72, .165, .103), (3.84, 3.894, .165, .105)), ((.045, .100), (.050, .100)), .066)


def pak36r_cradle(m):
    """Broad trough with the two cylinders of recoil brake and recuperator side by side below the barrel."""
    m.section("barrelModel")
    m.box(.02, 1.45, -.085, .065, -.155, .155, "cradle", "Cradle of the 7.62 cm Pak 36(r)")
    m.box(.14, 1.43, .065, .115, -.085, .085, "cradle")
    m.box(-.75, .02, -.085, -.05, -.13, .13, "cradle")
    m.pair([(-.75, -.085), (.02, -.085), (.02, .06), (-.75, .05)], .125, .155, "cradle")
    for s in LR:
        m.cyl((1.45, -.02, s * .077), (1.535, -.02, s * .077), .062, .062, 8, "steel", "Recoil brake and recuperator", flat=1)
    m.cyl((0, .0, -.21), (0, .0, .21), .06, .06, 6, "cast", "Trunnions")
    for (xa, ya), (xb, yb) in zip(((-.34, -.13), (-.16, -.225), (.08, -.235)), ((-.16, -.225), (.08, -.235), (.30, -.14))):
        m.rod((xa, ya, 0), (xb, yb, 0), .045, "steel", "Toothed arc of the elevation", h=.06)
    m.side([(-.62, -.03), (-.14, -.03), (-.14, .22), (-.62, .22)], -.235, -.215, "paint", "Breech guard", holes=(-.45, .10))
    m.box(-.30, -.14, -.02, .05, -.215, -.155, "steel")
    sight(m, .16, .24, -.40, -.21)


def pak36r_mount(m):
    m.section("turretModel")
    m.pair([(-.19, -.30), (.19, -.30), (.12, .09), (-.12, .09)], .17, .21, "cast", "Fork of the gun")
    m.box(-.34, .20, -.33, -.25, -.25, .25, "cast", "Carriage of the gun")
    m.cyl((0, -.40, 0), (0, -.33, 0), .27, .25, 8, "cast", "Turntable")
    for s in LR:
        m.cyl((.18, -.19, s * .15), (.56, -.27, s * .15), .052, .052, 6, "paint", "Balancing springs")
    handwheel(m, (-.38, -.02, -.34), (1, 0, 0), .10)
    handwheel(m, (-.30, -.16, -.40), (1, 0, 0), .09)


def pak36r_shield(m, low=-.10, high=.58, lean=.42, wing=-.49, rail=True):
    """The box-shaped shield of the self-propelled guns: sloped front, drawn-in cheeks, upright sides, open behind and above. wing: x where the sides end."""
    m.section("turretModel")
    inside = (-1., .2, 0)
    x = lambda y: .18 + lean - (y - low) * lean / (high - low)  # of the front
    w = lambda y: np.interp(y, (low, high), (.52, .67))  # half width of the front
    u = lambda y: np.interp(y, (low, high), (.855, .775))  # of the sides
    c = .035  # where the sides begin
    opening, top = .185, .28
    for s in LR:
        m.plate([(x(low), low, s * opening), (x(low), low, s * w(low)), (x(high), high, s * w(high)), (x(high), high, s * opening)], .022, "shield", "Shield of the 7.62 cm Pak 36(r)", inside, sight=s < 0)
        m.plate([(x(low), low, s * w(low)), (c, low, s * u(low)), (c, high, s * u(high)), (x(high), high, s * w(high))], .022, "shield", None, inside, cheek=1)
        m.plate([(c, low, s * u(low)), (wing, low, s * u(low)), (wing, high - .10, s * u(high - .10)), (c, high - .10, s * u(high - .10))], .022, "shield", None, (0, .2, 0), wing=1)
        m.plate([(c, high - .10, s * u(high - .10)), (wing, high - .10, s * u(high - .10)), (wing + .07, high, s * u(high)), (c, high, s * u(high))], .022, "shield", None, (0, .2, 0), wing=1)
        m.rod((-.10, -.20, s * .21), (-.05, .28, s * .74), .035, "steel", "Struts of the shield")
    m.plate([(x(top), top, -opening), (x(top), top, opening), (x(high), high, opening), (x(high), high, -opening)], .022, "shield", None, inside)
    for s in LR:
        m.box(-.20, -.02, high - .12, high + .07, *sorted((s * .42, s * .56)), "periscope", "Periscopes", front=1)
    if rail:
        z = u(high) - .06
        for s in LR:
            m.rod((wing + .19, high - .04, s * u(high)), (wing + .19, high + .07, s * z), .03, "steel", "Rail over the shield")
        m.rod((wing + .19, high + .07, -z), (wing + .19, high + .07, z), .03, "steel")


# ------------------------------------------------------------------ 4.7 cm Pak(t), the Czech gun vz. 38
def pak47t_barrel(m):
    """Barrel, breech and the brake with one baffle behind its flange."""
    m.section("animBarrelModel")
    m.box(-.42, -.04, -.085, .062, -.078, .078, "breech", "Breech of the 4.7 cm Pak(t)", bore=0., chamber=.036)
    m.rod((-.34, -.01, .09), (-.20, .09, .11), .025, "steel", "Lever of the breech")
    m.cyl((-.04, 0, 0), (.55, 0, 0), .050, .046, 8, "barrel", "4.7 cm Pak(t) L/43")
    m.cyl((.55, 0, 0), (1.84, 0, 0), .043, .037, 8, "barrel")
    m.cyl((1.84, 0, 0), (1.93, 0, 0), .055, .055, 8, "brake", "Muzzle brake")
    m.cyl((1.93, 0, 0), (2.095, 0, 0), .035, .050, 8, "brake")
    m.box(2.095, 2.145, -.057, .057, -.088, .088, "brake")
    m.cyl((2.145, 0, 0), (2.196, 0, 0), .055, .055, 8, "brake", hole=1, caliber=.0235)


def pak47t_cradle(m):
    """Trough below the barrel, the long cylinder of the recoil brake above it, breech guard and sight."""
    m.section("barrelModel")
    m.cyl((-.44, .118, 0), (1.40, .118, 0), .052, .052, 8, "cradle", "Recoil brake of the 4.7 cm Pak(t)")
    m.cyl((1.40, .118, 0), (1.47, .118, 0), .052, .018, 8, "cradle")
    m.cyl((-.47, .118, 0), (-.44, .118, 0), .030, .030, 6, "steel")
    m.box(-.05, 1.04, -.082, -.040, -.050, .050, "cradle", "Cradle of the 4.7 cm Pak(t)")
    m.box(-.40, 1.02, .058, .080, -.030, .030, "cradle")
    for x in (.02, .52, .92):
        m.pair([(x, -.075), (x + .07, -.075), (x + .07, .110), (x, .110)], .046, .064, "cast", "Clamps of the cradle")
    m.cyl((0, 0, -.125), (0, 0, .125), .045, .045, 6, "cast", "Trunnions")
    m.side([(-.62, -.05), (-.10, -.05), (-.10, .10), (-.62, .07)], -.118, -.104, "paint", "Breech guard")
    m.rod((-.62, .05, .112), (-.10, .05, .112), .022, "steel")
    m.rod((-.62, .05, -.11), (-.62, .05, .112), .022, "steel")
    sight(m, .04, .17, -.27, -.05)


def pak47t_mount(m, floor=-.33):
    """Cheeks with the trunnions on a low turntable, and the two handwheels on the left. floor: where the turntable stands."""
    m.section("turretModel")
    m.pair([(-.18, -.20), (.13, -.20), (.07, .05), (-.07, .05)], .085, .112, "cast", "Cheeks of the gun")
    m.box(-.22, .17, -.25, -.19, -.125, .125, "cast", "Carriage of the gun")
    m.cyl((0, floor, 0), (0, -.25, 0), .17, .15, 8, "cast", "Turntable")
    handwheel(m, (-.06, -.13, -.30), (0, 0, 1), .070)
    handwheel(m, (-.22, -.19, -.21), (1, 0, 0), .060)


def pak47t_shield(m):
    """The small shield that turns with the gun behind the gap of a fixed one, in six plates bent round the gun."""
    m.section("turretModel")
    y0, y1, inside = -.29, .31, (-.6, 0, 0)
    x = lambda y, z: .66 - (y - y0) * .28 - max(0., z - .14) * .55
    for s in LR:
        for a, b in ((.075, .26), (.26, .47)):
            k = 0 if b < .3 else .05  # its corners are cut
            m.plate([(x(y0, a), y0, s * a), (x(y0, b), y0 + k, s * b), (x(y1, b), y1 - k, s * b), (x(y1, a), y1, s * a)], .012, "shield", "Shield of the 4.7 cm Pak(t)", inside, wing=1)
    m.plate([(x(y0, 0), y0, -.075), (x(y0, 0), y0, .075), (x(-.11, 0), -.11, .075), (x(-.11, 0), -.11, -.075)], .012, "shield", None, inside, wing=1)
    m.plate([(x(.20, 0), .20, -.075), (x(.20, 0), .20, .075), (x(y1, 0), y1, .075), (x(y1, 0), y1, -.075)], .012, "shield", None, inside, wing=1)
    for s in LR:
        m.rod((.05, -.20, s * .11), (x(-.10, .26) - .02, -.10, s * .26), .028, "steel", "Struts of the shield")
