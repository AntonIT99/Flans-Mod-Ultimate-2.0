"""Paint of the Hummel and the Nashorn: the painters of heavy_paint.py with schemes of 1942 to 1945."""
import model
import heavy_paint
from model import build
from vehicle_kit import pack, paint

h = heavy_paint.tank_painter(model.base())
W = 512  # texture width in units
RED, WHITE, BLACK, YELLOW = h.RED, h.WHITE, h.BLACK, (196, 164, 70)
CLAY, EARTH, MUD = (150, 128, 94), (112, 100, 82), (104, 94, 80)

# scheme: state of the vehicle, number, its colour, its outline, dust, how much of it, camouflage
SCHEMES = {
    "hummel": {
        "yellow": ("early", "161", BLACK, WHITE, CLAY, .45, "yellow"),  # Pz.Art.Rgt. 73 in Greece, summer 1943
        "prototype": ("proto", None, WHITE, None, EARTH, .30, "grey"),
        "brown": ("mid", None, WHITE, None, CLAY, .45, "brown_stripes"),  # Pz.Art.Rgt. 103, 1944
        "winter": ("mid", None, WHITE, None, MUD, .42, "winter"),
        "stripes": ("late", "112", BLACK, WHITE, CLAY, .42, "stripes"),  # 2nd SS division, 1944
        "patches": ("last", "155", BLACK, WHITE, CLAY, .42, "patches"),  # eastern front, 1944
    },
    "nashorn": {
        "yellow": ("early", "305", YELLOW, BLACK, CLAY, .40, "yellow"),  # training unit, 1943
        "waves": ("early", "231", BLACK, WHITE, CLAY, .45, "green_stripes"),  # s.Pz.Jg.Abt. 560, 1943
        "patches": ("early", None, WHITE, None, CLAY, .45, "patches"),  # s.Pz.Jg.Abt. 655 at Orel, July 1943
        "winter": ("late", "PUMA", BLACK, None, MUD, .42, "winter"),  # s.Pz.Jg.Abt. 519 at Vitebsk, winter 1943/44
        "stripes": ("late", "214", BLACK, WHITE, CLAY, .42, "stripes"),  # s.Pz.Jg.Abt. 525 in Italy, 1944
        "heart": ("late", None, WHITE, None, CLAY, .42, "net"),  # 3rd company of s.Pz.Jg.Abt. 88, 1944
    },
}
SHIFT = {"hummel": 104.3, "nashorn": 117.9}  # another part of the pattern for every vehicle
WHEELS = {"sprocket6": ("sprocket", .335), "sprocket8": ("sprocket", .335)}


def room_hummel(x, y, z):
    low = .90 if x < -.80 else 1.25 if z > .9 and x < .38 else 1.50 if x < .30 else 1.70
    return -3.05 < x < .70 - max(y - 1.72, 0) * .8 and y > low and z < (1.43 - (y - 1.227) * .285 if y > 1.235 else .90)


def room_nashorn(x, y, z):
    low = .90 if x < -.80 else 1.25 if z > .9 and x < .38 else 1.50 if x < .30 else 1.70
    return -3.0 < x < .71 - max(y - 1.67, 0) * .86 and y > low and z < (1.39 - (y - 1.24) * .278 if y > 1.235 else .90)


MARKS = {
    "hummel": dict(room=room_hummel, vents=(-.80, .36, 1.28, 1.60), joint=-1.06, face=(.0, 1.84, .34),
                   crosses=((-1, -2.55, 1.55, .12), (1, -2.55, 1.55, .12)), numbers=((-1, -1.72, 1.68, .44), (1, -1.72, 1.68, .44))),
    "nashorn": dict(room=room_nashorn, vents=(-.80, .36, 1.28, 1.60), joint=-1.04, face=(.0, 1.83, .34),
                    crosses=((-1, -2.50, 1.60, .12), (1, -2.50, 1.60, .12)), numbers=((-1, -1.70, 1.72, .44), (1, -1.70, 1.72, .44))),
}


def painter(v, name):
    v.heart = ((-1, -1.70, 1.72, .30), (1, -1.70, 1.72, .30)) if name == "heart" else ()
    v.face = None if name == "winter" else MARKS[v.kind]["face"]
    return heavy_paint.painter(v, h, SCHEMES[v.kind][name], SHIFT[v.kind], 7)


BUILT = {}


def vehicle(kind):
    """The model with its texture laid out: every process that paints gets the same layout."""
    if kind not in BUILT:
        v = build(kind)
        v.__dict__.update(MARKS[kind], wheels=WHEELS)
        v.height = -(-pack(v.parts, W) // 16) * 16
        BUILT[kind] = v
    return BUILT[kind]


def skin(kind, name):
    v = vehicle(kind)
    return paint(v.parts, W, v.height, painter(v, name), SCHEMES[kind][name][0])
