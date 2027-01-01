"""Writes the Java class, skins, icons and track points of the Panzerjäger I into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/panzerjaeger_i/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"panzerjaeger1": ("PanzerjaegerI", "panzerjaeger_i", "panzerjaeger_i", "Panzerjaeger I", "Panzerjäger I with the 4.7 cm Pak(t), in the two production series of 1940 and 1941", None)}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.TR, v.tz, v.pitch))
