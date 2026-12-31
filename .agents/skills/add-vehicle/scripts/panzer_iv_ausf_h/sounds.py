"""Cuts the sounds of the Panzer IV from the recordings that Forgotten Hope 2 uses for its own Panzer IV.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzer_iv_ausf_h/sounds.py <folder with the recordings> [output folder]
The electric traverse and the elevation are those of the Tiger, pzvi_traverse and pzvi_elevate. Only the Ausf. J has the hand crank.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, cut, fade, fit, layer, lead_in, level, load, loop, muffle, rms, save  # noqa: E402

SOURCE = Path(sys.argv[1])
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "src/wolffgermanypack/resources/assets/flansmod/sounds")


def source(name):
    return load(SOURCE / (name + ".wav"))


def onset(x):
    return x[max(0, np.argmax(np.abs(x) > .02) - 200):]


engine = source("panzer_start_idle_stop")
idle = level(np.tile(loop(engine, 1.6, 30, .4), 4), .15)
save(OUT, "pziv_idle", idle)
save(OUT, "pziv_start", lead_in(level(cut(engine, 0, 3.2), .15), idle, 60))
save(OUT, "pziv_stop", fit(fade(level(cut(engine, 3.35, 6.8), .10), .02, .3), 70))
high, tracks = loop(source("tiger_rpm_2"), .6, 80, .5), loop(source("heavy_tracks"), .5, 80, .4)
save(OUT, "pziv_drive", level(np.tile(high * (.18 / rms(high)) + tracks * (.11 / rms(tracks)), 2), .20))
save(OUT, "pziv_traverse_hand", fade(level(np.tile(loop(source("turret_manual"), .2, 20, .2), 2), .07), .012, .012))
load_gun = source("tankreload_1p")
save(OUT, "pziv_reload", fit(fade(level(layer(5.5, (fade(cut(load_gun, 0, 1.75), .004, .1), .05, 1), (fade(cut(load_gun, 1.85, 3.98)), 3.2, 1)), peak=.8)), 110))
save(OUT, "pziv_fire", fade(level(onset(source("75mm_fire_axis_1p"))[:int(3.2 * RATE)], peak=.97), .001, .4))
save(OUT, "pziv_fire_far", fade(level(muffle(onset(source("75mm_fire_axis_3p")))[:int(2.9 * RATE)], peak=.8), .001, .5))
