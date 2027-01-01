"""Marder II in the metres of our Panzer II: x forward from the axis of its turret, y above the ground, z to the right.

build("131") is the Sd.Kfz. 131 with the 7.5 cm Pak 40 on the hull of the Ausf. F, build("132") the Sd.Kfz. 132 with the 7.62 cm Pak 36(r) on that of the Ausf. D. Both take
hull and running gear from the finished tanks and get a new superstructure, whose inside can be seen. Run this file to print box count and size.
"""
import importlib.util
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import at_guns
from at_guns import LR, Mount
from open_parts import bin_, can, clear, round_lying, seat, strip, wireless

spec = importlib.util.spec_from_file_location("panzer_ii_model", HERE.parent / "panzer_ii/model.py")
tank = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tank)

U, G, FY, HW = tank.U, tank.G, tank.FY, tank.HW
F = 16 / U  # a real metre in metres of this hull
KINDS = ("131", "132")
GUN = {"131": (.70, 1.785, -.125), "132": (-.885, 2.055, 0.)}  # trunnions
MG = {"131": (-.28, 2.30, .93), "132": (-1.20, 1.96, 1.0)}  # head of the mount for the MG 34, on the right side plate
TOP = {"131": 2.27, "132": 1.93}  # upper edge of the side plates


def chassis(k, kind):
    """Hull and running gear of the tank. Returns path, pitch and offset of the track."""
    t = k.t
    if kind == "131":
        tank.old_hull(k, "f")
        strip(t, "Upper hull", "Visors", "Deflectors", "Engine deck", "Hatches of the engine deck", "Hinges", "Hatch over the cooler", "Hatch of the left deck", "Hull tub",
              where={"Hull tub": lambda lo, hi: hi[0] > 1.4})
        run = tank.old_suspension(k, "f")
        tank.link(k, .145, .075)
    else:
        tank.la138_hull(k, "d")
        strip(t, "Upper hull", "Visors")
        run = tank.la138_suspension(k, "d")
        tank.link(k, .155, .075, run[1] / 1.44)
    return run


