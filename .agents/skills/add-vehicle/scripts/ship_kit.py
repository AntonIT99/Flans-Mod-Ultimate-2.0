"""What large ships need beyond vehicle_kit: storeys from outlines, decks as plates, railings as one cut-out plate, and a quick texture layout.

Metres: x forward from the middle of the ship, y up from the waterline, z to starboard. An outline is a list of (x, half breadth) from stern to bow.
Walls and decks are separate boxes. One box for both would need a texture as high as the ship is wide.
"""
import numpy as np

import vehicle_kit as kit

LR = kit.SIDES


class Ship(kit.Model):
    def __init__(self):
        super().__init__(16., 0.)
        self.fineness = 1  # texture pixels per pixel of the hull for the parts that follow

    def add(self, parts, note=None, **extra):
        super().add(parts, note, **extra)
        for p in parts if isinstance(parts, list) else [parts]:
            p.w, p.h, p.d = (max(1, round(v * self.fineness)) for v in (p.w, p.h, p.d))
        return parts

    def rod(self, a, b, w, material, note=None, up=(0, 1, 0), h=None, **extra):
        """Long thin rods lie lengthwise in the texture."""
        p = super().rod(a, b, w, material, note, up, h, **extra)
        p.P = p.P[[0, 4, 7, 3, 1, 5, 6, 2]]
        if np.dot(np.cross(p.P[1] - p.P[0], p.P[3] - p.P[0]), p.P[4] - p.P[0]) < 0:
            p.P = p.P[[4, 5, 6, 7, 0, 1, 2, 3]]
        p.w, p.h, p.d = p.d, p.h, p.w
        return p

    def hexa(self, points, material, note=None, **extra):
        return self.add(self.corners(points, material), note, **extra)

    def sides(self, x0, x1, low, high, material, note=None, **extra):
        """Piece of the hull between two stations, of which only the sides show. low, high: (y, half breadth) at x0 and at x1."""
        (a, wa), (b, wb), (c, wc), (d, wd) = *low, *high
        q = [(x, y, s * w) for s in LR for x, y, w in ((x0, a, wa), (x1, b, wb), (x1, d, wd), (x0, c, wc))]
        p = self.corners(q, material)
        p.hide, p.d = frozenset(("top", "bottom", "left", "right")), 1
        return self.add(p, note, **extra)

    def plate(self, top, t, material, note=None, **extra):
        """Level or sloping plate that shows its upper side and its edges. top: four corners (x, y, z) in order, t: thickness downwards."""
        q = np.array(top, float)
        if np.cross(q[1] - q[0], q[3] - q[0])[1] > 0:  # keeps the visible side on the front of the box
            q = q[[1, 0, 3, 2]]
        p = self.corners(np.concatenate([q, q - (0, t, 0)]), material)
        p.hide = frozenset(("back",))
        return self.add(p, note, **extra)

    def deck(self, outline, y, material, note=None, t=.12, over=0., under=None):
        """Deck plates along an outline. y: height or a function of x, over: how far they stick out beyond it, under: outline of the house on this deck, below which it is left out."""
        height = y if callable(y) else lambda x: y
        at = lambda line, x: float(np.interp(x, *zip(*line)))
        for (x0, _), (x1, _) in zip(outline, outline[1:]):
            if x1 - x0 < .02:
                continue
            cuts = [x0, *(x for x, _ in under or () if x0 + .05 < x < x1 - .05), x1]
            inner = [at(under, x) - .4 if under and under[0][0] < x < under[-1][0] else 0 for x in cuts]
            pieces = []  # (x, x, half breadth of the gap at both)
            for a, b, i, j in zip(cuts, cuts[1:], inner, inner[1:]):
                i, j = (i, j) if min(i, j) > 1.5 else (0, 0)
                if pieces and not pieces[-1][3] and not i:
                    pieces[-1] = pieces[-1][0], b, 0, 0
                else:
                    pieces.append((a, b, i, j))
            for a, b, i, j in pieces:
                v, w = ((x, height(x), at([(x0, outline_w(outline, x0, 1)), (x1, outline_w(outline, x1, -1))], x) + over) for x in (a, b))
                if i:
                    for s in LR:
                        self.plate([(v[0], v[1], s * i), (w[0], w[1], s * j), (w[0], w[1], s * w[2]), (v[0], v[1], s * v[2])], t, material, note)
                else:
                    self.plate([(v[0], v[1], -v[2]), (w[0], w[1], -w[2]), (w[0], w[1], w[2]), (v[0], v[1], v[2])], t, material, note)

    def house(self, outline, y0, y1, material, note=None, roof="roof", top=None, over=.12, ends=True, under=None):
        """Storey with walls along the outline and a deck on top. top: outline with as many points at y1, for walls that lean."""
        top = top or outline
        for (x0, w0), (x1, w1), (u0, v0), (u1, v1) in zip(outline, outline[1:], top, top[1:]):
            q = [(x, y, s * w) for s in LR for x, y, w in ((x0, y0, w0), (x1, y0, w1), (u1, y1, v1), (u0, y1, v0))]
            p = self.corners(q, material)
            p.hide, p.d = frozenset(("top", "bottom", "left", "right")), 1
            self.add(p, note)
        for k, s in ((0, -1), (-1, 1)):
            if ends and outline[k][1] > .15:
                (x, w), (u, v) = outline[k], top[k]
                self.hexa([(x - s * .06, y0, -w), (x - s * .06, y0, w), (u - s * .06, y1, v), (u - s * .06, y1, -v), (x + s * .02, y0, -w), (x + s * .02, y0, w), (u + s * .02, y1, v),
                           (u + s * .02, y1, -v)], material, note)
        if roof:
            self.deck(top, y1 + .06, roof, "Decks of the superstructure", over=over, under=under)

    def wall(self, outline, y0, y1, material, note=None, t=.08):
        """Upright plates along an outline on both sides, such as a bulwark."""
        for (x0, w0), (x1, w1) in zip(outline, outline[1:]):
            n = np.array((-(w1 - w0), x1 - x0)) / np.hypot(x1 - x0, w1 - w0)
            for s in LR:
                self.hexa([(x - k * n[0] * t, y, s * (w - k * n[1] * t)) for k in (0, 1) for x, w, y in ((x0, w0, y0), (x1, w1, y0), (x1, w1, y1), (x0, w0, y1))], material, note)

    def fence(self, points, height=1.1, note="Railings", mirrored=True):
        """Railing as thin plates, whose texture has holes between posts and bars. points: (x, y, z) at the foot."""
        for s in LR if mirrored else (1,):
            for a, b in zip(points, points[1:]):
                a, b = np.array(a, float) * (1, 1, s), np.array(b, float) * (1, 1, s)
                n = np.cross(b - a, (0, 1, 0))
                n *= .02 / np.linalg.norm(n)
                up = np.array((0, height, 0))
                p = self.corners([a - n, b - n, b - n + up, a - n + up, a + n, b + n, b + n + up, a + n + up], "fence")
                p.hide = frozenset(("top", "bottom", "left", "right"))
                self.add(p, note, run=(a * self.U, b * self.U))

    def ring(self, cx, cz, r, y0, y1, n, material, note=None, roof=None, arc=(0, 360)):
        """Round bulwark of n plates."""
        t = np.radians(np.linspace(*arc, n + 1))
        for a, b in zip(t, t[1:]):
            q = [(cx + R * np.cos(k), y, cz + R * np.sin(k)) for R in (r, r - .08) for k, y in ((a, y0), (b, y0), (b, y1), (a, y1))]
            self.hexa(q, material, note)
        if roof:
            self.cyl((cx, y0 - .12, cz), (cx, y0, cz), r, r, n, roof, note)


