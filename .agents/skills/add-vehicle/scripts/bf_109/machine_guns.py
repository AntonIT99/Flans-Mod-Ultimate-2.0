"""The machine guns of the Bf 109 as weapons for the hand: models, skins, icons, definitions, names and classes of MG 17, MG 131, MG FF, MG FF/M, MG 151/15 and MG 151/20.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_109/machine_guns.py [folder for preview pictures]
They are shown as converted for use on the ground, with pistol grip, shoulder rest, bipod and iron sights, as photographs show the MG 131. No source gives the
exact shape of these fittings, so they are the same plain ones on all guns.
The MG FF is turned by a quarter, with its drum on the left instead of on top, or the drum would stand in front of the sights.

x runs forward, y up from the axis of the bore and z to the right, in metres. Handheld weapons have 20 units per metre here, and the scale of the definition follows
the formula in the AGENTS.md of the pack.
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path[:0] = [str(Path(__file__).resolve().parents[1]), str(Path(__file__).resolve().parent)]
import vehicle_kit as kit  # noqa: E402
import plane_definitions as texts  # noqa: E402
from categories import CARRIED  # noqa: E402
from vehicle_kit import Model, fbm, icon, number, pack, paint, read_back, render, save_class, shape_box  # noqa: E402

PACK = Path("src/wolffgermanypack")
JAVA = PACK / "java/com/flansmod/client/model/wolffgermany"
ASSETS = PACK / "resources/assets/flansmod/textures"
UNITS, DENSITY, WIDTH = 20., 6, 256
GRIP = 2.05  # height of the top of the grip in units, as on the MG 34: there is the hand
SIDES = (-1, 1)

# kind: class, name for the comment, file of skin and icon, length without the shoulder rest in mm
GUNS = {"17": ("MG17", "MG 17", "17", 1175), "131": ("MG131", "MG 131", "131", 1185), "ff": ("MGFF", "MG FF and MG FF/M", "ff", 1337), "151": ("MG151", "MG 151/15", "151", 1916),
        "151_20": ("MG15120", "MG 151/20", "151_20", 1766)}
REAR = -.10  # rear end of the receiver
# what the machine guns of other planes change, see bf_110/machine_guns.py
OFF = {"MGFF": ("drum comes off to the left", "0F, -0.1F, -0.9F")}  # class: how the ammunition comes off
MORE = {}  # item: further lines of the definition
BEHIND = "MG42"  # class of the team that these follow


class Gun(Model):
    def __init__(self, depth):
        """depth: from the bore down to the underside of the receiver, where the grip sits."""
        super().__init__(UNITS, GRIP + depth * UNITS)
        self.depth = depth
        self.sections = {k: [] for k in ("gunModel", "bipodLeftModel", "bipodRightModel", "ammoModel")}
        self.section("gunModel")

    def hexagon(self, a, b, r0, r1, material, note, sides=8, **extra):
        self.cyl(a, b, r0, r1, sides, material, note, **extra)

    def grip(self):
        d = -self.depth
        self.side([(-.045, d), (.012, d), (-.014, d - .105), (-.066, d - .098)], -.0135, .0135, "grip", "pistol grip")
        self.side([(-.040, d - .012), (.005, d - .012), (-.015, d - .092), (-.056, d - .087)], -.0165, .0165, "grip", "panels of the grip")
        self.side([(-.068, d - .095), (-.012, d - .103), (-.014, d - .112), (-.070, d - .104)], -.0145, .0145, "steel", "foot of the grip")
        self.box(-.06, .09, d - .006, d, -.018, .018, "light", "plate of the grip")
        for a, b in (((.072, d - .004), (.068, d - .040)), ((.068, d - .040), (.030, d - .046)), ((.030, d - .046), (.004, d - .038))):
            self.rod((*a, 0), (*b, 0), .005, "steel", "trigger guard")
        self.side([(.030, d), (.042, d), (.036, d - .018), (.040, d - .032), (.031, d - .030), (.027, d - .016)][:4], -.004, .004, "light", "trigger")

    def rest(self, x, y, length=.25):
        """Shoulder rest of two tubes, a brace and a pad."""
        end = x - length
        self.box(x - .018, x, y - .030, y + .022, -.022, .022, "steel", "socket of the shoulder rest")
        self.rod((x - .01, y + .008, 0), (end + .012, y + .008, 0), .016, "light", "upper tube")
        self.rod((x - .01, y - .020, 0), (end + .012, y - .075, 0), .012, "light", "lower tube")
        self.rod((x - length * .55, y + .008, 0), (x - length * .55, y - .046, 0), .010, "light", "brace")
        self.side([(end - .004, y - .105), (end + .016, y - .100), (end + .016, y + .030), (end - .008, y + .034)], -.021, .021, "grip", "shoulder pad")
        self.side([(end - .010, y - .106), (end - .003, y - .106), (end - .007, y + .035), (end - .014, y + .035)], -.019, .019, "steel", "plate of the pad")

    def sights(self, rear, base, front, ring, height):
        """rear, front: x; base, ring: y where they stand; height: y of the line of sight."""
        self.box(rear - .020, rear + .016, base - .004, base + .007, -.019, .019, "light", "foot of the rear sight")
        self.box(rear - .005, rear + .002, base + .006, height - .017, -.0185, .0185, "steel", "leaf of the rear sight")
        for s in SIDES:
            self.box(rear - .005, rear + .002, height - .017, height, *sorted((s * .0120, s * .0185)), "steel", "posts of the notch")
        self.box(front - .014, front + .014, ring - .003, ring + .008, -.010, .010, "light", "foot of the front sight")
        self.box(front - .004, front + .004, ring + .007, height - .003, -.0038, .0038, "steel", "front sight")
        self.rail = (.11, base)
        self.sight = (rear - .005) * self.U, (height - .003) * self.U + self.G

    def bipod(self, x, y, length, r):
        """Folded under the barrel; the game turns the legs about the hinge when the shooter crouches."""
        self.hexagon((x - .018, 0, 0), (x + .018, 0, 0), r + .005, r + .005, "light", "clamp of the bipod")
        self.box(x - .014, x + .014, y - .006, -r, -.020, .020, "light", "head of the bipod")
        for s, name in ((-1, "bipodLeftModel"), (1, "bipodRightModel")):
            self.section(name)
            a, b = np.array((x - .012, y - .012, s * .0135)), np.array((x - length, y - .034, s * .022))
            k = a + (b - a) * .52
            self.rod(a, k, .010, "steel", "leg of the bipod")
            self.rod(k, b, .008, "steel", "lower leg")
            self.rod(k + (a - b) * .03, k + (b - a) * .03, .014, "light", "catch")
            self.rod(b, b + (-.022, -.014, 0), .014, "steel", "foot")
        self.section("gunModel")
        self.hinge = np.array(((x - .012) * self.U, (y - .012) * self.U + self.G, .27))

    def belt(self, x, y, z, case, bullet, d, pitch, count):
        """Cartridges hanging from the feed on the left. x: rear end of the cases, y: uppermost round."""
        self.section("ammoModel")
        for i in range(count):
            c = (x, y - i * pitch, z - (.004 if i else 0))
            at = lambda f, c=c: (c[0] + f, c[1], c[2])  # noqa: E731
            self.cyl(at(0), at(case * .80), d / 2, d / 2 * .95, 6, "brass", "cartridges")
            self.cyl(at(case * .80), at(case), d / 2 * .95, d / 2 * (.72 if d < .016 else .84), 6, "brass")
            self.cyl(at(case), at(case + bullet), d / 2 * (.68 if d < .016 else .80), d * .10, 6, "tracer" if i % 3 == 0 else "bullet")
            for f in (.22, .62):
                self.box(x + case * f, x + case * f + .007, c[1] - pitch / 2, c[1] + pitch / 2, c[2] - d * .58, c[2] + d * .58, "link", "links of the belt")
        self.section("gunModel")


def mg17():
    m = Gun(.046)
    m.box(REAR, .40, -.046, .030, -.030, .030, "steel", "receiver")
    m.plan([(REAR, -.030), (.40, -.030), (.40, .030), (REAR, .030)], .030, .038, "steel", "rounded top of the receiver")
    m.hexagon((REAR - .030, 0, 0), (REAR, 0, 0), .026, .030, "light", "end cap")
    m.side([(.04, .036), (.38, .036), (.36, .056), (.12, .056)], -.026, .026, "steel", "feed cover")
    m.box(.085, .105, .054, .062, -.012, .012, "light", "catch of the cover")
    m.box(.19, .32, -.028, .024, -.056, .050, "steel", "feed")
    m.box(.20, .31, .024, .030, -.052, .046, "light", "feed plate")
    m.hexagon((-.04, -.010, .042), (.17, -.010, .042), .012, .012, "light", "pneumatic cocking cylinder", sides=6)
    m.hexagon((.17, -.010, .042), (.185, -.010, .042), .008, .008, "steel", "connection", sides=6)
    m.box(-.05, -.03, -.018, .004, .030, .050, "steel", "bracket")
    m.box(.12, .135, .004, .016, .030, .060, "steel", "cocking handle")
    for x in (-.07, .345):
        m.box(x, x + .03, -.058, -.046, -.020, .020, "light", "mounting lugs")
    m.hexagon((.40, 0, 0), (.425, 0, 0), .030, .030, "light", "collar")
    m.hexagon((.425, 0, 0), (.98, 0, 0), .0215, .0215, "jacket", "perforated jacket")
    for x in (.60, .79):
        m.hexagon((x, 0, 0), (x + .012, 0, 0), .0235, .0235, "light", "rings")
    m.hexagon((.98, 0, 0), (1.01, 0, 0), .024, .020, "light", "front bearing")
    m.hexagon((1.01, 0, 0), (1.03, 0, 0), .013, .013, "barrel", "barrel")
    m.hexagon((1.03, 0, 0), (1.075, 0, 0), .014, .024, "light", "flash hider")
    m.grip()
    m.rest(REAR - .03, 0)
    m.sights(.24, .056, .93, .0215, .088)
    m.bipod(.90, -.030, .30, .0215)
    m.belt(.205, -.004, -.068, .068, .036, .0145, .0165, 13)
    m.muzzle = 1.075
    return m


def mg131():
    m = Gun(.062)
    m.box(REAR, .50, -.040, .034, -.036, .036, "steel", "receiver")
    m.side([(REAR, -.040), (.46, -.040), (.44, -.062), (-.08, -.062)], -.030, .030, "steel", "lower receiver")
    m.side([(.02, .034), (.49, .034), (.47, .054), (.08, .054)], -.034, .034, "steel", "cover")
    for x in (.10, .30, .43):
        m.box(x, x + .016, .052, .060, -.030, .030, "light", "ribs of the cover")
    m.box(REAR - .028, REAR, -.045, .030, -.030, .030, "light", "end plate")
    m.box(.27, .43, -.034, .026, -.064, .056, "steel", "feed")
    m.box(.28, .42, .026, .033, -.060, .050, "light", "feed plate")
    m.box(-.06, .07, -.020, .020, -.056, -.036, "light", "electric firing gear")
    m.rod((.07, .0, -.047), (.27, -.02, -.050), .008, "barrel", "cable")
    m.hexagon((-.02, .004, .048), (.20, .004, .048), .013, .013, "light", "cocking cylinder", sides=6)
    m.box(.11, .13, .010, .024, .036, .074, "steel", "cocking handle")
    for x in (.02, .36):
        m.box(x, x + .04, -.074, -.062, -.022, .022, "light", "mounting lugs")
    m.hexagon((.50, 0, 0), (.53, 0, 0), .036, .036, "light", "collar")
    m.hexagon((.53, 0, 0), (.72, 0, 0), .029, .029, "jacket", "perforated sleeve")
    m.hexagon((.72, 0, 0), (.74, 0, 0), .031, .024, "light", "end of the sleeve")
    m.hexagon((.74, 0, 0), (1.06, 0, 0), .0165, .0135, "barrel", "barrel")
    m.hexagon((1.06, 0, 0), (1.085, 0, 0), .018, .018, "light", "muzzle ring")
    m.grip()
    m.rest(REAR - .028, 0)
    m.sights(.26, .056, .99, .0145, .094)
    m.bipod(.84, -.028, .30, .0165)
    m.belt(.285, -.006, -.078, .066, .046, .0185, .0225, 10)
    m.muzzle = 1.085
    return m


def mgff():
    m = Gun(.056)
    m.hexagon((REAR, 0, 0), (.50, 0, 0), .043, .043, "steel", "receiver")
    m.box(REAR + .01, .46, -.056, -.030, -.026, .026, "steel", "lower receiver")
    m.hexagon((REAR - .035, 0, 0), (REAR, 0, 0), .032, .044, "light", "end cap")
    m.hexagon((REAR - .045, 0, 0), (REAR - .035, 0, 0), .018, .018, "steel", "screw of the cap", sides=6)
    m.box(.02, .44, .036, .048, -.018, .018, "steel", "rail on the receiver")
    m.box(.235, .405, -.038, .038, -.060, -.030, "light", "mouth of the drum")
    m.box(.225, .235, -.030, .030, -.066, -.030, "steel", "catch of the drum")
    m.box(.22, .38, -.020, .020, .036, .050, "dark", "ejection port")
    m.hexagon((-.04, -.020, .050), (.18, -.020, .050), .013, .013, "light", "cocking cylinder", sides=6)
    m.box(.09, .11, .000, .014, .040, .080, "steel", "cocking handle")
    m.hexagon((.50, 0, 0), (.535, 0, 0), .050, .050, "light", "collar")
    m.hexagon((.535, 0, 0), (.60, 0, 0), .040, .034, "steel", "bearing of the spring")
    m.hexagon((.60, 0, 0), (.80, 0, 0), .029, .029, "spring", "recoil spring")
    m.hexagon((.80, 0, 0), (.825, 0, 0), .033, .033, "light", "ring of the spring")
    m.hexagon((.825, 0, 0), (1.20, 0, 0), .0195, .0155, "barrel", "barrel")
    m.hexagon((1.20, 0, 0), (1.237, 0, 0), .0215, .0215, "light", "muzzle ring")
    m.grip()
    m.rest(REAR - .04, 0, .22)
    m.sights(.26, .048, 1.12, .0165, .084)
    m.bipod(.95, -.032, .34, .0185)
    m.section("ammoModel")
    z, r = -.060 - .125, .128
    m.cyl((.245, 0, z), (.395, 0, z), r, r, 12, "drum", "drum")
    for x0, x1 in ((.236, .246), (.394, .404)):
        m.cyl((x0, 0, z), (x1, 0, z), r * .97 if x0 > .3 else r * .90, r * .90 if x0 > .3 else r * .97, 12, "lid", "lids of the drum")
    m.cyl((.226, 0, z), (.237, 0, z), .034, .038, 8, "light", "hub")
    m.cyl((.403, 0, z), (.414, 0, z), .038, .034, 8, "light", "hub")
    m.rod((.27, .122, z), (.27, .150, z), .009, "steel", "handle of the drum")
    m.rod((.37, .122, z), (.37, .150, z), .009, "steel", "handle of the drum")
    m.rod((.262, .150, z), (.378, .150, z), .012, "grip", "handle of the drum")
    m.section("gunModel")
    m.muzzle = 1.237
    return m


def mg151(kind):
    m = Gun(.064)
    m.box(REAR, .62, -.044, .034, -.037, .037, "steel", "receiver")
    m.side([(REAR, -.044), (.58, -.044), (.55, -.064), (-.07, -.064)], -.029, .029, "steel", "lower receiver")
    m.side([(.0, .034), (.61, .034), (.59, .052), (.05, .052)], -.030, .030, "steel", "cover")
    m.side([(.29, .050), (.52, .050), (.50, .062), (.31, .062)], -.036, .036, "light", "feed cover")
    m.hexagon((REAR - .040, -.004, 0), (REAR, -.004, 0), .028, .036, "light", "buffer")
    m.box(.30, .50, -.038, .034, -.068, .058, "steel", "feed")
    m.box(.31, .49, .034, .042, -.064, .054, "light", "feed plate")
    m.box(.00, .20, -.032, .018, .037, .066, "light", "electric cocking gear")
    m.hexagon((.20, -.008, .052), (.26, -.008, .052), .011, .011, "steel", "motor", sides=6)
    m.box(-.07, .05, -.018, .022, -.052, -.037, "light", "electric firing gear")
    m.rod((.05, .002, -.045), (.30, -.018, -.050), .008, "barrel", "cable")
    for x in (.08, .54):
        m.box(x, x + .035, -.078, -.064, -.022, .022, "light", "mounting lugs")
    m.hexagon((.62, 0, 0), (.66, 0, 0), .047, .047, "light", "collar")
    m.hexagon((.66, 0, 0), (.95, 0, 0), .0325, .0300, "steel", "barrel sleeve")
    for x in (.74, .84):
        m.hexagon((x, 0, 0), (x + .014, 0, 0), .0345, .0345, "light", "rings")
    m.hexagon((.95, 0, 0), (.975, 0, 0), .036, .027, "light", "end of the sleeve")
    end = GUNS[kind][3] / 1000 + REAR - .04 + .04
    if kind == "151":
        m.hexagon((.975, 0, 0), (1.38, 0, 0), .0190, .0165, "barrel", "barrel")
        m.hexagon((1.38, 0, 0), (end - .06, 0, 0), .0165, .0135, "barrel", "barrel")
        m.hexagon((end - .06, 0, 0), (end, 0, 0), .0150, .0240, "light", "flash hider")
    else:
        m.hexagon((.975, 0, 0), (1.32, 0, 0), .0205, .0185, "barrel", "barrel")
        m.hexagon((1.32, 0, 0), (end - .03, 0, 0), .0185, .0165, "barrel", "barrel")
        m.hexagon((end - .03, 0, 0), (end, 0, 0), .0205, .0205, "light", "muzzle ring")
    m.grip()
    m.rest(REAR - .036, -.004, .22)
    m.sights(.27, .051, 1.25, .0175, .096)
    m.bipod(1.08, -.030, .40, .0195)
    m.belt(.315, -.008, -.084, .094 if kind == "151" else .080, .050 if kind == "151" else .058, .0245, .0290, 9)
    m.muzzle = end
    return m


def build(kind):
    return {"17": mg17, "131": mg131, "ff": mgff}.get(kind, lambda: mg151(kind))()


COLOURS = {"steel": (62, 66, 74), "light": (104, 110, 112), "barrel": (50, 53, 60), "jacket": (58, 62, 70), "spring": (92, 96, 98), "dark": (26, 27, 30), "grip": (94, 52, 32), "brass": (190, 148, 58),
           "bullet": (150, 92, 56), "tracer": (176, 62, 44), "link": (70, 74, 76), "drum": (66, 72, 72), "lid": (78, 84, 84)}


def colour(G, band):
    """band: yellow one on the drum of the MG FF/M, the colour of its mine shells, since the drums of the two guns must not be mixed up."""
    def c(p, X, N, e):
        C = np.ones(X.shape) * COLOURS[p.mat] * (.86 + .28 * fbm(X, 1.9))[..., None]
        x, y, z = X[..., 0], X[..., 1] - G, X[..., 2]
        if p.mat == "jacket" and abs(N[0]) < .5:
            row = np.floor((np.arctan2(y, z) + np.pi) / (np.pi / 4))
            hole = (((x + (row % 2) * .5) % 1.) < .55) & (np.abs(((np.arctan2(y, z) + np.pi) % (np.pi / 4)) - np.pi / 8) < .20)
            C = np.where(hole[..., None], np.array((22, 23, 26)), C)
        elif p.mat == "spring" and abs(N[0]) < .5:
            C = C * np.where(((x * 1.9 + y * .25) % 1.) < .42, .45, 1.12)[..., None]
        elif p.mat == "drum" and abs(N[0]) < .5:
            C = C * np.where((x % .9) < .17, .72, 1.)[..., None]
        elif p.mat == "lid" and abs(N[0]) > .5:
            a = np.arctan2(y, z + 3.7)
            C = C * np.where(np.abs((a % (np.pi / 6)) - np.pi / 12) < .07, .70, 1.)[..., None]
        elif p.mat == "grip":
            C = C * (1 + .12 * np.sin(y * 9 + 2.5 * fbm(X, 1.2)))[..., None]
        if p.mat not in ("brass", "bullet", "tracer", "jacket", "link", "dark") and p.note not in ("front sight", "posts of the notch"):
            C = np.where((e < .09)[..., None], C * (1.34 if p.mat != "grip" else 1.16), C)
        if band and p.mat == "drum" and abs(N[0]) < .5:
            C = np.where((np.abs(x - 6.4) < .42)[..., None], np.array((188, 156, 52)) * (.9 + .2 * fbm(X, 1.9))[..., None], C)
        return C
    return c


def finer(parts):
    """Gives each part its size in the texture of a handheld weapon."""
    for p in parts:
        size = lambda *edges: max(1, int(round(max(np.linalg.norm(p.P[a] - p.P[b]) for a, b in edges) * DENSITY)))  # noqa: E731, B023
        p.w, p.h, p.d = size((0, 1), (3, 2), (4, 5), (7, 6)), size((0, 3), (1, 2), (4, 7), (5, 6)), size((0, 4), (1, 5), (2, 6), (3, 7))
    return parts


def model_scale(kind):
    length = GUNS[kind][3] + {"17": 280, "131": 278, "ff": 260}.get(kind, 256)
    return round(.01818 * max(1, (1620 / length) ** .15) * 1000 / UNITS, 4), length


def definition_numbers(kind):
    """Scale, aim offset, muzzle and length for the definition, measured on the finished weapons MG 42 and MG 26(t): at full aim the tip of the front sight is 6.51 and the
    rear sight -3.4 scaled units from the origin of the view."""
    m, (scale, length) = build(kind), model_scale(kind)
    return {"scale": scale, "length": length, "aim": (round(-3.4 / scale - m.sight[0], 2), round(6.51 / scale - m.sight[1], 2)), "muzzle": (m.muzzle * UNITS, m.G)}


def write_gun(m, name, title, height):
    fields = [k for k in ("gunModel", "bipodLeftModel", "bipodRightModel", "ammoModel") if m.sections.get(k)]
    way, off = OFF.get(name, ("belt comes off to the left", "0F, -0.1F, -0.6F"))
    o = ["package com.flansmod.client.model.wolffgermany;", "", "import com.flansmod.client.model.EnumAnimationType;", "import com.flansmod.client.model.ModelGun;",
         "import com.flansmod.client.tmt.ModelRendererTurbo;", "import com.flansmod.common.vector.Vector3f;", "",
         "/**", f" * {title}, converted for use on the ground with shoulder rest and bipod.", " * Written by machine_guns.py of the add-vehicle skill.", " */",
         '@SuppressWarnings("java:S9133") // Sizes of boxes, not approximations of constants.', f"public class Model{name} extends ModelGun", "{",
         f"    private static final int TEXTURE_X = {WIDTH};", f"    private static final int TEXTURE_Y = {height};", "", f"    public Model{name}()", "    {"]
    for k in fields:
        o += [f"        {k} = new ModelRendererTurbo[{len(m.sections[k])}];", f"        init{k[0].upper()}{k[1:]}();"]
    at = lambda v: ", ".join(f"{number(c)} / 16F" if c else "0F" for c in v)  # noqa: E731
    o += ["", f"        scopeAttachPoint = new Vector3f({at((m.rail[0] * UNITS, -m.rail[1] * UNITS - m.G, 0))});", "", f"        bipodHinge = new Vector3f({at(m.hinge)});", "        bipodTwistAngle = 90F;", "        bipodSpreadAngle = 42F;", "", "        gunSlideDistance = 0F;",
          "        animationType = EnumAnimationType.CUSTOM;", f"        // The {way} without turning",
          f"        translateClip = new Vector3f({off});", "", f"        muzzleFlashPoint = new Vector3f({at((m.muzzle * UNITS, m.G, 0))});", "    }"]
    worst = count = 0
    for k in fields:
        o += ["", f"    private void init{k[0].upper()}{k[1:]}()", "    {"]
        note = None
        for i, p in enumerate(m.sections[k]):
            if p.note and p.note != note:
                o.append("        // " + p.note)
            note = p.note or note
            arguments = shape_box(p)
            o += [f"        {k}[{i}] = new ModelRendererTurbo(this, {p.uv[0]}, {p.uv[1]}, TEXTURE_X, TEXTURE_Y);", f"        {k}[{i}].addShapeBox({arguments});"]
            worst, count = max(worst, np.abs(read_back(arguments) - p.P).max()), count + 1
        o.append("    }")
    save_class(JAVA / f"Model{name}.java", f"Model{name}", o, count, worst)


def gun_icon(parts, T):
    """Side view from the left on the diagonal, muzzle at the upper left."""
    a = np.radians(-45)
    R = np.array([[np.cos(a), -np.sin(a), 0], [np.sin(a), np.cos(a), 0], [0, 0, 1]])
    turned = []
    for p in parts:
        q = kit.copy.copy(p)
        q.P = p.P @ R
        turned.append(q)
    return icon(turned, T, fill=61, yaw=180)


# short name, file, designation, model and skin, ammunition, movement, knockback, recoil, size of the flash, sounds of shot and reload, class and its limit
WEAPONS = [
    ("maschinengewehr17", "MG17", "Maschinengewehr 17 (MG 17)", "17", "17", "maschninengewehrAmmo50 maschninengewehrAmmo250 WolffGermany_Belt_German79mmMG17", .8, .6, 2, .95, "maschinengewehr17", "maschinengewehr34reload", 2),
    ("maschinengewehr131", "MG131", "Maschinengewehr 131 (MG 131)", "131", "131", "WolffGermany_Box_German13mmMG131 WolffGermany_Belt_German13mmMG131", .7, .5, 3, 1.1, "maschinengewehr131", "maschinengewehr42reload", 2),
    ("maschinengewehrff", "MGFF", "Maschinengewehr FF (MG FF)", "ff", "ff", "WolffGermany_Drum_German20mmMGFF", .55, .4, 6, 1.25, "maschinengewehrff", "flak38_reload", 1),
    ("maschinengewehrffm", "MGFFM", "Maschinengewehr FF/M (MG FF/M)", "ff", "ffm", "WolffGermany_Drum_German20mmMGFFM", .55, .4, 6, 1.25, "maschinengewehrff", "flak38_reload", 1),
    ("maschinengewehr151", "MG151", "Maschinengewehr 151 (MG 151/15)", "151", "151", "WolffGermany_Box_German15mmMG151 WolffGermany_Belt_German15mmMG151", .5, .4, 5, 1.2, "maschinengewehr151", "maschinengewehr42reload", 1),
    ("maschinengewehr151_20", "MG15120", "Maschinengewehr 151/20 (MG 151/20)", "151_20", "151_20", "WolffGermany_Box_German20mmMG151 WolffGermany_Belt_German20mmMG151", .5, .4, 5, 1.25, "maschinengewehr151", "maschinengewehr42reload", 1)]
VALUES = {item: (velocity, rate, reload, dispersion) for _, _, item, _, _, _, velocity, rate, reload, dispersion in CARRIED}


def definition(item, file, title, kind, skin, ammo, move, knock, recoil, flash, sound, reload_sound, limit):
    n, (velocity, rate, reload, dispersion) = definition_numbers(kind), VALUES[item]
    lines = "\n".join("Ammo " + a for a in ammo.split())
    texts.write("guns", file, f"""
