"""Parts that the Panther, the Tiger Ausf. E and the Tiger Ausf. B shared, as functions on a vehicle_kit.Model: positions in metres, N is the normal of the plate below."""
import numpy as np

from camouflage import mix
from markings import bolts
from vehicle_kit import Part

LR = (-1, 1)


def unit(v):
    return np.array(v, float) / np.linalg.norm(v)


def ball_mount(m, c, N):
    """Kugelblende on a sloped plate. Returns the pivot of the machine gun."""
    m.cyl(c - N * .03, c + N * .08, .275, .245, 10, "cast", "Ball mount of the bow MG")
    m.cyl(c + N * .08, c + N * .16, .245, .15, 10, "cast")
    return c + N * .11


def bow_gun(m, mg):
    """The moving ball with its MG 34, for section gunModel."""
    m.cyl(mg - (.02, 0, 0), mg + (.10, 0, 0), .12, .075, 8, "cast", "Ball")
    m.rod(mg + (.09, 0, 0), mg + (.26, 0, 0), .055, "gun", "MG 34")
    m.rod(mg + (.26, 0, 0), mg + (.33, 0, 0), .035, "gun")


def spare_links(m, c, along, out, n=2, wide=.66, step=.15, **extra):
    """n spare links with the middle c: along is the direction of the row, out points away from the armour."""
    c, along, out = np.array(c, float), unit(along), unit(out)
    across = np.cross(along, out)
    q0 = c + out * .035
    m.rod(q0 - along * n * step / 2, q0 + along * n * step / 2, wide, "spare", "Spare links", up=out, h=.05, row=(q0, along, across, n * step), **extra)
    for t in (-.14, .14):
        q = q0 + across * t
        m.rod(q - along * (n * step / 2 - .03), q + along * (n * step / 2 - .03), .04, "sparehorn", up=out, h=.17, **extra)


def fan(m, x, y, z):
    """Fan of the radiators under its grille, on the engine deck at the height y."""
    m.cyl((x, y - .01, z), (x, y + .045, z), .31, .295, 12, "cast", "Fans")
    m.cyl((x, y + .045, z), (x, y + .057, z), .25, .25, 12, "fan", flat=1)


def aa_ring(m, x, y, z, r=.37):
    """Ring of the anti-aircraft machine gun above the periscopes of the commander's cupola."""
    p = [np.array((x + np.cos(t) * r, y, z + np.sin(t) * r)) for t in np.linspace(0, 2 * np.pi, 13)]
    for a, b in zip(p, p[1:]):
        m.rod(a, b, .035, "steel", "Ring of the anti-aircraft machine gun", h=.05)


def aa_mount(m, x, y, z):
    """Arm on the ring of the cupola at x, y, z, in a section mountModel of its own. Returns the fork in which the MG 34 pitches."""
    m.sections["mountModel"] = []
    m.section("mountModel")
    m.box(x + .33, x + .42, y - .03, y + .03, z - .08, z + .08, "steel", "Mount of the MG 34 on the ring of the cupola")
    for t in LR:
        m.rod((x + .40, y - .01, z + t * .06), (x + .60, y - .01, z + t * .03), .03, "steel")
    m.rod((x + .59, y - .02, z), (x + .65, y + .09, z), .04, "steel", up=(0, 0, 1))
    m.box(x + .625, x + .675, y + .085, y + .105, z - .035, z + .035, "steel")
    for t in LR:
        m.box(x + .635, x + .665, y + .10, y + .165, z + t * .031 - .005, z + t * .031 + .005, "steel")
    return np.array((x + .65, y + .15, z))


def cast_cupola(m, x, roof, z, low=.10, high=.065):
    """The commander's cast cupola with seven periscopes of the later Tigers, low and high: heights of its two steps. Returns its top."""
    y = roof + low
    m.cyl((x, roof - .02, z), (x, y, z), .45, .40, 12, "cast", "Commander's cast cupola")
    m.cyl((x, y, z), (x, y + high, z), .295, .285, 12, "cast")
    for i in range(7):
        t = np.radians(i * 360 / 7)
        d = np.array((np.cos(t), 0, np.sin(t)))
        m.rod(np.array((x, y + .03, z)) + d * .27, np.array((x, y + .03, z)) + d * .385, .17, "periscope", "Periscopes", h=.065)
    return y + high


