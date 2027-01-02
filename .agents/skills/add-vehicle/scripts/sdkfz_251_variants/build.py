"""Writes the Java classes, skins, icons and track points of the Sd.Kfz. 251 Ausf. D with heavy weapons into the Germany pack.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/sdkfz_251_variants/build.py [kinds] [preview folder]
Kinds are 2, 9, 10, 16, 17, 21 and 22. With a preview folder it writes nothing into the pack and draws all schemes there instead.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import spg_build

MORE = {"steeringWheelModel": "initSteeringWheel", "leftFrontWheelModel": "initLeftFrontWheel", "rightFrontWheelModel": "initRightFrontWheel", "frontMountModel": "initFrontMount",
        "rearMountModel": "initRearMount", "flameLeftModel": "initLeftFlameMount", "flameLeftGunModel": "initLeftFlameGun", "flameRightModel": "initRightFlameMount",
        "flameRightGunModel": "initRightFlameGun"}
spg_build.METHODS.update({**MORE, "bodyDoorCloseModel": "initClosedDoors", "bodyDoorOpenModel": "initOpenDoors"})
WEAPONS = {"2": "8 cm Granatwerfer 34", "9": "7.5 cm K 51", "10": "3.7 cm Pak 36", "16": "two flame guns", "17": "2 cm KwK 38 on its floating mount",
           "21": "three MG 151", "22": "7.5 cm Pak 40"}
# kind -> class, skin, item, definition, comment of the class; the mounts of the machine guns come from the model
VEHICLES = {k: (f"SdKfz251{k}D", f"sdkfz_251_{k}_ausf_d", f"sdkfz251_{k}", f"SdKfz 251-{k} Ausf D", f"Sd.Kfz. 251/{k} Ausf. D with the {w}", None) for k, w in WEAPONS.items()}


def track(v):
    from model import base
    return base.TR, base.TZ, base.PITCH


def flame_gun_icon():
    """The flame gun is a weapon of its own in the definitions and needs an icon."""
    import paint
    from vehicle_kit import icon
    drawn = [p for p in paint.vehicle("16").tank.scene((), variant="yellow") if p.sec in ("flameLeftModel", "flameLeftGunModel")]
    icon(drawn, paint.skin("16", "yellow")).save(spg_build.ASSETS / "textures/item/wolffgermany_flamegun14mm.png", optimize=True)


if __name__ == "__main__":
    spg_build.main(VEHICLES, track)
    if not any(Path(a).is_dir() for a in sys.argv[1:]) and ("16" in sys.argv or not set(sys.argv) & set(VEHICLES)):
        flame_gun_icon()
