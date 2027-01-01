"""Cuts the sounds of the Panzer 38(t) and 35(t): the 3.7 cm KwK 38(t) and KwK 34(t), the Praga EPA, the Skoda T-11 and the MG 37(t).

usage: python .agents/skills/add-vehicle/scripts/panzer_38t/sounds.py wt|fh2 <folder with the recordings> <output folder>

wt are War Thunder's events rendered offline at 6 m distance (see war_thunder_sounds.py). The game gives both guns the event of the 5 cm KwK 39, which
is raised in pitch here for the smaller calibre, and both tanks the engine of the Hetzer, which has the Praga too; for the Skoda it is rendered at
fewer revolutions and lowered. fh2 are the recordings of Forgotten Hope 2: 37mm_fire, Praga_EPA, and coax_besa, the licensed ZB-53.
War Thunder has no belt change, so that of the MG 37(t) is mg34_tank.wav of Gates of Hell, saved as goh_mg34_tank.wav, in the first set and the one of
the belt-fed M1919A6 in the second. Both sets have the same names and lengths, so that they can replace each other. The turrets are turned by hand, with pziv_traverse_hand.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, cut, fade, fit, layer, lead_in, level, load, loop, muffle, rms, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
RELOAD, IDLE, DRIVE, START, STOP = 54, 120, 120, 60, 50


def source(name):
    return load(next(SOURCE.glob(name + ".*")))


def onset(x, threshold):
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 100):].copy()


def pitch(x, factor):
    """Faster and higher, or slower and lower below 1."""
    return np.interp(np.arange(0, len(x) - 1, factor), np.arange(len(x)), x)


def moves(*parts, ticks=RELOAD):
    """Hand movements: (recording, start, end, new start, volume)."""
    parts = [(fade(cut(x, a, b), .01, .06), at, volume) for x, a, b, at, volume in parts]
    return fit(fade(level(layer(ticks * .05, *((x / np.abs(x).max(), at, volume) for x, at, volume in parts)), peak=.8)), ticks)


def gun(name, near, far, loudness, reload):
    save(OUT, name + "_fire", fade(level(near[:int(3. * RATE)], loudness), .0005, .6))
    save(OUT, name + "_fire_far", fade(level(far[:int(2.5 * RATE)], .22), .001, .6))
    save(OUT, name + "_reload", reload)


def engine(name, idle, motor, tracks, start, stop):
    idle = level(idle, .15)
    save(OUT, name + "_idle", idle)
    save(OUT, name + "_drive", level(motor * (.18 / rms(motor)) + tracks * (.09 / rms(tracks)), .2))
    save(OUT, name + "_start", lead_in(level(fade(start, .05), .13), idle, START))
    save(OUT, name + "_stop", fade(fit(level(stop, .11), STOP), .02, .4))


def machine_gun(near, far, belt):
    save(OUT, "maschinengewehr37tshoot", fade(level(near * 2.2 / np.abs(near).max(), .16), .0005, .3))
    save(OUT, "maschinengewehr37tdistant", fade(level(far * 2.2 / np.abs(far).max(), .14), .0005, .3))
    save(OUT, "maschinengewehr37treload", moves(*belt, ticks=96))


if SET == "wt":
    near, far, load_round, case, floor = onset(source("g1_near"), .02), onset(source("g1_far"), .004), source("rel"), source("eje"), source("casm")
    out = (case, .45, 1.3, .05, .5), (floor, .48, 2., .5, .35)
    gun("37mm_kwk38t", pitch(near, 1.1), pitch(far, 1.1), .22, moves(*out, (load_round, .5, 1.3, .15, 1), (load_round, 3.1, 4.7, 1.05, 1)))
    gun("37mm_kwk34t", pitch(near, 1.17), pitch(far, 1.17), .21, moves(*out, (load_round, .5, 1.25, .1, 1), (load_round, 2.15, 2.9, .95, .7), (load_round, 3.9, 4.8, 1.7, 1)))
    tracks = loop(source("light_trk"), 5, DRIVE)
    start, stop = cut(source("praga_start"), .5, 3.9), cut(source("praga_stop"), .5, 3.)
    engine("praga_epa", loop(source("praga_idl"), 4, IDLE), loop(source("praga_drv"), 5, DRIVE), tracks, start, stop)
    lower = .93
    engine("skoda_t11", loop(pitch(source("skoda_idl"), lower), 4, IDLE), loop(pitch(source("skoda_drv"), lower), 5, DRIVE), tracks, pitch(start, lower), pitch(stop, lower))
    # one shot of a burst, and the echo that the game lets follow the last one
    shots, echo, shots_far, echo_far = source("mgs_near"), source("mg_near"), source("mgs_far"), source("mg_far")
    machine_gun(layer(.9, (fade(cut(shots, .645, .722), .001, .02), 0, .8), (fade(cut(echo, .51, 1.4), .01, .2), .015, 1.6)),
                layer(1., (fade(cut(shots_far, .917, .985), .001, .02), 0, 1), (fade(cut(echo_far, .9, 1.6), .03, .2), .03, 1)),
                [(source("goh_mg34_tank"), *part, 1) for part in ((0, .85, .1), (1.05, 1.5, .95), (2.65, 3.5, 1.5), (3.75, 4.6, 2.45), (5., 6.1, 3.45))])
else:
    near, far, load_round = onset(source("37mm_fire_1p"), .02), muffle(onset(source("37mm_fire_3p"), .02), 650), onset(source("3_25_tankreload_1p"), .02)
    gun("37mm_kwk38t", near, far, .22, moves((load_round, 0, 1., 0, 1), (load_round, 1.6, 3.2, 1.05, 1)))
    gun("37mm_kwk34t", pitch(near, 1.07), pitch(far, 1.07), .21, moves((load_round, 0, .6, 0, 1), (load_round, 1.05, 1.8, .85, .7), (load_round, 2.4, 3.2, 1.75, 1)))
    run, loaded, tracks = source("Praga_EPA_start_idle_stop"), source("Praga_EPA_loaded"), loop(source("generic_tracks"), .5, DRIVE, .4)
    for name, factor in (("praga_epa", 1.), ("skoda_t11", .9)):
        r, m = pitch(run, factor), pitch(loaded, factor)
        engine(name, np.tile(loop(r, 3.2, 40, .5), 3), np.tile(loop(m, .4, 40, .4), 3), tracks, cut(r, 0, 3.3), cut(r, 6.3 / factor, 8.69 / factor))
    machine_gun(source("coax_besa_fire_1p"), muffle(source("coax_besa_fire_3p"), 1200),
                [(source("M1919A6_reload_1p"), *part, 1) for part in ((.25, .75, .2), (1.05, 1.95, 1.2), (2.25, 2.65, 2.4), (2.75, 3.85, 3.4))])
