"""Writes the definitions and names of the Fw 190: 23 planes, their attachments, and the guns, launchers and ammunition that came with them.

Run it in the root of the main repository: python .agents/skills/add-vehicle/scripts/fw_190/definitions.py
It shares guns, belts, smaller bombs and recipe parts with the Bf 109, whose definitions.py writes them. categories.py reads the tables below.
"""
import sys
from pathlib import Path
from types import SimpleNamespace

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from plane_definitions import plane as write_plane  # noqa: E402
from plane_definitions import LANG, TRACER, belts, bombs, finish, launchers, name, point, write  # noqa: E402

from build import ATTACHMENTS as FITTED  # noqa: E402
from build import MODELS, SCHEMES, family_of  # noqa: E402
from model import AIR, BELLY, GROUND, HUB, PIVOT, SCREW, under  # noqa: E402

MG17, MG131, MGFFM, MG15120, MK108 = "maschinengewehr17", "maschinengewehr131", "maschinengewehrffm", "maschinengewehr151_20", "WolffGermany_MK108"

# kind: designation, mass, PS, dry PS, km/h, climb in m/s, fuel in litres, guns on the engine, in the wing roots, in the wings, description, other designations, built
# Masses and speeds: simulator and museum figures for the A-3, A-5, A-8, D-9 and F-8, the others are estimated from their engine, guns and armour
PLANES = {
    "a1": ("A-1", 3780, 1560, 1380, 630, 14.5, 524, MG17, MG17, MGFFM, "First version in service, with the BMW 801 C", "Fw 190 A, Würger", "June to October 1941: 102"),
    "a2": ("A-2", 3850, 1560, 1380, 635, 14.5, 524, MG17, MG15120, MGFFM, "First with the MG 151/20 in the wing roots", "Würger", "October 1941 to August 1942: about 420"),
    "a3": ("A-3", 3855, 1700, 1440, 662, 16.0, 524, MG17, MG15120, MGFFM, "Stronger BMW 801 D, a shock for the Allies in 1942", "Würger; for Turkey A-3a", "1942: about 500"),
    "a4": ("A-4", 4000, 1700, 1440, 650, 15.0, 524, MG17, MG15120, MGFFM, "New radio with an aerial mast on the fin", "Würger; tropical version A-4/Trop", "June 1942 to March 1943: about 900"),
    "a5": ("A-5", 4000, 1700, 1440, 656, 15.0, 524, MG17, MG15120, MGFFM, "Engine 15 cm farther forward to balance more load", "Würger", "November 1942 to June 1943: about 1,750"),
    "a6": ("A-6", 4100, 1700, 1440, 648, 14.5, 524, MG17, MG15120, MG15120, "Four MG 151/20 in a stronger wing", "Würger", "July 1943 to April 1944: about 1,050"),
    "a6r1": ("A-6/R1", 4350, 1700, 1440, 610, 12.5, 524, MG17, MG15120, "pods", "Bomber destroyer with six MG 151/20", "Würger, Rüstsatz 1", "1943-44, part of the A-6"),
    "a7": ("A-7", 4150, 1700, 1440, 648, 14.5, 524, MG131, MG15120, MG15120, "Heavy machine guns on the engine", "Würger", "November 1943 to April 1944: about 700"),
    "a8": ("A-8", 4417, 1700, 1440, 652, 15.0, 639, MG131, MG15120, MG15120, "Most-built version, with more fuel and armour", "Würger", "February 1944 to 1945: about 6,650"),
    "a8r2": ("A-8/R2", 4480, 1700, 1440, 645, 14.3, 639, MG131, MG15120, MK108, "Assault plane with two 30 mm cannons against bombers", "Sturmbock, Rüstsatz 2", "1944, part of the A-8"),
    "a9": ("A-9", 4460, 2000, 1700, 670, 15.5, 639, MG131, MG15120, MG15120, "Last A, with the BMW 801 TS of 2,000 PS", "Würger", "September 1944 to May 1945: about 900"),
    "d9": ("D-9", 4270, 2100, 1750, 686, 17.0, 524, MG131, MG15120, None, "Long nose with the liquid-cooled Jumo 213", "Dora, Long-nose", "August 1944 to 1945: about 1,800"),
    "d11": ("D-11", 4400, 2060, 1750, 700, 16.5, 524, None, MG15120, MK108, "High-altitude Jumo 213 F and two 30 mm cannons", "Dora", "1945: about 17"),
    "d13": ("D-13", 4350, 2060, 1750, 710, 17.0, 524, None, MG15120, None, "Third MG 151/20 fires through the hub", "Dora", "1945: about 17"),
    "f1": ("F-1", 4200, 1700, 1440, 635, 13.8, 524, MG17, MG15120, None, "First armoured ground-attack version", "Fw 190 F, first A-4/U3", "1942-43: about 30"),
    "f2": ("F-2", 4250, 1700, 1440, 635, 13.5, 524, MG17, MG15120, None, "Ground-attack version of the A-5", "Fw 190 F, first A-5/U3", "1943: about 270"),
    "f3": ("F-3", 4300, 1700, 1440, 630, 13.2, 524, MG17, MG15120, None, "Armoured, with racks or cannons under the wings", "Fw 190 F, first A-5/U17", "1943-44: about 430"),
    "f8": ("F-8", 4400, 1700, 1440, 635, 13.0, 639, MG131, MG15120, None, "Most-built ground-attack version, based on the A-8", "Fw 190 F", "March 1944 to 1945: over 3,400"),
    "f9": ("F-9", 4500, 2000, 1700, 650, 14.0, 639, MG131, MG15120, None, "F-8 with the BMW 801 TS", "Fw 190 F", "1944-45: about 400"),
    "g1": ("G-1", 3950, 1700, 1440, 635, 14.5, 524, None, MG15120, None, "Long-range fighter-bomber with two guns left", "Fw 190 G, first A-4/U8", "1942-43: about 50"),
    "g2": ("G-2", 3950, 1700, 1440, 640, 14.5, 524, None, MG15120, None, "Long-range fighter-bomber based on the A-5", "Fw 190 G, first A-5/U8", "1943: about 470"),
    "g3": ("G-3", 4020, 1700, 1440, 640, 14.2, 524, None, MG15120, None, "G-2 with an autopilot for long flights", "Fw 190 G, first A-5/U13", "1943-44: about 550"),
    "g8": ("G-8", 4250, 1700, 1440, 635, 13.8, 639, None, MG15120, None, "Last long-range version, based on the A-8", "Fw 190 G, also G-8/R5", "September 1943 to February 1944: about 690"),
}
SPAN, AREA = 10.51, 18.3

