"""Writes the Java classes, skins, icons and track points of the Jagdtiger with both running gears and both guns into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/jagdtiger/build.py [h p 8] [preview folder]
The letters choose the running gear of Henschel (h) or Porsche (p), or the version with the 8.8 cm gun (8). With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import GUARDS, LR, PITCH, TR, TZ
from paint import SCHEMES, W, skin, vehicle
from vehicle_kit import icon, sheet, write_attachment, write_class

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
METHODS = {"bodyModel": "initHull", "bodyDoorCloseModel": "initClosedHatches", "bodyDoorOpenModel": "initOpenHatches", "turretModel": "initGunSight",
           "barrelModel": "initMantlet", "animBarrelModel": "initGun", "leftTrackWheelModels": "initLeftWheels", "rightTrackWheelModels": "initRightWheels",
           "fancyTrackModel": "initTrackLink", "gunModel": "initBowGun"}
# class, definition, skin, icon and what the class shows
VERSIONS = {
    "h": ("JagdtigerHenschel", "Jagdtiger", "jagdtiger", "jagdtiger", "Jagdtiger with the running gear of Henschel, as built in September 1944 and from December 1944"),
    "p": ("JagdtigerPorsche", "Jagdtiger Porsche", "jagdtiger_porsche", "jagdtigerporsche", "Jagdtiger with the running gear of Porsche, as built in early 1944 and in August 1944"),
    "8": ("Jagdtiger88", "Jagdtiger 88", "jagdtiger88", "jagdtiger88", "Jagdtiger with the 8.8 cm Pak 43/3, four of April 1945"),
}


def first(kind):
    """The first scheme is the default skin."""
    return next(iter(SCHEMES[kind]))


def suffix(kind, name):
    return "" if name == first(kind) else "_" + name


def link_points(v):
    def number(value):
        return ("%.2f" % value).rstrip("0").rstrip(".")

    U, G = v.tank.U, v.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR[v.kind])


def scene(v, name, guards=True):
    return v.tank.scene(v.links(), variant=SCHEMES[v.kind][name][0], attached=[GUARDS] if guards else [])


def preview(kind, name, out):
    v = vehicle(kind)
    sheet(scene(v, name), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 450), zoom=5.6)


def images(kind, name):
    v, T = vehicle(kind), skin(kind, name)
    _, _, texture, item, _ = VERSIONS[kind]
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{texture}{suffix(kind, name)}.png", optimize=True)
    for guards in (True, False):
        parts = [q for q in scene(v, name, guards) if q.mat != "rod"]
        icon(parts, T).save(ASSETS / f"textures/item/wolffgermany_{item}{suffix(kind, name)}{'' if guards else '_bare'}.png", optimize=True)
    if kind == "h" and name == first(kind):  # two of the sheets: the whole row would be a thin line
        icon([q for q in v.tank.sections["rightGuards"] if getattr(q, "plate", 0) in (1, 2)], T, fill=56).save(ASSETS / "textures/item/wolffgermany_jagdtigerguards.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in VERSIONS] or list(VERSIONS)
    out = next((Path(a) for a in sys.argv[1:] if a not in VERSIONS), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 9)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        v = vehicle(kind)
        name, file, _, _, shows = VERSIONS[kind]
        doc = [f"{shows}, at its real size:", "16 units are one metre and the ground lies at y = -10. Each skin leaves the parts of the other state transparent." if kind != "8" else "16 units are one metre and the ground lies at y = -10.",
               f"The gun sits in the casemate: only the sight and the mantlet turn with it. The side guards are an attachment, see Model{name}Guards."]
        mount = dict(mount=("RoofGun", (v.aa[0], 0, v.aa[2]))) if v.aa is not None else {}
        methods = {**METHODS, "mountModel": "initAntiAircraftMount"} if mount else METHODS
        write_class(v.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, doc, (W, v.height), v.trunnion, methods, v.mg, v.links(),
                    suppress=("java:S9133", "Coordinates, not approximations of constants"), **mount)
        write_attachment(v.tank, GUARDS, JAVA / f"Model{name}Guards.java", f"Model{name}Guards", PACKAGE,
                         ["Side guards of the Jagdtiger, thin sheets above the tracks. They use the skin of the vehicle."], (W, v.height))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/{file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(v) + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
