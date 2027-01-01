"""Sounds of the Tigers, Panther, Panzer IV, Panzer III, StuH 42 and SdKfz 251 of the Germany pack from War Thunder.

usage: python war_thunder_sounds.py <folder with the recorded events as wav> <output folder>

The events were rendered offline at 6 m distance: engine at idle and at 62 % of its speed, tracks, engine start and stop, the guns near and 500 m
away, turret, reload. All names and loop lengths equal those of the Forgotten Hope 2 set, so the two sets can replace each other.
"""
import sys

import numpy as np

import sound_kit as s

SOURCE, OUT = sys.argv[1:3]


def event(name):
    return s.load(f"{SOURCE}/{name}.wav")


def near_end(x, threshold):
    """Everything from the first moment louder than the threshold."""
    return x[max(0, int(np.argmax(np.abs(x) > threshold)) - 200):].copy()


def engine(name, source, *, idle=3., idle_ticks=120, drive_ticks=160, tracks=.11, start=(1., 4.2), stop_from=None, stop=(.5, 4.), stop_ticks=70):
    """Idle, drive with tracks, start that runs into the idle, and stop."""
    quiet = s.level(s.loop(event(source + "_idl"), idle, idle_ticks), loudness=.15)
    s.save(OUT, name + "_idle", quiet)
    motor, links = s.loop(event(source + "_drv"), 5, drive_ticks), s.loop(event(source + "_trk"), 5, drive_ticks)
    s.save(OUT, name + "_drive", s.level(motor * (.18 / s.rms(motor)) + links * (tracks / s.rms(links)), loudness=.2))
    s.save(OUT, name + "_start", s.lead_in(s.level(s.fade(s.cut(event(source + "_start"), *start), .05), loudness=.13), quiet, 60))
    end = s.fade(s.level(s.cut(event((stop_from or source) + "_stop"), *stop), loudness=.115), .02, .4)
    s.save(OUT, name + "_stop", s.fit(end, stop_ticks))


def gun(name, source, seconds=4., loudness=.25):
    near, far = near_end(event(source + "_near"), .02), near_end(event(source + "_far"), .004)
    s.save(OUT, name, s.fade(s.level(near[:int(seconds * s.RATE)], loudness=loudness), .001, .6))
    s.save(OUT, name + "_far", s.fade(s.level(far[:int(2.7 * s.RATE)], loudness=.24), .001, .5))


def reload(name, source, ticks, at):
    """Cartridge case thrown out and falling on the floor, then the next round."""
    parts = (s.cut(event("eje"), .45, 1.3), .05, .6), (s.cut(event("cas"), .55, 2.2), .55, .4), (s.cut(event(source), .5, 5.6), at, 1)
    mix = s.layer(ticks * .05, *((x / np.abs(x).max(), when, volume) for x, when, volume in parts))
    s.save(OUT, name, s.fit(s.fade(s.level(mix, peak=.85)), ticks))


def quick_reload(name, source, ticks, *strokes):
    """The same for a gun whose loader only picks up a light round. strokes: stretches of the source (from, to, start in the sound)."""
    parts = [(s.cut(event("eje"), .45, 1.3), .05, .5), (s.cut(event("casm"), .48, 2.), .5, .35)] + [(s.fade(s.cut(event(source), a, b)), at, 1) for a, b, at in strokes]
    mix = s.layer(ticks * .05, *((x / np.abs(x).max(), when, volume) for x, when, volume in parts))
    s.save(OUT, name, s.fit(s.fade(s.level(mix, peak=.85)), ticks))


def howitzer_reload(name, ticks):
    """Case thrown out, then the shell and after it the cartridge, which the howitzer takes one by one."""
    parts = ((s.cut(event("eje"), .45, 1.3), .05, .6), (s.cut(event("cas"), .55, 2.2), .55, .4), (s.fade(s.cut(event("relh"), .8, 3.3)), 2.6, .7), (s.cut(event("rel"), .5, 5.5), 4.3, 1))
    mix = s.layer(ticks * .05, *((x / np.abs(x).max(), when, volume) for x, when, volume in parts))
    s.save(OUT, name, s.fit(s.fade(s.level(mix, peak=.85)), ticks))


