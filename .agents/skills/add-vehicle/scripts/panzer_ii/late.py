"""The new type of the Panzer II with overlapping wheels: Ausf. G, H and M, the heavy J and the Luchs (Ausf. L), in real metres.

They share one hull, one running gear and one turret function; DIM, GEAR and TURRET hold what differs. Shapes come from reference meshes of the H and the L,
corrected with side views and photographs of the real tanks, the J from photographs alone.
"""
import numpy as np

from model import LR, gun, link, machine_gun, path, slab, spare, visor

UNITS = 16.  # these versions are given in real metres
KINDS = "ghjlm"

# floor, guards, roof, half width of tub and superstructure, the same at its front and where it narrows, outer edge of the guards, edge of the bow above and
# below, front and rear end of the floor, front of the superstructure below and above, its rear end and that of the boxes beside the engine, rear plate above and below
LIGHT = dict(f=.30, fy=1.185, ry=1.535, hw=.73, sw=.905, swf=.835, sx=.62, gw=1.205, bow=(2.00, .97), low=(1.835, .485), ff=1.37, fr=-1.53, x0=1.27, x1=1.205, se=-.80, sb=-1.40,
             tail=(-1.86, 1.44), foot=(-1.73, .42))
LONG = dict(LIGHT, tail=(-2.21, 1.37), foot=(-1.76, .48), fr=-1.58)
DIM = {
    "g": LIGHT, "h": LONG, "m": LONG,
    "l": dict(f=.39, fy=1.25, ry=1.62, hw=.715, sw=.885, swf=.82, sx=.10, gw=1.24, bow=(1.99, 1.07), low=(1.82, .53), ff=1.57, fr=-1.54, x0=1.29, x1=1.225, se=-.78, sb=-1.40,
              tail=(-2.25, 1.45), foot=(-1.69, .49)),
    "j": dict(f=.36, fy=1.12, ry=1.55, hw=.71, sw=.71, swf=.71, sx=.60, gw=1.45, bow=(1.97, .95), low=(1.85, .43), ff=1.45, fr=-1.55, x0=1.25, x1=1.215, se=-.50, sb=None,
              tail=(-1.62, 1.36), foot=(-1.72, .46)),
}
# wheels: position, radius, the planes of the inner and outer row; sprocket with the radius over its teeth and of the track; idler; track: middle, half width, pitch in units
GEAR = {
    "g": dict(ax=(.994, .532, .069, -.393, -.851), r=.33, inner=(.90, .99), outer=(1.07, 1.17), sp=(1.734, .662), rs=(.37, .345), idl=(-1.56, .542), ri=.295, tz=1.04, half=.15, pitch=1.84),
    "j": dict(ax=(.97, .50, .03, -.44, -.91), r=.335, inner=(.95, 1.09), outer=(1.21, 1.35), sp=(1.70, .68), rs=(.37, .345), idl=(-1.56, .56), ri=.295, tz=1.18, half=.27, pitch=2.08),
    "l": dict(ax=(1.215, .62, .025, -.57, -1.16), r=.365, inner=(.90, .99), outer=(1.08, 1.19), sp=(1.82, .70), rs=(.385, .36), idl=(-1.71, .60), ri=.305, tz=1.045, half=.18, pitch=1.52),
}
GEAR["h"] = GEAR["m"] = dict(GEAR["g"], tz=1.035, half=.18, pitch=1.52)
# roof, points of the front (x, y, half width) at the base, the edge between lower and upper plates and the roof, the same of the rear, the middle where the upper
# plates reach the base, the break of the roof, mantlet (middle of its height, half of it, bulge, half width), gun, its muzzle, machine gun
ONE_MAN = dict(r=1.975, front=((.64, 0, .47), (.61, 1.76, .535), (.575, 1.895, .485)), rear=((-.62, 0, .42), (-.545, 1.79, .53), (-.47, 1.975, .445)), mid=.65, bx=.18, bw=.515,
               mantlet=(1.735, .165, .125, .45), gun=(-.14, 1.745, 1.60), mg=(.25, 1.72), hatch=(-.08, -.08, .29))
TWO_MAN = dict(r=2.02, front=((.79, 0, .55), (.765, 1.72, .615), (.735, 1.89, .555)), rear=((-.73, 0, .50), (-.64, 1.79, .60), (-.535, 2.02, .52)), mid=.745, bx=.21, bw=.58,
               mantlet=(1.715, .17, .13, .52), gun=(0., 1.71, 2.07), mg=(-.36, 1.71))
