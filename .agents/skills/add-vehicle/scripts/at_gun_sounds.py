"""Cuts the sounds of the two anti-tank guns of at_guns.py: the 7.5 cm Pak 40 and the 7.62 cm Pak 36(r), which share the sound of loading.

usage: python .agents/skills/add-vehicle/scripts/at_gun_sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events rendered offline at 6 and 150 m. The game gives both guns the event of the 7.5 cm KwK 40. Here it is lowered a little, since their
cases hold more powder than that of the tank gun, and more for the gun of the larger calibre. rel, eje and cas are its loading, ejected case and case on the floor.
fh2 are the recordings of Forgotten Hope 2 for its Marder III: 75mm_fire_axis, 76mm_fire and atgun_reloadmedium.
Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sound_kit import RATE, cut, fade, fit, layer, level, load, muffle, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
RELOAD = 92


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


def onset(x, threshold):
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 100):].copy()


def pitch(x, factor):
    """Faster and higher, or slower and lower below 1."""
    return np.interp(np.arange(0, len(x) - 1, factor), np.arange(len(x)), x)


def shot(name, near, far):
    save(OUT, name + "_fire", fade(level(fit(near, 70), .25), .0005, .6))
    save(OUT, name + "_fire_far", fade(level(fit(far, 54), .24), .001, .6))


def reload(*parts):
    """Hand movements: (recording, start, end, new start, volume)."""
    parts = [(fade(cut(x, a, b), .01, .06), at, volume) for x, a, b, at, volume in parts]
    save(OUT, "75mm_pak40_reload", fit(fade(level(layer(RELOAD * .05, *((x / np.abs(x).max(), at, volume) for x, at, volume in parts)), peak=.82)), RELOAD))


if SET == "wt":
    near, far, rounds = onset(source("kwk40_near"), .03), onset(source("kwk40_far"), .01), source("rel")
    shot("75mm_pak40", pitch(near, .95), pitch(far, .95))
    shot("76mm_pak36r", pitch(near, .91), pitch(far, .91))
    reload((source("eje"), .55, 1.6, .05, .6), (source("cas"), .6, 2.4, .55, .35), (rounds, 1.8, 3., 1., .8), (rounds, 4.35, 6.5, 2.35, 1))
else:
    near, far, rounds = onset(source("75mm_fire_axis_1p"), .03), onset(source("75mm_fire_axis_3p"), .03), source("atgun_reloadmedium_1p3p")
    shot("75mm_pak40", near, muffle(far, 900))
    russian = onset(source("76mm_fire_1p"), .03)
    shot("76mm_pak36r", russian, muffle(russian, 600))
    reload((rounds, 0, .8, .05, 1), (rounds, 1.55, 2.05, 1.5, .5), (rounds, 2.55, 3.74, 3.25, 1))
