"""Writes the definitions and names of the Bf 109: 36 planes, their attachments, the guns and launchers only the planes use, ammunition and recipe parts.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/bf_109/definitions.py
The performance table below is also the source of the plane categories: categories.py writes them.
"""
import json
from pathlib import Path

PACK = Path("src/wolffgermanypack")
CONTENT = PACK / "resources/flans_content/wolffgermany/definitions"
FAMILIES = {"jumo": ("a0", "b1", "b2", "c1", "d1"), "emil": ("e1", "e3", "e4", "e5", "e6", "e7", "e8", "e9"), "fritz": ("f1", "f2", "f3", "f4", "f5", "f6", "g1", "g2", "g3", "g4"),
            "gustav": ("g5", "g6", "g6u4", "g8", "g14", "g14u4"), "late": ("g6as", "g14as", "g10", "g10u4"), "trainer": ("g12",), "high": ("h1",), "kurfuerst": ("k4",)}
MODELS = {"jumo": "Bf109A", "emil": "Bf109E", "fritz": "Bf109F", "gustav": "Bf109G", "late": "Bf109G10", "trainer": "Bf109G12", "high": "Bf109H", "kurfuerst": "Bf109K"}
ENGINES = {"jumo": "jumo210", "emil": "db601"}

# guns: short name, in the order of the gun line of the description
MG17, MG131, MGFF, MGFFM, MG15115, MG15120, MK108 = ("maschinengewehr17", "maschinengewehr131", "maschinengewehrff", "maschinengewehrffm", "maschinengewehr151", "maschinengewehr151_20",
                                                     "WolffGermany_MK108")

