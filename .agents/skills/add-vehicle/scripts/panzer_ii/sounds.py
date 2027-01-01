"""Cuts the sounds of the Panzer II: the 2 cm KwK 30, which the KwK 38 shares, and the six-cylinder Maybach HL 62 TR.

usage: python .agents/skills/add-vehicle/scripts/panzer_ii/sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events rendered offline at 6 m distance (see war_thunder_sounds.py): 20mm_kwk30 near and 500 m away, reload_cannon_20mm, and
the engine that the game gives its Panzer II, engine_panzer3, with tracks_light. fh2 are the recordings that Forgotten Hope 2 uses for its Panzer II.
Both sets have the same names and lengths, so that they can replace each other. The turret is turned by hand, with pziv_traverse_hand.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, cut, fade, fit, layer, lead_in, level, load, loop, muffle, rms, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
RELOAD, IDLE, DRIVE, START, STOP = 60, 120, 120, 60, 50


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


def onset(x, threshold):
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 100):].copy()


def moves(x, *parts):
    """Hand movements of a longer recording, closer together: (start, end, new start)."""
    x = x / np.abs(x).max()
    return fit(fade(level(layer(RELOAD * .05, *((fade(cut(x, a, b), .01, .06), at, 1) for a, b, at in parts)), peak=.8)), RELOAD)


def gun(near, far, reload):
    save(OUT, "kwk30_fire", fade(level(near[:int(1.3 * RATE)], .24), .0005, .5))
    save(OUT, "kwk30_fire_far", fade(level(far[:int(1.2 * RATE)], .17), .001, .5))
    save(OUT, "kwk30_reload", reload)


def engine(idle, motor, tracks, start, stop):
    idle = level(idle, .15)
    save(OUT, "pzii_idle", idle)
    save(OUT, "pzii_drive", level(motor * (.18 / rms(motor)) + tracks * (.09 / rms(tracks)), .2))
    save(OUT, "pzii_start", lead_in(level(fade(start, .05), .13), idle, START))
    save(OUT, "pzii_stop", fit(fade(level(stop, .11), .02, .4), STOP))


if SET == "wt":
    gun(onset(source("kwk30_near"), .02), onset(source("kwk30_far"), .004), moves(source("rel20"), (.55, 1.1, .05), (2.1, 2.7, .55), (2.95, 3.75, 1.1), (3.98, 4.98, 1.9)))
    engine(loop(source("iii_idl"), 4, IDLE), loop(source("iii_drv"), 5, DRIVE), loop(source("light_trk"), 5, DRIVE), cut(source("iii_start"), .6, 3.9), cut(source("iii_stop"), .5, 3.))
else:
    gun(onset(source("20mmAA_fire_1p"), .02), muffle(onset(source("20mmAA_fire_3p"), .02)), moves(source("flak38_reload_1p3p"), (0, .55, .05), (1.33, 1.75, 1.), (2.68, 3.28, 2.)))
    run = source("Maybach_HL42_start_idle_stop")
    engine(np.tile(loop(run, 3., 40, .5), 3), np.tile(loop(source("Maybach_HL42_loaded"), .4, 40, .4), 3), loop(source("generic_tracks"), .5, DRIVE, .4), cut(run, 0, 3.3), cut(run, 5.9, 8.15))
