"""Writes the Java class, skins, icons and track points of the Wespe into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/wespe/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"wespe": ("Wespe", "wespe", "wespe", "Wespe", "Wespe, Sd.Kfz. 124 with the 10.5 cm leFH 18/2, in the production states of 1942 to 1944", None)}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.TR, v.tz, v.pitch))
