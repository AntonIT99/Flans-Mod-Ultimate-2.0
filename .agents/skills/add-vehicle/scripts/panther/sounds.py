"""Cuts the sounds of the Panther from the recordings that Forgotten Hope 2 uses for its own Panthers.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panther/sounds.py <folder with the recordings> [output folder]
The elevation is that of the Tiger, pzvi_elevate. The shot is the recording of a 90 mm gun, which that game gives the long 7.5 cm gun too.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, cut, fade, fit, layer, lead_in, level, load, loop, rms, save  # noqa: E402

SOURCE = Path(sys.argv[1])
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "src/wolffgermanypack/resources/assets/flansmod/sounds")


def source(name):
    return load(SOURCE / (name + ".wav"))


def onset(x):
    return x[max(0, np.argmax(np.abs(x) > .02) - 200):]


engine = source("panther_start_idle_stop")
idle = level(np.tile(loop(engine, 2.6, 60, .6), 2), .15)
save(OUT, "pzv_idle", idle)
save(OUT, "pzv_start", lead_in(level(cut(engine, 0, 3.2), .15), idle, 60))
save(OUT, "pzv_stop", fit(fade(level(cut(engine, 6.2, 7.9), .11), .05, .5), 40))
high, tracks = loop(source("tiger_rpm"), .3, 80, .3), loop(source("heavy_tracks"), .4, 80, .4)
save(OUT, "pzv_drive", level(np.tile(high * (.18 / rms(high)) + tracks * (.10 / rms(tracks)), 2), .20))
save(OUT, "pzv_traverse", level(np.tile(loop(source("turret_hydraulic2"), .1, 20, .15), 2), .07))
load_gun = source("tankreload_1p")
save(OUT, "pzv_reload", fit(fade(level(layer(5.5, (fade(cut(load_gun, 0, 1.75), .004, .1), .05, 1), (fade(cut(load_gun, 1.85, 3.98)), 3.0, 1)), peak=.8)), 110))
save(OUT, "pzv_fire", fade(level(onset(source("90mm_fire_1p"))[:int(3.0 * RATE)], peak=.97), .001, .4))
save(OUT, "pzv_fire_far", fade(level(onset(source("90mm_fire_3p"))[:int(3.4 * RATE)], peak=.8), .001, .5))