def outline_w(outline, x, side):
    """Half breadth at a point of an outline. Where it jumps, side 1 takes the value ahead of the jump and -1 the one behind it."""
    w = [v for u, v in outline if u == x]
    return w[-1] if side > 0 else w[0]


def twins(sections, pivots):
    """Puts guns of one kind on the same place of the texture. pivots: section -> pivot in units. Returns the parts that need a place and a list of (copy, original)."""
    first, copies, own = {}, [], []
    for name, parts in sections.items():
        for p in parts:
            key = name in pivots and (p.mat, p.hide, p.w, p.h, p.d, (p.P - pivots[name]).round(1).tobytes())
            if key and key in first:
                copies.append((p, first[key]))
            else:
                own.append(p)
                if key:
                    first[key] = p
    return own, copies


def shelves(parts, width):
    """Texture layout for thousands of boxes: every box at the lowest place of the skyline, high ones first. Returns the height in units.

    Hidden faces at the border of a box layout get no room.
    """
    spans = {}
    for p in parts:
        r = [q for (face, _), q in zip(kit.FACES, kit.rects(p.w, p.h, p.d, 0, 0)) if face not in p.hide]
        spans[id(p)] = min(q[0] for q in r), min(q[1] for q in r), max(q[2] for q in r), max(q[3] for q in r)
    line = np.zeros(width, int)
    for p in sorted(parts, key=lambda p: (spans[id(p)][1] - spans[id(p)][3], spans[id(p)][0] - spans[id(p)][2])):
        u0, v0, u1, v1 = spans[id(p)]
        w = u1 - u0
        tops = np.lib.stride_tricks.sliding_window_view(line, w).max(1)[max(0, u0):]
        x = int(tops.argmin()) + max(0, u0)
        y = max(int(tops.min()), v0)
        p.uv = x - u0, y - v0
        line[x:x + w] = y + v1 - v0
    return int(line.max())