# kind: designation, mass, PS, dry PS, km/h, climb in m/s, fuel in litres, gun in the hub, guns on the engine, guns in the wings, description, other designations, built
PLANES = {
    "a0": ("A-0", 2100, 640, 0, 460, 10.0, 235, None, MG17, None, "First series, tested in the Spanish Civil War", "Two-blade propeller, Jumo 210", "1937: about 20"),
    "b1": ("B-1", 2197, 670, 0, 465, 10.2, 235, None, MG17, None, "First version in service, with two machine guns", "Bf 109 B, Me 109 B, Bruno", "1937: 341"),
    "b2": ("B-2", 2152, 670, 0, 470, 10.9, 235, None, MG17, None, "B-1 with a variable-pitch propeller", "Unofficial name, also counted as B-1", "1937-38, rebuilt from the B-1"),
    "c1": ("C-1", 2296, 700, 0, 470, 9.5, 337, None, MG17, MG17, "Fuel injection and four machine guns", "Bf 109 C, Caesar", "Spring 1938: 58"),
    "d1": ("D-1", 2300, 670, 0, 460, 9.5, 235, None, MG17, MG17, "Four machine guns, last with the Jumo 210", "Bf 109 D, Dora", "1938-39: 647"),
    "e1": ("E-1", 2505, 1100, 990, 570, 16.7, 400, None, MG17, MG17, "First with the DB 601, four machine guns", "Bf 109 E, Emil; with a bomb E-1/B", "1938-40: about 1,180"),
    "e3": ("E-3", 2610, 1175, 1050, 570, 16.7, 400, None, MG17, MGFF, "Two 20 mm cannons in the wings", "Bf 109 E, Emil", "1939-40: 1,276"),
    "e4": ("E-4", 2608, 1175, 1050, 570, 16.7, 400, None, MG17, MGFFM, "Cannons for mine shells, square canopy", "Emil; with a bomb E-4/B, DB 601 N E-4/N", "1940: 561"),
    "e5": ("E-5", 2550, 1175, 1050, 570, 16.7, 400, None, MG17, None, "Reconnaissance version of the E-3 with a camera", "Emil", "1940: about 29"),
    "e6": ("E-6", 2560, 1175, 1015, 570, 16.7, 400, None, MG17, None, "Reconnaissance version of the E-4/N with a camera", "Emil", "1940: 9 ordered"),
    "e7": ("E-7", 2665, 1175, 1015, 570, 16.0, 400, None, MG17, MGFFM, "First to take a drop tank", "Emil; tropical version E-7/Trop", "August 1940 to 1941: 438"),
    "e8": ("E-8", 2560, 1100, 990, 570, 16.5, 400, None, MG17, MG17, "E-1 that takes a drop tank", "Emil", "1940-41, rebuilt from the E-1"),
    "e9": ("E-9", 2610, 1175, 1015, 570, 16.0, 400, None, MG17, None, "Reconnaissance version of the E-7/N with a camera", "Emil", "1940-41, few"),
    "f1": ("F-1", 2780, 1175, 1015, 615, 16.4, 400, MGFFM, MG17, None, "New airframe, the cannon fires through the hub", "Bf 109 F, Friedrich", "1940 to early 1941: 208"),
    "f2": ("F-2", 2789, 1175, 1015, 615, 16.4, 400, MG15115, MG17, None, "15 mm cannon with a flat path", "Friedrich; tropical version F-2/Trop", "October 1940 to August 1941: about 1,380"),
    "f3": ("F-3", 2860, 1350, 1200, 659, 19.5, 400, MGFFM, MG17, None, "F-1 with the stronger DB 601 E", "Friedrich", "1941: 15"),
    "f4": ("F-4", 2890, 1350, 1200, 659, 19.5, 400, MG15120, MG17, None, "20 mm MG 151 and the DB 601 E", "Friedrich; tropical version F-4/Trop", "May 1941 to May 1942: 1,841"),
    "f5": ("F-5", 2850, 1350, 1200, 659, 19.5, 400, None, MG17, None, "Reconnaissance version without a cannon", "Friedrich", "1941-42, few"),
    "f6": ("F-6", 2850, 1350, 1200, 659, 19.5, 400, None, MG17, None, "Reconnaissance version for larger cameras", "Friedrich", "1941-42, few"),
    "g1": ("G-1", 3050, 1475, 1310, 660, 20.5, 400, MG15120, MG17, None, "High-altitude fighter with a pressure cabin", "Bf 109 G, Gustav", "February to June 1942: 167"),
    "g2": ("G-2", 2994, 1475, 1310, 660, 21.0, 400, MG15120, MG17, None, "First Gustav without a pressure cabin", "Gustav; tropical version G-2/Trop", "May 1942 to February 1943: 1,587"),
    "g3": ("G-3", 3070, 1475, 1310, 650, 20.1, 400, MG15120, MG17, None, "G-1 with larger wheels", "Gustav", "January to February 1943: 50"),
    "g4": ("G-4", 3014, 1475, 1310, 650, 20.1, 400, MG15120, MG17, None, "G-2 with larger wheels", "Gustav; tropical version G-4/Trop", "Autumn 1942 to July 1943: 1,242"),
    "g5": ("G-5", 3150, 1475, 1310, 640, 19.5, 400, MG15120, MG131, None, "G-6 with a pressure cabin", "Gustav", "1943 to August 1944: 475"),
    "g6": ("G-6", 3100, 1475, 1310, 640, 20.1, 400, MG15120, MG131, None, "Heavy machine guns under bulges", "Gustav, Beule; tropical version G-6/Trop", "February 1943 to 1944: over 12,000"),
    "g6u4": ("G-6/U4", 3130, 1475, 1310, 640, 20.1, 400, MK108, MG131, None, "G-6 with a 30 mm cannon", "Gustav", "1943-44, part of the G-6"),
    "g6as": ("G-6/AS", 3150, 1435, 1310, 660, 19.6, 400, MG15120, MG131, None, "High-altitude engine under a smooth cowling", "Gustav, DB 605 AS", "1944: 226, and 460 rebuilt"),
    "g8": ("G-8", 3050, 1475, 1310, 640, 20.1, 400, MG15120, MG131, None, "Reconnaissance version of the G-6", "Gustav", "1943-45: 167 to 906, sources disagree"),
    "g10": ("G-10", 3280, 1800, 1430, 685, 20.5, 400, MG15120, MG131, None, "Fastest Gustav, with the engine of the K-4", "Gustav, DB 605 D", "October 1944 to 1945: about 2,600"),
    "g10u4": ("G-10/U4", 3310, 1800, 1430, 685, 20.5, 400, MK108, MG131, None, "G-10 with a 30 mm cannon", "Gustav, DB 605 D", "1944-45, part of the G-10"),
    "g12": ("G-12", 3000, 1475, 1310, 620, 19.0, 240, None, MG131, None, "Two-seat trainer, the teacher sits behind", "Gustav, rebuilt from the G-2 to G-6", "From December 1943: about 500"),
    "g14": ("G-14", 3266, 1800, 1310, 668, 19.2, 400, MG15120, MG131, None, "Water-methanol injection for low altitude", "Gustav, MW 50", "From July 1944: about 5,500"),
    "g14u4": ("G-14/U4", 3290, 1800, 1310, 668, 19.2, 400, MK108, MG131, None, "G-14 with a 30 mm cannon", "Gustav, MW 50", "1944-45, part of the G-14"),
    "g14as": ("G-14/AS", 3300, 1800, 1310, 680, 19.0, 400, MG15120, MG131, None, "G-14 with the high-altitude engine", "Gustav, DB 605 ASM", "1944-45: over 1,000"),
    "h1": ("H-1", 3400, 1475, 1310, 750, 18.0, 400, MG15120, MG131, None, "Longer wings for very high altitude", "Based on the G-5", "1943-44, a few"),
    "k4": ("K-4", 3361, 1850, 1430, 710, 20.5, 400, MK108, MG131, None, "Last version, with a 30 mm cannon", "Bf 109 K, Kurfürst", "August 1944 to 1945: about 1,700"),
}

# first scheme is the default; name of the paintjob, English, German, dyes
PAINT = {"legion": ("Legion", "Condor Legion, Spain", "Legion Condor, Spanien", "silver 8 green 2"), "splinter": ("Splinter", "Dark Green Splinter Pattern", "Dunkelgrüne Splittertarnung", "green 10"),
         "light": ("Light", "Light Sides, 1940", "Helle Seiten, 1940", "light_blue 6 green 4"), "channel": ("Channel", "Battle of Britain, 1940", "Luftschlacht um England, 1940", "green 6 yellow 4"),
         "grey": ("Grey", "Grey Camouflage", "Graue Tarnung", "gray 10"), "desert": ("Desert", "Desert Camouflage", "Wüstentarnung", "yellow 7 light_blue 3"),
         "winter": ("Winter", "Winter White", "Winterweiß", "white 10"), "late": ("Late", "Late-War Green and Brown", "Späte Tarnung, Grün und Braun", "green 6 brown 4"),
         "last": ("Last", "Late-War Grey and Green", "Späte Tarnung, Grau und Grün", "gray 6 green 4"), "trainer": ("Trainer", "Trainer", "Schulflugzeug", "gray 8 yellow 2")}
