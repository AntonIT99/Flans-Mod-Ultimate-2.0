"""Bombs and rockets as models, and the icons of ammunition, launchers and parts that the stores.py of the planes share."""
import copy
import os
from pathlib import Path

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import numpy as np
from PIL import Image

from plane_kit import Plane
from shells import W, projectile_class
from vehicle_kit import Model, fbm, icon, pack, paint

ASSETS = Path("src/wolffgermanypack/resources/assets/flansmod/textures")
STEEL, YELLOW, BRASS = (88, 92, 98), (206, 164, 54), (226, 180, 88)


# ------------------------------------------------------------------ bombs and rocket, y forward, the centre of gravity at the origin
def bomb(length, radius, fin, ring):
    """Ogive, body, tail cone and four fins with their brace. fin: half the span of the tail; ring: a round brace instead of struts."""
    m, r = Model(16., 0.), radius
    nose, tail = length * .44, -length * .56
    m.round = Plane.round.__get__(m)
    m._rim = Plane._rim
    m.round([((0, nose, 0), r * .10), ((0, nose - r * .5, 0), r * .55), ((0, nose - r * 1.3, 0), r * .90), ((0, nose - r * 2.1, 0), r), ((0, -length * .10, 0), r), ((0, -length * .30, 0), r * .72),
             ((0, tail + length * .06, 0), r * .22)], 10, "body", "bomb", caps=(True, True))
    m.box(-r * 1.04, -r * .9, -.02, .03, -.03, .03, "metal", "fuze in the side")
    for a in np.radians((45, 135, 225, 315)):
        u = np.array((np.cos(a), 0, np.sin(a)))
        t = np.array((-np.sin(a), 0, np.cos(a))) * .006
        q = [(r * .55, -length * .30), (r * .15, tail), (fin, tail), (fin, tail + length * .15)]
        m.add(m.corners([u * x + (0, y, 0) - t for x, y in q] + [u * x + (0, y, 0) + t for x, y in q], "fin"), "fins")
    if ring:
        k = [np.array((np.cos(a) * fin, 0, np.sin(a) * fin)) for a in np.radians(np.arange(0, 360, 45) + 22.5)]
        for a, b in zip(k, k[1:] + k[:1]):
            c = (a + b) / 2
            m.rod(a + (0, tail + length * .05, 0), b + (0, tail + length * .05, 0), .012, "fin", "ring of the tail", up=c / np.linalg.norm(c), h=.012)
    return m.parts()


def colour(p, X, N, e):
    o, y = np.ones(X.shape), X[..., 1] / 16
    shade = (.88 + .24 * fbm(X, .7))[..., None]
    if p.mat == "metal":
        return o * (132, 134, 138) * shade
    if p.mat == "rocket":
        C = o * (84, 94, 72)
        C = np.where((y > .55)[..., None], np.array((150, 152, 150)), C)
        C = np.where((np.abs(y - .17) < .012)[..., None], np.array((56, 62, 50)), C)
        if N[1] < -.9:  # ring of nozzles
            a = np.arctan2(X[..., 0], X[..., 2])
            C = np.where((np.cos(a * 22) > .1)[..., None] & (np.hypot(X[..., 0], X[..., 2]) > .8)[..., None], np.array((26, 26, 28)), np.array((98, 98, 96)))
        return C * shade
    C = o * p.base
    if p.mat == "body":
        # yellow bands between the fins mark the general purpose bomb
        low = X[..., 1] < p.length * -.10
        a = np.arctan2(X[..., 0], X[..., 2])
        C = np.where((low & (np.abs(np.sin(2 * a)) > .80))[..., None], np.array((212, 172, 48)), C)
        C = np.where((np.abs(y - .02) < .008)[..., None], np.array((92, 102, 106)), C)
    return C * shade


def diagonal(parts):
    """The same parts with their y axis pointing to the upper left."""
    k, out = .5 ** .5, []
    for p in parts:
        q = copy.copy(p)
        q.P = np.column_stack([(p.P[:, 0] - p.P[:, 1]) * k, (p.P[:, 0] + p.P[:, 1]) * k, p.P[:, 2]])
        out.append(q)
    return out