TURRET = {"g": ONE_MAN, "h": ONE_MAN, "m": TWO_MAN, "l": dict(TWO_MAN, r=2.125, front=((.79, 0, .55), (.765, 1.815, .615), (.735, 1.99, .555)), rear=((-.73, 0, .50), (-.64, 1.885, .60), (-.535, 2.125, .52)),
                                                              mantlet=(1.815, .175, .13, .52), gun=(0., 1.81, 2.05), mg=(-.36, 1.81))}


def glacis(kind, x):
    D = DIM[kind]
    (a, b), c = D["bow"], D["x0"]
    return b + (a - x) / (a - c) * (D["fy"] - .005 - b)


def width(kind, x):
    """Half width of the superstructure."""
    D = DIM[kind]
    return np.interp(x, (D["sx"], D["x0"]), (D["sw"], D["swf"]))


def hull(k, kind):
    box, side, rod, cyl, sbox, hexa = k.box, k.side, k.rod, k.cyl, k.sbox, k.hexa
    D, heavy = DIM[kind], kind == "j"
    f, fy, ry, hw, sw, gw = (D[q] for q in ("f", "fy", "ry", "hw", "sw", "gw"))
    y = lambda x: glacis(kind, x)
    (tx, ty), (bx, by) = D["tail"], D["foot"]
    k.sec("bodyModel")
    box(D["fr"], D["ff"], f, fy, -hw, hw, "hull3", "Hull tub")
    side([(D["ff"], f), D["low"], D["bow"], (D["ff"], y(D["ff"]))], -hw, hw, "nose3", "Bow")
    back = -1.78 if kind == "g" else -1.84 if heavy else tx + (ty - fy) / (ty - by) * (bx - tx)  # of the tub at the height of the guards
    side([(bx, by), (D["fr"], f), (D["fr"], fy), (back, fy)], -hw, hw, "hull3", "Hull tub")
    # superstructure
    box(D["se"], D["sx"], fy, ry, -sw, sw, "super3", "Upper hull", join=1)
    a, b = D["x0"], D["x1"]
    hexa([(D["sx"], fy, -sw), (a, y(a), -D["swf"]), (b, ry, -D["swf"]), (D["sx"], ry, -sw)], [(D["sx"], fy, sw), (a, y(a), D["swf"]), (b, ry, D["swf"]), (D["sx"], ry, sw)], "super3", join=1)
    # engine compartment
    low = 1.10 if kind == "g" else fy
    foot = -1.95 if kind == "g" else tx if heavy else back
    top = ry - (.005 if heavy else .035)
    side([(foot, low), (D["se"], low), (D["se"], top), (tx, ty)], -(hw - .01), hw - .01, "deck3", "Engine compartment", join=1)
    deck = lambda x: top + (D["se"] - x) / (D["se"] - tx) * (ty - top)
    if D["sb"]:
        for s in LR:  # the superstructure goes on over the guards beside the engine
            sbox(s, D["sb"], D["se"], fy, ry - .005, hw - .01, sw, "super3", join=1)
    for z0, z1 in ((-.52, -.02), (.02, .52)) if kind != "l" else ((-.49, .49),):
        for x0, x1 in ((-1.08, -.88), (-1.34, -1.14)) if kind == "l" else ((-1.38, -.92),):
            side([(x0, deck(x0) - .02), (x1, deck(x1) - .02), (x1, deck(x1) + .02), (x0, deck(x0) + .02)], z0, z1, "hatch2", "Hatches of the engine deck")
    g0, g1 = {"g": (-1.78, -1.48), "j": (-1.58, -1.43)}.get(kind, (-2.10, -1.72))
    side([(g0, deck(g0) - .02), (g1, deck(g1) - .02), (g1, deck(g1) + .016), (g0, deck(g0) + .016)], -.58, .58, "grille", "Grille of the cooler")
    for z in (-.30, .30):
        rod((-.90, deck(-.90) + .025, z - .05), (-.90, deck(-.90) + .025, z + .05), .05, "cast", "Hinges", h=.03)
    # visors: three hoods side by side, on the heavy tank two thick armoured boxes bolted to the plate
    m = (fy + ry) / 2
    if heavy:
        for z in (-.33, .33):
            slab(k, (1.235, m + .005, z), (1, .09, 0), (0, 1, 0), .60, .33, .05, "visor3", "Visors of driver and radio operator")
            for s in LR:
                hexa([(1.27, m - .15, z + s * .15), (1.36, m - .15, z + s * .15), (1.33, m + .13, z + s * .15), (1.25, m + .16, z + s * .15)],
                     [(1.27, m - .15, z + s * .27), (1.36, m - .15, z + s * .27), (1.33, m + .13, z + s * .27), (1.25, m + .16, z + s * .27)], "visor3")
            slab(k, (1.27, m + .07, z), (1, .25, 0), (0, 1, 0), .32, .10, .07, "slit")
            slab(k, (1.27, m - .09, z), (1, .09, 0), (0, 1, 0), .32, .07, .05, "slit")
    else:
        for z, w, out in ((-.49, .47, 0), (0, .46, .02), (.49, .47, 0)):
            slab(k, (1.245, m - .045, z), (1, .18, 0), (0, 1, 0), w - .04, .10, .03 + out, "slit" if z else "visor3", "Visors of driver and radio operator")
            q = lambda u: [(1.235, m + .01, u), (1.37 + out, m - .005, u), (1.345 + out, m + .045, u), (1.235, m + .085, u)]
            hexa(q(z - w / 2), q(z + w / 2), "visor3")
    for s in LR:
        if heavy:  # round ports instead: a bolted one to look out, a round hatch behind it
            cyl((.98, m - .01, s * (sw - .01)), (.98, m - .01, s * (sw + .035)), .155, .15, 12, "port", "Vision ports", flat=1)
            cyl((.30, m - .02, s * (sw - .01)), (.30, m - .02, s * (sw + .03)), .215, .205, 12, "escape", "Escape hatches", flat=1)
        else:
            x = .95
            visor(k, (x, m, s * width(kind, x)), ((D["sw"] - D["swf"]) / (a - D["sx"]), 0, s), .34, .19)
    rod((b - .07, ry + .02, -.74 if not heavy else -.30), (b - .07, ry + .02, .74 if not heavy else .30), .06, "deflector", "Deflector", h=.045)
    if heavy:
        box(.84, .96, ry, ry + .055, -.50, .50, "deflector")
    # glacis: hood over the gearbox, tow hooks, stays of the guards
    if not heavy:
        h = .07 if kind == "l" else .12
        cyl((1.50, y(1.50) - .01, 0), (1.50, y(1.50) + h, 0), .095, .075, 8, "cast", "Hood of the ventilation", up=(1, 0, 0))
        side([(1.49, y(1.50) + h * .35), (1.63, y(1.60) + h * .35), (1.63, y(1.60) + h), (1.49, y(1.50) + h)], -.075, .075, "cast")
    else:
        for s in LR:
            slab(k, (1.58, y(1.58), s * .38), (.26, .965, 0), (1, 0, 0), .42, .40, .016, "hatch3", "Hatches over the steering")
    for s in LR:
        (p, q), z = D["bow"], hw - .09
        rod((p - .10, q + .05, s * z), (p + .04, q + .02, s * z), .045, "cast", "Towing hooks", h=.06)
        rod((p + .05, q + .06, s * z), (p + .05, q - .07, s * z), .045, "cast")
        u = 1.60
        hexa([(u, y(u), s * (hw - .14)), (u, fy, s * (gw - .03)), (u, fy + .015, s * (gw - .03)), (u, fy + .11, s * (hw + .10))],
             [(u + .025, y(u), s * (hw - .14)), (u + .025, fy, s * (gw - .03)), (u + .025, fy + .015, s * (gw - .03)), (u + .025, fy + .11, s * (hw + .10))], "guard", "Stays of the guards")
    # track guards
    r0 = -1.72 if kind == "l" else -1.62
    for s in LR:
        z0, z1 = sorted((s * (hw - .005), s * gw))
        box(r0, 1.55, fy - .012, fy + .012, z0, z1, "guard", "Track guards")
        sbox(s, r0, 1.55, fy - .06, fy - .012, gw - .012, gw, "guard")
        C = ((1.55, fy), (1.82, fy - .075), (2.05, fy - .215), (2.22, fy - .42))
        for (xa, ya), (xb, yb) in zip(C, C[1:]):
            side([(xa, ya - .012), (xb, yb - .012), (xb, yb + .012), (xa, ya + .012)], z0, z1, "guard")
            lip = sorted((s * (gw - .012), s * gw))
            side([(xa, ya - .07), (xb, yb - .07), (xb, yb - .012), (xa, ya - .012)], *lip, "guard")
        side([(r0 - .38, fy - .36), (r0, fy - .012), (r0, fy + .012), (r0 - .38, fy - .336)], z0, z1, "guard")
        for z in (hw + .14, gw - .10):
            rod((1.78, fy - .035, s * z), (1.87, fy - .07, s * z), .02, "cast", "Handles", h=.05)
    # rear
    if kind in "gj":
        x, h, z = (-1.90, .94, .0) if kind == "g" else (-1.93, .84, .05)
        cyl((x, h, z - .32), (x, h, z + .32), .11, .11, 8, "exhaust", "Silencer", flat=1)
        rod((x, h, z - .32), (x - .02, h - .01, z - .58), .06, "exhaust")
        rod((x + .02, h + .10, z + .15), (x + .14, h + .17, z + .15), .08, "exhaust")
        for z_ in (-.20, .22):
            box(x + .02, x + .17, h - .13, h - .09, z + z_ - .03, z + z_ + .03, "cast")
    else:
        n = np.array((-(ty - by), bx - tx, 0.)) / np.hypot(ty - by, bx - tx)  # out of the sloping plate
        n[1] = -abs(n[1])
        at = lambda h: np.array((tx + (ty - h) / (ty - by) * (bx - tx), h, 0.))
        c = at(ty - .16) + n * .13
        cyl(c + (0, 0, -.66), c + (0, 0, -.18), .125, .125, 8, "exhaust", "Silencer", flat=1)
        q = at(ty - .42) + n * .05
        rod(c + (0, .03, -.18), c + (.02, .0, .02), .095, "exhaust")
        rod(c + (.02, .03, .0), q + (0, 0, .03), .095, "exhaust")
        slab(k, at(ty - .45) + (0, 0, .04), n, (0, 1, 0), .24, .26, .07, "cast", "Armour of the exhaust")
        slab(k, at(ty - .17) + (0, 0, .42), n, (0, 1, 0), .34, .22, .02, "hatch5", "Hatch of the rear plate")
    x = bx - .02 if kind in "gj" else bx - .06
    box(x - .13, x + .05, by + .06, by + .17, -.08, .08, "cast", "Tow coupling")
    rod((x - .10, by + .21, 0), (x - .10, by + .02, 0), .045, "steel")
    for s in LR:
        rod((x - .03, by + .10, s * .52), (x - .12, by + .09, s * .52), .05, "cast", "Shackles", h=.09)
    box(r0 - .30, r0 - .22, fy - .20, fy - .12, -gw + .06, -gw + .22, "lamp2", "Rear lamp")


