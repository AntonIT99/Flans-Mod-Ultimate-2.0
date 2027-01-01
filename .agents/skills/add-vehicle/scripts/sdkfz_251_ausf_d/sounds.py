"""Cuts the engine sounds of the Sd.Kfz. 251 from the Maybach HL 42 and the tracks that Forgotten Hope 2 uses for its own one.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/sdkfz_251_ausf_d/sounds.py <folder with the recordings> [output folder]
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import cut, fade, fit, lead_in, level, load, loop, rms, save  # noqa: E402

SOURCE = Path(sys.argv[1])
OUT = Path(sys.argv[2] if len(sys.argv) > 2 else "src/wolffgermanypack/resources/assets/flansmod/sounds")

engine = load(SOURCE / "maybach_hl42_start_idle_stop.wav")
idle = level(loop(engine, 2.6, 80, .5), .15)
save(OUT, "sdkfz251_idle", idle)
save(OUT, "sdkfz251_start", lead_in(level(cut(engine, 0, 3.2), .17), idle, 60))
save(OUT, "sdkfz251_stop", fit(fade(level(cut(engine, 6.5, 8.2), .10), .02, .3), 35))
# both recordings are shorter than the loop: each is crossfaded with itself
high, tracks = loop(load(SOURCE / "maybach_hl42_loaded.ogg"), .3, 100, .3), loop(load(SOURCE / "hanomag_tracks.wav"), .3, 100, .3)
save(OUT, "sdkfz251_drive", level(high * (.18 / rms(high)) + tracks * (.11 / rms(tracks)), .20))
