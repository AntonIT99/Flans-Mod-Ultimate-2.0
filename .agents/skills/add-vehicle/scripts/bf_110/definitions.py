"""Writes the definitions and names of the Bf 110: 27 planes, their attachments, and the guns, racks and ammunition that came with them.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_110/definitions.py
It shares guns, belts, bombs and recipe parts with the Bf 109 and the Fw 190, whose definitions.py write them. machine_guns.py writes the gunner's weapons, categories.py reads the tables below.
"""
import sys
from math import atan2, degrees
from pathlib import Path
from types import SimpleNamespace

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from plane_definitions import plane as write_plane  # noqa: E402
from plane_definitions import LANG, TRACER, belts, finish, launchers, name, point, u, write  # noqa: E402

from build import ATTACHMENTS as FITTED  # noqa: E402
from build import MODELS, SCHEMES, family_of  # noqa: E402
from model import BELLY, CANNON, ENGINE, GROUND, HUB, LONG_TAIL, NIGHT, POST, REAR_GUNS, REAR_REACH, SCREW, under  # noqa: E402

MG17, MGFF, MGFFM, MG15120 = "maschinengewehr17", "maschinengewehrff", "maschinengewehrffm", "maschinengewehr151_20"
# weapon in the hands of the gunner: short name
REAR = {"mg15": "maschinengewehr15", "mg81": "maschinengewehr81", "mg81z": "maschinengewehr81z"}

# kind: designation, mass, PS of both engines, dry PS, km/h, climb in m/s, description, other designations, built
# Masses and speeds: handbook figures for the C-1, simulator and museum figures for the E-2 and G-2, published ones for the B and G-4. The others are estimated from engines, guns and armour
PLANES = {
    "b1": ("B-1", 5700, 1400, 0, 431, 7.5, "First version in service, with the weak Jumo 210", "Zerstörer", "1938 to 1939: about 45 of the B series"),
    "b2": ("B-2", 5600, 1400, 0, 435, 7.6, "Reconnaissance version with a camera instead of the cannons", "Aufklärer", "1938 to 1939, part of the B series"),
    "b3": ("B-3", 5500, 1400, 0, 435, 7.7, "Trainer without cannons, converted from older aircraft", "Schulflugzeug", "1939, part of the B series"),
    "c1": ("C-1", 6028, 2350, 2100, 541, 11, "First with the DB 601, heavy fighter of the first campaigns", "Zerstörer", "January 1939 to 1940: 195"),
    "c2": ("C-2", 6028, 2350, 2100, 541, 11, "C-1 with the better radio FuG 10", "Zerstörer", "1940: about 360"),
    "c3": ("C-3", 6050, 2350, 2100, 540, 10.9, "Improved cannons MG FF/M with mine shells", "Zerstörer", "1940, part of the C series"),
    "c4": ("C-4", 6150, 2350, 2100, 538, 10.7, "First with armour for the crew, used over Britain", "Zerstörer", "1940: about 155"),
    "c4b": ("C-4/B", 6300, 2350, 2100, 535, 10.5, "Fighter-bomber with racks for two bombs", "Jabo", "1940, part of the C-4"),
    "c5": ("C-5", 6000, 2350, 2100, 545, 11, "Reconnaissance version with a camera in the floor", "Aufklärer", "1940 to 1941: about 100"),
    "c6": ("C-6", 6250, 2350, 2100, 530, 10.3, "Single 30 mm MK 101 below the fuselage for ground attack", "Zerstörer", "1940 to 1941: 12"),
    "c7": ("C-7", 6350, 2350, 2100, 533, 10.4, "Fighter-bomber with stronger undercarriage", "Jabo", "1940 to 1941: about 40"),
    "d0": ("D-0", 6200, 2350, 2100, 530, 10.5, "Long-range version for a large belly tank of plywood", "Dackelbauch", "1940: a few"),
    "d1": ("D-1", 6200, 2350, 2100, 530, 10.5, "Long-range fighter for the North Sea, with tanks below fuselage or wings", "D-1/R1 with the Dackelbauch, D-1/R2 with wing tanks", "1940: about 21"),
    "d2": ("D-2", 6300, 2350, 2100, 530, 10.3, "Long-range fighter-bomber with two racks and wing tanks", "Langstrecken-Zerstörer", "1940: about 52"),
    "d3": ("D-3", 6400, 2350, 2100, 528, 10.2, "Longer tail with a rubber dinghy for convoy escort", "Langstrecken-Zerstörer", "1940 to 1941: about 250"),
    "d4": ("D-4", 6250, 2350, 2100, 532, 10.4, "Long-range reconnaissance version with a dinghy in the tail", "Fernaufklärer", "1941: 6"),
    "e1": ("E-1", 6650, 2350, 2100, 532, 10.4, "Fighter-bomber with more armour and up to 1,200 kg of bombs", "Jabo; E-1/Trop in Africa", "August 1940 to 1941: about 320"),
    "e2": ("E-2", 6706, 2350, 2100, 529, 10.3, "E-1 with a dinghy in the longer tail", "Jabo; E-2/Trop in Africa", "1941 to January 1942: about 330"),
    "e3": ("E-3", 6550, 2350, 2100, 535, 10.6, "Long-range reconnaissance version with a camera", "Aufklärer; E-3/Trop in Africa", "1941 to January 1942: about 224"),
    "f1": ("F-1", 6900, 2700, 2400, 560, 11.5, "Fighter-bomber with the DB 601 F and thicker armour", "Jabo", "December 1941 to 1942, part of 512 F"),
    "f2": ("F-2", 6900, 2700, 2400, 565, 11.7, "Heavy fighter with the DB 601 F", "Zerstörer", "1942: about 170"),
    "f3": ("F-3", 6800, 2700, 2400, 568, 11.9, "Long-range reconnaissance version", "Aufklärer", "1942: about 50"),
    "f4": ("F-4", 7300, 2700, 2400, 555, 10.8, "First built as a night fighter, with a third man and flame dampers", "Nachtjäger; F-4a with radar", "1942: about 283"),
    "g2": ("G-2", 7514, 2950, 2600, 581, 15.6, "Heavy fighter with the DB 605 and two MG 151/20", "Zerstörer", "May 1942 to 1944: about 800"),
    "g2r3": ("G-2/R3", 7600, 2950, 2600, 575, 15.2, "Bomber destroyer with two 30 mm cannons in the nose", "Zerstörer, Rüstsatz 3; R4 with the BK 3,7", "1943 to 1944, part of the G-2"),
    "g3": ("G-3", 7350, 2950, 2600, 585, 15.8, "Long-range reconnaissance version", "Aufklärer", "1943 to 1944: about 170"),
    "g4": ("G-4", 7900, 2950, 2600, 585, 14, "Standard night fighter until the end of the war", "Nachtjäger", "1942 to 1945: about 2,300"),
}
SPAN, AREA, FUEL_LITRES, PENALTY = 16.25, 38.4, 1270, 1.2

