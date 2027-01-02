"""What unarmoured wheeled vehicles share: shells of thin sheet, steered wheels, steering wheel, lamps, tools, seats. Metres: x forward, y above the ground, z to the right."""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model  # noqa: E402

LR = (-1, 1)
WHEELS = {(1, -1): "leftFrontWheelModel", (1, 1): "rightFrontWheelModel", (-1, -1): "leftBackWheelModel", (-1, 1): "rightBackWheelModel"}


class Truck(Model):
    """A model with the sections of a car. cabin: a point inside; faces of sheet that look at it get the paint of the inside."""

    def __init__(self, cabin, rear_wheels=True):
        super().__init__(units=16., ground=-10.)
        self.cabin = np.array(cabin, float)
        for (end, _), name in WHEELS.items():
            if end > 0 or rear_wheels:
                self.sections[name] = []
        self.sections["steeringWheelModel"] = []

    def sbox(self, s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return self.box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def both(self, *args, **extra):
        for s in LR:
            self.sbox(s, *args, **extra)

    def prism(self, a, b, material="paint", note=None, **extra):
        """A body between two outlines of four points each, such as the sections of a bonnet."""
        return self.add(self.corners(list(a) + list(b), material), note, **extra)

    def sheet(self, points, t, material="paint", note=None, inside=None, **extra):
        """Thin sheet with its four outer corners in order, t thick towards the point inside, or towards the cabin."""
        q = np.array(points, float)
        n = np.cross(q[2] - q[0], q[3] - q[1])
        n /= np.linalg.norm(n)
        if n @ (np.array(self.cabin if inside is None else inside) - q.mean(0)) < 0:
            n = -n
        return self.prism(q, q + n * t, material, note, **extra)

    def sheets(self, points, t, material="paint", note=None, **extra):
        """The same sheet on both sides; the points are those of the right one."""
        inside = extra.pop("inside", None)
        for s in LR:
            self.sheet([(x, y, s * z) for x, y, z in points], t, material, note, None if inside is None else (inside[0], inside[1], s * inside[2]), **extra)

    def strip(self, outline, z0, z1, t, material="guard", note=None, **extra):
        """A bent sheet such as a mudguard, on both sides: outline of its outer face from the rear to the front as (x, y), t thick downwards."""
        P = np.array(outline, float)
        d = np.diff(P, axis=0)
        n = np.column_stack([-d[:, 1], d[:, 0]]) / np.hypot(*d.T)[:, None]
        m = np.vstack([n[:1], n[:-1] + n[1:], n[-1:]])
        m /= ((m * np.vstack([n[:1], n])).sum(1))[:, None]  # mitred, so that the pieces meet
        Q = P - m * t
        for s in LR:
            for i in range(len(d)):
                self.side([Q[i], Q[i + 1], P[i + 1], P[i]], min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def lip(self, outline, z, h, t=.02, material="guard", note=None, **extra):
        """The turned down outer edge of a mudguard, h high."""
        for s in LR:
            for (x0, y0), (x1, y1) in zip(outline, outline[1:]):
                self.side([(x0, y0 - h), (x1, y1 - h), (x1, y1), (x0, y0)], min(s * z, s * (z - t)), max(s * z, s * (z - t)), material, note, **extra)

    def wheel(self, end, s, centre, rings):
        """Rings (z0, z1, r0, r1, sides, material) measured outwards from the middle. All parts of a wheel share one pivot, so that it turns and steers as a whole."""
        section, self.current = self.current, WHEELS[end, s]
        x, y, z = centre
        for z0, z1, r0, r1, sides, material, *extra in rings:
            self.cyl((x, y, s * z0), (x, y, s * z1), r0, r1, sides, material, "Front wheel" if end > 0 else "Rear wheel", **(extra[0] if extra else {}))
        for p in self.sections[self.current]:
            p.pivot = self.units([(x, y, s * z)])[0]
        self.current = section

    def steering_wheel(self, c, r, column):
        """Turns round its middle about the long axis of the vehicle. column: lower end of its column."""
        section, self.current = self.current, "steeringWheelModel"
        c = np.array(c, float)
        rim = [c + r * np.array((0, np.sin(t), np.cos(t))) for t in np.radians(np.arange(0, 360, 45) + 22.5)]
        for a, b in zip(rim, rim[1:] + rim[:1]):
            self.rod(a, b, .026, "rubber", "Steering wheel", up=(1, 0, 0))
        self.rod(c - (0, 0, r * .95), c + (0, 0, r * .95), .02, "rubber")
        self.rod(c - (0, r * .95, 0), c, .02, "rubber", up=(1, 0, 0))
        self.box(c[0] - .02, c[0] + .02, c[1] - .03, c[1] + .03, c[2] - .03, c[2] + .03, "rubber")
        for p in self.sections["steeringWheelModel"]:
            p.pivot = self.units([c])[0]
        self.current = section
        self.rod(c, column, .035, "steel", "Steering column")

    def lamp(self, c, r=.10, depth=.14, note="Headlights"):
        """A headlight that looks forward, its glass covered but for a slit. c: middle of the glass."""
        x, y, z = c
        self.cyl((x - depth, y, z), (x - .03, y, z), r * .45, r, 8, "lamp", note, flat=1)
        self.cyl((x - .03, y, z), (x, y, z), r * 1.06, r * .96, 8, "lamp", lens=1)

    def notek(self, c):
        """The blackout driving lamp under its flat hood."""
        x, y, z = c
        self.box(x - .09, x + .05, y, y + .045, z - .065, z + .065, "notek", "Blackout driving lamp")
        self.box(x - .07, x + .075, y + .045, y + .065, z - .075, z + .075, "steel")
        self.rod((x - .03, y - .07, z), (x - .03, y, z), .03, "steel")

    def shovel(self, c, length=.95, side=1, note="Spade"):
        """Lies along x on a side of the vehicle; c: end of its handle."""
        x, y, z = c
        self.rod((x, y, z), (x + length * .68, y, z), .034, "wood", note)
        self.box(x + length * .68, x + length, y - .10, y + .10, z - .01, z + .01, "steel")
        for k in (.2, .55):
            self.box(x + length * k, x + length * k + .03, y - .035, y + .035, z - .025 if side > 0 else z - .02, z + .02 if side > 0 else z + .025, "steel")

    def pick(self, c, length=.9, note="Pick"):
        x, y, z = c
        self.rod((x, y, z), (x + length, y, z), .034, "wood", note)
        self.rod((x + length - .03, y - .26, z), (x + length - .03, y + .22, z), .035, "steel", up=(0, 0, 1))
        for k in (.25, .7):
            self.box(x + length * k, x + length * k + .03, y - .035, y + .035, z - .025, z + .025, "steel")

    def can(self, c, along=True, note="Jerrycans"):
        """A 20 l can, c: middle of its lower side; along: its broad side faces z."""
        x, y, z = c
        w, d = (.17, .08) if along else (.08, .17)
        self.box(x - w, x + w, y, y + .40, z - d, z + d, "can", note)
        self.box(x - w * .6, x + w * .6, y + .40, y + .455, z - d * .35, z + d * .35, "can")

    def tow_hook(self, c, note="Towing hook"):
        """The jaw at the rear of a prime mover that takes the trail eye of a gun. c: the pin, in metres."""
        x, y, z = c
        self.box(x + .05, x + .16, y - .09, y + .09, z - .09, z + .09, "steel", note, hook=1)
        for h in (-.055, .055):
            self.box(x - .05, x + .05, y + h - .018, y + h + .018, z - .065, z + .065, "steel")
        self.rod((x, y - .11, z), (x, y + .13, z), .035, "steel", up=(1, 0, 0))

    def hook_units(self, c):
        return [round(float(v), 2) for v in self.units([c])[0]]
