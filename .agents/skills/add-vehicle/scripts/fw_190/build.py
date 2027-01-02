"""Writes the Java classes, skins, icons and item models of the Fw 190 and its attachments into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/fw_190/build.py [a4 d9 ...] [preview folder]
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
MODELS = {"short": "Fw190A", "long": "Fw190A5", "dora": "Fw190D"}
COVERS = {"short": "Fw 190 A-1 to A-4, F-1 and G-1", "long": "Fw 190 A-5 to A-9, F-2 to F-9 and G-2 to G-8", "dora": "Fw 190 D"}
BOMBERS = ("f1", "f2", "f3", "f8", "f9", "g1", "g2", "g3", "g8")
FIGHTERS = ("a4", "a5", "a6", "a7", "a8", "a8r2", "a9", "d9", "d11", "d13")
# attachment of the model -> class suffix, icon and the variants that carried it
ATTACHMENTS = {
    "bombrack": ("BombRack", "etc501", FIGHTERS + BOMBERS),
    "bombrack50": ("BombRack50", "er4", BOMBERS),
    "droptank": ("DropTank", "droptank", FIGHTERS + BOMBERS),
    "wingracks": ("WingRacks", "etc50", ("f3", "f8", "f9", "d9")),
    "wingbombs": ("WingBombRacks", "etc503", ("g1", "g2", "g3", "g8")),
    "wingtanks": ("WingTanks", "wingtanks", ("g1", "g2", "g3", "g8")),
    "mk103pods": ("GunPods", "mk103", ("f3", "f8")),
    "rocketTubes": ("RocketTubes", "wgr21", ("a4", "a5", "a6", "a7", "a8")),
    "rockets": ("RocketRails", "panzerblitz", ("f8", "f9")),
    "dustfilter": ("DustFilter", "dustfilter", ("a4", "a5", "f1", "f2", "f3", "g2", "g3")),
    "armour": ("ArmourKit", "armour", ("a6", "a7", "a8", "a8r2", "a9")),
}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def preview(kind, name, out):
    m, _ = plane(family_of(kind))
    sheet(m.scene(variant=state_of(kind, name)), skin(kind, name), out / f"{kind}_{name}.png", size=(700, 450), zoom=4.1, c=(-22, 0, 0))


def images(kind, name):
    (m, _), T = plane(family_of(kind)), skin(kind, name)
    file = f"textures/skins/wolffgermany_fw_190_{kind}{suffix(kind, name)}.png"
    Image.fromarray(T).save(ASSETS / file, optimize=True)
    S = skin(kind, name, True)
    if (S != T).any():
        (ENCRYPTED / file).parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(S).save(ENCRYPTED / file, optimize=True)
    icon([q for q in m.scene(variant=state_of(kind, name)) if q.mat != "wire"], T).save(ASSETS / f"textures/item/wolffgermany_fw190{kind}{suffix(kind, name)}.png", optimize=True)


def attachment_icon(name):
    """One of each pair, seen from the side and a little from the front and above."""
    m, _ = plane("long")
    parts = [p for k in m.attachments[name] for p in m.sections[k]]
    if name in ("mk103pods", "rocketTubes", "rockets", "wingbombs", "wingtanks", "dustfilter", "armour"):
        parts = [p for p in parts if p.P[:, 2].mean() > 0]
    elif name == "wingracks":  # one of the four
        parts = [p for p in parts if 0 < p.P[:, 2].mean() < 2.55 * 16]
    icon(parts, skin("a8", "grey"), yaw=25, pitch=18, fill=54).save(ASSETS / f"textures/item/wolffgermany_fw190{ATTACHMENTS[name][1]}.png", optimize=True)


def item_model(name, others=()):
    o = {"parent": "minecraft:item/generated", "textures": {"layer0": f"flansmod:item/{name}"}}
    if others:
        o["overrides"] = [{"predicate": {"flansmod:paintjob": i}, "model": f"flansmod:item/{other}"} for i, other in enumerate(others, 1)]
    (ASSETS / f"models/item/{name}.json").write_text(json.dumps(o, indent=2) + "\n", encoding="utf8", newline="\n")


def classes(family):
    m, height = plane(family)
    suppress = f"{COVERS[family]} at its real size: 16 units are one metre, the axis of the fuselage lies at y = 0."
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
        names = [f"wolffgermany_fw190{kind}{suffix(kind, name)}" for name in SCHEMES[kind]]
        item_model(names[0], names[1:])
        for name in names[1:]:
            item_model(name)


if __name__ == "__main__":
    main()
