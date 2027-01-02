"""Cuts the engine sounds of the Opel Blitz, the Kuebelwagen and the Sd.Kfz. 7.

usage: python .agents/skills/add-vehicle/scripts/transport_vehicles/sounds.py main|fh2 <folder with the recordings> <output folder>

main: War Thunder has neither lorries nor cars of the time, so the two wheeled vehicles use the recordings of their own engines from Gates of Hell. The Sd.Kfz. 7
has the Maybach HL 62 of the Panzer II and shares its sounds pzii_*; only the drive is its own: panzer3 with tracks_rubber of War Thunder, for the rubber pads
(events rendered at 6 m distance).
fh2: what Forgotten Hope 2 uses for its truck, its Kuebelwagen and its half-tracks. Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import cut, fade, fit, lead_in, level, load, loop, rms, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
IDLE, DRIVE, START, STOP = 120, 120, 60, 50


def source(name):
    return load(next(SOURCE.rglob(name + ".*")))


def engine(name, idle, motor, start, stop):
    idle = level(idle, .15)
    save(OUT, name + "_idle", idle)
    save(OUT, name + "_drive", level(motor, .2))
    save(OUT, name + "_start", lead_in(level(fade(start, .01), .13), idle, START))
    save(OUT, name + "_stop", fit(fade(level(stop, .11), .02, .4), STOP))


def half_track(name, motor, tracks):
    save(OUT, name + "_drive", level(motor * (.18 / rms(motor)) + tracks * (.10 / rms(tracks)), .2))


def repeat(x, start, ticks, cross, times):
    """A short recording as a loop of the full length."""
    return np.tile(loop(x, start, ticks, cross), times)


if SET == "main":
    engine("opel_blitz", loop(source("*blitz_idle"), .6, IDLE, .5), loop(source("*blitz_full"), .5, DRIVE, .4), cut(source("*blitz_start_02"), 0, 3.1), source("*blitz_stop"))
    engine("kuebelwagen", loop(source("*kubel_idle"), 1, IDLE), loop(source("*kubel_full"), 1.5, DRIVE), cut(source("*kubel_start"), .6, 3.2), source("*kubel_stop"))
    half_track("sdkfz7", loop(source("iii_drv"), 5, DRIVE), loop(source("trk_rubber"), 5, DRIVE))
else:
    truck, car = source("truck_start_idle_stop"), source("Kubelwagen-Start_Idle_Stop")
    engine("opel_blitz", repeat(truck, 2.5, 60, .5, 2), repeat(source("truck_high_rpm"), .5, 60, .4, 2), cut(truck, 0, 3.2), cut(truck, 5.9, 8.4))
    engine("kuebelwagen", repeat(car, 2, 60, .5, 2), repeat(source("kubel_loaded"), .3, 30, .3, 4), cut(car, 0, 3.2), cut(car, 4.7, 6.1))
    half_track("sdkfz7", repeat(source("Maybach_HL42_loaded"), .4, 40, .4, 3), loop(source("hanomag_tracks"), .3, DRIVE, .3))