# name of the paintjob, English, German, dyes. build.py makes the first scheme of a plane its default
PAINT = {"dark": ("Dark", "Dark Green Camouflage", "Dunkelgrüne Tarnung", "green 10 black 2"), "light": ("Light", "Light Sides, 1940", "Helle Seiten, 1940", "green 6 light_blue 6"),
         "mottled": ("Mottled", "Mottled Sides, 1940", "Gefleckte Seiten, 1940", "green 7 light_blue 5"), "shark": ("Shark", "Shark's Mouth, ZG 76", "Haifischmaul, ZG 76", "green 7 light_blue 3 red 1 white 1"),
         "wasp": ("Wasp", "Wasp on the Nose, 1941", "Wespe am Bug, 1941", "gray 10 yellow 2"), "black": ("Black", "Black Night Camouflage", "Schwarze Nachttarnung", "black 12"),
         "grey": ("Grey", "Grey Camouflage", "Graue Tarnung", "gray 12"), "spotted": ("Spotted", "Mediterranean Spots", "Mittelmeer-Flecken", "yellow 8 green 4"),
         "desert": ("Desert", "Desert Camouflage", "Wüstentarnung", "yellow 8 light_blue 4"), "squiggle": ("Squiggle", "Green Squiggles, Eastern Front", "Grüne Schlangenlinien, Ostfront", "gray 7 green 5"),
         "winter": ("Winter", "Winter White", "Winterweiß", "white 12"), "waves": ("Waves", "Light Grey Night Camouflage", "Hellgraue Nachttarnung", "light_gray 10 gray 2"),
         "day": ("Day", "Day Camouflage of a Night Fighter", "Tagtarnung eines Nachtjägers", "gray 10 green 2")}
# the same colours on another series have names of their own
TITLES = {("g4", "dark"): ("BlackWing", "Light Grey with a Black Wing Below", "Hellgrau mit schwarzer Flügelunterseite", "light_gray 9 black 3")}

