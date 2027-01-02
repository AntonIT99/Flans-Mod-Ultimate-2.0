"""Cuts the sounds of the 8 cm GrW 34 of the Sd.Kfz. 251/2: shot, distant shot and the loading of a round, which slides down the tube.

usage: python .agents/skills/add-vehicle/scripts/mortar_sounds.py goh|fh2 <folder with the recordings> <output folder>

War Thunder has no mortar of this calibre. goh are recordings of Gates of Hell from its weapon.pak: near and far, one of weapon/shot/cannon/s1/d1 and d3/Shared/Mortar, and
piat and bazooka of weapon/reload. fh2 are those of Forgotten Hope 2 from Weapons/Common/Sounds: near and far are Mortar_fire_1p and _3p, loading is atgun_reloadsmall_2_5sec_1p3p.
Both sets have the same names and lengths, so that they can replace each other.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sound_kit import cut, fade, fit, layer, level, load, muffle, pitch, save  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
SHOT, FAR, RELOAD = 40, 40, 54


def source(name):
    return load(SOURCE / (name + ".wav"))


def reload(*parts):
    """Hand movements: recording, from, to, start in the sound, volume."""
    parts = [(level(fade(cut(x, a, b), .01, .08), peak=1), at, volume) for x, a, b, at, volume in parts]
    save(OUT, "80mm_grw34_reload", fit(fade(level(layer(RELOAD * .05, *parts), peak=.80)), RELOAD))


near, far = source("near"), source("far")
if SET == "fh2":
    far = muffle(far, 900)
save(OUT, "80mm_grw34_fire", fade(fit(level(near, peak=.94), SHOT), .0005, .5))
save(OUT, "80mm_grw34_fire_far", fade(fit(level(far, peak=.90), FAR), .001, .5))
if SET == "goh":
    piat, hand = source("piat"), source("bazooka")
    # the bomb is taken up, its fins touch the muzzle, it slides down and meets the firing pin
    reload((hand, .15, .45, .05, .35), (hand, .5, 1.1, .55, .45), (piat, 1.45, 1.75, 1.35, .5), (pitch(hand, .8), 1.9, 2.9, 1.5, .5), (piat, 2.05, 2.3, 2.35, 1))
else:
    gun = source("loading")
    reload((gun, 1.2, 1.6, .05, .25), (gun, .15, .55, .6, .4), (pitch(gun, 1.2), 1.5, 1.8, 1.35, .5), (gun, 1.0, 1.8, 1.5, .3), (gun, 1.95, 2.3, 2.3, 1))