# name of the paintjob, English, German, dyes. build.py makes the first scheme of a plane its default
PAINT = {"grey": ("Grey", "Grey Camouflage", "Graue Tarnung", "gray 10"), "forest": ("Forest", "Green Camouflage, Eastern Front", "Grüne Tarnung, Ostfront", "green 7 gray 3"),
         "winter": ("Winter", "Winter White", "Winterweiß", "white 10"), "late": ("Late", "Late-War Green and Brown", "Späte Tarnung, Grün und Braun", "green 6 brown 4"),
         "last": ("Last", "Late-War Grey and Green", "Späte Tarnung, Grau und Grün", "gray 6 green 4"), "desert": ("Desert", "Desert Camouflage", "Wüstentarnung", "yellow 7 light_blue 3"),
         "night": ("Night", "Night Camouflage", "Nachttarnung", "black 7 gray 3"), "eagle": ("Eagle", "Black Eagle behind the Engine, 1942", "Schwarzer Adler hinter dem Motor, 1942", "gray 8 black 2"),
         "stripes": ("Stripes", "Black and White Stripes, 1944", "Schwarz-weiße Streifen, 1944", "gray 6 black 2 white 2"),
         "black": ("Black", "Assault Group, 1944", "Sturmgruppe, 1944", "gray 7 black 3"), "red": ("Red", "Red Belly, Airfield Defence 1945", "Rote Unterseite, Platzschutz 1945", "green 5 red 5")}