def store(name, title, doc, parts, base=(122, 134, 138)):
    length = max(p.P[:, 1].max() for p in parts) - min(p.P[:, 1].min() for p in parts)
    for p in parts:
        p.length, p.base = length, base
    height = -(-pack(parts, W * 2) // 32) * 32
    T = paint(parts, W * 2, height, colour)
    Image.fromarray(T).save(ASSETS / f"skins/wolffgermany_{name}.png", optimize=True)
    projectile_class(title, doc, parts, height, W * 2)
    icon(diagonal(parts), T, fill=60).save(ASSETS / f"item/wolffgermany_{name}.png", optimize=True)


# ------------------------------------------------------------------ icons of the ammunition
S, N = 8, 64


def canvas():
    x, y = np.meshgrid((np.arange(N * S) + .5) / S, (np.arange(N * S) + .5) / S)
    return x, y, np.zeros((N * S, N * S, 3)), np.zeros((N * S, N * S), bool)


def save(C, inside, target):
    """Scales down to 64 pixels and draws the dark outline."""
    weight = inside.reshape(N, S, N, S).sum((1, 3))
    small = weight > S * S / 2
    C = (C * inside[..., None]).reshape(N, S, N, S, 3).sum((1, 3)) / weight[..., None].clip(1)
    pad = np.pad(small, 1)
    edge = (pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]) & ~small
    out = np.zeros((N, N, 4))
    out[small] = np.c_[C[small], np.full(small.sum(), 255)]
    out[edge] = (18, 18, 22, 255)
    Image.fromarray(out.clip(0, 255).astype("uint8")).save(ASSETS / f"item/wolffgermany_{target}.png", optimize=True)


def cartridge(x, y, C, inside, middle, top, height, size, look, link=0.):
    """A round standing with the tip up. size in mm: whole length, length of the case, of its neck, diameter of the shell, the case and the rim.
    look: colour of the shell, of its tip and of a ring. link: half the distance to the next round, for the links of a belt."""
    whole, case, neck, d0, d1, d2 = size
    K = height / whole
    a, b = y - top, x - middle
    nose, shoulder = (whole - case) * K, (whole - case + neck) * K
    R0, R1, R2 = d0 * K / 2, d1 * K / 2, d2 * K / 2
    r = np.select([a < 0, a < nose, a < shoulder, a < shoulder + 2.5, a < height - 3.2, a < height - 2.2, a <= height],
                  [-1, (R0 - .4) * np.clip(a / (nose * .75), 0, 1) ** .62 + .35, R0 + .2, R0 + .2 + (a - shoulder) / 2.5 * (R1 - R0 - .2), R1, min(R1, R2) * .82, R2], -1)
    light = .60 + .54 * np.clip(1 - np.abs(np.clip(b / np.maximum(r, .1), -1, 1) + .45) / 1.3, 0, 1) ** 1.2
    body, tip, ring = (*look, None, None)[:3]
    colour_ = np.where((a < nose)[..., None], np.array(body) * 1., np.array(BRASS))
    if tip:
        colour_ = np.where((a < nose * .34)[..., None], np.array(tip), colour_)
    if ring:
        colour_ = np.where(((a > nose * .50) & (a < nose * .74))[..., None], np.array(ring), colour_)
    clip = np.zeros(a.shape, bool)
    if link:
        clip = ((a > height * .52) & (a < height * .62)) | ((a > height * .76) & (a < height * .86))
        colour_ = np.where(clip[..., None], np.array((112, 118, 128)), colour_)
    m = np.abs(b) < np.where(clip, np.maximum(r, link + .1), r)
    C[m] = (colour_ * light[..., None])[m]
    inside |= m
    C[(np.abs(np.abs(b) - r) < .5) & (r > 0) & inside] *= .5


def belt_icon(target, size, looks):
    x, y, C, inside = canvas()
    step = 61 / len(looks)
    for i, look in enumerate(looks):
        cartridge(x, y, C, inside, 1.5 + step * (i + .5), 2, 60, size, look, step / 2)
    save(C, inside, target)


def box_icon(target, size, looks):
    """Ammunition box of sheet steel with the end of the belt standing out of it."""
    x, y, C, inside = canvas()
    step = 44 / len(looks)
    for i, look in enumerate(looks):
        cartridge(x, y, C, inside, 10 + step * (i + .5), 2, 46, size, look, step / 2)
    u = (x > 4) & (x < 60) & (y > 27) & (y < 62)
    light = .84 + .26 * np.clip(1 - (x - 4) / 56, 0, 1)
    light = np.where((y < 30.5) | (y > 58.5), light * 1.22, light)
    for c in (15, 49):  # pressed ribs
        light = np.where((np.abs(x - c) < 1.2), light * 1.25, np.where((x > c + 1.2) & (x < c + 2.6), light * .68, light))
    light = np.where((y > 30.5) & (y < 31.6), light * .6, light)
    C[u] = (np.array((92, 104, 100)) * light[..., None])[u]
    plate = (np.abs(x - 32) < 8) & (np.abs(y - 45) < 4)  # label in the colour of the shells
    C[plate] = (np.array(looks[0][0]) * light[..., None])[plate]
    inside |= u
    save(C, inside, target)


