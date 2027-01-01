"""Cuts recordings into the sounds a vehicle needs. Import it from a script of the vehicle. Needs numpy and ffmpeg.

The game plays loops end to start, so a loop must have no seam and last exactly the ticks named in the definition (1 tick = 0.05 s).
"""
import subprocess
from pathlib import Path

import numpy as np

RATE = 44100


def load(path):
    """Any audio file as mono."""
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, "<f4").astype(float)


def rms(x):
    return np.sqrt((x ** 2).mean())


def cut(x, start, end):
    return x[int(start * RATE):int(end * RATE)].copy()


def fade(x, begin=.004, end=.05):
    x, n, m = x.copy(), int(begin * RATE), int(end * RATE)
    x[:n] *= np.linspace(0, 1, n)
    x[-m:] *= np.cos(np.linspace(0, np.pi / 2, m))
    return x


def loop(x, start, ticks, cross=.8):
    """Seamless loop: the stretch before its start is faded into its end. A source that is too short is first crossfaded with itself."""
    n, a, c = round(ticks * .05 * RATE), int(start * RATE), int(cross * RATE)
    while a + n > len(x):
        q = min(c, len(x) // 4)
        t = np.linspace(0, np.pi / 2, q)
        x = np.concatenate([x[:-q], x[-q:] * np.cos(t) + x[a:a + q] * np.sin(t), x[a + q:]])
    c = min(c, a)
    y, t = x[a:a + n].copy(), np.linspace(0, np.pi / 2, c)
    if c:
        y[-c:] = y[-c:] * np.cos(t) + x[a - c:a] * np.sin(t)
    return y


def layer(seconds, *parts):
    """Mix of (sound, start in seconds, volume)."""
    y = np.zeros(int(seconds * RATE))
    for x, at, volume in parts:
        i = int(at * RATE)
        m = min(len(x), len(y) - i)
        y[i:i + m] += x[:m] * volume
    return y


def level(x, loudness=None, peak=None):
    """Loudness (RMS) for loops, peak for single sounds."""
    x = x * (loudness / rms(x)) if loudness else x * (peak / np.abs(x).max())
    return np.tanh(x / .95) * .95 if np.abs(x).max() > .95 else x


def fit(x, ticks):
    y = np.zeros(round(ticks * .05 * RATE))
    m = min(len(y), len(x))
    y[:m] = x[:m]
    return y


def lead_in(start, idle, ticks, cross=.5):
    """Engine start that ends in the last moments of the idle loop, so that the loop follows without a seam."""
    y, c = fit(start, ticks), int(cross * RATE)
    t = np.linspace(0, np.pi / 2, c)
    y[-c:] = y[-c:] * np.cos(t) + idle[-c:] * np.sin(t)
    return y


def muffle(x, hertz=500):
    """Turns a near shot into a distant one if there is no recording from afar."""
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(x) / (1 + (f / hertz) ** 2), len(x))


def save(folder, name, x):
    """Writes a mono Ogg Vorbis file, which is what the game needs for sounds with a position."""
    Path(folder).mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f64le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                    "-c:a", "libvorbis", "-q:a", "4", str(Path(folder) / (name + ".ogg"))], input=x.astype("<f8").tobytes(), check=True)
    seam = abs(x[0] - x[-1]) / max(np.abs(np.diff(x)).max(), 1e-9)
    print("%-20s %6.1f ticks  loudness %.3f  peak %.2f  seam %.2f of the largest step" % (name, len(x) / RATE * 20, rms(x), np.abs(x).max(), seam))


def pitch(x, factor):
    """Faster and higher, or slower and lower below 1."""
    return np.interp(np.arange(0, len(x) - 1, factor), np.arange(len(x)), x)


def engine(folder, name, idle, motor, tracks, start, stop, *, share=.11, start_ticks=60, stop_ticks=60):
    """The four sounds of an engine from its loops and the cuttings of start and stop. share: loudness of the tracks next to .18 of the engine."""
    idle = level(idle, .15)
    save(folder, name + "_idle", idle)
    save(folder, name + "_drive", level(motor * (.18 / rms(motor)) + tracks * (share / rms(tracks)), .2))
    save(folder, name + "_start", lead_in(level(fade(start, .05), .13), idle, start_ticks))
    save(folder, name + "_stop", fit(fade(level(stop, .115), .02, .4), stop_ticks))
