"""Sturmpanzer IV (Sd.Kfz. 166) with the 15 cm StuH 43 in the four series of its production, in metres: x forward, y above the ground, z to the right.

build(kind) loads a fresh Panzer IV, takes off turret and superstructure and sets the armoured body on it. Same coordinates as the Panzer IV.
Plates were measured on reference meshes and checked against published angles: front 40 degrees from the vertical, sides 15, rear 30. Run this file to print the box count and size.

    early  six-sided body on the hull of the Ausf. G and H: FIRST (April 1943), SECOND (December 1943), THIRD (spring 1944)
    late   four-sided, lower body with cupola and ball-mounted machine gun on the hull of the Ausf. J: FOURTH (June 1944), LAST (1945)
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import stuh43  # noqa: E402


def load(name, folder):
    """A fresh copy of another vehicle, which this file may take apart."""
    spec = importlib.util.spec_from_file_location(name, HERE.parent / folder / "model.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


BASE = load("panzer_iv_h", "panzer_iv_ausf_h")
LR, U, G, TZ, TZ0, CX, CZ, PITCH, TR, TY = (getattr(BASE, k) for k in ("LR", "U", "G", "TZ", "TZ0", "CX", "CZ", "PITCH", "TR", "TY"))
parts = []  # the painter of the Ausf. H expects it; the parts of each version come from build
KINDS = ("early", "late")
FIRST, SECOND, THIRD, FOURTH, LAST = "first", "second", "third", "fourth", "last"
STATES = {"early": (FIRST, SECOND, THIRD), "late": (FOURTH, LAST)}
PLATES = "plates"
FY = 1.235  # track guards
YD = 1.62  # engine deck
GUN = (1.50, 1.83, .15)  # middle of the ball
# what stays of the Panzer IV
KEPT = {"Lower hull", "Nose", "Engine compartment", "Air intakes", "Track guards", "Hatches of the engine deck", "Handles", "Silencer", "Cover of the starter crank", "Tow coupling",
        "Track tensioners", "Bogies", "Leaf springs", "Bump stops", "Final drives", "Side plates with towing holes", "Brake cowls", "Headlight", "Spare links", "Towing eyes",
        "Rods on the engine compartment", "Crank", "Towing cable"}
KEPT_EARLY = {"Boxes and shackles", "Shovel", "Wheel chocks"}


def half(kind, y):
    """Half width of the armoured body at height y."""
    return (1.435 if kind == "early" else 1.43) - (y - FY) * .26


def front(kind, y):
    """x of the front plate at height y."""
    return (1.975 if kind == "early" else 1.96) - (y - FY) * .78


def rear(kind, y):
    """x of the rear plate at height y."""
    return -.84 + np.maximum(0, y - 1.97) * .59 if kind == "early" else -.68 - (2.385 - y) * .387


def roof(kind, x):
    """Height of the roof at x."""
    return 2.47 - (x + .545) * .125 if kind == "early" else 2.385 - np.maximum(0, x - .30) * .113


def strip(h, kind, late_hull):
    """Takes off turret, superstructure and everything fastened to them."""
    kept = KEPT | (KEPT_EARLY if kind == "early" else set())
    running = ("leftTrackWheelModels", "rightTrackWheelModels", "fancyTrackModel")
    for name in list(h.tank.attachments):
        for k in h.tank.attachments.pop(name):
            h.sec.pop(k)
    for k, members in h.sec.items():
        keep, note = [], None
        for p in members:
            note = p.note or note  # later boxes of a group have no note of their own
            p.note = note
            x = p.P[:, 0].mean() / U
            if k in running or k == "bodyModel" and note in kept and not (note == "Spare links" and 1.9 < x < 2.1) and not (note == "Handles" and x > -.84):
                keep.append(p)
        members[:] = keep
    h.sec["bodyDoorCloseModel"], h.sec["bodyDoorOpenModel"] = [], []
    h.sec.pop("mountModel", None)
    if late_hull:
        when = {"Silencer": None, "Towing eyes": FOURTH, "Side plates with towing holes": LAST}
        for p in h.sec["bodyModel"]:
            p.only = when.get(p.note)


def build(kind):
    early = kind == "early"
    h = load("panzer_iv_base", "panzer_iv_ausf_h" if early else "panzer_iv_ausf_j")
    t, sec = h.tank, h.sec
    strip(h, kind, not early)
    running_gear(t, h, kind)
    t.section("bodyModel")
    body_early(t) if early else body_late(t)
    front_fittings(t, kind)
    rear_fittings(t, kind)
    roof_early(t) if early else roof_late(t)
    guards(t, kind)

    # ------------------------------------------------------------------ gun
    t.section("bodyModel")
    x = front(kind, GUN[1])
    n = np.array((.789, .615, 0))  # out of the front plate
    c = np.array((x, GUN[1], GUN[2]))
    t.cyl(c - n * .02, c + n * .035, .425, .415, 16, "ring", "Ring of the ball", flat=1)
    for i in range(6):
        a = np.radians(30 + 60 * i)
        d = np.array((-.615 * np.sin(a), .789 * np.sin(a), np.cos(a)))
        t.rod(c + n * .05 + d * .33, c + n * .05 + d * .44, .05, "cast", "Claws on the ring", up=n, h=.035)
    t.section("barrelModel")
    stuh43.ball(t, *GUN)
    stuh43.sleeve(t, *GUN, .27, only=(FIRST, SECOND)) if early else None
    stuh43.sleeve(t, *GUN, .55, **({"only": THIRD} if early else {}))
    t.section("animBarrelModel")
    muzzle = stuh43.tube(t, *GUN)

    # ------------------------------------------------------------------ machine guns
    mg = None
    if not early:  # MG 34 in a ball above the driver
        mg = np.array((1.34, 2.10, -.66))
        t.section("gunModel")
        t.cyl(mg - (.03, 0, 0), mg + (.10, 0, 0), .105, .06, 8, "cast", "Ball")
        t.rod(mg + (.09, 0, 0), mg + (.29, 0, 0), .055, "gun", "MG 34")
        t.rod(mg + (.29, 0, 0), mg + (.37, 0, 0), .035, "gun")
    mount = loose_mg(t, kind)
    skirts(t, kind)
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), muzzle=muzzle, mg=mg, mount=mount, trunnion=GUN[:2], states=STATES[kind], links=lambda: t.links(TR, PITCH, TZ))


def running_gear(t, h, kind):
    """Steel-tyred road wheels and return rollers as they came in, three rollers a side at the end."""
    metres = lambda p: (p.P - (0, G, 0)) / U
    steel = {"tyre": "steeltyre", "drum": "steeldrum", "roller": "steelroller"}
    for name, s in zip(("leftTrackWheelModels", "rightTrackWheelModels"), LR):
        for p in t.sections[name]:
            x = metres(p)[:, 0].mean()
            if p.note == "Return rollers":
                if kind == "early":
                    p.only = (FIRST, SECOND)
                else:
                    p.only = FOURTH if p.only == h.EARLY else LAST
                    p.mat = steel.get(p.mat, p.mat)
            elif p.note == "Road wheels" and p.mat in ("tyre", "drum"):
                if kind == "early":
                    p.only = FIRST if x > 1.2 else None
                elif x > .2:
                    p.mat = steel[p.mat]
                else:
                    p.only = FOURTH
        t.section(name)
        for x in BASE.AX[:2] if kind == "early" else BASE.AX[4:]:
            extra = dict(up=(0, 1, 0), only=(SECOND, THIRD) if kind == "early" else LAST)
            t.cyl((x, BASE.WY, s * 1.225), (x, BASE.WY, s * 1.315), .235, .235, 12, "steeltyre", "Steel-tyred road wheels", **extra)
            t.cyl((x, BASE.WY, s * 1.095), (x, BASE.WY, s * 1.185), .235, .235, 8, "steeldrum", **extra)
        if kind == "early":
            for x, y in BASE.ROLLERS:
                for z0, z1, r, n, mat in ((1.22, 1.285, .121, 8, "steelroller"), (1.12, 1.185, .121, 6, "steelroller"), (.92, 1.12, .045, 4, "dark")):
                    t.cyl((x, y, s * z0), (x, y, s * z1), r, r, n, mat, "Return rollers", up=(0, 1, 0), only=THIRD)


def hexa(t, q, kind, note="Fighting compartment", mat="paint"):
    """A body symmetrical to the middle whose sides lean in: q is its outline from the side."""
    t.add(t.corners([(x, y, -half(kind, y)) for x, y in q] + [(x, y, half(kind, y)) for x, y in q], mat), note)


def body_early(t):
    """Six-sided: the front corners are cut off by a plate on each side."""
    k = "early"
    edge = lambda y: 1.065 - (y - FY) * .307  # front edge of the side plates
    hexa(t, [(-.84, FY), (edge(FY), FY), (edge(1.97), 1.97), (-.84, 1.97)], k)
    hexa(t, [(-.84, 1.97), (edge(1.97), 1.97), (edge(2.31), 2.31), (rear(k, 2.47), 2.47)], k)
    yt = 2.257
    q = [(edge(FY), FY, half(k, FY)), (front(k, FY), FY, .92), (front(k, yt), yt, .92), (edge(2.31), 2.31, half(k, 2.31))]
    t.add(t.corners([(x, y, -z) for x, y, z in q] + q, "paint"), "Fighting compartment", nose=1)


def body_late(t):
    """Four-sided and lower; the rear hatch lies in a bulge over the engine deck."""
    k = "late"
    yt = roof(k, 1.13)
    hexa(t, [(rear(k, FY), FY), (.30, FY), (.30, 2.385), (rear(k, 2.385), 2.385)], k)
    hexa(t, [(.30, FY), (front(k, FY), FY), (front(k, yt), yt), (.30, 2.385)], k)
    t.side([(rear(k, 1.58) - .27, 1.58), (-.80, 1.58), (-.66, 2.375), (rear(k, 2.35) - .27, 2.35)], -.84, -.04, "paint", "Bulge of the rear hatch")
    # raised casting of the ball mount, with the bolted strip below it
    a, b = front(k, 1.93), front(k, 2.28)
    t.side([(a - .05, 1.93), (a + .06, 1.93), (b + .17, 2.265), (b - .05, 2.30)], -1.08, -.34, "cast", "Casting of the machine gun")
    t.side([(front(k, 1.87), 1.87), (front(k, 1.87) + .045, 1.89), (front(k, 1.93) + .045, 1.945), (front(k, 1.93), 1.93)], -1.12, -.32, "plate", "Strip below the machine gun")
    f = lambda y: front(k, y)  # spare links right of the gun
    t.side([(f(1.42) - .02, 1.42), (f(1.42) + .045, 1.45), (f(1.94) + .045, 1.97), (f(1.94) - .02, 1.94)], .72, 1.10, "spare", "Spare links beside the gun")
    t.cyl((1.26, 2.10, -.66), (1.35, 2.10, -.66), .185, .135, 10, "cast", "Ball mount of the bow MG")


def front_fittings(t, kind):
    """Driver's visor of the first two series, or the box with the periscope."""
    f = lambda y: front(kind, y)
    if kind == "early":
        old = (FIRST, SECOND)
        t.side([(f(1.41) - .04, 1.41), (f(1.41) + .05, 1.41), (f(1.60) + .07, 1.60), (f(1.60) - .04, 1.62)], -.70, .02, "cast", "Driver's visor", only=old)
        t.side([(f(1.44), 1.44), (f(1.44) + .10, 1.45), (f(1.57) + .12, 1.565), (f(1.57), 1.565)], -.60, -.08, "visor", "Driver's visor", slit=1, only=old)
        t.side([(f(1.60) - .02, 1.60), (f(1.60) + .15, 1.60), (f(1.66) + .04, 1.655), (f(1.66) - .02, 1.66)], -.72, .04, "cast", "Hood of the visor", only=old)
        t.side([(2.05, 1.19), (2.10, 1.19), (2.06, 1.375), (2.02, 1.375)], -.76, .08, "plate", "Plate before the visor", only=SECOND)
    extra = {"only": THIRD} if kind == "early" else {}
    z0, z1 = (-.62, .03) if kind == "early" else (-.64, -.06)
    q = [(f(FY) - .30, FY), (2.03, FY), (1.965, 1.60), (f(1.60) - .05, 1.60)]
    lean = [0, 0, .05, .05]
    t.add(t.corners([(x, y, z0 + d) for (x, y), d in zip(q, lean)] + [(x, y, z1 - d) for (x, y), d in zip(q, lean)], "paint"), "Driver's box", **extra)
    zm = (z0 + z1) / 2
    for s in LR:  # the periscope stands between two cheeks, under a lid
        t.box(1.73, 1.90, 1.59, 1.675, zm + s * .125 - .02, zm + s * .125 + .02, "cast", "Periscope of the driver", **extra)
    t.box(1.72, 1.91, 1.67, 1.695, zm - .15, zm + .15, "cast", "Periscope of the driver", **extra)
    t.box(1.77, 1.86, 1.59, 1.67, zm - .09, zm + .09, "scope", "Periscope of the driver", head=1, **extra)