def suspension(k, kind):
    """Five overlapping wheels, no return rollers: the track lies on the wheels. Returns its path."""
    Q = GEAR[kind]
    AX, r, (sx, sy), (ix, iy), hw = Q["ax"], Q["r"], Q["sp"], Q["idl"], DIM[kind]["hw"]
    wy, (i0, i1), (o0, o1) = r + .05, Q["inner"], Q["outer"]
    k.sec("bodyModel")
    for s in LR:
        for n, x in enumerate(AX):
            z = s * (i0 - .05)
            k.rod((x - .30, .47, z), (x, wy, z), .07, "cast", "Arms of the wheels", h=.09)
        for x in (AX[0], AX[-1]):  # shock absorbers
            top = DIM[kind]["fy"] - .09
            k.rod((x - .02, .60, s * (hw + .06)), (x - .27, top, s * (hw + .06)), .085, "cast", "Shock absorbers")
            k.box(x - .33, x - .21, top - .05, top + .05, min(s * hw, s * (hw + .12)), max(s * hw, s * (hw + .12)), "cast")
        k.cyl((sx, sy, s * (hw - .01)), (sx, sy, s * (i0 + .02)), .25, .20, 8, "cast", "Final drives")
        k.cyl((ix, iy, s * (hw - .01)), (ix, iy, s * (i0 + .02)), .10, .08, 6, "cast", "Track tensioners")

    def wheels(s):
        def w(c, z0, z1, r0, r1, n, mat, note=None, **extra):
            k.cyl((c[0], c[1], s * z0), (c[0], c[1], s * z1), r0, r1, n, mat, note, up=(0, 1, 0), **extra)

        for n, x in enumerate(AX):
            inner = n % 2 == 0
            z0, z1 = (i0, i1) if inner else (o0, o1)
            w((x, wy), z0, z1, r, r, 12, "dish" if kind == "l" else "star6" if inner else "oval6", "Road wheels")
            w((x, wy), z1, z1 + (.085 if inner else .045), .085, .065, 6, "roadhub")
        mid = Q["tz"]
        w((sx, sy), mid - .005, mid + .075, Q["rs"][0], Q["rs"][0], 12, "drive3", "Sprocket")
        w((sx, sy), mid + .075, mid + .135, .135, .11, 8, "drivehub")
        w((ix, iy), mid - .07, mid + .07, Q["ri"], Q["ri"], 12, "idler3", "Idler")
        w((ix, iy), mid + .07, mid + .12, .10, .06, 6, "roadhub")

    k.sec("rightTrackWheelModels")
    wheels(1)
    k.sec("leftTrackWheelModels")
    wheels(-1)
    top = wy + r
    upper = [(AX[0] + .10, top + .085), (AX[1], top + .035), (AX[2], top + .025), (AX[3], top + .035)]
    return path((sx, sy), Q["rs"][1], (ix, iy), Q["ri"], (AX[0] + .05, AX[-1] - .05), wy - r, upper), Q["pitch"], Q["tz"]


