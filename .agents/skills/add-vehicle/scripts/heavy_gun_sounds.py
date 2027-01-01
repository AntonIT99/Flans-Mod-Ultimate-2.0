"""Cuts the sounds of the guns of heavy_guns.py: the 15 cm sFH 18 and the 10.5 cm K 18. The 12.8 cm K 40 has those of the Pak 44.
Also the loading of the 8.8 cm Flak 36, whose shot is that of the Tiger's gun, pzvi_fire: same ammunition, same length of barrel.

usage: python .agents/skills/add-vehicle/scripts/heavy_gun_sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events rendered offline at 6 and 500 m: sfh (150mm_sfh_18), k18 (105mm_kwk46, its only long German gun of this calibre), and the loadings rel, relh, how
and man (reload_cannon, _heavy, reload_howitzer, _cannon_manual) with eje and cas, the ejected case and the case on the floor.
fh2 are the recordings of Forgotten Hope 2, which has none of these guns: 105mm and 90mm_fire, played deeper, and atgun_reloadmedium. flak18_reload_1p is its own recording of the 8.8 cm Flak.
Both sets have the same names and lengths, so that they can replace each other. Shell and cartridge are loaded one after the other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sound_kit import RATE, cut, fade, fit, layer, level, load, muffle, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])


def source(name):
    return load(SOURCE / (name + ".wav"))


def onset(name, threshold=.03):
    x = source(name)
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 100):].copy()


def deeper(x, factor):
    return np.interp(np.arange(0, len(x) - 1, factor), np.arange(len(x)), x)


def shot(name, near, far, loudness):
    save(OUT, name + "_fire", fade(level(fit(near, 88), loudness), .0005, .8))
    save(OUT, name + "_fire_far", fade(level(fit(far, 66), .25), .001, .8))


def reload(name, ticks, *parts):
    """Hand movements: recording, from, to, start in the sound, volume."""
    parts = [(fade(cut(x, a, b), .01, .08), at, volume) for x, a, b, at, volume in parts]
    save(OUT, name + "_reload", fit(fade(level(layer(ticks * .05, *((x / np.abs(x).max(), at, volume) for x, at, volume in parts)), peak=.82)), ticks))


def flak36_reload(*parts):
    """The loader of the 8.8 cm Flak throws in the whole round at once: 15 rounds a minute, where the one in the Tiger needs eight seconds."""
    reload("88mm_flak36", 76, *parts)


if SET == "wt":
    shot("150mm_sfh18", onset("sfh_near"), onset("sfh_far", .01), .30)
    shot("105mm_k18", onset("k18_near"), onset("k18_far", .01), .28)
    out, floor, light, heavy, rammer, hand = (source(n) for n in ("eje", "cas", "rel", "relh", "how", "man"))
    reload("150mm_sfh18", 290, (out, .45, 1.5, .1, .6), (floor, .55, 2.4, .7, .45), (hand, .75, 3.6, 3., .6), (rammer, 3.7, 6., 6.4, 1), (light, .7, 1.7, 9.4, .5), (light, 3.2, 5.6, 11.5, .9))
    reload("105mm_k18", 190, (out, .45, 1.4, .05, .6), (floor, .55, 2.2, .55, .45), (heavy, .8, 2.5, 2., .5), (rammer, 3.7, 5.5, 3.8, .9), (light, 3.2, 5.6, 6.7, .9))
    flak36_reload((out, .45, 1.3, .03, .6), (floor, .55, 2.2, .45, .4), (heavy, 3.2, 5.2, 1.65, 1))
else:
    near, far, rounds = onset("90mm_fire_1p"), muffle(onset("90mm_fire_3p"), 800), source("atgun_reloadmedium_1p3p")
    shot("150mm_sfh18", deeper(onset("105mm_1p"), .84), deeper(muffle(onset("105mm_3p"), 800), .84), .30)
    shot("105mm_k18", deeper(near, .95), deeper(far, .95), .28)
    reload("150mm_sfh18", 290, (rounds, 0, .8, .05, 1), (rounds, 2.55, 3.1, 4., .6), (rounds, 2.7, 3.35, 7.2, .9), (rounds, 1.55, 2.05, 9.6, .5), (rounds, 2.55, 3.74, 12., 1))
    reload("105mm_k18", 190, (rounds, 0, .8, .05, 1), (rounds, 2.7, 3.35, 3.8, .8), (rounds, 1.55, 2.05, 5.6, .5), (rounds, 2.55, 3.74, 7.3, 1))
    flak = source("flak18_reload_1p")
    flak36_reload((flak, 0, .85, .02, .8), (flak, 2.05, 2.95, .9, .6), (flak, 3.68, 5.72, 1.72, 1))