def rear_wall(t, kind, y0, y1, z0, z1, out, mat, note, back=.03, **extra):
    """A plate lying on the sloping rear wall."""
    t.side([(rear(kind, y0) + back, y0), (rear(kind, y1) + back, y1), (rear(kind, y1) - out, y1), (rear(kind, y0) - out, y0)], z0, z1, mat, note, **extra)


def rear_fittings(t, kind):
    """Hatch, air intakes, spare wheels and the plate over the silencer."""
    k = kind
    if kind == "early":
        for z0, z1 in ((-.43, -.145), (-.135, .15)):
            rear_wall(t, k, 2.03, 2.43, z0, z1, .025, "leafhatch", "Hatch in the rear wall")
        for z in (-.46, .18):
            for y in (2.10, 2.36):
                t.rod((rear(k, y - .03) - .025, y - .03, z), (rear(k, y + .03) - .025, y + .03, z), .05, "steel", "Hinges")
        t.cyl((rear(k, 2.25) + .02, 2.25, -.07), (rear(k, 2.25) - .065, 2.285, -.07), .07, .045, 6, "cast", "Plug of the pistol port", flat=1)
        for s in LR:  # air for the gun crew, through two armoured boxes
            z0, z1 = min(s * .74, s * 1.08), max(s * .74, s * 1.08)
            t.side([(rear(k, 2.04) + .03, 2.04), (rear(k, 2.40) + .03, 2.40), (rear(k, 2.40) - .15, 2.40), (rear(k, 2.10) - .17, 2.10)], z0, z1, "paint", "Air intakes of the fighting compartment", only=FIRST)
    else:
        b = lambda y: rear(k, y) - .27
        for z0, z1 in ((-.79, -.445), (-.435, -.09)):
            t.side([(b(1.74) + .03, 1.74), (b(2.29) + .03, 2.29), (b(2.29) - .025, 2.29), (b(1.74) - .025, 1.74)], z0, z1, "leafhatch", "Hatch in the rear wall")
        for z in (-.81, -.07):
            for y in (1.84, 2.19):
                t.rod((b(y - .03) - .025, y - .03, z), (b(y + .03) - .025, y + .03, z), .05, "steel", "Hinges")
        t.cyl((b(2.08) + .02, 2.08, -.26), (b(2.08) - .065, 2.105, -.26), .07, .045, 6, "cast", "Plug of the pistol port", flat=1)
    # armoured housing on the engine deck behind the body
    if kind == "early":
        t.add(t.corners([(-1.13, YD - .03, -.48), (-.82, YD - .03, -.48), (-.82, 1.93, -.44), (-1.06, 1.89, -.40), (-1.13, YD - .03, .33), (-.82, YD - .03, .33), (-.82, 1.93, .29), (-1.06, 1.89, .25)], "paint"),
              "Housing on the engine deck")
    # aerial at the right rear corner
    y, z = (2.34, .98) if kind == "early" else (2.30, 1.0)
    x = rear(k, y)
    t.box(x - .11, x + .06, y - .04, y + .04, z - .05, z + .05, "cast", "Aerial")
    t.rod((x - .05, y + .03, z), (x - .05, y + .15, z), .055, "cast")
    t.rod((x - .05, y + .15, z), (x - .05, y + 1.95, z), .02, "rod")
    # spare road wheels on the rear plate: two, later four
    for z, only in ((.74, FIRST), (-.74, FIRST), (1.02, (SECOND, THIRD)), (.50, (SECOND, THIRD)), (-.50, (SECOND, THIRD)), (-1.02, (SECOND, THIRD))) if kind == "early" else ((.74, None), (-.74, None)):
        a, d = np.array((-2.19, 1.58, z)), np.array((-.995, -.10, 0))
        t.cyl(a, a + d * .09, .235, .235, 8, "drum", "Spare road wheels", up=(0, 1, 0), flat=1, only=only)
        t.cyl(a + d * .13, a + d * .22, .235, .235, 12, "tyre", "Spare road wheels", up=(0, 1, 0), flat=1, only=only)
        t.rod((-2.13, 1.44, z), (-2.26, 1.36, z), .09, "cast", "Brackets of the spare wheels", h=.05, only=only)
    extra = {"only": (SECOND, THIRD)} if kind == "early" else {}
    t.box(-2.50, -2.17, 1.262, 1.285, -.34, .86, "steel", "Step over the silencer", **extra)


