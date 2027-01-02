"""Bombs, rocket and ammunition of the Bf 109 and the parts of its recipe: models and skins of what falls or flies, and all their icons.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_109/stores.py
"""
import os
import sys
from pathlib import Path

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")
sys.path[:0] = [str(Path(__file__).parents[1]), str(Path(__file__).parent)]

import numpy as np  # noqa: E402

from plane_kit import Plane  # noqa: E402
from plane_stores import bare, belt_icon, blade, bomb, box_icon, drum_icon, launcher_colour, part_icon, store, turned  # noqa: E402
from vehicle_kit import Model, fbm  # noqa: E402


def rocket():
    """21 cm Wurfgranate 42: warhead with fuze, motor and the slanting nozzles in the base."""
    m, r = Model(16., 0.), .105
    m.round = Plane.round.__get__(m)
    m._rim = Plane._rim
    m.round([((0, .62, 0), .022), ((0, .56, 0), .030), ((0, .36, 0), .082), ((0, .20, 0), r), ((0, -.56, 0), r), ((0, -.63, 0), .085)], 10, "rocket", "warhead and motor", caps=(True, True))
    return m.parts()


def engine():
    """The DB 601/605: an inverted V12 with the crankcase above its two banks of cylinders."""
    m = Model(16., 0.)
    m.side([(-.75, .12), (.62, .12), (.55, .42), (-.70, .42)], -.20, .20, "block", "crankcase")
    m.cyl((.60, .25, 0), (.88, .25, 0), .17, .10, 10, "block", "gear casing")
    m.cyl((.88, .25, 0), (1.02, .25, 0), .05, .05, 8, "metal", "shaft")
    for s in (-1, 1):
        q = [(x, y, z) for x in (-.70, .56) for y, z in ((.14, s * .02), (.14, s * .24), (-.42, s * .44), (-.48, s * .20))]
        m.add(m.corners(q, "bank"), "bank of six cylinders")
        q = [(x, y, z) for x in (-.72, .58) for y, z in ((-.42, s * .46), (-.48, s * .18), (-.58, s * .22), (-.52, s * .48))]
        m.add(m.corners(q, "cover"), "valve cover")
        for i in range(6):
            x = -.60 + i * .21
            m.rod((x, -.22, s * .36), (x, -.26, s * .52), .09, "pipe", "exhaust stub")
    m.cyl((-.55, .22, -.24), (-.55, .22, -.46), .20, .15, 10, "metal", "supercharger")
    return m.parts()


def engine_colour(p, X, N, e):
    c = {"block": (78, 84, 88), "bank": (62, 67, 71), "cover": (92, 98, 100), "metal": (138, 140, 142), "pipe": (150, 84, 52)}[p.mat]
    C = np.ones(X.shape) * c * (.86 + .28 * fbm(X, .8))[..., None]
    if p.mat in ("block", "bank"):
        C = np.where((np.abs(((X[..., 0] + 20) % 3.3) - 1.6) < .35)[..., None], C * .66, C)
    return np.where((e < .35)[..., None], C * 1.18, C)


def launchers():
    """MK 108, the release gear of the two bomb racks and the rocket tube."""
    m = Model(16., 0.)
    m.box(-.46, .10, -.09, .09, -.08, .08, "steel", "receiver")
    m.box(-.40, .02, .09, .13, -.07, .07, "light", "feed cover")
    m.box(-.18, -.02, -.07, .07, -.13, .13, "light", "feed")
    m.cyl((.10, 0, 0), (.60, 0, 0), .045, .038, 8, "barrel", "barrel")
    m.cyl((.10, 0, 0), (.20, 0, 0), .065, .065, 8, "steel", "collar")
    m.box(-.54, -.46, -.05, .05, -.05, .05, "barrel", "buffer")
    for x in (-.40, .04):
        m.box(x - .03, x + .03, -.14, -.09, -.05, .05, "light", "mount")
    yield "mk108", m.parts(), (24, 16)
    for name, hooks in (("etc500", (0,)), ("etc50", (-.24, .24))):
        m = Model(16., 0.)
        m.box(-.42, .42, .02, .14, -.07, .07, "light", "beam")
        for x in hooks:
            m.box(x - .12, x + .12, -.10, .02, -.055, .055, "steel", "release")
            m.rod((x, -.10, 0), (x, -.18, 0), .035, "barrel", "hook")
            m.box(x - .01, x + .05, -.21, -.17, -.02, .02, "barrel", "hook")
            for d in (-.16, .16):
                m.rod((x + d * .8, .02, .03), (x + d * 1.3, -.16, .14), .025, "barrel", "sway brace")
                m.rod((x + d * .8, .02, -.03), (x + d * 1.3, -.16, -.14), .025, "barrel", "sway brace")
        yield name, m.parts(), (30, 20)
    m = Model(16., 0.)
    m.round = Plane.round.__get__(m)
    m._rim = Plane._rim
    m.round([((-.65, 0, 0), .125), ((.65, 0, 0), .125)], 10, "tube", "tube", caps=(True, True))
    for x in (-.3, .3):
        m.round([((x - .03, 0, 0), .14), ((x + .03, 0, 0), .14)], 10, "barrel", "strap", caps=(True, True))
        m.box(x - .02, x + .02, .13, .24, -.06, .06, "barrel", "strut")
    yield "werfer21", m.parts(), (-52, 18)


