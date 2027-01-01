"""Makes the sounds of the 38 cm RW 61 for the resource pack "FH2 sounds" from the 10.5 cm gun and the loading of Forgotten Hope 2, which has no Sturmtiger.

python .agents/skills/add-vehicle/scripts/sturmtiger/sounds.py <folder with 105mm_1p.wav, 105mm_3p.wav, is2_tankreload_1p.ogg> <target folder>
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import sound_kit as s  # noqa: E402

SOURCE, OUT = Path(sys.argv[1]), Path(sys.argv[2])


def load(name):
    x = s.load(SOURCE / name)
    return x if x.ndim == 1 else x.mean(1)


def deeper(x, speed):
    return np.interp(np.arange(0, len(x), speed), np.arange(len(x)), x)


def from_start(x, threshold):
    return x[max(0, np.argmax(np.abs(x) > threshold) - 60):]


gun = from_start(load("105mm_1p.wav"), .02)
# a much larger gun, and below it a slower copy for the roar of the rocket
s.save(OUT, "380mm_rw61_fire", s.fade(s.level(s.layer(6., (deeper(gun, .72), 0, 1), (deeper(gun, .5), .25, .6)), loudness=.30), .001, .8))
far = deeper(from_start(load("105mm_3p.wav"), .01), .72)[:int(3.5 * s.RATE)]
s.save(OUT, "380mm_rw61_fire_far", s.fade(s.level(far, loudness=.24), .001, .6))
stroke = s.fade(load("is2_tankreload_1p.ogg"))
stroke /= np.abs(stroke).max()
s.save(OUT, "380mm_rw61_reload", s.fit(s.fade(s.level(s.layer(285 * .05, (stroke, .2, .8), (stroke, 7.2, 1)), peak=.85)), 285))
