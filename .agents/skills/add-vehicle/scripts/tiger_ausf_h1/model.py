"""Pz.Kpfw. VI Ausf. H1 as built in February 1943, in metres: x forward from the turret axis, y above the ground, z to the right.

Dimensions follow the surveys on tiger1.info, fittings the Tiger 250122. Run this file to print the box count, size and links.
"""
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from vehicle_kit import Model, Part

tank = Model(units=16., ground=-10.)
U, G, sec = tank.U, tank.G, tank.sections
add, P8, box, side, plan, rod, cyl = tank.add, tank.corners, tank.box, tank.side, tank.plan, tank.rod, tank.cyl
LR = (-1, 1)
PITCH = 2.08  # length of a track link in units, 130 mm

# ------------------------------------------------------------------ hull
# half width of the lower hull and of the superstructure
HW = .96
SW = 1.57
side([(-2.36, .47), (2.42, .47), (2.311, 1.419), (-2.60, 1.30)], -HW, HW, note='Lower hull')
side([(2.42, .47), (2.806, .662), (3.093, 1.28), (2.311, 1.419)], -HW, HW, note='Nose')
side([(-2.60, .70), (-2.36, .47), (-2.36, 1.32), (-2.70, 1.32)], -HW, HW)
side([(-2.70, 1.26), (2.311, 1.419), (2.25, 1.80), (-2.785, 1.80)], -SW, SW, note='Superstructure')
side([(2.12, 1.80), (2.25, 1.80), (2.2425, 1.852), (2.20, 1.852)], -SW, SW)
box(-2.80, -2.70, 1.79, 1.826, -SW, SW)
for s in LR:
    side([(2.76, .78), (3.05, .93), (3.12, 1.14), (3.00, 1.25)], min(s*.955, s*.87), max(s*.955, s*.87), note='Towing eyes')
    rod((3.07, 1.09, s*.80), (3.07, 1.09, s*1.02), .07, 'steel')
    rod((3.10, 1.07, s*.82), (3.12, .88, s*.82), .055, 'steel', h=.22)
    # track guards: hinged front, straight sides, rear
    z0, z1 = s*HW, s*SW
    # front: bends down over the sprocket
    F = ((2.27, 1.435), (3.00, 1.285), (3.055, 1.13))
    K = .025
    for (x, y), (u, v) in zip(F, F[1:]):
        side([(x, y), (u, v), (u, v+K), (x, y+K)] if u-x>.1 else [(x-.02, y+.01), (u-.02, v), (u, v+.01), (x, y+K)], min(z0, z1), max(z0, z1), 'guard', 'Track guards')
        a = [(x, y), (u, v), (u, v+K), (x, y+K)] if u-x>.1 else [(x-.02, y+.01), (u-.02, v), (u, v+.01), (x, y+K)]
        if u-x>.1:
            add(P8([(p, q, z1) for p, q in a]+[(p-(.10 if p>2.9 else 0), q-.06, s*1.84) for p, q in a], 'guard'))
    a = [(-2.72, 1.30), (2.25, 1.46), (2.25, 1.485), (-2.72, 1.325)]
    add(P8([(x, y, z1) for x, y in a]+[(x, y-.125, s*1.8525) for x, y in a], 'guard'))
    a = [(-2.70, 1.32), (2.23, 1.48), (2.23, 1.545), (-2.70, 1.385)]
    add(P8([(x, y, z1) for x, y in a]+[(x, y, s*1.59) for x, y in a], 'guard'))
    a = [(-3.08, .77), (-2.71, 1.27), (-2.71, 1.30), (-3.10, .79)]
    side(a, min(s*1.03, z1), max(s*1.03, z1), 'guard')
    add(P8([(x, y, z1) for x, y in a]+[(x+(.10 if x<-3 else 0), y-(.10 if x>-3 else -.02), s*1.79) for x, y in a], 'guard'))