def shield(k, face, a, b, y, half, bulge, mat="mantlet3", steps=5, back=.06):
    """A mantlet bent round across the front: z from a to b, in strips from below to above; face(y) is the plate behind it."""
    t = np.linspace(-1, 1, steps + 1)
    P = [(face(y + half * u) + bulge * np.sqrt(max(0, 1 - .93 * u * u)), y + half * u) for u in t]
    for (x0, y0), (x1, y1) in zip(P, P[1:]):
        k.side([(face(y0) - back, y0), (x0, y0), (x1, y1), (face(y1) - back, y1)], a, b, mat, "Mantlet")


def turret(k, kind):
    if kind == "j":
        return heavy_turret(k)
    T, B = TURRET[kind], DIM[kind]["ry"] + .006
    R, two = T["r"], kind in "lm"
    k.sec("turretModel")

    def piece(*q):
        k.hexa([(x, y, -z) for x, y, z in q], [(x, y, z) for x, y, z in q], "turret3", "Turret", join=1)

    (fbx, _, fbw), fe, ft = T["front"]
    (rbx, _, rbw), re_, rt = T["rear"]
    mid, brk = (0., B, T["mid"]), (T["bx"], R, T["bw"])
    low = (0., B + .012, T["mid"] - .004)
    piece((0., B, T["mid"] - .004), (fbx, B, fbw), fe, low)
    piece((rbx, B, rbw), (0., B, T["mid"] - .004), low, re_)
    piece(mid, fe, ft, brk)
    piece(re_, mid, brk, rt)
    k.cyl((0, B - .03, 0), (0, B + .004, 0), .62 if two else .54, .62 if two else .54, 12, "hole", "Turret ring")
    face = lambda y: np.interp(y, (B, fe[1], ft[1]), (fbx, fe[0], ft[0]))
    c, half, bulge, w = T["mantlet"]
    shield(k, face, -w, w, c, half, bulge)
    for s in LR:  # cheeks beside it
        z0, z1 = sorted((s * w, s * (w + .025)))
        k.side([(face(c - half * .8) - .05, c - half * .8), (face(c) + bulge * .72, c - half * .4), (face(c) + bulge * .72, c + half * .4), (face(c + half * .8) - .05, c + half * .8)], z0, z1, "mantlet3")
    for s in LR:
        q = np.array((ft[0] - .10, ft[1] + .05, s * (ft[2] - .05)))
        k.rod(q, q + (-.10, .018, 0), .03, "cast", "Lifting hooks", h=.07)
    if two:
        n = np.array((-.02, (T["mid"] - T["bw"]) / (R - B), 1.))
        yv = B + .27
        visor(k, (-.13, yv, np.interp(yv, (B, R), (T["mid"] - .025, T["bw"] - .02))), n, .32, .16)
        n = np.array((-(R - B), rbx - rt[0], 0.))
        n /= np.linalg.norm(n)
        n[1] = abs(n[1])
        slab(k, (np.interp(B + .26, (B, R), (rbx, rt[0])), B + .26, .08), n, (0, 1, 0), .66, .36, .03, "hatch5", "Hatch in the rear of the turret")
        for z in (-.16, .32):
            k.rod((np.interp(B + .10, (B, R), (rbx, rt[0])) - .04, B + .10, z - .06), (np.interp(B + .10, (B, R), (rbx, rt[0])) - .04, B + .10, z + .06), .04, "cast", "Hinges")
        hatches = ((-.24, -.24, .255), (.05, .32, .185))
        for x, z, r in hatches:
            k.cyl((x, R - .01, z), (x, R + .018, z), r + .025, r + .02, 12, "cast", "Rings of the hatches", flat=1)
        k.box(.36, .50, R - .05, R + .035, -.06, .06, "periscope", "Periscope")
        k.cyl((-.28, R - .005, .22), (-.28, R + .025, .22), .075, .07, 6, "cast", "Ventilator")
        k.sec("turretDoorCloseModel")
        for x, z, r in hatches:
            k.cyl((x, R + .018, z), (x, R + .038, z), r, r - .015, 12, "lid3", "Hatch covers, closed", flat=1)
            k.box(x - .03, x + .08, R + .036, R + .10, z - .055, z + .055, "periscope", "Periscopes")
        k.sec("turretDoorOpenModel")
        for x, z, r in hatches:
            k.cyl((x - r - .03, R + .03 + r, z), (x - r - .05, R + .03 + r, z), r - .015, r, 12, "lid3", "Hatch covers, open", flat=1)
            k.box(x - r * .72, x + r * .72, R + .016, R + .024, z - r * .72, z + r * .72, "hole")
    else:
        drum(k, *T["hatch"], R)
        q = (T["hatch"][0] + .42, R - .02, .24)
        k.cyl(q, (q[0], R + .03, q[2]), .06, .055, 6, "cast", "Cap of the signal port")
    z, y, end = T["gun"]
    (long_gun if two else gun)(k, face(y) + bulge, z, y, end)
    machine_gun(k, face(T["mg"][1]) + bulge - .01, *T["mg"])


