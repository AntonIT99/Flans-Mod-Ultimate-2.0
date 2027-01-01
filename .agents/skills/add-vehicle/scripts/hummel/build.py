"""Writes the Java classes, skins, icons and track points of the Hummel and the Nashorn into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/hummel/build.py [hummel nashorn] [preview folder]
Names choose some of the vehicles. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"hummel": ("Hummel", "hummel", "hummel", "Hummel", "Hummel, Sd.Kfz. 165 with the 15 cm sFH 18/1, in its production stages from 1942 to 1945", None),
            "nashorn": ("Nashorn", "nashorn", "nashorn", "Nashorn", "Nashorn, first called Hornisse, Sd.Kfz. 164 with the 8.8 cm Pak 43/1, as built from 1943 to 1945", "PassengerGun3")}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.path, v.base.TZ, v.base.PITCH))