# ------------------------------------------------------------------ Sd.Kfz. 131
def sdkfz131(k, m):
    t = k.t
    top, floor = TOP["131"], .80
    z = lambda y: 1.18 - (y - 1.16) * .245  # of the side plates, which lean inwards
    t.section("bodyModel")
    # the hull is open behind the driver
    m.box(-1.80, -.50, .375, FY, -HW, HW, "hull", "Hull tub")
    m.box(.36, 1.50, .375, FY, -HW, HW, "hull", "Hull tub")
    m.box(-.50, .36, .375, floor, -HW, HW, "hull", "Hull tub")
    for s in LR:
        m.box(-.50, .36, floor, FY, *sorted((s * (HW - .03), s * HW)), "hull")
    # roof over the driver
    m.hexa([(.36, FY, -.99), (1.50, FY, -.75), (1.43, 1.48, -.75), (.36, 1.48, -.97), (.36, FY, .97), (1.50, FY, .75), (1.43, 1.48, .75), (.36, 1.48, .95)], "super", "Roof over the driver")
    for s, n in ((-1, np.array((.21, 0, -1.))), (1, np.array((.19, 0, 1.)))):
        tank.visor(k, (1.22, 1.31, s * .803), n, .28, .17, note="Visors")
    # engine compartment: raised to a flat deck over the whole width
    y1 = 1.56
    m.hexa([(-2.16, 1.16, -z(1.16)), (-1.04, 1.16, -z(1.16)), (-1.04, y1, -z(y1)), (-2.13, y1, -z(y1)), (-2.16, 1.16, z(1.16)), (-1.04, 1.16, z(1.16)), (-1.04, y1, z(y1)), (-2.13, y1, z(y1))], "deck3", "Engine deck")
    for s in LR:
        m.box(-2.02, -1.60, y1 - .01, y1 + .016, *sorted((s * .55, s * .98)), "grille3", "Air outlets")
    m.box(-1.04, -.50, FY, 1.42, -HW, HW, "floor", "Cover of the engine")
    m.box(-1.02, -.52, 1.42, 1.44, -.62, .05, "hatch3", "Hatch over the engine")
    # side plates and cheeks
    for s in LR:
        q = lambda x, y, o=0.: (x, y, s * (z(y) + o))
        m.plate([q(-1.04, 1.16), q(-.10, 1.16), q(-.10, top), q(-1.04, 1.86)], .026, "armour", "Side plates", (0, 1.5, 0))
        m.plate([q(-.10, 1.16), q(.72, 1.16), q(.82, top), q(-.10, top)], .026, "armour", None, (0, 1.5, 0))
        m.plate([q(.72, 1.16), (.90, 1.16, s * .84), (.99, 1.48, s * .60), q(.75, 1.48)], .026, "armour", "Cheeks", (0, 1.5, 0))
        m.plate([q(.75, 1.48), (.99, 1.48, s * .60), (.86, top, s * .70), q(.82, top)], .026, "armour", None, (0, 1.5, 0))
        for x in (-.75, -.10, .62):  # frames inside
            y = min(top, 1.86 + (x + 1.04) * .436) - .05
            m.rod((x, 1.18, s * (z(1.18) - .045)), (x, y, s * (z(y) - .045)), .04, "paint", "Frames of the side plates")
        m.box(-.50, .36, FY - .012, FY + .012, *sorted((s * HW, s * 1.13)), "floor", "Floor over the tracks")
    # equipment: ready rounds in bins over the engine, 37 in all
    bin_(m, -1.92, -1.08, y1, 1.86, -.94, -.20)
    bin_(m, -1.70, -1.08, y1, 1.76, -.13, .20)
    bin_(m, -1.70, -1.08, y1, 1.80, .30, .86)
    wireless(m, -.22, .22, 1.30, 1.54, .78, 1.02, -1)
    m.box(-.22, .22, FY, 1.28, .78, 1.05, "ammobin", "Box for the magazines")
    m.box(-.46, -.10, FY, 1.52, -1.05, -.82, "ammobin", "Box for the tools of the gun")
    m.cyl((.18, 1.62, -.93), (.18, 1.88, -.90), .055, .055, 6, "canister", "Gas mask")
    m.cyl((.34, 1.62, -.93), (.34, 1.88, -.90), .055, .055, 6, "canister")
    m.box(.02, .30, FY, 1.26, -.60, -.36, "ammobin", "Box below the gun")
    seat(m, (-.17, 1.79, -.56), floor=floor)  # the gunner looks over the shield
    seat(m, (-.25, 1.36, .42), floor=floor)
    # the gun stands on a beam over the roof
    x, y, gz = GUN["131"]
    m.box(x - .30, x + .30, 1.48, y - .36 * F, gz - .30, gz + .30, "cast", "Base of the gun")
    # outside: shovel and pickaxe on the left, cans on the right, the curved rest of the barrel in front
    for y0, x0, x1 in ((1.36, -.30, .58), (1.56, -.42, .48)):
        m.rod((x0, y0, -z(y0) - .03), (x1, y0, -z(y0) - .03), .035, "wood", "Shovel and pickaxe")
    m.rod((-.42, 1.56, -z(1.56) - .03), (-.68, 1.56, -z(1.56) - .03), .05, "steel", h=.20)
    m.rod((.56, 1.24, -z(1.24) - .035), (.56, 1.50, -z(1.50) - .035), .045, "steel")
    for x0 in (-.44, -.02):
        can(m, (x0, 1.42, z(1.42) + .10))
    m.box(-.68, .22, 1.385, 1.42, z(1.4) - .01, z(1.4) + .20, "steel", "Rack of the cans")
    m.rod((-.66, 1.60, z(1.42) + .195), (.20, 1.60, z(1.42) + .195), .02, "steel", h=.045)
    arc = [(1.09, .62), (1.26, .36), (1.32, .05), (1.30, -.26), (1.20, -.52), (1.08, -.72)]
    for (xa, za), (xb, zb) in zip(arc, arc[1:]):
        m.rod((xa, 1.505, za), (xb, 1.505, zb), .05, "paint", "Rest of the barrel", h=.045)
    lock(m, (1.94, 1.06), gz, at_guns.PAK40["bore"] * F + y, folded=True)
    tank.lamps(k, "b")
    tank.spare(k, (2.18, .725, 0), (0, 0, 1), (.87, -.49, 0), 12)
    m.rod((1.02, FY + .03, .92), (1.52, FY + .03, 1.02), .03, "steel", "Wire cutters")
    m.rod((1.02, FY + .03, 1.10), (1.52, FY + .03, 1.02), .03, "steel")
    m.box(1.48, 1.60, FY + .012, FY + .06, .98, 1.06, "steel")
    m.box(1.05, 1.45, FY, 1.33, -1.13, -.90, "bin2", "Tool box")
    m.cyl((.25, top - .06, .88), (.25, top + .08, .88), .045, .03, 6, "cast", "Aerial")
    m.rod((.25, top + .08, .88), (.25, top + 1.75, .88), .018, "rod")