def drum(k, x, z, r, R):
    """The flat hatch of the one-man turrets with its wide rim."""
    k.sec("turretModel")
    k.cyl((x, R - .01, z), (x, R + .045, z), r - .04, r - .04, 12, "cast", "Ring of the hatch")
    k.cyl((x, R + .045, z), (x, R + .068, z), r, r, 12, "brim3", "Ring of the hatch", flat=1)
    k.sec("turretDoorCloseModel")
    k.cyl((x, R + .068, z), (x, R + .09, z), r - .06, r - .08, 12, "lid3", "Hatch cover, closed", flat=1)
    k.sec("turretDoorOpenModel")
    k.cyl((x - r - .01, R + .07 + r * .85, z), (x - r - .035, R + .07 + r * .85, z), r - .08, r - .06, 12, "lid3", "Hatch cover, open", flat=1)
    k.box(x - r * .6, x + r * .6, R + .066, R + .073, z - r * .6, z + r * .6, "hole")


def heavy_turret(k):
    """Turret of the Ausf. J: 50 mm plates bent round, no slanted lower edges, a thick round mantlet over the whole front."""
    B, R = DIM["j"]["ry"] + .006, 1.96
    k.sec("turretModel")
    X = ((-.66, -.50, .25, .19), (-.50, -.38, .47, .39), (-.22, -.18, .60, .51), (.10, .10, .635, .55), (.40, .40, .61, .535), (.66, .57, .56, .50))  # x below and above, half width below and above
    top = lambda x: R - max(0, x - .10) * .13
    for p, q in zip(X, X[1:]):
        u = [(p[0], B, p[2]), (q[0], B, q[2]), (q[1], top(q[1]), q[3]), (p[1], top(p[1]), p[3])]
        k.hexa([(x, y, -z) for x, y, z in u], [(x, y, z) for x, y, z in u], "turret3", "Turret", join=1)
    k.cyl((0, B - .03, 0), (0, B + .004, 0), .56, .56, 12, "hole", "Turret ring")
    face = lambda y: np.interp(y, (B, R), (.66, .57))
    shield(k, face, -.53, .53, 1.745, .18, .17, steps=6, back=.10)
    for s in LR:
        k.rod((.28, 1.935, s * .49), (.38, 1.92, s * .485), .03, "cast", "Lifting hooks", h=.07)
    drum(k, -.08, -.06, .30, R)
    gun(k, .80, -.20, 1.745, 1.72)
    k.sec("barrelModel")
    k.cyl((.74, 1.745, -.20), (.86, 1.745, -.20), .085, .07, 8, "cast", "2 cm KwK 38")
    machine_gun(k, .79, .30, 1.73)


