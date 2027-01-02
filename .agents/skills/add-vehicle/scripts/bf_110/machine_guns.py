"""The machine guns of the gunner of the Bf 110 as weapons for the hand: MG 15, MG 81 and the twin MG 81Z.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_110/machine_guns.py [folder for preview pictures]
It builds on the machine guns of the Bf 109, whose script draws and writes them. Ground use is documented for all three: the MG 15 was converted in large numbers, the MG 81Z
got a shoulder rest and a bipod late in the war. The fittings are the plain ones of the Bf 109's guns.
"""
import importlib.util
import sys
from pathlib import Path

HERE = Path(__file__).resolve()
sys.path[:0] = [str(HERE.parents[1]), str(HERE.parent)]
import categories  # noqa: E402, F401  of this folder, before the script of the Bf 109 asks for its own

spec = importlib.util.spec_from_file_location("bf_109_machine_guns", HERE.parents[1] / "bf_109/machine_guns.py")
guns = importlib.util.module_from_spec(spec)
spec.loader.exec_module(guns)
Gun, REAR = guns.Gun, guns.REAR


def mg15():
    m = Gun(.044)
    m.hexagon((REAR, 0, 0), (.33, 0, 0), .0285, .0285, "steel", "receiver")
    m.box(REAR + .01, .29, -.044, -.018, -.021, .021, "steel", "lower receiver")
    m.hexagon((REAR - .030, 0, 0), (REAR, 0, 0), .022, .029, "light", "end cap")
    m.box(.065, .215, .018, .034, -.020, .020, "light", "seat of the drum")
    m.box(.00, .016, -.004, .008, .024, .062, "steel", "cocking handle")
    m.box(.02, .06, -.014, .016, .026, .032, "dark", "ejection port")
    m.hexagon((.33, 0, 0), (.36, 0, 0), .032, .032, "light", "collar")
    m.hexagon((.36, 0, 0), (.86, 0, 0), .0215, .0215, "jacket", "perforated jacket")
    for x in (.52, .69):
        m.hexagon((x, 0, 0), (x + .012, 0, 0), .0235, .0235, "light", "rings")
    m.hexagon((.86, 0, 0), (.89, 0, 0), .024, .020, "light", "front bearing")
    m.hexagon((.89, 0, 0), (.905, 0, 0), .012, .012, "barrel", "barrel")
    m.hexagon((.905, 0, 0), (.948, 0, 0), .014, .024, "light", "flash hider")
    m.grip()
    m.rest(REAR - .03, 0)
    # the drum stands between the sights, so these stand on posts
    m.side([(-.055, .024), (-.015, .024), (-.022, .076), (-.046, .076)], -.008, .008, "light", "post of the rear sight")
    m.side([(.79, .018), (.83, .018), (.820, .076), (.800, .076)], -.006, .006, "light", "post of the front sight")
    m.sights(-.034, .076, .81, .074, .112)
    m.rail = .25, .029
    m.bipod(.80, -.030, .30, .0215)
    m.section("ammoModel")
    for s in (-1, 1):
        z = s * .074
        m.cyl((.085, .004, z), (.195, .004, z), .054, .054, 10, "drum", "saddle drum")
        for x0, x1, a, b in ((.078, .085, .046, .051), (.195, .202, .051, .046)):
            m.cyl((x0, .004, z), (x1, .004, z), a, b, 10, "light", "lids of the drum")
        m.cyl((.202, .004, z), (.210, .004, z), .016, .013, 6, "steel", "hub")
        m.box(.085, .195, .036, .060, *sorted((s * .010, s * .070)), "drum", "bridge of the drum")
    m.box(.085, .195, .034, .068, -.012, .012, "drum", "bridge of the drum")
    m.box(.125, .155, .066, .074, -.030, .030, "grip", "strap of the drum")
    m.section("gunModel")
    m.muzzle = .948
    return m


def body(m, z):
    """One MG 81 whose bore lies at z."""
    b = lambda x0, x1, y0, y1, z0, z1, *rest: m.box(x0, x1, y0, y1, z + z0, z + z1, *rest)  # noqa: E731
    c = lambda x0, x1, r0, r1, *rest, **extra: m.hexagon((x0, 0, z), (x1, 0, z), r0, r1, *rest, **extra)  # noqa: E731
    b(REAR, .27, -.034, .024, -.024, .024, "steel", "receiver")
    m.side([(-.04, .024), (.25, .024), (.235, .042), (.0, .042)], z - .021, z + .021, "steel", "feed cover")
    b(.06, .076, .040, .047, -.011, .011, "light", "catch of the cover")
    c(REAR - .030, REAR, .020, .025, "light", "buffer")
    b(.10, .21, -.022, .020, -.042, .042, "light", "feed")
    c(.27, .295, .027, .027, "light", "collar")
    c(.295, .72, .0180, .0180, "jacket", "perforated jacket")
    c(.50, .512, .0200, .0200, "light", "ring")
    c(.72, .745, .0205, .0170, "light", "front bearing")
    c(.745, .765, .0115, .0115, "barrel", "barrel")
    c(.765, .835, .0130, .0250, "light", "flash hider")


