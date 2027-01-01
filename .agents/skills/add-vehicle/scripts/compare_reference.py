"""Compares a vehicle with a reference mesh: overlap of the silhouettes, both surfaces side by side, and cross-sections.

    python compare_reference.py <model.py> <reference.npz> <output folder> [--raise 0.035] [--kind g] [--variant late] [--attached plates] [--skip rod] [--cut side=0 --cut top=2.2 --cut front=-1.0]

The model file must define one vehicle_kit.Model, or a function build that makes one for each --kind. The reference holds the array T, triangles of shape (n, 3, 3) in metres with the axes of
the model: x forward, y up from the ground, z to the right. Reference pictures: grey is one surface each, red the reference, blue ours.
--raise lifts the reference if its ground is not at 0. A cut is a plane: side = at this z, top = at this height, front = at this x.
Keep reference meshes and these pictures out of the repository.
"""
import argparse
import importlib.util
import sys
from multiprocessing import Pool
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from vehicle_kit import Model

QUADS = [(0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (3, 7, 6, 2), (0, 4, 7, 3), (1, 2, 6, 5)]
VIEWS = {"side": (0, 1, 2, 1), "left": (0, 1, 2, -1), "top": (0, 2, 1, 1), "front": (2, 1, 0, 1), "rear": (2, 1, 0, -1)}  # across, up, depth, near side
PLANES = {"side": (2, 0, 1), "top": (1, 0, 2), "front": (0, 2, 1)}  # cut axis, across, up


def load_model(path, variant=None, skip=(), kind=None, attached=()):
    sys.path.insert(0, str(path.resolve().parent))
    spec = importlib.util.spec_from_file_location("model", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    module = module.build(kind) if kind else module
    tank = module if isinstance(module, Model) else next(v for v in vars(module).values() if isinstance(v, Model))
    links = module.links() if hasattr(module, "links") and module is not tank else ()
    T = []
    for p in tank.scene(links, variant=variant, attached=attached):
        if p.mat in skip or p.sec in skip:
            continue
        for q in QUADS:
            a = p.P[list(q)]
            T += [a[[0, 1, 2]], a[[0, 2, 3]]]
    T = np.array(T)
    T[..., 1] -= tank.G
    return T / tank.U


def surface(T, view, b, s):
    """Shaded picture, mask and depth by rasterising, quick for meshes of many thousand triangles. b: left, right, bottom, top; s: pixels per metre."""
    u, v, w, near = VIEWS[view]
    W, H = int((b[1] - b[0]) * s), int((b[3] - b[2]) * s)
    n = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0])
    n /= np.maximum(np.linalg.norm(n, axis=1), 1e-12)[:, None]
    X, Y, D = ((T[..., u] - b[0]) * s).astype(np.float32), ((b[3] - T[..., v]) * s).astype(np.float32), (T[..., w] * near).astype(np.float32)
    x0, y0 = np.floor(X.min(1) - .5).astype(int).clip(0), np.floor(Y.min(1) - .5).astype(int).clip(0)
    x1, y1 = np.ceil(X.max(1)).astype(int).clip(None, W - 1), np.ceil(Y.max(1)).astype(int).clip(None, H - 1)
    den = (Y[:, 1] - Y[:, 2]) * (X[:, 0] - X[:, 2]) + (X[:, 2] - X[:, 1]) * (Y[:, 0] - Y[:, 2])
    left = (x1 >= x0) & (y1 >= y0) & (np.abs(den) > 1e-6)
    size = np.maximum(x1 - x0, y1 - y0) + 1
    depth, index = np.full(H * W, -99, np.float32), np.full(H * W, -1)

    def weights(i, gx, gy):
        a = ((Y[i, 1] - Y[i, 2]) * (gx - X[i, 2]) + (X[i, 2] - X[i, 1]) * (gy - Y[i, 2])) / den[i]
        c = ((Y[i, 2] - Y[i, 0]) * (gx - X[i, 2]) + (X[i, 0] - X[i, 2]) * (gy - Y[i, 2])) / den[i]
        return a, c, 1 - a - c

    for g in (4, 8, 16, 32, 64):  # small triangles together, in squares of g pixels
        chosen = np.flatnonzero(left & (size <= g))
        left[chosen] = False
        step = 500000 // (g * g)
        for k in range(0, len(chosen), step):
            i = chosen[k:k + step]
            gx, gy = x0[i] + np.tile(np.arange(g), g)[:, None], y0[i] + np.repeat(np.arange(g), g)[:, None]
            a, c, e = weights(i, (gx + .5).astype(np.float32), (gy + .5).astype(np.float32))
            hit = (a >= -.02) & (c >= -.02) & (e >= -.02) & (gx < W) & (gy < H)
            at, d, t = (gy * W + gx)[hit], (a * D[i, 0] + c * D[i, 1] + e * D[i, 2])[hit], np.broadcast_to(i, hit.shape)[hit]
            np.maximum.at(depth, at, d)
            seen = depth[at] == d
            index[at[seen]] = t[seen]
    for i in np.flatnonzero(left):  # the few large ones, each in its own rectangle
        area = (slice(y0[i], y1[i] + 1), slice(x0[i], x1[i] + 1))
        gy, gx = np.mgrid[area].astype(np.float32) + .5
        a, c, e = weights(i, gx, gy)
        d, dd, ii = a * D[i, 0] + c * D[i, 1] + e * D[i, 2], depth.reshape(H, W)[area], index.reshape(H, W)[area]
        hit = (a >= 0) & (c >= 0) & (e >= 0) & (d > dd)
        dd[hit], ii[hit] = d[hit], i
    light = np.array([.35, .8, .5]) / np.linalg.norm([.35, .8, .5])
    picture = np.where(index >= 0, (np.abs(n @ light) * 150 + 70)[index], 255)
    return picture.reshape(H, W), (index >= 0).reshape(H, W), depth.reshape(H, W)