// Identity
Name {title}
ShortName {item}

// Visuals
Icon wolffgermany_mg{skin}
Colour 255 255 255
Model wolffgermany.{GUNS[kind][0]}
Texture wolffgermany_maschinengewehr_{skin}
FlashModel DefaultFlash
animMuzzleFlashPoint {(n["muzzle"][0] + .9) / 16:.5f} {n["muzzle"][1] / 16:.5f} 0
animFlashScale {flash}
animAimOffset {n["aim"][0]} {n["aim"][1]} 0
animThirdPersonOffset 0 0.07 0
ModelScale {n["scale"]}

// Ammo
{lines}

// Operation
Mode FullAuto
Deployable False
ReloadTime {reload}
MoveSpeedModifier {move}
KnockbackModifier {knock}

// Ballistics and Damage
Damage 10
BulletSpeed {velocity / 20:g}
MuzzleVelocity {velocity:.1f}
Accuracy 2.65
Dispersion {dispersion}
ShootDelay {max(1, round(1200 / rate))}
RoundsPerMin {rate:.1f}
{MORE.get(item, "")}Recoil {recoil}

// Optics
Scope None
ZoomLevel 1.0
FOVZoomLevel 1.25

// Attachments
AllowAllAttachments true
AllowBarrelAttachments true
AllowScopeAttachments true
AllowStockAttachments true
AllowGripAttachments true
NumGenericAttachmentSlots 2