def on_roof(t, kind, x0, x1, z0, z1, up, mat, note, low=-.02, **extra):
    """A plate on the sloping roof."""
    t.side([(x0, roof(kind, x0) + low), (x1, roof(kind, x1) + low), (x1, roof(kind, x1) + up), (x0, roof(kind, x0) + up)], z0, z1, mat, note, **extra)


def flap(t, kind, x, z0, z1, high, lean):
    """An open half of a hatch, standing at its hinge."""
    y = roof(kind, x)
    t.side([(x, y), (x + np.sign(lean) * .025, y), (x + np.sign(lean) * .025 + lean, y + high), (x + lean, y + high)], z0, z1, "leafhatch", "Hatches, open")


def sight(t, kind, x, z):
    """Head of the Sfl.Z.F. 1a."""
    y = roof(kind, x)
    t.cyl((x, y, z), (x, y + .11, z), .045, .04, 6, "steel", "Gun sight", flat=1)
    t.box(x - .05, x + .065, y + .10, y + .19, z - .045, z + .045, "periscope", "Gun sight", head=1)


def dome(t, kind, x, z, r=.135, **extra):
    y = roof(kind, x)
    t.cyl((x, y - .03, z), (x, y + .035, z), r, r, 8, "cast", "Cover of the fan", **extra)
    t.cyl((x, y + .035, z), (x, y + .065, z), r, r * .6, 8, "cast", flat=1, **extra)


