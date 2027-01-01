"""Lines, bolts, numbers and crosses for painters. Positions are in metres on the face that is painted."""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

from camouflage import mix

TEXTS = {}


def lines(C, d, w=.016, k=.55):
    """A dark joint where the distance d is below w."""
    return mix(C, C * .5, (np.abs(d) < w) * k * 1.7)


def bolts(C, u, v, su, sv, r=.016):
    """Rows of bolt heads: su, sv spacing; light above, shadow below."""
    a = (u + su / 2) % su - su / 2
    b = (v + sv / 2) % sv - sv / 2 if sv else v
    d = np.hypot(a, b)
    return mix(mix(C, C * 1.30, (d < r) * .9), C * .55, ((np.hypot(a, b + r * 1.1) < r) & (d >= r)) * .8)


def text(t):
    """Masks of a number and of the same with its outline, 200 x 380 pixels."""
    if t not in TEXTS:
        font = ImageFont.truetype("C:/Windows/Fonts/bahnschrift.ttf", 150)
        font.set_variation_by_axes([600, 85])
        im = Image.new("L", (380, 200))
        ImageDraw.Draw(im).text((190, 100), t, 255, font, anchor="mm")
        TEXTS[t] = np.array(im) / 255., np.array(im.filter(ImageFilter.MaxFilter(13))) / 255.
    return TEXTS[t]


def number(C, t, fill, outline, u, v, h):
    """u, v from the middle of the number, v up; h: height of its field, twice that of the digits. Without fill or outline that part is left out."""
    f, o = text(t)
    k = 200 / h
    i, j = (100 - v * k).astype(int), (190 + u * k).astype(int)
    ok = (i >= 0) & (i < 200) & (j >= 0) & (j < 380)
    i, j = i.clip(0, 199), j.clip(0, 379)
    if outline is not None:
        C = mix(C, outline, np.where(ok, o[i, j] * (1 - f[i, j]) if fill is None else o[i, j], 0) * .95)
    return C if fill is None else mix(C, fill, np.where(ok, f[i, j], 0))


def word(C, t, fill, u, v, h):
    """A word in capitals of the height h; u, v from its middle, v up."""
    if (t, "word") not in TEXTS:
        font = ImageFont.truetype("C:/Windows/Fonts/bahnschrift.ttf", 140)
        im = Image.new("L", (int(font.getlength(t)) + 8, 104))
        ImageDraw.Draw(im).text((im.width / 2, 102), t, 255, font, anchor="ms")
        TEXTS[t, "word"] = np.array(im) / 255.
    f = TEXTS[t, "word"]
    k = 100 / h
    return stencil(C, f, fill, u * k, v * k)


def stencil(C, f, fill, u, v):
    """A mask from 0 to 1; u, v in its pixels from its middle, v up."""
    i, j = np.floor(f.shape[0] / 2 - v).astype(int), np.floor(f.shape[1] / 2 + u).astype(int)
    ok = (i >= 0) & (i < f.shape[0]) & (j >= 0) & (j < f.shape[1])
    return mix(C, fill, np.where(ok, f[i.clip(0, f.shape[0] - 1), j.clip(0, f.shape[1] - 1)], 0))


def cross(C, u, v, s):
    """Balkenkreuz with arms of the length s."""
    a, b = np.abs(u) / s, np.abs(v) / s

    def arm(w):
        return ((a < w) & (b < 1)) | ((b < w) & (a < 1))

    return mix(mix(C, (212, 208, 196), arm(.37) * 1.), (26, 26, 28), arm(.18) * 1.)
