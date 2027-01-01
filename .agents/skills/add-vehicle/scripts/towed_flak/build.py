"""Writes the Java classes, skins and icons of the towed 2 cm Flak 38 and 8.8 cm Flak 36 into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/towed_flak/build.py [flak38 or flak36] [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead, together with the travelling stance, which the pack does not use.
"""
import os

os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")  # the pool already uses the cores

import sys  # noqa: E402
from functools import partial  # noqa: E402
from multiprocessing import Pool  # noqa: E402
from pathlib import Path  # noqa: E402

from PIL import Image  # noqa: E402

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import paint  # noqa: E402
from model import build  # noqa: E402
from spg_build import ASSETS, JAVA, METHODS, PACKAGE, suffix  # noqa: E402
from vehicle_kit import icon, pack, sheet, write_class  # noqa: E402
from vehicle_kit import paint as draw  # noqa: E402

GUNS = {  # class, skin, item, comment
    "flak38": ("Flak38", "flak38", "flak38", "2 cm Flak 38 on its base on the ground, with and without shield"),
    "flak36": ("Flak36", "flak36", "flak36", "8.8 cm Flak 36 on its cross-shaped carriage on the ground, with and without shield, and with the fuze setter of the Flak 37"),
}
SHEET = {"flak38": dict(zoom=17, c=(4, -2, 0)), "flak36": dict(zoom=8.4, c=(8, 4, 0))}


def preview(out, kind, name, stance):
    v, T = paint.vehicle(kind), None
    if stance == "travelling":
        v = build(kind, stance)
        v.rings = paint.RINGS[kind]
        v.height = -(-pack(v.parts, paint.W) // 16) * 16
        T = draw(v.parts, paint.W, v.height, paint.painter(v, name), name)
    sheet(v.tank.scene((), variant=name), paint.skin(kind, name) if T is None else T, out / f"{kind}_{stance}_{name}.png", size=(900, 620), **SHEET[kind])


def images(kind, name):
    v, T, end = paint.vehicle(kind), paint.skin(kind, name), suffix(paint.SCHEMES[kind], name)
    _, skin, item, _ = GUNS[kind]
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{skin}{end}.png", optimize=True)
    icon(paint.icon_parts(v, v.tank.scene((), variant=name)), T).save(ASSETS / f"textures/item/wolffgermany_{item}{end}.png", optimize=True)


if __name__ == "__main__":
    kinds = [a for a in sys.argv[1:] if a in GUNS] or list(GUNS)
    folder = next((Path(a) for a in sys.argv[1:] if a not in GUNS), None)
    jobs = [(kind, name) for kind in kinds for name in paint.SCHEMES[kind]]
    with Pool(min(len(jobs) + len(kinds), 6)) as pool:
        if folder:
            folder.mkdir(parents=True, exist_ok=True)
            pool.starmap(partial(preview, folder), [(*j, "firing") for j in jobs] + [(k, "yellow", "travelling") for k in kinds], 1)
        else:
            pool.starmap(images, jobs, 1)
            for kind in kinds:
                name, _, _, comment = GUNS[kind]
                v = paint.vehicle(kind)
                write_class(v.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, [f"{comment}, at its real size: 16 units are one metre and the ground lies at y = -10."],
                            (paint.W, v.height), v.trunnion, {k: m for k, m in METHODS.items() if v.tank.sections.get(k)},
                            suppress=("java:S9133", "Coordinates, not approximations of constants"))