ETC500 = "WolffGermany_ETC500Bf110"
# attachment: point, names, description, mass, loss of speed, recipe. Carriers, class and icon are in build.py. Masses of guns and tanks follow their loads, the losses are estimated except those of the radars
ATTACHMENTS = {
    "bombrack": ("belly", "Bf 110 Bomb Racks ETC 500", "Bf 110 Bombenträger ETC 500", "Two bombs of 250 kg or 500 kg under the fuselage_Load the bombs in the plane's gun menu", 90, 25, f"{ETC500} {ETC500} iron_ingot iron_ingot"),
    "bellytank": ("belly", "Bf 110 Belly Tank 1,050 l", "Bf 110 Rumpftank 1.050 l", "Dackelbauch: 1,050 litres of fuel more in a tank of plywood_It stays on the plane until you take it off", 1000, 60,
                  "oak_planks oak_planks oak_planks oak_planks iron_ingot iron_ingot bucket bucket"),
    "bellyguns": ("belly", "Bf 110 Gun Tray MG 151/20", "Bf 110 Waffenwanne MG 151/20", "Two more 20 mm cannons under the fuselage_Each has its own ammunition", 412, 20, "maschinengewehr151_20 maschinengewehr151_20 iron_ingot iron_ingot iron_ingot"),
    "bk37": ("belly", "Bf 110 Cannon BK 3,7", "Bf 110 Bordkanone BK 3,7", "Rüstsatz 1: 37 mm cannon against bombers and tanks_The gunner changed its magazines", 329, 30, "WolffGermany_BK37 iron_ingot iron_ingot iron_ingot"),
    "wingracks": ("wings", "Bf 110 Wing Racks ETC 50", "Bf 110 Flügelträger ETC 50", "Four 50 kg bombs under the outer wings_Load the bombs in the plane's gun menu", 60, 18, "WolffGermany_ETC50 iron_ingot iron_ingot iron_ingot iron_ingot iron_ingot"),
    "wingtanks": ("wings", "Bf 110 Drop Tanks 2 x 300 l", "Bf 110 Abwurftanks 2 x 300 l", "600 litres of fuel more_They stay on the plane until you take them off", 530, 30, "iron_ingot iron_ingot iron_ingot iron_ingot copper_ingot copper_ingot bucket bucket"),
    "largetanks": ("wings", "Bf 110 Drop Tanks 2 x 900 l", "Bf 110 Abwurftanks 2 x 900 l", "1,800 litres of fuel more for the longest flights_They stay on the plane until you take them off", 1500, 55,
                   "iron_ingot iron_ingot iron_ingot iron_ingot iron_ingot iron_ingot bucket bucket bucket"),
    "rocketTubes": ("wings", "Bf 110 Rocket Tubes 21 cm", "Bf 110 Werferrohre 21 cm", "Four tubes for the 21 cm Wurfgranate 42_Used against bomber formations", 120, 40, "WolffGermany_Werfer21 WolffGermany_Werfer21 WolffGermany_Werfer21 WolffGermany_Werfer21 iron_ingot"),
    "radar": ("nose", "Bf 110 Radar FuG 202/212", "Bf 110 Funkmessgerät FuG 202/212", "Lichtenstein B/C and C-1 with the 'mattress' of 32 dipoles_Only its aerials: it slows the plane and shows nothing", 90, 35,
              "iron_ingot iron_ingot copper_ingot copper_ingot copper_ingot redstone"),
    "radar220": ("nose", "Bf 110 Radar FuG 220", "Bf 110 Funkmessgerät FuG 220", "Lichtenstein SN-2 with the large 'antlers', from late 1943_Only its aerials: it slows the plane and shows nothing", 110, 45,
                 "iron_ingot iron_ingot iron_ingot copper_ingot copper_ingot copper_ingot copper_ingot redstone"),
    "upwardguns": ("roof", "Bf 110 Schräge Musik", "Bf 110 Schräge Musik", "Two MG FF/M that fire upwards into bombers, secondary weapon_Fly below the target and a little behind", 180, 8, "maschinengewehrffm maschinengewehrffm iron_ingot iron_ingot"),
    "dustfilter": ("intake", "Bf 110 Tropical Filters", "Bf 110 Tropenfilter", "Dust filters in front of the air intakes", 25, 8, "iron_ingot iron_ingot iron_ingot paper paper paper"),
}
# first line of the definition, for what is measured with and without the load
NOTES = {**{k: "// Mass of the full tanks with their racks\n" for k in ("bellytank", "wingtanks", "largetanks")}, **{k: "// Speed lost on average with and without the bombs\n" for k in ("bombrack", "wingracks")},
         "rocketTubes": "// Speed lost on average with and without the rockets\n"}