SPECIAL = {("g6", "late"): ("LateGrey", "Defence of the Reich, 1944", "Reichsverteidigung, 1944", "gray 7 red 3")}
SCHEMES = {"a0": "legion", "b1": "splinter legion", "b2": "legion splinter", "c1": "splinter", "d1": "splinter light", "e1": "splinter light", "e3": "light channel", "e4": "channel light grey", "e5": "channel",
           "e6": "channel", "e7": "grey desert", "f2": "grey winter", "f4": "grey desert winter", "g2": "grey desert winter", "g4": "grey desert", "g6": "grey desert late winter", "g10": "late last",
           "g10u4": "last", "g12": "trainer", "g14": "grey last", "g14u4": "last", "g14as": "grey late", "k4": "late last"}

# attachment: class suffix, icon, point, names, description, mass, loss of speed, recipe. Carriers are in build.py.
ATTACHMENTS = {
    "bombrack": ("BombRack", "etc500", "belly", "Bf 109 Bomb Rack ETC 500", "Bf 109 Bombenträger ETC 500", "Rüstsatz 1: one 250 kg bomb under the fuselage_Load the bomb in the plane's gun menu", 30, 20,
                 "WolffGermany_ETC500 iron_ingot iron_ingot"),
    "bombrack50": ("BombRack50", "etc50", "belly", "Bf 109 Bomb Rack ETC 50", "Bf 109 Bombenträger ETC 50", "Rüstsatz 2: four 50 kg bombs, dropped together_Load the bombs in the plane's gun menu", 40, 20,
                   "WolffGermany_ETC50 iron_ingot iron_ingot iron_ingot"),
    "droptank": ("DropTank", "droptank", "belly", "Bf 109 Drop Tank 300 l", "Bf 109 Abwurftank 300 l", "Rüstsatz 3: 300 litres of fuel more_It stays on the plane until you take it off", 237, 30,
                 "iron_ingot iron_ingot iron_ingot iron_ingot bucket"),
    "gunpods": ("GunPods", "gunpods", "wings", "Bf 109 Gun Pods MG 151/20", "Bf 109 Gondeln MG 151/20", "Rüstsatz 6: two 20 mm cannons under the wings_Each has its own ammunition", 212, 12,
                "maschinengewehr151_20 maschinengewehr151_20 iron_ingot iron_ingot"),
    "rocketTubes": ("RocketTubes", "wgr21", "wings", "Bf 109 Rocket Tubes 21 cm", "Bf 109 Werferrohre 21 cm", "Two tubes for the 21 cm Wurfgranate 42_Used against bomber formations", 34, 30,
                    "WolffGermany_Werfer21 WolffGermany_Werfer21 iron_ingot"),
    "dustfilter": ("DustFilter", "dustfilter", "intake", "Bf 109 Tropical Filter", "Bf 109 Tropenfilter", "Dust filter in front of the supercharger", 15, 6, "iron_ingot iron_ingot paper"),
}

LANG = {"en": {}, "de": {}}


def name(kind, english, german=None):
    LANG["en"][kind], LANG["de"][kind] = english, german or english


def write(folder, file, text):
    (CONTENT / folder).mkdir(parents=True, exist_ok=True)
    (CONTENT / folder / f"{file}.txt").write_text(text.strip("\n") + "\n", encoding="utf8", newline="\n")


def family_of(kind):
    return next(f for f, kinds in FAMILIES.items() if kind in kinds)


def schemes(kind):
    return SCHEMES.get(kind, "grey").split()


def paint(kind, scheme):
    return SPECIAL.get((kind, scheme), PAINT[scheme])


def carriers(attachment):
    from build import ATTACHMENTS as fitted
    return fitted[attachment][2]


def u(metres):
    """Metres to units of the definition."""
    return f"{round(metres * 16, 2):g}"


def point(key, x, y, z, *rest):
    return " ".join((key, u(x), u(y), u(z), *map(str, rest)))


def geometry(family):
    """Where the guns and stores lie, in metres; the same figures as in model.py."""
    early = family in ("jumo", "emil")
    low = -.585 if early else -.50
    return {"early": early, "low": low, "hub": {"jumo": 0, "late": 0, "kurfuerst": 0, "emil": .025}.get(family, .078), "spinner": {"jumo": 2.52, "emil": 2.545}.get(family, 2.77),
            "screw": 2.30 if early else 2.36, "cowl": ({"jumo": .515, "emil": .50}.get(family, .555) - .012, .155 if early else .19)}


def weapons(kind):
    family = family_of(kind)
    hub, cowl, wing, g = PLANES[kind][7], PLANES[kind][8], PLANES[kind][9], geometry(family)
    o = []
    if hub:
        o.append(point("ShootPointPrimary", g["spinner"], g["hub"], 0, "nose", hub))
    o += [point("ShootPointPrimary", 1.34, g["cowl"][0], s * g["cowl"][1], "nose", cowl) for s in (-1, 1)]
    if wing:
        x, y = (.82 if wing != MG17 else .55), -.223
        o += [point("ShootPointPrimary", x, y, s * 2.31, "rightWing" if s > 0 else "leftWing", wing) for s in (-1, 1)]
    low = g["low"]
    if kind in carriers("gunpods"):
        o += [point("AttachmentShootPoint WolffGermany_Bf109GunPods Primary", 1.17, GUNPOD_Y, s * 2.22, "rightWing" if s > 0 else "leftWing", MG15120) for s in (-1, 1)]
    if kind in carriers("rocketTubes"):
        o += [point("AttachmentShootPoint WolffGermany_Bf109RocketTubes Secondary", .0, TUBE_Y, s * 2.40, "rightWing" if s > 0 else "leftWing", "WolffGermany_Werfer21") for s in (-1, 1)]
    if kind in carriers("bombrack"):
        o.append(point("AttachmentShootPoint WolffGermany_Bf109BombRack Secondary", -.38, low - .125 - .184, 0, "core", "WolffGermany_ETC500"))
    if kind in carriers("bombrack50"):
        o += [point("AttachmentShootPoint WolffGermany_Bf109BombRack50 Secondary", x, low - .14 - .10, s * .135, "core", "WolffGermany_ETC50") for x in (.10, -1.02) for s in (-1, 1)]
    return "\n".join(o)


