"""Cuts the sounds of the guns that came with the Bf 110: MG 15, MG 81, BK 3,7 and MK 101. Its engines and the other guns come from bf_109/sounds.py.

usage: python .agents/skills/add-vehicle/scripts/bf_110/sounds.py main|il2|fh2 <folder with the recordings> <output folder>

main: War Thunder's events rendered offline at 6 m and 400 m. It has no MK 101, whose sound is that of the MK 103 with the same calibre, a little lower for the longer barrel.
il2: the MK 101 of IL-2 Great Battles, only for local use as long as nobody allowed to publish it.
fh2: Forgotten Hope 2 has no MK 101.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from plane_sounds import gun, last_shot, pitch  # noqa: E402
from sound_kit import load, muffle  # noqa: E402

SET, SOURCE, OUT = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])


def source(name):
    return load(SOURCE / f"{name}.wav")


if SET == "main":
    for name, event, ticks, factor in (("maschinengewehr15", "mg15", 8, 1.), ("maschinengewehr81", "mg81", 7, 1.), ("bordkanone37", "bk37", 26, 1.), ("maschinenkanone101", "mk_103", 20, .93)):
        gun(OUT, name, pitch(source(f"g1_{event}_near"), factor), pitch(source(f"g1_{event}_far"), factor), ticks)
elif SET == "il2":
    shot = last_shot(source("MK101"), 260)
    gun(OUT, "maschinenkanone101", shot, muffle(shot, 700), 20)
else:
    for name, event, rate, ticks in (("maschinengewehr15", "mg34", 900, 8), ("maschinengewehr81", "MG81z_fire", 1600, 7)):  # its MG 15 sounds like its MG 34
        gun(OUT, name, last_shot(source(event + "_1p"), rate), muffle(last_shot(source(event + "_3p"), rate), 700), ticks)
    gun(OUT, "bordkanone37", source("40mm_fire_1p"), muffle(source("40mm_fire_3p"), 700), 26)