def roof_early(t):
    k = "early"
    # loaders' hatch on the right, commander's on the left, two flaps each
    t.section("bodyDoorCloseModel")
    for x0, x1 in ((-.40, .0), (.01, .41)):
        on_roof(t, k, x0, x1, .26, .88, .025, "leafhatch", "Hatches, closed")
    for x0, x1 in ((-.42, -.20), (-.19, .03)):
        on_roof(t, k, x0, x1, -.78, -.24, .025, "leafhatch", "Hatches, closed")
    t.section("bodyDoorOpenModel")
    flap(t, k, -.41, .26, .88, .38, -.08)
    flap(t, k, .41, .26, .88, .38, .08)
    flap(t, k, -.43, -.78, -.24, .22, -.06)
    flap(t, k, .03, -.78, -.24, .22, .06)
    on_roof(t, k, -.38, .39, .29, .85, .006, "hole", "Opening")
    on_roof(t, k, -.40, .01, -.75, -.27, .006, "hole", "Opening")
    t.section("bodyModel")
    # gunner: two flaps with the opening of the sight, later a sliding cover
    for z0, z1 in ((-.72, -.41), (-.40, -.09)):
        on_roof(t, k, .40, .92, z0, z1, .025, "leafhatch", "Gunner's hatch", only=FIRST)
    on_roof(t, k, .46, .96, -.58, -.02, .025, "slide", "Sliding cover of the sight", only=(SECOND, THIRD))
    sight(t, k, .70, -.30)
    dome(t, k, .80, .42, only=(SECOND, THIRD))
    # strips that stop splashes of lead
    y = lambda x: roof(k, x) + .02
    for a, b in (((.08, -.10), (.34, -.50)), ((.34, -.50), (.08, -.90)), ((.50, .22), (.50, .92))):
        t.rod((a[0], y(a[0]), a[1]), (b[0], y(b[0]), b[1]), .03, "paint", "Strips against splashes", h=.045)
    for s in LR:
        for x in (-.47, .66):
            t.rod((x - .05, roof(k, x) + .02, s * .98), (x + .05, roof(k, x) + .02, s * .98), .035, "steel", "Lifting hooks", h=.08)
        # a pistol port in each of the corner plates, closed by a plug on a chain
        c, n = np.array((1.06, 1.99, s * 1.085)), np.array((.475, .375, s * .795))
        t.cyl(c - n * .03, c + n * .055, .085, .045, 8, "cast", "Plug of the pistol port", flat=1)
    # front edge of the roof, bolted
    for z in (-.62, 0, .62):
        t.rod((1.10, y(1.10), z - .08), (1.10, y(1.10), z + .08), .05, "cast", "Brackets of the roof plate", h=.03)


