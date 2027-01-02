"""Writes the parts of the Bismarck's definition that follow from her model: seats and muzzles of the 40 mounts, hitboxes, muzzle blasts and the walkable hull.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bismarck/layout.py [picture.png]
It replaces the lines between "// <block>, by layout.py" and the next empty line of the definition. With a picture it writes nothing and draws seats, muzzles and boxes over the model.
"""
import sys
from pathlib import Path

import numpy as np

from model import AFT1, AFT2, AFT3, FORE1, FORE2, FORE3, FORE4, HULL, ROWS, TURRETS, XS, at_rest, ship

DEFINITION = Path("src/wolffgermanypack/resources/flans_content/wolffgermany/definitions/vehicles/Bismarck.txt")
GUN = {"38 cm": "WolffGermany_SKC34_380mm", "15 cm": "WolffGermany_SKC28_150mm", "10.5 cm": "WolffGermany_SKC33_105mm", "3.7 cm": "WolffGermany_SKC30_37mm", "quad": "WolffGermany_C38_20mm_Quad",
       "2 cm": "WolffGermany_C30_20mm"}
BARREL = {"38 cm": 17.9, "15 cm": 8.1, "10.5 cm": 5.1, "3.7 cm": 2.0, "quad": 1.78, "2 cm": 1.6}  # muzzle in front of the pivot, metres
PITCH = {"38 cm": (-5.5, 30), "15 cm": (-10, 40), "10.5 cm": (-8, 80), "3.7 cm": (-10, 80), "quad": (-10, 90), "2 cm": (-11, 85)}
SPEED = {"38 cm": (.27, .3), "15 cm": (.45, .4), "10.5 cm": (.8, .8), "3.7 cm": (2, 2), "quad": (2, 2), "2 cm": (3, 2.5)}  # degrees a tick: the real 5.4, 9 and 8 or more degrees a second
# seat from the pivot; those of the closed turrets look over the roof, see seats()
SEAT = {"10.5 cm": (-.2, -.63, -.75), "3.7 cm": (.3, -.88, -.75), "quad": (-.97, -.58, 0), "2 cm": (-1.15, -.47, 0)}
PARTS = {"lightA": "superstructure", "lightB": "conningTower", "lightC": "superstructure", "lightD": "superstructure", "quad": "bridge", "singleA": "deck", "singleB": "conningTower",
         "singleC": "hangar", "singleD": "aftTower", "singleE": "aftTower", "singleF": "deck"}
# side by side: number of barrels and metres between them. The quad mount has two pairs one above the other, which fire as two
EYE, MUZZLE = 18 / 16, 21.6 / 16


def kind(name):
    k = TURRETS[name][0]
    return "quad" if "quad" in name else next(g for g in GUN if k.startswith(g))


def bounds(name):
    """Box round the mount as it rests."""
    sign = np.array((np.cos(np.radians(TURRETS[name][2])), 1))
    P = np.concatenate([p.P for p in ship.sections[name + "Mount"]]) / 16
    c = np.array(TURRETS[name][1])
    if sign[0] < -.5:
        P = c + (P - c) * (-1, 1, -1)
    elif abs(sign[0]) < .5:
        P = np.stack([c[0] - (P - c)[:, 2] * np.sign(TURRETS[name][2]), P[:, 1], c[2] + (P - c)[:, 0] * np.sign(TURRETS[name][2])], 1)
    return P.min(0), P.max(0)


def part_names():
    out, n = {}, 0
    for name in TURRETS:
        if kind(name) in ("38 cm", "15 cm", "10.5 cm"):
            n += 1
            out[name] = f"turret{n}" if n <= 16 else f"director{n - 16}"
        else:
            out[name] = PARTS[name.replace("Port", "").replace("Starboard", "")]
    return out


def number(v):
    return f"{round(v, 1) + 0:g}"


def units(*metres):
    return " ".join(number(v * 16) for v in metres)


