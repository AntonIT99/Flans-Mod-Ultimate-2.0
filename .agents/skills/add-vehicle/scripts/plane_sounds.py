"""Cutting of engines and aircraft guns, shared by the sounds.py of the planes."""
import numpy as np

from sound_kit import RATE, fade, fit, lead_in, level, save

IDLE, DRIVE, START = 120, 120, 100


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


def engine(out, name, start, idle, drive):
    idle = level(idle, .15)
    save(out, name + "_idle", idle)
    save(out, name + "_drive", level(drive, .2))
    # a short start goes over into the idle earlier
    start = level(fade(start[:int(START * .05 * RATE)], .05, .5), .13)
    short = len(start) / RATE < START * .05
    save(out, name + "_start", lead_in(start, idle, START, START * .05 - .4 * len(start) / RATE if short else 1.))


def gun(out, name, near, far, ticks):
    """The tail stays short: a machine gun starts its sound anew with almost every tick."""
    save(out, name + "shoot", fade(level(fit(onset(near, .4), ticks), loudness=.24), .0005, .12))
    save(out, name + "distant", fade(level(fit(onset(far, .5), ticks * 2), loudness=.12), .001, .3))