# heights of the barrel in the gondola and of the middle of the rocket tube, from the underside of the wing in model.py
GUNPOD_Y, TUBE_Y = -.338, -.527


def hitboxes(family):
    early, high = family in ("jumo", "emil"), family == "high"
    top, fin = (13.1 if early else 14.5), (23.4 if early else 25.1 if family not in ("late", "kurfuerst") else 27.5)
    span, wheel = (94 if high else 78.5), ((23.6, 9.4) if high else (8.4, 9.4))
    low, wing_low = (-9.6 if early else -7.7), (-9 if early else -8)
    tail = -85.7 if early else -86.2
    boxes = [("nose", 750, 3.2, -9.5, -7.8, 30.8, 19, 15.6), ("core", 900, -55, low, -7, 58.2, top - low, 14), ("tail", 250, -100, -4, -5, 45, fin + 4, 10),
             ("leftWing", 350, -30, wing_low, -span, 40, 9.5, span - 7), ("rightWing", 350, -30, wing_low, 7, 40, 9.5, span - 7),
             ("leftWingWheel", 50, 4, -26.88, -wheel[0] - wheel[1], 12, 18, wheel[1]), ("rightWingWheel", 50, 4, -26.88, wheel[0], 12, 18, wheel[1]),
             ("tailWheel", 25, tail, -4.2 if early else -3.3, -1.5, 6.5, 6, 3)]
    return "\n".join("SetupPart " + " ".join(str(v) if isinstance(v, str) else f"{round(v, 2):g}" for v in b) for b in boxes)


def animation(family):
    early = family in ("jumo", "emil")
    rotation, shift = ("[-84.7,8.3,32.9]", "[-0.07,-4.05,0.27]") if early else ("[-84.6,8.1,32]", "[-0.17,-1.86,-0.4]") if family == "high" else ("[-84.6,8.1,32.2]", "[-0.23,-3.52,-0.38]")
    return rotation, shift