def light_brake(m, x, y, state, tip=.088):
    """The lighter muzzle brake of the 8.8 cm guns from 1944. x: where the barrel ends and the brake begins."""
    m.cyl((x - .13, y, 0), (x + .01, y, 0), .079, .079, 8, "brake", "Light muzzle brake", only=state)
    m.cyl((x + .085, y, 0), (x + .145, y, 0), .125, .120, 8, "brake", only=state)
    m.cyl((x + .305, y, 0), (x + .40, y, 0), .097, tip, 8, "brake", only=state)
    for t in LR:
        for x0, x1, q, r in ((x, x + .09, .068, .102), (x + .14, x + .31, .094, .084)):
            m.side([(x0, y + t * q - .018), (x1, y + t * r - .018), (x1, y + t * r + .018), (x0, y + t * q + .018)], -.065, .065, "brake", only=state)
    m.box(x, x + .40, y - .085, y + .085, -.012, .012, "hole", only=state)


def steel_wheel(m, s, c, z0, z1, n, mat="steelwheel", note=None, r=.40, **extra):
    """One disc of the steel road wheels with rubber inside. mat: steelwheel, or steelwheel2 for the discs in the shade behind."""
    m.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r, r, n, mat, note, up=(0, 1, 0), **extra)


def steel_wheel_face(C, r, th, V, units):
    """Paint on the disc of a steel road wheel. r, th: polar position in metres, V: position from the axis in units."""
    C = C * (1 - .24 * np.clip(V[..., 1] / units / .30, -1, 1) * np.clip((r - .12) / .1, 0, 1))[..., None]
    C = mix(C, C * 1.20, (np.abs(r - .322) < .012) * .9)
    C = mix(C, C * .42, (np.abs(r - .302) < .010) * 1.)
    C = mix(C, C * .74, ((r > .215) & (r < .292)) * .8)
    C = mix(C, C * 1.18, (np.abs(r - .208) < .009) * .8)
    C = bolts(C, th * .255, r - .255, .255 * 2 * np.pi / 12, 0, .015)
    C = mix(C, C * .5, (np.abs(r - .128) < .010) * 1.)
    C = bolts(C, th * .098, r - .098, .098 * 2 * np.pi / 6, 0, .015)
    return mix(C, C * .6, (np.abs(r - .055) < .009) * 1.)


def track_link(m, w, horn=2.2):
    """Link of 150 mm in the units of the model, left side: a plate w units to each side, a bar that grips the ground and two guide horns."""
    def link(corners, mat, note=""):
        m.add(Part(corners, mat, 1), note)

    link([(-1.12, -.42, -w), (1.12, -.42, -w), (.95, .22, -w), (-.95, .22, -w), (-1.12, -.42, w), (1.12, -.42, w), (.95, .22, w), (-.95, .22, w)], "link", "Track link: plate, bar that grips the ground, two guide horns")
    link([(-.45, .22, -w + .3), (.45, .22, -w + .3), (.28, .62, -w + .45), (-.28, .62, -w + .45), (-.45, .22, w - .3), (.45, .22, w - .3), (.28, .62, w - .45), (-.28, .62, w - .45)], "linkbar")
    for z in (-horn, horn):
        link([(-.35, -1.75, z - .2), (.35, -1.75, z - .2), (.75, -.4, z - .3), (-.75, -.4, z - .3), (-.35, -1.75, z + .2), (.35, -1.75, z + .2), (.75, -.4, z + .3), (-.75, -.4, z + .3)], "horn")


def track_path(sprocket, r, idler, i, wheels, lift, gy, sag=.006):
    """Path of the track: from the sprocket round the front, over the ground at gy to the idler and back on top of the road wheels at the height lift."""
    def arc(c, r, a0, a1, n):
        return [(c[0] + r * np.cos(np.radians(a)), c[1] + r * np.sin(np.radians(a))) for a in np.linspace(a0, a1, n)]

    def tan(c, r, p, sg):
        """Angle at which a straight run to or from p touches the wheel."""
        d = np.array(p) - c
        return np.degrees(np.arctan2(d[1], d[0]) + sg * np.arccos(r / np.hypot(*d)))

    g0, g1 = (wheels[0] + .10, gy), (wheels[-1] - .10, gy)
    top = [(x, lift) for x in wheels[1:-1]]
    pts = arc(sprocket, r, tan(sprocket, r, top[0], -1) % 360, (tan(sprocket, r, g0, 1) + 180) % 360 - 180, 12)
    pts += [g0, g1]
    pts += arc(idler, i, tan(idler, i, g1, -1) % 360 - 360, tan(idler, i, top[-1], 1) % 360 - 360, 11)
    for a, b in zip(top[::-1], top[-2::-1]):
        pts += [a, ((a[0] + b[0]) / 2, a[1] - sag)]
    return pts + [top[0]]
