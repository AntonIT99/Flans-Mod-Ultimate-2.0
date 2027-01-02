"""Cuts the sounds of the Fw 190: the BMW 801 and the Jumo 213, the MK 103 of the gun pods and the Panzerblitz rocket.

usage: python .agents/skills/add-vehicle/scripts/fw_190/sounds.py main|il2|fh2 <folder with the recordings> <output folder>

main: War Thunder's events rendered offline at 6 m and 400 m, engine03 for the BMW 801 and engine01 for the Jumo 213, as its unit files say.
il2: engines of IL-2 Great Battles, only for local use as long as nobody allowed to publish them.
fh2: Forgotten Hope 2 has the Fw 190 with the BMW 801 only. The other guns and the bomb release come from bf_109/sounds.py.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from plane_sounds import DRIVE, IDLE, engine, gun, onset, pitch  # noqa: E402
from sound_kit import cut, fade, fit, level, load, loop, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])


def source(name):
    return load(SOURCE / f"{name}.wav")


if SET == "main":
    for name, number in (("bmw801", "03"), ("jumo213", "01")):
        rear, side = source(f"e{number}_2400_rear"), source(f"e{number}_2400_side")
        engine(OUT, name, onset(source(f"e{number}_start"), .05), loop(source(f"e{number}_800_rear"), 4, IDLE), loop(rear[:len(side)] + side[:len(rear)], 4, DRIVE))
    gun(OUT, "maschinenkanone103", source("g1_mk_103_near"), source("g1_mk_103_far"), 16)
    # a small rocket: the recording of the large one, higher and shorter
    save(OUT, "panzerblitz_shoot", fade(level(fit(pitch(onset(source("rocket"), .1), 1.3), 30), peak=.9), .001, .5))
elif SET == "il2":
    for name, idle, drive, start in (("bmw801", "BMW801D_RPM1_Out_Unload", "BMW801_RPM3_Out_Load", "BMW801D_Start2_Out"), ("jumo213", "Jumo213A__RPM1_Out_Unload_var2", "Jumo213A__RPM3_Out_Unload", "Jumo213A_Start2_Out")):
        engine(OUT, name, onset(source(start), .05), loop(source(idle), .9, IDLE), loop(source(drive), .9, DRIVE))
else:
    run = source("FW190_start_idle_stop")
    engine(OUT, "bmw801", cut(run, 0, 3.2), np.tile(loop(run, 1.7, 24, .3), 5), np.tile(loop(source("FW190_rpm2"), .3, 40, .3), 3))