# attachment: point, names, description, mass, loss of speed, recipe. Carriers, class and icon are in build.py. No source gives masses or losses, they are estimated
ATTACHMENTS = {
    "bombrack": ("belly", "Fw 190 Bomb Rack ETC 501", "Fw 190 Bombenträger ETC 501", "One 250 kg or 500 kg bomb under the fuselage_Load the bomb in the plane's gun menu", 35, 22, "WolffGermany_ETC501 iron_ingot iron_ingot"),
    "bombrack50": ("belly", "Fw 190 Bomb Rack ER 4", "Fw 190 Bombenträger ER 4", "Adapter on the ETC 501 for four 50 kg bombs_Load the bombs in the plane's gun menu", 60, 25, "WolffGermany_ETC501 WolffGermany_ETC50 iron_ingot iron_ingot"),
    "droptank": ("belly", "Fw 190 Drop Tank 300 l", "Fw 190 Abwurftank 300 l", "300 litres of fuel more_It stays on the plane until you take it off", 265, 30, "iron_ingot iron_ingot iron_ingot copper_ingot bucket"),
    "wingracks": ("wings", "Fw 190 Wing Racks ETC 50", "Fw 190 Flügelträger ETC 50", "Rüstsatz 1 of the F: four 50 kg bombs under the wings_Load the bombs in the plane's gun menu", 40, 20,
                  "WolffGermany_ETC50 iron_ingot iron_ingot iron_ingot iron_ingot"),
    "wingbombs": ("wings", "Fw 190 Wing Racks ETC 503", "Fw 190 Flügelträger ETC 503", "Two 250 kg bombs under the wings of the G_Load the bombs in the plane's gun menu", 70, 30,
                  "WolffGermany_ETC500 WolffGermany_ETC500 iron_ingot iron_ingot"),
    "wingtanks": ("wings", "Fw 190 Wing Tanks 2 x 300 l", "Fw 190 Flügeltanks 2 x 300 l", "600 litres of fuel more for the long-range G_They stay on the plane until you take them off", 530, 45,
                  "iron_ingot iron_ingot iron_ingot iron_ingot iron_ingot bucket bucket"),
    "mk103pods": ("wings", "Fw 190 Gun Pods MK 103", "Fw 190 Gondeln MK 103", "Rüstsatz 3: two 30 mm cannons against tanks_Each has its own ammunition", 400, 35, "WolffGermany_MK103 WolffGermany_MK103 iron_ingot iron_ingot"),
    "rocketTubes": ("wings", "Fw 190 Rocket Tubes 21 cm", "Fw 190 Werferrohre 21 cm", "Rüstsatz 6: two tubes for the 21 cm Wurfgranate 42_Used against bomber formations", 34, 32,
                    "WolffGermany_Werfer21 WolffGermany_Werfer21 iron_ingot iron_ingot"),
    "rockets": ("wings", "Fw 190 Panzerblitz 1 Rails", "Fw 190 Panzerblitz-1-Schienen", "Twelve rails for rockets against tanks_In service from December 1944", 50, 25, "WolffGermany_Panzerblitz1 WolffGermany_Panzerblitz1 iron_ingot iron_ingot"),
    "dustfilter": ("intake", "Fw 190 Tropical Filter", "Fw 190 Tropenfilter", "Dust filters on both sides of the cowling", 20, 8, "iron_ingot iron_ingot paper paper"),
    "armour": ("armour", "Fw 190 Assault Armour", "Fw 190 Sturmpanzerung", "Rüstsatz 7: steel plates and 30 mm glass beside the pilot_For attacks on bombers from close range", 60, 6, "iron_ingot iron_ingot iron_ingot glass_pane glass_pane"),
}
# first line of the definition, for what is measured with and without the load
NOTES = {"droptank": "// Mass of the full tank\n", "wingtanks": "// Mass of the full tanks with their racks\n", **{k: "// Speed lost on average with and without the bombs\n" for k in ("bombrack", "bombrack50", "wingracks", "wingbombs")},
         **{k: "// Speed lost on average with and without the rockets\n" for k in ("rocketTubes", "rockets")}}
FUEL = {"droptank": 300, "wingtanks": 600}


def carriers(attachment):
    return FITTED[attachment][2]


def wing(x, z, drop):
    """Height of something that hangs below the wing."""
    return under(x, z) - drop


