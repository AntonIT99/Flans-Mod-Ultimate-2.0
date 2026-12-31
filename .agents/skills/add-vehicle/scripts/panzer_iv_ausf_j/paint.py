"""Paint of the Panzer IV Ausf. J: the painter of the Ausf. H with the schemes of June 1944 to spring 1945.

Each scheme belongs to one state of the tank; the parts of the other state stay transparent. Zimmerit ended in September 1944.
"""
import importlib.util
from pathlib import Path

from model import EARLY, LATE, parts  # of this folder; the painter of the H takes its parts and positions from it
from vehicle_kit import paint

spec = importlib.util.spec_from_file_location("panzer_iv_h_paint", Path(__file__).resolve().parents[1] / "panzer_iv_ausf_h/paint.py")
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)
W, H = h.W, h.H

# scheme: as for the Ausf. H
SCHEMES = {
    "late_ambush": (LATE, "123", h.BLACK, h.WHITE, (146, 126, 96), .40, "ambush", False),
    "late_green": (LATE, "712", h.BLACK, h.WHITE, (146, 126, 96), .40, "green", False),
    "late_winter": (LATE, "531", h.RED, h.WHITE, (104, 94, 80), .42, "winter", False),
    "early_yellow": (EARLY, "624", h.BLACK, h.WHITE, (150, 128, 94), .50, "yellow", True),
    "early_patches": (EARLY, "536", h.BLACK, h.WHITE, (146, 126, 96), .40, "patches", True),
}
h.use(SCHEMES)


def skin(name):
    state = SCHEMES[name][0]
    # cast idlers with seven spokes at first, later welded ones with twelve
    return paint(parts, W, H, h.fn(name, SCHEMES, 5.3, 12 if state == LATE else 7), state)
