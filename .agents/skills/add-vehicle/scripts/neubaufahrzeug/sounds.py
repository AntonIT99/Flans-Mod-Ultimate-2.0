"""Cuts the sounds of the BMW Va, the aircraft engine of the first Neubaufahrzeug (bmw_va). Its later Maybach HL 108 is the engine of the early Panzer III and shares pziv.

usage: python .agents/skills/add-vehicle/scripts/neubaufahrzeug/sounds.py wt|fh2 <folder with the recordings> <output folder>

wt: War Thunder gives its Neubaufahrzeug the engine of the Panzer III. The events panzer3/engine, engine_start, engine_stop and tracks were rendered offline at 6 m
distance, with the engine at 55 % of its speed. Here they run slower, since the large aircraft engine turned at only 1,400 rpm.
fh2: the six-cylinder engine in line of Forgotten Hope 2, slower as well, with its generic tracks.
Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import cut, engine, load, loop, pitch  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])


def source(name, speed=1.):
    return pitch(load(next(SOURCE.glob(name + ".*"))), speed)


if SET == "wt":
    engine(OUT, "bmw_va", loop(source("nb_idl", .78), 4, 120), loop(source("nb_drv", .74), 5, 120), loop(source("nb_trk"), 5, 120), cut(source("nb_start", .8), .6, 4.6),
           cut(source("nb_stop", .8), .6, 4.4))
else:
    run = source("Generic_inline_6_start_idle_stop", .78)
    engine(OUT, "bmw_va", np.tile(loop(run, 2.4, 60, .8), 2), np.tile(loop(source("Generic_inline_6_loaded", .72), .5, 30, .4), 4), loop(source("generic_tracks"), .9, 120), cut(run, 0, 3.8),
           cut(run, 5.4, 7.9))
