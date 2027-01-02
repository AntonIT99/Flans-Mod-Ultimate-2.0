"""The 8 cm Granatwerfer 34 as the Sd.Kfz. 250/7 carries it. It takes a Mount of at_guns.py with its origin in the ball at the foot of the barrel. The barrel lies level in the
model, as for every gun, and the definition keeps it between 45 and 85 degrees. Barrel of 1.14 m, calibre 81.4 mm; bipod and base plate were measured on a reference mesh."""
import numpy as np

from at_guns import LR, handwheel

GRW34 = dict(muzzle=1.14, calibre=.0407)


def mortar_barrel(m):
    m.section("barrelModel")
    m.cyl((-.03, 0, 0), (.06, 0, 0), .035, .054, 8, "steel", "Foot of the barrel")
    m.cyl((.06, 0, 0), (1.14, 0, 0), .050, .050, 10, "barrel", "8 cm Granatwerfer 34", mouth=.0407)
    m.cyl((1.08, 0, 0), (1.11, 0, 0), .056, .056, 10, "steel")
    m.cyl((.63, 0, 0), (.71, 0, 0), .064, .064, 8, "steel", "Collar")


def mortar_bipod(m, feet):
    """Turns with the barrel, drawn for its usual elevation of 65 degrees. feet: height of the feet below the ball."""
    m.section("turretModel")
    a = np.radians(65)
    c = np.array((.67 * np.cos(a), .67 * np.sin(a), 0))  # collar
    f = c + np.array((np.sin(a), -np.cos(a), 0)) * .10
    m.rod(f - (0, 0, .15), f + (0, 0, .13), .034, "steel", "Traversing gear")
    for s in LR:
        m.rod(c + (.02, 0, s * .058), f + (0, 0, s * .058), .028, "steel", "Buffers")
        m.rod(f + (.10, -.25, s * .04), (.86, feet + .02, s * .40), .036, "paint", "Bipod")
        m.box(.82, .91, feet, feet + .025, *sorted((s * .36, s * .45)), "steel", "Feet")
    m.rod(f, f + (.16, -.42, 0), .045, "steel", "Elevating spindle")
    m.rod((.71, feet + .30, -.23), (.71, feet + .30, .23), .018, "steel", "Chain of the bipod")
    handwheel(m, f - (0, 0, .17), (0, 0, 1), .06)
    m.box(f[0] - .03, f[0] + .05, f[1] + .02, f[1] + .12, -.20, -.13, "gun", "Sight 35")


def mortar_base(m, low):
    """The ball socket on its bed, which stands on the floor at the height low."""
    m.section("bodyModel")
    m.box(-.30, .26, low, -.10, -.28, .28, "paint", "Bed of the mortar")
    m.box(-.32, .28, -.10, -.085, -.30, .30, "steel")
    m.cyl((0, -.085, 0), (0, -.02, 0), .085, .065, 8, "steel", "Ball socket")


def base_plate(lay, y, z):
    """The plate for firing from the ground, hung on the outside of the rear door. lay: draws a box on the door from z, y and the distance from it."""
    lay(z - .20, z + .20, y - .25, y + .25, .020, .045, "steel", "Base plate of the mortar")
    for k in (-.10, .10):
        lay(z + k - .012, z + k + .012, y - .22, y + .22, .045, .075, "steel")
    lay(z - .05, z + .05, y - .05, y + .05, .045, .095, "steel")
    for k in (-.15, .15):
        lay(z + k - .02, z + k + .02, y - .27, y + .27, .010, .022, "strap")


def round34(car, x, y, z, material="shellhe"):
    """A Wurfgranate 34 standing on its fins."""
    car.cyl((x, y, z), (x, y + .09, z), .026, .016, 4, "steel", "Rounds of the mortar")
    car.cyl((x, y + .09, z), (x, y + .21, z), .018, .040, 6, material)
    car.cyl((x, y + .21, z), (x, y + .32, z), .040, .012, 6, material)