# driver's plate
box(2.27, 2.41, 1.53, 1.62, -.82, -.24, note="Driver's visor")
box(2.25, 2.375, 1.62, 1.645, -.70, -.36, 'hole')
box(2.24, 2.40, 1.645, 1.75, -.82, -.24)
cyl((2.24, 1.60, .577), (2.38, 1.62, .577), .21, .15, 8, 'cast', 'Ball mount of the bow MG')
for s in LR:
    rod((2.17, 1.80, s*1.33), (2.17, 1.90, s*1.33), .05, 'paint', 'Headlights')
    cyl((2.10, 1.965, s*1.33), (2.16, 1.965, s*1.33), .05, .09, 8, 'lamp')
    cyl((2.16, 1.965, s*1.33), (2.22, 1.965, s*1.33), .09, .09, 8, 'lamp', lens=1)
# roof of the crew compartment
for s, x, z in ((1, 1.63, .86), (-1, 1.63, -.86)):
    cyl((x, 1.80, z), (x, 1.845, z), .27, .255, 12, 'paint', 'Hatches', flat=1)
    rod((x-.02, 1.86, z-.10), (x-.02, 1.86, z+.10), .03, 'steel')
    box(x+.08, x+.21, 1.84, 1.90, z-.07, z+.07)
cyl((1.95, 1.80, 0), (1.95, 1.87, 0), .17, .14, 8, 'paint', 'Ventilator')
def tool(a, b, head, hw, hl, mat='steel'):
    rod(a, b, .035, 'wood', 'Tools')
    a, b = np.array(a), np.array(b)
    d = (b-a)/np.linalg.norm(b-a)
    rod(b-d*hl/2, b+d*hl/2, hw, mat, h=.045)
# shovel
tool((1.83, 1.825, -.52), (1.83, 1.825, .12), 0, .17, .24)
# sledge
tool((2.02, 1.825, -1.10), (2.02, 1.825, -.42), 0, .09, .13)
box(1.72, 2.02, 1.80, 1.90, .27, .50, 'block', 'Jack block')
# shovel on the glacis
tool((2.42, 1.465, -.05), (2.98, 1.365, -.05), 0, .20, .25)
box(1.10, 1.55, 1.80, 1.86, 1.32, 1.46, note='Fire extinguisher and cutters', mat='tool')
rod((.35, 1.83, -1.50), (1.25, 1.83, -1.50), .05, 'steel')
# towing cables on the roof edges, track cable on the left wall
for s in LR:
    for r, pts in enumerate(([(1.55, 1.40), (.10, 1.42), (-1.70, 1.42), (-2.25, 1.33), (-2.40, 1.12), (-2.25, .90)], [(1.45, 1.22), (.20, 1.24), (-.95, 1.30), (-1.75, 1.05), (-2.1, .74)])):
        for a, b in zip(pts, pts[1:]):
            rod((a[0], 1.825, s*a[1]), (b[0], 1.825, s*b[1]), .045, 'cable', 'Towing cables')
        x, z = pts[0]
        rod((x, 1.825, s*z), (x+.20, 1.825, s*z), .10, 'eye', h=.045)
    for x in (.62, -.35):
        box(x-.025, x+.025, 1.80, 1.865, min(s*1.19, s*1.47), max(s*1.19, s*1.47), 'steel')
rod((-2.1, 1.735, -1.575), (2.05, 1.735, -1.575), .035, 'cable', 'Track cable')
rod((-2.0, 1.70, -1.575), (1.8, 1.70, -1.575), .035, 'cable')
for x, z in ((1.74, 1.49), (1.74, -1.49), (-.94, -1.50), (-2.82, 1.56), (-2.82, -1.56)):
    rod((x, 1.80, z), (x+.03*(1 if x>0 else -1), 1.94, z*1.02), .105, 'steel', 'S-mine dischargers')
# engine deck
box(-2.62, -1.28, 1.80, 1.835, -.52, .52, note='Engine deck')
cyl((-1.90, 1.835, 0), (-1.90, 1.89, 0), .24, .19, 8, 'paint')
box(-2.58, -2.32, 1.835, 1.86, -.17, .17)
for s in LR:
    box(-1.93, -1.27, 1.80, 1.835, min(s*.56, s*1.30), max(s*.56, s*1.30), 'grille')
    box(-2.68, -2.30, 1.80, 1.83, min(s*.56, s*1.30), max(s*.56, s*1.30), 'grille')
    cyl((-2.115, 1.80, s*.86), (-2.115, 1.85, s*.86), .085, .075, 6, 'steel')
    rod((-2.42, 1.85, s*.50), (-2.18, 1.85, s*.50), .05, 'paint')