def weapons(kind):
    cowl, root, outer = PLANES[kind][7:10]
    o = []
    if kind == "d13":
        o.append(point("ShootPointPrimary", 3.338, HUB["dora"], 0, "nose", MG15120))
    if cowl:
        o += [point("ShootPointPrimary", 1.34 if cowl == MG131 else 1.30, .548, s * .172, "nose", cowl) for s in (-1, 1)]

    def pair(key, x, y, z, gun):
        o.extend(point(key, x, y, s * z, "rightWing" if s > 0 else "leftWing", gun) for s in (-1, 1))

    def barrel(z):
        return (AIR.station(z)[0][1] + AIR.station(z)[0][2]) / 2 - .02
    pair("ShootPointPrimary", .91 if root == MG17 else 1.17, barrel(.975), .975, root)
    if outer == "pods":
        for z in (2.47, 2.73):
            pair("ShootPointPrimary", 1.28, wing(.5, 2.6, .08), z, MG15120)
    elif outer:
        pair("ShootPointPrimary", {MGFFM: .867, MG15120: 1.172, MK108: .80}[outer], barrel(2.44), 2.44, outer)

    def hangs(key, bank):
        return f"AttachmentShootPoint WolffGermany_Fw190{FITTED[key][0]} {bank}"
    if kind in carriers("mk103pods"):
        pair(hangs("mk103pods", "Primary"), 1.83, wing(0, 2.62, .235), 2.62, "WolffGermany_MK103")
    if kind in carriers("bombrack"):
        o.append(point(hangs("bombrack", "Secondary"), -.27, BELLY - .20 - .21, 0, "core", "WolffGermany_ETC501"))
    if kind in carriers("bombrack50"):
        o += [point(hangs("bombrack50", "Secondary"), x, BELLY - .40, s * .15, "core", "WolffGermany_ETC50") for x in (.28, -.85) for s in (-1, 1)]
    if kind in carriers("wingracks"):
        for z in (2.37, 2.74):
            pair(hangs("wingracks", "Secondary"), 0, wing(0, z, .25), z, "WolffGermany_ETC50")
    if kind in carriers("wingbombs"):
        pair(hangs("wingbombs", "Secondary"), -.08, wing(0, 2.35, .414), 2.35, "WolffGermany_ETC500")
    if kind in carriers("rocketTubes"):
        pair(hangs("rocketTubes", "Secondary"), .64, wing(0, 2.62, .215), 2.62, "WolffGermany_Werfer21")
    if kind in carriers("rockets"):
        pair(hangs("rockets", "Secondary"), .36, wing(0, 2.48, .185), 2.48, "WolffGermany_Panzerblitz1")
    return "\n".join(o)


def hitboxes(family):
    nose = {"short": 31.5, "long": 34, "dora": 44}[family]
    end = -109 if family == "dora" else -100
    boxes = [("nose", 800, 10, -12.5, -10, nose - 10, 22, 20), ("core", 950, -55, -11.8, -7.5, 65, 26.5, 15), ("tail", 250, end, -7, -5, -55 - end, 33, 10),
             ("leftWing", 400, -31, -10.8, -83, 49, 11, 75.5), ("rightWing", 400, -31, -10.8, 7.5, 49, 11, 75.5),
             ("leftWingWheel", 60, 6, -34.24, -32.2, 13, 22, 7), ("rightWingWheel", 60, 6, -34.24, 25.2, 13, 22, 7),
             ("tailWheel", 25, -98.4 if family == "dora" else -92.2, -12.5, -1.5, 6.4, 7, 3)]
    return "\n".join("SetupPart " + " ".join(str(v) for v in b) for b in boxes)