FUEL = {"bellytank": 1050, "wingtanks": 600, "largetanks": 1800}


def carriers(attachment):
    return FITTED[attachment][2]


def weapons(kind):
    o = []

    def pair(key, x, y, z, gun, part="nose"):
        o.extend(point(key, x, y, s * z, part or ("rightWing" if s > 0 else "leftWing"), gun) for s in (-1, 1))
    if kind == "g2r3":
        pair("ShootPointPrimary", 3.74, .40, .175, "WolffGermany_MK108")
    else:
        pair("ShootPointPrimary", 4.02, .455, .115, MG17)
        pair("ShootPointPrimary", 3.80, .345, .255, MG17)
    if kind in CANNON["ff"]:
        pair("ShootPointPrimary", 3.60, -.205, .15, MGFF if kind in ("b1", "c1", "c2") else MGFFM)
    elif kind in CANNON["mg151"]:
        pair("ShootPointPrimary", 3.80, -.205, .15, MG15120)
    if kind == "c6":
        o.append(point("ShootPointPrimary", 3.66, -.48, 0, "core", "WolffGermany_MK101"))

    def hangs(key, bank):
        return f"AttachmentShootPoint WolffGermany_Bf110{FITTED[key][0]} {bank}"
    if kind in carriers("bellyguns"):
        pair(hangs("bellyguns", "Primary"), 2.62, BELLY - .15, .21, MG15120, "core")
    if kind in carriers("bk37"):
        o.append(point(hangs("bk37", "Primary"), 3.63, BELLY - .27, 0, "core", "WolffGermany_BK37"))
    if kind in carriers("bombrack"):
        pair(hangs("bombrack", "Secondary"), 0, BELLY - .15 - .21, .24, ETC500, "core")
    if kind in carriers("wingracks"):  # one release for the two bombs of a rack
        for z in (4.50, 4.80):
            pair(hangs("wingracks", "Secondary"), .15, under(.15, z) - .09 - .11, z, "WolffGermany_ETC50", None)
    if kind in carriers("rocketTubes"):
        for z in (4.48, 4.82):
            pair(hangs("rocketTubes", "Secondary"), .69, under(0, z) - .19, z, "WolffGermany_Werfer21", None)
    if kind in carriers("upwardguns"):  # muzzles
        pair(hangs("upwardguns", "Secondary"), -.226, 1.508, .13, MGFFM, "core")
    return "\n".join(o)


def hitboxes(kind):
    end = -134.7 if kind in LONG_TAIL else -126.4
    boxes = [("nose", 700, 24, -5.5, -7.6, 40, 18.7, 15.2), ("core", 1000, -64, -5.5, -7.6, 88, 24.5, 15.2), ("tail", 350, end, -2.8, -5, -64 - end, 17.5, 10),
             ("leftWing", 650, -32.5, -9, -130, 62.5, 15, 122.4), ("rightWing", 650, -32.5, -9, 7.6, 62.5, 15, 122.4),
             ("leftWingWheel", 80, 2.7, -29.76, -40, 14.4, 20, 9), ("rightWingWheel", 80, 2.7, -29.76, 31, 14.4, 20, 9), ("tailWheel", 30, -121, -8.5, -1.5, 6.2, 7, 3)]
    return "\n".join("SetupPart " + " ".join(f"{v:g}" if isinstance(v, float) else str(v) for v in b) for b in boxes)


# retraction() in model.py gives the turn of the legs and that of the outer covers. The tail wheel stays outside
GEAR = """WingWheelRotation2 [0,0,98.4]
WingWheelRotRate [0,0,1.97]
WheelCoverRotation2 [90,0,0]
WheelCoverRotRate [1.5,0,0]
"""
# all weapons of a bank share its direction: two cannons that fire 70 degrees upwards, and so the night fighters carry no bombs
UPWARDS = "ModeSecondary FullAuto\nAlternateSecondary false\nFixedSecondary true\nSecondaryAngle [0.342,0.94,0]\n"


