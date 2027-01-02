"""What the light half-tracks of Demag share: overlapping road wheels, sprocket, idler, track link Zpw 51/240/160 and its path, steered wheels. Metres: x forward, y above the ground, z to the right.

The Sd.Kfz. 10 has five road wheels on a side, the armoured Sd.Kfz. 250 on the shortened chassis four."""
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
for folder in (HERE.parent, HERE.parent / "transport_vehicles"):
    if str(folder) not in sys.path:
        sys.path.insert(1, str(folder))
from vehicle_kit import Part  # noqa: E402

LR = (-1, 1)
WY, WR = .375, .28  # road wheels: height of the axles, radius
TZ, PITCH = .828, 2.56  # middle of the track, length of a link in units: 160 mm
TH = .45 / 16
TYRE = .44  # radius of the front wheels


class Gear:
    """wheels: x of the road wheels from the front, sprocket and idler as (x, y), outer: remainder of the outer wheels among them."""

    def __init__(self, car, wheels, sprocket, idler, outer=0):
        self.car, self.xs, self.sp, self.id, self.outer = car, wheels, sprocket, idler, outer
        for name, s in (("rightTrackWheelModels", 1), ("leftTrackWheelModels", -1)):
            car.section(name)
            self.wheels(s)
        car.section("fancyTrackModel")
        self.link()
        car.section("bodyModel")
        self.TR = self.path()

    def wheels(self, s):
        car = self.car

        def w(c, z0, z1, r0, r1, n, mat, note=None):
            car.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note)

        for i, x in enumerate(self.xs):
            c = (x, WY)
            if i % 2 == self.outer:
                w(c, .905, .940, WR, WR, 12, "road", "Outer road wheels")
                w(c, .715, .750, WR, WR, 8, "road")
                w(c, .940, .960, .085, .06, 6, "hub")
            else:
                w(c, .850, .885, WR, WR, 12, "road", "Inner road wheels")
                w(c, .770, .805, WR, WR, 8, "road")
                w(c, .885, .900, .07, .05, 6, "hub")
            w(c, .56, .90, .035, .035, 4, "dark")
        for z0, z1 in ((.880, .905), (.752, .777)):
            w(self.sp, z0, z1, .27, .27, 12, "sprocket", "Sprocket")
        w(self.sp, .905, .945, .18, .12, 8, "hub")
        w(self.sp, .56, .880, .14, .14, 6, "dark")
        U, G = car.U, car.G
        for t in np.radians(np.arange(0, 360, 45)):  # rollers that take the links along
            x, y = self.sp[0] + .262 * np.cos(t), self.sp[1] + .262 * np.sin(t)
            car.rod((x, y, s * .755), (x, y, s * .902), .045, "steel", "Rollers of the sprocket", cen=np.array((self.sp[0] * U, self.sp[1] * U + G, s * TZ * U)),
                    axis=np.array((0, 0, 1.)), rad=.30 * U)
        w(self.id, .895, .932, .27, .27, 12, "road", "Idler")
        w(self.id, .722, .758, .27, .27, 8, "road")
        w(self.id, .932, .952, .08, .06, 6, "hub")
        w(self.id, .56, .90, .045, .045, 4, "dark")

    def link(self):
        """Left side: inwards is +z, the wheels are at -y (see Model.links)."""
        def slab(x0, x1, y0, y1, z, mat, note="", taper=0.):
            self.car.add(Part([(-x0, y0, -z), (x0, y0, -z), (x1, y1, -z + taper), (-x1, y1, -z + taper), (-x0, y0, z), (x0, y0, z), (x1, y1, z - taper), (-x1, y1, z - taper)], mat, 1), note)

        slab(1.12, .98, -.45, .25, 1.92, "link", "Track link: body, rubber pad that rests on the ground, guide horn, hinge")
        slab(.74, .62, .25, .90, 1.45, "pad", taper=.12)
        slab(.22, .48, -1.45, -.45, .24, "horn")
        self.car.add(Part([(.98, -.35, -1.25), (1.54, -.35, -1.25), (1.54, .12, -1.25), (.98, .12, -1.25), (.98, -.35, 1.25), (1.54, -.35, 1.25), (1.54, .12, 1.25), (.98, .12, 1.25)], "hinge", 1), "")

    def path(self):
        """Slack track: from the sprocket down to the ground, round the idler and back over the road wheels."""
        def arc(c, r, a0, a1, n):
            return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

        def tan(c, r, p, sg):
            """Angle at which a straight run to or from p touches the wheel."""
            d = np.array(p) - c
            return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

        xs, gy, top = self.xs, WY - WR - TH, WY + WR + TH
        g0, g1 = (xs[0] + .05, gy), (xs[-1] - .05, gy)
        t0, t1 = (xs[0] - .10, top + .005), (xs[-1] + .15, top)  # the upper run lies on the wheels
        r, i = .285 + TH, .27 + TH
        pts = arc(self.sp, r, tan(self.sp, r, t0, -1) % 360, (tan(self.sp, r, g0, 1) + 180) % 360 - 180, 12) + [g0, g1]
        pts += arc(self.id, i, tan(self.id, i, g1, -1) % 360 - 360, tan(self.id, i, t1, 1) % 360 - 360, 11) + [t1]
        run = [x for x in xs[::-1] if t1[0] + .1 < x < t0[0] - .1]
        last = t1[0]
        for x in run:
            pts += [((last + x) / 2, top - .006), (x, top)]
            last = x
        return pts + [((last + t0[0]) / 2, top - .006), t0]

    def links(self):
        return self.car.links(self.TR, PITCH, TZ)

    def report(self):
        P = np.array(self.TR + self.TR[:1])
        print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(self.links()) / len(self.car.sections["fancyTrackModel"]) / 2, 1))


def front_wheels(car, x, z=.828):
    """Steered wheels with tyres 6.00-20."""
    for s in LR:
        a, b, R = z - .095, z + .085, TYRE
        car.wheel(1, s, (x, R, z), [(a, b, R, R, 12, "tyre", {"tread": 1}), (b, b + .03, R, R * .82, 12, "tyre"), (a, a - .025, R, R * .82, 12, "tyre"), (b + .010, b + .034, .28, .265, 10, "rim"),
                                    (b + .034, b + .075, .11, .085, 8, "hub")])