def roof_late(t):
    k = "late"
    g = load("stug_iii_parts", "stug_iii")
    before = {n: len(v) for n, v in t.sections.items()}
    g.moved(t, (-.28 - g.CX, .435, -.53 - g.CZ), g.cupola_g, deflector=False)
    # the lid opens to the front here: the machine gun stands behind the cupola and is fired to the rear
    t.sections["bodyDoorOpenModel"][:] = [p for p in t.sections["bodyDoorOpenModel"] if p.note != "Commander's hatch, open"]
    t.section("bodyDoorOpenModel")
    t.cyl((.02, 2.815, -.53), (.05, 2.815, -.53), .26, .275, 12, "lid", "Commander's hatch, open", flat=1)
    for n, v in t.sections.items():
        for p in v[before.get(n, 0):]:
            p.of_iii = True
    # two small hatches for the loaders, the gun sight under its sliding cover, two fans
    t.section("bodyDoorCloseModel")
    for x0, x1 in ((-.50, -.15), (-.11, .24)):
        on_roof(t, k, x0, x1, .28, .82, .025, "leafhatch", "Hatches, closed", whole=1)
    t.section("bodyDoorOpenModel")
    flap(t, k, -.51, .28, .82, .34, -.07)
    flap(t, k, .25, .28, .82, .34, .07)
    on_roof(t, k, -.48, -.17, .31, .79, .006, "hole", "Opening")
    on_roof(t, k, -.09, .22, .31, .79, .006, "hole", "Opening")
    t.section("bodyModel")
    on_roof(t, k, .44, .96, -.50, .04, .025, "slide", "Sliding cover of the sight")
    sight(t, k, .70, -.22)
    dome(t, k, .74, .62)
    dome(t, k, .86, -.80, .12)
    y = lambda x: roof(k, x) + .012
    t.rod((.28, y(.28), -.98), (.28, y(.28), 1.0), .05, "paint", "Joint of the roof plates", h=.025)
    for s in LR:
        for x, yy in ((-.50, 2.13), (.72, 2.06)):  # two pistol ports a side
            c, n = np.array((x, yy, s * half(k, yy))), np.array((0, .25, s * .968))
            t.cyl(c - n * .03, c + n * .055, .085, .045, 8, "cast", "Plug of the pistol port", flat=1)
        for x in (-.56, .95):
            t.rod((x - .05, roof(k, x) + .02, s * .98), (x + .05, roof(k, x) + .02, s * .98), .035, "steel", "Lifting hooks", h=.08)


