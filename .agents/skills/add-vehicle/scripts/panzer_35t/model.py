"""Pz.Kpfw. 35(t) in metres: x forward from the turret axis, y above the ground, z to the right.

Shapes were measured on a reference mesh and checked against published descriptions. The sprocket is at the rear, the toothed idler in front. EARLY is the
tank of September 1939, LATE has what was added from early 1940 on: racks for fuel canisters, a covered driving light and spare road wheels.
Run this file to print the box count, size and links.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from czech_parts import LR, machine_gun, spare_links
from vehicle_kit import Model, Part

EARLY, LATE = "1939", "1940"
U, G, TZ0 = 16., -10., 0.
LINKS = 111  # links of each track
HW, SW = .595, .735  # half width of the hull and of the superstructure above the tracks
B, R = 1.485, 1.995  # lower and upper edge of the turret
TX, TY, GY = .40, 1.745, 1.695  # trunnions of the gun, height of its barrel
CX, CZ = -.045, -.21  # commander's cupola
AX = (1.215, .81, .30, -.105, -.625, -1.025, -1.535, -1.942)  # axles of the road wheels
WY, WR = .21, .175
ID, SP, FIXED = (1.812, .768), (-2.465, .458), (1.57, .362)  # idler, sprocket, wheel off the ground in front
ROLLERS = [(.948, .88), (.085, .835), (-1.01, .787), (-1.87, .745)]
TZ = .805  # middle of the track
TH = .020  # from the wheels to the line through the pins
GUARD = ((-2.785, .85), (-2.625, .905), (-2.125, .945), (-.325, 1.045), (.755, 1.098), (1.375, 1.128), (1.875, 1.155), (2.03, 1.13), (2.13, 1.065), (2.175, .95))
# turret: x at the lower edge, half width there, x at the upper edge, half width there
RING = [(-.94, .18, -.82, .13), (-.892, .385, -.78, .29), (-.325, .60, -.325, .435), (-.15, .65, -.13, .495), (.0, .665, .0, .515), (.17, .645, .11, .505), (.32, .575, .19, .485),
        (.41, .476, .22, .476), (.615, .476, .525, .476)]


def guard_y(x):
    return np.interp(x, *zip(*GUARD))


def build(kind="35"):
    t = Model(units=U, ground=G)
    add, P8, box, side, rod, cyl = t.add, t.corners, t.box, t.side, t.rod, t.cyl
    gy = guard_y

    def sbox(s, x0, x1, y0, y1, z0, z1, material="paint", note=None, **extra):
        """A box of side s, z0 and z1 measured outwards from the middle."""
        return box(x0, x1, y0, y1, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def sside(s, outline, z0, z1, material="paint", note=None, **extra):
        return side(outline, min(s * z0, s * z1), max(s * z0, s * z1), material, note, **extra)

    def mirror(s, points, material="paint", note=None, **extra):
        return add(P8([(x, y, s * z) for x, y, z in points], material), note, **extra)

    # ------------------------------------------------------------------ hull
    side([(-2.385, .345), (1.475, .345), (1.755, .455), (-2.47, .455)], -HW, HW, note="Hull", riv="b")
    side([(-2.47, .455), (1.755, .455), (1.945, .79), (-2.56, .79)], -HW, HW, note="Hull", riv="tbs")
    side([(-2.56, .79), (1.945, .79), (1.925, .90), (-2.565, .905)], -HW, HW, note="Hull", riv="ts", step=.085)
    side([(1.30, .90), (1.925, .90), (1.365, 1.0), (1.30, 1.0)], -HW, HW, note="Glacis", riv="fs")
    # superstructure: straight sides over the tracks, drawn in towards the front
    low = lambda x: gy(x) + .03
    sbox(1, -.755, .76, 1.07, 1.10, 0, HW, "hole", "Inside")
    side([(-.755, 1.09), (.76, 1.12), (.76, 1.435), (-.755, 1.435)], -.72, .72, note="Superstructure of the crew", riv="tks")
    for s in LR:
        q = [(-.755, 1.065, .719), (.76, 1.135, .719), (.76, 1.43, .719), (-.755, 1.43, .719), (-.755, 1.065, .74), (.76, 1.135, .74), (.76, 1.43, .722), (-.755, 1.43, .722)]
        mirror(s, q, note="Side of the crew compartment", riv="tbfk")
    q = [(.76, 1.10, .735), (1.365, 1.0, .64), (1.255, 1.37, .62), (.76, 1.435, .72)]
    add(P8([(x, y, -z) for x, y, z in q] + q, "paint"), "Driver's compartment", riv="tbfks", rows=dict(t=12, b=12))
    FX = lambda y: 1.365 - (y - 1.0) * .297  # the driver's plate
    for s in LR:  # air is drawn in between the guard and the side of the superstructure
        sside(s, [(-2.05, gy(-2.05)), (.76, gy(.76)), (.76, 1.14), (-2.05, 1.03)], HW - .01, .665, "duct", "Air ducts")
    # engine compartment
    side([(-1.805, .90), (-.755, .90), (-.755, 1.422), (-1.805, 1.345)], -.36, .36, note="Engine deck", riv="fks")
    side([(-2.565, .90), (-1.805, .90), (-1.805, 1.345), (-2.565, .907)], -.36, .36, note="Rear slope", riv="fk")
    for s in LR:
        q = [(-1.805, 1.02, .36), (-.755, 1.07, .36), (-.755, 1.422, .36), (-1.805, 1.345, .36), (-2.055, 1.02, SW), (-.755, 1.07, SW), (-.755, 1.318, SW - .01), (-2.055, 1.165, SW - .01)]
        mirror(s, q, "deck35", "Engine covers", riv="s")
        q = [(-2.565, .90, .36), (-1.805, .90, .36), (-1.805, 1.345, .36), (-2.565, .907, .36), (-2.565, .90, HW), (-2.055, .90, SW), (-2.055, 1.165, SW - .01), (-2.565, .907, HW)]
        mirror(s, q, note="Rear slope", riv="fs")
        for x in (-1.70, -.95):
            rod((x - .04, 1.35 + (x + 1.70) * .073, s * .36), (x + .04, 1.356 + (x + 1.70) * .073, s * .36), .06, "paint", "Hinges", h=.025)
    rod((-1.52, 1.375, .05), (-1.38, 1.385, .05), .025, "paint", "Handle", h=.03)
    # track guards
    for s in LR:
        for (x0, y0), (x1, y1) in zip(GUARD, GUARD[1:]):
            sside(s, [(x0, y0 - .018), (x1, y1 - .018), (x1, y1), (x0, y0)], HW, 1.0 if x1 < 1.4 else 1.02, "guard", "Track guards")
            sside(s, [(x0, y0 - .04), (x1, y1 - .04), (x1, y1 - .018), (x0, y0 - .018)], .99, 1.0 if x1 < 1.4 else 1.02, "guard")
        mirror(s, [(1.30, .90, HW - .01), (1.90, .90, HW - .01), (1.86, 1.15, HW - .01), (1.30, 1.12, HW - .01), (1.30, .90, HW + .01), (1.90, .90, HW + .01), (1.86, 1.15, HW + .01), (1.30, 1.12, HW + .01)], note="Plates beside the glacis")
        for x in (1.50, 1.67, 1.84, 1.99):
            y = gy(x) + .006
            rod((x, y, s * .64), (x, y, s * .98), .02, "guard", "Ribs of the guards", h=.014)
    # ------------------------------------------------------------------ front: visors, ball mount, hatch
    def visor(z0, z1, y0, y1):
        side([(FX(y0) - .03, y0), (FX(y0) + .035, y0), (FX(y1) + .03, y1), (FX(y1) - .03, y1)], z0, z1, "visor", "Visors of the front")

    visor(.07, .46, 1.13, 1.235)
    visor(-.52, -.36, 1.15, 1.235)
    MG = np.array((FX(1.155), 1.155, -.145))
    n = np.array((.959, .285, 0))
    cyl(MG - n * .02, MG + n * .016, .125, .115, 10, "ring", "Ball mount of the bow MG", flat=1)
    YF = lambda x: 1.435 - (x - .76) * .1313
    side([(.80, YF(.80) - .01), (1.21, YF(1.21) - .01), (1.21, YF(1.21) + .014), (.80, YF(.80) + .014)], .01, .55, "cover38", "Hatch of the driver")
    for x in (.88, 1.13):
        for z in (.01, .55):
            rod((x - .04, YF(x - .04) + .014, z), (x + .04, YF(x + .04) + .014, z), .04, "paint", "Hinges", h=.02)
    rod((1.05, YF(1.05) + .03, .16), (1.13, YF(1.13) + .03, .16), .02, "paint", h=.03)
    # search lamp between the visors
    cyl((FX(1.30) + .02, 1.315, -.035), (FX(1.30) + .10, 1.315, -.035), .045, .06, 8, "lamp", "Lamp on the front", lens=1)
    rod((FX(1.25), 1.255, -.035), (FX(1.25) + .06, 1.265, -.035), .03, "paint")
    sbox(1, .55, .68, 1.24, 1.27, .725, .75, "visor", "Visor in the right side")
    for s in LR:
        rod((1.84, .66, s * .43), (1.96, .635, s * .43), .05, "paint", "Towing hooks", h=.07)
        rod((1.945, .65, s * .43), (1.945, .54, s * .43), .04, "paint")
        rod((1.85, .68, s * .43), (1.89, .76, s * .43), .13, "paint", up=(1, 0, 0), h=.02)
    # ------------------------------------------------------------------ rear
    for s in LR:
        rod((-2.56, .62, s * .47), (-2.68, .60, s * .47), .05, "paint", "Towing hooks", h=.07)
        rod((-2.665, .61, s * .47), (-2.665, .70, s * .47), .04, "paint")
    cyl((-2.55, .71, .32), (-2.63, .71, .32), .055, .055, 8, "cast", "Cover of the crank", flat=1)
    box(-2.63, -2.56, .67, .75, -.45, -.24, "paint", "Convoy light", light=1)
    # ------------------------------------------------------------------ right side: silencer, jack, spanner
    cyl((-2.155, 1.095, .84), (-1.27, 1.155, .84), .10, .10, 10, "exhaust", "Silencer", flat=1)
    rod((-1.28, 1.155, .84), (-1.16, 1.165, .82), .09, "exhaust")
    rod((-1.16, 1.165, .84), (-1.10, 1.165, .70), .09, "exhaust")
    rod((-2.15, 1.07, .86), (-2.24, 1.065, .87), .05, "exhaust")
    for x in (-1.90, -1.40):
        y = 1.095 + (x + 2.155) * .068
        box(x - .02, x + .02, y - .15, y + .108, .735, .95, "paint", "Straps of the silencer")
    rod((-.72, 1.165, .855), (-.07, 1.20, .855), .075, "steel", "Jack", h=.06)
    side([(-.66, 1.13), (-.42, 1.15), (-.42, 1.235), (-.60, 1.24)], .84, .90, "steel")
    box(-.79, -.75, 1.09, 1.25, .78, .92, "steel")
    rod((.33, 1.335, .745), (.80, 1.345, .745), .05, "steel", "Spanner", h=.022)
    for x in (.33, .80):
        rod((x - .03, 1.34, .745), (x + .03, 1.34, .745), .085, "steel", h=.022)
    spare_links(t, (-2.35, gy(-2.35) + .01, .79), (1, 0, 0), (0, 1, 0), 3, wide=.32, step=.11, horns=0)
    # ------------------------------------------------------------------ left side: shovel, crowbar, horn
    rod((-.50, 1.21, -.765), (.30, 1.275, -.765), .04, "wood", "Shovel")
    rod((.30, 1.275, -.755), (.52, 1.295, -.755), .018, "steel", h=.16)
    rod((-.90, 1.155, -.765), (.62, 1.195, -.765), .028, "steel", "Crowbar")
    cyl((.78, 1.33, -.79), (.94, 1.33, -.80), .025, .045, 8, "steel", "Horn", flat=1)
    rod((.79, 1.33, -.71), (.79, 1.33, -.80), .05, "steel")
    # aerial at the left corner of the front
    cyl((1.38, 1.15, -.56), (1.38, 1.33, -.56), .058, .055, 8, "cast", "Foot of the aerial")
    cyl((1.38, 1.33, -.56), (1.38, 1.40, -.56), .05, .018, 8, "cast")
    rod((1.38, 1.40, -.56), (1.38, 3.40, -.56), .018, "rod")
    # ------------------------------------------------------------------ added from early 1940 on
    late = dict(only=LATE)
    cyl((1.805, 1.14, -.66), (1.805, 1.20, -.66), .03, .03, 6, "paint", "Covered driving light", **late)
    cyl((1.805, 1.20, -.66), (1.805, 1.275, -.66), .10, .07, 8, "paint", flat=1, **late)
    for y0, y1 in ((1.13, 1.225), (1.235, 1.33)):  # two road wheels lying on the guard
        cyl((1.445, y0, -.79), (1.445, y1, -.79), .175, .175, 12, "wheel35", "Spare road wheels", flat=1, **late)

    def canister(c, a, up):
        """A fuel canister: c the middle of its foot, a along its length, up along its height."""
        c, a, up = np.array(c), np.array(a, float), np.array(up, float)
        w = np.cross(up, a)
        rod(c, c + up * .40, .16, "can", "Fuel canisters", up=a, h=.33, **late)
        rod(c + up * .40, c + up * .455, .10, "can", up=a, h=.20, **late)
        rod(c + up * .43 - a * .13, c + up * .46 - a * .17, .05, "steel", up=w, h=.05, **late)

    for z in (-.70, -.885):
        canister((-2.44, gy(-2.44) + .01, z), (1, 0, 0), (0, 1, 0))
    rod((-2.44, 1.33, -1.0), (-2.44, 1.33, -.59), .05, "steel", "Straps of the canisters", h=.012, **late)
    nrm = np.array((-.07, .955, -.29))  # lying on the cover of the engine
    nrm /= np.linalg.norm(nrm)
    down = np.array((0, -.29, -.957))
    for x in (-1.02, -1.37, -1.72):
        y = 1.345 + (x + 1.805) * .073
        c = np.array((x, y - .03, -.44)) + nrm * .09
        rod(c, c + down * .40, .31, "can", "Fuel canisters", up=nrm, h=.16, **late)
        rod(c - down * .045, c, .18, "can", up=nrm, h=.10, **late)
    a, b = np.array((-.80, 1.415, -.65)) + nrm * .155, np.array((-1.93, 1.335, -.65)) + nrm * .155
    rod(a, b, .09, "paint", "Straps of the canisters", up=nrm, h=.012, **late)
    for q in (a, b):
        rod(q, q - nrm * .22, .02, "steel", **late)
    # ------------------------------------------------------------------ suspension: two groups of four pairs of wheels a side
    for s in LR:
        for m in (.555, -1.283):
            sside(s, [(m - .115, .60), (m + .115, .60), (m + .125, .74), (m - .125, .74)], HW, .93, "cast", "Brackets of the bogies")
            sside(s, [(m - .125, .74), (m + .125, .74), (m + .05, .825), (m - .05, .825)], HW, .90, "cast")
            q = [(m - .055, .36, .945), (m + .055, .36, .945), (m + .115, .74, .90), (m - .115, .74, .90), (m - .055, .36, 1.03), (m + .055, .36, 1.03), (m + .10, .72, .965), (m - .10, .72, .965)]
            mirror(s, q, "cast")
            for k in LR:
                rod((m + k * .07, .61, s * .945), (m + k * .30, .485, s * .945), .035, "spring", "Springs of the bogies", h=.045)
                c = m + k * .457
                sside(s, [(m, .375), (c + k * .05, .40), (c + k * .05, .475), (m, .455)][::1 if k > 0 else -1], .935, .965, "cast", "Arms of the bogies")
                sside(s, [(c - .05, .24), (c + .05, .24), (c + .05, .49), (c - .05, .49)], .765, .845, "cast")
                rod((c, .455, s * .70), (c, .455, s * .97), .035, "steel")
                for v in LR:
                    sside(s, [(c, .15), (c + v * .22, .19), (c + v * .22, .23), (c, .195)][::1 if v > 0 else -1], .965, .985, "cast", "Links between the axles")
        # box and arm of the wheel off the ground
        sside(s, [(1.33, .49), (1.48, .62), (1.48, .78), (1.22, .78)], .66, .95, "paint", "Box behind the idler")
        rod((1.38, .55, s * .965), (1.59, .34, s * .965), .08, "cast", "Arm of the front wheel", h=.03)
        sside(s, [(-2.20, .46), (-1.98, .52), (-1.88, .66), (-2.20, .70)], .72, .90, "cast", "Scrapers of the sprocket")
        cyl((*SP, s * HW), (*SP, s * .68), .17, .15, 8, "cast", "Final drives")
        cyl((*ID, s * HW), (*ID, s * .68), .10, .09, 8, "cast", "Axle of the idler")
        for c in ROLLERS:
            cyl((*c, s * HW), (*c, s * .70), .05, .04, 6, "cast", "Axles of the return rollers")

    # ------------------------------------------------------------------ turret
    t.section("turretModel")
    YT = lambda x: R - max(0, -.455 - x) * .153  # the roof falls away behind
    last = len(RING) - 2
    for i, ((x0, w0, u0, v0), (x1, w1, u1, v1)) in enumerate(zip(RING, RING[1:])):
        q = [(x0, B, -w0), (x1, B, -w1), (u1, YT(u1), -v1), (u0, YT(u0), -v0), (x0, B, w0), (x1, B, w1), (u1, YT(u1), v1), (u0, YT(u0), v0)]
        add(P8(q, "paint"), "Turret walls", shell=i, riv="ts" + ("b" if i < 2 or i == last else "") + ("k" if i in (1, last) else "") + ("f" if i == last else ""), rows=dict(t=8, b=8, s=5) if i == last else {})
    cyl((0, 1.43, 0), (0, B + .01, 0), .66, .645, 16, "collar", "Turret ring")
    face = lambda y: .615 - (y - B) * .1765
    cyl((CX, R - .01, CZ), (CX, 2.11, CZ), .285, .285, 12, "cupola38", "Commander's cupola")
    for dx, dz in ((1, 0), (0, 1), (-1, 0), (0, -1)):
        f = lambda r, y, a: (CX + dx * r - dz * a, y, CZ + dz * r + dx * a)
        q = [f(.20, R - .005, -.10), f(.335, R - .005, -.10), f(.335, 2.115, -.10), f(.20, 2.115, -.10), f(.20, R - .005, .10), f(.335, R - .005, .10), f(.335, 2.115, .10), f(.20, 2.115, .10)]
        add(P8(q, "slit"), "Visors of the cupola", out=(dx, 0, dz))
    for s in LR:
        for y0, y1, a, b in ((1.545, 1.62, .60, .655), (1.62, 1.83, .655, .645), (1.83, 1.93, .645, .555)):
            sside(s, [(.50, y0), (a, y0), (b, y1), (.50, y1)], .118, .15, "cast", "Cheeks of the gun")
    side([(face(1.83) - .02, 1.83), (face(1.83) + .03, 1.83), (face(1.93) + .03, 1.93), (face(1.93) - .02, 1.93)], -.31, -.21, "visor", "Visor of the gunner")
    side([(face(1.93) - .02, 1.93), (face(1.93) + .075, 1.915), (face(1.93) + .075, 1.925), (face(1.96) - .02, 1.96)], -.325, -.20)
    cyl((face(1.72) - .03, 1.715, .325), (face(1.72) + .03, 1.726, .325), .115, .11, 10, "cast", "Ball mount of the coaxial MG", flat=1)
    cyl((-.02, R - .005, .22), (-.02, R + .012, .22), .05, .045, 6, "paint", "Cover of the signal port", flat=1)
    # ------------------------------------------------------------------ hatch of the commander: a lid wider than the cupola
    t.section("turretDoorCloseModel")
    cyl((CX, 2.11, CZ), (CX, 2.18, CZ), .345, .335, 16, "lid35", "Hatch of the cupola, closed")
    cyl((CX, 2.18, CZ), (CX, 2.222, CZ), .335, .25, 16, "lid35", flat=1)
    cyl((CX - .12, 2.22, CZ + .11), (CX - .12, 2.315, CZ + .11), .07, .07, 8, "cast", "Periscope")
    cyl((CX + .15, 2.215, CZ + .14), (CX + .15, 2.232, CZ + .14), .04, .035, 6, "paint")
    t.section("turretDoorOpenModel")
    cyl((CX - .345, 2.47, CZ), (CX - .415, 2.47, CZ), .345, .335, 16, "lid35", "Hatch of the cupola, open")
    cyl((CX - .415, 2.47, CZ), (CX - .457, 2.47, CZ), .335, .25, 16, "lid35", flat=1)
    cyl((CX - .455, 2.59, CZ + .11), (CX - .55, 2.59, CZ + .11), .07, .07, 8, "cast", "Periscope")
    cyl((CX, 2.105, CZ), (CX, 2.118, CZ), .255, .255, 12, "hole", flat=1)

    # ------------------------------------------------------------------ gun
    t.section("barrelModel")
    for y0, y1, a, b in ((1.58, 1.66, .575, .63), (1.66, 1.82, .63, .62), (1.82, 1.92, .62, .545)):
        side([(.46, y0), (a, y0), (b, y1), (.46, y1)], -.116, .116, "mantlet", "Mantlet")
    for y0, y1, a, b, w in ((1.60, 1.66, .70, .755, .07), (1.66, 1.80, .755, .74, .085), (1.80, 1.875, .74, .68, .07)):
        side([(.60, y0), (a, y0), (b, y1), (.60, y1)], -w, w, "cast", "Casing of the gun")
    cyl((.70, 1.80, 0), (1.155, 1.80, 0), .066, .064, 8, "paint", "Recoil brake in its armour")
    cyl((1.155, 1.80, 0), (1.245, 1.80, 0), .064, .025, 8, "paint")
    rod((.72, 1.655, 0), (.95, 1.655, 0), .05, "paint", "Cradle", h=.025)
    CO = np.array((.60, 1.725, .325))
    machine_gun(t, CO)
    t.section("animBarrelModel")
    cyl((.70, GY, 0), (1.395, GY, 0), .042, .034, 8, "barrel", "3.7 cm KwK 34(t) L/40")
    cyl((1.395, GY, 0), (1.455, GY, 0), .047, .047, 8, "barrel", "Muzzle brake")
    cyl((1.455, GY, 0), (1.59, GY, 0), .040, .038, 8, "brake35")
    cyl((1.59, GY, 0), (1.628, GY, 0), .034, .034, 8, "barrel", bore=1)
    # ------------------------------------------------------------------ bow machine gun
    t.section("gunModel")
    machine_gun(t, MG)

    # ------------------------------------------------------------------ running gear
    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for c in [(x, WY) for x in AX] + [FIXED]:
            w(c, .84, .945, WR, WR, 10, "wheel35", "Road wheels")
            w(c, .665, .77, WR, WR, 8, "wheel35")
            w(c, .945, .965, .06, .045, 6, "hub")
        for c in ROLLERS:
            w(c, .83, .905, .103, .103, 8, "roller35", "Return rollers")
            w(c, .69, .765, .103, .103, 8, "roller35")
        for c, r, mat, note in ((SP, .262, "sprocket35", "Sprocket"), (ID, .250, "sprocket35", "Idler")):
            w(c, .855, .88, r, r, 12, mat, note)
            w(c, .73, .755, r, r, 12, mat)
            w(c, .755, .855, .15, .15, 8, "dark")
            w(c, .88, .985, .17, .285, 16, "flare35", "Discs outside of the track")
            w(c, .985, 1.0, .285, .31 if c is SP else .285, 16, "flare35", rim=1)
            w(c, 1.0, 1.02, .13, .10, 8, "hub35")

    t.section("rightTrackWheelModels")
    wheels(1)
    t.section("leftTrackWheelModels")
    wheels(-1)
    tr = path()
    pitch = length(tr) * U / LINKS
    # ------------------------------------------------------------------ track link, left side: inwards is +z, the wheels are at -y (see Model.links)
    t.section("fancyTrackModel")
    w, h = 2.56, pitch / 2 - .04
    link = lambda q, mat, note="": add(Part(q, mat, 1), note)
    prism = lambda x0, x1, x2, x3, y0, y1, z0, z1: [(x0, y0, z0), (x1, y0, z0), (x2, y1, z0), (x3, y1, z0), (x0, y0, z1), (x1, y0, z1), (x2, y1, z1), (x3, y1, z1)]
    link(prism(-h, h, h - .12, .12 - h, -.30, .18, -w, w), "link", "Track link: plate, bar that grips the ground, guide horn")
    link(prism(-.30, .30, .16, -.16, .18, .52, -w + .1, w - .1), "linkbar")
    link(prism(-.16, .16, .45, -.45, -1.25, -.28, -.28, .28), "horn")
    return SimpleNamespace(kind=kind, tank=t, parts=t.parts(), mg=MG, muzzle=1.628, cupola=(CX, CZ), states=(EARLY, LATE), low=B, slit=(2.06, 2.06), crease=-.455, plates=("Side of the crew compartment",),
                           number=(-.42, 1.735, .50), marks=((-1, (.62, 1.335, .075)), (1, (.02, 1.30, .085))), hull_number=((-1, (-.37, 1.35, .25)), (1, (-.45, 1.335, .27))), path=tr, pitch=pitch, links=lambda: t.links(tr, pitch, TZ))


def length(pts):
    P = np.array(pts + pts[:1])
    return np.hypot(*np.diff(P, axis=0).T).sum()


def path():
    """Path of the track from front to rear over the ground and back over the return rollers."""
    pts = []

    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    gy, w = WY - WR - TH, WR + TH
    low = lambda c, a: (c[0] + w * np.cos(np.radians(a)), c[1] + w * np.sin(np.radians(a)))
    up = [(x, y + .103 + TH) for x, y in ROLLERS]
    front = [low(FIXED, a) for a in (-28, -50)]
    rear = low((AX[-1], WY), -118)
    r = .262 + TH
    i = .250 + TH
    pts += arc(ID, i, tan(ID, i, up[0], -1) % 360, (tan(ID, i, front[0], 1) + 180) % 360 - 180, 10)
    pts += front + [low((AX[0], WY), -62), (AX[0], gy), (AX[-1], gy), low((AX[-1], WY), -104), rear]
    pts += arc(SP, r, tan(SP, r, rear, -1) % 360 - 360, tan(SP, r, up[-1], 1) % 360 - 360, 10)
    for a, b in zip(up[::-1], up[-2::-1]):
        sag = .012 * (b[0] - a[0]) ** 2
        pts += [a] + [(a[0] + (b[0] - a[0]) * v, a[1] + (b[1] - a[1]) * v - sag * 4 * v * (1 - v)) for v in (.25, .5, .75)]
    return [(float(x), float(y)) for x, y in pts + [up[0]]]


if __name__ == "__main__":
    v = build()
    v.tank.report(ignore=("rod",))
    print("track", round(length(v.path), 3), "m, pitch", round(v.pitch / U, 4), "m, links per side", round(len(v.links()) / 3 / 2, 1))
