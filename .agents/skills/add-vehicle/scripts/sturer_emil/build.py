"""Writes the Java class, skins, icons and track points of Sturer Emil into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/sturer_emil/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"sturer_emil": ("SturerEmil", "sturer_emil", "stureremil", "Sturer Emil", "Sturer Emil, the 12.8 cm K 40 on the lengthened hull of the VK 30.01 (H), as built in March 1942", None)}


def track(v):
    import model
    return v.path, model.TZ, model.PITCH


if __name__ == "__main__":
    main(VEHICLES, track)
