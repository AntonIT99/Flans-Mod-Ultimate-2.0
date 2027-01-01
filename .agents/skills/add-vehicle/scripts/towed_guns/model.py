"""The towed 7.5 cm Pak 40 and 10.5 cm leFH 18: x forward from the axis on which the gun traverses, y above the ground, z to the right, in real metres.

build(kind) joins the gun of at_guns.py or howitzers.py with its carriage of carriages.py. The Pak 40 is a gun of 1943 and 1944 with the strengthened wheels of eight
spokes. The leFH 18 has two states, shown by the skins: "plain" as built from 1935, "m" with the muzzle brake of the leFH 18 M from 1941.
Its trails are drawn twice, spread and closed, and the game shows those of its position. Run this file to print box count and size.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import at_guns
import carriages
import howitzers
from vehicle_kit import Model

KINDS = ("pak40", "lefh18")


def build(kind):
    t = Model()
    t.sections.update({name: [] for name in (*carriages.POSITIONS.values(), *carriages.WHEELS.values())})
    if kind == "pak40":
        trunnion = (0., carriages.PAK40_CARRIAGE["trunnion"], 0.)
        carriages.pak40_carriage(t)
        carriages.pak40_wheels(t)
        trail, bore, muzzle = carriages.pak40_trail, at_guns.PAK40["bore"], at_guns.PAK40["muzzle"]
        m = at_guns.Mount(t, trunnion)
        for part in (at_guns.pak40_mount, carriages.pak40_double_shield, at_guns.pak40_cradle, at_guns.pak40_barrel):
            part(m)
    else:
        trunnion = (*carriages.LEFH18_CARRIAGE["trunnion"], 0.)
        carriages.lefh18_carriage(t)
        carriages.lefh18_wheels(t)
        trail, bore, muzzle = carriages.lefh18_trail, howitzers.LEFH18["bore"], howitzers.LEFH18["muzzle"]
        m = at_guns.Mount(t, trunnion)
        howitzers.lefh18_mount(m, floor=-.44)
        carriages.lefh18_shield(m)
        howitzers.lefh18_cradle(m)
        howitzers.lefh18_barrel(m)
        for p in t.sections["animBarrelModel"]:
            if p.mat == "barrel":
                p.mouth = .0525  # only the front end shows it, and only without the brake
        howitzers.lefh18_brake(m, only="m")
    for stance in (carriages.FIRING, carriages.TRAVELLING):
        for s in at_guns.LR:
            trail(t, s, stance)
    return SimpleNamespace(tank=t, kind=kind, units=t.U, trunnion=trunnion, gunscale=1., bore=(trunnion[0], trunnion[1] + bore, 0.), muzzle=(trunnion[0] + muzzle, trunnion[1] + bore, 0.),
                           parts=t.parts(), links=lambda: ())


if __name__ == "__main__":
    for name in KINDS:
        print(name)
        build(name).tank.report()
