"""Parts that the definitions of all planes share: names, files, guns only planes use, belts, bombs, item models and lang files of the Germany pack.

A definitions.py of a plane holds the tables and the definition of the plane itself, and calls finish() at the end.
"""
import json
from pathlib import Path

PACK = Path("src/wolffgermanypack")
CONTENT = PACK / "resources/flans_content/wolffgermany/definitions"
TRACER = "flansmod.fmtracer"
LANG = {"en": {}, "de": {}}


def name(kind, english, german=None):
    LANG["en"][kind], LANG["de"][kind] = english, german or english


def write(folder, file, text):
    (CONTENT / folder).mkdir(parents=True, exist_ok=True)
    (CONTENT / folder / f"{file}.txt").write_text(text.strip("\n") + "\n", encoding="utf8", newline="\n")


def u(metres):
    """Metres to units of the definition."""
    return f"{round(metres * 16, 2):g}"


def point(key, x, y, z, *rest):
    return " ".join((key, u(x), u(y), u(z), *map(str, rest)))


def plane(d):
    """Writes the definition of a plane with a tail wheel. d: a SimpleNamespace; the calls in the definitions.py of the Bf 109 and the Fw 190 show its values."""
    burner = f"HasAfterBurner true\nRealDryPowerPS {d.dry}\nAfterBurnFuelPenalty {d.penalty}\n" if d.dry else ""
    dyes = "".join(f"AddDye {count} {colour}\n" for count, colour in zip(d.dyes[1::2], d.dyes[::2]))
    # what only some planes have: several engines, gear covers, guns of the crew and a bank of guns that fires in a fixed direction
    more = {"camera": 10, "screws": [f"Propeller 0 {u(d.screw[0])} {u(d.screw[1])} 0 nose Luftschraube"] if hasattr(d, "screw") else [], "crew_guns": [], "fixed": "", "noses": [f"CollisionPoint {d.ends[0]} 0 0 nose"]} | vars(d)
    bank = "Gun" if more["fixed"] else "Bomb"
    damage = d.damage if hasattr(d, "damage") else "\n".join(("AddEmitter largesmoke 1 [20,4,0] [14,4,6] [-0.2,0.1,0] 0 1 0 0.5 nose", "AddEmitter flame 1 [20,4,0] [14,4,6] [-0.2,0.1,0] 0 1 0 0.25 nose"))
    write("planes", d.file, f"""
// Identity
Name {d.full}
ShortName {d.short}
Description {d.description}

// Visuals
Icon {d.icon}
Model wolffgermany.{d.model}
Texture {d.skin}
FlashModel DefaultFlash
ModelScale 1
CameraDistance {more["camera"]}

// Paintjobs
{chr(10).join(d.jobs)}

// Recipe and Inventory
AddRecipeParts core 1 Flugzeugrumpf {1 + len(d.passengers)} Fahrzeugsitz
AddRecipeParts leftWing 1 Tragflaeche
AddRecipeParts rightWing 1 Tragflaeche
AddRecipeParts leftWingWheel 1 Fahrzeugrad
AddRecipeParts rightWingWheel 1 Fahrzeugrad
{dyes}// 15 units are one litre
FuelTankSize {d.litres * 15}
CargoSlots 9
BombSlots 0
MissileSlots 0

// Attachments
{chr(10).join('AttachmentPoint ' + p for p in d.points)}

// Movement and Physics
Mode Plane
RealMassKg {d.mass}
RealEnginePowerPS {d.power}
{burner}RealMaxSpeedKmh {d.speed}
RealClimbRateMs {d.climb:g}
RealWingSpanM {d.span}
RealWingAreaM2 {d.area}
RealTurnRateDegPerSec {265.2 / d.span:.2f}
MaxThrottle 2.5
MaxNegativeThrottle 0
TurnLeftSpeed 1.5
TurnRightSpeed 1.5
LookUpSpeed 2
LookDownSpeed 2
RollLeftSpeed 2
RollRightSpeed 2
Drag 1
RestingPitch {d.pitch:g}
WheelPosition 0 {d.wheel[0]:g} {d.wheel[1]:g} {-d.wheel[2]:g}
WheelPosition 1 {d.wheel[0]:g} {d.wheel[1]:g} {d.wheel[2]:g}
WheelPosition 2 {d.tail_wheel[0]:g} {d.tail_wheel[1]:g} 0
WheelSpringStrength 0.125
{chr(10).join(more["screws"])}

// Landing gear, flaps and canopy
HasGear true
AutoDeployLandingGearNearGround false
{d.gear}WingFlapRotation2 [0,0,-30]
WingFlapRotRate [0,0,1]
HasDoor true
{d.hood}

// Weapons
Primary Gun
{f'Secondary {bank}' + chr(10) if d.stores or more['fixed'] else ''}ReadWeaponsFromGunTypes true
GunsFireIndependently true
ModePrimary FullAuto
AlternatePrimary false
{more['fixed'] or ('ModeSecondary SemiAuto' + chr(10) + 'AlternateSecondary false' + chr(10) if d.stores else '')}AllowAllAmmo false
BulletDetection 5
{d.weapons}
ShootParticlesPrimary flansmod.fmflame 0 0 0

// Armour and Health
UseRealisticVehicleHealth true
IsExplosionWhenDestroyed true
CollisionDamageEnable true
CollisionDamageThrottle 2
CollisionDamageTimes 145
{d.hitboxes}
{chr(10).join(more['noses'])}
CollisionPoint -12 1 {-d.span * 8:g} leftWing
CollisionPoint -12 1 {d.span * 8:g} rightWing
CollisionPoint {d.ends[1]} 8 0 tail

// Seats{d.seats_note}
Pilot {d.pilot}
{chr(10).join((f'Passengers {len(d.passengers)}', *(f'Passenger {n} {p}' for n, p in enumerate(d.passengers, 1)), *more['crew_guns']))}

// Sounds
StartEngineSound {d.engine}_start
StartEngineSoundLength 100
IdleSound {d.engine}_idle
IdleSoundLength 120
PropSound {d.engine}_drive
PropSoundLength 120
EngineSoundPitchBase 0.6
EngineSoundPitchAt50 0.82
EngineSoundPitchAt100 1
{'ShootSoundSecondary bomb_release' + chr(10) if d.stores else ''}
// Particles
{d.exhaust}
{damage}
""")