def long_gun(k, x, z, y, end):
    """2 cm KwK 38 with the whole barrel of the anti-aircraft gun and its flash hider."""
    k.sec("barrelModel")
    k.cyl((x - .03, y, z), (x + .16, y, z), .065, .055, 8, "cast", "2 cm KwK 38")
    k.sec("animBarrelModel")
    k.cyl((x + .10, y, z), (x + .50, y, z), .036, .032, 8, "barrel2", "2 cm KwK 38")
    k.cyl((x + .50, y, z), (end - .14, y, z), .028, .023, 6, "barrel2")
    k.cyl((end - .14, y, z), (end, y, z), .026, .042, 6, "muzzle2")


def fittings(k, kind):
    box, rod, cyl, side, sbox = k.box, k.rod, k.cyl, k.side, k.sbox
    D = DIM[kind]
    fy, ry, gw, sw = D["fy"], D["ry"], D["gw"], D["sw"]
    k.sec("bodyModel")
    z = .90 if kind != "j" else 1.05
    for s in LR:
        rod((1.66, fy, s * z), (1.66, fy + .12, s * z), .035, "paint", "Headlights")
        cyl((1.60, fy + .16, s * z), (1.67, fy + .16, s * z), .05, .088, 8, "lamp")
        cyl((1.67, fy + .16, s * z), (1.73, fy + .16, s * z), .088, .088, 8, "lamp", lens=1)
    shovel, axe = (-1.05, 1.03) if kind != "j" else (-1.25, 1.22)
    rod((.45, fy + .03, shovel), (1.12, fy + .03, shovel), .032, "wood", "Shovel")
    side([(1.12, fy + .015), (1.40, fy + .015), (1.43, fy + .035), (1.12, fy + .045)], shovel - .09, shovel + .09, "steel")
    rod((.60, fy + .03, axe), (1.32, fy + .03, axe), .032, "wood", "Axe")
    box(1.27, 1.34, fy + .012, fy + .05, axe - .02, axe + .12, "steel")
    if kind == "l":
        luchs(k, D)
        return
    if kind == "j":
        # photographs show tools under slanted covers on the guards, a jack at the rear
        for s in LR:
            for x in (.55, -.25):
                k.hexa([(x - .012, fy, s * .72), (x - .012, fy, s * 1.20), (x - .012, fy + .02, s * 1.20), (x - .012, fy + .19, s * .72)],
                       [(x + .012, fy, s * .72), (x + .012, fy, s * 1.20), (x + .012, fy + .02, s * 1.20), (x + .012, fy + .19, s * .72)], "guard", "Stays of the guards")
            sbox(s, -1.45, -.85, fy, fy + .20, .80, 1.25, "bin3", "Tool boxes")
        box(-.70, -.35, fy, fy + .11, .98, 1.10, "tool", "Jack")
        box(-.80, -.68, fy, fy + .22, .95, 1.13, "steel")
        cyl((.02, fy + .07, .92), (.34, fy + .07, .92), .055, .055, 6, "extinguisher", "Fire extinguisher")
        rod((-.15, fy + .03, -.98), (.48, fy + .03, -.98), .03, "steel", "Crowbar")
        box(-.78, -.50, fy, fy + .13, -1.28, -1.0, "block", "Jack block")
        rod((-.58, fy, .86), (-.58, fy + .30, .86), .07, "cast", "Aerial")
        rod((-.58, fy + .30, .86), (-.58, fy + 2.1, .86), .018, "rod")
        return
    # G, H and M
    cyl((-.58, fy, 1.05), (-.58, fy + .30, 1.05), .095, .095, 8, "cast", "Foot of the aerial", flat=1)
    rod((-.58, fy + .30, 1.05), (-.58, fy + .42, 1.05), .05, "cast")
    rod((-.58, fy + .42, 1.05), (-.58, fy + 2.1, 1.05), .018, "rod")
    cyl((-.38, fy + .08, 1.02), (-.02, fy + .08, 1.02), .062, .062, 6, "extinguisher", "Fire extinguisher")
    cyl((-.02, fy + .08, 1.02), (.06, fy + .08, 1.02), .062, .02, 6, "extinguisher")
    sbox(-1, -1.52, -.78, fy, fy + .175, .93, 1.17, "bin3", "Tool box")
    box(-1.45, -.85, fy, fy + .08, 1.00, 1.09, "tool", "Jack")
    box(-1.56, -1.42, fy, fy + .20, .97, 1.13, "steel")
    box(-.66, -.36, fy, fy + .12, -1.17, -.93, "block", "Jack block")
    rod((-.28, fy + .03, -1.12), (.40, fy + .03, -1.12), .03, "steel", "Crowbar")
    rod((.15, fy + .03, .97), (.55, fy + .03, .97), .03, "steel", "Wire cutters")
    rod((.15, fy + .03, 1.10), (.55, fy + .03, 1.0), .03, "steel")
    rod((-1.30, fy + .025, 1.145), (.40, fy + .025, 1.145), .032, "cable", "Towing cable")