rod((-1.10, 1.80, -1.10), (-1.10, 1.92, -1.10), .09, 'paint', 'Aerial')
rod((-1.10, 1.92, -1.10), (-1.10, 3.75, -1.10), .02, 'rod')
# Feifel air filters: twin cyclones with conical bins on each rear corner, hoses to the engine deck
for s in LR:
    for z in (1.10, 1.41):
        cyl((-2.93, 1.61, s*z), (-2.99, 1.95, s*z), .145, .145, 8, 'filter', 'Feifel air filters')
        cyl((-2.92, 1.46, s*z), (-2.93, 1.61, s*z), .06, .14, 8, 'filter')
    q = [(-3.06, 1.615), (-2.80, 1.615), (-2.86, 1.945), (-3.12, 1.945)]
    side(q, min(s*1.10, s*1.41), max(s*1.10, s*1.41), 'filter')
    box(-2.90, -2.72, 1.70, 1.80, min(s*1.02, s*1.49), max(s*1.02, s*1.49))
    for k, (z0, z1) in enumerate(((.78, .52), (.70, .40))):
        rod((-2.95+.05*k, 1.70+.14*k, s*.98), (-2.93+.10*k, 1.90, s*z0), .10, 'hose')
        rod((-2.93+.10*k, 1.90, s*z0), (-2.10, 1.91, s*(z1-.02)), .10, 'hose')
    rod((-2.12, 1.90, s*.40), (-1.36, 1.90, s*.14), .27, 'paint', h=.09)
# rear plate
for s in LR:
    # the silencers lean with the rear plate
    z = s*.377
    X = lambda y:-2.93-(y-1.78)*.168
    cyl((X(.95), .95, z), (X(1.86), 1.86, z), .125, .125, 8, 'exhaust', 'Exhausts', flat=1)
    rod((X(1.86), 1.86, z), (X(1.96)-.03, 1.96, z), .12, 'exhaust')
    e = ((.13, -.25), (-.08, -.25), (-.215, -.115), (-.215, .115), (-.08, .25), (.13, .25))
    i = ((.13, -.225), (-.07, -.225), (-.19, -.105), (-.19, .105), (-.07, .225), (.13, .225))
    # sheet metal shroud, open to the hull
    for k in range(5):
        q = []
        for a in (e, i):
            q += [(X(y)+a[n][0], y, z+a[n][1]) for n, y in ((k, .86), (k+1, .86), (k+1, 1.985), (k, 1.985))]
        add(P8(q, 'shroud'), 'Exhaust shrouds')
    box(-2.98, -2.62, .84, 1.02, z-.17, z+.17, 'cast')
    rod((-2.60, .83, s*.80), (-2.76, .83, s*.80), .13, 'cast', 'Rear fittings')
    rod((-2.70, .98, s*.92), (-2.92, .98, s*.92), .05, 'paint', h=.26)
    rod((-2.92, .99, s*.82), (-2.92, .99, s*1.0), .07, 'steel')
cyl((-2.69, 1.22, 0), (-2.79, 1.22, 0), .13, .12, 8, 'paint')
box(-2.78, -2.62, .80, .90, -.33, .33, 'steel')
box(-2.96, -2.72, 1.24, 1.44, -1.50, -1.05, note='Track tool box')
box(-2.98, -2.72, 1.44, 1.47, -1.52, -1.03)
rod((-2.84, 1.18, .62), (-2.84, 1.18, 1.12), .15, 'steel', 'Jack')
rod((-2.84, 1.18, 1.10), (-2.84, 1.18, 1.20), .21, 'steel')
rod((-2.83, 1.36, 1.16), (-2.83, 1.36, 1.46), .12, 'lamp2')
# ------------------------------------------------------------------ turret
tank.section('turretModel')
B, R = 1.81, 2.625
rr = 1.16
an = np.radians((12, 36, 60, 81))
cuts = [(-rr*np.cos(a)*1.012, -rr*np.sin(a)*1.012, rr*np.sin(a)*1.012) for a in an]+[(.325, -1.107, 1.116)]
for (x0, a0, b0), (x1, a1, b1) in zip(cuts, cuts[1:]):
    plan([(x0, a0), (x1, a1), (x1, b1), (x0, b0)], B, R, note='Turret, one bent plate', tw=1)
