"""Writes the Java classes, skins, icons and track points of the anti-aircraft tanks on the Panzer IV into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/flakpanzer_iv/build.py [wirbelwind ostwind ostwind2 moebelwagen vierling zerstoerer45] [preview folder]
Names choose some of the vehicles. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import main  # noqa: E402

VEHICLES = {"wirbelwind": ("Wirbelwind", "wirbelwind", "wirbelwind", "Flakpanzer IV Wirbelwind", "Flakpanzer IV Wirbelwind with the 2 cm Flakvierling 38, as built from July 1944", None),
            "ostwind": ("Ostwind", "ostwind", "ostwind", "Flakpanzer IV Ostwind", "Flakpanzer IV Ostwind with the 3.7 cm Flak 43, as built from July 1944", None),
            "ostwind2": ("Ostwind2", "ostwind_ii", "ostwind2", "Flakpanzer IV Ostwind II", "Flakpanzer IV Ostwind II with two 3.7 cm Flak 43, the prototype of early 1945", None),
            "moebelwagen": ("Moebelwagen", "moebelwagen", "moebelwagen", "Flakpanzer IV Moebelwagen", "Flakpanzer IV Moebelwagen with the 3.7 cm Flak 43, as built from March 1944", None),
            "vierling": ("MoebelwagenVierling", "moebelwagen_vierling", "moebelwagen_vierling", "Flakpanzer IV Moebelwagen Flakvierling",
                         "Flakpanzer IV with the 2 cm Flakvierling 38 between folding walls, the prototype of September 1943", None),
            "zerstoerer45": ("Zerstoerer45", "zerstoerer45", "zerstoerer45", "Flakpanzer IV Zerstoerer 45",
                             "Flakpanzer IV with the 3 cm Flakvierling 103/38 in the turret of the Wirbelwind, the project of the winter 1944 to 1945", None)}

if __name__ == "__main__":
    main(VEHICLES, lambda v: (v.path, 1.206, 1.92))
