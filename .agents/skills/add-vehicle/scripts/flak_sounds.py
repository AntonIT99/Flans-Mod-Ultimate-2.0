"""Cuts the sounds of the anti-aircraft guns of flak_guns.py: the 2 cm Flak 38.

usage: python .agents/skills/add-vehicle/scripts/flak_sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events rendered offline: 20mm_flak38 at 6 m and 20mm_flak38_ai at 500 m. They fire on and on while their parameter on_shot is 1, and end with the
echo of the last shot when it goes back to 0: set it to 0 after .05 s for a single shot. rel20 is reload_cannon_20mm. fh2 are the recordings of Forgotten Hope 2
for its Flak 38. Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sound_kit import RATE, cut, fade, fit, layer, level, load, muffle, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
RELOAD = 66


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


if SET == "wt":
    shot("flak38", onset(source("flak38_near"), .1), onset(source("flak38_far"), .01))
    save(OUT, "flak38_reload", moves(source("rel20"), RELOAD, (.55, 1.1, .05), (2.1, 2.7, .6), (2.95, 3.75, 1.25), (3.98, 5.05, 2.2)))
else:
    shot("flak38", onset(source("20mmAA_fire_1p"), .02), muffle(onset(source("20mmAA_fire_3p"), .02)))
    save(OUT, "flak38_reload", moves(source("flak38_reload_1p3p"), RELOAD, (0, .55, .05), (1.33, 1.75, 1.35), (2.68, 3.28, 2.6)))