def lines(mask, depth):
    p = np.pad(mask, 1)
    border = mask & ~(p[:-2, 1:-1] & p[2:, 1:-1] & p[1:-1, :-2] & p[1:-1, 2:])
    step = np.maximum(np.abs(np.diff(depth, axis=0, prepend=depth[:1])), np.abs(np.diff(depth, axis=1, prepend=depth[:, :1])))
    return border, (step > .025) & mask


def compare(view, R, M, b, out, s=170):
    a, ma, za = surface(R, view, b, s)
    c, mc, zc = surface(M, view, b, s)
    o = np.full(a.shape + (3,), 255, np.uint8)
    (ba, ca), (bc, cc) = lines(ma, za), lines(mc, zc)
    o[ca], o[cc], o[ba], o[bc] = (225, 120, 110), (110, 150, 230), (200, 0, 0), (0, 40, 200)
    pictures = [Image.fromarray(np.dstack([x] * 3).clip(0, 255).astype(np.uint8)) for x in (a, c)] + [Image.fromarray(o)]
    if view in ("left", "front"):
        pictures = [x.transpose(Image.FLIP_LEFT_RIGHT) for x in pictures]
    im = Image.new("RGB", (pictures[0].width, pictures[0].height * 3), "white")
    for k, x in enumerate(pictures):
        im.paste(x, (0, k * x.height))
    im.save(out / f"compare-{view}.png")
    print("%-6s overlap %.3f, only in the reference %.3f m2, only ours %.3f m2" % (view, (ma & mc).sum() / (ma | mc).sum(), (ma & ~mc).sum() / s / s, (mc & ~ma).sum() / s / s))


def cut(T, axis, at):
    d = T[:, :, axis] - at
    hit = (d.min(1) < 0) & (d.max(1) > 0)
    segments = []
    for t, e in zip(T[hit], d[hit]):
        q = [t[i] + (t[j] - t[i]) * (e[i] / (e[i] - e[j])) for i, j in ((0, 1), (1, 2), (2, 0)) if (e[i] < 0) != (e[j] < 0)]
        if len(q) == 2:
            segments.append(q)
    return segments


def section(kind, at, R, M, bounds, out, s=300):
    axis, u, v = PLANES[kind]
    b = (*bounds[u], *bounds[v])
    im = Image.new("RGB", (int((b[1] - b[0]) * s), int((b[3] - b[2]) * s)), "white")
    g = ImageDraw.Draw(im)
    for k in np.arange(np.ceil(b[0] * 2) / 2, b[1], .5):
        g.line([((k - b[0]) * s, 0), ((k - b[0]) * s, im.height)], (225, 225, 225))
        g.text(((k - b[0]) * s + 2, 1), "%g" % k, (90, 90, 90))
    for k in np.arange(np.ceil(b[2] * 2) / 2, b[3], .5):
        g.line([(0, (b[3] - k) * s), (im.width, (b[3] - k) * s)], (225, 225, 225))
        g.text((1, (b[3] - k) * s), "%g" % k, (90, 90, 90))
    for T, colour in ((R, (215, 0, 0)), (M, (0, 60, 230))):
        for p, q in cut(T, axis, at):
            g.line([((p[u] - b[0]) * s, (b[3] - p[v]) * s), ((q[u] - b[0]) * s, (b[3] - q[v]) * s)], colour, 2)
    im.save(out / f"section-{kind}-{at:g}.png")


def main():
    a = argparse.ArgumentParser()
    a.add_argument("model", type=Path)
    a.add_argument("reference", type=Path)
    a.add_argument("out", type=Path)
    a.add_argument("--raise", dest="lift", type=float, default=0)
    a.add_argument("--cut", action="append", default=[])
    a.add_argument("--variant")
    a.add_argument("--kind")
    a.add_argument("--attached", action="append", default=[])
    a.add_argument("--skip", action="append", default=[], help="section or material of ours that the reference lacks")
    a = a.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    M, R = load_model(a.model, a.variant, a.skip, a.kind, a.attached), np.load(a.reference)["T"].astype(float)
    R[..., 1] += a.lift
    for name, T in (("reference", R), ("ours", M)):
        q = T.reshape(-1, 3)
        print("%-9s from %s to %s m" % (name, q.min(0).round(3), q.max(0).round(3)))
    q = np.concatenate([M.reshape(-1, 3), R.reshape(-1, 3)])
    bounds = [(lo - .1, hi + .1) for lo, hi in zip(q.min(0), q.max(0))]
    with Pool(len(VIEWS)) as pool:
        pool.starmap(compare, [(view, R, M, (*bounds[u], *bounds[v]), a.out) for view, (u, v, _, _) in VIEWS.items()])
    for c in a.cut:
        kind, at = c.split("=")
        section(kind, float(at), R, M, bounds, a.out)


if __name__ == "__main__":
    main()
