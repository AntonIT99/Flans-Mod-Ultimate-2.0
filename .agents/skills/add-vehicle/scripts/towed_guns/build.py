"""Writes the Java classes, skins and icons of the towed guns into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/towed_guns/build.py [pak40|lefh18] [preview folder]
With a preview folder it writes nothing into the pack and draws all schemes there instead, the first of each gun also with closed trails.
"""
import sys
from functools import partial
from multiprocessing import Pool
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from spg_build import JAVA, METHODS, PACKAGE, images  # noqa: E402

# class, skin, item, comment of the class
GUNS = {"pak40": ("Pak40", "pak40", "pak40", "Towed 7.5 cm Pak 40 with the wheels of 1943"),
        "lefh18": ("LeFH18", "lefh18", "lefh18", "Towed 10.5 cm leFH 18, with and without the muzzle brake of the leFH 18 M")}


def preview(out, kind, name, stance):
    import paint
    from vehicle_kit import sheet
    v = paint.vehicle(kind)
    end = "" if stance == paint.carriages.FIRING else "_" + stance
    sheet(v.tank.scene(variant=paint.SCHEMES[kind][name][0], travelling=stance == paint.carriages.TRAVELLING), paint.skin(kind, name), out / f"{kind}_{name}{end}.png", size=(900, 560), zoom=8., c=(-8, 2, 0))


def main():
    import paint
    from vehicle_kit import write_class
    kinds = [a for a in sys.argv[1:] if a in GUNS] or list(GUNS)
    out = next((Path(a) for a in sys.argv[1:] if a not in GUNS), None)
    with Pool(6) as pool:
        if out:
            out.mkdir(parents=True, exist_ok=True)
            jobs = [(kind, name, paint.carriages.FIRING) for kind in kinds for name in paint.SCHEMES[kind]]
            pool.starmap(partial(preview, out), jobs + [(kind, next(iter(paint.SCHEMES[kind])), paint.carriages.TRAVELLING) for kind in kinds], 1)
            return
        pool.starmap(partial(images, GUNS), [(kind, name) for kind in kinds for name in paint.SCHEMES[kind]], 1)
    for kind in kinds:
        name, _, _, comment = GUNS[kind]
        v = paint.vehicle(kind)
        methods = {k: m for k, m in METHODS.items() if v.tank.sections.get(k)} | {k: "init" + k[0].upper() + k[1:-len("BackWheelModel")] + "Wheel" for k in paint.carriages.WHEELS.values()}
        write_class(v.tank, JAVA / f"Model{name}.java", f"Model{name}", PACKAGE, [f"{comment}, at its real size: 16 units are one metre and the ground lies at y = -10."], (paint.W, v.height),
                    v.trunnion, methods, suppress=("java:S9133", "Coordinates, not approximations of constants"))


if __name__ == "__main__":
    main()
