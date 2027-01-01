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
from sound_kit import RATE, cut, fade, fit, lead_in, level, load, loop, muffle, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
IDLE, DRIVE, START = 120, 120, 100


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


def onset(x, threshold):
    """Everything from the first moment louder than this part of the peak."""
    return x[max(0, int(np.argmax(np.abs(x) > threshold * np.abs(x).max())) - 60):].copy()


def pitch(x, factor):
    """Faster and higher, or slower and lower below 1."""
    return np.interp(np.arange(0, len(x) - 1, factor), np.arange(len(x)), x)


def last_shot(x, rounds_per_minute):
    """The end of a burst, from its last loud moment back to the start of that round."""
    k = int(.01 * RATE)
    e = np.array([np.abs(x[i:i + k]).max() for i in range(0, len(x) - k, k)])
    end = int(np.flatnonzero(e > .6 * e.max())[-1]) * k
    return x[max(0, end - int(.6 * 60 / rounds_per_minute * RATE)):]


def engine(name, start, idle, drive):
    idle = level(idle, .15)
    save(OUT, name + "_idle", idle)
    save(OUT, name + "_drive", level(drive, .2))
    # a short start goes over into the idle earlier
    start = level(fade(start[:int(START * .05 * RATE)], .05, .5), .13)
    short = len(start) / RATE < START * .05
    save(OUT, name + "_start", lead_in(start, idle, START, START * .05 - .4 * len(start) / RATE if short else 1.))


def gun(name, near, far, ticks):
    """The tail stays short: a machine gun starts its sound anew with almost every tick."""
    save(OUT, name + "shoot", fade(level(fit(onset(near, .4), ticks), loudness=.24), .0005, .12))
    save(OUT, name + "distant", fade(level(fit(onset(far, .5), ticks * 2), loudness=.12), .001, .3))


GUNS = {"maschinengewehr17": ("mg17", 8), "maschinengewehr131": ("mg_131", 11), "maschinengewehrff": ("mgff", 14), "maschinengewehr151": ("mg151", 11), "maschinenkanone108": ("mk_108", 14)}
BURSTS = {"mg17": 1200, "mg131": 900}
if SET == "main":
    for name, number, factor in (("jumo210", 10, 1.05), ("db601", 15, 1.), ("db605", 15, 1.06)):
        rear, side = source(f"e{number}_2400_rear"), source(f"e{number}_2400_side")
        motor = pitch(rear[:len(side)] + side[:len(rear)], factor)
        engine(name, pitch(onset(source(f"e{number}_start"), .05), factor), loop(pitch(source(f"e{number}_800_rear"), factor), 4, IDLE), loop(motor, 4, DRIVE))
    for name, (event, ticks) in GUNS.items():
        gun(name, source(f"g1_{event}_near"), source(f"g1_{event}_far"), ticks)
    save(OUT, "bomb_release", fade(level(fit(onset(source("bomb"), .1), 24), peak=.7), .002, .4))
    save(OUT, "wgr21_shoot", fade(level(fit(onset(source("rocket"), .1), 50), peak=.95), .001, .6))
elif SET == "il2":
    for name, sound, idle, drive, start in (("jumo210", "Jumo211_", "RPM1_Out_var2_Unload", "RPM3_Out_Load_var2_", "Start2_Out_var2fx"), ("db601", "DB601_", "RPM1_Out_new_", "RPM3_Out_Load", "Start2_Out_var3_"),
                                            ("db605", "DB601G_", "RPM1_Out_Unload", "RPM3_Out_Unload", "Start2_Out")):
        engine(name, onset(source("il2__" + sound + start), .05), loop(source("il2__" + sound + idle), .9, IDLE), loop(source("il2__" + sound + drive), .9, DRIVE))
else:
    for name, run, drive in (("jumo210", "Stuka-Start_Idle_Stop", "Stuka-High"), ("db601", "fh2__bf109_startup_idle_stop", "fh2__bf109_rpm2"), ("db605", "fh2__bf109_F4_startup_idle_stop", "fh2__bf109_F4_rpm2")):
        x = source(run)
        engine(name, cut(x, 0, 5.2), np.tile(loop(x, 5.2, 40, .5), 3), np.tile(loop(source(drive), .4, 40, .4), 3))
    for name, event in (("maschinengewehr17", "mg17"), ("maschinengewehr131", "mg131"), ("maschinengewehrff", "20mm360rpm"), ("maschinengewehr151", "20mm450rpm")):
        near, far = source(f"fh2__{event}_plane_1p"), source(f"fh2__{event}_plane_3p")
        if event in BURSTS:
            near, far = last_shot(near, BURSTS[event]), last_shot(far, BURSTS[event])
        gun(name, near, muffle(far, 700), GUNS[name][1])
    save(OUT, "bomb_release", fade(level(fit(source("Bomb_release_3p"), 24), peak=.7), .002, .4))
    save(OUT, "wgr21_shoot", fade(level(fit(source("nebel_3p_fire"), 50), peak=.95), .001, .6))
