"""Cuts shot and reload of the 12.8 cm Pak 44 and KwK 44 from the recordings that Forgotten Hope 2 uses for its own Jagdtiger.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/jagdtiger/sounds.py <folder with the recordings> [output folder]
The game plays the shot of the 8.8 cm guns and the reload of the IS-2, whose loader takes shell and cartridge one by one as well. A slower copy below the shot
gives the larger gun its depth. Engine and hand wheels are those of the Tiger Ausf. E, pzvi_*.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import fade, fit, level, load, muffle, save  # noqa: E402

SOURCE = Path(sys.argv[1])
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "src/wolffgermanypack/resources/resourcepacks/FH2 sounds/assets/flansmod/sounds")


def onset(name):
    x = load(SOURCE / (name + ".wav"))
    return x[max(0, int(np.argmax(np.abs(x) > .02)) - 200):]


def deeper(x, factor=.76):
    """The sound with a slower copy of itself, which is lower and lasts longer."""
    slow = np.interp(np.arange(0, len(x) - 1, factor), np.arange(len(x)), x)
    slow[:len(x)] += .45 * x
    return slow


near, far = onset("88mmL56_fire_1p"), onset("88mmL56_fire_3p")
save(OUT, "128mm_pak44_fire", fade(level(deeper(near), loudness=.30), .001, .6))
save(OUT, "128mm_pak44_fire_far", fade(level(deeper(muffle(far, 800)), loudness=.26), .001, .6))
save(OUT, "128mm_pak44_reload", fit(fade(level(load(SOURCE / "is2_tankreload_1p.ogg"), peak=.85), .004, .1), 240))