def plane(kind):
    designation, mass, power, dry, speed, climb, litres, _, _, _, what, others, built = PLANES[kind]
    family, dora = family_of(kind), family_of(kind) == "dora"
    full, short = f"Focke-Wulf Fw 190 {designation}", f"WolffGermany_Fw190{kind.upper()}"
    icon, skin = f"wolffgermany_fw190{kind}", f"wolffgermany_fw_190_{kind}"
    name(f"item.flansmod.{short.lower()}", full)
    jobs = []
    for i, scheme in enumerate(SCHEMES[kind]):
        title, english, german, dyes = PAINT[scheme]
        name(f"paintjob.flansmod.fw190{title.lower()}", english, german)
        jobs.append(f"PaintjobName Fw190{title}" if i == 0 else f"AdvPaintJob Fw190{title} {icon}_{scheme} {skin}_{scheme} {dyes}")
    points = list(dict.fromkeys(a[0] for key, a in ATTACHMENTS.items() if kind in carriers(key)))
    # the exhausts of the radial engine end in front of the wing root, those of the Jumo along the nose
    exhaust = [f"AddEmitter smoke 4 [{'23.3,-3.2' if dora else '10.5,-2.3'},{s * (9.8 if dora else 10.8):g}] [{'14,0.5,0.5' if dora else '2,5,0.5'}] [-0.3,0,0] 0.02 1 0.5 1 nose" for s in (-1, 1)]
    tail = (-95.8 if dora else -89.6, -6.5)
    wheel = (.80 * 16, GROUND * 16 + 6, 1.72 * 16)
    write_plane(SimpleNamespace(
        file=f"Fw 190 {designation.replace('/', ' ')}", full=full, short=short, icon=icon, model=MODELS[family], skin=skin, jobs=jobs, dyes=PAINT[next(iter(SCHEMES[kind]))][3].split(),
        description=f"{what}_{others}_Built {built[0].lower() + built[1:] if built.startswith('From') else built}", litres=litres, points=points, mass=mass, power=power, dry=dry, penalty=1.3, speed=speed,
        climb=climb, span=SPAN, area=AREA, pitch=11.3 if dora else 12, wheel=tuple(round(v, 2) for v in wheel), tail_wheel=tail, screw=(SCREW[family], HUB[family]), gear=GEAR.format(4 if dora else 4.8, .08 if dora else .096),
        hood="DoorPosition2 [9.6,0,0]\nDoorRate [0.24,0,0]", stores=any(a in ("belly", "wings") for a in points), weapons=weapons(kind), hitboxes=hitboxes(family),
        ends=({"short": 39, "long": 41, "dora": 52}[family], -107 if dora else -98), pilot="-18.5 -7.5 0", passengers=[], seats_note="", engine="jumo213" if dora else "bmw801", exhaust="\n".join(exhaust)))


# retraction() in model.py gives the two lines of the main legs. Half of the tail wheel stays outside
GEAR = """WingWheelPosition2 [-0.01,-1.05,0]
WingWheelRotation2 [75.4,-1.5,12.1]
WingWheelRate [0.01,0.021,0.01]
WingWheelRotRate [1.51,0.03,0.242]
TailWheelPosition2 [0,{0},0]
TailWheelRate [0,{1},0]
"""


def attachments():
    for key, (place, english, german, description, mass, loss, recipe) in ATTACHMENTS.items():
        suffix, icon, kinds = FITTED[key]
        short = f"WolffGermany_Fw190{suffix}"
        name(f"item.flansmod.{short.lower()}", english, german)
        models = "\n".join(f"ModelOnVehicle WolffGermany_Fw190{k.upper()} wolffgermany.{MODELS[family_of(k)]}{suffix}" for k in kinds)
        write("vehicleAttachments", f"Fw 190 {suffix}", f"""
// Identity
Name {english}
ShortName {short}
Description {description}

// Visuals
Icon wolffgermany_fw190{icon}
{models}

// Attachment
Point {place}
{NOTES.get(key, '')}RealMassKg {mass}
RealSpeedLossKmh {loss}
{f'FuelTankSize {FUEL[key] * 15}{chr(10)}' if key in FUEL else ''}{PLATES if key == 'armour' else ''}
// Recipe
ShapelessRecipe {recipe}
""")


PLATES = """
// Armour and Health. 5 mm plates, and panes of 30 mm that stop about as much as 8 mm of steel
SetupPart leftSkirt 60 -24.8 2.6 -8.3 16.8 8 0.8
SetupPart rightSkirt 60 -24.8 2.6 7.5 16.8 8 0.8
PartArmorMm leftSkirt 7
PartArmorMm rightSkirt 7
"""

