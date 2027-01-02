"""Writes the Java classes, skins, icons and item models of the Bf 110 and its attachments into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_110/build.py [c4 g2 ...] [preview folder]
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

from model import FAMILIES
from paint import SCHEMES, W, family_of, plane, skin, state_of
from plane_kit import write_plane, write_plane_attachment
from vehicle_kit import icon, sheet

PACK = Path("src/wolffgermanypack")
ASSETS = PACK / "resources/assets/flansmod"
ENCRYPTED = PACK / "resources/encrypted/assets/flansmod"
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
PACKAGE = "com.flansmod.client.model.wolffgermany"
MODELS = {"jumo": "Bf110B", "db601": "Bf110C", "late": "Bf110F"}
COVERS = {"jumo": "Bf 110 B", "db601": "Bf 110 C to E", "late": "Bf 110 F and G"}
ZERSTOERER = ("g2", "g2r3")
# attachment of the model -> class suffix, icon and the variants that carried it
ATTACHMENTS = {
    "bombrack": ("BombRacks", "etc500", ("c4b", "c7", "d2", "d3", "e1", "e2", "f1", "f2", *ZERSTOERER)),
    "bellytank": ("BellyTank", "bellytank", ("d0", "d1")),
    "bellyguns": ("BellyGuns", "bellyguns", ("f4", *ZERSTOERER, "g4")),
    "bk37": ("BK37", "bk37", ZERSTOERER),
    "wingracks": ("WingRacks", "etc50", ("e1", "e2", "f1", "f2", *ZERSTOERER)),
    "wingtanks": ("WingTanks", "wingtanks", ("d2", "d3", "e1", "e2", "e3", "f3", "f4", *ZERSTOERER, "g3", "g4")),
    "largetanks": ("LargeWingTanks", "largetanks", ("d1", "d2", "d3", "d4")),
    "rocketTubes": ("RocketTubes", "wgr21", ZERSTOERER),
    "radar": ("Radar", "fug202", ("f4", "g4")),
    "radar220": ("Radar220", "fug220", ("g4",)),
    "upwardguns": ("UpwardGuns", "upwardguns", ("f4", "g4")),
    "dustfilter": ("DustFilter", "dustfilter", ("e1", "e2", "e3", "f1", "f2", "f3")),
}


def suffix(kind, name):
    """The first scheme is the default skin."""
    return "" if name == next(iter(SCHEMES[kind])) else "_" + name


def preview(kind, name, out):
    m, _ = plane(family_of(kind))
    sheet(m.scene(variant=state_of(kind, name)), skin(kind, name), out / f"{kind}_{name}.png", size=(700, 450), zoom=2.6, c=(-32, 4, 0))


def images(kind, name):
    (m, _), T = plane(family_of(kind)), skin(kind, name)
    file = f"textures/skins/wolffgermany_bf_110_{kind}{suffix(kind, name)}.png"
    Image.fromarray(T).save(ASSETS / file, optimize=True)
    S = skin(kind, name, True)
    if (S != T).any():
        (ENCRYPTED / file).parent.mkdir(parents=True, exist_ok=True)
        Image.fromarray(S).save(ENCRYPTED / file, optimize=True)
    icon([q for q in m.scene(variant=state_of(kind, name)) if q.mat != "wire"], T).save(ASSETS / f"textures/item/wolffgermany_bf110{kind}{suffix(kind, name)}.png", optimize=True)


def attachment_icon(name):
    """One of each pair, seen from the side and a little from the front and above."""
    m, _ = plane("late")
    parts = [p for k in m.attachments[name] for p in m.sections[k]]
    if name in ("wingtanks", "largetanks", "dustfilter"):
        parts = [p for p in parts if p.P[:, 2].mean() > 0]
    elif name in ("wingracks", "rocketTubes"):  # one of the four
        parts = [p for p in parts if 0 < p.P[:, 2].mean() < 4.65 * 16]
    icon(parts, skin("g2", "grey"), yaw=25, pitch=18, fill={"upwardguns": 24, "radar": 50, "radar220": 47}.get(name, 54)).save(ASSETS / f"textures/item/wolffgermany_bf110{ATTACHMENTS[name][1]}.png", optimize=True)


def item_model(name, others=()):
    o = {"parent": "minecraft:item/generated", "textures": {"layer0": f"flansmod:item/{name}"}}
    if others:
        o["overrides"] = [{"predicate": {"flansmod:paintjob": i}, "model": f"flansmod:item/{other}"} for i, other in enumerate(others, 1)]
    (ASSETS / f"models/item/{name}.json").write_text(json.dumps(o, indent=2) + "\n", encoding="utf8", newline="\n")


def classes(family):
    m, height = plane(family)
    suppress = f"{COVERS[family]} at its real size: 16 units are one metre, the axis of the fuselage lies at y = 0."
    write_plane(m, JAVA / f"Model{MODELS[family]}.java", f"Model{MODELS[family]}", PACKAGE, [suppress, "The skins leave out the parts that a variant did not have. The gunner's weapon aims backwards at rest."], (W, height))
    for name, (title, _, kinds) in ATTACHMENTS.items():
        if set(kinds) & set(FAMILIES[family]):
            write_plane_attachment(m, name, JAVA / f"Model{MODELS[family]}{title}.java", f"Model{MODELS[family]}{title}", PACKAGE, [f"{title} of the {COVERS[family]}, in the frame and the skin of the plane."],
                                   (W, height))


def main():
    kinds = [a for a in sys.argv[1:] if a in SCHEMES] or list(SCHEMES)
    out = next((Path(a) for a in sys.argv[1:] if a not in SCHEMES), None)
    jobs = [(kind, name) for kind in kinds for name in SCHEMES[kind]]
    with Pool(min(len(jobs), 4)) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            pool.starmap(preview, [(*job, out) for job in jobs], 1)
            return
        work = [pool.starmap_async(images, jobs, 1), pool.map_async(classes, sorted({family_of(k) for k in kinds}), 1), pool.map_async(attachment_icon, ATTACHMENTS, 1)]
        for w in work:
            w.get()
    for kind in kinds:
        names = [f"wolffgermany_bf110{kind}{suffix(kind, name)}" for name in SCHEMES[kind]]
        item_model(names[0], names[1:])
        for name in names[1:]:
            item_model(name)


if __name__ == "__main__":
    main()
