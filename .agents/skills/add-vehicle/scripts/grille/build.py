"""Writes the Java classes, skins, icons and track points of both versions of the Grille into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/grille/build.py [h k] [preview folder]
Names choose one of the versions. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"h": ("GrilleH", "grille_ausf_h", "grilleh", "Grille Ausf H", "Grille, 15 cm sIG 33/1 on the Panzer 38(t) Ausf. H, Sd.Kfz. 138/1, as built in spring 1943", None),
            "k": ("GrilleK", "grille_ausf_k", "grillek", "Grille Ausf K", "Grille Ausf. K, 15 cm sIG 33/2 on the Geschuetzwagen 38 M, Sd.Kfz. 138/1, as built in 1944", None)}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.path, .924, 1.664))
