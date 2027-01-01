"""Cuts shot and reload of the 10.5 cm StuH 42 from the recordings of Forgotten Hope 2: the shot of its StuH 42 and the reload of its leFH 18, which takes shell and cartridge one by one.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/stug_iii/sounds.py <folder with the recordings> [output folder]
Engine and hand wheels are those of the Panzer IV, pziv_*.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import cut, fade, fit, layer, level, load, muffle, save  # noqa: E402

SOURCE = Path(sys.argv[1])
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "src/wolffgermanypack/resources/resourcepacks/FH2 sounds/assets/flansmod/sounds")


def onset(name):
    x = load(SOURCE / (name + ".wav"))
    return x[max(0, int(np.argmax(np.abs(x) > .02)) - 200):]


save(OUT, "105mm_stuh42_fire", fade(level(onset("105mm_1p"), loudness=.29), .001, .5))
save(OUT, "105mm_stuh42_fire_far", fade(level(muffle(onset("105mm_3p"), 900), loudness=.25), .001, .5))
load_gun = load(SOURCE / "reload_1p.wav")
parts = (fade(cut(load_gun, 0, 1.2), .004, .1), .05, 1), (fade(cut(load_gun, 3.9, 7.)), 5.9, 1), (fade(cut(load_gun, 3.9, 5.4)), 3.0, .8)
save(OUT, "105mm_stuh42_reload", fit(fade(level(layer(9.5, *parts), peak=.85)), 190))
