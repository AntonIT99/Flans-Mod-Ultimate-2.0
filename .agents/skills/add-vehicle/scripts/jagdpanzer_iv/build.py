"""Writes the Java classes, skins, icons and track points of the Jagdpanzer IV and the Panzer IV/70 into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/jagdpanzer_iv/build.py [l48_60 l48_80 l70_v l70_a] [preview folder]
Names choose some of the versions. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import re
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from model import LR, MESH, PITCH, PLATES, TR, TZ, ZERO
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
    "l48_60": ("Jagdpanzer4Early", "Jagdpanzer IV L48 Early", "jagdpanzer_iv_l48_early", "jagdpanzer4early",
               "Jagdpanzer IV with 60 mm front armour: the 0-series of late 1943, the tank of January 1944 and that of April 1944"),
    "l48_80": ("Jagdpanzer4Late", "Jagdpanzer IV L48 Late", "jagdpanzer_iv_l48_late", "jagdpanzer4late",
               "Jagdpanzer IV with 80 mm front armour, as built in June 1944 and in October 1944"),
    "l70_v": ("Panzer4L70V", "Panzer IV 70 V", "panzer_iv_70_v", "panzer4l70v", "Panzer IV/70 (V) as built in August 1944 and in December 1944"),
    "l70_a": ("Panzer4L70A", "Panzer IV 70 A", "panzer_iv_70_a", "panzer4l70a", "Panzer IV/70 (A) as built in October 1944 and in January 1945"),
}


def first(kind):
    """The first scheme is the default skin."""
    return next(iter(SCHEMES[kind]))


def suffix(kind, name):
    return "" if name == first(kind) else "_" + name


def skirts(kind):
    return MESH if kind == "l70_a" else PLATES


def link_points(v):
    def number(value):
        return ("%.2f" % value).rstrip("0").rstrip(".")

    U, G = v.tank.U, v.tank.G
    return "\n".join(f"{side}LinkPoint [{number(x * U)},{number(y * U + G)},{number(s * TZ * U)}]" for side, s in zip(("Left", "Right"), LR) for x, y in TR)


def scene(v, name, attached=True):
    state = SCHEMES[v.kind][name][0]
    return v.tank.scene(v.links(), variant=state, attached=[skirts(v.kind)] if attached else [])


def preview(kind, name, out):
    v = vehicle(kind)
    sheet(scene(v, name, SCHEMES[kind][name][0] != ZERO), skin(kind, name), out / f"{kind}_{name}.png", size=(900, 450), zoom=5.6)


def images(kind, name):
    v, T = vehicle(kind), skin(kind, name)
    _, _, texture, item, _ = VERSIONS[kind]
    Image.fromarray(T).save(ASSETS / f"textures/skins/wolffgermany_{texture}{suffix(kind, name)}.png", optimize=True)
    for attached in (True, False):
        parts = [p for p in scene(v, name, attached) if p.mat != "rod"]
        icon(parts, T).save(ASSETS / f"textures/item/wolffgermany_{item}{suffix(kind, name)}{'' if attached else '_bare'}.png", optimize=True)
    if kind == "l48_80" and name == first(kind):  # two of the plates: the whole row would be a thin line
        plates = [p for p in v.tank.sections["rightPlates"] if getattr(p, "plate", 0) in (1, 2)]
        icon(plates, T, fill=56).save(ASSETS / "textures/item/wolffgermany_jagdpanzer4skirts.png", optimize=True)


def main():
    kinds = [a for a in sys.argv[1:] if a in VERSIONS] or list(VERSIONS)
    out = next((Path(a) for a in sys.argv[1:] if a not in VERSIONS), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 10)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        pool.starmap(images, jobs, 1)
    for kind in kinds:
        v = vehicle(kind)
        name, file, _, _, shows = VERSIONS[kind]
        doc = [f"{shows}, at its real size:", "16 units are one metre and the ground lies at y = -10. Each skin leaves the parts of the other states transparent.",
               f"The gun sits in the hull: only the sight and the mantlet turn with it. The skirts are an attachment, see Model{name}{'Mesh' if kind == 'l70_a' else ''}Skirts."]
        write_class(v.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, doc, (W, v.height), v.trunnion, METHODS, v.mg, v.links(),
                    suppress=("java:S9133", "Coordinates, not approximations of constants"))
        mesh = kind == "l70_a"
        write_attachment(v.tank, skirts(kind), JAVA / f"Model{name}{'Mesh' if mesh else ''}Skirts.java", f"Model{name}{'Mesh' if mesh else ''}Skirts", PACKAGE,
                         [f"{'Skirts of wire mesh in frames' if mesh else 'Armour skirts, 5 mm plates on a rail,'} for the vehicle of Model{name}. They use its skin."], (W, v.height))
        definition = PACK / f"resources/flans_content/wolffgermany/definitions/vehicles/{file}.txt"
        text = definition.read_bytes().decode("utf8")
        text = re.sub(r"(?:(?:Left|Right)LinkPoint \[[^\n]*\n)+", lambda _: link_points(v) + "\n", text, count=1)
        assert "TrackLinkLength %g" % PITCH in text
        definition.write_bytes(text.encode("utf8"))


if __name__ == "__main__":
    main()
