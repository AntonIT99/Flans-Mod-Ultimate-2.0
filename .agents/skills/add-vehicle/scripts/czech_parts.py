"""Parts that the Pz.Kpfw. 35(t) and 38(t) and the vehicles built from the 38(t) share: machine gun, track links, leaf springs, the run of a track."""
import numpy as np

from vehicle_kit import Part

LR = (-1, 1)


def machine_gun(t, p):
    """Ball and barrel of an MG 37(t) at p, in metres, like the handheld one of the pack: cooling fins, a flash cone, and a trough of armour below."""
    t.cyl(p, p + (.035, 0, 0), .10, .092, 8, "cast", "Ball")
    t.cyl(p + (.035, 0, 0), p + (.075, 0, 0), .092, .055, 8, "cast")
    t.side([(p[0] + .06, p[1] - .055), (p[0] + .27, p[1] - .045), (p[0] + .31, p[1] - .005), (p[0] + .06, p[1] - .005)], p[2] - .04, p[2] + .04, "paint", "MG 37(t)")
    t.cyl(p + (.05, .012, 0), p + (.33, .012, 0), .022, .022, 6, "fins", flat=1)
    t.cyl(p + (.33, .012, 0), p + (.43, .012, 0), .016, .016, 6, "fins", flat=1)
    t.cyl(p + (.43, .012, 0), p + (.495, .012, 0), .012, .019, 6, "blued", flat=1)
    t.rod(p + (.365, .012, 0), p + (.365, .066, 0), .014, "blued")


def spare_links(t, c, along, out, n, wide=.293, step=.104, horns=.085, **extra):
    """A row of n spare links with the middle c: along is the direction of the row, out points away from the armour."""
    c, along, out = (np.array(v, float) / (1 if i == 0 else np.linalg.norm(v)) for i, v in enumerate((c, along, out)))
    across = np.cross(along, out)
    t.rod(c - along * n * step / 2 + out * .02, c + along * n * step / 2 + out * .02, wide, "links38", "Spare links", up=out, h=.03, row=along, across=across, middle=c,
          step=step, count=n, **extra)
    for i in range(n):
        q = c + along * step * (i - (n - 1) / 2)
        for z in LR if horns else (0,):
            t.rod(q + across * z * horns + out * .035, q + across * z * horns + out * .10, .022 if horns else .05, "sparehorn", up=along, h=.05, **extra)


def leaf_springs(t, s, m, hull, out=0., up=0.):
    """A pair of leaf springs of the 38(t) with the arms of its two wheels on side s, its bracket in the middle m. hull: where the bracket meets the hull;
    out and up: how far all of it lies further out and higher than on the tank."""
    def side(outline, z0, z1, material, note):
        t.side([(x, y + up) for x, y in outline], min(s * z0, s * z1), max(s * z0, s * z1), material, note)

    side([(m - .15, .35), (m + .15, .35), (m + .07, .60), (m - .07, .60)], hull, .82 + out, "cast", "Brackets of the springs")
    side([(m - .07, .56), (m + .07, .56), (m + .07, .695), (m - .07, .695)], hull, .835 + out, "cast", "")
    for k in LR:
        o = [(m, .585), (m + k * .25, .57), (m + k * .25, .645), (m, .675)], [(m + k * .25, .57), (m + k * .50, .51), (m + k * .50, .54), (m + k * .25, .645)]
        for q in o:
            side(q if k > 0 else [q[1], q[0], q[3], q[2]], .73 + out, .82 + out, "spring", "Leaf springs")
        side([(m + k * .20, .33), (m + k * .44, .345), (m + k * .44, .49), (m + k * .20, .47)][::1 if k > 0 else -1], .755 + out, .80 + out, "cast", "Arms of the wheels")


def track_link(t, half, horns=1.36):
    """A link of 104 mm, left side: inwards is +z, the wheels are at -y (see Model.links). half: half of its width in units; horns: how far they stand from the middle."""
    link = lambda q, mat, note="": t.add(Part(q, mat, 1), note)
    prism = lambda x0, x1, x2, x3, y0, y1, z0, z1: [(x0, y0, z0), (x1, y0, z0), (x2, y1, z0), (x3, y1, z0), (x0, y0, z1), (x1, y0, z1), (x2, y1, z1), (x3, y1, z1)]
    link(prism(-.80, .80, .68, -.68, -.32, .16, -half, half), "link", "Track link: plate, bar that grips the ground, two guide horns")
    link(prism(-.34, .34, .18, -.18, .16, .56, -half + .1, half - .1), "linkbar")
    for z in (-horns, horns):
        link(prism(-.16, .16, .46, -.46, -1.35, -.30, z - .14, z + .14), "horn")


def arc(c, r, a0, a1, n):
    """n points of the track around a wheel with the middle c, angles in degrees."""
    return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]


def tangent(c, r, p, sg):
    """Angle at which a straight run to or from p touches the wheel."""
    d = np.array(p) - c
    return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))


def sagging(a, b, k=.012):
    """a and three points on the way to b, between which the track hangs down."""
    sag = k * (b[0] - a[0]) ** 2
    return [a] + [(a[0] + (b[0] - a[0]) * v, a[1] + (b[1] - a[1]) * v - sag * 4 * v * (1 - v)) for v in (.25, .5, .75)]