def mg81():
    m = Gun(.046)
    body(m, 0)
    m.box(-.07, .11, -.046, -.034, -.018, .018, "steel", "trigger housing")
    m.box(.02, .034, -.002, .010, .024, .056, "steel", "cocking handle")
    m.grip()
    m.rest(REAR - .030, 0)
    m.sights(.18, .042, .69, .0180, .076)
    m.bipod(.66, -.028, .27, .0180)
    m.belt(.112, -.002, -.056, .057, .024, .0135, .0160, 13)
    m.muzzle = .835
    return m


def mg81z():
    """Both guns fire from one trigger, the left is fed from the left and the right from the right."""
    m, gap = Gun(.050), .058
    for s in (-1, 1):
        body(m, s * gap)
        m.box(.02, .034, -.002, .010, *sorted((s * (gap + .024), s * (gap + .054))), "steel", "cocking handles")
    m.box(-.085, -.045, -.030, .018, -gap + .024, gap - .024, "light", "rear yoke")
    m.box(-.07, .12, -.050, -.034, -.022, .022, "steel", "trigger housing")
    m.box(.20, .245, -.026, .014, -gap + .024, gap - .024, "light", "front yoke")
    m.box(.58, .61, -.010, .010, -gap + .017, gap - .017, "light", "yoke of the barrels")
    m.box(REAR - .030, -.085, -.022, .018, -.022, .022, "light", "socket")
    m.grip()
    m.rest(REAR - .030, 0)
    m.box(.19, .24, .014, .046, -.010, .010, "light", "post of the rear sight")
    m.box(.588, .602, .010, .030, -.006, .006, "light", "post of the front sight")
    m.sights(.215, .046, .595, .028, .080)
    m.bipod(.595, -.028, .27, .0110)
    for s in (-1, 1):
        m.belt(.112, -.002, s * (gap + .056), .057, .024, .0135, .0160, 9)
    m.muzzle = .835
    return m


side_icon = guns.gun_icon


def gun_icon(parts, T):
    """Shows the far gun of the twin above the near one."""
    if max(p.P[:, 2].max() for p in parts) < 2 or any(p.mat == "drum" for p in parts):
        return side_icon(parts, T)
    lifted = []
    for p in parts:
        q = guns.kit.copy.copy(p)
        q.P = p.P.copy()
        q.P[:, 1] += p.P[:, 2] * 1.1
        lifted.append(q)
    return side_icon(lifted, T)


guns.gun_icon = gun_icon
# kind: class, name for the comment, file of skin and icon, length without the shoulder rest in mm
guns.GUNS = {"15": ("MG15", "MG 15", "15", 1078), "81": ("MG81", "MG 81", "81", 965), "81z": ("MG81Z", "MG 81Z", "81z", 965)}
guns.build = lambda kind: {"15": mg15, "81": mg81, "81z": mg81z}[kind]()
guns.OFF = {"MG15": ("drum comes off upwards", "0F, 0.7F, 0F"), "MG81Z": ("belts come off downwards", "0F, -0.7F, 0F")}
guns.MORE = {"maschinengewehr81z": "// one round of the belt stands for one from each side\nNumBullets 2\n"}
guns.BEHIND = "MG15120"
LINKED = "maschninengewehrAmmo50 maschninengewehrAmmo250 WolffGermany_Belt_German79mmMG81"
# short name, file, designation, model and skin, ammunition, movement, knockback, recoil, size of the flash, sounds of shot and reload, class and its limit
guns.WEAPONS = [
    ("maschinengewehr15", "MG15", "Maschinengewehr 15 (MG 15)", "15", "15", "WolffGermany_Drum_German79mmMG15", .8, .6, 2, .95, "maschinengewehr15", "maschinengewehr34reload", 2),
    ("maschinengewehr81", "MG81", "Maschinengewehr 81 (MG 81)", "81", "81", LINKED, .85, .6, 2, .95, "maschinengewehr81", "maschinengewehr42reload", 2),
    ("maschinengewehr81z", "MG81Z", "Maschinengewehr 81 Zwilling (MG 81Z)", "81z", "81z", LINKED, .7, .5, 2.5, 1.1, "maschinengewehr81", "maschinengewehr42reload", 1),
]

if __name__ == "__main__":
    guns.main(*sys.argv[1:])