def plane(kind):
    family = family_of(kind)
    designation, mass, power, dry, speed, climb, litres, hub, cowl, wing, what, others, built = PLANES[kind]
    g = geometry(family)
    span, area = WINGS[family]
    full = f"Messerschmitt Bf 109 {designation}"
    short = f"WolffGermany_Bf109{kind.upper()}"
    icon, skin = f"wolffgermany_bf109{kind}", f"wolffgermany_bf_109_{kind}"
    name(f"item.flansmod.{short.lower()}", full)
    jobs = []
    for i, scheme in enumerate(schemes(kind)):
        title, english, german, dyes = paint(kind, scheme)
        name(f"paintjob.flansmod.bf109{title.lower()}", english, german)
        jobs.append(f"PaintjobName Bf109{title}" if i == 0 else f"AdvPaintJob Bf109{title} {icon}_{scheme} {skin}_{scheme} {dyes}")
    default_dyes = paint(kind, schemes(kind)[0])[3].split()
    points = [p for p, names in (("belly", ("bombrack", "bombrack50", "droptank")), ("wings", ("gunpods", "rocketTubes")), ("intake", ("dustfilter",))) if any(kind in carriers(n) for n in names)]
    burner = f"HasAfterBurner true\nRealDryPowerPS {dry}\nAfterBurnFuelPenalty {1.3 if power >= 1800 else 1.2}\n" if dry else ""
    rotation, shift = animation(family)
    stores = any(kind in carriers(n) for n in ("bombrack", "bombrack50", "rocketTubes"))
    engine = ENGINES.get(family, "db605" if kind[0] in "ghk" else "db601")
    trainer = family == "trainer"
    exhaust = "\n".join(f"AddEmitter smoke 4 [18,-1,{s * 8.5:g}] [14,0.5,0.5] [-0.3,0,0] 0.02 1 0.5 1 nose" for s in (-1, 1))
    damage = "\n".join(("AddEmitter largesmoke 1 [20,4,0] [14,4,6] [-0.2,0.1,0] 0 1 0 0.5 nose", "AddEmitter flame 1 [20,4,0] [14,4,6] [-0.2,0.1,0] 0 1 0 0.25 nose"))
    write("planes", f"Bf 109 {designation.replace('/', ' ')}", f"""
// Identity
Name {full}
ShortName {short}
Description {what}_{others}_Built {built[0].lower() + built[1:] if built.startswith(('From', 'Spring', 'Autumn')) else built}

// Visuals
Icon {icon}
Model wolffgermany.{MODELS[family]}
Texture {skin}
FlashModel DefaultFlash
ModelScale 1
CameraDistance 10

// Paintjobs
{chr(10).join(jobs)}

// Recipe and Inventory
AddRecipeParts core 1 Flugzeugrumpf {2 if trainer else 1} Fahrzeugsitz
AddRecipeParts leftWing 1 Tragflaeche
AddRecipeParts rightWing 1 Tragflaeche
AddRecipeParts leftWingWheel 1 Fahrzeugrad
AddRecipeParts rightWingWheel 1 Fahrzeugrad
AddDye {default_dyes[1]} {default_dyes[0]}
{f'AddDye {default_dyes[3]} {default_dyes[2]}{chr(10)}' if len(default_dyes) > 2 else ''}// 15 units are one litre
FuelTankSize {litres * 15}
CargoSlots 9
BombSlots 0
MissileSlots 0

// Attachments
{chr(10).join('AttachmentPoint ' + p for p in points)}

// Movement and Physics
Mode Plane
RealMassKg {mass}
RealEnginePowerPS {power}
{burner}RealMaxSpeedKmh {speed}
RealClimbRateMs {climb:g}
RealWingSpanM {span}
RealWingAreaM2 {area}
RealTurnRateDegPerSec {265.2 / span:.2f}
MaxThrottle 2.5
MaxNegativeThrottle 0
TurnLeftSpeed 1.5
TurnRightSpeed 1.5
LookUpSpeed 2
LookDownSpeed 2
RollLeftSpeed 2
RollRightSpeed 2
Drag 1
RestingPitch 14
WheelPosition 0 11.2 -20.88 {-31.5 if family == 'high' else -16}
WheelPosition 1 11.2 -20.88 {31.5 if family == 'high' else 16}
WheelPosition 2 -83 {1.8 if g['early'] else 2.7} 0
WheelSpringStrength 0.125
Propeller 0 {u(g['screw'])} {u(g['hub'])} 0 nose Luftschraube

// Landing gear, flaps and canopy
HasGear true
AutoDeployLandingGearNearGround false
WingWheelPosition2 {shift}
WingWheelRotation2 {rotation}
WingWheelRate [0.01,0.08,0.01]
WingWheelRotRate [1.7,0.17,0.66]
{TAILWHEEL if family == 'kurfuerst' or kind[0] == 'f' else ''}WingFlapRotation2 [0,0,-30]
WingFlapRotRate [0,0,1]
HasDoor true
DoorPosition2 [0,{DOOR[0]},{DOOR[1]}]
DoorRotation2 [{DOOR[2]},0,0]
DoorRate [0,0.3,0.3]
DoorRotRate [4,0,0]

// Weapons
Primary Gun
{'Secondary Bomb' + chr(10) if stores else ''}ReadWeaponsFromGunTypes true
GunsFireIndependently true
ModePrimary FullAuto
AlternatePrimary false
{'ModeSecondary SemiAuto' + chr(10) + 'AlternateSecondary false' + chr(10) if stores else ''}AllowAllAmmo false
BulletDetection 5
{weapons(kind)}
ShootParticlesPrimary flansmod.fmflame 0 0 0

// Armour and Health
UseRealisticVehicleHealth true
IsExplosionWhenDestroyed true
CollisionDamageEnable true
CollisionDamageThrottle 2
CollisionDamageTimes 145
{hitboxes(family)}
CollisionPoint 40 0 0 nose
CollisionPoint -12 1 {-span * 8:g} leftWing
CollisionPoint -12 1 {span * 8:g} rightWing
CollisionPoint -98 8 0 tail

// Seats{': pupil in front, teacher behind' if trainer else ''}
Pilot -17 {-9 if g['early'] else -8} 0
{f'Passengers 1{chr(10)}Passenger 1 -32.2 -8 0 core -120 120 -40 40' if trainer else 'Passengers 0'}

// Sounds
StartEngineSound {engine}_start
StartEngineSoundLength 100
IdleSound {engine}_idle
IdleSoundLength 120
PropSound {engine}_drive
PropSoundLength 120
EngineSoundPitchBase 0.6
EngineSoundPitchAt50 0.82
EngineSoundPitchAt100 1
{'ShootSoundSecondary bomb_release' + chr(10) if stores else ''}
// Particles
{exhaust}
{damage}
""")


# span and area
WINGS = {"jumo": (9.9, 16.35), "emil": (9.87, 16.4), "high": (11.92, 20), **{k: (9.92, 16.05) for k in ("fritz", "gustav", "late", "trainer", "kurfuerst")}}
# the hood turns about the right-hand sill, 6 units beside the middle; its parts turn about the middle, so it also shifts
DOOR = (5.91, -4.96, -80)
TAILWHEEL = "TailWheelPosition2 [0,3.2,0]\nTailWheelRotation2 [0,0,62]\nTailWheelRate [0,0.064,0]\nTailWheelRotRate [0,0,1.24]\n"


def attachments():
    for key, (suffix, icon, place, english, german, description, mass, loss, recipe) in ATTACHMENTS.items():
        short = f"WolffGermany_Bf109{suffix}"
        name(f"item.flansmod.{short.lower()}", english, german)
        models = "\n".join(f"ModelOnVehicle WolffGermany_Bf109{k.upper()} wolffgermany.{MODELS[family_of(k)]}{suffix}" for k in carriers(key))
        note = {"bombrack": "// Speed lost on average with and without the bomb\n", "bombrack50": "// Speed lost on average with and without the bombs\n",
                "rocketTubes": "// Speed lost on average with and without the rockets\n", "droptank": "// Mass of the full tank\n"}.get(key, "")
        write("vehicleAttachments", f"Bf 109 {suffix}", f"""
// Identity
Name {english}
ShortName {short}
Description {description}

// Visuals
Icon wolffgermany_bf109{icon}
{models}

// Attachment
Point {place}
{note}RealMassKg {mass}
RealSpeedLossKmh {loss}
{'FuelTankSize 4500' + chr(10) if key == 'droptank' else ''}
// Recipe
ShapelessRecipe {recipe}
""")