def lock(m, foot, z, y, folded=False):
    """Support of the barrel: two legs and a ring. foot: x and y of its hinge; y: height of the barrel. Folded it lies on the bow, pointing forward."""
    x, y0 = foot
    if folded:
        for s in LR:
            m.rod((x - .42, y0 + .14, z + s * .22), (x, y0 + .045, z + s * .07), .035, "steel", "Travel lock, folded")
        for s in LR:
            m.rod((x, y0 + .045, z + s * .07), (x + .12, y0 + .02, z + s * .095), .035, "steel")
        return
    for s in LR:
        m.rod((x, y0, z + s * .24), (x + .03, y - .11, z + s * .07), .04, "steel", "Travel lock")
        m.rod((x + .03, y - .11, z + s * .10), (x + .03, y + .05, z + s * .10), .03, "steel")
    m.rod((x + .03, y - .10, z - .12), (x + .03, y - .10, z + .12), .04, "steel")


# ------------------------------------------------------------------ Sd.Kfz. 132
def sdkfz132(k, m):
    t = k.t
    top = TOP["132"]
    z = lambda y: 1.165 - (y - 1.16) * .20
    t.section("bodyModel")
    # driver and radio operator keep the front of the tank
    m.hexa([(.72, FY, -.955), (1.40, FY, -.82), (1.36, 1.48, -.82), (.72, 1.48, -.955), (.72, FY, .955), (1.40, FY, .82), (1.36, 1.48, .82), (.72, 1.48, .955)], "super", "Front of the crew compartment")
    for s in LR:
        tank.visor(k, (1.10, 1.31, s * .879), (.2, 0, s), .30, .18, note="Visors")
    # sides in three plates, their front edge raked back
    front = lambda y: .92 - (y - 1.16) * .42
    for s in LR:
        q = lambda x, y: (x, y, s * z(y))
        m.plate([q(.02, 1.16), q(front(1.16), 1.16), q(front(top), top), q(.02, top)], .026, "armour", "Side plates", (0, 1.5, 0))
        m.plate([q(-.90, 1.16), q(.02, 1.16), q(.02, top), q(-.90, top)], .026, "armour", None, (0, 1.5, 0))
        m.plate([q(-1.78, 1.16), q(-.90, 1.16), q(-.90, top), q(-1.78, top)], .026, "armour", None, (0, 1.5, 0))
        for x in (-1.45, -.45, .42):
            m.rod((x, 1.18, s * (z(1.18) - .045)), (x, top - .03, s * (z(top) - .045)), .04, "paint", "Frames of the side plates")
        for x, y in ((-1.40, 1.80), (-.25, 1.80), (.42, 1.80), (-.80, 1.30)):  # loops for a tarpaulin
            m.rod((x, y, s * (z(y) + .018)), (x + .01, y + .075, s * (z(y + .075) + .018)), .05, "steel", "Hooks on the sides", h=.022)
    m.plate([(front(1.48) + .02, 1.47, -z(1.47) + .02), (front(1.48) + .02, 1.47, z(1.47) - .02), (front(top), top, z(top) - .02), (front(top), top, -z(top) + .02)], .026, "armour", "Front plate", (0, 1.5, 0))
    for y in (1.60, 1.79):
        tank.spare(k, (front(y) + .005, y, 0), (0, 0, 1), (1, .42, 0), 15, wide=.16)
    tank.spare(k, (2.085, .78, 0), (0, 0, 1), (1, -.10, 0), 13)
    # rear: a frame with wire mesh at first, later plates
    r0, r1 = (-1.78, -2.16), (-1.78, -2.03)
    for s in LR:
        q = [(r0[1], 1.17, s * .98), (r0[0], 1.17, s * z(1.17)), (r1[0], top, s * z(top)), (r1[1], top, s * .84)]
        m.plate(q, .010, "mesh", "Wire mesh at the rear", (0, 1.5, 0), only="early")
        m.plate([(r0[1], 1.17, s * .98), (r0[0], 1.17, s * z(1.17)), (r1[0], top, s * z(top)), (r1[1], top, s * .84)], .026, "armour", "Rear plates", (0, 1.5, 0), only="late")
        m.rod(q[0], q[3], .04, "steel", "Frame of the wire mesh", only="early")
        m.rod(q[3], q[2], .04, "steel", only="early")
        m.rod((-2.135, 1.20, s * .33), (-2.05, top, s * .28), .035, "steel", only="early")
    q = [(r0[1], 1.17, -.98), (r0[1], 1.17, .98), (r1[1], top, .84), (r1[1], top, -.84)]
    m.plate(q, .010, "mesh", "Wire mesh at the rear", (0, 1.5, 0), only="early")
    m.plate(q, .026, "armour", "Rear plates", (0, 1.5, 0), only="late")
    m.rod(q[3], q[2], .04, "steel", "Frame of the wire mesh", only="early")
    for a, b in (((-.72, 1.42), (-.18, 1.50)), ((-.18, 1.50), (-.10, 1.74)), ((-.10, 1.74), (.26, 1.76))):  # starting handle, stowed on the plate
        x = lambda y: -2.175 + (y - 1.17) * .17
        m.rod((x(a[1]), a[1], a[0]), (x(b[1]), b[1], b[0]), .045, "steel", "Starting handle", only="late")
    m.rod((-2.17, 1.13, -1.0), (-2.17, 1.13, 1.0), .05, "paint", "Rail across the rear", h=.07)
    m.box(-2.20, -2.07, 1.0, 1.10, -.90, .90, "paint", "Ledge of the rear")
    # inside: bins for 30 rounds below the gun, stools behind it
    m.box(-.72, .76, FY - .01, FY + .012, -1.13, 1.13, "floor", "Floor")
    for s in LR:
        bin_(m, -.66, .30, FY + .01, 1.44, *sorted((s * .36, s * .98)))
        seat(m, (-1.66, 1.50 if s > 0 else 2.21, s * .57), floor=1.24)  # the gunner looks over the shield
    m.box(-1.25, -.45, FY, 1.50, -.26, .26, "cast", "Base of the gun")
    m.box(-1.15, -.62, 1.50, GUN["132"][1] - .40 * F, -.22, .22, "cast")
    m.rod((-.62, 1.50, .0), (.10, 1.24, .0), .09, "paint", "Brace of the gun", h=.12)
    wireless(m, .35, .62, 1.40, 1.64, .55, .98, -1)
    for z0 in (.99, .84):
        m.cyl((-1.32, 1.26, z0), (-1.32, 1.52, z0 - .02), .055, .055, 6, "canister", "Gas masks")
    m.box(-1.66, -1.48, 1.34, 1.62, .78, 1.0, "ammobin", "Box for the magazines")
    for i in range(3):
        round_lying(m, (-1.72, 1.29 + .10 * i, -1.045 + .02 * i), (1, 0, 0), .92, .045)
    # the barrel rests in a ring on the front plate
    lock(m, (front(top) - .02, top - .05), 0., GUN["132"][1] + at_guns.PAK36R["bore"] * F)
    for s in LR:
        k.rod((1.62, FY, s * .95), (1.62, 1.30, s * .95), .035, "paint", "Headlights")
        k.cyl((1.55, 1.34, s * .95), (1.62, 1.34, s * .95), .05, .085, 8, "lamp")
        k.cyl((1.62, 1.34, s * .95), (1.69, 1.34, s * .95), .085, .085, 8, "lamp", lens=1)
        k.rod((1.97, 1.118, s * .80), (1.97, 1.118, s * 1.16), .03, "steel", "Hinges of the flaps")
        for x in (1.56, 1.94):
            k.rod((x, tank.la138_glacis(x) + .025, s * .64), (x, tank.la138_glacis(x) + .025, s * .73), .05, "steel", "Hinges", h=.03)
    m.box(1.00, 1.40, FY, 1.30, .92, 1.14, "bin2", "Tool box")
    m.rod((1.0, 1.18, -1.05), (1.50, 1.18, -1.02), .032, "wood", "Hammer")
    m.box(1.45, 1.52, FY, 1.23, -1.10, -.96, "steel")
    m.cyl((.10, top - .10, 1.04), (.10, top + .05, 1.04), .045, .03, 6, "cast", "Aerial")
    m.rod((.10, top + .05, 1.04), (.10, top + 1.75, 1.04), .018, "rod")