def drum_icon(target, size, looks):
    """Drum of the MG FF from the side, with a round in its mouth."""
    x, y, C, inside = canvas()
    cartridge(x, y, C, inside, 32, 1, 36, size, looks[0])
    r, a = np.hypot(x - 32, y - 39), np.arctan2(y - 39, x - 32)
    u = (r < 24) | ((np.abs(x - 32) < 9) & (y > 15) & (y < 30))
    light = .80 + .30 * np.clip((-(x - 32) - (y - 39)) / 34 * .5 + .5, 0, 1)
    light = np.where(np.abs(r - 22) < 1.4, light * 1.25, np.where(np.abs(r - 19.6) < 1., light * .62, light))
    light = np.where((np.cos(a * 8) > .88) & (r > 8.5) & (r < 19), light * 1.24, light)
    light = np.where(r < 6.5, light * 1.30, np.where(r < 8, light * .55, light))
    light = np.where(r < 2, light * .4, light)
    C[u] = (np.array((84, 90, 98)) * light[..., None])[u]
    inside |= u
    save(C, inside, target)


# ------------------------------------------------------------------ icons of parts and guns
def turned(parts, yaw):
    k, s = np.cos(np.radians(yaw)), np.sin(np.radians(yaw))
    out = []
    for p in parts:
        q = copy.copy(p)
        q.P = np.column_stack([p.P[:, 0] * k + p.P[:, 2] * s, p.P[:, 1], -p.P[:, 0] * s + p.P[:, 2] * k])
        out.append(q)
    return out


def part_icon(target, parts, colour_, yaw, pitch, size=61):
    """size: the longer side of the picture in pixels. The parts are painted, then turned towards the viewer, so that the icon is centred."""
    parts = [copy.copy(p) for p in parts]
    height = -(-pack(parts, 256) // 8) * 8
    T = paint(parts, 256, height, colour_)
    a, b, flip = np.radians(yaw), np.radians(pitch), np.diag((1., -1, -1))
    R = flip @ np.array([[1, 0, 0], [0, np.cos(b), np.sin(b)], [0, -np.sin(b), np.cos(b)]]) @ np.array([[np.cos(a), 0, np.sin(a)], [0, 1, 0], [-np.sin(a), 0, np.cos(a)]]) @ flip
    for p in parts:
        p.P = p.P @ R.T
    extent = np.ptp(np.concatenate([p.P for p in parts]), axis=0)
    icon(parts, T, fill=size * extent[0] / extent[:2].max()).save(ASSETS / f"item/wolffgermany_{target}.png", optimize=True)


def bare(p, X, N, e):
    """Airframe in grey-green primer, with the seams of its plates."""
    c = {"glass": (150, 178, 190), "gun": (60, 62, 66), "dark": (40, 42, 44), "metal": (132, 134, 138)}.get(p.mat, (122, 136, 116))
    C = np.ones(X.shape) * c * (.88 + .22 * fbm(X, .5))[..., None]
    seam = (np.abs(((X[..., 0] + 200) % 9.) - 4.5) < .3) | (np.abs(((X[..., 2] + 200) % 13.) - 6.5) < .3)
    return np.where((seam & (p.mat not in ("glass", "dark")))[..., None], C * .68, C)


def blade(p, X, N, e):
    return np.ones(X.shape) * ((58, 74, 58) if getattr(p, "blade", False) else (112, 122, 112)) * (.88 + .24 * fbm(X, .6))[..., None]


def launcher_colour(p, X, N, e):
    c = {"steel": (74, 78, 86), "light": (108, 116, 122), "barrel": (52, 54, 60), "tube": (122, 134, 138)}[p.mat]
    C = np.ones(X.shape) * c * (.90 + .20 * fbm(X, .8))[..., None]
    if p.mat == "tube" and abs(N[0]) > .9:
        C = np.where((np.hypot(X[..., 1], X[..., 2]) < 1.6)[..., None], np.array((24, 24, 26)), C)
    return np.where((e < .3)[..., None] & (p.mat != "tube"), C * 1.2, C)
