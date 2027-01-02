"""Draws one scheme of a vehicle: python preview.py <vehicle module> <scheme> <png> [yaw pitch zoom x y z]. Writes nothing into the pack."""
import os

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import importlib
import sys
import time

from truck_parts import Truck  # noqa: F401, puts the folder of the kit on the path
from vehicle_kit import pack, paint, render, sheet

m = importlib.import_module(sys.argv[1])
parts = m.car.parts()
t0 = time.time()
H = -(-pack(parts, m.W) // 16) * 16
print("packed", round(time.time() - t0))
T = paint(parts, m.W, H, m.painter(sys.argv[2]), sys.argv[2])
scene = m.car.scene(m.links() if hasattr(m, "links") else (), variant=sys.argv[2])
print("painted", round(time.time() - t0), "texture", m.W, H, "boxes", len(scene))
if len(sys.argv) > 4:
    yaw, pitch, zoom, *c = map(float, sys.argv[4:])
    render(scene, T, yaw, pitch, 1300, 900, zoom, m.car.units([c])[0], ss=1).save(sys.argv[3])
else:
    sheet(scene, T, sys.argv[3], c=(0, 8, 0))
