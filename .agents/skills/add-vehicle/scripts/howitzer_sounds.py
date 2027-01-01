"""Cuts the sounds of the 15 cm sIG 33 of howitzers.py: shot, distant shot and a loading of two parts, the heavy shell first and the cartridge after it.

usage: python .agents/skills/add-vehicle/scripts/howitzer_sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events rendered offline at 6 and 500 m. It has no event of the sIG 33; that of the Japanese 15 cm howitzer Type 38 fits, which has the same short
barrel of 11 calibres and the same slow shell. eje, cas, relst, relheavy and relh are its ejected case, the case on the floor and three of its loadings.
fh2 are the recordings of Forgotten Hope 2 for its sIG 33: 90mm_fire and the reload of its folder SiG33.
Both sets have the same names and lengths, so that they can replace each other. The 10.5 cm leFH 18 uses the sounds of the StuH 42, which both games give to both guns.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sound_kit import RATE, cut, fade, fit, layer, level, load, muffle, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
RELOAD = 290


def source(name):
    return load(SOURCE / (name + ".wav"))


def onset(name, threshold=.03):
    x = source(name)
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 100):].copy()


def deeper(x, factor):
    return np.interp(np.arange(0, len(x) - 1, factor), np.arange(len(x)), x)


def shot(near, far):
    save(OUT, "150mm_sig33_fire", fade(level(fit(near, 92), .30), .0005, .8))
    save(OUT, "150mm_sig33_fire_far", fade(level(fit(far, 70), .26), .001, .8))


def reload(*parts):
    """Hand movements: recording, from, to, start in the sound, volume."""
    parts = [(fade(cut(x, a, b), .01, .08), at, volume) for x, a, b, at, volume in parts]
    save(OUT, "150mm_sig33_reload", fit(fade(level(layer(RELOAD * .05, *((x / np.abs(x).max(), at, volume) for x, at, volume in parts)), peak=.82)), RELOAD))


if SET == "wt":
    shot(deeper(onset("t38_near"), .93), deeper(onset("t38_far", .01), .93))
    hand, heavy, shell = source("relst"), source("relheavy"), source("relh")
    reload((source("eje"), .45, 1.5, .1, .6), (source("cas"), .55, 2.4, .7, .45), (hand, .6, 2.2, 2.6, .5), (shell, .8, 3.3, 4.6, .6), (heavy, 1.8, 5.4, 6.9, 1),
           (hand, 2.4, 3.4, 10.6, .45), (shell, 3.6, 6.0, 12.0, .9))
else:
    near = onset("90mm_fire_1p")
    shot(deeper(near, .88), deeper(muffle(onset("90mm_fire_3p"), 800), .9))
    rounds = source("sig33_sounds_reload_1p3p")
    reload((rounds, .1, 1.4, .05, 1), (rounds, 2.7, 3.1, 2.2, .5), (rounds, 3.7, 5.6, 4.0, .7), (rounds, 6.5, 8.8, 6.9, 1), (rounds, 4.2, 5.0, 10.4, .5), (rounds, 7.3, 8.8, 11.8, .8),
           (rounds, 9.4, 10.3, 13.5, .7))
