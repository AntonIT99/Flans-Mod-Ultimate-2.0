"""Cuts the sounds of the Daimler-Benz MB 517 (mb517), the diesel engine that drove the generators of the Maus V2.

usage: python .agents/skills/add-vehicle/scripts/maus/sounds.py wt|fh2 <folder with the recordings> <output folder>

wt: War Thunder's own events of the Maus (maus/engine, engine_start, engine_stop, tracks_maus), rendered offline at 6 m distance, with the engine at 62 % of its speed.
fh2: Forgotten Hope 2 has no Maus. Its V2-K, a Soviet twelve-cylinder diesel as well, takes the place, with the tracks of the Tiger.
Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import cut, engine, load, loop  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


if SET == "wt":
    engine(OUT, "mb517", loop(source("ma_idl"), 5, 120), loop(source("ma_drv"), 6, 120), loop(source("ma_trk"), 6, 120), cut(source("ma_start"), 1., 6.4), cut(source("ma_stop"), .6, 4.),
           share=.13, start_ticks=100)
else:
    run = source("V2-K_V12_start_idle_stop")
    engine(OUT, "mb517", loop(run, 1.5, 120, .8), loop(source("V2-K_V12_loaded"), 1., 120), loop(source("Tiger_tracks"), 1.5, 120), cut(run, 0, 5.4), cut(run, 6.4, 9.1), share=.13, start_ticks=100)
