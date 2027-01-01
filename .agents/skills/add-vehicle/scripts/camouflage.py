"""Camouflage patterns of German vehicles by position in metres, shared by the painters so that all vehicles wear the same paint."""
import numpy as np

from vehicle_kit import noise


def A(*c):
    return np.array(c, float)


YEL, GRN, BRN, GRY, PRIMER = A(174, 154, 106), A(84, 92, 64), A(92, 62, 46), A(76, 82, 86), A(122, 68, 52)
LIGHT_PRIMER = A(168, 166, 152)  # guns left the works in it and were often not painted over in the last year


def mix(a, b, t):
    t = np.clip(t, 0, 1)[..., None]
    return a * (1 - t) + np.array(b, float) * t


def ramp(v, a, k):
    return np.clip((v - a) * k + .5, 0, 1)


def bmm_ambush(M):
    """Ambush scheme of BMM from August 1944: wide slanting bands whose edges are rows of half circles, and small light and dark dabs over everything."""
    size, C = .15, np.ones(M.shape) * YEL
    wave = lambda c, at: (c[..., 0] + .75 * c[..., 1] + .35 * c[..., 2] + .10 * np.sin(c[..., 1] * 5 + c[..., 2] * 2) + at) % 1.75
    cell = np.floor(M / size)
    for paint, at in ((GRN, 0.), (BRN, .88)):
        inside = np.zeros(M.shape[:-1], bool)
        for i in np.ndindex(3, 3, 3):  # a band is all balls of a lattice whose middle lies in it
            c = (cell + np.array(i) - .5) * size
            inside |= (wave(c, at) < .46) & (((M - c) ** 2).sum(-1) < (size * .80) ** 2)
        C = mix(C, paint, inside * 1.)
    cell = np.floor(M / .105)
    chance = lambda k: np.modf(np.abs(np.sin((cell * A(12.9898, 78.233, 37.719)).sum(-1) + k) * 43758.5453))[0]
    middle = .5 + .45 * (np.stack([chance(1), chance(2), chance(3)], -1) - .5)
    dab = (np.abs((M / .105) % 1 - middle).max(-1) < .13 + .09 * chance(4)) & (chance(0) > .42)
    return mix(C, np.where((C[..., 0] > 150)[..., None], np.where((chance(5) > .5)[..., None], GRN, BRN), YEL), dab * .92)


