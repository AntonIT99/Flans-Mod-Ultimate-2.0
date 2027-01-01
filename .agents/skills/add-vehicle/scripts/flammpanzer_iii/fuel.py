"""Draws the icon of the flame oil of the Flammpanzer III, a fuel drum of 200 litres.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/flammpanzer_iii/fuel.py
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, fbm, icon, pack, paint  # noqa: E402

W, U = 256, 64.  # drawn finer than a model in the game
STEEL, FLAME, CORE = (92, 100, 92), (214, 74, 28), (246, 186, 60)


def drum():
    m = Model(U, 0.)
    for y0, y1, r in ((0, .03, .30), (.03, .29, .285), (.29, .33, .30), (.33, .59, .285), (.59, .63, .30), (.63, .88, .285), (.88, .91, .30)):
        m.cyl((0, y0, 0), (0, y1, 0), r, r, 16, "rim" if r == .30 else "wall")
    m.cyl((0, .885, 0), (0, .9, 0), .27, .27, 16, "lid")
    m.cyl((.16, .9, 0), (.16, .935, 0), .045, .045, 8, "cap")
    return m.parts()


def colour(p, X, N, e):
    C = np.ones(X.shape) * STEEL * (.88 + .24 * fbm(X / 4, .9))[..., None]
    if p.mat == "rim":
        C = C * .78
    elif p.mat == "lid":
        C = C * 1.12
    elif p.mat == "cap":
        C = np.ones(X.shape) * (150, 146, 132)
    elif N[2] < 0 or N[2] > 0:
        # a flame on the front as a mark of the content
        x, y = np.abs(X[..., 0]) / U, X[..., 1] / U - .20
        for size, c in ((1., FLAME), (.55, CORE)):
            w = .15 * size * np.sqrt(np.clip(1 - ((y - .13 * size) / (.15 * size)) ** 2, 0, 1)) * (y < .17 * size) + .11 * size * np.clip((.46 * size - y) / (.29 * size), 0, 1) * (y >= .17 * size)
            C = np.where(((x < w) & (y > 0))[..., None], np.array(c, float), C)
    return C


parts = drum()
T = paint(parts, W, -(-pack(parts, W) // 16) * 16, colour)
icon(parts, T, fill=38, pitch=18).save("src/wolffgermanypack/resources/assets/flansmod/textures/item/wolffgermany_flame_oil_200l.png", optimize=True)
