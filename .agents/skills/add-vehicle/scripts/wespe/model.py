"""The Wespe, a 10.5 cm leFH 18/2 on the lengthened hull of the Panzer II: x forward from the middle of the vehicle, y above the ground, z to the right, in real metres.

build() makes one model with its four states, shown by the skins: "proto" the trial vehicle of 1942, "early" up to June 1943 with two headlights, "mid" with one headlight and
bump stops at the first two wheels, "late" from November 1943 with a third stop at the last wheel. The wheels are those of the Panzer II, the gun comes from howitzers.py.
Shapes were measured on a reference mesh and checked against published dimensions and photographs. Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import howitzers
from at_guns import LR, Mount
from open_parts import bin_, clear, seat, wireless

spec = importlib.util.spec_from_file_location("panzer_ii_model", HERE.parent / "panzer_ii/model.py")
tank = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tank)

U, G, HW = 16, -10., .73
FY, DY, FLOOR = 1.12, 1.44, .90  # track guards, deck, floor of the fighting compartment
KINDS = ("wespe",)
GUN = (-.79, 1.95, 0.)  # trunnions
PIVOT = -.62  # axis on which gun and shield turn
PROTO, SERIES = "proto", ("early", "mid", "late")


def glacis(x):
    return DY + (x - .54) * (.94 - DY) / (2.38 - .54)


# ------------------------------------------------------------------ running gear
def suspension(k):
    """Five wheels on leaf springs, three return rollers. Returns the path of the track."""
    AX, WY, WR = (1.389, .780, .172, -.436, -1.044), .313, .284
    SP, ID = (2.091, .617), (-1.778, .636)
    R1, R2, RI = .385, .36, .315  # sprocket over its teeth, track on it, idler
    ROLL = ((1.271, .875), (.163, .856), (-.962, .834))
    k.sec("bodyModel")
    for s in LR:
        for x in AX:
            a, b = (x - .31, .78), (x + .31, .61)
            k.cyl((a[0], a[1], s * .72), (a[0], a[1], s * .90), .055, .055, 6, "cast", "Springs")
            k.hexa([(a[0], a[1] - .035, s * .74), (b[0], b[1] - .03, s * .74), (b[0], b[1] + .03, s * .74), (a[0], a[1] + .055, s * .74)],
                   [(a[0], a[1] - .035, s * .84), (b[0], b[1] - .03, s * .84), (b[0], b[1] + .03, s * .84), (a[0], a[1] + .055, s * .84)], "spring")
            k.rod((b[0] - .01, b[1] + .02, s * .82), (x, WY, s * .82), .10, "cast", "Arms of the wheels", h=.09)
        for x, only in ((AX[0], ("mid", "late")), (AX[1], ("mid", "late")), (AX[4], "late")):
            k.cyl((x + .16, .66, s * .80), (x + .16, .80, s * .80), .035, .06, 6, "cast", "Bump stops", only=only)
            k.box(x + .09, x + .23, .80, .87, *sorted((s * .72, s * .86)), "cast", only=only)
        k.cyl((SP[0], SP[1], s * .72), (SP[0], SP[1], s * .90), .25, .20, 8, "cast", "Final drives")
        k.cyl((ID[0], ID[1], s * .72), (ID[0], ID[1], s * .88), .10, .075, 6, "cast", "Track tensioners")

    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None):
            k.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0))

        for x in AX:
            w((x, WY), .885, 1.025, WR, WR, 12, "road", "Road wheels")
            w((x, WY), 1.025, 1.060, .105, .07, 6, "roadhub")
        for c in ROLL:
            w(c, .91, 1.01, .11, .11, 8, "return", "Return rollers")
            w(c, .74, .91, .035, .035, 4, "dark")
        w(SP, .925, .990, R1, R1, 12, "drive", "Sprocket")
        w(SP, .990, 1.055, .19, .12, 8, "drivehub")
        w(ID, .88, 1.035, RI, RI, 12, "spoked", "Idler")
        w(ID, 1.035, 1.09, .085, .06, 6, "roadhub")

    k.sec("rightTrackWheelModels")
    wheels(1)
    k.sec("leftTrackWheelModels")
    wheels(-1)
    return tank.path(SP, R2, ID, RI, (AX[0] + .05, AX[-1] - .05), WY - WR, [(x, y + .11) for x, y in ROLL]), 1.44, .958


# ------------------------------------------------------------------ hull
def hull(k, m):
    k.sec("bodyModel")
    m.side([(-2.20, .55), (-1.61, .35), (-1.61, FY), (-2.29, FY)], -HW, HW, "hull", "Hull tub")
    m.box(-1.61, 1.74, .35, FLOOR - .01, -HW, HW, "hull", "Hull tub")
    m.box(-.90, 1.74, FLOOR - .01, FY, -HW, HW, "hull")
    for s in LR:
        m.box(-1.61, -.90, FLOOR - .01, FY, *sorted((s * (HW - .03), s * HW)), "hull")
    m.side([(1.74, .35), (2.30, .48), (2.33, .69), (1.74, .69)], -HW, HW, "nose", "Bow")
    m.side([(1.74, .69), (2.33, .69), (2.38, .94), (1.74, glacis(1.74))], -HW, HW, "nose")
    m.side([(.54, FY - .02), (1.74, .95), (1.74, glacis(1.74)), (.54, DY)], -HW, HW, "glacis", "Sloping front")
    # superstructure: wide over the engine and the fighting compartment, drawn in towards the front
    m.hexa([(-.28, FY, -1.08), (.54, FY, -HW), (.54, DY, -HW), (-.28, DY, -1.08), (-.28, FY, 1.08), (.54, FY, HW), (.54, DY, HW), (-.28, DY, 1.08)], "deck3", "Deck of the engine")
    m.box(-.90, -.28, FY, DY, -1.08, 1.08, "deck3")
    for s in LR:
        m.box(-2.29, -.90, FY, DY, *sorted((s * 1.055, s * 1.08)), "deck3", "Sides of the superstructure", inward=np.array((0, 0, -s)))
        for i in range(4):  # two blocks of louvres under the fighting compartment
            for x0, x1 in ((-2.06, -1.52), (-1.40, -.86)):
                y = 1.175 + i * .062
                m.hexa([(x0, y, s * 1.078), (x1, y, s * 1.078), (x1, y + .012, s * 1.118), (x0, y + .012, s * 1.118), (x0, y + .046, s * 1.078), (x1, y + .046, s * 1.078), (x1, y + .024, s * 1.118), (x0, y + .024, s * 1.118)],
                       "paint", "Louvres of the cooling air")
        m.box(-2.28, -.90, FY - .010, FY + .012, *sorted((s * (HW - .01), s * 1.06)), "floor", "Floor over the tracks")
    m.side([(-2.29, FY), (-2.265, FY), (-2.245, DY), (-2.27, DY)], -1.08, 1.08, "hull", "Rear plate")
    # track guards
    for s in LR:
        z0, z1 = sorted((s * (HW - .005), s * 1.135))
        m.box(-2.34, 2.08, FY - .012, FY + .012, z0, z1, "guard", "Track guards")
        m.box(-2.34, 2.08, FY - .05, FY - .012, *sorted((s * 1.125, s * 1.135)), "guard")
        for (xa, ya), (xb, yb) in (((2.08, FY), (2.33, 1.05)), ((2.33, 1.05), (2.44, .95))):
            m.side([(xa, ya - .012), (xb, yb - .012), (xb, yb + .012), (xa, ya + .012)], z0, z1, "guard")
        m.side([(-2.45, .98), (-2.34, FY - .012), (-2.34, FY + .012), (-2.47, .98)], z0, z1, "guard")
        m.rod((-2.36, FY - .01, s * .78), (-2.36, FY - .01, s * 1.11), .03, "steel", "Hinges of the flaps")
    # the driver's hood left of the middle, lying on the sloping front
    for only in (SERIES, PROTO):
        c = .0 if only == SERIES else .10  # the trial vehicle had rounded corners
        q = [(.56, 1.40, -.55), (1.60, 1.11, -.55 + c), (1.47, 1.465, -.45 + c), (.56, 1.465, -.47), (.56, 1.40, .07), (1.60, 1.11, .07 - c), (1.47, 1.465, -.03 - c), (.56, 1.465, -.01)]
        m.hexa(q, "paint", "Hood of the driver", only=only)
        m.hexa([(1.60, 1.11, -.55 + c), (1.81, 1.09, -.43 + c), (1.50, 1.455, -.40 + c), (1.47, 1.465, -.45 + c), (1.60, 1.11, .07 - c), (1.81, 1.09, -.05 - c), (1.50, 1.455, -.08 - c), (1.47, 1.465, -.03 - c)], "paint", only=only)
    n = (.365, .31, 0)
    tank.visor(k, (1.668, 1.262, -.24), n, .28, .16, note="Flap of the driver")
    for z in (-.33, -.15):
        m.box(1.44, 1.52, 1.452, 1.482, z - .03, z + .03, "steel", "Hinges of the flap")
    for z0, z1 in ((-.44, -.245), (-.235, -.04)):
        m.box(.90, 1.42, 1.462, 1.482, z0, z1, "hatch3", "Hatches of the driver")
    for x in (1.0, 1.32):
        for z in (-.455, -.025):
            m.box(x - .03, x + .03, 1.462, 1.492, z - .02, z + .02, "steel", "Hinges of the hatches")
    c = np.array((1.72, glacis(1.72), .30))
    up = np.array((.262, .965, 0))
    k.cyl(c - up * .01, c + up * .022, .23, .22, 12, "lid2", "Hatch over the transmission", flat=1)
    m.box(-.02, .34, DY, DY + .018, -.60, -.30, "hatch3", "Hatches over the engine")
    m.box(-.02, .34, DY, DY + .018, .30, .60, "hatch3")
    m.box(.40, .52, DY - .01, DY + .012, .12, .66, "grille3", "Air inlets")


def equipment(k, m):
    k.sec("bodyModel")
    for s in LR:
        only = (PROTO, "early") if s > 0 else None
        k.rod((1.86, FY, s * .95), (1.86, 1.24, s * .95), .035, "paint", "Headlights", only=only)
        k.cyl((1.78, 1.285, s * .95), (1.85, 1.285, s * .95), .045, .080, 8, "lamp", only=only)
        k.cyl((1.85, 1.285, s * .95), (1.92, 1.285, s * .95), .080, .080, 8, "lamp", lens=1, only=only)
        m.rod((2.28, .93, s * .50), (2.44, .92, s * .50), .05, "cast", "Towing hooks", h=.07)
        m.rod((2.44, .97, s * .50), (2.44, .85, s * .50), .05, "cast")
        m.rod((2.20, FY - .03, s * 1.10), (2.20, 1.42, s * 1.13), .012, "rod", "Width rods")
    tank.spare(k, (2.345, .815, 0), (0, 0, 1), (1, -.20, 0), 9, wide=.24)
    tank.spare(k, (2.322, .575, 0), (0, 0, 1), (1, -.12, 0), 12, wide=.20)
    # tools on the track guards
    m.rod((.62, FY + .05, -.98), (1.62, FY + .05, -.98), .032, "wood", "Sledgehammer")
    m.box(.56, .68, FY + .012, FY + .10, -1.07, -.89, "steel")
    m.rod((.60, FY + .04, .88), (1.50, FY + .04, .88), .035, "steel", "Crowbar")
    m.rod((.70, FY + .04, 1.0), (1.30, FY + .04, 1.0), .032, "wood", "Shovel")
    m.box(1.30, 1.55, FY + .015, FY + .045, .91, 1.09, "steel")
    m.box(.02, .50, FY + .012, 1.33, .98, 1.12, "bin2", "Tool box")
    m.box(.02, .50, FY + .012, 1.33, -1.12, -.98, "bin2")
    # support of the barrel, folded on the deck
    for s in LR:
        m.rod((.66, DY - .01, s * .07), (.30, DY + .09, s * .07), .035, "steel", "Travel lock, folded")
    m.box(.60, .72, DY - .03, DY + .03, -.13, .13, "steel")
    m.rod((.32, DY + .085, -.13), (.32, DY + .085, .13), .04, "steel", h=.07)
    # rear: silencer on the right, cleaning rods, folding plate
    k.cyl((-2.41, .93, .12), (-2.41, .93, .70), .115, .115, 8, "exhaust", "Silencer", flat=1)
    k.rod((-2.41, .93, .12), (-2.41, 1.02, -.04), .06, "exhaust")
    k.rod((-2.41, 1.0, .66), (-2.46, 1.07, .78), .05, "exhaust")
    for z in (.22, .58):
        m.box(-2.42, -2.25, 1.035, 1.06, z - .03, z + .03, "cast")
    m.box(-2.42, -2.20, .60, .70, -.09, .09, "cast", "Tow coupling")
    m.rod((-2.36, .76, 0), (-2.36, .54, 0), .04, "steel")
    for s in LR:
        m.rod((-2.22, .66, s * .55), (-2.34, .66, s * .55), .05, "cast", "Towing eyes", h=.10)
    m.box(-2.36, -2.28, .98, 1.06, -.62, -.42, "lamp2", "Rear lamp")
    for i, y in enumerate((1.20, 1.265, 1.33)):
        m.rod((-2.305, y, -.72), (-2.305, y, .55 - .1 * i), .035, "wood", "Cleaning rods")
    for z in (-.50, .25):
        m.box(-2.33, -2.27, 1.16, 1.37, z - .015, z + .015, "steel")


# ------------------------------------------------------------------ fighting compartment
def compartment(k, m):
    k.sec("bodyModel")
    inside = (-1.3, 1.7, 0)
    for s in LR:
        A, B, C, D = (-2.27, DY, 1.07), (-.29, DY, 1.07), (-.61, 2.30, .82), (-2.15, 1.945, .92)
        M0, M1 = (-1.28, DY, 1.07), (-1.38, 2.1225, .87)
        f = lambda *q: [(x, y, s * z) for x, y, z in q]
        m.plate(f(M0, B, C, M1), .020, "armour", "Side plates", inside)
        m.plate(f(A, M0, M1, D), .020, "armour", None, inside, marks=1)
        m.plate(f(B, (.09, DY, .72), (-.19, 2.30, .46), C), .020, "armour", "Front corners", inside)
        m.plate(f((-2.27, DY, .73), A, D, (-2.14, 1.93, .70)), .018, "armour", "Rear corners", inside)
        for x0, x1, y1 in ((-.62, -.78, 2.24), (-1.95, -1.90, 1.96)):  # frames inside
            z = lambda y: 1.07 - (y - DY) * .29 - .05
            m.rod((x0, DY, s * z(DY)), (x1, y1, s * z(y1)), .04, "paint", "Frames of the side plates")
        m.rod((-2.28, 1.50, s * .60), (-2.28, 1.50, s * .74), .04, "steel", "Hinges of the rear plate")
    m.plate([(-2.275, DY + .01, -.72), (-2.275, DY + .01, .72), (-2.145, 1.92, .70), (-2.145, 1.92, -.70)], .018, "door", "Folding rear plate", inside)
    m.box(-1.61, -.90, FLOOR - .012, FLOOR + .010, -HW, HW, "floor", "Floor")
    m.side([(-2.27, FY - .005), (-1.60, FY - .005), (-1.60, FY + .012), (-2.27, FY + .012)], -HW, HW, "floor")
    # the engine reaches into the front of the compartment; the gun stands above it
    m.box(-.90, -.56, DY - .005, DY + .012, -.95, .95, "floor", "Cover of the engine")
    k.cyl((PIVOT, DY - .02, 0), (PIVOT, DY + .03, 0), .34, .34, 12, "cast", "Turntable of the gun", flat=1)
    # 32 rounds: shells and cases in bins on both sides
    bin_(m, -2.10, -1.42, FY + .012, 1.66, .58, .945)
    bin_(m, -1.38, -.92, FY + .012, 1.36, .74, 1.0)
    bin_(m, -2.10, -1.62, FY + .012, 1.60, -.95, -.58)
    for i in range(3):
        for j in range(2):
            x, z = -2.0 + .17 * i, .67 + .16 * j
            m.cyl((x, 1.68, z), (x, 1.76, z), .058, .058, 6, "case" if j else "shellhe", "Ready rounds")
            if not j:
                m.cyl((x, 1.76, z), (x, 1.86, z), .050, .016, 6, "shellhe")
    wireless(m, -1.56, -1.14, 1.42, 1.66, -.965, -.73, 1)
    wireless(m, -1.56, -1.14, 1.20, 1.38, -1.0, -.76, 1)
    m.cyl((-1.02, 1.50, -.98), (-1.02, 1.76, -.92), .055, .055, 6, "canister", "Gas masks")
    m.cyl((-.88, 1.50, -.98), (-.88, 1.76, -.92), .055, .055, 6, "canister")
    m.cyl((-1.0, 1.70, .93), (-1.0, 1.96, .87), .05, .05, 6, "extinguisher", "Fire extinguisher")
    seat(m, (-1.34, 1.42, -.50), floor=FLOOR)
    seat(m, (-1.84, 1.46, -.36), (0, 0, -1), floor=FY)
    seat(m, (-1.12, 1.46, .52), floor=FLOOR)
    seat(m, (-1.76, 1.46, .37), (0, 0, 1), floor=FY)
    m.cyl((-2.02, 1.90, -.97), (-2.02, 2.04, -.97), .045, .03, 6, "cast", "Aerial")
    m.rod((-2.02, 2.04, -.97), (-2.02, 3.55, -.97), .018, "rod")


def shield(m):
    """Half a cone around the axis of the gun, in six plates, with a gap for the gun."""
    m.section("turretModel")
    y0, y1, r0, r1 = DY + .02, 2.28, .83, .50
    at = lambda a, y, r: (PIVOT + r * np.cos(a), y, r * np.sin(a))
    for s in LR:
        low, high = np.arcsin(.15 / r0), np.arcsin(.15 / r1)
        for i in range(3):
            a = [e + (np.radians(52) - e) * t for e in (low, high) for t in (i / 3, (i + 1) / 3)]
            m.plate([at(s * a[0], y0, r0), at(s * a[1], y0, r0), at(s * a[3], y1, r1), at(s * a[2], y1, r1)], .016, "shield", "Shield", (PIVOT, 1.8, 0), wing=1)
        p0, p1 = at(s * low, y0, r0), at(s * high, y1, r1)
        q = [p0, (p0[0] - .10, y0, p0[2]), (p1[0] - .10, y1, p1[2]), p1]
        m.hexa([*q, *((x, y, z + s * .014) for x, y, z in q)], "shield", "Edges of the gap")
    m.plate([(.19, y0, -.15), (.19, y0, .15), (.13, 1.60, .15), (.13, 1.60, -.15)], .016, "shield", "Plate under the cradle", (PIVOT, 1.5, 0))


def build(kind="wespe"):
    k = tank.shell(U)
    t = k.t
    TR, pitch, tz = suspension(k)
    tank.link(k, .150, .075)
    clear(t, "turretModel", "barrelModel", "animBarrelModel")
    body, gun = Mount(t, (0, 0, 0)), Mount(t, GUN)
    hull(k, body)
    equipment(k, body)
    compartment(k, body)
    shield(body)
    howitzers.lefh18_mount(gun, DY + .03 - GUN[1])
    howitzers.lefh18_cradle(gun)
    howitzers.lefh18_barrel(gun)
    howitzers.lefh18_brake(gun, only=SERIES)
    howitzers.lefh18_brake(gun, 1.18, "Larger muzzle brake of the trial vehicle", only=PROTO)
    bore = gun.p(howitzers.LEFH18["muzzle"], howitzers.LEFH18["bore"])
    return SimpleNamespace(kind=kind, tank=t, units=U, parts=t.parts(), TR=TR, pitch=pitch, tz=tz, trunnion=GUN, mg=None, bore=bore, gunscale=1., links=lambda: t.links(TR, pitch, tz))


if __name__ == "__main__":
    v = build()
    print("Wespe, muzzle", v.bore.round(3))
    v.tank.report(ignore=("rod",))
    P = np.array(v.TR + v.TR[:1])
    print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(v.links()) / len(v.tank.sections["fancyTrackModel"]) / 2, 1))
