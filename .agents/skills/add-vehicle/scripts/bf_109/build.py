"""Writes the Java classes, skins, icons and item models of the Bf 109 and its attachments into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_109/build.py [e4 g6 ...] [preview folder]
Names of variants choose some of them. With a preview folder it writes nothing into the pack and draws the schemes there instead.
definitions.py writes the definitions.
"""
import os

# one thread per process: the pool already uses the cores, more threads make it several times slower
os.environ.setdefault("OPENBLAS_NUM_THREADS", "1")

import json
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image

from paint import FAMILIES, SCHEMES, W, family_of, plane, skin, state_of
from plane_kit import write_plane, write_plane_attachment
from vehicle_kit import icon, sheet

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
ENCRYPTED = PACK / "resources/encrypted/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
MODELS = {"jumo": "Bf109A", "emil": "Bf109E", "fritz": "Bf109F", "gustav": "Bf109G", "late": "Bf109G10", "trainer": "Bf109G12", "high": "Bf109H", "kurfuerst": "Bf109K"}
COVERS = {"jumo": "Bf 109 A to D with the Jumo 210", "emil": "Bf 109 E", "fritz": "Bf 109 F and G-1 to G-4", "gustav": "Bf 109 G-5 to G-8 and G-14", "late": "Bf 109 G-10 and the versions with the DB 605 AS",
          "trainer": "Bf 109 G-12", "high": "Bf 109 H-1", "kurfuerst": "Bf 109 K-4"}
# attachment of the model -> class suffix, icon and the variants that carried it
ATTACHMENTS = {
    "bombrack": ("BombRack", "etc500", ("e1", "e4", "e7", "f2", "f4", "g2", "g4", "g5", "g6", "g6u4", "g10", "g10u4", "g14", "g14u4", "g14as", "k4")),
    "bombrack50": ("BombRack50", "etc50", ("e1", "e4", "e7", "f4", "g2", "g4", "g6", "g6u4", "g14", "g14u4")),
    "droptank": ("DropTank", "droptank", ("e7", "e8", "e9", "f3", "f4", "f5", "f6", "g1", "g2", "g3", "g4", "g5", "g6", "g6u4", "g6as", "g8", "g10", "g10u4", "g12", "g14", "g14u4", "g14as", "h1", "k4")),
    "gunpods": ("GunPods", "gunpods", ("f4", "g1", "g2", "g4", "g5", "g6", "g6u4", "g10", "g10u4", "g14", "g14u4", "g14as", "k4")),
    "rocketTubes": ("RocketTubes", "wgr21", ("g4", "g5", "g6", "g6u4")),
    "dustfilter": ("DustFilter", "dustfilter", ("e4", "e7", "f2", "f4", "g2", "g4", "g6")),
}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def preview(kind, name, out):
    m, _ = plane(family_of(kind))
    sheet(m.scene(variant=state_of(kind, name)), skin(kind, name), out / f"{kind}_{name}.png", size=(700, 450), zoom=4.3, c=(-20, 0, 0))


def images(kind, name):
    (m, _), T = plane(family_of(kind)), skin(kind, name)
    file = f"textures/skins/wolffgermany_bf_109_{kind}{suffix(kind, name)}.png"
    Image.fromarray(T).save(ASSETS / file, optimize=True)
    S = skin(kind, name, True)
    if (S != T).any():
        (ENCRYPTED / file).parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(S).save(ENCRYPTED / file, optimize=True)
    icon([q for q in m.scene(variant=state_of(kind, name)) if q.mat != "wire"], T).save(ASSETS / f"textures/item/wolffgermany_bf109{kind}{suffix(kind, name)}.png", optimize=True)


def attachment_icon(name):
    """One of each pair, seen from the side and a little from the front and above."""
    m, _ = plane("fritz")
    parts = [p for k in m.attachments[name] for p in m.sections[k]]
    if name in ("gunpods", "rocketTubes"):
        parts = [p for p in parts if p.P[:, 2].mean() > 0]
    icon(parts, skin("f4", "grey"), yaw=25, pitch=18, fill=54).save(ASSETS / f"textures/item/wolffgermany_bf109{ATTACHMENTS[name][1]}.png", optimize=True)


def item_model(name, others=()):
    o = {"parent": "minecraft:item/generated", "textures": {"layer0": f"flansmod:item/{name}"}}
    if others:
        o["overrides"] = [{"predicate": {"flansmod:paintjob": i}, "model": f"flansmod:item/{other}"} for i, other in enumerate(others, 1)]
    (ASSETS / f"models/item/{name}.json").write_text(json.dumps(o, indent=2) + "\n", encoding="utf8", newline="\n")


def classes(family):
    m, height = plane(family)
    suppress = f"{COVERS[family]} at its real size: 16 units are one metre, the thrust line lies at y = 0."
    write_plane(m, JAVA / f"Model{MODELS[family]}.java", f"Model{MODELS[family]}", PACKAGE, [suppress, "The skins leave out the parts that a variant did not have."], (W, height))
    for name, (title, _, kinds) in ATTACHMENTS.items():
        if set(kinds) & set(FAMILIES[family]):
            write_plane_attachment(m, name, JAVA / f"Model{MODELS[family]}{title}.java", f"Model{MODELS[family]}{title}", PACKAGE, [f"{title} of the {COVERS[family]}, in the frame and the skin of the plane."],
                                   (W, height))


def main():
    kinds = [a for a in sys.argv[1:] if a in SCHEMES] or list(SCHEMES)
    out = next((Path(a) for a in sys.argv[1:] if a not in SCHEMES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 14)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        work = [pool.starmap_async(images, jobs, 1), pool.map_async(classes, sorted({family_of(k) for k in kinds}), 1), pool.map_async(attachment_icon, ATTACHMENTS, 1)]
        for w in work:
            w.get()
    for kind in kinds:
        names = [f"wolffgermany_bf109{kind}{suffix(kind, name)}" for name in SCHEMES[kind]]
        item_model(names[0], names[1:])
        for name in names[1:]:
            item_model(name)


if __name__ == "__main__":
    main()