# the front is wider on the left
f = lambda x:(-1.107+(x-.325)*.252, 1.116-(x-.325)*.36)
a, b = f(1.23)
plan([(.325, -1.107), (1.23, a), (1.23, b), (.325, 1.116)], B, R, y1f=2.484, tw=1)
c, d = f(1.335)
add(P8([(1.23, B, a), (1.25, B+.03, c), (1.335, 2.20, c), (1.23, 2.484, a), (1.23, B, b), (1.25, B+.03, d), (1.335, 2.20, d), (1.23, 2.484, b)], 'paint'), tw=1)
CX, CZ = -.47, -.54
cyl((CX, R-.02, CZ), (CX, 2.89, CZ), .435, .425, 12, 'cupola', "Commander's drum cupola")
box(-.18-.25, -.18+.25, R-.01, 2.65, .65-.27, .65+.27, note="Loader's hatch")
cyl((-.72, R-.01, .48), (-.72, 2.675, .48), .17, .15, 8, 'paint', 'Ventilator')
for x, z in ((.95, .60), (.95, -.72), (-1.07, .0)):
    box(x-.06, x+.06, 2.44 if x>0 else 2.60, 2.62 if x>0 else 2.69, z-.035, z+.035, note='Lifting lugs')
for s in LR:
    x = .80
    z = f(x)[0 if s<0 else 1]
    box(x-.12, x+.05, 2.20, 2.36, min(z-s*.02, z+s*.045), max(z-s*.02, z+s*.045), 'slit', 'Vision slits')
def radial(ang, y, r, d, n, mat, note):
    a = np.radians(ang)
    v = np.array((-np.cos(a), 0, np.sin(a)))
    p = v*(rr-.02)+np.array((0, y, 0))
    return cyl(p, p+v*(d+.02), r, r*.94, n, mat, note), v, p
radial(-45, 2.21, .18, .05, 10, 'cast', 'Pistol port')
_, v, p = radial(45, 2.265, .27, .05, 12, 'hatch', 'Escape hatch')
rod(p+v*.09+(0, -.27, 0), p+v*.09+(0, .27, 0), .06, 'steel')
# baggage bin: one shell of 1560 mm radius that follows the turret, notched around the rear lug
def arc(r, a):
    a = np.radians(a)
    return (-r*np.cos(a), r*np.sin(a))
for s in LR:
    o, i = (arc(1.56, s*5.5), arc(1.56, s*27)), (arc(1.14, s*5.5), arc(1.14, s*30))
    q = [o[0], i[0], i[1], o[1]] if s>0 else [o[1], i[1], i[0], o[0]]
    plan(q, 1.95, 2.565, 'bin', 'Baggage bin', y1f=2.60)
    lid = [(q[0], 2.565), (q[1], 2.60), (q[1], 2.63), (q[0], 2.595), (q[3], 2.565), (q[2], 2.60), (q[2], 2.63), (q[3], 2.595)]
    add(P8([(x*1.012, y, z*(1.03 if abs(z)>.4 else 1)) for (x, z), y in lid], 'binlid'))
box(-1.556, -1.12, 1.95, 2.39, -.15, .15, 'bin')
box(-1.556, -1.31, 2.39, 2.59, -.15, .15, 'bin')
rod((-1.12, 2.50, 0), (-1.26, 2.50, 0), .09, 'steel')
# smoke candle dischargers
for s in LR:
    z = f(.72)[0 if s<0 else 1]
    box(.67, .90, 2.32, 2.38, min(z, z+s*.11), max(z, z+s*.11), 'steel', 'Smoke candle dischargers')
    for k in range(3):
        o = np.array((.655+.085*k, 2.545-.085*k, z+s*(.09+.045*k)))
        cyl(o, o+np.array((.15, .085, s*.05)), .05, .055, 6, 'smoke')