# short name: file, English, German, description, icon, rounds, belt: name, count, g, g TNT, m/s, mm at 100 m, tracer
BELTS = {
    "WolffGermany_Belt_German30mmMK103Mine": ("German Belt 30mmMK103Mine", "30mm MK 103 Belt 32, Mine Shells", "30mm MK 103 Gurt 32, M-Geschosse", "Belt of a gun pod: high explosive against aircraft and soft targets", "belt_30mmmk103mine", 32,
                                               [("M-Geschoss_L'spur", 1, 330, 115, 900, 6, TRACER)]),
    "WolffGermany_Belt_German30mmMK103APCR": ("German Belt 30mmMK103APCR", "30mm MK 103 Belt 32, Tungsten Core", "30mm MK 103 Gurt 32, Hartkern", "Belt of a gun pod against tanks", "belt_30mmmk103apcr", 32,
                                               [("H-Pzgr._L'spur", 1, 350, 0, 960, 110, TRACER)]),
}
LAUNCHERS = [("WolffGermany_MK103", "MK 103", "Maschinenkanone 103 (MK 103)", None, "30 mm cannon against tanks and bombers, plane part_Built from 1942", "WolffGermany_Belt_German30mmMK103Mine\nAmmo WolffGermany_Belt_German30mmMK103APCR",
              420, 860, .25, "FullAuto", "maschinenkanone103shoot", "maschinenkanone103distant", "flak38_reload", 120),
             ("WolffGermany_ETC501", "ETC 501", "ETC 501 Bomb Release", "ETC 501 Abwurfschloss", "Holds and drops one bomb of up to 500 kg, plane part", "WolffGermany_Bomb_SC250\nAmmo WolffGermany_Bomb_SC500", 60, 0, 0, "SemiAuto", "bomb_release",
              None, None, 100),
             ("WolffGermany_Panzerblitz1", "Panzerblitz 1", "Panzerblitz 1 Launcher", "Panzerblitz-1-Abschussschienen", "Six rails for rockets against tanks, plane part", "WolffGermany_Rocket_Panzerblitz1", 300, 410, .5, "SemiAuto",
              "panzerblitz_shoot", None, None, 200)]
BOMBS = [("WolffGermany_Bomb_SC500", "German Bomb SC500", "SC 500 Bomb", "Sprengbombe SC 500", "500 kg general purpose bomb_For the ETC 501 rack", "sc500", "SC500", 500000, 275, .5, 400)]


def rocket():
    short, english, german = "WolffGermany_Rocket_Panzerblitz1", "Panzerblitz 1 Rockets", "Panzerblitz-1-Raketen"
    name(f"item.flansmod.{short.lower()}", english, german)
    write("bullets", "German Rocket Panzerblitz1", f"""
// Identity
Name {english}
ShortName {short}
Description Six 8 cm rockets with a shaped charge against tanks_For the rails under one wing

// Visuals
Icon wolffgermany_rocket_panzerblitz1
Model wolffgermany.RocketPanzerblitz1
Texture wolffgermany_rocket_panzerblitz1
Colour 255 255 255

// Inventory
MaxStackSize 2
RoundsPerItem 6

// Projectile. The mass is estimated from the 8 cm rocket it was made from, the penetration is that of the same charge on the Panzerschreck
WeaponType MISSILE
Mass 7000
MuzzleVelocity 410
FallSpeed 1
HitBoxSize 0.15
PenetrationAt100m 210
HEAT True
Penetrates False
BreaksGlass True

// Damage
DamageVsLiving 100
DamageVsVehicles 250
DamageVsPlanes 250

// Detonation
ExplodeOnImpact True
Fuse 200
ExplosiveMassTNTg 860
Explosion 1
Fire 0

// Particles
FlakParticles 0
NumExplodeParticles 2
FlareParticleCount 2
DebrisParticleCount 3
SmokeTrail True
TrailParticleType smoke

// Sounds
HitSound bullet
""")


def main():
    for kind in PLANES:
        plane(kind)
    attachments()
    launchers(LAUNCHERS)
    belts(BELTS)
    bombs(BOMBS)
    rocket()
    finish()
    print(len(PLANES), "planes,", len(LANG["en"]), "names")


if __name__ == "__main__":
    main()
