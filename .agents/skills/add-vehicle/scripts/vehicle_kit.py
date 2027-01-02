"""Builds a vehicle from boxes given in metres, paints it by position, draws previews and writes its Java class and icon.

Coordinates of the builder: x forward from the turret axis (or the middle of the vehicle), y above the ground, z to the right.
The model itself uses 16 units per metre with the ground at Model.ground. Needs numpy and Pillow.
See scripts/tiger_ausf_h1 for a complete vehicle.
"""
import copy
import re

import numpy as np
from PIL import Image

PIXELS = 4  # texture pixels per model unit, see docs/vehicle-norms.md
FACES = [("left", (5, 1, 2, 6)), ("right", (0, 4, 7, 3)), ("top", (5, 4, 0, 1)), ("bottom", (2, 3, 7, 6)), ("front", (1, 0, 3, 2)), ("back", (4, 5, 6, 7))]
SECTIONS = ("bodyModel", "turretModel", "turretDoorCloseModel", "turretDoorOpenModel", "barrelModel", "animBarrelModel",
            "leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel", "gunModel")
POSITIONS = {"firing": "firingPositionModel", "travelling": "travellingPositionModel"}  # arrays of a towed gun for what it shows by itself and behind another vehicle
TRAILER_WHEELS = "travellingWheelModel"  # they turn, and like the travelling position they show only behind another vehicle
CLOSED, OPEN = ("turretDoorCloseModel", "bodyDoorCloseModel"), ("turretDoorOpenModel", "bodyDoorOpenModel")
SIDES = (-1, 1)


# ------------------------------------------------------------------ boxes
class Part:
    """A box with eight free corners in model units: 0-3 around one end, 4-7 the same way around the other."""

    def __init__(self, corners, material, density=1, note="", hide=(), flat=""):
        """hide: faces that never show, such as those between two boxes of a hull. They get no place of their own in the texture.
        flat: dimensions of w, h and d that only hidden faces use; they shrink to one unit."""
        P = np.array(corners, float)
        self.mat, self.note = material, note
        self.only = None  # name of the variant that has this part or a tuple of them, None for all; the skins of the others leave it transparent
        if np.dot(np.cross(P[1] - P[0], P[3] - P[0]), P[4] - P[0]) < 0:
            P = P[[4, 5, 6, 7, 0, 1, 2, 3]]
            hide = [{"front": "back", "back": "front"}.get(k, k) for k in hide]
        self.hide = frozenset(hide)
        self.P = P.round(3)

        def size(*edges):
            return max(1, int(round(max(np.linalg.norm(P[a] - P[b]) for a, b in edges) * density)))

        self.w, self.h, self.d = size((0, 1), (3, 2), (4, 5), (7, 6)), size((0, 3), (1, 2), (4, 7), (5, 6)), size((0, 4), (1, 5), (2, 6), (3, 7))
        for k in flat:
            setattr(self, k, 1)

    def shown(self, variant):
        """Whether this variant has the part. Without a variant all parts count."""
        return not variant or self.only is None or variant in ((self.only,) if isinstance(self.only, str) else self.only)


def frame(centre, normal, up):
    n = np.array(normal, float) / np.linalg.norm(normal)
    u = np.array(up, float)
    u -= n * (u @ n)
    u /= np.linalg.norm(u)
    t = np.cross(u, n)
    return lambda a, b, r: np.array(centre, float) + a * t + b * u + r * n


