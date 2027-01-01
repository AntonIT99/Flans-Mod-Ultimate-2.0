"""Writes the Java class, skins, icons and track points of the Flakpanzer 38(t) into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/flakpanzer_38t/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"flakpanzer38t": ("Flakpanzer38t", "flakpanzer_38t", "flakpanzer38t", "Flakpanzer 38t", "Flakpanzer 38(t) with the 2 cm Flak 38; the doors are the folding upper walls", None)}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.path, .924, 1.664))