def launchers():
    """Guns of the planes that nobody carries."""
    table = [("WolffGermany_MK108", "MK 108", "Maschinenkanone 108 (MK 108)", None, "30 mm cannon of aircraft, plane part_Built from 1943", "WolffGermany_Belt_German30mmMK108", 660, 505, .35, "FullAuto",
              "maschinenkanone108shoot", "maschinenkanone108distant", "flak38_reload", 120),
             ("WolffGermany_ETC500", "ETC 500", "ETC 500 Bomb Release", "ETC 500 Abwurfschloss", "Holds and drops one bomb, plane part", "WolffGermany_Bomb_SC250", 60, 0, 0, "SemiAuto", "bomb_release", None, None, 100),
             ("WolffGermany_ETC50", "ETC 50", "ETC 50 Bomb Releases", "ETC 50 Abwurfschlösser", "Holds and drops four small bombs, plane part", "WolffGermany_Bomb_SC50", 60, 0, 0, "SemiAuto", "bomb_release", None, None,
              100),
             ("WolffGermany_Werfer21", "Werfer 21", "21 cm Rocket Tube", "21-cm-Werferrohr", "Launching tube of the 21 cm Wurfgranate 42, plane part", "WolffGermany_Rocket_Wurfgranate42", 60, 320, 1.1, "SemiAuto",
              "wgr21_shoot", None, None, 200)]
    for short, file, english, german, description, ammunition, rate, velocity, dispersion, mode, shot, distant, reload, ticks in table:
        name(f"item.flansmod.{short.lower()}", english, german)
        write("guns", file.replace(" ", ""), f"""
// Identity
Name {english}
ShortName {short}
Description {description}

// Visuals
Icon {short.lower()}
Colour 255 255 255

// Ammunition
Ammo {ammunition}

// Handling
Mode {mode}
Deployable false
UsableByPlayers false
UsableByMechas false
Scope None

// Fire rate and reload
RoundsPerMin {rate}
ReloadTime {ticks}

// Ballistics
{f'MuzzleVelocity {velocity}{chr(10)}' if velocity else ''}Dispersion {dispersion:g}

// Damage
Damage 1

// Recoil
Recoil {0.4 if mode == 'FullAuto' else 0}

// Sounds
ShootSound {shot}
{f'DistantShootSound {distant}{chr(10)}' if distant else ''}DistortSound False
SoundLength 0
{f'ReloadSound {reload}{chr(10)}' if reload else ''}""")


TRACER = "flansmod.fmtracer"
# short name, file, English, German, description, icon, rounds, stack, belt: name, count, g, g TNT, m/s, mm at 100 m, tracer; mass, speed, model
S17 = [("SmK-Patrone", 5, 11.5, 0, 895, 10, ""), ("SmK-L'spur", 1, 10, 0, 905, 8, TRACER), ("B-Patrone", 4, 10.2, 0, 885, 5, "")]
S131 = [("Sprgr.Patr.L'spur", 1, 34, 2, 750, 1, TRACER), ("Pzgr.Patr.L'spur", 2, 38.5, 0, 710, 17, TRACER), ("Br.Sprgr.Patr.", 1, 34, 1.5, 750, 1, "")]
SFF = [("Sprgr.Patr.L'spur", 3, 134, 5.5, 600, 5, TRACER), ("Pzgr.Patr.", 1, 117, 0, 585, 17, "")]
SFFM = [("M-Geschoss", 2, 92, 31, 700, 4, ""), ("Br.Sprgr.Patr.L'spur", 1, 117, 3.8, 585, 5, TRACER), ("Pzgr.Patr.", 1, 117, 0, 585, 17, "")]
S15 = [("Pzgr.Patr.L'spur", 1, 72, 0, 850, 30, TRACER), ("Sprgr.Patr.", 1, 57, 4.6, 960, 2, "")]
S20 = [("M-Geschoss", 2, 92, 31, 805, 4, ""), ("Sprgr.Patr.L'spur", 1, 115, 6, 705, 5, TRACER), ("Pzgr.Patr.", 1, 117, 0, 705, 24, "")]
S30 = [("M-Geschoss", 1, 330, 110, 505, 10, TRACER)]
BELTS = {
    "WolffGermany_Belt_German79mmMG17": ("German Belt 79mmMG17", "7.92mm MG 17 Belt 500", "7,92mm MG 17 Gurt 500", "Belt of an aircraft machine gun: armour-piercing, incendiary, tracer", "belt_79mmmg17", 500, S17),
    "WolffGermany_Box_German13mmMG131": ("German Box 13mmMG131", "13mm MG 131 Ammo Box 75", "13mm MG 131 Munitionskasten 75", "Short belt for the handheld MG 131", "box_13mmmg131", 75, S131),
    "WolffGermany_Belt_German13mmMG131": ("German Belt 13mmMG131", "13mm MG 131 Belt 300", "13mm MG 131 Gurt 300", "Belt of an aircraft: explosive, armour-piercing, incendiary", "belt_13mmmg131", 300, S131),
    "WolffGermany_Drum_German20mmMGFF": ("German Drum 20mmMGFF", "20mm MG FF Drum 60", "20mm MG FF Trommel 60", "Explosive and armour-piercing shells for the MG FF", "drum_20mmmgff", 60, SFF),
    "WolffGermany_Drum_German20mmMGFFM": ("German Drum 20mmMGFFM", "20mm MG FF/M Drum 60", "20mm MG FF/M Trommel 60", "Mine shells, incendiary and armour-piercing, only for the MG FF/M", "drum_20mmmgffm", 60, SFFM),
    "WolffGermany_Box_German15mmMG151": ("German Box 15mmMG151", "15mm MG 151 Ammo Box 50", "15mm MG 151 Munitionskasten 50", "Short belt for the handheld MG 151", "box_15mmmg151", 50, S15),
    "WolffGermany_Belt_German15mmMG151": ("German Belt 15mmMG151", "15mm MG 151 Belt 200", "15mm MG 151 Gurt 200", "Belt of an aircraft: armour-piercing and explosive", "belt_15mmmg151", 200, S15),
    "WolffGermany_Box_German20mmMG151": ("German Box 20mmMG151", "20mm MG 151/20 Ammo Box 50", "20mm MG 151/20 Munitionskasten 50", "Short belt for the handheld MG 151/20", "box_20mmmg151", 50, S20),
    "WolffGermany_Belt_German20mmMG151": ("German Belt 20mmMG151", "20mm MG 151/20 Belt 200", "20mm MG 151/20 Gurt 200", "Belt of an aircraft: mine shells, explosive, armour-piercing", "belt_20mmmg151", 200, S20),
    "WolffGermany_Belt_German30mmMK108": ("German Belt 30mmMK108", "30mm MK 108 Belt 65", "30mm MK 108 Gurt 65", "Mine shells, a few hits bring down a bomber", "belt_30mmmk108", 65, S30),
}


