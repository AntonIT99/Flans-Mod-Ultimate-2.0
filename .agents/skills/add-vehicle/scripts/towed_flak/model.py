"""The towed 2 cm Flak 38 and 8.8 cm Flak 36 of the Germany pack, in firing position on the ground or, for checks, on their trailers."""
import sys
from pathlib import Path
from types import SimpleNamespace

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import flak_guns  # noqa: E402
import heavy_flak  # noqa: E402
from at_guns import Mount  # noqa: E402
from flak_guns import FLAK38  # noqa: E402
from heavy_flak import FLAK36  # noqa: E402
from vehicle_kit import Model  # noqa: E402

KINDS = ("flak38", "flak36")
U = 16.
GUN38 = (-FLAK38["turntable"], FLAK38["floor"] * -1 + .128)  # the trunnions of the 2 cm Flak 38 above the base, with the turntable on x = 0
SEAT38 = .02  # top of the gunner's seat above the trunnions
# paintjobs with the shield, and with the fuze setter of the Flak 36 or that of the Flak 37
SHIELD = {"flak38": ("yellow", "patches"), "flak36": ("yellow", "africa")}
OLD, NEW = ("yellow", "grey", "africa"), ("patches",)


def build(kind, stance="firing"):
    t = Model()
    if kind == "flak38":
        lift = flak_guns.LIFT38[stance]
        x, y = GUN38[0], GUN38[1] + lift
        flak_guns.flak38_carriage(Mount(t, (0, lift, 0)), stance)
        if stance == "travelling":
            flak_guns.sdah51(Mount(t, (0, 0, 0)))
        gun = Mount(t, (x, y, 0))
        flak_guns.flak38_mount(gun, seat=SEAT38)
        flak_guns.flak38_shield(gun, sight=True, only=SHIELD[kind])
        flak_guns.flak38_details(gun, only=SHIELD[kind])
        flak_guns.flak38_cradle(gun)
        flak_guns.flak38_net(gun)
        flak_guns.flak38_gun(gun)
        trunnion, bore = (x, y, 0.), gun.p(FLAK38["muzzle"], 0.)
    else:
        gun = heavy_flak.flak36(t, Mount, stance, shield=SHIELD[kind], old=OLD, new=NEW)
        trunnion, bore = tuple(gun.p(*FLAK36["trunnion"])), gun.p(FLAK36["muzzle"], FLAK36["trunnion"][1])
    return SimpleNamespace(kind=kind, tank=t, units=U, parts=t.parts(), trunnion=trunnion, bore=bore, gunscale=1., mg=None, bow=None)


if __name__ == "__main__":
    for kind in KINDS:
        for stance in flak_guns.STANCES:
            v = build(kind, stance)
            print(kind, stance, "muzzle", v.bore.round(3))
            v.tank.report(ignore=("rod",))
            print("wrong corners", [p.note for p in v.parts if len(p.P) != 8])