tank.section('turretDoorCloseModel')
cyl((CX, 2.89, CZ), (CX, 2.955, CZ), .33, .31, 12, 'lid', "Hatch covers, closed", flat=1)
box(-.18-.21, -.18+.21, 2.65, 2.685, .65-.23, .65+.23, 'lid')
rod((-.18, 2.715, .50), (-.18, 2.715, .68), .03, 'steel')
tank.section('turretDoorOpenModel')
cyl((CX+.02, 3.22, CZ-.40), (CX+.02, 3.22, CZ-.45), .31, .33, 12, 'lid', 'Hatch covers, open', flat=1)
box(.06, .10, 2.65, 3.05, .65-.23, .65+.23, 'lid')
box(CX-.27, CX+.27, 2.885, 2.895, CZ-.27, CZ+.27, 'hole')
box(-.37, .01, 2.648, 2.655, .45, .85, 'hole')
# ------------------------------------------------------------------ gun
# trunnions
TX, TY = 1.18, 2.195
tank.section('barrelModel')
# wider on the gunner's side
for y in ((-.275, -.255, -.13, -.13), (-.13, -.13, .13, .13), (.13, .13, .255, .275)):
    xf = (1.36, 1.40) if y[0]<-.2 else (1.40, 1.40) if y[0]<0 else (1.40, 1.36)
    side([(1.27, TY+y[0]), (xf[0], TY+y[1]), (xf[1], TY+y[2]), (1.27, TY+y[3])], -.845, .735, 'cast', 'Mantlet')
side([(1.39, TY-.22), (1.45, TY-.18), (1.45, TY+.18), (1.39, TY+.22)], -.34, .36, 'cast')
side([(1.38, TY-.02), (1.47, TY), (1.47, TY+.15), (1.38, TY+.17)], -.60, -.36, 'sight')
cyl((1.44, TY, 0), (1.53, TY, 0), .20, .18, 8, 'cast')
cyl((1.53, TY, 0), (2.27, TY, 0), .1625, .1625, 8, 'paint', 'Sleeve')
cyl((2.27, TY, 0), (2.32, TY, 0), .1625, .135, 8, 'paint')
cyl((1.39, TY+.07, .455), (1.47, TY+.07, .455), .08, .055, 6, 'cast', 'Coaxial MG 34')
rod((1.45, TY+.07, .455), (1.63, TY+.07, .455), .045, 'gun')
tank.section('animBarrelModel')
cyl((2.24, TY, 0), (3.06, TY, 0), .120, .120, 8, 'paint', '8.8 cm KwK 36 L/56')
cyl((3.06, TY, 0), (3.15, TY, 0), .120, .080, 8, 'paint')
cyl((3.15, TY, 0), (4.68, TY, 0), .078, .068, 8, 'paint')
cyl((4.66, TY, 0), (4.76, TY, 0), .086, .086, 8, 'brake', 'Muzzle brake')
cyl((4.76, TY, 0), (4.83, TY, 0), .086, .108, 8, 'brake')
cyl((4.905, TY, 0), (4.985, TY, 0), .148, .146, 8, 'brake')
cyl((5.10, TY, 0), (5.195, TY, 0), .120, .108, 8, 'brake')
for t in LR:
    for x0, x1, a, b in ((4.82, 4.91, .095, .122), (4.98, 5.11, .112, .105)):
        side([(x0, TY+t*a-.02), (x1, TY+t*b-.02), (x1, TY+t*b+.02), (x0, TY+t*a+.02)], -.075, .075, 'brake')