def belts():
    for short, (file, english, german, description, icon, rounds, mix) in BELTS.items():
        name(f"item.flansmod.{short.lower()}", english, german)
        big = mix[0][2] > 50
        explosive = any(r[3] for r in mix)
        write("bullets", file, f"""
// Identity
Name {english}
ShortName {short}
Description {description}

// Visuals
Icon wolffgermany_{icon}
{'Model wolffgermany.ShellGerman20mm' + chr(10) + 'Texture wolffgermany_shell_20mm_flak_mine' + chr(10) + 'HasLight True' if big else 'Model Bullet'}
Colour 255 255 255

// Inventory
MaxStackSize {4 if rounds < 100 else 2}
RoundsPerItem {rounds}

// Belt: name, count, mass in g, explosive in g TNT, m/s, mm of armour at 100 m, tracer. The mix is estimated, the sources do not give one
{chr(10).join(f"AddRound {r[0].replace(' ', '_')} {r[1]} {r[2]:g} {r[3]:g} {r[4]} {r[5]:g}{' ' + r[6] if r[6] else ''}" for r in mix)}

// Projectile
Bomb False
{'Shell True' + chr(10) if big else ''}FallSpeed 1
HitBoxSize 0.1
Penetrates {'False' if big else 'True'}
BreaksGlass True

// Damage
DamageVsLiving {50 if big else 10}
DamageVsVehicles {50 if big else 10}

// Detonation
ExplodeOnImpact {'True' if explosive else 'False'}
Fuse {120 if big else 0}
Explosion 0
{'FragType HE_SHELL' + chr(10) if big else ''}Fire 0

// Particles
FlakParticles {2 if big else 0}
SmokeTrail False

// Sounds
HitSound bullet
HitSoundEnable true
EntityHitSoundEnable true
""")


def stores():
    for short, file, english, german, description, icon, model, mass, tnt, size, damage in (
            ("WolffGermany_Bomb_SC250", "German Bomb SC250", "SC 250 Bomb", "Sprengbombe SC 250", "250 kg general purpose bomb_For the ETC 500 rack", "sc250", "SC250", 250000, 137.5, .4, 250),
            ("WolffGermany_Bomb_SC50", "German Bomb SC50", "SC 50 Bomb", "Sprengbombe SC 50", "50 kg general purpose bomb_For the ETC 50 rack, which takes four", "sc50", "SC50", 50000, 27.5, .25, 120)):
        name(f"item.flansmod.{short.lower()}", english, german)
        write("bullets", file, f"""
// Identity
Name {english}
ShortName {short}
Description {description}

// Visuals
Icon wolffgermany_{icon}
Model wolffgermany.{model}
Texture wolffgermany_{icon}
Colour 255 255 255

// Inventory
MaxStackSize 1
RoundsPerItem 1

// Projectile
Bomb True
Mass {mass}
FallSpeed 1
HitBoxSize {size}
Penetrates False
BreaksGlass True

// Damage
DamageVsLiving 100
DamageVsVehicles {damage}
DamageVsPlanes {damage}

// Detonation
ExplodeOnImpact True
Fuse 0
ExplosiveMassTNTKg {tnt}
FragType GP_BOMB
Explosion {8 if mass > 100000 else 5}
Fire 0

// Particles
FlakParticles 0
NumExplodeParticles {8 if mass > 100000 else 4}
FlareParticleCount 6
DebrisParticleCount 4
SmokeTrail False

// Sounds
HitSound bullet
""")
    short, english, german = "WolffGermany_Rocket_Wurfgranate42", "21 cm Wurfgranate 42 Rocket", "21-cm-Wurfgranate 42"
    name(f"item.flansmod.{short.lower()}", english, german)
    write("bullets", "German Rocket Wurfgranate42", f"""
// Identity
Name {english}
ShortName {short}
Description Spin-stabilised rocket with a time fuze against bomber formations_Explodes after about 1,000 m

// Visuals
Icon wolffgermany_wurfgranate42
Model wolffgermany.Wurfgranate42
Texture wolffgermany_wurfgranate42
Colour 255 255 255

// Inventory
MaxStackSize 2
RoundsPerItem 1

// Projectile
WeaponType MISSILE
Mass 112600
MuzzleVelocity 320
FallSpeed 1
HitBoxSize 0.25
Penetrates False
BreaksGlass True

// Damage
DamageVsLiving 100
DamageVsVehicles 250
DamageVsPlanes 250

// Detonation. 62 ticks at 320 m/s are about 1,000 m
ExplodeOnImpact True
Fuse 62
ExplosiveMassTNTKg 10.2
FragType HE_SHELL
Explosion 4
Fire 0

// Particles
FlakParticles 4
NumExplodeParticles 4
FlareParticleCount 4
DebrisParticleCount 4
SmokeTrail True
TrailParticleType smoke

// Sounds
HitSound bullet
""")


