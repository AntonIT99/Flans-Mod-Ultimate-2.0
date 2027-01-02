"""Paint of the Sd.Kfz. 10 and 10/5: the painter of the trucks for the body, gun_paint.py for the gun and its magazines."""
import numpy as np

import demag  # noqa: F401, puts the folders of the kit on the path
import gun_paint
import sdkfz_7
from truck_paint import A, PX, bolts, cross, fbm, lines, mix

WHITE = (214, 208, 190)
GUN_PARTS = {"mesh", "magazine", "shell", "shellhe", "case", "ammobin", "ammolid", "shield", "cast", "breech", "cradle", "handwheel", "radio", "barrel"}


class HalfTrack(sdkfz_7.Paint):
    """Running gear of the light half-tracks: pressed road wheels with six oval openings."""

    def wheel(self, C, f):
        part, mt, r, th = f.part, f.part.mat, f.r, f.th
        if mt != "road":
            return super().wheel(C, f)
        rubber, R = self.rubber(f), part.rad / self.U
        if not f.flat:
            return rubber
        C = C * ((1 - .22 * np.clip(f.V[..., 1] / self.U / R, -1, 1)))[..., None]
        d = np.hypot((th / (2 * np.pi) * 6 % 1 - .5) * 2 * np.pi * r / 6 * .72, r - R * .60)
        C = mix(C, C * 1.22, (np.abs(d - .050) < .009) * .9)
        C = mix(C, (24, 22, 20), (d < .043) * 1.)
        C = mix(C, C * .5, (np.abs(r - R * .84) < .007) * .9)
        C = mix(C, C * 1.2, (np.abs(r - R * .80) < .007) * .8)
        C = bolts(C, th * R * .34, r - R * .34, R * .34 * 2 * np.pi / 6, 0, .009)
        return mix(C, rubber, (r > R * .86) * 1.)


class Soft(HalfTrack):
    """The open body of the tractor."""

    def seams(self, C, f, cloth):
        if cloth == "top":
            for x in (.12, -.63, -1.42):
                C = lines(C, f.x - x, .006, .5)
        if cloth == "side" and np.ptp(f.y) > .3:
            C = lines(C, f.e - .03, .005, .5)
        if cloth == "rear" and f.nx < -.5:  # small window of celluloid
            d = np.maximum(np.abs(f.z) - .22, np.abs(f.y - 1.56) - .08)
            C = mix(mix(C, C * .55, (np.abs(d) < .016) * 1.), (118, 120, 108), (d < -.012) * .9)
        return C

    def own(self, C, f, inside):
        part, mt, note, e, x, y, z = f.part, f.part.mat, f.part.note, f.e, f.x, f.y, f.z
        if mt == "canvas" and getattr(part, "fold", 0):
            return lines(C, e - .02, .005, .3)
        if mt == "bonnet" and abs(f.nz) > .5:
            on = (np.abs(y - 1.09 + (x - 1.4) * .05) < .10) & (x > 1.16) & (x < 1.92)
            C = mix(C, (34, 34, 34), (on & (x % .0625 < .022)) * .85)
            C = mix(C, C * 1.15, (on & (np.abs(x % .0625 - .032) < .008)) * .9)
            C = lines(C, y - .93, .007, .5)
        if mt == "bonnet" and f.ny > .7:
            C = lines(C, z, .008, .6)
        if mt == "guard" and note == "Track guards" and f.ny > .7:  # tread pattern of the sheet
            i, j = np.floor(x / PX).astype(int), np.floor(z / PX).astype(int)
            C = mix(C, C * .84, (((i + j) % 4 == 0) & (i % 2 == 0)) * .9)
        if mt != "paint":
            return C
        if note == "Sides of the track guards" and abs(f.nz) > .7:
            C = lines(C, np.where(x < .9, (x + .05) % .74 - .37, 9.), .007, .6)  # lids of the tool boxes
            C = bolts(C, x - .1, y - .91, .185, 0, .009)
        if note == "Cowl" and self.looks_in(f):
            C = np.ones(f.X.shape) * self.inner * (.88 + .18 * fbm(f.X, .4))[..., None]
        if getattr(part, "rear", 0) and f.nx < -.5:
            C = bolts(C, z, y - 1.22, .22, 0, .010)
            C = bolts(C, np.abs(z) - .64, y, 9., .14, .010)
            if not self.white:
                C = cross(C, z - .50, y - 1.12, .10)
        if note == "Wall behind the front seats":
            C = bolts(C, z, y - y.max() + .04, .16, 0, .009)
        if note == "Side pieces":
            C = mix(C, C * 1.15, (e < PX) * .8)
        return C

    def looks_in(self, f):
        return f.N @ (A(.3, 1.1, 0) - A(f.x.mean(), f.y.mean(), f.z.mean())) > 0


def colours(v, painter, clean, rings=0):
    """One colour function for the vehicle and the gun on it."""
    gun = gun_paint.painter(v, painter, clean, (None, WHITE, WHITE, rings))

    def shade(p, X, N, e):
        if p.sec in ("turretModel", "barrelModel", "animBarrelModel") or p.mat in GUN_PARTS:
            C = gun(p, X, N, e)
            return C * .86 if p.mat == "shield" and N[0] < -.3 else C
        return painter(p, X, N, e)

    return shade


SCHEMES = {
    "sdkfz_10": {
        "grey": dict(paint="grey", inner="grey", tarpaulin="field"),
        "africa": dict(paint="africa41", inner="tropen", tarpaulin="tan", amount=.55),
        "tricolour": dict(paint="stripes", inner="yellow", tarpaulin="field"),
        "winter": dict(paint="grey_winter", inner="grey", tarpaulin="field"),
    },
    "sdkfz_10_5": {
        "yellow": dict(paint="yellow", inner="yellow", tarpaulin="tan", amount=.50),
        "grey": dict(paint="grey", inner="grey", tarpaulin="field"),
        "tricolour": dict(paint="patches", inner="yellow", tarpaulin="field"),
        "winter": dict(paint="grey_winter", inner="grey", tarpaulin="field"),
    },
}
NUMBER = {"sdkfz_10": "WH-182654", "sdkfz_10_5": "WL-317402"}


def painter(v, name):
    s = SCHEMES[v.kind][name]
    p = Soft(v.tank, s, NUMBER[v.kind], 11.)
    clean = Soft(v.tank, dict(s, paint="grey"), NUMBER[v.kind], 11.) if s["paint"] == "grey_winter" else p
    return colours(v, p, clean)