// Sounds
ShootSound {sound}shoot
DistantShootSound {sound}distant
SoundLength 0
DistortSound False
ReloadSound {reload_sound}

// Display
ShowDamage True
ShowRecoil True
ShowAccuracy True
ShowReloadTime True
""")
    texts.name(f"item.flansmod.{item}", title)
    (PACK / f"resources/assets/flansmod/models/item/{item}.json").write_text(
        '{\n  "parent": "minecraft:item/handheld",\n  "textures": {\n    "layer0": "flansmod:item/wolffgermany_mg%s"\n  }\n}\n' % skin, encoding="utf8", newline="\n")
    label = {"MG15120": "MG151/20", "MG151": "MG151/15", "MGFFM": "MG FF/M", "MGFF": "MG FF"}.get(file, file)
    sample = (texts.CONTENT / "classes/WolffGermany_Luftwaffe_MG42.txt").read_text(encoding="utf8")
    sample = sample.replace("MG42 Gunner", label + " Gunner").replace("Luftwaffe_MG42\n", f"Luftwaffe_{file}\nClassLimit {limit}\n")
    texts.write("classes", f"WolffGermany_Luftwaffe_{file}", sample.replace("AddItem maschinengewehr42", "AddItem " + item).replace("maschninengewehrAmmo50 3", ammo.split()[0] + " 3"))


def team():
    path = texts.CONTENT / "teams/WolffGermany_Luftwaffe.txt"
    text = path.read_bytes().decode()
    end, behind = "\r\n" if "\r\n" in text else "\n", f"AddClass WolffGermany_Luftwaffe_{BEHIND}"
    for w in WEAPONS:
        line = f"AddClass WolffGermany_Luftwaffe_{w[1]}"
        if line + end not in text:
            text = text.replace(behind + end, behind + end + line + end)
        behind = line
    path.write_bytes(text.encode())


def class_names():
    """Names of the classes behind that of BEHIND."""
    for file, role in (("en_us", "Machine Gunner"), ("de_de", "MG-Schütze")):
        path = PACK / f"resources/encrypted/assets/flansmod/lang/{file}.json"
        lines = path.read_bytes().decode("utf8").split("\n")
        for w in reversed(WEAPONS):
            key = f'  "class.flansmod.wolffgermany_luftwaffe_{w[1].lower()}": '
            lines = [line for line in lines if not line.startswith(key)]
            at = next(i for i, line in enumerate(lines) if f'"class.flansmod.wolffgermany_luftwaffe_{BEHIND.lower()}"' in line)
            lines.insert(at + 1, key + f'"Stabsgefreiter - {role} ({w[2].split("(")[1]}",' + ("\r" if lines[at].endswith("\r") else ""))
        path.write_bytes("\n".join(lines).encode("utf8"))


def main(preview=None):
    kit.PIXELS = 1
    for kind, (name, title, file, _) in GUNS.items():
        m = build(kind)
        parts = finer(m.parts())
        used = pack(parts, WIDTH)
        height = next(h for h in (128, 256, 512) if h >= used)
        skins = [(file, False)] + ([("ffm", True)] if kind == "ff" else [])
        for target, band in skins:
            T = paint(parts, WIDTH, height, colour(m.G, band))
            if preview:
                views = ((0, 0), (180, 0), (-35, 20), (145, 20))
                o = Image.new("RGB", (2000, 900))
                for i, (yaw, pitch) in enumerate(views):
                    o.paste(render(parts, T, yaw, pitch, 1000, 450, 900 / 44, (m.muzzle * 10 - 3, 1.5, 0)), (i % 2 * 1000, i // 2 * 450))
                o.save(Path(preview) / f"{target}.png")
                gun_icon(parts, T).save(Path(preview) / f"icon_{target}.png")
                continue
            Image.fromarray(T).save(ASSETS / f"skins/wolffgermany_maschinengewehr_{target}.png", optimize=True)
            gun_icon(parts, T).save(ASSETS / f"item/wolffgermany_mg{target}.png", optimize=True)
        print(kind, len(parts), "parts, texture", WIDTH, "x", height, f"({used} used)", definition_numbers(kind))
        if not preview:
            write_gun(m, name, title, height)
    if not preview:
        for weapon in WEAPONS:
            definition(*weapon)
        team()
        texts.languages()
        class_names()


if __name__ == "__main__":
    main(*sys.argv[1:])