def parts():
    for short, english, german, category, icon, recipe, extra in (
            ("Flugmotor", "Flugmotor (Aircraft Engine)", "Flugmotor", "Engine", "flugmotor", "P piston C copper_ingot I iron_ingot B blaze_powder\nPBP\nPCP\nIII", "\n// Part\nEngineSpeed 1.0\nFuelConsumption 1.0\nWorksWith planes\n"),
            ("Flugzeugrumpf", "Flugzeugrumpf (Aircraft Fuselage)", "Flugzeugrumpf", "Cockpit", "flugzeugrumpf", "I iron_ingot G glass_pane\n GG\nIII\nIII", ""),
            ("Tragflaeche", "Tragfläche (Aircraft Wing)", "Tragfläche", "Wing", "tragflaeche", "I iron_ingot N iron_nugget\nNII\nIII\nNII", ""),
            ("Luftschraube", "Luftschraube (Propeller)", "Luftschraube", "Propeller", "luftschraube", "I iron_ingot N iron_nugget\n I \n N \nI I", "")):
        name(f"item.flansmod.{short.lower()}", english, german)
        write("parts", short, f"""
// Identity
Name {english}
ShortName {short}
Category {category}

// Item and rendering
Icon wolffgermany_{icon}
Colour 255 255 255
StackSize {2 if category == 'Cockpit' else 4}

// Recipe
RecipeOutput 1
Recipe {recipe}
{extra}""")


def item_models():
    """Items without paintjobs need the plain model of their icon."""
    folder = PACK / "resources/assets/flansmod/models/item"
    sample = (folder / "maybachmotor.json").read_text(encoding="utf8")
    for key in LANG["en"]:
        short = key.removeprefix("item.flansmod.")
        if key.startswith("item.") and short not in PLAIN and not (folder / f"{short}.json").exists():
            (folder / f"{short}.json").write_text(sample.replace("wolffgermany_maybach_motor", ICONS[short]), encoding="utf8", newline="\n")


PLAIN, ICONS = set(), {}


def read_icons():
    """Icon of every definition of the pack by its short name."""
    for file in CONTENT.rglob("*.txt"):
        lines = dict(line.split(" ", 1) for line in file.read_text(encoding="utf8", errors="replace").splitlines() if line.startswith(("ShortName ", "Icon ")))
        if len(lines) == 2:
            ICONS[lines["ShortName"].strip().lower()] = lines["Icon"].strip()


def languages():
    """Puts the names in at the end of the items or paintjobs, or changes those that exist."""
    for file, texts in ((PACK / "resources/assets/flansmod/lang/en_us.json", LANG["en"]), (PACK / "resources/encrypted/assets/flansmod/lang/en_us.json", LANG["en"]),
                        (PACK / "resources/encrypted/assets/flansmod/lang/de_de.json", LANG["de"])):
        raw = file.read_bytes().decode("utf8")
        end, lines = "\r\n" if "\r\n" in raw else "\n", raw.replace("\r\n", "\n").split("\n")
        indent = " " * (len(lines[1]) - len(lines[1].lstrip()))
        for kind in ("item", "paintjob"):
            new = []
            for key, text in texts.items():
                if not key.startswith(kind):
                    continue
                entry = f"{json.dumps(key)}: {json.dumps(text, ensure_ascii=False)}"
                at = next((i for i, line in enumerate(lines) if line.strip().startswith(json.dumps(key) + ":")), None)
                if at is None:
                    new.append(f"{indent}{entry},")
                else:
                    own = lines[at][:len(lines[at]) - len(lines[at].lstrip())]
                    lines[at] = own + entry + ("," if lines[at].rstrip().endswith(",") else "")
            last = max(i for i, line in enumerate(lines) if line.strip().startswith(f'"{kind}.flansmod.'))
            if new and not lines[last].rstrip().endswith(","):
                lines[last] += ","
                new[-1] = new[-1][:-1]
            lines[last + 1:last + 1] = new
        text = "\n".join(lines)
        json.loads(text)
        file.write_bytes(text.replace("\n", end).encode("utf8"))


def main():
    for kind in PLANES:
        plane(kind)
    attachments()
    launchers()
    belts()
    stores()
    parts()
    read_icons()
    item_models()
    languages()
    print(len(PLANES), "planes,", len(LANG["en"]), "names")


if __name__ == "__main__":
    main()