def seats():
    out, parts = [], part_names()
    for n, (name, (_, pivot, rest)) in enumerate(TURRETS.items(), 1):
        k, c = kind(name), np.array(pivot)
        # where the gunner sits while the mount points over the bow, then turned with it to the middle of its arc, from which the game carries the seat round
        ahead, up, right = SEAT[k] if k in SEAT else (-2, bounds(name)[1][1] + .3 - EYE - c[1], 0)
        cos, sin = np.cos(np.radians(rest)), np.sin(np.radians(rest))
        at = c + (ahead * cos - right * sin, up, ahead * sin + right * cos)
        if abs(rest) == 90:
            arc = (0, 180) if rest > 0 else (-180, 0)
        else:
            arc = (rest - 145, rest + 145) if k == "38 cm" else (rest - 135, rest + 135)
        out += [f"Passenger {n} {units(*at)} {parts[name]} {number(arc[0])} {number(arc[1])} {PITCH[k][0]} {PITCH[k][1]} {GUN[k]} PassengerGun{n}", f"PassengerTurnAxis {n} {units(*c)}",
                f"GunOrigin {n} {units(c[0] + BARREL[k], c[1] - MUZZLE, c[2])}", f"PassengerAimSpeed {n} {SPEED[k][0]} {SPEED[k][1]} 0"]
    return out


