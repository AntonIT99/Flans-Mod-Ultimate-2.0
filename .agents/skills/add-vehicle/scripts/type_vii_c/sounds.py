"""Cuts the sounds of the Type VII C: diesels, torpedo tubes and the 8.8 cm SK C/35.

usage: python .agents/skills/add-vehicle/scripts/type_vii_c/sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events of its ship banks rendered offline at 6 m: eng0 and eng60 are naval/engines/submarine/engine at idle and at 60 % of its speed, wash is
tracks_submarine, g88_near and g88_far naval/weapon/cannons/88mm_kwk36 and its _ai version at 500 m, both played to their end, rel reload_cannon_manual, relc reload_cannon. torpedo_launch_1 is a
recording of the bank. fh2 are the submarine sounds of Forgotten Hope 2, which has no deck gun of a submarine: that set covers engine and torpedoes. Both have the same names and lengths.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, cut, fade, fit, layer, lead_in, level, load, loop, muffle, pitch, rms, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
IDLE, DRIVE, START, STOP, TUBES, DECK_GUN = 120, 160, 60, 60, 200, 80


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


def engine(idle, motor, water):
    quiet = level(idle, .15)
    save(OUT, "type_vii_idle", quiet)
    drive = level(motor / rms(motor) + water / rms(water) * .45, .20)
    save(OUT, "type_vii_drive", drive)
    # the diesels are turned over with compressed air and come up to their idling speed
    turn = np.concatenate([pitch(quiet[:RATE], f) for f in (.62, .74, .86)])
    save(OUT, "type_vii_start", lead_in(level(fade(turn, .25), .12), quiet, START))
    save(OUT, "type_vii_stop", fit(fade(np.concatenate([pitch(quiet[:int(.8 * RATE)], f) for f in (.95, .82, .68, .55)]), .02, 2.2), STOP))


def onset(x, threshold):
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 100):].copy()


def one(x):
    return x / np.abs(x).max()


if SET == "wt":
    engine(loop(source("eng0"), 2.5, IDLE), loop(source("eng60"), 2, DRIVE), loop(source("wash"), 5, DRIVE, .6)[:DRIVE * RATE // 20])
    launch = source("torpedo_launch_1")
    near, far = onset(source("g88_near"), .02), onset(source("g88_far"), .01)
    save(OUT, "88mm_skc35_fire", fade(level(near[:3 * RATE], peak=.97), .0005, 1.))
    save(OUT, "88mm_skc35_fire_far", fade(level(far[:int(2.5 * RATE)], .2), .001, .6))
    hand, breech = source("rel"), source("relc")
    save(OUT, "88mm_skc35_reload", fit(fade(level(layer(DECK_GUN / 20, (one(cut(hand, .1, 3.6)), .2, 1)), peak=.8)), DECK_GUN))
    parts = ((one(cut(breech, .2, 4.5)), .1, .8), (one(pitch(hand, .6)), 3.2, .7), (one(cut(breech, .2, 4.5)), 6.0, 1))
else:
    hum = source("Sub_Loop_1p")
    engine(loop(hum, .1, IDLE, .5), loop(pitch(hum, 1.25), .1, DRIVE, .5), loop(source("vehicle_bow_wash"), .2, DRIVE, .6))
    launch = source("Torp_fire")
    metal = source("Damage_Metal")
    parts = ((one(metal), .1, .6), (one(pitch(metal, .7)), 3.2, .5), (one(metal), 7., .7))
save(OUT, "torpedo_launch", fade(level(launch, peak=.90), .002, .3))
save(OUT, "torpedo_launch_far", fade(level(muffle(launch), .15), .002, .3))
save(OUT, "torpedo_reload", fit(fade(level(layer(TUBES / 20, *parts), peak=.8)), TUBES))
