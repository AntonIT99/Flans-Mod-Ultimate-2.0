"""Cuts the roar of the flame gun of the Flammpanzer III from recordings of a game.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/flammpanzer_iii/sounds.py <recording> <first second> <last second> [output folder] [hertz]
The pack has the flame gun of War Thunder, its resource pack "FH2 sounds" the flamethrower of Forgotten Hope 2.

A vehicle has no sound loop for its guns: each shot plays its sound, ten times a second. So the sound is a short piece of the steady roar that swells and fades,
and several of them overlap to a stream without a beat. The game picks one of four different pieces at random.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sound_kit import RATE, level, load, muffle, save  # noqa: E402

PIECES, LENGTH, SHOTS_PER_SECOND = 4, .9, 10

source, first, last = sys.argv[1], float(sys.argv[2]), float(sys.argv[3])
OUT = Path(sys.argv[4] if len(sys.argv) > 4 else "src/wolffgermanypack/resources/assets/flansmod/sounds")
roar = load(source)[int(first * RATE):int(last * RATE)]
if len(sys.argv) > 5:  # a longer and deeper roar than that of a portable flamethrower
    roar = .45 * roar + .9 * muffle(roar, float(sys.argv[5]))
n = int(LENGTH * RATE)
rise, fall = int(.10 * RATE), int(.45 * RATE)
window = np.ones(n)
window[:rise] = np.sin(np.linspace(0, np.pi / 2, rise)) ** 2
window[-fall:] = np.cos(np.linspace(0, np.pi / 2, fall)) ** 2
overlap = np.sqrt((window ** 2).sum() / RATE * SHOTS_PER_SECOND)  # how much louder the stream is than the recording
pieces = []
for i in range(PIECES):
    start = int((len(roar) - n) * i / (PIECES - 1))
    pieces.append(level(roar[start:start + n].copy(), loudness=.24 / overlap) * window)
    save(OUT, f"flammpanzer_flame{i + 1}", pieces[-1])
# what a burst of three seconds sounds like
mix, random = np.zeros(4 * RATE), np.random.default_rng(1)
for i in range(3 * SHOTS_PER_SECOND):
    at = int(i * RATE / SHOTS_PER_SECOND)
    mix[at:at + n] += pieces[random.integers(PIECES)]
steps = [np.sqrt((mix[a:a + RATE // 20] ** 2).mean()) for a in range(RATE // 2, 3 * RATE, RATE // 20)]
print("burst: loudness %.3f, from %.3f to %.3f within it, peak %.2f" % (np.mean(steps), min(steps), max(steps), np.abs(mix).max()))
