"""What the five versions of the Panzer I share: placing of plates, wheels, lamps, tools, and the path of the track."""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, Part

LR = (-1, 1)


def unit(v):
    return np.array(v, float) / np.linalg.norm(v)


class Tank(Model):
    """The kit with helpers for mirrored parts and for plates that lie on a surface."""

    def sbox(self, s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return self.box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def sside(self, s, outline, z0, z1, material="paint", note=None, **extra):
        return self.side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def hexa(self, a, b, material="paint", note=None, **extra):
        """Two faces of four corners each, in the same order."""
        return self.add(self.corners(list(a) + list(b), material), note, **extra)

    def slab(self, quad, out, t0, t1, material, note=None, **extra):
        """A plate on a surface: its four corners, moved along the normal by t0 and t1."""
        q = [np.array(p, float) for p in quad]
        return self.hexa([p + np.array(out) * t0 for p in q], [p + np.array(out) * t1 for p in q], material, note, **extra)

    def flap(self, quad, a0, a1, b0, b1, t, material="visor", note=None, t0=-.01, **extra):
        """A plate on a part of a surface. quad: lower left, lower right, upper right, upper left, seen from outside.

        a runs in metres from the middle of the surface to its right, b in metres from its lower border upwards.
        """
        A, B, C, D = (np.array(p, float) for p in quad)
        m, across, up = (A + B) / 2, unit(B - A), (C + D) / 2 - (A + B) / 2
        up = unit(up - across * (up @ across))
        n = np.cross(across, up)
        return self.slab([m + across * a + up * b for a, b in ((a0, b0), (a1, b0), (a1, b1), (a0, b1))], n, t0, t, material, note, **extra)

    def inset(self, quad, u0, u1, v0, v1, t, material="visor", note=None, **extra):
        """Like flap, in parts of the width (u) and height (v) of the surface. Follows a surface that is twisted."""
        A, B, C, D = (np.array(p, float) for p in quad)
        q = [(A + (B - A) * u) * (1 - v) + (D + (C - D) * u) * v for u, v in ((u0, v0), (u1, v0), (u1, v1), (u0, v1))]
        return self.slab(q, unit(np.cross(q[2] - q[0], q[3] - q[1])), -.012, t, material, note, **extra)

    def wheel(self, c, z0, z1, r0, r1, n, material, note=None, face=None, **extra):
        """A disc that turns about z, r0 its radius at z0 and r1 at z1."""
        return self.cyl((c[0], c[1], z0), (c[0], c[1], z1), r0, r1, n, material, note, up=(0, 1, 0), face=face, **extra)

    def lamp(self, foot, height, r, length=.09, note="Headlights", **extra):
        """A headlight on a stalk, looking forward."""
        b = np.array(foot, float)
        k = b + (0, height, 0)
        self.rod(b - (0, .02, 0), b + (0, height, 0), .03, "paint", note, **extra)
        self.cyl(k + (-length * .5, 0, 0), k + (length * .2, 0, 0), r * .55, r, 8, "lamp", **extra)
        self.cyl(k + (length * .2, 0, 0), k + (length * .5, 0, 0), r, r, 8, "lamp", lens=1, **extra)

    def rope(self, points, w, material="cable", note="Tow cable", **extra):
        for a, b in zip(points, points[1:]):
            self.rod(a, b, w, material, note, **extra)

    def eye(self, a, b, drop, w=.03, note="Tow shackles"):
        """A bow that hangs between the points a and b."""
        a, b, d = np.array(a, float), np.array(b, float), np.array(drop, float)
        for p, q in ((a, a + d), (a + d, b + d), (b + d, b)):
            self.rod(p, q, w, "steel", note)

    def shift(self, x):
        """Moves everything but the track link along x, for a vehicle that was not built about its turret axis."""
        for section, parts in self.sections.items():
            for p in parts if section != "fancyTrackModel" else ():
                p.P = (p.P + (x * self.U, 0, 0)).round(3)
                if hasattr(p, "cen"):
                    p.cen = p.cen + (x * self.U, 0, 0)

    def link(self, corners, material, note=None):
        """A box of a track link in units: x along the track, +y towards the ground, z across."""
        x0, x1, y0, y1, z0, z1 = corners
        q = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
        return self.add(Part(q, material, 1), note)


def track(sprocket, rs, idler, ri, ground, gy, top, sag=.008):
    """From the sprocket round the front, over the ground to the idler and back on top: points in metres.

    rs, ri: radius of the middle of the links on sprocket and idler; ground: first and last x on the ground at the height gy, the last None for an
    idler that stands on it; top: supports of the upper run from front to rear.
    """
    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    g0, g1 = (ground[0], gy), ground[1] and (ground[1], gy)
    pts = arc(sprocket, rs, tan(sprocket, rs, top[0], -1) % 360, (tan(sprocket, rs, g0, 1) + 180) % 360 - 180, 11)
    pts += [g0] + ([g1] if g1 else [])
    pts += arc(idler, ri, tan(idler, ri, g1, -1) % 360 - 360 if g1 else -90, tan(idler, ri, top[-1], 1) % 360 - 360, 11)
    for a, b in zip(top[::-1], top[-2::-1]):
        pts += [a, ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2 - sag)]
    return pts + [top[0]]