def launchers(table):
    """Guns of the planes that nobody carries."""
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


def belts(table):
    for short, (file, english, german, description, icon, rounds, mix, *model) in table.items():
        name(f"item.flansmod.{short.lower()}", english, german)
        big = mix[0][2] > 50
        explosive = any(r[3] for r in mix)
        shell = model[0] if model else ("30mm", "30mm_mine" if explosive else "30mm_apcr") if "MK103" in short else ("20mm", "20mm_flak_mine")
        write("bullets", file, f"""
// Identity
Name {english}
ShortName {short}
Description {description}

// Visuals
Icon wolffgermany_{icon}
{f'Model wolffgermany.ShellGerman{shell[0]}' + chr(10) + f'Texture wolffgermany_shell_{shell[1]}' + chr(10) + 'HasLight True' if big else 'Model Bullet'}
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
ExplodeOnImpact {'True' if explosive or big else 'False'}
Fuse {120 if big else 0}
Explosion 0
{'FragType HE_SHELL' + chr(10) if big and explosive else ''}Fire 0

// Particles
FlakParticles {2 if big and explosive else 0}
SmokeTrail False

// Sounds
HitSound bullet
HitSoundEnable true
EntityHitSoundEnable true
""")


def bombs(table):
    for short, file, english, german, description, icon, model, mass, tnt, size, damage in table:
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


def finish():
    read_icons()
    item_models()
    languages()
