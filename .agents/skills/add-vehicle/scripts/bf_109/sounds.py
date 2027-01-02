"""Cuts the sounds of the Bf 109: three engines, five aircraft guns, the bomb release and the rocket of the W.Gr. 21.

usage: python .agents/skills/add-vehicle/scripts/bf_109/sounds.py main|il2|fh2 <folder with the recordings> <output folder>

main: War Thunder's events rendered offline at 6 m and 400 m. It gives every Bf 109 the recording of the DB 601 (engine15), which runs a little faster here
for the DB 605, and the Ju 87 the Jumo 211 (engine10), the larger sister of the Jumo 210. The guns get one short trigger pull each, since every round plays its sound.
il2: engines of IL-2 Great Battles, which records the DB 601 and the later engine (DB601G) apart. Only for local use as long as nobody allowed to publish them.
fh2: Forgotten Hope 2, which has no MK 108.
All sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from plane_sounds import DRIVE, IDLE, engine, gun, last_shot, onset, pitch  # noqa: E402
from sound_kit import cut, fade, fit, level, load, loop, muffle, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


GUNS = {"maschinengewehr17": ("mg17", 8), "maschinengewehr131": ("mg_131", 11), "maschinengewehrff": ("mgff", 14), "maschinengewehr151": ("mg151", 11), "maschinenkanone108": ("mk_108", 14)}
BURSTS = {"mg17": 1200, "mg131": 900}
if SET == "main":
    for name, number, factor in (("jumo210", 10, 1.05), ("db601", 15, 1.), ("db605", 15, 1.06)):
        rear, side = source(f"e{number}_2400_rear"), source(f"e{number}_2400_side")
        motor = pitch(rear[:len(side)] + side[:len(rear)], factor)
        engine(OUT, name, pitch(onset(source(f"e{number}_start"), .05), factor), loop(pitch(source(f"e{number}_800_rear"), factor), 4, IDLE), loop(motor, 4, DRIVE))
    for name, (event, ticks) in GUNS.items():
        gun(OUT, name, source(f"g1_{event}_near"), source(f"g1_{event}_far"), ticks)
    save(OUT, "bomb_release", fade(level(fit(onset(source("bomb"), .1), 24), peak=.7), .002, .4))
    save(OUT, "wgr21_shoot", fade(level(fit(onset(source("rocket"), .1), 50), peak=.95), .001, .6))
elif SET == "il2":
    for name, sound, idle, drive, start in (("jumo210", "Jumo211_", "RPM1_Out_var2_Unload", "RPM3_Out_Load_var2_", "Start2_Out_var2fx"), ("db601", "DB601_", "RPM1_Out_new_", "RPM3_Out_Load", "Start2_Out_var3_"),
                                            ("db605", "DB601G_", "RPM1_Out_Unload", "RPM3_Out_Unload", "Start2_Out")):
        engine(OUT, name, onset(source("il2__" + sound + start), .05), loop(source("il2__" + sound + idle), .9, IDLE), loop(source("il2__" + sound + drive), .9, DRIVE))
else:
    for name, run, drive in (("jumo210", "Stuka-Start_Idle_Stop", "Stuka-High"), ("db601", "fh2__bf109_startup_idle_stop", "fh2__bf109_rpm2"), ("db605", "fh2__bf109_F4_startup_idle_stop", "fh2__bf109_F4_rpm2")):
        x = source(run)
        engine(OUT, name, cut(x, 0, 5.2), np.tile(loop(x, 5.2, 40, .5), 3), np.tile(loop(source(drive), .4, 40, .4), 3))
    for name, event in (("maschinengewehr17", "mg17"), ("maschinengewehr131", "mg131"), ("maschinengewehrff", "20mm360rpm"), ("maschinengewehr151", "20mm450rpm")):
        near, far = source(f"fh2__{event}_plane_1p"), source(f"fh2__{event}_plane_3p")
        if event in BURSTS:
            near, far = last_shot(near, BURSTS[event]), last_shot(far, BURSTS[event])
        gun(OUT, name, near, muffle(far, 700), GUNS[name][1])
    save(OUT, "bomb_release", fade(level(fit(source("Bomb_release_3p"), 24), peak=.7), .002, .4))
    save(OUT, "wgr21_shoot", fade(level(fit(source("nebel_3p_fire"), 50), peak=.95), .001, .6))