def plane(kind):
    designation, mass, power, dry, speed, climb, what, others, built = PLANES[kind]
    family = family_of(kind)
    full, short = f"Messerschmitt Bf 110 {designation}", f"WolffGermany_Bf110{kind.upper()}"
    icon, skin = f"wolffgermany_bf110{kind}", f"wolffgermany_bf_110_{kind}"
    name(f"item.flansmod.{short.lower()}", full)
    jobs, dyes = [], None
    for i, scheme in enumerate(SCHEMES[kind]):
        title, english, german, colours = TITLES.get((kind, scheme), PAINT[scheme])
        name(f"paintjob.flansmod.bf110{title.lower()}", english, german)
        dyes = dyes or colours.split()
        jobs.append(f"PaintjobName Bf110{title}" if i == 0 else f"AdvPaintJob Bf110{title} {icon}_{scheme} {skin}_{scheme} {colours}")
    points = list(dict.fromkeys(a[0] for key, a in ATTACHMENTS.items() if kind in carriers(key)))
    gun = next(g for g, kinds in REAR_GUNS.items() if kind in kinds)
    passengers = [f"-7.4 -3.1 0 core 145 215 -5 60 {REAR[gun]} PassengerGun1"] + ["-1.4 -3.2 0 core"] * (kind in NIGHT)
    wheel, tail = (.62 * 16, GROUND * 16 + 6, (ENGINE + .03) * 16), (-7.37 * 16, -.53 * 16 + 6)
    wings = ((-1, "leftWing"), (1, "rightWing"))
    exhaust = [f"AddEmitter smoke 4 [{u(1.35)},{u(HUB[family] - .05)},{u(s * ENGINE + t * .47)}] [12,0.5,0.5] [-0.3,0,0] 0.02 1 0.5 1 {part}" for s, part in wings for t in (-1, 1)]
    damage = [f"AddEmitter {what} [20,2,{u(s * ENGINE)}] [14,4,6] [-0.2,0.1,0] 0 1 0 {size} {part}" for s, part in wings for what, size in (("largesmoke 1", .5), ("flame 1", .25))]
    write_plane(SimpleNamespace(
        file=f"Bf 110 {designation.replace('/', ' ')}", full=full, short=short, icon=icon, model=MODELS[family], skin=skin, jobs=jobs, dyes=dyes, description=f"{what}_{others}_Built {built}", litres=FUEL_LITRES,
        points=points, mass=mass, power=power, dry=dry, penalty=PENALTY, speed=speed, climb=climb, span=SPAN, area=AREA, pitch=round(degrees(atan2(tail[1] - wheel[1], wheel[0] - tail[0])), 1),
        wheel=tuple(round(v, 2) for v in wheel), tail_wheel=tuple(round(v, 2) for v in tail), screws=[f"Propeller {i} {u(SCREW[family])} {u(HUB[family])} {u(s * ENGINE)} {part} Luftschraube" for i, (s, part) in enumerate(wings)],
        gear=GEAR, hood="DoorRotation2 [0,0,-95]\nDoorRotRate [0,0,2.4]", stores=any(kind in carriers(a) for a in ("bombrack", "wingracks", "rocketTubes")), fixed=UPWARDS if kind in carriers("upwardguns") else "",
        weapons=weapons(kind), hitboxes=hitboxes(kind), ends=(65, -134 if kind in LONG_TAIL else -126), pilot="14.2 -4 0", passengers=passengers,
        # a round leaves 1.35 blocks above this point, which so lies as far below the muzzle
        crew_guns=[f"GunOrigin 1 {u(POST[0] - REAR_REACH[gun])} {u(POST[1] - 1.35)} 0"], seats_note=". The gunner sits with his back to the pilot" + (", the radar operator between them" if kind in NIGHT else ""),
        engine={"jumo": "jumo210", "db601": "db601", "late": "db601" if kind[0] == "f" else "db605"}[family], exhaust="\n".join(exhaust), damage="\n".join(damage), camera=12))


def attachments():
    for key, (place, english, german, description, mass, loss, recipe) in ATTACHMENTS.items():
        suffix, icon, kinds = FITTED[key]
        short = f"WolffGermany_Bf110{suffix}"
        name(f"item.flansmod.{short.lower()}", english, german)
        models = "\n".join(f"ModelOnVehicle WolffGermany_Bf110{k.upper()} wolffgermany.{MODELS[family_of(k)]}{suffix}" for k in kinds)
        write("vehicleAttachments", f"Bf 110 {suffix}", f"""
// Identity
Name {english}
ShortName {short}
Description {description}

// Visuals
Icon wolffgermany_bf110{icon}
{models}

// Attachment
Point {place}
{NOTES.get(key, '')}RealMassKg {mass}
RealSpeedLossKmh {loss}
{f'FuelTankSize {FUEL[key] * 15}{chr(10)}' if key in FUEL else ''}
// Recipe
ShapelessRecipe {recipe}
""")