box(4.80, 5.20, TY-.10, TY+.10, -.012, .012, 'hole')
# ------------------------------------------------------------------ bow machine gun
tank.section('gunModel')
MG = np.array((2.33, 1.62, .577))
cyl(MG-(.02, 0, 0), MG+(.11, 0, 0), .125, .075, 8, 'cast', 'Ball')
rod(MG+(.10, 0, 0), MG+(.33, 0, 0), .05, 'gun', 'MG 34')
rod(MG+(.33, 0, 0), MG+(.36, 0, 0), .036, 'gun')
# ------------------------------------------------------------------ running gear
# idler: the survey gives the pivot of its crank at (-2.337,.67), the axle lies behind and below it
AX = [1.90-.515*i for i in range(8)]
WY = .50
SP = (2.618, .80)
ID = (-2.41, .58)
def wheels(s, ref):
    out = []
    # z0 to z1 outwards, both from the middle of the tank
    def w(c, z0, z1, r0, r1, n, mat, note=None):
        ps = cyl((c[0], c[1], s*z0), (c[0], c[1], s*z1), r0, r1, n, mat, note, up=(0, 1, 0))
        out.extend(ps)
        return ps
    for i, x in enumerate(AX):
        c = (x, WY)
        if i%2==0:
            w(c, 1.681, 1.782, .40, .40, 16, 'tyre', 'Road wheels')
            w(c, 1.21, 1.41, .40, .40, 8, 'drum')
        else:
            w(c, 1.563, 1.663, .40, .40, 12, 'tyre2')
            w(c, 1.083, 1.183, .40, .40, 8, 'drum')
    w(SP, 1.50, 1.56, .425, .425, 12, 'sprocket', 'Sprocket')
    w(SP, 1.10, 1.50, .27, .27, 8, 'dark')
    w(SP, 1.05, 1.11, .425, .425, 12, 'sprocket')
    w(SP, 1.56, 1.64, .24, .16, 8, 'hub2')
    w(ID, 1.47, 1.55, .35, .35, 12, 'idler', 'Idler')
    w(ID, 1.55, 1.60, .11, .09, 6, 'hub')
    w(ID, 1.08, 1.47, .14, .14, 6, 'dark')
    w(ID, 1.09, 1.17, .35, .35, 12, 'idler')
    return out
tank.section('rightTrackWheelModels')
wr = wheels(1, None)
tank.section('leftTrackWheelModels')
wl = wheels(-1, None)
# ------------------------------------------------------------------ track link, left side: inwards is +z, the wheels are at -y (see Model.links)
tank.section('fancyTrackModel')
def L8(x0, x1, y0, y1, z0, z1, t, mat):
    add(Part([(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], mat, 1))
g = .12
w = 5.8
q = [(-1.04+g, -.72, -w), (1.04-g, -.72, -w), (.82, .88, -w+.5), (-.82, .88, -w+.5), (-1.04+g, -.72, w), (1.04-g, -.72, w), (.82, .88, w-.5), (-.82, .88, w-.5)]
add(Part(q, 'link', 1), 'Track link: the narrow outer face is the web that grips the ground')
for z in (3.46, -.2):
    q = [(-.25, -2.2, z-.14), (.25, -2.2, z-.14), (.6, -.6, z-.3), (-.6, -.6, z-.3), (-.25, -2.2, z+.14), (.25, -2.2, z+.14), (.6, -.6, z+.3), (-.6, -.6, z+.3)]
    add(Part(q, 'horn', 1))
# ------------------------------------------------------------------ track path
TZ = 1.411
TH = .045
def path(idler=.35):
    """idler: radius of the idler in metres"""
    pts = []
    arc = lambda c, r, a0, a1, n:[(c[0]+r*np.cos(np.radians(a)), c[1]+r*np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]
    # angle at which a straight run to or from p touches the wheel
    def tan(c, r, p, sg):
        d = np.array(p)-c
        return np.degrees(np.arctan2(d[1], d[0])+sg*np.arccos(r/np.hypot(*d)))
    top = WY+.4+TH
    gy = WY-.4-TH+.004
    g0, g1 = (AX[0]+.10, gy), (AX[-1]-.10, gy)
    u = (AX[7]+.02, top+.012)
    v = (2.22, top+.13)
    pts += arc(SP, .414, tan(SP, .414, v, -1)%360, (tan(SP, .414, g0, 1)+180)%360-180, 9)
    pts += [g0, g1]
    a, b = tan(ID, idler+TH, g1, -1)%360-360, tan(ID, idler+TH, u, 1)%360-360
    # the upper run lies on the wheels and sags between them
    pts += arc(ID, idler+TH, a, b, 10)+[u, (AX[6], top+.004)]
    for i in (5, 4, 3, 2, 1):
        pts += [((AX[i]+AX[i+1])/2, top-.012), (AX[i], top+.004)]
    return pts+[(AX[0]+.05, top+.045), v]
TR = path()
parts = tank.parts()

def links():
    return tank.links(TR, PITCH, TZ)

if __name__ == '__main__':
    tank.report(ignore=('rod',))
    print('links per side', round(len(links()) / len(sec['fancyTrackModel']) / 2, 1))
