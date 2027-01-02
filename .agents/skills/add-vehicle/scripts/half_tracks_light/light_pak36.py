"""The 3.7 cm Pak 36 L/45 without its carriage, as the Sd.Kfz. 250/10 carries it. It takes a Mount of at_guns.py with its origin on the trunnions. Shape and lengths were
measured on a reference mesh: barrel of 1.67 m with the breech ring cut square, small shield cut down to the height of the gunner's eyes."""
from at_guns import LR, handwheel, sight

PAK36 = dict(bore=.065, breech=-.68, muzzle=1.384)


def pak36_barrel(m):
    """The parts that recoil."""
    y = PAK36["bore"]
    m.section("animBarrelModel")
    m.box(-.68, -.47, y - .125, y + .095, -.08, .08, "breech", "Breech of the 3.7 cm Pak 36", bore=y, chamber=.030)
    m.rod((-.60, y + .03, .08), (-.60, y + .03, .15), .03, "steel", "Lever of the breech")
    m.cyl((-.47, y, 0), (.10, y, 0), .052, .050, 8, "barrel", "3.7 cm Pak 36 L/45")
    m.cyl((.10, y, 0), (.73, y, 0), .046, .042, 8, "barrel")
    m.cyl((.73, y, 0), (1.384, y, 0), .030, .027, 6, "barrel", mouth=.0185)


def pak36_cradle(m):
    m.section("barrelModel")
    m.box(-.73, .75, -.07, .012, -.05, .05, "cradle", "Cradle with the recoil brake")
    m.box(.75, .79, -.06, .005, -.04, .04, "steel")
    m.cyl((0, -.02, -.13), (0, -.02, .13), .045, .045, 6, "steel", "Trunnions")
    for z in (-.13, .12):  # guard of the breech
        m.box(-.92, -.40, -.05, .11, z, z + .012, "paint", "Guard of the breech")
    m.box(-.94, -.92, -.05, .11, -.13, .132, "paint")
    sight(m, -.30, .15, -.24, -.05)


def pak36_mount(m, floor):
    """Saddle on a pedestal. floor: height of the beam it stands on."""
    m.section("turretModel")
    for s in LR:
        m.side([(-.16, -.16), (.12, -.16), (.06, .03), (-.08, .03)], *sorted((s * .135, s * .165)), "paint", "Cheeks of the mount")
    m.box(-.18, .14, -.19, -.16, -.17, .17, "paint", "Saddle")
    m.cyl((0, floor, 0), (0, -.19, 0), .11, .085, 8, "paint", "Pivot")
    m.rod((-.10, -.14, -.16), (-.46, -.06, -.27), .035, "steel", "Shafts of the hand wheels")
    handwheel(m, (-.48, -.06, -.27), (0, 0, 1), .085)
    handwheel(m, (-.38, -.01, -.33), (1, 0, 0), .075)


def pak36_shield(m, low=-.15, high=.19):
    """Two plates beside the barrel, leaning back, with wings swept to the rear."""
    m.section("turretModel")
    x = lambda y: .22 - (y - low) * .50
    for s in LR:
        q = [(x(low), low, s * .055), (x(low), low, s * .33), (x(high), high, s * .33), (x(high), high, s * .10)]
        m.plate(q, .010, "shield", "Shield of the 3.7 cm Pak 36", sight=s < 0)
        q = [(x(low), low, s * .33), (x(low) - .20, low + .02, s * .50), (x(high) - .17, high - .03, s * .48), (x(high), high, s * .33)]
        m.plate(q, .010, "shield", wing=1)
        m.rod((.06, -.10, s * .15), (x(0) - .01, 0, s * .22), .025, "steel", "Struts of the shield")
