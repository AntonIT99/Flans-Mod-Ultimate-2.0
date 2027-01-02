"""Draws the icons of tank guns that are items of their own, because they are the second cannon of a turret.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/cannon_icons.py [preview file]
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

ICONS = Path("src/wolffgermanypack/resources/assets/flansmod/textures/item")
STEEL, LIGHT, DARK, BRASS = (88, 93, 96), (134, 139, 141), (54, 58, 62), (168, 138, 72)
# name -> steps of the gun from the muzzle on: length, half the thickness, colour. Lengths of all steps together: 74 pixels along the diagonal
GUNS = {
    "wolffgermany_kwk36_37mm": [(2, 2.6, DARK), (30, 2.0, STEEL), (10, 2.9, STEEL), (2, 4.6, DARK), (14, 4.2, STEEL), (12, 6.4, STEEL), (4, 4.6, DARK)],
    "wolffgermany_kwk44_75mm": [(2, 4.0, DARK), (20, 3.4, STEEL), (12, 4.4, STEEL), (2, 6.6, DARK), (18, 6.0, STEEL), (16, 8.6, STEEL), (4, 6.0, DARK)],
    "wolffgermany_skc35_88mm": [(2, 4.2, DARK), (26, 3.6, STEEL), (16, 4.8, STEEL), (2, 6.8, DARK), (12, 6.4, STEEL), (12, 8.8, STEEL), (4, 6.0, DARK)],
    "wolffgermany_c30_20mm": [(7, 2.4, DARK), (34, 1.5, STEEL), (10, 2.5, STEEL), (2, 3.6, DARK), (17, 4.0, STEEL), (4, 3.0, DARK)],
    "wolffgermany_c38_20mm_quad": [(6, 2.8, DARK), (28, 1.8, STEEL), (12, 3.0, STEEL), (2, 4.4, DARK), (22, 5.4, STEEL), (4, 3.6, DARK)],
    "wolffgermany_skc30_37mm": [(2, 2.4, DARK), (36, 1.7, STEEL), (14, 2.6, STEEL), (2, 4.0, DARK), (16, 4.6, STEEL), (4, 3.4, DARK)],
    "wolffgermany_skc33_105mm": [(2, 3.6, DARK), (30, 2.8, STEEL), (16, 4.0, STEEL), (2, 6.2, DARK), (20, 7.2, STEEL), (4, 5.0, DARK)],
    "wolffgermany_skc28_150mm": [(2, 4.2, DARK), (24, 3.4, STEEL), (16, 4.6, LIGHT), (14, 5.8, STEEL), (2, 7.2, DARK), (12, 8.4, STEEL), (4, 6.0, DARK)],
    "wolffgermany_skc34_380mm": [(2, 5.4, DARK), (18, 4.6, STEEL), (14, 6.0, LIGHT), (16, 7.6, STEEL), (2, 9.4, DARK), (18, 10.6, STEEL), (4, 7.6, DARK)],
}


def icon(steps, size=64):
    """The gun on the diagonal, its muzzle at the upper left, lit from above."""
    total = sum(s[0] for s in steps)
    picture = np.zeros((size, size, 4), np.uint8)
    for row in range(size):
        for column in range(size):
            along = ((column + .5) + (row + .5)) / math.sqrt(2) - (size * math.sqrt(2) - total) / 2
            across = ((row + .5) - (column + .5)) / math.sqrt(2)  # positive at the lower left
            for length, half, colour in steps:
                if 0 <= along < length:
                    break
                along -= length
            else:
                continue
            breech = half > 6 and colour is STEEL
            if abs(across) > half:
                continue
            shade = across / half
            base = np.array(colour, float)
            base = base * (1.45 if shade < -.45 else 1.1 if shade < .1 else .82 if shade < .6 else .62)
            if breech and 4 < along < 7 and abs(shade) < .55:
                base = np.array(BRASS, float) * (1.15 if shade < 0 else .85)
            picture[row, column] = (*np.clip(base, 0, 255).astype(np.uint8), 255)
    solid = picture[..., 3] > 0
    edge = np.zeros_like(solid)
    for dy, dx in ((0, 1), (1, 0), (0, -1), (-1, 0)):
        edge |= np.roll(solid, (dy, dx), (0, 1))
    picture[edge & ~solid] = (18, 19, 21, 255)
    return Image.fromarray(picture)


def main():
    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (70 * 4 * len(GUNS), 280), (139, 139, 139, 255))
        for n, steps in enumerate(GUNS.values()):
            big = icon(steps).resize((256, 256), 0)
            sheet.paste(big, (12 + n * 280, 12), big)
        sheet.save(sys.argv[1])
        return
    for name, steps in GUNS.items():
        icon(steps).save(ICONS / f"{name}.png", optimize=True)


if __name__ == "__main__":
    main()