def disc(f, sides, r0, y0, r1, y1):
    """Corners of the slabs that make a regular frustum around the normal of frame f. It takes sides / 2 - 1 boxes."""
    cuts = sorted(round(-np.cos(np.pi / sides + 2 * np.pi * i / sides), 6) for i in range(sides // 2))
    slabs = []
    for z0, z1 in zip(cuts, cuts[1:]):
        x0, x1 = np.sqrt(1 - z0 * z0), np.sqrt(1 - z1 * z1)
        q = []
        for z, x in ((z0, x0), (z1, x1)):
            q += [f(-x * r0, z * r0, y0), f(x * r0, z * r0, y0), f(x * r1, z * r1, y1), f(-x * r1, z * r1, y1)]
        slabs.append(q)
    return slabs


class Model:
    """Collects boxes per section. The sections are the arrays of ModelVehicle."""

    def __init__(self, units=16., ground=-10.):
        self.U, self.G = units, ground
        self.sections = {k: [] for k in SECTIONS}
        self.attachments = {}  # vehicle attachment -> its sections, each with the array of ModelVehicle that it fills in the attachment's own class
        self.current = "bodyModel"

    def section(self, name):
        self.current = name

    def attachment(self, name, arrays):
        """Adds the sections of an attachment that comes as an item of its own. They share the texture of the vehicle."""
        self.attachments[name] = arrays
        self.sections.update({k: [] for k in arrays})

    def parts(self):
        """All parts with a place of their own in the texture. What a towed gun shows on the road has the place of its twin in the firing position."""
        twins = len(self.sections.get(POSITIONS["firing"], ()))
        return [p for k in self.sections for p in self.sections[k][twins if k == POSITIONS["travelling"] else 0:]]

    def share_texture(self):
        """Gives the travelling position the texture of the firing position, whose parts were drawn by the same code in the same order. Further parts, such as a
        trailer, come after them and have places of their own."""
        for p, twin in zip(self.sections[POSITIONS["travelling"]], self.sections[POSITIONS["firing"]]):
            assert p.mat == twin.mat
            p.uv, p.w, p.h, p.d = twin.uv, twin.w, twin.h, twin.d

    def units(self, points):
        q = np.array(points, float) * self.U
        q[:, 1] += self.G
        return q

    def add(self, parts, note=None, **extra):
        for p in (parts if isinstance(parts, list) else [parts]):
            if note:
                p.note = note
            for key, value in extra.items():
                setattr(p, key, value)
            p.sec = self.current
            self.sections[self.current].append(p)
        return parts

    def corners(self, points, material):
        return Part(self.units(points), material)

    def box(self, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        q = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
        return self.add(self.corners(q, material), note, **extra)

    def side(self, outline, z0, z1, material="paint", note=None, **extra):
        """Outline seen from the side: rear bottom, front bottom, front top, rear top."""
        return self.add(self.corners([(x, y, z0) for x, y in outline] + [(x, y, z1) for x, y in outline], material), note, **extra)

    def plan(self, outline, y0, y1, material="paint", note=None, y1f=None, **extra):
        """Outline seen from above: rear left, front left, front right, rear right. y1f is the top of the front edge."""
        a, b, c, d = outline
        t = y1f or y1
        q = [(a[0], y0, a[1]), (b[0], y0, b[1]), (b[0], t, b[1]), (a[0], y1, a[1]), (d[0], y0, d[1]), (c[0], y0, c[1]), (c[0], t, c[1]), (d[0], y1, d[1])]
        return self.add(self.corners(q, material), note, **extra)

    def rod(self, a, b, w, material, note=None, up=(0, 1, 0), h=None, **extra):
        """Bar from a to b, w wide and h high."""
        a, b, u = np.array(a, float), np.array(b, float), np.array(up, float)
        length = np.linalg.norm(b - a)
        if abs((b - a) @ u) / length > .98:
            u = np.array((1., 0, 0))
        f, h, q = frame(a, b - a, u), h or w, []
        for r in (0, length):
            q += [f(-w / 2, -h / 2, r), f(w / 2, -h / 2, r), f(w / 2, h / 2, r), f(-w / 2, h / 2, r)]
        return self.add(Part(self.units(q), material), note, **extra)

    def cyl(self, a, b, r0, r1, sides, material, note=None, up=(0, 1, 0), **extra):
        """Round part from a to b. Its centre, axis and radius stay on the boxes for painting and for the pivot of wheels."""
        a, b, u = np.array(a, float), np.array(b, float), np.array(up, float)
        d, length = b - a, np.linalg.norm(b - a)
        if abs(d @ u) / length > .98:
            u = np.array((1., 0, 0))
        parts = [Part(self.units(Part(q, material).P), material) for q in disc(frame(a, d, u), sides, r0, 0, r1, length)]
        centre = (a + b) / 2 * self.U
        centre[1] += self.G
        return self.add(parts, note, cen=centre, axis=d / length, rad=max(r0, r1) * self.U, **extra)

    def links(self, path, pitch, offset):
        """The links of both sides as the game places them. path: points in metres, pitch in units, offset of the track in metres.

        The +x end of a link points to the next point of the path. On a path that runs from the front over the ground to the rear, the ground is at +y
        of the link and the wheels are at -y. The still picture of the game's menus turns the links the other way round: judge them on a placed vehicle.
        """
        P = self.units([(x, y, 0) for x, y in path])[:, :2]
        Q = np.vstack([P, P[:1]])
        d = np.hypot(*np.diff(Q, axis=0).T)
        s, n, out = np.r_[0, np.cumsum(d)], round(d.sum() / pitch), []

        def at(t):
            return np.array([np.interp(t % d.sum(), s, Q[:, k]) for k in (0, 1)])

        for i in range(n):
            c = at(i * d.sum() / n)
            a = at((i + 1) * d.sum() / n) - c
            t = np.arctan2(a[1], a[0])
            R = np.array([[np.cos(t), -np.sin(t)], [np.sin(t), np.cos(t)]])
            for p in self.sections["fancyTrackModel"]:
                for sd in SIDES:
                    q = copy.copy(p)
                    L = p.P * (-1, 1, -1) if sd > 0 else p.P  # flipLeftFancyTrack turns the links of the right side
                    q.P = np.column_stack([L[:, :2] @ R.T + c, L[:, 2] + sd * offset * self.U])
                    out.append(q)
        return out

    def scene(self, links=(), open_hatches=False, variant=None, attached=(), travelling=False):
        """What is seen of the placed vehicle with the named attachments; with a variant without the parts of the others."""
        hidden = ["fancyTrackModel", *((POSITIONS["firing"],) if travelling else (POSITIONS["travelling"], TRAILER_WHEELS)), *(CLOSED if open_hatches else OPEN)]
        hidden += [k for name, arrays in self.attachments.items() if name not in attached for k in arrays]
        return [p for k in self.sections if k not in hidden for p in self.sections[k] if p.shown(variant)] + list(links)

    def report(self, ignore=()):
        """Boxes per section and size in metres. ignore: materials that do not count for the size, such as an aerial."""
        drawn = sum(len(v) for k, v in self.sections.items() if k not in ("fancyTrackModel", POSITIONS["travelling"], TRAILER_WHEELS, *OPEN))
        Q = np.concatenate([p.P for k in self.sections if k not in ("fancyTrackModel", POSITIONS["travelling"], TRAILER_WHEELS, *OPEN) for p in self.sections[k] if p.mat not in ignore])
        print({k: len(v) for k, v in self.sections.items()})
        print("boxes drawn", drawn, "+ link of", len(self.sections["fancyTrackModel"]))
        print("size in m", ((Q.max(0) - Q.min(0)) / self.U).round(3), "top", round((Q[:, 1].max() - self.G) / self.U, 3))


# ------------------------------------------------------------------ texture
def rects(w, h, d, u, v):
    """Where the six faces of a box lie in the texture, in the order of FACES."""
    return [(u + d + w, v + d, u + d + w + d, v + d + h), (u, v + d, u + d, v + d + h), (u + d, v, u + d + w, v + d), (u + d + w, v, u + d + w + w, v + d),
            (u + d, v + d, u + d + w, v + d + h), (u + d + w + d, v + d, u + d + w + d + w, v + d + h)]


def pack(parts, width, limit=1024, G=None):
    """Gives every box the lowest free place, tall ones first, and uses the two empty corners of a box layout too. Returns the height in units.

    G: places already taken. Parts packed first with an empty G of their own get the same places in every model that begins with them.
    """
    G, top, tried = np.zeros((limit, width), bool) if G is None else G, 0, {}  # tried: layout of a box -> rows above this one have no place for it

    def bits(row):
        """A row of places as one number, the first place is its lowest bit."""
        return int.from_bytes(np.packbits(row, bitorder="little").tobytes(), "little")
    taken = [bits(row) for row in G]
    for p in sorted(parts, key=lambda p: (-(p.d + p.h), -(p.d + p.w))):
        m = np.zeros((p.d + p.h, 2 * (p.d + p.w)), bool)
        for (face, _), (u1, v1, u2, v2) in zip(FACES, rects(p.w, p.h, p.d, 0, 0)):
            if face not in p.hide:
                m[v1:v2, u1:u2] = True
        h, w = m.shape
        key = m.shape, m.tobytes()
        runs = []  # equal rows of the box together: their number, and start and length of each run of used places
        for v in range(h):
            edge = np.flatnonzero(np.diff(np.r_[0, m[v].astype(int), 0]))
            row = [(int(a), int(b - a)) for a, b in zip(edge[::2], edge[1::2])]
            if runs and runs[-1][1] == row:
                runs[-1][0] += 1
            else:
                runs.append([1, row])
        starts = (1 << max(width - w + 1, 0)) - 1
        for y in range(tried.get(key, 0), limit - h):
            blocked, v = 0, y
            for count, row in runs:
                used = 0
                for g in taken[v:v + count]:
                    used |= g
                v += count
                for a, length in row:
                    wide, done = used >> a, 1
                    while done < length:  # a start is blocked when any place of the run is taken
                        step = min(done, length - done)
                        wide |= wide >> step
                        done += step
                    blocked |= wide
                if blocked & starts == starts:
                    break
            free = ~blocked & starts
            if free:
                x = (free & -free).bit_length() - 1
                G[y:y + h, x:x + w] |= m
                for k in range(h):
                    taken[y + k] |= bits(m[k]) << x
                p.uv, top, tried[key] = (x, y), max(top, y + h), y
                break
        else:
            raise ValueError("texture is full, make it wider")
    return top


def face_normal(p, idx):
    m = p.P[list(idx)]
    N = np.cross(m[2] - m[0], m[3] - m[1])
    length = np.linalg.norm(N)
    if length < 1e-9:
        return N, 0
    N = N / length
    return (-N if N @ (m.mean(0) - p.P.mean(0)) < 0 else N), length


def paint(parts, width, height, colour, variant=None):
    """colour(part, position in units, normal, distance to the border of the face in units) returns RGB per texel, or RGBA for wire mesh with holes.

    With a variant the parts of the others stay fully transparent, which hides them in the world, in the hand and in the distance view.
    """
    T = np.zeros((height * PIXELS, width * PIXELS, 4), np.uint8)
    for p in parts:
        if not p.shown(variant):
            continue
        for (face, idx), (u1, v1, u2, v2) in zip(FACES, rects(p.w, p.h, p.d, *p.uv)):
            if face in p.hide:
                continue
            nu, nv = (u2 - u1) * PIXELS, (v2 - v1) * PIXELS
            g, t = np.meshgrid((np.arange(nu) + .5) / nu, (np.arange(nv) + .5) / nv)
            s = 1 - g
            a, b, c, d = (p.P[i] for i in idx)
            S, Q = s[..., None], t[..., None]
            X = np.where(Q <= S, a + S * (b - a) + Q * (c - b), a + Q * (d - a) + S * (c - d))
            lu, lv = np.linalg.norm(a - b + d - c) / 2, np.linalg.norm(a - d + b - c) / 2
            edge = np.minimum(np.minimum(s, 1 - s) * lu, np.minimum(t, 1 - t) * lv)
            area = T[v1 * PIXELS:v2 * PIXELS, u1 * PIXELS:u2 * PIXELS]
            C = colour(p, X, face_normal(p, idx)[0], edge)
            area[..., :3] = np.clip(C[..., :3], 0, 255)
            area[..., 3] = 255 if C.shape[-1] == 3 else C[..., 3]
    return T


LATTICE = np.random.default_rng(7).random((32, 32, 32))


def noise(X, f):
    """Smooth noise from 0 to 1 at a position, so that it runs on across the borders of boxes. f: spots per unit."""
    q = X * f + 100
    i = np.floor(q).astype(int)
    t = q - i
    t = t * t * (3 - 2 * t)
    (x0, x1), (y0, y1), (z0, z1) = ((1 - t[..., n], t[..., n]) for n in range(3))
    (i0, i1), (j0, j1), (k0, k1) = ((i[..., n] % 32, (i[..., n] + 1) % 32) for n in range(3))
    r = 0
    for u, a in ((x0, i0), (x1, i1)):
        for v, b in ((y0, j0), (y1, j1)):
            for w, c in ((z0, k0), (z1, k1)):
                r = r + LATTICE[a, b, c] * (u * v * w)
    return r


def fbm(X, f):
    return (noise(X, f) * 4 + noise(X + 3.3, f * 2) * 2 + noise(X + 7.7, f * 4)) / 7


# ------------------------------------------------------------------ preview
def render(parts, T, yaw, pitch, W=420, H=420, zoom=150, c=(0, 0, 0), ss=2, bg=(96, 108, 122), alpha=False):
    """Draws the parts with the texture T without the game. zoom: pixels per unit, c: point in the middle of the picture."""
    W, H, zoom = W * ss, H * ss, zoom * ss
    depth, img, T = np.full((H, W), 1e9), np.zeros((H, W, 4)), T.astype(float)
    img[..., :3] = bg
    a, b = np.radians(yaw), np.radians(pitch)
    R = np.array([[1, 0, 0], [0, np.cos(b), np.sin(b)], [0, -np.sin(b), np.cos(b)]])
    R = R @ np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]]) @ np.diag([1., -1, -1])
    lights = [np.array(v) / np.linalg.norm(v) for v in ((.2, 1, .7), (-.2, 1, -.7))]
    solid = T[..., 3] > 127 if T.shape[2] > 3 else np.ones(T.shape[:2], bool)
    for p in parts:
        if not solid[p.uv[1] * PIXELS:(p.uv[1] + p.d + p.h) * PIXELS, p.uv[0] * PIXELS:(p.uv[0] + 2 * (p.d + p.w)) * PIXELS].any():
            continue
        V = (p.P - c) @ R.T
        for (face, idx), (u1, v1, u2, v2) in zip(FACES, rects(p.w, p.h, p.d, *p.uv)):
            N, length = face_normal(p, idx)
            if face in p.hide or not length or not alpha and (R @ N)[2] > .02 and solid[v1 * PIXELS:v2 * PIXELS, u1 * PIXELS:u2 * PIXELS].all():
                continue  # the far side of a closed box
            q, shade = V[list(idx)], min(1, .4 + .6 * sum(max(0, N @ v) for v in lights))
            t = np.array([(u2, v1), (u1, v1), (u1, v2), (u2, v2)]) * PIXELS
            sx, sy = W / 2 + q[:, 0] * zoom, H / 2 + q[:, 1] * zoom
            for tri in ([0, 1, 2], [0, 2, 3]):
                X, Y, Z, UV = sx[tri], sy[tri], q[tri, 2], t[tri]
                x0, x1, y0, y1 = max(0, int(X.min())), min(W - 1, int(X.max()) + 1), max(0, int(Y.min())), min(H - 1, int(Y.max()) + 1)
                den = (Y[1] - Y[2]) * (X[0] - X[2]) + (X[2] - X[1]) * (Y[0] - Y[2])
                if x1 <= x0 or y1 <= y0 or abs(den) < 1e-9:
                    continue
                gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + .5, np.arange(y0, y1 + 1) + .5)
                a0 = ((Y[1] - Y[2]) * (gx - X[2]) + (X[2] - X[1]) * (gy - Y[2])) / den
                a1 = ((Y[2] - Y[0]) * (gx - X[2]) + (X[0] - X[2]) * (gy - Y[2])) / den
                a2 = 1 - a0 - a1
                z = a0 * Z[0] + a1 * Z[1] + a2 * Z[2]
                u = np.clip(a0 * UV[0, 0] + a1 * UV[1, 0] + a2 * UV[2, 0], u1 * PIXELS, u2 * PIXELS - 1).astype(int)
                v = np.clip(a0 * UV[0, 1] + a1 * UV[1, 1] + a2 * UV[2, 1], v1 * PIXELS, v2 * PIXELS - 1).astype(int)
                area = (slice(y0, y1 + 1), slice(x0, x1 + 1))
                ok = (a0 >= -1e-6) & (a1 >= -1e-6) & (a2 >= -1e-6) & (z < depth[area] - 1e-5)
                if T.shape[2] > 3:
                    ok &= T[v, u, 3] > 127  # holes of a mesh
                depth[area][ok] = z[ok]
                img[area][ok] = np.c_[T[v, u][ok][:, :3] * shade, np.full(ok.sum(), 255)]
    im = Image.fromarray(np.clip(img, 0, 255).astype("uint8"))
    im = im if alpha else im.convert("RGB")
    return im.resize((W // ss, H // ss), Image.LANCZOS) if ss > 1 else im


VIEWS = [("right", 0, 0), ("left", 180, 0), ("front", -90, 0), ("rear", 90, 0), ("top", 0, -89.9), ("q1", -40, -20), ("q2", 140, -25), ("q3", -130, -25), ("q4", 40, -28)]


def sheet(parts, T, path, zoom=9, views=VIEWS, cols=3, size=(1300, 640), c=(20, 14, 0)):
    """All views in one picture. Look at it after every change of the geometry or the paint."""
    o = Image.new("RGB", (size[0] * cols, size[1] * -(-len(views) // cols)))
    for i, (_, yaw, pitch) in enumerate(views):
        o.paste(render(parts, T, yaw, pitch, *size, zoom, c, ss=1), (i % cols * size[0], i // cols * size[1]))
    o.save(path)


def icon(parts, T, size=64, fill=62, yaw=0, pitch=0):
    """Side view as an item icon: few shades and a dark outline of one pixel, see docs/icon-norms.md. fill: width of the model in pixels."""
    P, n = np.concatenate([p.P for p in parts]), size * 4
    c, zoom = (P.min(0) + P.max(0)) / 2, fill / (P.max(0) - P.min(0))[0]
    im = np.asarray(render(parts, T, yaw, pitch, n, n, zoom * 4, c=c, ss=1, alpha=True)).astype(float)
    solid = im[..., 3] > 0
    count = solid.reshape(size, 4, size, 4).sum((1, 3))
    C = (im[..., :3] * solid[..., None]).reshape(size, 4, size, 4, 3).sum((1, 3)) / np.maximum(count, 1)[..., None]
    on = count >= 7
    mean = C[on].mean()
    C = np.round(np.clip((C - mean) * 1.12 + min(max(mean * 1.35, 92), 150), 0, 255) / 18) * 18
    o = np.zeros((size, size, 4), np.uint8)
    o[on, :3], o[on, 3] = np.clip(C[on], 0, 255), 255
    pad = np.pad(on, 1)
    o[(pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~on] = (16, 16, 18, 255)
    return Image.fromarray(o)


# ------------------------------------------------------------------ Java class
def number(v):
    s = ("%.3f" % v).rstrip("0").rstrip(".")
    return ("0" if s == "-0" else s) + "F"


def shape_box(p):
    """Arguments of addShapeBox for a part."""
    base, dim, off = p.P.min(0).round(3), (p.w, p.h, p.d), []
    for j, far in zip((0, 1, 5, 4, 3, 2, 6, 7), ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1), (0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1))):
        off += [p.P[j][k] - (base[k] + dim[k]) if far[k] else base[k] - p.P[j][k] for k in range(3)]
    return ", ".join(map(number, base)) + f", {p.w}, {p.h}, {p.d}, 0F, " + ", ".join(map(number, off))


def read_back(arguments):
    """The corners the game makes from the written numbers."""
    q = [float(t.rstrip("F")) for t in arguments.split(", ")]
    (x, y, z, w, h, d), e = q[:6], np.array(q[7:]).reshape(8, 3)
    X, Y, Z = x + w, y + h, z + d
    return np.array([(x - e[0][0], y - e[0][1], z - e[0][2]), (X + e[1][0], y - e[1][1], z - e[1][2]), (X + e[5][0], Y + e[5][1], z - e[5][2]),
                     (x - e[4][0], Y + e[4][1], z - e[4][2]), (x - e[3][0], y - e[3][1], Z + e[3][2]), (X + e[2][0], y - e[2][1], Z + e[2][2]),
                     (X + e[6][0], Y + e[6][1], Z + e[6][2]), (x - e[7][0], Y + e[7][1], Z + e[7][2])])


METHOD_BOXES = 300  # a method of a Java class may hold 64 KB, which is about 400 boxes


def write_class(model, path, name, package, doc, texture, trunnion, methods, bow_gun=None, links=(), mount=None, mounts=None, suppress=None, turrets=None):
    """Writes the ModelVehicle class and checks every box against the numbers written.

    texture: width and height in units; trunnion: x and y in metres, None without a main gun; methods: section -> name of its init method;
    bow_gun: pivot in metres of the gun in section gunModel, registered as PassengerGun1;
    links: the placed track links, on whose underside the vehicle rests;
    mount: name of the seat gun and a point in metres of the vertical axis, for an open mount in section mountModel that carries a handheld weapon;
    mounts: the same for several mounts, section -> (name of the seat gun, point in metres, name of the array).
    turrets: small turrets that aim with a seat of their own, section -> (name of the seat gun, pivot in metres, section of what also pitches).
    suppress: rule and reason of a false alarm of the static analysis, such as a coordinate taken for a constant.
    A part with the attribute pivot, a point in units, turns about it. Wheels that steer and a steering wheel need one for all their parts.
    """
    U, G = model.U, model.G
    pivot = np.array([trunnion[0] * U, trunnion[1] * U + G, 0.]) if trunnion else None
    seat_guns = {}  # section -> name of the seat gun, pivot, name of the array
    if bow_gun is not None:
        seat_guns["gunModel"] = "PassengerGun1", model.units([bow_gun])[0], "bowGunModel"
    mounts = mounts or ({} if mount is None else {"mountModel": (*mount, "roofMountModel")})
    for k, (gun, point, array) in mounts.items():
        seat_guns[k] = gun, model.units([point])[0], array
    for k, (gun, point, pitching) in (turrets or {}).items():
        for section in (k, pitching):
            seat_guns[section] = gun, model.units([point])[0], section
    fields = [section for k, (_, _, pitching) in (turrets or {}).items() for section in (k, pitching)]  # kept until both rows of the gun are there
    o = [f"package {package};", "", "import com.flansmod.client.model.ModelVehicle;", "import com.flansmod.client.tmt.ModelRendererTurbo;",
         *(["import com.flansmod.common.vector.Vector3f;"] if trunnion else []), "", "/**"] + [" * " + line for line in doc] + [" */", *([f'@SuppressWarnings("{suppress[0]}") // {suppress[1]}'] if suppress else []),
         f"public class {name} extends ModelVehicle", "{",
         f"    private static final int TEXTURE_X = {texture[0]};", f"    private static final int TEXTURE_Y = {texture[1]};", ""]
    if trunnion:
        o += ["    /** Trunnions of the main gun, about which mantlet and barrel pitch. */", f"    private static final float TRUNNION_X = {number(pivot[0])};",
              f"    private static final float TRUNNION_Y = {number(pivot[1])};", ""]
    if fields:
        o += [f"    private final ModelRendererTurbo[] {k} = new ModelRendererTurbo[{len(model.sections[k])}];" for k in fields] + [""]
    o += [f"    public {name}()", "    {"]
    for k, method in methods.items():
        o += ([] if k in seat_guns else [f"        {k} = new ModelRendererTurbo[{len(model.sections[k])}];"]) + [f"        {method}();"]
    for k, (gun, _, pitching) in (turrets or {}).items():
        o += [*(["", "        // Small turrets: the first row only traverses, the second also pitches."] if k == fields[0] else []),
              f'        registerGunModel("{gun}", new ModelRendererTurbo[][]{{{k}, {pitching}}});']
    o += ["", *(["        barrelAttach = new Vector3f(TRUNNION_X / 16F, TRUNNION_Y / 16F, 0F);"] if trunnion else []),
          *(["        // The horns of a link are not in its middle, so the right track needs the links turned round.", "        flipLeftFancyTrack = true;"]
            if model.sections["fancyTrackModel"] else []), "    }"]
    if len(links):
        depth = round(-min(p.P[:, 1].min() for p in links), 2)
        o += ["", "    /** The vehicle rests on its track links, which the measurement of the wheels and the hull leaves out. */", "    @Override",
              "    public float groundContactDepth()", "    {", f"        return {number(depth)};", "    }"]
    worst = count = 0
    for k, method in methods.items():
        array, note = seat_guns[k][2] if k in seat_guns else k, None
        o += ["", f"    private void {method}()", "    {"]
        if k in seat_guns and k not in fields:
            o.append(f"        ModelRendererTurbo[] {array} = new ModelRendererTurbo[{len(model.sections[k])}];")
        for i, p in enumerate(model.sections[k]):
            if i and i % METHOD_BOXES == 0:  # the rest goes into a method of its own
                more = f"{method}{i // METHOD_BOXES + 1}"
                o += [f"        {more}();", "    }", "", f"    private void {more}()", "    {"]
                note = None
            origin = p.pivot if hasattr(p, "pivot") else pivot if k in ("barrelModel", "animBarrelModel") else p.cen if "Wheel" in k else seat_guns[k][1] if k in seat_guns \
                else np.zeros(3) if k == "fancyTrackModel" else p.P.min(0).round(3)
            origin = np.round(origin, 3)
            q = copy.copy(p)
            q.P = (p.P - origin).round(3)
            if p.note != note and p.note:
                o.append("        // " + p.note)
            note = p.note
            arguments = shape_box(q)
            o += [f"        {array}[{i}] = new ModelRendererTurbo(this, {p.uv[0]}, {p.uv[1]}, TEXTURE_X, TEXTURE_Y);", f"        {array}[{i}].addShapeBox({arguments});"]
            if k == "barrelModel":
                o.append(f"        {array}[{i}].setRotationPoint(TRUNNION_X, TRUNNION_Y, 0F);")
            elif k not in ("animBarrelModel", "fancyTrackModel"):
                o.append(f"        {array}[{i}].setRotationPoint({', '.join(map(number, origin))});")
            worst, count = max(worst, np.abs(read_back(arguments) - q.P).max()), count + 1
        if k == "gunModel":
            o += ["", "        // The base is part of the hull; the ball turns and pitches as a whole.",
                  f'        registerGunModel("{seat_guns[k][0]}", new ModelRendererTurbo[][]{{new ModelRendererTurbo[0], {array}}});']
        if k in mounts:
            o += ["", "        // The arm only traverses; the weapon it carries is the handheld one, placed by HandheldGun in the definition.",
                  f'        registerGunModel("{seat_guns[k][0]}", new ModelRendererTurbo[][]{{{array}}});']
        o.append("    }")
    save_class(path, name, o, count, worst)


def write_attachment(model, attachment, path, name, package, doc, texture):
    """Writes the class of an attachment. It holds nothing but the attachment's parts, in the frame and with the texture of the vehicle."""
    arrays = model.attachments[attachment]
    o = [f"package {package};", "", "import com.flansmod.client.model.ModelVehicle;", "import com.flansmod.client.tmt.ModelRendererTurbo;", "", "/**"] \
        + [" * " + line for line in doc] + [" */", f"public class {name} extends ModelVehicle", "{", f"    private static final int TEXTURE_X = {texture[0]};",
                                            f"    private static final int TEXTURE_Y = {texture[1]};", "", f"    public {name}()", "    {"]
    o += [f"        init{field[0].upper()}{field[1:-5]}();" for field in arrays.values()] + ["    }"]
    worst = count = 0
    for k, field in arrays.items():
        o += ["", f"    private void init{field[0].upper()}{field[1:-5]}()", "    {", f"        {field} = new ModelRendererTurbo[{len(model.sections[k])}];"]
        for i, p in enumerate(model.sections[k]):
            origin = p.P.min(0).round(3)
            q = copy.copy(p)
            q.P = (p.P - origin).round(3)
            arguments = shape_box(q)
            o += [f"        {field}[{i}] = new ModelRendererTurbo(this, {p.uv[0]}, {p.uv[1]}, TEXTURE_X, TEXTURE_Y);", f"        {field}[{i}].addShapeBox({arguments});",
                  f"        {field}[{i}].setRotationPoint({', '.join(map(number, origin))});"]
            worst, count = max(worst, np.abs(read_back(arguments) - q.P).max()), count + 1
        o.append("    }")
    save_class(path, name, o, count, worst)


def save_class(path, name, lines, count, worst):
    text = "\n".join(lines + ["}"]) + "\n"
    # The compiler does not notice two shapes on one box, and the game would then draw the tank in pieces.
    assert re.findall(r"(\w+\[\d+]) = new ModelRendererTurbo\(", text) == [k for k, more in re.findall(r"(\w+\[\d+])(?:\.(setTextureOffset)\([^\n]*\n *\1)?\.addShapeBox", text) if not more]
    path.write_text(text, encoding="utf-8", newline="\n")
    print(name, count, "boxes, largest error in units", worst)
