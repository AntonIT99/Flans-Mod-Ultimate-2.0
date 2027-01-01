"""Writes the Java classes, skins, icons and track points of the Neubaufahrzeug with both turrets into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/neubaufahrzeug/build.py [k r] [preview folder]
The letters choose the turret of Krupp (k) or Rheinmetall (r). With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import LR, PITCH, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "turretModel": "initTurret", "turretDoorCloseModel": "initClosedHatches", "turretDoorOpenModel": "initOpenHatches",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initTurretMachineGun", "frontTurretModel": "initFrontTurret", "frontTurretGunModel": "initFrontTurretGun",
           "rearTurretModel": "initRearTurret", "rearTurretGunModel": "initRearTurretGun"}
NAMES = {"k": "ModelNeubaufahrzeugKrupp", "r": "ModelNeubaufahrzeugRheinmetall"}
ITEMS = {"k": "neubaufahrzeug", "r": "neubaufahrzeugrheinmetall"}
SKINS = {"k": "neubaufahrzeug", "r": "neubaufahrzeug_rheinmetall"}
FILES = {"k": "Neubaufahrzeug Krupp Turret", "r": "Neubaufahrzeug Rheinmetall Turret"}
DOCS = {"k": ["Neubaufahrzeug with the turret of Krupp, whose 3.7 cm gun lies to the left of the 7.5 cm gun: No. 2 of mild steel and the three tanks that fought in Norway in 1940.",
              "The skin of No. 2 shows the second pair of visors of its small turrets, the other skins leave it transparent."],
        "r": ["Neubaufahrzeug No. 1 of 1934 with the turret of Rheinmetall, whose 3.7 cm gun lies above the 7.5 cm gun.",
              "The skins of the later years leave its frame aerial transparent."]}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def link_points(p):
    def number(v):
        return ("%.2f" % v).rstrip("0").rstrip(".")

    U, G = p.tank.U, p.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in p.TR)


def scene(p, name):
    return p.tank.scene(p.links(), variant=SCHEMES[p.kind][name][0])


def preview(kind, name, out):
    p = vehicle(kind)
    sheet(scene(p, name), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 480), zoom=6.6, c=(-8, 16, 0))


def images(kind, name):
    p, T = vehicle(kind), skin(kind, name)
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{SKINS[kind]}{suffix(kind, name)}.png", optimize=True)
    icon([q for q in scene(p, name) if q.mat != "rod"], T).save(ASSETS / f"textures/item/wolffgermany_{ITEMS[kind]}{suffix(kind, name)}.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in NAMES] or list(NAMES)
    out = next((Path(a) for a in sys.argv[1:] if a not in NAMES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 12)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        p, K = vehicle(kind), NAMES[kind]
        write_class(p.tank, JAVA / f"{K}.java", K, PACKAGE, [*DOCS[kind][:1], "At its real size: 16 units are one metre and the ground lies at y = -10.", *DOCS[kind][1:]],
                    (W, p.height), p.trunnion, METHODS, p.mg, p.links(), turrets={k + "Model": (gun, (x, y, z), k + "GunModel") for k, (x, y, z, gun) in p.small.items()})
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/{FILES[kind]}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(p) + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
