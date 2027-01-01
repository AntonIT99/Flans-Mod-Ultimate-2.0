"""Cuts the shot of the 8.8 cm KwK 43 from the recordings that Forgotten Hope 2 uses for its own Tiger II.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/tiger_ausf_b/sounds.py <folder with the recordings> [output folder]
The game has one recording for all guns of 8.8 cm. The long gun with its larger charge keeps more of the bright crack and is louder far away than the
KwK 36. Engine, turret and reload are those of the Tiger Ausf. E, pzvi_*.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import fade, level, load, muffle, save  # noqa: E402

SOURCE = Path(sys.argv[1])
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "src/wolffgermanypack/resources/resourcepacks/FH2 sounds/assets/flansmod/sounds")


def onset(name):
    x = load(SOURCE / (name + ".wav"))
    return x[max(0, int(np.argmax(np.abs(x) > .02)) - 200):]


near, far = onset("88mmL56_fire_1p"), onset("88mmL56_fire_3p")
save(OUT, "88mm_kwk43_fire", fade(level(near + .3 * (near - muffle(near, 900)), loudness=.30), .001, .5))
save(OUT, "88mm_kwk43_fire_far", fade(level(muffle(far, 900), loudness=.26), .001, .5))
