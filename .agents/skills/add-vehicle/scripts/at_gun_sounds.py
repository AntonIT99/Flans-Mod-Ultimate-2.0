"""Cuts the sounds of the anti-tank guns of at_guns.py: the 7.5 cm Pak 40 and the 7.62 cm Pak 36(r), which share the sound of loading, and the 4.7 cm Pak(t).

usage: python .agents/skills/add-vehicle/scripts/at_gun_sounds.py wt|fh2 <folder with the recordings> <output folder> [pak40] [pakt]

wt are War Thunder's events rendered offline at 6 and 150 m. The game gives both guns the event of the 7.5 cm KwK 40. Here it is lowered a little, since their
cases hold more powder than that of the tank gun, and more for the gun of the larger calibre. For the Pak(t) it
uses the event of the 5 cm KwK 39, raised a little here for the smaller case. rel, eje and cas are its loading, ejected case and case on the floor.
fh2 are the recordings of Forgotten Hope 2 for its Marder III: 75mm_fire_axis, 76mm_fire and atgun_reloadmedium; for its Panzerjäger I 37mm_fire and the same loading.
Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sound_kit import RATE, cut, fade, fit, layer, level, load, muffle, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
GUNS = sys.argv[4:] or ["pak40", "pakt"]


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


def reload(name, ticks, *parts):
    """Hand movements: (recording, start, end, new start, volume)."""
    parts = [(fade(cut(x, a, b), .01, .06), at, volume) for x, a, b, at, volume in parts]
    save(OUT, name + "_reload", fit(fade(level(layer(ticks * .05, *((x / np.abs(x).max(), at, volume) for x, at, volume in parts)), peak=.82)), ticks))


if SET == "wt":
    rounds, ejected, case = source("rel"), source("eje"), source("cas")
    if "pak40" in GUNS:
        near, far = onset(source("kwk40_near"), .03), onset(source("kwk40_far"), .01)
        shot("75mm_pak40", pitch(near, .95), pitch(far, .95))
        shot("76mm_pak36r", pitch(near, .91), pitch(far, .91))
        reload("75mm_pak40", 92, (ejected, .55, 1.6, .05, .6), (case, .6, 2.4, .55, .35), (rounds, 1.8, 3., 1., .8), (rounds, 4.35, 6.5, 2.35, 1))
    if "pakt" in GUNS:
        shot("47mm_pakt", pitch(onset(source("kwk39_near"), .03), 1.05), pitch(onset(source("kwk39_far"), .01), 1.05))
        reload("47mm_pakt", 74, (ejected, .55, 1.6, .05, .6), (case, .6, 2.2, .5, .3), (pitch(rounds, 1.1), 1.7, 2.65, .85, .8), (pitch(rounds, 1.1), 4.05, 5.75, 1.9, 1))
else:
    rounds = source("atgun_reloadmedium_1p3p")
    if "pak40" in GUNS:
        near, far = onset(source("75mm_fire_axis_1p"), .03), onset(source("75mm_fire_axis_3p"), .03)
        shot("75mm_pak40", near, muffle(far, 900))
        russian = onset(source("76mm_fire_1p"), .03)
        shot("76mm_pak36r", russian, muffle(russian, 600))
        reload("75mm_pak40", 92, (rounds, 0, .8, .05, 1), (rounds, 1.55, 2.05, 1.5, .5), (rounds, 2.55, 3.74, 3.25, 1))
    if "pakt" in GUNS:
        shot("47mm_pakt", onset(source("37mm_fire_1p"), .03), muffle(onset(source("37mm_fire_3p"), .03), 900))
        reload("47mm_pakt", 74, (rounds, 0, .8, .05, 1), (rounds, 1.55, 2.05, 1.15, .5), (rounds, 2.55, 3.74, 2.4, 1))
