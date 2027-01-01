"""Writes the Java classes, skins, icons and track points of both versions of the Marder II into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/marder_ii/build.py [131 132] [preview folder]
Numbers choose one of the versions. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"131": ("Marder2", "marder_ii", "marder2", "Marder II Sd Kfz 131", "Marder II, Sd.Kfz. 131 with the 7.5 cm Pak 40/2, as built in early 1943", "PassengerGun1"),
            "132": ("Marder2D", "marder_ii_sdkfz_132", "marder2d", "Marder II Sd Kfz 132", "Marder II, Sd.Kfz. 132 with the 7.62 cm Pak 36(r), as built in May 1942", "PassengerGun2")}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.TR, v.tz, v.pitch))