def boxes():
    """Weight in tons of what lies there, lower and upper corner in metres. Together the 50 300 t of the ship."""
    b = {"core": (7670, (-84, -9.9, -7), (96, 7.2, 7)), "buoyancy": (3200, (-76, -9.5, -11), (84, -7, 11)), "bow": (3800, (90, -9.3, -7.5), (134.3, 8.1, 7.5)),
         "stern": (3500, (-115.6, -4, -9), (-84, 7.3, 9)), "left": (4600, (-84, -9, -17), (90, 6, -8)), "right": (4600, (-84, -9, 8), (90, 6, 17)),
         "beltl": (2600, (-75, -2.5, -18.1), (80, 3.5, -17)), "beltr": (2600, (-75, -2.5, 17), (80, 3.5, 18.1)), "deck": (3000, (-84, 5.6, -15), (90, 6.6, 15)),
         "citadel": (1800, (40, -7, -8), (88, 4, 8)), "citadel2": None, "bulkhead": (400, (88, -8, -7), (89, 5.5, 7)), "bulkhead2": (400, (-81, -7, -8), (-80, 5.5, 8)),
         "engineRoom1": (600, (-20, -8, -12), (-4, 2, -.2)), "engineRoom2": (600, (-20, -8, .2), (-4, 2, 12)), "engineRoom3": (600, (-38, -8, -6), (-20.5, 2, 6)), "steering": (500, (-104, -4, -3), (-92, 2, 3)),
         "superstructure": (1600, (-54, 6.3, -12.5), (55, 11.4, 12.5)), "bridge": (500, (20.5, 19.4, -4.5), (28.5, 30.4, 4.5)), "conningTower": (400, (28.6, 13.4, -6), (44.3, 19, 6)),
         "aftTower": (250, (-34, 11.4, -4.5), (-15.6, 16.4, 4.5)), "hangar": (150, (2.9, 11.5, -5.3), (14, 26.5, 5.3))}
    for n in range(6):  # two groups of three boiler rooms abreast
        x, z = (14.5, -2)[n // 3], (n % 3 - 1) * 8
        b[f"boilerRoom{n + 1}"] = 300, (x, -8, z - 3.9), (x + 15.5, 2, z + 3.9)
    del b["citadel2"]
    weight = {"38 cm": 1056, "15 cm": 115, "10.5 cm": 27}
    for name, part in part_names().items():
        if kind(name) in weight:
            low, high = bounds(name)
            b[part] = weight[kind(name)], low, high
    return b


def parts():
    return [f"SetupPart {name} {hp} {units(*low, *(np.array(high) - low))}" for name, (hp, low, high) in boxes().items()]


def mesh(x0, x1, low, high):
    """low, high: (y, half breadth) in metres at x0 and at x1. Corners move outwards from a box."""
    (a, wa), (b, wb), (c, wc), (d, wd) = [(y * 16, w * 16) for y, w in (*low, *high)]
    top, bottom, width = max(c, d), min(a, b), max(wa, wb, wc, wd)
    corners = []
    for y0, w0, y1, w1, level, up in ((c, wc, d, wd, top, 1), (a, wa, b, wb, bottom, -1)):
        for y, w in ((y0, w0), (y1, w1), (y1, w1), (y0, w0)):
            corners.append((0, up * (y - level), w - width))
    numbers = lambda v: "[" + ",".join(number(n) for n in v) + "]"
    return " ".join(["AddCollisionMesh", numbers((x0 * 16, -top, -width)), numbers(((x1 - x0) * 16, top - bottom, 2 * width)), *map(numbers, corners)])


def box_mesh(low, high):
    low, size = np.array(low) * 16, (np.array(high) - low) * 16
    return f"AddCollisionMesh [{number(low[0])},{number(-low[1] - size[1])},{number(low[2])}] [{','.join(map(number, size))}]" + " [0,0,0]" * 8


def simpler(line, error=.7):
    """Outline without the points that lie less than error metres beside the line between their neighbours."""
    if len(line) < 3:
        return line
    (x0, w0), (x1, w1) = line[0], line[-1]
    off = [abs(w - (w0 + (w1 - w0) * (x - x0) / (x1 - x0))) for x, w in line]
    k = int(np.argmax(off))
    return simpler(line[:k + 1], error)[:-1] + simpler(line[k:], error) if off[k] > error else [line[0], line[-1]]


def at(x, row):
    bottom, *w = HULL[x][0], *HULL[x][2:]
    return max(ROWS[row], bottom), w[row]


def collision():
    out = []
    for a, b in zip(XS, XS[1:]):
        out.append(mesh(a, b, (at(a, 4), at(b, 4)), ((HULL[a][1] + .08, HULL[a][-1]), (HULL[b][1] + .08, HULL[b][-1]))))
        if max(at(a, 2)[1], at(b, 2)[1]) > .3:
            out.append(mesh(a, b, (at(a, 1), at(b, 1)), (at(a, 4), at(b, 4))))
    funnel, tower = [(3, 2.6), (13.8, 2.6)], [(21.1, 1.8), (27.1, 1.8)]
    for outline, low, high in ((AFT1, 6.3, 8.68), (AFT2, 8.68, 11.44), (AFT3, 11.44, 13.9), ([(-32.2, 2.2), (-25.4, 2.2)], 13.9, 16.4), (FORE1, 5.9, 8.68), (FORE2, 8.68, 10.96), (FORE3, 10.96, 13.46),
                               (FORE4, 13.46, 14.9), ([(20.8, 4.1), (27.2, 4.1), (27.3, 6.8), (36.6, 6.1), (41.8, 5.3), (43.3, 5.3), (44.3, 2.9)], 14.9, 16.66), ([(33.5, 3.), (42.8, 3.)], 16.66, 18.9),
                               ([(20.8, 3.45), (31, 3.45)], 16.66, 19.36), (tower, 19.36, 30.4), ([(18.7, 3.4), (28.5, 3.4)], 21.2, 21.45), ([(18.6, 4.8), (29, 4.8)], 27.75, 28),
                               ([(25, 6.4), (31, 6.4)], 24.9, 25.15), ([(3., 2.8), (20.6, 2.)], 8.68, 13.2), (funnel, 13.2, 24.5)):
        line = simpler([(x, max(w, .3)) for x, w in outline])
        out += [mesh(x0, x1, ((low, w0), (low, w1)), ((high, w0), (high, w1))) for (x0, w0), (x1, w1) in zip(line, line[1:]) if x1 - x0 > .15]
    for name, (_, c, _) in TURRETS.items():
        if kind(name) in ("38 cm", "15 cm"):
            low, high = bounds(name)
            out.append(box_mesh(low, high))
            if kind(name) == "38 cm":
                out.append(box_mesh((c[0] - 4.8, 5.8, -4.8), (c[0] + 4.8, low[1], 4.8)))
    return out


def particles():
    """Muzzle blasts: name, metres ahead of and above the muzzle, speed ahead, up and to the side. The blast of a 38 cm gun is a fireball longer than the barrel with a cloud of smoke before it."""
    fire, cloud, smoke = "flansmod.fireexplosion", "flansmod.rocketexhaust", "flansmod.shipsmoke"
    blast = {"38 cm": [f"{fire} {ahead} {up} {speed} {up / 8} {side}" for ahead, up, speed, side in
                       ((.5, 0, .1, 0), (1.5, .3, .15, .05), (2.5, -.4, .2, -.07), (3.5, .6, .25, .09), (4.5, -.5, .3, .1), (5, .2, .3, -.14), (6, 0, .4, 0), (7, .5, .4, .06), (8, -.2, .5, -.05))]
             + [f"{cloud} 8 0 .2 .02 0"] + [f"{smoke} {ahead} {up} {speed} .02 {side}" for ahead, up, speed, side in ((2, 0, .06, .03), (4, .6, .1, -.05), (6, -.4, .14, .06), (8, .4, .18, -.03), (10, 0, .22, .02))],
             "15 cm": [f"{fire} .3 0 .1 0 0", f"{fire} 1.3 .2 .2 .02 .04", f"{fire} 2.3 -.2 .3 -.02 -.05", f"{fire} 3.3 0 .4 0 0", f"{smoke} 1.5 0 .08 .02 .03", f"{smoke} 3 .3 .14 .02 -.03", f"{smoke} 4.5 0 .2 .02 0"],
             "10.5 cm": [f"{fire} .3 0 .15 0 0", f"{fire} 1.3 0 .3 0 0", f"{smoke} 2 0 .12 .02 0"],
             "3.7 cm": ["flansmod.fmflame 0 0 .5 0 0", "smoke 0 0 .2 .03 0"], "quad": ["flansmod.fmflame 0 0 .4 0 0", "smoke 0 0 .15 .02 0"], "2 cm": ["flansmod.fmflame 0 0 .4 0 0", "smoke 0 0 .15 .02 0"]}
    return [line for n, name in enumerate(TURRETS, 1) for line in [f"PassengerHasParticles {n} true"] + [f"PassengerShootParticles {n} {row}" for row in blast[kind(name)]]]


def armour():
    """Torpedo bulkhead behind the side of the ship, and the thinner walls of the smaller turrets and mounts, which would otherwise get those of the main turrets."""
    return ["PartArmorMm left 45", "PartArmorMm right 45"] + [f"PartArmorMm {part} {40 if kind(name) == '15 cm' else 15}" for name, part in part_names().items() if kind(name) in ("15 cm", "10.5 cm")]


def sights():
    look = {"38 cm": ("wolffgermany_kzf2", 8), "15 cm": ("wolffgermany_kzf2", 6), "10.5 cm": ("wolffgermany_kzf2", 3)}
    return [line for n, name in enumerate(TURRETS, 1) for sight, zoom in [look.get(kind(name), ("wolffgermany_flak_ring", 1.5))] for line in (f"SeatGunsight {n} {sight}", f"SeatGunsightZoom {n} {zoom}")]


BLOCKS = {"Armour of single parts": armour, "Gun sights": sights, "Gun seats": seats, "Hitboxes": parts, "Walkable hull": collision, "Muzzle blasts": particles}


def picture(path):
    """Side and top view: boxes of the parts red, collision blue, seats green with a line to the axis, muzzles yellow as the guns look forward."""
    from PIL import Image, ImageDraw
    K, W, H = 14, 3600, 1500
    im = Image.new("RGB", (W, H), (28, 32, 38))
    d = ImageDraw.Draw(im)
    views = (lambda x, y, z: ((x + 120) * K, 720 - y * K)), (lambda x, y, z: ((x + 120) * K, 1180 + z * K))
    for p in at_rest():
        P = p.P / 16
        for v in views:
            q = [v(*c) for c in P]
            d.rectangle((min(a for a, _ in q), min(b for _, b in q), max(a for a, _ in q), max(b for _, b in q)), outline=(84, 90, 98))
    for line in collision():
        t = line.split()[1:3]
        o, s = [np.array([float(n) for n in k.strip("[]").split(",")]) / 16 for k in t]
        for v in views:
            (a, b), (c, e) = v(o[0], -o[1], o[2]), v(o[0] + s[0], -o[1] - s[1], o[2] + s[2])
            d.rectangle((min(a, c), min(b, e), max(a, c), max(b, e)), outline=(60, 110, 220))
    for name, (_, low, high) in boxes().items():
        for v in views:
            (a, b), (c, e) = v(*low), v(*high)
            d.rectangle((min(a, c), min(b, e), max(a, c), max(b, e)), outline=(230, 70, 60))
            d.text((min(a, c) + 2, min(b, e) + 1), name, fill=(255, 150, 140))
    for line in seats():
        t = line.split()
        if t[0] in ("Passenger", "GunOrigin", "PassengerTurnAxis"):
            p = np.array([float(n) for n in t[2:5]]) / 16 + (0, EYE if t[0] == "Passenger" else MUZZLE if t[0] == "GunOrigin" else 0, 0)
            for v in views:
                a, b = v(*p)
                d.ellipse((a - 4, b - 4, a + 4, b + 4), fill={"Passenger": (60, 230, 90), "GunOrigin": (250, 220, 40), "PassengerTurnAxis": (255, 255, 255)}[t[0]])
    im.save(path)


def main():
    if len(sys.argv) > 1:
        picture(sys.argv[1])
        return
    text = DEFINITION.read_text(encoding="utf8")
    for title, lines in BLOCKS.items():
        start = text.index(f"// {title}, by layout.py")
        end = text.find("\n\n", start)
        text = text[:start] + "\n".join([f"// {title}, by layout.py", *lines()]) + (text[end:] if end >= 0 else "\n")
    DEFINITION.write_text(text, encoding="utf8", newline="\n")


if __name__ == "__main__":
    main()
