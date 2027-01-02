"""Icons of the guns, racks and ammunition that came with the Bf 110.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_110/stores.py
"""
import os
import sys
from pathlib import Path

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import numpy as np  # noqa: E402

from plane_stores import belt_icon, canvas, cartridge, drum_icon, launcher_colour, part_icon, save  # noqa: E402
from vehicle_kit import Model  # noqa: E402


def saddle_icon(target, size, look):
    """Saddle drum of the MG 15 from the front: two drums side by side under their bridge, a round in the mouth between them."""
    x, y, C, inside = canvas()
    bridge = (np.abs(x - 32) < 17) & (y > 13) & (y < 24)
    light = np.where(y < 15.5, 1.25, .9)
    C[bridge] = (np.array((84, 92, 90)) * light[..., None])[bridge]
    strap = (np.abs(x - 32) < 9) & (y > 9) & (y < 14)
    C[strap] = np.array((118, 72, 44)) * np.where(y < 11, 1.2, .9)[strap][:, None]
    inside |= bridge | strap
    cartridge(x, y, C, inside, 32, 23, 30, size, look)
    for cx in (17, 47):
        r, a = np.hypot(x - cx, y - 34), np.arctan2(y - 34, x - cx)
        u = r < 15
        light = .80 + .30 * np.clip((-(x - cx) - (y - 34)) / 21 * .5 + .5, 0, 1)
        light = np.where(np.abs(r - 13.5) < 1., light * 1.28, np.where(np.abs(r - 11.6) < .8, light * .60, light))
        light = np.where((np.cos(a * 6) > .88) & (r > 5.5) & (r < 11), light * 1.22, light)
        light = np.where(r < 4.2, light * 1.3, np.where(r < 5.4, light * .55, light))
        C[u] = (np.array((84, 92, 90)) * light[..., None])[u]
        inside |= u
    save(C, inside, target)


def clip_icon(target, size, looks):
    """Rounds of a cannon held by two plates."""
    x, y, C, inside = canvas()
    step = 56 / len(looks)
    for i, look in enumerate(looks):
        cartridge(x, y, C, inside, 4 + step * (i + .5), 2, 59, size, look)
    for top, height in ((38, 5), (57, 5)):
        u = (x > 2) & (x < 62) & (y > top) & (y < top + height)
        light = np.where(y < top + 1.4, 1.3, np.where(y > top + height - 1.2, .65, 1.))
        C[u] = (np.array((98, 106, 112)) * light[..., None])[u]
        inside |= u
    save(C, inside, target)


def launchers():
    """MK 101 with its drum, BK 3,7 and the bomb release."""
    m = Model(16., 0.)
    m.box(-.95, -.10, -.085, .095, -.085, .085, "steel", "receiver")
    m.cyl((-.62, .20, 0), (-.34, .20, 0), .17, .17, 10, "light", "drum")
    m.cyl((-.10, 0, 0), (.42, 0, 0), .060, .050, 8, "steel", "sleeve of the barrel")
    m.cyl((.42, 0, 0), (1.45, 0, 0), .036, .028, 8, "barrel", "barrel")
    m.cyl((1.42, 0, 0), (1.62, 0, 0), .050, .050, 8, "barrel", "muzzle brake")
    m.box(-1.06, -.95, -.05, .05, -.05, .05, "barrel", "buffer")
    yield "mk101", m.parts(), (24, 16)
    m = Model(16., 0.)
    m.box(-1.25, -.20, -.13, .12, -.11, .11, "steel", "receiver")
    m.box(-.85, -.50, -.08, .16, -.30, .22, "light", "feed with the clip")
    m.box(-1.10, -.30, .12, .17, -.08, .08, "light", "cover")
    m.cyl((-.20, 0, 0), (.35, 0, 0), .085, .075, 8, "steel", "sleeve of the barrel")
    m.cyl((.35, 0, 0), (1.95, 0, 0), .052, .038, 8, "barrel", "barrel")
    m.cyl((1.90, 0, 0), (2.15, 0, 0), .068, .068, 8, "barrel", "muzzle brake")
    for x in (-1.0, -.35):
        m.box(x - .04, x + .04, -.20, -.13, -.07, .07, "barrel", "mount")
    yield "bk37", m.parts(), (24, 16)
    m = Model(16., 0.)
    m.box(-.50, .50, .03, .17, -.085, .085, "light", "beam")
    m.box(-.16, .16, -.10, .03, -.065, .065, "steel", "release")
    m.rod((0, -.10, 0), (0, -.19, 0), .04, "barrel", "hook")
    for d in (-.30, .30):
        m.box(d - .05, d + .05, .01, .19, -.10, .10, "steel", "straps")
        for s in (-1, 1):
            m.rod((d, .04, s * .05), (d * 1.15, -.17, s * .19), .032, "barrel", "sway brace")
    yield "etc500bf110", m.parts(), (34, 24)


def main():
    yellow, black, mine, red, dark = (230, 186, 62), (52, 54, 66), (226, 226, 220), (206, 62, 44), (84, 88, 104)
    # whole length, case, neck, diameters of shell, case and rim in mm; the thin ones are drawn a little wider than they are
    small, mk101, bk37 = (80, 57, 12, 9.5, 13, 13), (299, 184, 22, 30, 38, 42), (368, 263, 30, 37, 47, 51)
    saddle_icon("drum_79mmmg15", small, (dark, None, red))
    belt_icon("belt_79mmmg81", small, [(dark,), (dark, None, red), (dark,), ((150, 110, 74),), (dark,), (dark, None, red)])
    drum_icon("drum_30mmmk101mine", mk101, [(yellow, None, mine)])
    drum_icon("drum_30mmmk101apcr", mk101, [(black, None, red)])
    clip_icon("clip_37mmbk37he", bk37, [(yellow, None, red)] * 6)
    clip_icon("clip_37mmbk37apcr", bk37, [(black, None, red)] * 6)
    for name, parts, (yaw, pitch) in launchers():
        part_icon(name, parts, launcher_colour, yaw=yaw, pitch=-pitch)


if __name__ == "__main__":
    main()
