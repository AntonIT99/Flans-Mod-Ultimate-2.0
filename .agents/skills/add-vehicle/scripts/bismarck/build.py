"""Writes the Java class, skins and icons of the Bismarck into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bismarck/build.py [preview folder]
With a preview folder it writes nothing into the pack and draws the schemes there instead. Set OPENBLAS_NUM_THREADS=1, or the processes block each other.
"""
import sys
from multiprocessing import Pool
from pathlib import Path

import numpy as np
from PIL import Image

from model import TURRETS, at_rest, ship
from paint import H, SCHEME, W, skin
from vehicle_kit import icon, render, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
SUFFIX = {"rheinuebung": "", "baltic": "_baltic", "trials": "_trials"}
DOC = ["Battleship Bismarck in May 1941 at its real size: 16 units are one metre and the waterline lies at y = 0.", "Each of its 40 mounts aims with a seat of its own."]
VIEWS = {"side": (0, -6, 1800, 420, .43, (140, 280, 0)), "bow": (-35, -28, 1500, 900, 1.25, (500, 160, 0)), "stern": (145, -28, 1500, 900, 1.25, (-400, 160, 0)),
         "middle": (0, -4, 1500, 800, 1.7, (350, 300, 0)), "top": (0, -89.9, 1800, 300, .43, (140, 0, 0))}


def capital(name):
    return name[0].upper() + name[1:]


def small(T):
    """255 colours and a transparent one: a third of the file size, without a visible difference on grey paint."""
    im = Image.fromarray(T[..., :3]).quantize(255, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    index = np.asarray(im).copy()
    index[T[..., 3] < 128] = 255
    o = Image.fromarray(index, "P")
    o.putpalette((im.getpalette() + [0] * 768)[:765] + [0, 0, 0])
    return o


def paint_one(name, out=None):
    T = skin(name)
    if out:
        for view, args in VIEWS.items():
            render(at_rest(), T, *args, ss=1).save(out / f"{name}_{view}.png")
        return
    small(T).save(ASSETS / f"textures/skins/wolffgermany_bismarck{SUFFIX[name]}.png", optimize=True, transparency=255)
    icon([p for p in at_rest() if p.mat not in ("wire", "fence")], T).save(ASSETS / f"textures/item/wolffgermany_bismarck{SUFFIX[name]}.png", optimize=True)


def main():
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    if out:
        out.mkdir(parents=True, exist_ok=True)
    else:
        methods = {"bodyModel": "initShip"} | {name + part: f"init{capital(name)}{part}" for name in TURRETS for part in ("Mount", "Gun")}
        write_class(ship, PACK / "java/com/flansmod/client/model/wolffgermany/ModelBismarck.java", "ModelBismarck", "com.flansmod.client.model.wolffgermany", DOC, (W, H), None, methods,
                    turrets={name + "Mount": (f"PassengerGun{n}", pivot, name + "Gun") for n, (name, (_, pivot, _)) in enumerate(TURRETS.items(), 1)})
    with Pool(len(SCHEME)) as pool:
        pool.starmap(paint_one, [(name, out) for name in SCHEME])


if __name__ == "__main__":
    main()