def mg_mount(t, m, at):
    """Arm of the loose MG 34, in a section of its own because it turns with the weapon."""
    t.sections.setdefault("mountModel", [])
    t.section("mountModel")
    x, y, z = at
    m.cyl((x, y, z), (x, y + .045, z), .035, .03, 6, "steel", "Mount of the MG 34")
    for s in LR:
        m.rod((x, y + .04, z + s * .028), (x, y + .11, z + s * .028), .014, "steel", h=.03)
    t.section("bodyModel")
    m.rod((x, y - .22, z - .035), (x, y, z), .05, "steel", "Socket of the MG 34")


def build(kind):
    k = tank.shell()
    t = k.t
    TR, pitch, tz = chassis(k, kind)
    clear(t, "turretModel", "barrelModel", "animBarrelModel")
    body, gun = Mount(t, (0, 0, 0)), Mount(t, GUN[kind], F)
    (sdkfz131 if kind == "131" else sdkfz132)(k, body)
    if kind == "131":
        at_guns.pak40_mount(gun)
        at_guns.pak40_cradle(gun)
        at_guns.pak40_barrel(gun)
        at_guns.pak40_shield(gun)
    else:
        at_guns.pak36r_mount(gun)
        at_guns.pak36r_cradle(gun)
        at_guns.pak36r_barrel(gun)
        at_guns.pak36r_shield(gun)
    mg_mount(t, body, MG[kind])
    data = at_guns.PAK40 if kind == "131" else at_guns.PAK36R
    bore = gun.p(data["muzzle"], data["bore"])
    return SimpleNamespace(kind=kind, tank=t, units=U, parts=t.parts(), TR=TR, pitch=pitch, tz=tz, trunnion=GUN[kind], mg=MG[kind], bore=bore, gunscale=F,
                           links=lambda: t.links(TR, pitch, tz))


if __name__ == "__main__":
    for kind in sys.argv[1:] or KINDS:
        v = build(kind)
        print("Sd.Kfz.", kind, "muzzle", v.bore.round(3))
        v.tank.report(ignore=("rod",))
        P = np.array(v.TR + v.TR[:1])
        print("track", round(np.hypot(*np.diff(P, axis=0).T).sum(), 3), "m, links per side", round(len(v.links()) / len(v.tank.sections["fancyTrackModel"]) / 2, 1))