def guards(t, kind):
    """Jack and block on the rear guards, a towing cable along each side."""
    t.box(-2.02, -1.90, FY, 1.44, 1.24, 1.38, "steel", "Jack")
    t.rod((-1.90, 1.33, 1.31), (-1.60, 1.33, 1.31), .12, "tool")
    t.rod((-1.60, 1.33, 1.31), (-1.48, 1.33, 1.31), .15, "steel")
    t.box(-2.02, -1.74, FY, 1.35, -1.38, -1.22, "block", "Jack block")
    for s in LR:
        points = ((-1.30, 1.27, 1.36), (-1.10, 1.29, 1.41), (1.10, 1.29, 1.44), (1.95, 1.27, 1.36), (2.25, 1.27, 1.24))
        for a, b in zip(points, points[1:]):
            t.rod((a[0], a[1], s * a[2]), (b[0], b[1], s * b[2]), .035, "cable", "Towing cables")


def loose_mg(t, kind):
    """Mount of the MG 34 on the roof: before the loaders' hatch of the first series, on the housing of the rear hatch, behind the cupola of the last. Returns the fork in which it pitches."""
    x, z = (.55, .57) if kind == "early" else (-.90, -.53)
    y = roof(kind, x)
    top = y + (.20 if kind == "early" else .38)
    t.section("bodyModel")
    t.cyl((x, y - .01, z), (x, y + .03, z), .07, .06, 6, "cast", "Foot of the machine gun", flat=1)
    t.sections["mountModel"] = []
    t.section("mountModel")
    t.rod((x, y + .02, z), (x, top - .05, z), .04, "steel", "Mount of the machine gun", up=(0, 0, 1))
    t.box(x - .02, x + .02, top - .06, top - .04, z - .035, z + .035, "steel")
    for s in LR:
        t.box(x - .015, x + .015, top - .045, top + .01, z + s * .031 - .005, z + s * .031 + .005, "steel")
    return np.array((x, top, z))


