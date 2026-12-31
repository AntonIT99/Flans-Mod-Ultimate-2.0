"""Pz.Kpfw. IV Ausf. J in two states that share one model: "early" as built in June 1944, "late" as built in December 1944.

Built from the Ausf. H of panzer_iv_ausf_h: this file removes what had gone by then and adds the rest. A part of one state only has its name in
`only`; the skins of the other state leave it transparent. Same coordinates as the H. Run this file to print the box count, size and links.
"""
import importlib.util
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
spec = importlib.util.spec_from_file_location("panzer_iv_h", HERE.parent / "panzer_iv_ausf_h/model.py")
h = importlib.util.module_from_spec(spec)
spec.loader.exec_module(h)

tank, U, G, sec, LR = h.tank, h.U, h.G, h.sec, h.LR
TX, TY, TZ, TZ0, MG, PITCH, TR, CX, CZ, R = h.TX, h.TY, h.TZ, h.TZ0, h.MG, h.PITCH, h.TR, h.CX, h.CZ, h.R
add, P8, box, side, rod, cyl, sbox, spare = tank.add, tank.corners, tank.box, tank.side, tank.rod, tank.cyl, h.sbox, h.spare
EARLY, LATE = "early", "late"


# ------------------------------------------------------------------ what the H had and the Ausf. J had no longer
def centre(p):
    c = (p.P.min(0) + p.P.max(0)) / 2
    return np.array((c[0], c[1] - G, c[2])) / U


GONE = {"Silencer of the generator", "Cover of the signal port"}  # no motor for the turret; no pistol and signal ports after May 1944
ONLY_EARLY = {"Silencer", "Towing eyes", "Spare road wheels", "Ventilator"}
gone = 0
for k in sec:
    keep = []
    for p in sec[k]:
        c = centre(p)
        if p.note in GONE or p.mat in ("filter", "hose") or k == "turretDoorOpenModel" and p.mat == "lid":
            gone += 1
            continue
        if p.note in ONLY_EARLY or p.mat in ("exhaust", "roller") or p.mat == "dark" and .8 < c[1] < .95 \
                or p.mat == "cast" and c[0] < -2.2 and .86 < c[1] < .94 or p.mat == "steel" and c[0] > 2.9 and c[1] < .8:
            p.only = EARLY
        keep.append(p)
    sec[k][:] = keep
assert gone == 22, gone  # boxes

# ------------------------------------------------------------------ hull
tank.section("bodyModel")
# side plates drawn out beyond nose and tail, with a hole for the shackle
for s in LR:
    z0, z1 = min(s * .895, s * .935), max(s * .895, s * .935)
    side([(2.70, .56), (2.93, .62), (2.99, .80), (2.80, .92)], z0, z1, "paint", "Side plates with towing holes", only=LATE)
    side([(-2.31, .56), (-2.10, .52), (-2.10, .84), (-2.31, .78)], z0, z1, "paint", only=LATE)
    for x, y in ((2.905, .755), (-2.255, .675)):
        cyl((x, y, s * .89), (x, y, s * .94), .04, .04, 6, "hole", only=LATE)
# two upright flame-damping exhausts in place of the silencer
for z in (-.225, .553):
    box(-2.47, -2.15, .80, .955, z - .08, z + .08, "exhaust", "Flame-damping exhausts", only=LATE)
    cyl((-2.35, .94, z), (-2.41, 1.40, z), .065, .062, 8, "exhaust", up=(0, 0, 1), only=LATE)
    cyl((-2.4095, 1.398, z), (-2.411, 1.408, z), .045, .045, 6, "hole", up=(0, 0, 1), only=LATE)
# spare links in the place of the air pre-cleaner, and hung on driver's plate and turret
for x in (-.42, 0, .42):
    rod((x - .20, 1.41, 1.245), (x + .20, 1.41, 1.245), .32, "spare", "Spare links on the right side", up=(0, 0, 1), h=.05)
    for y in (1.33, 1.49):
        rod((x, y, 1.26), (x, y, 1.33), .06, "sparehorn", h=.045)
rod((-.64, 1.245, 1.25), (.64, 1.245, 1.25), .06, "steel")
plate = np.array((-.075, .295, 0))  # along the driver's plate upwards
for z in (-.77, .18):
    spare((1.975, 1.415, z), plate, (.97, .24, 0), 2, wide=.33, step=.125)
# fire extinguisher on the left track guard, in front of the tools
cyl((1.60, 1.31, -1.33), (1.90, 1.31, -1.33), .055, .055, 6, "tool", "Fire extinguisher", flat=1)