def airframe():
    from model import build
    m = build("fritz")
    variant = "f4"
    body = [p for k in ("bodyModel", "tailModel") for p in m.sections[k] if p.shown(variant) and p.mat != "wire"]
    wing = [p for k in ("rightWingModel", "pitchFlapRightWingModel", "rightAnimWingFlapModel") for p in m.sections[k] if p.shown(variant)]
    part_icon("flugzeugrumpf", turned(body, 0), bare, yaw=-32, pitch=-24)
    part_icon("tragflaeche", turned(wing, 90), bare, yaw=-20, pitch=-50)
    part_icon("luftschraube", m.standing(), blade, yaw=-62, pitch=-12)


def main():
    store("sc250", "ModelSC250", "SC 250 bomb at real size, with y forward.", bomb(1.64, .184, .26, True))
    store("sc50", "ModelSC50", "SC 50 bomb at real size, with y forward.", bomb(1.09, .10, .145, True), (84, 98, 84))
    store("wurfgranate42", "ModelWurfgranate42", "Rocket of the 21 cm Wurfgranate 42 at real size, with y forward.", rocket())
    dark, mine, red, blue = (52, 54, 66), (226, 226, 220), (206, 62, 44), (62, 112, 196)
    yellow = (230, 186, 62)
    # whole length, case, neck, diameters of shell, case and rim in mm; the thin ones are drawn a little wider than they are
    mg17, mg131, mgff = (80, 57, 12, 9.5, 13, 13), (106, 64, 12, 14, 18, 18), (146, 80, 14, 20, 24, 20)
    mg151, mg151_20, mk108 = (147, 96, 20, 16, 25, 25), (146, 82, 14, 20, 25, 25), (205, 90, 10, 30, 33, 30)
    belt_icon("belt_79mmmg17", mg17, [(dark,), (dark,), (dark, None, red), (dark,), ((150, 110, 74),)])
    belt_icon("belt_13mmmg131", mg131, [(yellow, None, red), (dark,), (yellow, None, blue), (dark,)])
    box_icon("box_13mmmg131", mg131, [(yellow, None, red), (dark,), (yellow, None, blue), (dark,)])
    belt_icon("belt_15mmmg151", mg151, [(dark, None, red), (yellow,), (dark, None, red), (yellow,)])
    box_icon("box_15mmmg151", mg151, [(dark, None, red), (yellow,), (dark, None, red), (yellow,)])
    belt_icon("belt_20mmmg151", mg151_20, [(yellow, None, mine), (yellow, None, red), (dark, None, blue), (yellow, None, mine)])
    box_icon("box_20mmmg151", mg151_20, [(yellow, None, mine), (yellow, None, red), (dark, None, blue)])
    belt_icon("belt_30mmmk108", mk108, [(yellow, None, mine)] * 3)
    drum_icon("drum_20mmmgff", mgff, [(yellow, None, red)])
    drum_icon("drum_20mmmgffm", mgff, [(yellow, None, mine)])
    part_icon("flugmotor", engine(), engine_colour, yaw=-38, pitch=-22)
    for name, parts, (yaw, pitch) in launchers():
        part_icon(name, parts, launcher_colour, yaw=yaw, pitch=-pitch)
    airframe()


if __name__ == "__main__":
    main()
