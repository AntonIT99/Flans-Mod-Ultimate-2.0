"""Bomb, rocket, guns and ammunition that came with the Fw 190: models and skins of what falls or flies, and their icons.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/fw_190/stores.py
"""
import os
import sys
from pathlib import Path

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import numpy as np  # noqa: E402

from plane_kit import Plane  # noqa: E402
from plane_stores import belt_icon, bomb, launcher_colour, part_icon, store  # noqa: E402
from vehicle_kit import Model  # noqa: E402


def rounded():
    m = Model(16., 0.)
    m.round = Plane.round.__get__(m)
    m._rim = Plane._rim
    return m


def rocket():
    """Panzerblitz 1: the warhead of the Panzerschreck on an 8 cm rocket with four fins."""
    m, r = rounded(), .039
    m.round([((0, .40, 0), .010), ((0, .36, 0), .016), ((0, .24, 0), .044), ((0, .13, 0), .044), ((0, .06, 0), r), ((0, -.30, 0), r), ((0, -.36, 0), .024)], 8, "rocket", "warhead and motor", caps=(True, True))
    for a in np.radians((45, 135, 225, 315)):
        u, t = np.array((np.cos(a), 0, np.sin(a))), np.array((-np.sin(a), 0, np.cos(a))) * .004
        q = [(.03, -.20), (.03, -.35), (.10, -.37), (.10, -.28)]
        m.add(m.corners([u * x + (0, y, 0) - t for x, y in q] + [u * x + (0, y, 0) + t for x, y in q], "rocket"), "fins")
    return m.parts()


def launchers():
    """MK 103, the release gear of the ETC 501 and a pair of rails with their rocket."""
    m = Model(16., 0.)
    m.box(-.90, -.10, -.09, .10, -.09, .09, "steel", "receiver")
    m.box(-.80, -.24, .10, .145, -.075, .075, "light", "feed cover")
    m.box(-.50, -.28, -.07, .08, -.15, .15, "light", "feed")
    m.cyl((-.10, 0, 0), (.30, 0, 0), .058, .050, 8, "steel", "sleeve of the barrel")
    m.cyl((.30, 0, 0), (1.05, 0, 0), .038, .030, 8, "barrel", "barrel")
    m.cyl((1.02, 0, 0), (1.25, 0, 0), .060, .060, 8, "barrel", "muzzle brake")
    m.box(-1.0, -.90, -.05, .05, -.05, .05, "barrel", "buffer")
    yield "mk103", m.parts(), (24, 16)
    m = Model(16., 0.)
    m.box(-.50, .50, .02, .18, -.09, .09, "light", "beam")
    for x0, x1 in ((.50, .64), (-.50, -.64)):
        m.add(m.corners([(x, y, z) for x, low, w in ((x0, .02, .09), (x1, .13, .05)) for y, z in ((low, -w), (low, w), (.18, w), (.18, -w))], "light"), "end of the beam")
    m.box(-.15, .15, -.10, .02, -.065, .065, "steel", "release")
    m.rod((0, -.10, 0), (0, -.19, 0), .04, "barrel", "hook")
    m.box(-.012, .06, -.23, -.18, -.022, .022, "barrel", "hook")
    for d in (-.28, .28):
        for s in (-1, 1):
            m.rod((d, .04, s * .05), (d * 1.15, -.17, s * .20), .032, "barrel", "sway brace")
    yield "etc501", m.parts(), (30, 20)
    m = rounded()
    for z in (-.13, .13):
        m.box(-.42, .38, 0, .035, z - .018, z + .018, "steel", "rail")
        m.round([((.34, -.06, z), .012), ((.20, -.06, z), .044), ((.08, -.06, z), .044), ((.02, -.06, z), .038), ((-.34, -.06, z), .038)], 8, "tube", "rocket", caps=(True, True))
    for x in (-.25, .22):
        m.box(x - .025, x + .025, .035, .07, -.19, .19, "barrel", "beam")
    yield "panzerblitz1", m.parts(), (30, 24)


def main():
    store("sc500", "ModelSC500", "SC 500 bomb at real size, with y forward.", bomb(2.01, .235, .33, True))
    store("rocket_panzerblitz1", "ModelRocketPanzerblitz1", "Rocket Panzerblitz 1 at real size, with y forward.", rocket())
    yellow, black, mine, red = (230, 186, 62), (52, 54, 66), (226, 226, 220), (206, 62, 44)
    mk103 = (299, 184, 22, 30, 38, 42)  # whole length, case, neck, diameters of shell, case and rim in mm
    belt_icon("belt_30mmmk103mine", mk103, [(yellow, None, mine)] * 3)
    belt_icon("belt_30mmmk103apcr", mk103, [(black, None, red)] * 3)
    for name, parts, (yaw, pitch) in launchers():
        part_icon(name, parts, launcher_colour, yaw=yaw, pitch=-pitch)


if __name__ == "__main__":
    main()