def heavy_reload(name, ticks):
    """The same for the 12.8 cm gun: a heavier case and two loaders who push in a shell of 28 kg and then its cartridge."""
    parts = ((s.cut(event("eje"), .45, 1.3), .05, .6), (s.cut(event("cas"), .55, 2.2), .55, .5), (s.fade(s.cut(event("relh"), .5, 5.6)), 1.6, .95), (s.fade(s.cut(event("relh"), .5, 5.6)), 6.6, 1))
    mix = s.layer(ticks * .05, *((x / np.abs(x).max(), when, volume) for x, when, volume in parts))
    s.save(OUT, name, s.fit(s.fade(s.level(mix, peak=.85)), ticks))


def rocket_mortar(name):
    """Shot of the 38 cm RW 61: the bang of the launch and the motor of the rocket, which howls away."""
    near = s.layer(6., (near_end(event("stum_near"), .02), 0, 1), (near_end(event("rw61_near"), .02), .15, .7))
    s.save(OUT, name, s.fade(s.level(near, loudness=.32), .001, .8))
    s.save(OUT, name + "_far", s.fade(s.level(near_end(event("stum_far"), .004)[:int(3.5 * s.RATE)], loudness=.26), .001, .6))


def rocket_reload(name, ticks):
    """A round of 350 kg comes from the rack on the loading tray, is pushed in and the breech closes. It has no case to throw out."""
    parts = ((s.fade(s.cut(event("rel"), .5, 5.5)), .2, .7), (s.fade(s.cut(event("relh"), .5, 5.6)), 4.6, .9), (s.fade(s.cut(event("relh"), .5, 5.6)), 8.8, 1))
    mix = s.layer(ticks * .05, *((x / np.abs(x).max(), when, volume) for x, when, volume in parts))
    s.save(OUT, name, s.fit(s.fade(s.level(mix, peak=.85)), ticks))


def turning(name, source, loudness):
    s.save(OUT, name, s.fade(s.level(s.loop(event(source), 3, 40, .4), loudness=loudness), .012, .012))


engine("pziv", "iv", start=(1.5, 4.9), stop_from="iv3")  # the recording of the Panzer IV's stop runs on, that of the Panzer III has the same engine
engine("pzv", "v", start=(1.3, 4.5), stop=(.5, 2.5), stop_ticks=40)
engine("pzvi", "vi", start=(1., 4.2))
engine("sdkfz251", "hl", idle=33.9, idle_ticks=80, drive_ticks=100, tracks=.08, start=(.75, 3.95), stop=(.5, 2.25), stop_ticks=35)
gun("pziv_short_fire", "kwk37")
gun("pziv_fire", "kwk40")
gun("pzv_fire", "kwk42")
gun("pzvi_fire", "kwk36", 4.4, .28)
reload("pziv_reload", "rel", 110, .45)
reload("pzv_reload", "relh", 110, .45)
reload("pzvi_reload", "relh", 150, 2.2)
turning("pzvi_traverse", "yaw", .07)
turning("pzv_traverse", "yaws", .07)
turning("pziv_traverse_hand", "yawm", .07)
turning("pzvi_elevate", "pitm", .06)
smoke = event("smoke_grenade_launcher-001")
s.save(OUT, "pzvi_smoke", s.fade(s.level(smoke, loudness=.15), .001, .2))
# guns that several vehicles share carry the name of the gun
gun("37mm_kwk36_fire", "37mm_kwk36", 3.2, .22)
gun("88mm_kwk43_fire", "kwk43", 4.6, .29)
gun("105mm_stuh42_fire", "stuh42", 4., .285)
howitzer_reload("105mm_stuh42_reload", 190)
rocket_mortar("380mm_rw61_fire")
rocket_reload("380mm_rw61_reload", 285)
gun("128mm_pak44_fire", "pak44", 5., .30)
heavy_reload("128mm_pak44_reload", 240)
gun("50mm_kwk38_fire", "50mm_kwk38", 3.6, .235)
gun("50mm_kwk39_fire", "50mm_kwk39", 3.6, .245)
quick_reload("37mm_kwk36_reload", "rel", 54, (.5, 1.3, .15), (3.1, 4.7, 1.05))
quick_reload("50mm_kwk38_reload", "rel", 74, (.5, 1.45, .15), (2.15, 4.8, 1.02))
