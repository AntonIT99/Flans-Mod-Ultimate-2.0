"""Paint of the Sd.Kfz. 250 Ausf. B: the running gear and fittings of the light half-tracks with bolts, weld seams and marks of the armour."""
import numpy as np

from paint_open import A, PX, HalfTrack, bolts, colours, cross, fbm, lines, mix
from markings import number

WHITE, BLACK, RED = (214, 208, 190), (30, 30, 32), (150, 40, 34)
MIDDLE = {"Upper side": (-.78, 1.33)}


class Armour(HalfTrack):
    text, ink, edge = "212", WHITE, BLACK

    def own(self, C, f, inside):
        part, mt, note, e, x, y, z = f.part, f.part.mat, f.part.note, f.e, f.x, f.y, f.z
        s = np.sign(f.nz) or 1
        if hasattr(part, "inward") and f.N @ part.inward > .7:  # faces that look into the crew compartment
            C = np.ones(f.X.shape) * self.inner * (.84 + .18 * fbm(f.X + 13, .25) + .05 * f.grain)[..., None]
            return bolts(C, x - .05, y - y.max() + .05, .17, 0, .009) if note == "Upper side" else C
        if mt == "flap" and max(abs(f.nz), abs(f.ny)) > .6:
            C = mix(C, C * 1.16, (e < PX) * .9)
            return lines(C, e - .035, .007, .6)
        if mt == "sidevisor" and abs(f.nz) > .6:
            C = mix(C, C * 1.16, (e < PX) * .8)
            return mix(C, (18, 18, 20), ((np.abs(y - y.mean()) < .012) & (np.abs(x - x.mean()) < .075)) * 1.)
        if mt == "satchel":
            return np.ones(f.X.shape) * A(92, 84, 62) * (.84 + .3 * fbm(f.X, .5))[..., None]
        if mt == "lid":
            if f.flat or f.r is not None:
                return lines(C, f.r - .05, .007)
            if f.ny > .5:
                return lines(mix(C, C * 1.16, (e < PX) * .9), e - .03, .007, .6)
        if mt == "under":
            return C * .62
        if mt == "guard" and f.ny > .7:  # tread pattern of the sheet
            i, j = np.floor(x / PX).astype(int), np.floor(z / PX).astype(int)
            return mix(C, C * .84, (((i + j) % 4 == 0) & (i % 2 == 0)) * .9)
        if mt == "turret":
            C = mix(C, C * 1.18, (e < PX) * .9)
            return bolts(C, x, y - y.min() - .035, .16, 0, .010) if part.face == 1 else C
        if mt != "paint":
            return C
        if note == "Upper side" and abs(f.nz) > .4:
            C = bolts(C, x - .05, y - 1.135, .19, 0, .010)
            C = lines(C, x + 2.085 - (y - LOW) * .1, .006, .4)
            u, v = MIDDLE[note]
            slope = (y - v) * 1.14
            if self.text:
                C = number(C, self.text, self.ink, self.edge, s * (x - u), slope, .42)
            return cross(C, x + 1.44, slope, .125)
        if note == "Lockers" and abs(f.nz) > .7 and np.ptp(x) > 1:
            return lines(C, y - LOW + .015, .006, .5)
        if note == "Rear door" and f.N @ part.inward < -.7:
            C = mix(C, C * 1.18, (e < PX) * .9)
            C = lines(C, e - PX * 1.6, .006, .6)
            closed = part.sec == "bodyDoorCloseModel"
            return cross(C, z - .05, y - 1.22 + (0 if self.plain else .0), .10) if closed and not self.plain else C
        if note == "Rear plate" and f.nx < -.5:
            return bolts(C, np.abs(z) - .50, y, 9., .13, .010)
        if note == "Driver's plate" and f.nx > .4:
            C = bolts(C, z, y - 1.335, .18, 0, .010)
            return bolts(C, z, y - 1.575, .18, 0, .010)
        if note == "Bonnet" and f.ny > .8:
            C = bolts(C, x - .05, np.abs(z) - (.862 - (x - .304) * .235) + .045, .17, 0, .010)
            return lines(C, x - .78, .007, .5)
        if note == "Bonnet side":
            return bolts(C, x - .05, y - (1.30 - (x - .304) * .0926) + .05, .19, 0, .010)
        if note == "Nose" and f.nx > .4:
            return mix(C, C * 1.15, (e < PX) * .8)
        if note == "Shield":
            return bolts(mix(C, C * 1.2, (e < PX) * .9), z, e - .04, .09, 0, .009)
        if note == "Roof" and f.ny > .8:
            return lines(C, e - .02, .005, .3)
        return C


LOW = 1.10
YELLOW = dict(paint="yellow", inner="yellow", tarpaulin="tan", amount=.42)
STRIPES = dict(paint="stripes", inner="yellow", tarpaulin="tan")
PATCHES = dict(paint="patches", inner="yellow", tarpaulin="tan")
AMBUSH = dict(paint="ambush", inner="yellow", tarpaulin="tan")
WINTER = dict(paint="winter", inner="yellow", tarpaulin="tan")
GREY = dict(paint="grey", inner="grey", tarpaulin="field")
SCHEMES = {
    "sdkfz_250_1": {"yellow": YELLOW, "tricolour": STRIPES, "ambush": AMBUSH, "winter": WINTER},
    "sdkfz_250_7": {"yellow": YELLOW, "tricolour": PATCHES, "green": dict(STRIPES, paint="green_stripes"), "winter": WINTER},
    "sdkfz_250_8": {"yellow": YELLOW, "tricolour": STRIPES, "ambush": AMBUSH, "winter": WINTER},
    "sdkfz_250_9": {"yellow": YELLOW, "tricolour": PATCHES, "ambush": AMBUSH, "winter": WINTER},
    "sdkfz_250_10": {"yellow": YELLOW, "tricolour": STRIPES, "brown": dict(STRIPES, paint="brown_stripes"), "winter": WINTER},
}
TEXT = {"sdkfz_250_1": ("212", "WH-726481"), "sdkfz_250_7": ("234", "WH-814305"), "sdkfz_250_8": ("141", "WH-953172"), "sdkfz_250_9": ("121", "WH-870264"),
        "sdkfz_250_10": ("221", "WH-641593")}


def painter(v, name):
    s = dict(SCHEMES[v.kind][name])
    winter = s["paint"] == "winter"
    text, plate = TEXT[v.kind]
    p = Armour(v.tank, s, plate, 17.)
    p.text, p.plain = text, name == "ambush"
    p.white = winter
    if winter:
        p.ink, p.edge = RED, None
    clean = Armour(v.tank, dict(s, paint="yellow"), plate, 17.) if winter else p
    clean.text, clean.plain = p.text, p.plain
    return colours(v, p, clean)
