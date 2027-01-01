"""Writes the Java class, skins, icons and track points of Dicker Max into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/dicker_max/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"dicker_max": ("DickerMax", "dicker_max", "dickermax", "Dicker Max", "Dicker Max, the 10.5 cm K 18 on the hull of the Panzer IV, in its states from 1941 to 1943", None)}


def track(v):
    import model
    return v.path, model.early.TZ, model.early.PITCH


if __name__ == "__main__":
    main(VEHICLES, track)
