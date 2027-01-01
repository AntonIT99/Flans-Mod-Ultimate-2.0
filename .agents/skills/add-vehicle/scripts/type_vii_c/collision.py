"""Prints the AddCollisionMesh lines of the Type VII C, on which the crew walks: hull between every second station of its table, tower, platform and bulwark.

usage: python .agents/skills/add-vehicle/scripts/type_vii_c/collision.py
"""
from model import BRIDGE, HULL, PLATFORM, ROWS, XS


def mesh(x0, x1, low, high):
    """low, high: (y, half breadth) in metres at x0 and at x1. Corners move outwards from a box."""
    (a, wa), (b, wb), (c, wc), (d, wd) = [(y * 16, w * 16) for y, w in (*low, *high)]
    top, bottom, width = max(c, d), min(a, b), max(wa, wb, wc, wd)
    corners = []
    for y0, w0, y1, w1, level, up in ((c, wc, d, wd, top, 1), (a, wa, b, wb, bottom, -1)):
        for y, w in ((y0, w0), (y1, w1), (y1, w1), (y0, w0)):
            corners.append((0, up * (y - level), w - width))
    numbers = lambda v: "[" + ",".join(f"{round(n, 1) + 0:g}" for n in v) + "]"
    return " ".join(["AddCollisionMesh", numbers((x0 * 16, -top, -width)), numbers(((x1 - x0) * 16, top - bottom, 2 * width)), *map(numbers, corners)])


def at(x, row):
    bottom, *w = HULL[x][0], *HULL[x][2:]
    return max(ROWS[row], bottom), w[row]


def lines():
    out = []
    stations = XS[::2] + ([XS[-1]] if len(XS) % 2 == 0 else [])
    for a, b in zip(stations, stations[1:]):
        # casing down to 0.75 m below the waterline, which is as wide as the saddle tanks, then the hull below
        out.append(mesh(a, b, (at(a, 5), at(b, 5)), ((HULL[a][1] + .05, HULL[a][-1]), (HULL[b][1] + .05, HULL[b][-1]))))
        if max(at(a, 2)[1], at(b, 2)[1]) > .2:
            out.append(mesh(a, b, (at(a, 1), at(b, 1)), (at(a, 5), at(b, 5))))
    for outline, low, high in ((BRIDGE, 1.43, 3.45), (PLATFORM, 3.24, 3.37)):
        out += [mesh(x0, x1, ((low, w0), (low, w1)), ((high, w0), (high, w1))) for (x0, w0), (x1, w1) in zip(outline, outline[1:])]
    # front of the bulwark; its sides are thin walls that a mesh around the middle line cannot show
    out.append(mesh(4.10, 4.50, ((3.45, .62), (3.45, .22)), ((4.80, .62), (4.80, .22))))
    return out


if __name__ == "__main__":
    print("\n".join(lines()))