# ------------------------------------------------------------------ skirts of the late tank: wire mesh in frames, hung on a tube
SKX = (-2.30, -1.12, .06, 1.24, 2.42)
MESH, PLATES = "mesh", h.PLATES  # the attachments: the early tank usually has plates, the late one mesh
tank.attachment(MESH, {"leftMesh": "leftSkirtModel", "rightMesh": "rightSkirtModel"})
for s in LR:
    tank.section("leftMesh" if s < 0 else "rightMesh")
    for i, (x0, x1) in enumerate(zip(SKX, SKX[1:])):
        t0, t1 = (1.50, 1.60) if i == 0 else (1.60, 1.50) if i == 3 else (1.60, 1.60)
        b0, b1 = (.72, .60) if i == 0 else (.60, .72) if i == 3 else (.60, .60)
        q = [(x0 + .012, b0), (x1 - .012, b1), (x1 - .012, t1), (x0 + .012, t0)]
        add(P8([(x, y, s * z) for z in (1.645, 1.657) for x, y in q], "mesh"), "Wire mesh skirts", plate=i)
        if i:
            rod((x0, 1.58, s * 1.62), (x0, .62, s * 1.62), .03, "paint", up=(0, 0, 1), h=.02)
            w = .94 + (2.01 - x0) * .24 if x0 > .9 else h.SW
            rod((x0, 1.57, s * (w - .02)), (x0, 1.585, s * 1.63), .035, "paint", h=.02)
            rod((x0, 1.25, s * 1.42), (x0, 1.13, s * 1.62), .035, "paint", h=.02)
    for (xa, ya), (xb, yb) in zip(((-2.30, 1.51), (-1.12, 1.61), (1.24, 1.61)), ((-1.12, 1.61), (1.24, 1.61), (2.42, 1.51))):
        rod((xa, ya, s * 1.63), (xb, yb, s * 1.63), .04, "paint", "Tube that carries the mesh", h=.04)

# ------------------------------------------------------------------ turret
tank.section("turretModel")
cyl((.36, 2.20, .275), (.36, 2.262, .275), .10, .10, 8, "paint", "Ventilator with a larger cover", only=LATE)
cyl((.36, 2.262, .275), (.36, 2.29, .275), .155, .150, 8, "paint", only=LATE, flat=1)
cyl((.26, 2.22, .53), (.26, 2.272, .53), .115, .105, 8, "cast", "Close defence weapon", flat=1)
for x, z in ((.005, -.66), (-.30, .466), (.784, .21)):
    y = h.YT(x)
    cyl((x, y - .02, z), (x, y + .02, z), .035, .035, 6, "cast", "Sockets of the winch crane", flat=1)
for s in LR:
    spare((.975, 2.0, s * .59 + TZ0), (-.075, .527, 0), (.99, .14, 0), 3, wide=.33, step=.12)
# hatch cover of the late cupola swings aside instead of up
tank.section("turretDoorOpenModel")
cyl((CX - .02, 2.80, CZ - .34), (CX - .02, 2.80, CZ - .37), .25, .265, 12, "lid", "Hatch covers, open", flat=1, only=EARLY)
cyl((CX - .30, 2.55, CZ - .42), (CX - .30, 2.58, CZ - .42), .265, .25, 12, "lid", flat=1, only=LATE)
rod((CX - .15, 2.53, CZ - .22), (CX - .15, 2.60, CZ - .22), .07, "steel", only=LATE)

# ------------------------------------------------------------------ mount of the machine gun on the cupola: turns round the cupola with the gunner
tank.sections["mountModel"] = []
tank.section("mountModel")
PIVOT = np.array((.27, 2.725, CZ))  # the fork in which the MG 42 pitches
box(CX + .305, CX + .40, 2.505, 2.555, CZ - .09, CZ + .09, "steel", "Mount of the MG 42 on the ring of the cupola")
rod((CX + .36, 2.545, CZ - .055), (CX + .36, 2.61, CZ - .055), .035, "steel")
for t in LR:
    rod((CX + .37, 2.548, CZ + t * .065), (.20, 2.548, CZ + t * .03), .025, "steel")
rod((.19, 2.548, CZ), (.255, 2.585, CZ), .04, "steel")
rod((.255, 2.575, CZ), (.27, 2.675, CZ), .035, "steel", up=(0, 0, 1))
box(.25, .29, 2.665, 2.685, CZ - .035, CZ + .035, "steel")
for t in LR:
    box(.255, .285, 2.68, 2.735, CZ + t * .031 - .005, CZ + t * .031 + .005, "steel")

# ------------------------------------------------------------------ three return rollers a side for the late tank, on the same track path
P = np.array(TR[-(4 * 3 + 1):])[::-1]
for name, s in zip(("leftTrackWheelModels", "rightTrackWheelModels"), LR):
    tank.section(name)
    for x in (1.609, .160, -1.289):
        y = np.interp(-x, -P[:, 0], P[:, 1]) - .121 - h.TH
        for z0, z1, r, n, mat in ((1.22, 1.285, .121, 8, "roller"), (1.12, 1.185, .121, 6, "roller"), (.92, 1.12, .045, 4, "dark")):
            cyl((x, y, s * z0), (x, y, s * z1), r, r, n, mat, "Return rollers", up=(0, 1, 0), only=LATE)

parts = tank.parts()
links = h.links

if __name__ == "__main__":
    tank.report(ignore=("rod",))
    for v in (EARLY, LATE):
        print(v, len(tank.scene(variant=v, attached=[MESH if v == LATE else PLATES])))
