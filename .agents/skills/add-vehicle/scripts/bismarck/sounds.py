"""Cuts the sounds of the Bismarck: turbines, the 38 cm, 15 cm, 10.5 cm and 3.7 cm guns and their loading.

usage: python .agents/skills/add-vehicle/scripts/bismarck/sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events of its ship banks rendered offline at 6 m: big0 and big70 are naval/engines/shipbig01/engine at idle and at 70 % of its speed, wash is
submarine/tracks_submarine. g38, g15, g105 and g37 are the naval cannons 356mm_45_mk8, 152mm_ml20, 105mm_kwk46 and 37mm_sh37, each near and, from its _ai version, at 500 m.
The event must run to its end: stopped early, it loses its roar. rel and relc are reload_cannon_manual and reload_cannon. fh2 has no ship of this size: its submarine hums
lower, and its 10.5 cm and 3.7 cm shots serve for all four guns. Both sets have the same names and lengths.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, cut, fade, fit, layer, lead_in, level, load, loop, muffle, pitch, rms, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
IDLE, DRIVE, START, STOP = 120, 160, 80, 80
# name: seconds of the shot, loading time in ticks, a little less than ReloadTime of the gun
GUNS = {"380mm_skc34": (4.5, 250), "150mm_skc28": (4, 96), "105mm_skc33": (3, 38), "37mm_skc30": (1.5, 38)}


def source(name):
    return load(SOURCE / (name + ".wav"))


def onset(x):
    return x[max(0, int(np.argmax(np.abs(x) > np.abs(x).max() * .03)) - 100):].copy()


def one(x):
    return x / np.abs(x).max()


def engine(idle, motor, water):
    quiet = level(idle, .15)
    save(OUT, "bismarck_idle", quiet)
    save(OUT, "bismarck_drive", level(motor / rms(motor) + water / rms(water) * .5, .20))
    save(OUT, "bismarck_start", lead_in(level(fade(np.concatenate([pitch(quiet[:int(1.2 * RATE)], f) for f in (.5, .65, .82)]), .8), .12), quiet, START))
    save(OUT, "bismarck_stop", fit(fade(np.concatenate([pitch(quiet[:RATE], f) for f in (.92, .76, .6)]), .02, 3.), STOP))


def gun(name, near, far):
    seconds, _ = GUNS[name]
    save(OUT, name + "_fire", fade(level(onset(near)[:int(seconds * RATE)], peak=.97), .0005, 1.))
    save(OUT, name + "_fire_far", fade(level(onset(far)[:int(seconds * RATE)], .2), .001, .8))


def loading(name, *parts):
    ticks = GUNS[name][1]
    save(OUT, name + "_reload", fit(fade(level(layer(ticks / 20, *parts), peak=.8)), ticks))


if SET == "wt":
    engine(loop(source("big0"), 2.5, IDLE), loop(source("big70"), 2.5, DRIVE), loop(source("wash"), 5, DRIVE, .6)[:DRIVE * RATE // 20])
    for name, short in zip(GUNS, ("g38", "g15", "g105", "g37")):
        gun(name, source(short + "_near"), source(short + "_far"))
    hand, breech = one(cut(source("rel"), .1, 3.6)), one(cut(source("relc"), .5, 4.))
else:
    hum = source("Sub_Loop_1p")
    engine(loop(pitch(hum, .7), .1, IDLE, .5), loop(pitch(hum, .9), .1, DRIVE, .5), loop(source("vehicle_bow_wash"), .2, DRIVE, .6))
    near, far = (source("105mm_1p"), source("105mm_3p"))
    gun("380mm_skc34", pitch(near, .6), pitch(far, .6))
    gun("150mm_skc28", pitch(near, .82), pitch(far, .82))
    gun("105mm_skc33", near, far)
    gun("37mm_skc30", source("37mm_fire_1p"), source("37mm_fire_3p"))
    hand = breech = one(source("Damage_Metal"))
# hoist, shell, two cartridges, breech of the turrets; the smaller guns are loaded by hand
loading("380mm_skc34", (one(pitch(breech, .6)), .2, .7), (one(pitch(hand, .6)), 4., .6), (one(pitch(breech, .7)), 6.6, .8), (one(pitch(hand, .7)), 9.2, .6), (one(pitch(breech, .55)), 10.2, 1))
loading("150mm_skc28", (breech, .1, .7), (one(pitch(hand, .8)), 1.6, .6), (one(pitch(breech, .8)), 2.8, 1))
loading("105mm_skc33", (hand, .1, 1))
loading("37mm_skc30", (one(pitch(hand, 1.5)), .1, 1))