S15 = [("SmK-Patrone", 5, 11.5, 0, 785, 9, ""), ("SmK-L'spur", 1, 10, 0, 800, 8, TRACER), ("B-Patrone", 4, 10.2, 0, 790, 5, "")]
# short name: file, English, German, description, icon, rounds, belt: name, count, g, g TNT, m/s, mm at 100 m, tracer, and the calibre and skin of the shell
BELTS = {
    "WolffGermany_Drum_German79mmMG15": ("German Drum 79mmMG15", "7.92mm MG 15 Drum 75", "7,92mm MG 15 Doppeltrommel 75", "Saddle drum of an aircraft machine gun: armour-piercing, incendiary, tracer", "drum_79mmmg15", 75, S15),
    "WolffGermany_Belt_German79mmMG81": ("German Belt 79mmMG81", "7.92mm MG 81 Belt 750", "7,92mm MG 81 Gurt 750", "Belt of an aircraft machine gun: armour-piercing, incendiary, tracer", "belt_79mmmg81", 750, S15),
    "WolffGermany_Magazine_German30mmMK101Mine": ("German Magazine 30mmMK101Mine", "30mm MK 101 Drum 30, Mine Shells", "30mm MK 101 Trommel 30, M-Geschosse", "High explosive against aircraft and soft targets", "drum_30mmmk101mine", 30,
                                                  [("M-Geschoss_L'spur", 1, 330, 115, 900, 6, TRACER)], ("30mm", "30mm_mine")),
    "WolffGermany_Magazine_German30mmMK101APCR": ("German Magazine 30mmMK101APCR", "30mm MK 101 Drum 30, Tungsten Core", "30mm MK 101 Trommel 30, Hartkern", "Against tanks", "drum_30mmmk101apcr", 30,
                                                  [("H-Pzgr._L'spur", 1, 350, 0, 960, 110, TRACER)], ("30mm", "30mm_apcr")),
    "WolffGermany_Clip_German37mmBK37HE": ("German Clip 37mmBK37HE", "37mm BK 3,7 Clip 6, High Explosive", "37mm BK 3,7 Magazin 6, Sprenggranaten", "Six rounds against bombers and soft targets", "clip_37mmbk37he", 6,
                                           [("Sprgr._18_L'spur", 1, 623, 44, 820, 5, TRACER)], ("37mm", "37mm_flak_he")),
    "WolffGermany_Clip_German37mmBK37APCR": ("German Clip 37mmBK37APCR", "37mm BK 3,7 Clip 6, Tungsten Core", "37mm BK 3,7 Magazin 6, Hartkern", "Six rounds against tanks", "clip_37mmbk37apcr", 6,
                                             [("H-Pzgr._L'spur", 1, 405, 0, 1140, 140, TRACER)], ("37mm", "37mm_apcr")),
}
LAUNCHERS = [
    ("WolffGermany_MK101", "MK 101", "Maschinenkanone 101 (MK 101)", None, "30 mm cannon against tanks and bombers, plane part_Forerunner of the MK 103, used from 1940", "WolffGermany_Magazine_German30mmMK101Mine\nAmmo WolffGermany_Magazine_German30mmMK101APCR",
     260, 900, .2, "FullAuto", "maschinenkanone101shoot", "maschinenkanone101distant", "flak38_reload", 120),
    ("WolffGermany_BK37", "BK 37", "Bordkanone BK 3,7", None, "37 mm cannon made from the Flak 18, plane part_Used from 1942 against tanks and bombers", "WolffGermany_Clip_German37mmBK37HE\nAmmo WolffGermany_Clip_German37mmBK37APCR",
     160, 820, .25, "FullAuto", "bordkanone37shoot", "bordkanone37distant", "flak38_reload", 80),
    (ETC500, "ETC 500 Bf 110", "ETC 500 Bomb Release for the Bf 110", "ETC 500 Abwurfschloss für die Bf 110", "Holds and drops one bomb of up to 500 kg, plane part_The Bf 110 needs two", "WolffGermany_Bomb_SC250\nAmmo WolffGermany_Bomb_SC500", 60, 0, 0, "SemiAuto",
     "bomb_release", None, None, 100)]


def main():
    for kind in PLANES:
        plane(kind)
    attachments()
    launchers(LAUNCHERS)
    belts(BELTS)
    finish()
    print(len(PLANES), "planes,", len(LANG["en"]), "names")


if __name__ == "__main__":
    main()