def luchs(k, D):
    """Fittings of the Ausf. L as the 4th Panzer Division used it in 1943."""
    box, rod, cyl, side, sbox = k.box, k.rod, k.cyl, k.side, k.sbox
    fy, ry, sw, hw = D["fy"], D["ry"], D["sw"], D["hw"]
    # 20 mm plate ahead of the bow
    (bx, by), (lx, ly) = D["bow"], D["low"]
    k.hexa([(lx + .10, ly - .06, -.64), (lx + .13, ly - .06, -.64), (bx + .12, by - .03, -.64), (bx + .09, by - .03, -.64)],
           [(lx + .10, ly - .06, .64), (lx + .13, ly - .06, .64), (bx + .12, by - .03, .64), (bx + .09, by - .03, .64)], "spaced", "Added plate ahead of the bow")
    for z in (-.45, .45):
        for y in (.62, .90):
            x = np.interp(y, (ly, by), (lx, bx))
            rod((x, y, z), (x + .11, y, z), .06, "cast", "Spacers")
    # spare links lie over the upper edge of the front
    spare(k, (1.265, ry - .02, 0), (0, 0, 1), (.90, .42, 0), 15, wide=.30)
    for z in (-.74, .74):
        box(1.17, 1.30, ry - .09, ry + .03, z - .015, z + .015, "cast", "Holders of the spare links")
    # left: three boxes for fuel cans with pressed crosses
    for x0, x1 in ((-.21, .345), (-.78, -.23), (-1.52, -.92)):
        sbox(-1, x0, x1, fy, ry - .035, sw + .005, D["gw"] - .035, "canbox", "Boxes for fuel cans")
    # right: long box, aerial with its star in front of it
    sbox(1, -1.44, .04, fy, fy + .20, sw + .02, 1.165, "bin3", "Long tool box")
    box(-1.45, .05, fy + .20, fy + .215, sw + .015, 1.17, "binlid2")
    cyl((.32, fy, 1.02), (.32, fy + .27, 1.02), .09, .09, 8, "cast", "Foot of the star aerial", flat=1)
    cyl((.32, fy + .27, 1.02), (.32, fy + .40, 1.02), .07, .02, 6, "cast")
    rod((.32, fy + .40, 1.02), (.32, 2.95, 1.02), .018, "rod", "Star aerial")
    for a in range(4):
        u = np.radians(45 + 90 * a)
        rod((.32, 2.90, 1.02), (.32 + .24 * np.cos(u), 3.07, 1.02 + .24 * np.sin(u)), .012, "rod")
    for s in LR:  # the rear corners of the superstructure are rounded boxes
        rod((-1.38, ry - .01, s * (hw + .08)), (-.80, ry - .01, s * (hw + .08)), .16, "super3", "Air intakes", h=.05)
    for x in (-1.62, -1.86):
        for z in (-.60, .60):
            rod((x - .05, 1.52, z), (x + .05, 1.525, z), .03, "cast", "Catches of the engine deck", h=.05)
    box(-1.98, -1.72, fy - .16, fy + .06, .86, 1.12, "bin3", "Box on the rear guard")
    cyl((-1.60, fy + .07, 1.02), (-1.48, fy + .07, 1.02), .05, .05, 6, "extinguisher", "Fire extinguisher")
    # turret: dischargers of the smoke candles, rod aerial at the rear
    k.sec("turretModel")
    R = TURRET["l"]["r"]
    for s in LR:
        rod((.36, R - .20, s * .66), (.72, R - .24, s * .635), .03, "cast", "Holder of the dischargers", h=.05)
        for i, x in enumerate((.42, .54, .66)):
            a = np.array((x - .03, R - .22, s * .69))
            d = np.array((.45, .80, s * (.42 - .08 * i)))
            d /= np.linalg.norm(d)
            cyl(a, a + d * .20, .052, .052, 6, "candle", "Smoke dischargers", flat=1)
    cyl((-.47, R - .05, -.47), (-.47, R + .10, -.47), .045, .03, 6, "cast", "Rod aerial")
    rod((-.47, R + .10, -.47), (-.47, 3.55, -.47), .016, "rod")


def build(k, kind):
    """Fills the model and returns the track: path, pitch in units, middle in metres."""
    hull(k, kind)
    track = suspension(k, kind)
    link(k, GEAR[kind]["half"], .02, track[1] / 1.44)
    turret(k, kind)
    fittings(k, kind)
    return track