def skirts(t, kind):
    """Five plates of 5 mm a side on a rail, from the third series on with triangular holders."""
    top = ((-2.30, 1.56, 1.12), (-1.35, 1.67, .525), (-.40, 1.71, .525), (.57, 1.71, .525), (1.52, 1.68, .525), (2.52, 1.56, .90))
    t.attachment(PLATES, {"leftPlates": "leftSkirtModel", "rightPlates": "rightSkirtModel"})
    for s in LR:
        t.section("leftPlates" if s < 0 else "rightPlates")
        for i, ((x0, t0, b0), (x1, t1, b1)) in enumerate(zip(top, top[1:])):
            z = 1.645 + .014 * (i % 2)
            q = [(x0, b0), (x1 + .02 * (i < 4), b1), (x1 + .02 * (i < 4), t1), (x0, t0)]
            t.add(t.corners([(x, y, s * (z + o)) for o in (0, .012) for x, y in q], "skirt"), "Skirts of the hull", plate=i)
        for (xa, ya), (xb, yb) in zip(((-2.26, 1.49), (-1.35, 1.59), (1.52, 1.59)), ((-1.35, 1.59), (1.52, 1.59), (2.48, 1.48))):
            t.rod((xa, ya, s * 1.625), (xb, yb, s * 1.625), .025, "paint", "Rail", h=.045)
        for x in (-1.95, -1.18, -.40, .57, 1.20):
            y = 1.53 if x < -1.5 else 1.58
            w = 1.19 if x < -1. else half(kind, y) - .01 if x < 1. else half(kind, y) - .17 if kind == "early" else half(kind, y) - .01
            t.rod((x, y, s * w), (x, y, s * 1.62), .035, "paint", "Holders of the skirts", h=.02)
            t.rod((x, 1.25, s * 1.42), (x, 1.13, s * 1.64), .035, "paint", h=.02)
        t.rod((2.10, 1.245, s * 1.40), (2.10, 1.52, s * 1.62), .035, "paint", h=.02)
        extra = {"only": THIRD} if kind == "early" else {}
        for x, _, _ in top[1:-1]:  # triangles on which the plates hang
            t.add(t.corners([(x + a, y, s * z) for z in (1.615, 1.63) for a, y in ((-.11, 1.56), (.11, 1.56), (.02, 1.73), (-.02, 1.73))], "paint"), "Triangular holders", **extra)


if __name__ == "__main__":
    for name in KINDS:
        v = build(name)
        v.tank.report(ignore=("rod",))
        for state in v.states:
            print(name, state, len(v.tank.scene(variant=state, attached=[PLATES])), "boxes, muzzle", round(v.muzzle, 3))
