"""Cuts the sounds of the anti-aircraft guns of flak_guns.py: 2 cm Flak 38, 2 cm Flakvierling 38, 3 cm Flakvierling 103/38 and 3.7 cm
Flak 43.

usage: python .agents/skills/add-vehicle/scripts/flak_sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events rendered offline: 20mm_flak38 at 6 m and 20mm_flak38_ai at 500 m. They fire on and on while their parameter on_shot is 1, and end with the
echo of the last shot when it goes back to 0: set it to 0 after .05 s for a single shot. flak43_near and flak43_far are 37mm_flak43 at the
same distances, mk103_near and mk103_far are 30mm_mk103_38. rel20 is reload_cannon_20mm, rel_aa reload_cannon_aa_mag. fh2 are the recordings of Forgotten Hope 2
for its Flak 38, Flakvierling and 3.7 cm Flak; the game has no MK 103, whose shot is that of the 3.7 cm Flak at a higher pitch. Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sound_kit import RATE, cut, fade, fit, layer, level, load, muffle, pitch, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
RELOAD = 66
CLIP = 20  # the loader of the Flak 43 pushes the next clip of eight rounds in
DRUMS = 200  # two loaders change the four drums of the Flakvierling 103/38


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


def onset(x, threshold):
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 100):].copy()


def moves(x, ticks, *parts):
    """Hand movements of a longer recording, closer together: (start, end, new start)."""
    x = x / np.abs(x).max()
    return fit(fade(level(layer(ticks * .05, *((fade(cut(x, a, b), .01, .06), at, 1) for a, b, at in parts)), peak=.8)), ticks)


def shot(name, near, far, loud=.24, seconds=1.2):
    """Short enough for the next ones to follow at the rate of the gun, with the echo fading under them."""
    save(OUT, name + "_fire", fade(level(near[:int(seconds * RATE)], loud), .0005, .7 * seconds))
    save(OUT, name + "_fire_far", fade(level(far[:int(seconds * RATE)], .17), .001, .5))


def volley(x, slower=1.):
    """The four barrels of the Flakvierling in the time between two of its shots, a seventh of a second: volley after volley sounds like its 1,800 rounds a minute.
    slower: stretches that time for a gun with a lower rate of fire."""
    y = np.zeros(len(x) + RATE // 5)
    for at, tone, loud in ((0, 1, 1), (.031, 1.03, .86), (.068, .98, .94), (.099, 1.015, .82)):
        z = np.interp(np.arange(0, len(x) - 1, tone), np.arange(len(x)), x) * loud
        i = int(at * slower * RATE)
        y[i:i + len(z)] += z[:len(y) - i]
    return y


if SET == "wt":
    shot("flak38", onset(source("flak38_near"), .1), onset(source("flak38_far"), .01))
    save(OUT, "flak38_reload", moves(source("rel20"), RELOAD, (.55, 1.1, .05), (2.1, 2.7, .6), (2.95, 3.75, 1.25), (3.98, 5.05, 2.2)))
    shot("flakvierling38", volley(onset(source("flak38_near"), .1)), volley(onset(source("flak38_far"), .01)))
    # two loaders change four magazines
    save(OUT, "flakvierling38_reload", moves(source("rel20"), RELOAD, (.55, 1.1, .02), (.6, 1.1, .33), (2.1, 2.7, .7), (2.95, 3.75, 1.15), (3.98, 4.7, 1.75), (4.3, 5.05, 2.45)))
    shot("flakvierling103", volley(onset(source("mk103_near"), .1), 1.1), volley(onset(source("mk103_far"), .01), 1.1), .26)
    save(OUT, "flakvierling103_reload", moves(source("rel_aa"), DRUMS, (.55, 2.9, .02), (4.3, 7.3, 2.5), (.55, 2.9, 4.9), (4.3, 7.2, 7.0)))
    shot("flak43", onset(source("flak43_near"), .1), onset(source("flak43_far"), .01), .26)
    save(OUT, "flak43_reload", moves(source("rel_aa"), CLIP, (4.38, 5.35, .02)))
else:
    shot("flak38", onset(source("20mmAA_fire_1p"), .02), muffle(onset(source("20mmAA_fire_3p"), .02)))
    save(OUT, "flak38_reload", moves(source("flak38_reload_1p3p"), RELOAD, (0, .55, .05), (1.33, 1.75, 1.35), (2.68, 3.28, 2.6)))
    shot("flakvierling38", volley(onset(source("20mmAA_fire_1p"), .02)), volley(muffle(onset(source("20mmAA_fire_3p"), .02))))
    save(OUT, "flakvierling38_reload", moves(source("flakvierling38_reload_1p3p"), RELOAD, (.15, .5, .03), (1.3, 1.85, .5), (2.3, 2.6, 1.15), (3.4, 4.1, 1.5), (4.15, 4.7, 2.5)))
    shot("flakvierling103", volley(pitch(onset(source("37mm_fire_1p"), .02), 1.15), 1.1), volley(muffle(pitch(onset(source("37mm_fire_3p"), .02), 1.15)), 1.1), .26)
    save(OUT, "flakvierling103_reload", moves(source("flakvierling38_reload_1p3p"), DRUMS, (.15, 4.1, .02), (1.3, 4.7, 4.3), (.15, .5, 7.9), (3.4, 4.7, 8.5)))
    shot("flak43", onset(source("37mm_fire_1p"), .02), muffle(onset(source("37mm_fire_3p"), .02)), .26)
    save(OUT, "flak43_reload", moves(source("flakvierling38_reload_1p3p"), CLIP, (3.45, 3.95, .02), (4.2, 4.65, .5)))
