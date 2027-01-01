"""Writes the Java classes, skins, icons and track points of the three versions of the Marder III into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/marder_iii/build.py [139 h m] [preview folder]
Names choose some of the versions. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"139": ("Marder3", "marder_iii", "marder3", "Marder III Sd Kfz 139", "Marder III, Sd.Kfz. 139 with the 7.62 cm Pak 36(r), as built in the summer of 1942", None),
            "h": ("Marder3H", "marder_iii_ausf_h", "marder3h", "Marder III Ausf H", "Marder III Ausf. H, Sd.Kfz. 138 with the 7.5 cm Pak 40/3, as built in early 1943", None),
            "m": ("Marder3M", "marder_iii_ausf_m", "marder3m", "Marder III Ausf M", "Marder III Ausf. M, Sd.Kfz. 138 with the 7.5 cm Pak 40/3, as built in late 1943", "PassengerGun3")}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.path, .924, 1.664))