def camouflage(kind, M, shift=0.):
    """Colour of the sprayed paint at a position in metres. shift: another part of the pattern, so that two tanks differ."""
    M = M + shift
    y, o = M[..., 1], np.ones(M.shape)
    q = M + np.stack([y * .8, y * 0, y * 0], -1)  # leans forward, as sprayed from the ground
    stripe = lambda s, f: noise(q * A(1, .35, .8) + s, f) + .20 * noise(M + s * 2, 4.2)
    if kind in ("grey", "grey_winter"):
        return o * GRY
    if kind in ("colourful", "colourful_soft", "colourful_cut"):  # Buntfarbenanstrich: earth yellow, green and brown in large fields, until 1937
        sharp, size = {"colourful": (16, 1.), "colourful_soft": (5, 1.), "colourful_cut": (30, .55)}[kind]  # sprayed edges, or small spots with hard ones
        g = noise(q * A(1, .8, 1) / size + 12.9, 1.15) + .14 * noise(M + 3, 3.6)
        b = noise(q * A(.9, 1, 1) / size + 57.3, 1.1) + .14 * noise(M + 11, 3.6)
        return mix(mix(o * A(160, 134, 84), (78, 88, 62), ramp(g, .55, sharp)), (96, 68, 50), ramp(b, .60, sharp))
    if kind == "grey_brown":  # dark grey and a third of dark brown with blurred borders, 1937 to 1940
        return mix(o * GRY, (78, 66, 56), ramp(stripe(21.4, 1.05), .66, 5))
    if kind == "africa41":  # yellow brown with a third of grey green, March 1941
        return mix(o * A(160, 132, 84), (124, 112, 80), ramp(stripe(14.1, 1.0), .66, 5))
    if kind == "tropen":  # yellow brown alone, as delivered in 1941
        return o * A(160, 132, 84)
    if kind == "africa42":  # brown with a third of grey, March 1942
        return mix(o * A(166, 142, 104), (122, 116, 102), ramp(stripe(37.9, 1.0), .66, 5))
    if kind in ("yellow", "winter"):
        return o * YEL
    if kind == "stripes":
        return mix(mix(o * YEL, GRN, ramp(stripe(14.1, 1.75), .67, 7)), BRN, ramp(stripe(47.3, 1.65), .72, 7))
    if kind == "green_stripes":
        return mix(o * YEL, GRN, ramp(stripe(14.1, 1.75), .66, 7))
    if kind == "plain_green":
        return o * GRN
    if kind == "brown_stripes":
        return mix(o * YEL, BRN, ramp(stripe(47.3, 1.65), .66, 7))
    if kind == "net":
        return mix(o * YEL, GRN, ramp(np.abs(stripe(31.7, 1.35) - .62), .09, -16))
    if kind == "patches":
        return mix(mix(o * YEL, GRN, ramp(noise(q * A(1, .8, 1) + 8.3, 1.35) + .16 * noise(M + 9, 4.5), .56, 10)), BRN, ramp(noise(q * A(1, .8, 1) + 71.2, 1.3) + .16 * noise(M + 19, 4.5), .66, 10))
    if kind == "winding":  # thin, soft lines of green and brown that wind over the whole vehicle, second Maus in 1944
        line = lambda s, f, w: ramp(-np.abs(noise(M * A(1, .9, 1) + s, f) + .08 * noise(M + s * 2, 4.2) - .54), -w, 20)
        return mix(mix(o * YEL, GRN, line(23.1, 1.15, .046) * .95), BRN, line(61.7, 1.05, .040) * .95)
    if kind == "upright":  # broad, clear stripes that stand upright and have a yellow gap between them, first Maus in 1944
        t = (M[..., 0] + .30 * M[..., 2] + .16 * np.sin(y * 2.3 + M[..., 0]) + 1.1 * noise(M * A(1, .5, 1) + 4.7, .8)) % 2.2
        return mix(mix(o * YEL, GRN, ramp(.30 - np.abs(t - .40), 0, 30)), BRN, ramp(.26 - np.abs(t - 1.50), 0, 30))
    if kind == "dark_primer":
        return o * PRIMER * .78
    if kind == "light_primer":
        return o * LIGHT_PRIMER
    if kind == "bands":  # broad upright bands of yellow with narrower ones of brown over green, hard edges, 1945
        x, z = M[..., 0], M[..., 2]
        wave = x + .34 * y + .5 * z + .09 * np.sin(y * 5 + z * 2) + .05 * np.sin(y * 11 + x)
        t = (wave / 1.16) % 1
        return mix(mix(o * GRN, YEL, (t < .40) * 1.), BRN, ((t > .58) & (t < .82)) * 1.)
    if kind == "bmm_ambush":
        return bmm_ambush(M)
    if kind == "bmm_bands":  # dark ground with few thin, light and wavy bands, BMM from November 1944
        x, z = M[..., 0], M[..., 2]
        wave = x + .9 * y + .30 * z + .10 * np.sin(y * 9 + z * 3) + .07 * np.sin(x * 7 + z * 5 + 1)
        C = mix(o * GRN * .92, BRN, ramp(noise(q * A(1, .8, 1) + 12.4, 1.2), .56, 30))
        return mix(C, YEL, (np.abs((wave + .2) % .86 - .43) < .050) * 1.)
    if kind == "skoda_patches":  # hard rounded patches that fit into each other, Skoda in 1945
        C = mix(o * YEL, GRN, ramp(noise(M * A(1, 1.1, 1) + 24.6, 2.1), .50, 60))
        return mix(C, BRN, ramp(noise(M * A(1, 1.1, 1) + 81.9, 2.0), .60, 60))
    n = noise(q * A(1, .8, 1) + 33.7, 1.3) + .12 * noise(M + 5, 3.6)
    m = noise(q * A(.9, 1, 1) + 66.1, 1.2) + .12 * noise(M + 7, 3.6)
    if kind == "primer":  # red primer with a few hard fields of yellow, as delivered from September 1944
        return mix(o * PRIMER, YEL, ramp(n, .64, 45))
    if kind == "plain_primer":
        return o * PRIMER
    if kind == "primer_green":  # red primer with fields of dark yellow and green sprayed over it at the works, last months of the war
        return mix(mix(o * PRIMER, YEL, ramp(n, .53, 45)), GRN, ramp(m, .55, 45))
    if kind == "primer_three":  # all three colours in hard fields, with the primer showing between them
        return mix(mix(mix(o * PRIMER, YEL, ramp(n, .47, 45)), GRN, ramp(m, .56, 45)), BRN, ramp(noise(q * A(1, .8, 1) + 91.4, 1.3) + .12 * noise(M + 13, 3.6), .68, 45))
    if kind == "green":  # green over the whole tank with hard fields of yellow and brown
        return mix(mix(o * GRN, BRN, ramp(n, .64, 45)), YEL, ramp(m, .70, 45))
    # ambush: hard fields with dots of the neighbouring colours
    a, b = ramp(n, .58, 45), ramp(m, .66, 45)
    C = mix(mix(o * YEL, GRN, a), BRN, b)
    cell = np.floor(M / .125)
    chance = lambda k: np.modf(np.abs(np.sin((cell * A(12.9898, 78.233, 37.719)).sum(-1) + k) * 43758.5453))[0]
    keep = chance(0)
    middle = .5 + .36 * (np.stack([chance(1), chance(2), chance(3)], -1) - .5)
    d = np.sqrt((((M / .125) % 1 - middle) ** 2).sum(-1))
    dot = (d < .22 + .14 * chance(4)) & (keep > .45)
    return mix(C, np.where((np.maximum(a, b) > .5)[..., None], YEL, np.where((keep > .7)[..., None], GRN, BRN)), dot * .92)
