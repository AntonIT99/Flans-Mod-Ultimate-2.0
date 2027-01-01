"""Cuts the sounds of the 3.7 cm KwK 36 and the 5 cm KwK 38 and KwK 39 from the recordings that Forgotten Hope 2 uses for its Panzer III.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzer_iii/sounds.py <folder with the recordings> [output folder]
The game has one recording for both 5 cm guns; the longer one sounds a little brighter and louder here. Engine and turret are those of the Panzer IV.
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


for gun, source, peak, hertz in (("37mm_kwk36", "37mm", .90, 650), ("50mm_kwk38", "50mm", .94, 500), ("50mm_kwk39", "50mm", .95, 700)):
    near, far = onset(source + "_fire_1p"), onset(source + "_fire_3p")
    if gun == "50mm_kwk38":
        near = .7 * near + .3 * muffle(near, 900)
    save(OUT, gun + "_fire", fade(level(near, peak=peak), .001, .4))
    save(OUT, gun + "_fire_far", fade(level(muffle(far, hertz), peak=.62), .001, .5))
short, normal = onset("3_25_tankreload_1p"), onset("tankreload_1p")
save(OUT, "37mm_kwk36_reload", fit(fade(level(layer(2.7, (fade(cut(short, 0, 1.)), 0, 1), (fade(cut(short, 1.6, 3.2)), 1.05, 1)), peak=.8)), 54))
save(OUT, "50mm_kwk38_reload", fit(fade(level(layer(3.7, (fade(cut(normal, 0, 1.5)), 0, 1), (fade(cut(normal, 1.85, 3.98)), 1.55, 1)), peak=.8)), 74))
