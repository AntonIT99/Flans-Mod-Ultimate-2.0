"""Cuts the engine sounds of the Panzer I: the Krupp M 305 of the Ausf. A (pzia), the Maybach NL 38 of the B (pzib) and the HL 45 P of the C, D and F (hl45).

usage: python .agents/skills/add-vehicle/scripts/panzer_i/sounds.py main|fh2 <folder with the recordings> <output folder>

main: Gates of Hell for the A and B. Its Panzer I is a B (vehicle/engine/pz1, vehicle/tracks/pz1), and its Kfz. 70, the Krupp-Protze, has the air-cooled
Krupp boxer of the A. The HL 45 P, an HL 42 with larger bores, comes from War Thunder's half-track engine (m16), rendered offline at 82 % of its speed with
tracks_light, see war_thunder_sounds.py.
fh2: Forgotten Hope 2 gives its Panzer I the recordings of the HL 42 and has none of the Krupp.
Both sets have the same names and lengths, so that they can replace each other. All turrets are turned by hand, with pziv_traverse_hand. The MG 13 and MG 34
sound like the handheld weapons, the EW 141 like the Panzerbuechse 39 with the same cartridge.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, cut, fade, fit, lead_in, level, load, loop, rms, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
IDLE, DRIVE, START, STOP = 120, 120, 60, 50


def source(name):
    return load(next(SOURCE.glob("*" + name + ".*")))


def engine(name, idle, motor, tracks, start, stop):
    idle = level(idle, .15)
    save(OUT, name + "_idle", idle)
    save(OUT, name + "_drive", level(motor * (.18 / rms(motor)) + tracks * (.09 / rms(tracks)), .2))
    save(OUT, name + "_start", lead_in(level(fade(start, .05), .13), idle, START))
    save(OUT, name + "_stop", fit(fade(level(stop, .11), .02, .4), STOP))


if SET == "main":
    links = loop(source("pz1_track"), 4, DRIVE)
    # the Krupp at full power is recorded for less than five seconds, so that its loop runs twice
    engine("pzia", loop(source("Kfz70_idle"), 4, IDLE), np.tile(loop(source("Kfz70_full"), .5, DRIVE // 2), 2), links, source("Kfz70_start"), cut(source("Kfz70_stop"), 0, 2.3))
    engine("pzib", loop(source("pz1_idle"), 4, IDLE), loop(source("pz1_full_1"), 2, DRIVE), links, source("pz1_start"), cut(source("pz1_stop"), 0, 2.5))
    engine("hl45", loop(source("hl45_idl"), 8.4, IDLE, .3), loop(source("hl45_drv"), 8, DRIVE), loop(source("hl45_trk"), 8, DRIVE), cut(source("hl45_start"), .6, 3.9), cut(source("hl45_stop"), .4, 2.9))
else:
    run = source("Maybach_HL42_start_idle_stop")
    for engine_name in ("pzia", "pzib", "hl45"):
        engine(engine_name, np.tile(loop(run, 3., 40, .5), 3), np.tile(loop(source("Maybach_HL42_loaded"), .4, 40, .4), 3), loop(source("generic_tracks"), .5, DRIVE, .4), cut(run, 0, 3.3), cut(run, 5.9, 8.15))
