package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.api.driveables.DriveableKind;
import com.flansmodultimate.api.driveables.IDriveableType;
import com.flansmodultimate.api.entity.IBotType;
import com.flansmodultimate.api.parts.PartArmor;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.armor.*;
import com.flansmodultimate.common.driveables.collision.*;
import com.flansmodultimate.common.driveables.damage.DeathBlast;
import com.flansmodultimate.common.driveables.damage.DriveableExplosion;
import com.flansmodultimate.common.driveables.damage.PartDamageKind;
import com.flansmodultimate.common.driveables.optics.VehicleOptics;
import com.flansmodultimate.common.driveables.optics.VehicleOpticsReader;
import com.flansmodultimate.common.driveables.physics.*;
import com.flansmodultimate.common.driveables.radar.RadarRules;
import com.flansmodultimate.common.driveables.weapons.PilotGun;
import com.flansmodultimate.common.driveables.weapons.ShootPoint;
import com.flansmodultimate.common.guns.*;
import com.flansmodultimate.common.paintjob.Paintjob;
import com.flansmodultimate.common.recipe.RecipeIngredient;
import com.flansmodultimate.common.recipe.RecipeParser;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import lombok.*;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.flansmodultimate.util.TypeReaderUtils.*;

/** Shared content definition for planes, vehicles and mechas. */
@Getter
@NoArgsConstructor
public class DriveableType extends PaintableType implements IDriveableType, IAmmoGroupUser, IAmmoOverrideUser
{
    private static final String COULD_NOT_PARSE = "Could not parse ";
    private static final String MATERIAL_PLANT = "plant";
    private static final String SETUP_CREWED_PART = "SetupCrewedPart";
    /** A misspelling some packs use. */
    private static final String SETUP_CREWED_PART_TYPO = "SetuCrewedpPart";

    /** {@code VehicleGunReloadTick} value meaning that no chambering sound is timed. */
    public static final int RELOAD_SOUND_TICK_UNSET = 15_214_541;
    protected VehicleOptics optics = new VehicleOptics();
    /** Negative means inherit the server config; zero explicitly disables melee protection. */
    protected float meleeDamageThreshold = -1F;
    /** Legacy default rate applied when a weapon bank states neither a rate nor a delay. */
    private static final float DEFAULT_ROUNDS_PER_MIN = 60F;
    private static final float DEFAULT_WHEEL_GROUND_CLEARANCE = 0.375F;
    private static final float MAX_REPAIR_RANGE = 32F;
    private static final float MAX_SUPPLY_RANGE = 32F;
    /** No driveable rests this far below its origin, in blocks: a deeper measurement is not a resting height. */
    private static final float MAX_MEASURED_CONTACT_DEPTH = 8F;
    /** How far, in blocks, a {@code cannonRecoil} punch reaches, as in the Labjac fork. */
    public static final double CANNON_RECOIL_RANGE = 10D;
    /** The deepest field-of-view punch a single shot may ask for; the fork lowered anything higher. */
    private static final int MAX_SCREEN_SHAKE = 599;
    /** Key of the default attachments that belong to no paintjob. */
    private static final int EVERY_PAINTJOB = -1;
    /** The Labjac fork's default {@code explosionPush}, against which an authored value scales the push. */
    private static final float LABJAC_DEFAULT_EXPLOSION_PUSH = 0.25F;

    protected final Map<EnumDriveablePart, CollisionBox> health = new EnumMap<>(EnumDriveablePart.class);
    /** Runtime baseline kept separately from authored HP weights and shoot-point overrides. */
    private Map<EnumDriveablePart, CollisionBox> debugHitboxBaseline;
    @Getter
    private long debugHitboxRevision;

    public void setDebugHitboxes(Map<EnumDriveablePart, CollisionBox> boxes)
    {
        if (debugHitboxBaseline == null)
            debugHitboxBaseline = new EnumMap<>(health);
        health.clear();
        health.putAll(boxes);
        debugHitboxRevision++;
    }

    public void resetDebugHitboxes()
    {
        if (debugHitboxBaseline == null)
            return;
        health.clear();
        health.putAll(debugHitboxBaseline);
        debugHitboxBaseline = null;
        debugHitboxRevision++;
    }

    /** Inverse of SetupPart parsing, including plane facing. */
    public float[] debugHitboxPixels(CollisionBox runtime)
    {
        CollisionBox box = this instanceof PlaneType ? applyPlaneModelFacing(runtime) : runtime;
        return new float[]{-(box.getZ() + box.getDepth()) * 16F, box.getY() * 16F, box.getX() * 16F, box.getDepth() * 16F, box.getHeight() * 16F, box.getWidth() * 16F};
    }

    public CollisionBox debugHitboxFromPixels(float hp, float[] geometry, float resistance, float crew)
    {
        CollisionBox box = new CollisionBox(hp, geometry[0], geometry[1], geometry[2], geometry[3], geometry[4], geometry[5], resistance, crew);
        return this instanceof PlaneType ? applyPlaneModelFacing(box) : box;
    }

    /** Original, unscaled definitions retained so repeated finalization is idempotent. */
    private final Map<EnumDriveablePart, CollisionBox> authoredHealth = new EnumMap<>(EnumDriveablePart.class);
    /** Men in each crewed part, whether or not the machine uses them; see {@link #getCrewComplements()}. */
    @Getter(AccessLevel.NONE)
    private final Map<EnumDriveablePart, Integer> crewedParts = new EnumMap<>(EnumDriveablePart.class);
    protected final Map<EnumDriveablePart, DriveableExplosion> partDeathExplosions = new EnumMap<>(EnumDriveablePart.class);
    /** Damage looks a type file gives its parts instead of the defaults their names imply. */
    @Getter(AccessLevel.NONE)
    protected final Map<EnumDriveablePart, PartDamageKind> partDamageKinds = new EnumMap<>(EnumDriveablePart.class);
    protected final Map<EnumDriveablePart, List<RecipeIngredient>> partwiseRecipe = new EnumMap<>(EnumDriveablePart.class);
    protected final List<RecipeIngredient> driveableRecipe = new ArrayList<>();

    protected boolean acceptAllAmmo = false;
    protected final Set<String> ammo = new LinkedHashSet<>();
    /**
     * Ammo groups pulled in with "UseAmmoGroup". Every ammo item declaring "AddToAmmoGroup" with one of these
     * names is accepted by this driveable, exactly as if it had been listed with "AddAmmo".
     */
    protected final Set<String> ammoGroups = new LinkedHashSet<>();
    /** Per-ammunition statistic overrides declared by this driveable. */
    @Getter
    protected AmmoOverrides ammoOverrides = AmmoOverrides.EMPTY;
    /** Ammunition this weapon explicitly refuses; applied after every other ammunition source. */
    @Getter
    protected RemovedAmmo removedAmmo = RemovedAmmo.EMPTY;
    private final AtomicReference<ResolvedAmmoCache> resolvedAmmoCache = new AtomicReference<>();

    private record ResolvedAmmoCache(int groupRevision, List<BulletType> types)
    {}

    protected boolean harvestBlocks;
    protected final Set<String> materialsHarvested = new LinkedHashSet<>();
    protected boolean collectHarvest;
    protected boolean dropHarvest;
    protected Vector3f harvestBoxSize = new Vector3f();
    protected Vector3f harvestBoxPos = new Vector3f();
    protected int reloadSoundTick = RELOAD_SOUND_TICK_UNSET;
    protected float fallDamageFactor = 1F;
    protected int engineStartTime;
    /** Optional engine shortname/item ID that overrides global automatic engine selection. */
    protected String engine = StringUtils.EMPTY;
    /** Short name of the only engine this driveable is crafted with, or empty for any that fits. */
    protected String requiredEngine = StringUtils.EMPTY;
    /** Whether shots get the share of the vehicle's speed that points along their barrel. Bombs always fall with all of it. */
    protected boolean shotsInheritSpeed;

    protected EnumWeaponType primary = EnumWeaponType.NONE;
    protected EnumWeaponType secondary = EnumWeaponType.NONE;
    /** Opt-in for the built-in three-frame flash on every fired gun or shell muzzle. */
    protected boolean defaultMuzzleFlash;
    protected boolean shellMuzzleFlash;
    /** Per-bank opt-outs from the default flash, e.g. for a coaxial cannon that should only emit its shoot particles. */
    protected boolean muzzleFlashPrimary = true;
    protected boolean muzzleFlashSecondary = true;
    protected boolean alternatePrimary;
    protected boolean alternateSecondary;
    protected float shootDelayPrimary = -1F;
    protected float shootDelaySecondary = -1F;
    /** Labjac {@code LaunchDelay} keys: ticks between pulling a bank's trigger, when its shot sound starts, and the round leaving. */
    protected int launchDelayPrimary;
    protected int launchDelaySecondary;
    /** Labjac {@code planeCoaxPrimary} / {@code planeCoaxSecondary}: the bank fires where the pilot looks. */
    protected boolean pilotAimedPrimary;
    protected boolean pilotAimedSecondary;
    /**
     * When true, a weapon bank whose shoot points mount a gun ignores its own
     * ShootDelay/BulletSpeed/BulletSpread/damage-multiplier fields and reads them
     * directly from the GunType referenced by that mount instead. This applies to
     * both banks, so a fighter firing wing machine guns as its primary weapon and
     * cannons as its secondary takes each bank's numbers from the mounted gun.
     */
    protected boolean readWeaponsFromGunTypes;
    /** Each mounted gun of a bank fires at its own rate, with its own sound and its own belt, instead of all in step with the first one. */
    protected boolean gunsFireIndependently;
    protected float damageMultiplierPrimary = 1F;
    protected float damageMultiplierSecondary = 1F;
    protected EnumFireMode modePrimary = EnumFireMode.FULLAUTO;
    protected EnumFireMode modeSecondary = EnumFireMode.FULLAUTO;
    protected String shootSoundPrimary = StringUtils.EMPTY;
    protected String shootSoundSecondary = StringUtils.EMPTY;
    protected String distantShootSoundPrimary = StringUtils.EMPTY;
    protected String distantShootSoundSecondary = StringUtils.EMPTY;
    protected int distantSoundRange = 200;
    /** Zero disables weapon overheating for legacy packs that do not opt in. */
    protected int overheatLimit;
    protected int overheatPenalty = 75;
    protected int coolingBonus = 1;
    protected String overheatSound = StringUtils.EMPTY;
    /** Legacy generic and weapon-type sounds used when a bank has no explicit modern sound. */
    protected String shootSound = StringUtils.EMPTY;
    protected String shellSound = StringUtils.EMPTY;
    protected String bombSound = StringUtils.EMPTY;
    protected String shootReloadSound = StringUtils.EMPTY;
    protected final List<ShootPoint> shootPointsPrimary = new ArrayList<>();
    protected final List<ShootPoint> shootPointsSecondary = new ArrayList<>();
    protected final List<PilotGun> pilotGuns = new ArrayList<>();
    /** The attachments that bring a gun of {@link #pilotGuns}, by the index of the gun; guns of the driveable itself are not in it. */
    private final Map<Integer, String> attachmentGuns = new HashMap<>();
    /**
     * Authored weapon geometry set aside while the shoot-point debug command has
     * overrides installed, so {@code reset} can put the type back the way its file
     * describes it without re-reading the file. Empty until the first override.
     */
    @Getter(AccessLevel.NONE)
    private final Map<Boolean, List<ShootPoint>> authoredShootPoints = new HashMap<>();
    @Getter(AccessLevel.NONE)
    private final Map<Integer, Vector3f> authoredGunOrigins = new HashMap<>();
    protected int reloadTimePrimary;
    protected int reloadTimeSecondary;
    /** Shared {@code ReloadTime}, counted into both banks' reload time the way the bank keys are. */
    protected int reloadTimeShared;
    /**
     * Whether the pack stated a rate of fire for this bank at all. A bank that
     * states none falls back to {@link #DEFAULT_ROUNDS_PER_MIN}, and for a bank
     * firing mounted guns that fallback must not outrank the gun's own cadence.
     */
    protected boolean shootDelayDeclaredPrimary;
    protected boolean shootDelayDeclaredSecondary;
    /** The longest delay any of this bank's timing keys states, in ticks; see {@link #reloadTime(boolean)}. */
    protected float longestDeclaredDelayPrimary;
    protected float longestDeclaredDelaySecondary;
    /**
     * Rounds this bank puts out between full reloads, when that is fewer than the
     * loaded ammunition carries. A Panzer II feeding its 2 cm gun from ten-round
     * magazines states {@code ReloadRoundsPrimary 10} whatever the ammunition item
     * holds. Zero leaves the ammunition item's own round count in charge.
     */
    protected int reloadRoundsPrimary;
    protected int reloadRoundsSecondary;
    protected String reloadSoundPrimary = StringUtils.EMPTY;
    protected String reloadSoundSecondary = StringUtils.EMPTY;
    /** Shared {@code ReloadSound}, used by a bank that names none of its own. */
    protected String reloadSoundShared = StringUtils.EMPTY;
    protected int placeTimePrimary = 5;
    protected int placeTimeSecondary = 5;
    protected String placeSoundPrimary = StringUtils.EMPTY;
    protected String placeSoundSecondary = StringUtils.EMPTY;

    protected int numPassengers;
    protected final List<SeatInfo> seats = new ArrayList<>();
    protected int numPassengerGunners;
    protected float vehicleGunModelScale = 1F;
    protected boolean filterAmmunition;
    protected boolean worksUnderWater;

    public record ShootParticle(String name, float x, float y, float z, float forward, float up)
    {
        public ShootParticle
        {
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z) || !Float.isFinite(forward) || !Float.isFinite(up))
                throw new IllegalArgumentException("Non-finite shooting particle");
        }

        public ShootParticle(String name, float x, float y, float z)
        {
            this(name, x, y, z, 0F, 0F);
        }
    }
    protected final List<ShootParticle> shootParticlesPrimary = new ArrayList<>();
    protected final List<ShootParticle> shootParticlesSecondary = new ArrayList<>();
    private final Map<Integer, List<ShootParticle>> shootParticlesPassenger = new HashMap<>();

    protected int numCargoSlots;
    protected int numBombSlots;
    protected int numMissileSlots;
    protected int fuelTankSize = 100;
    /** Whether fuel in its inventory goes into the tank. Otherwise an addon has to fill it, such as from a block aboard. */
    protected boolean refuelFromInventory = true;
    protected float yOffset = 10F / 16F;
    protected float cameraDistance = 5F;
    protected final List<ParticleEmitter> emitters = new ArrayList<>();
    /** Exhaust drawn only while an afterburner is lit. */
    protected final List<ParticleEmitter> afterburnEmitters = new ArrayList<>();
    protected boolean emittersRequireOccupant = true;

    protected float maxThrottle = 1F;
    protected float maxNegativeThrottle;
    protected float clutchBrake;
    protected Vector3f turretOrigin = new Vector3f();
    protected Vector3f turretOriginOffset = new Vector3f();
    protected final List<DriveablePosition> wheelPositions = new ArrayList<>();
    protected float wheelSpringStrength = 0.5F;
    protected float wheelStepHeight = 1F;
    /**
     * Vertical gap, in blocks, between the wheel anchors and the bottom of the
     * geometry that actually meets the ground, or NaN when the type declares no
     * wheel or track collision box to derive it from.
     *
     * <p>
     * WheelPosition is only an anchor, and packs do not agree on where it
     * sits: the official content puts it on the contact plane, while others put
     * it an axle height above. The collision boxes of the wheel and track parts
     * do describe the geometry that touches the ground, so the gap between the
     * lowest of those and the lowest anchor is the clearance the suspension has
     * to keep for the rendered model to rest on the surface.
     * </p>
     */
    protected float wheelContactClearance = Float.NaN;
    /**
     * How far below the origin the model draws the parts this driveable rests on, in model
     * pixels, or {@link Float#NaN} until a measurement arrives. Unlike anything a definition
     * states, it follows the model itself, so a scaled or oversized model rests on its own
     * geometry instead of at a height the definition only implies.
     */
    protected float measuredModelDepth = Float.NaN;
    protected boolean canRoll = true;
    protected final List<DriveablePosition> collisionPoints = new ArrayList<>();
    protected float drag = 1F;

    protected boolean floatOnWater;
    protected boolean placeableOnLand = true;
    protected boolean placeableOnWater;
    protected boolean placeableOnSponge;
    protected boolean placeableOnPumpkin;
    protected float buoyancy = 0.0165F;
    /** Opt-in Labjac naval compartment damage, listing and sinking rules. */
    protected boolean epicShip;
    /** Whether an {@link #epicShip} heels to the side it takes on water before that side is lost. */
    protected boolean floodingList;
    /** Whether the rudder stays where it was when the steering gear is destroyed, instead of the ship losing its way. */
    protected boolean rudderJams;
    /** The parts that hold the ammunition and blow the whole machine up with it; empty leaves it behind hull and turret. */
    protected final Set<EnumDriveablePart> magazineParts = EnumSet.noneOf(EnumDriveablePart.class);
    /** Labjac {@code mobileInfantry}: the crew numbers of this machine are the soldiers it carries, not its own crew. */
    protected boolean mobileInfantry;
    /** Labjac {@code damageVsCrew}: men of a ship's crew that fall per point of damage, in the hit points the pack gives its parts. */
    protected float damageVsCrew = 0.5F;
    /** Labjac {@code crewEngine}: the crew rows, so the throttle reaches no further than the share of it that is left. */
    protected boolean crewEngine;
    protected boolean canRepair = true;
    protected int repairTime = 200;
    protected int shipRepairTime = 800;
    /** How far from its collision box a recovery vehicle repairs others while its own repair session runs, in blocks; 0 for none */
    protected float repairRange;
    /** How far from it a supply vehicle hands out the ammunition and fuel in its cargo, in blocks; 0 for anything else. */
    protected float supplyRange;
    protected float floatOffset;
    protected float bulletDetectionRadius = -1F;
    /**
     * Largest detection radius of any loaded type; only grows, so it stays a safe bound across reloads.
     * -- GETTER --
     * Returns the maximum combined health represented by this driveable's parts.
     * <p>
     * Normalized health has an authoritative total before its per-part values
     * are rounded to floats. Legacy driveables instead define their total as the
     * sum of the authored health of every part.
     * </p>
     * How far any driveable's hull can reach from its centre, for bounding bullet searches. Large hulls are left out, as they
     * would widen every search; {@link com.flansmodultimate.common.driveables.collision.DriveableSearch} finds them separately.
     */
    @Getter
    private static volatile float maxBulletDetectionRadius = 8F;
    /** A hull that reaches further than this from its centre, in blocks, is large; see {@link #isLargeHull}. */
    private static final float LARGE_HULL_REACH = 64F;
    /**
     * Distance in blocks from the centre to the farthest corner of a part box.
     * -- GETTER --
     * How far the hull reaches from its centre, in blocks.
     */
    @Getter
    protected float hullReach;
    protected int animFrames = 2;

    protected int startSoundRange = -1;
    protected String startSound = StringUtils.EMPTY;
    protected int startSoundLength;
    protected String startEngineSound = StringUtils.EMPTY;
    protected int startEngineSoundLength = 20;
    protected int engineSoundRange = -1;
    protected String engineSound = StringUtils.EMPTY;
    protected int engineSoundLength;
    protected float engineSoundPitchRange = Float.NaN;
    protected float engineSoundPitchBase = Float.NaN;
    protected float engineSoundPitchAt50 = Float.NaN;
    protected float engineSoundPitchAt100 = Float.NaN;
    protected int backSoundRange = -1;
    protected String exitSound = StringUtils.EMPTY;
    protected int exitSoundLength = 50;
    protected String idleSound = StringUtils.EMPTY;
    protected int idleSoundLength = 50;
    protected String backSound = StringUtils.EMPTY;
    protected int backSoundLength;

    protected boolean collisionDamageEnable;
    protected float collisionDamageThrottle;
    protected float collisionDamageTimes;
    protected boolean canMountEntity;
    /** Labjac {@code hijackablePilot}: the driver can be punched out of the seat too, not only the passengers. */
    protected boolean hijackablePilot;
    protected float bulletSpread;
    protected float bulletSpeed = 3F;
    protected boolean rangingGun;

    protected boolean explosionWhenDestroyed;
    protected float deathFireRadius;
    protected float deathExplosionRadius = 4F;
    protected float deathExplosionPower = 1F;
    protected boolean deathExplosionBreaksBlocks;
    protected float deathExplosionDamageVsLiving = 1F;
    protected float deathExplosionDamageVsPlayer = 1F;
    protected float deathExplosionDamageVsPlane = 1F;
    protected float deathExplosionDamageVsVehicle = 1F;
    /** Whether a destroyed machine with ammunition aboard cooks off; off for machines that carry none worth showing. */
    protected boolean cookOff = true;
    /** Whether hits set the ammunition aboard off and it decides the blast of the machine's death, or null to follow the server and {@code CookOff}. */
    @Nullable
    protected Boolean ammoDetonation;
    /** Chance that a cook-off throws the turret off, or negative for the default. */
    protected float turretTossChance = -1F;
    /** Whether the machine leaves no wreck when destroyed, whatever the server allows. */
    protected boolean noWreck;
    /** Labjac {@code WreckLifetime}: ticks the wreck lasts, within the server's wreck lifetime; 0 keeps the server's. */
    protected int wreckLifetime;
    /** Labjac {@code WreckSmoke}: false leaves a wreck that neither burns nor smokes. */
    protected boolean wreckSmoke = true;
    /** Labjac {@code Death}, {@code bigDeath} and {@code nuclearDeath}: the blasts played when the machine is destroyed. */
    protected Set<DeathBlast> deathBlasts = EnumSet.noneOf(DeathBlast.class);
    /** Multiplier on the explosive damage the machine's parts take. */
    protected float explosionResistance = 1F;
    /**
     * Multiplier on how hard blasts shove the driveable, from the Labjac fork's {@code explosionPush}: the authored value
     * against the fork's default of 0.25, so 0.5 pushes twice as hard. 1 when not authored.
     */
    protected float explosionPushFactor = 1F;
    /**
     * Carries a search radar (Labjac {@code hasRadar}, {@code hasPlaneRadar}) that the driver switches between active and
     * passive. While active it emits, and anti-radiation rounds can home on it.
     */
    protected boolean radar;
    /** The radar is an aircraft's ({@code hasPlaneRadar}), which works from a greater height up than a ground set. */
    protected boolean planeRadar;
    /** Labjac {@code radarRange}: how far the radar sees, in blocks. */
    protected float radarRange = RadarRules.DEFAULT_RANGE;
    /** Labjac {@code radarRefreshDelay}: ticks between two sweeps of the radar. */
    protected int radarRefreshDelay = RadarRules.DEFAULT_REFRESH_DELAY;
    /** Labjac {@code radarVisible}: whether radars see this driveable; false for a stealth design. */
    protected boolean radarVisible = true;
    /** Labjac {@code hasMagicArtilleryMode}: the crew can switch to a camera that follows the shells, missiles and bombs they fire. */
    protected boolean magicArtilleryMode;
    /** Labjac {@code primaryRecoilStrength}: degrees the hull rocks back when the main gun fires; 0 for none. */
    protected float primaryRecoilStrength;
    /** Labjac {@code artilleryCalculator}, {@code walterCalculator} or {@code walterMortar}: the driver sees the gun's elevation and range. */
    protected boolean artilleryCalculator;
    /** Labjac {@code loudCannon} (1) and {@code earRape} (2): how many times over the driver's guns are heard further. */
    protected int loudCannonLevel;
    /** Labjac {@code weightLimit}: the heaviest aircraft, in kilograms, that can land on this machine's aircraft spots. */
    protected int weightLimit = CarrierDocking.DEFAULT_WEIGHT_LIMIT;
    /** {@code VehicleWeightLimit}: the heaviest ground vehicle, in kilograms, that its clamps and bays take. */
    protected int vehicleWeightLimit = VehicleClamps.DEFAULT_WEIGHT_LIMIT;
    /** {@code VehicleBaySize}: length, height and width, in blocks, of what goes into one of its bays; null for no limit. */
    @Nullable
    protected Vec3 vehicleBaySize;
    /** {@code ClampPoint}: where an aircraft's clamp holds this vehicle, as its part boxes count; null for the middle of the core's top. */
    @Nullable
    protected Vec3 clampPoint;
    /** {@code TowHook}: where this vehicle pulls others, in the coordinates of its wheels; null for none. */
    @Nullable
    protected Vec3 towHook;
    /** {@code TowCapacity}: the heaviest trailer in kilograms; 0 for no limit. */
    protected float towCapacityKg;
    /** {@code TowEye}: where others pull this vehicle; null when it is not towed. */
    @Nullable
    protected Vec3 towEye;
    /** {@code TowLift}: blocks by which its trailer lifts it off the ground while it is towed, given in model pixels. */
    protected float towLift;
    /** {@code TowDeployTime}: ticks until its weapons fire after it was unhitched, given in seconds. */
    protected int towDeployTicks = 60;
    /** Labjac {@code centralControl}: the driver aims and fires the guns of seats nobody sits in, and can lock the passenger seats. */
    protected boolean centralControl;
    /** Labjac {@code canStab}: energy blades and thrown spears ({@code SwordEnergy}) strike this machine instead of passing through it to its crew. */
    protected boolean canStab;
    /** {@code ClosedCrew}: the crew sits behind closed hatches, safe from the air, cold, heat and rain of other planets. */
    protected boolean closedCrew;
    /** Labjac {@code needsThrottle}: the primary weapon is a ram, which strikes only above 70 % throttle and throws the machine back. */
    protected boolean needsThrottle;
    /** Labjac {@code troopCapacity}: soldiers the troop hold carries, each in a hidden hold seat after the authored seats. */
    protected int troopCapacity;
    /** Labjac {@code troopType}: short name of the bot type the hold comes full of; blank for an empty hold. */
    protected String troopType = StringUtils.EMPTY;
    /** Labjac {@code DeploymentPoint}: where troops get in and out, in blocks in the model frame. */
    protected Vector3f deploymentPoint = new Vector3f();
    protected String deployTroopSound = StringUtils.EMPTY;
    protected String remountTroopSound = StringUtils.EMPTY;
    /** Index of the first troop hold seat, or the seat count when there is no hold. */
    protected int firstTroopHoldSeat;
    /** Labjac {@code evilGolem}: a crewless AI machine that fights everyone but its own kind. */
    protected boolean evilGolem;
    /** Labjac {@code evilRange}: how far, in blocks, an evil machine looks for targets. */
    protected int evilRange = TroopHold.DEFAULT_EVIL_RANGE;
    /** Labjac {@code evilGravity}: extra degrees of elevation an evil machine allows for drop at 230 blocks. */
    protected int evilGravity;

    protected String lockedOnSound = StringUtils.EMPTY;
    protected int soundTime;
    protected int canLockOnAngle = 10;
    protected int lockOnSoundTime = 60;
    protected String lockOnSound = StringUtils.EMPTY;
    protected int maxRangeLockOn = 500;
    protected int lockedOnSoundRange = -1;
    public String lockingOnSound = StringUtils.EMPTY;

    public float getStartSoundRange()
    {
        return ModCommonConfig.packSoundRange(startSoundRange, configEngineSoundRange());
    }

    public float getEngineSoundRange()
    {
        return ModCommonConfig.packSoundRange(engineSoundRange, configEngineSoundRange());
    }

    public float getBackSoundRange()
    {
        return ModCommonConfig.packSoundRange(backSoundRange, configEngineSoundRange());
    }

    /** Aircraft are heard further than ground vehicles, so they can be heard coming; a plane-type ship sounds like a vehicle. */
    protected float configEngineSoundRange()
    {
        return this instanceof PlaneType && !isShip() ? ModCommonConfig.get().planeSoundRange() : ModCommonConfig.get().vehicleSoundRange();
    }

    public float getLockedOnSoundRange()
    {
        return ModCommonConfig.packSoundRange(lockedOnSoundRange, ModCommonConfig.get().vehicleLockedOnSoundRange());
    }

    protected boolean lockOnToPlanes;
    protected boolean lockOnToVehicles;
    protected boolean lockOnToMechas;
    protected boolean lockOnToPlayers;
    protected boolean lockOnToLivings;

    protected boolean hasFlare;
    protected int flareDelay = 200;
    protected String flareSound = StringUtils.EMPTY;
    protected int timeFlareUsing = 1;
    protected float recoilTime = 5F;

    /** A camera kick sent to the players near a firing driveable, as {@code FancyScreenShake} describes it. */
    public record ScreenShake(float intensity, float durationSeconds)
    {}
    /** Opt-in for the camera kick a firing main gun or coaxial gun sends to nearby players. */
    protected boolean fancyScreenShake;
    /** Whether the secondary gun bank, the coaxial machine gun, also kicks the camera. */
    protected boolean coaxRecoil;
    protected float fancyScreenShakePrimaryIntensity = 1F;
    protected float fancyScreenShakePrimaryDuration = 0.18F;
    protected float fancyScreenShakeCoaxIntensity = 0.25F;
    protected float fancyScreenShakeCoaxDuration = 0.08F;
    /** How far from the driveable, in blocks, players feel the kick. */
    protected float fancyScreenShakeRange = 10F;
    /**
     * Labjac simple screen shake, the field-of-view punch of the infantry guns: {@code cannonRecoil} gives it to those within
     * {@link #CANNON_RECOIL_RANGE} of a main gun shot unless the fancy kick replaces it, and {@code PrimaryScreenShake} /
     * {@code SecondaryScreenShake}, which default to {@code cannonRecoil} / {@code cannonRecoilCoax}, to all who hear the bank fire.
     */
    protected int cannonRecoil;
    protected int primaryScreenShake;
    protected int secondaryScreenShake;
    protected boolean fixedPrimaryFire;
    protected Vector3f primaryFireAngle = new Vector3f();
    protected boolean fixedSecondaryFire;
    protected Vector3f secondaryFireAngle = new Vector3f();
    protected boolean setPlayerInvisible;
    protected boolean setPlayerInvisibleOnDoorOpen;
    protected boolean setPlayerInvisibleOnDoorClose;
    protected float maxThrottleInWater = 0.5F;
    protected int maxDepth = 3;
    protected final List<Vector3f> leftTrackPoints = new ArrayList<>();
    protected final List<Vector3f> rightTrackPoints = new ArrayList<>();
    protected float trackLinkLength;
    protected boolean it1;
    protected final List<CollisionMesh> collisionMeshes = new ArrayList<>();
    protected boolean fancyCollision;
    private final AtomicReference<DriveableCollisionProfile> collisionProfile = new AtomicReference<>();

    /**
     * Optional real-world source data exactly as authored, in real-world units.
     * Empty for every definition that declares no {@code Real*} key, which is what
     * keeps such definitions on the legacy physics path.
     */
    protected RealWorldVehicleSpec realWorldSpec = RealWorldVehicleSpec.EMPTY;
    /**
     * The legacy {@code Mass} key converted to kilograms with
     * {@link #legacyMassKilogramsPerUnit()}, or null when the definition does not
     * declare it. Only a fallback for the impulse mass, and a discouraged one; the
     * legacy propulsion fields of the subclasses keep their own reading.
     */
    @Nullable
    protected Float authoredMassKg;
    /**
     * Minecraft-scaled physics resolved from {@link #realWorldSpec}, existing
     * geometry and the legacy fields. Never null: runtime code branches on
     * {@link ResolvedVehiclePhysics#mode()} instead of null-checking.
     */
    protected ResolvedVehiclePhysics resolvedPhysics = ResolvedVehiclePhysics.legacy(EnumVehicleCategory.OTHER, EnumDriveType.RWD);

    /** Optional authored armour. Missing entries remain distinct from explicit zero plates. */
    protected VehicleArmorSpec armorSpec = VehicleArmorSpec.EMPTY;
    /** Where {@link VehicleAttachmentType attachments} go, with how many of them fit there. */
    @Getter(AccessLevel.NONE)
    private Map<String, Integer> attachmentPoints = Map.of();
    /** What a new vehicle carries, by the paintjob it belongs to or {@link #EVERY_PAINTJOB}. */
    @Getter(AccessLevel.NONE)
    private Map<Integer, List<String>> defaultAttachmentNames = Map.of();
    @Getter(AccessLevel.NONE)
    private final Map<Integer, List<VehicleAttachmentType>> defaultAttachments = new ConcurrentHashMap<>();
    /** Immutable definition-time armour table used by projectile and explosion hits. */
    protected ResolvedVehicleArmor resolvedArmor = VehicleArmorResolver.resolve(VehicleArmorSpec.EMPTY, List.of());
    /** The deflector shield on its hull, or null without one */
    @Nullable
    protected HullDeflectorType hullDeflector;
    /** Explicit opt-in; false preserves authored HP exactly. */
    protected boolean useRealisticVehicleHealth;
    /** Final normalized or legacy health allocation exposed to UI/debug consumers. */
    protected VehicleHealthScaler.Result resolvedHealth = VehicleHealthScaler.resolve(false, null, Map.of(), ModCommonConfig.DEFAULT_REALISTIC_VEHICLE_HEALTH_SCALE);

    /** @return the units of hyperdrive fuel its hyperdrive holds, or 0 without one */
    public int getHyperdriveTankSize()
    {
        return 0;
    }

    @Override
    protected void read(TypeFile file)
    {
        meleeDamageThreshold = readValue("MeleeDamageThreshold", meleeDamageThreshold, file);
        if (!Float.isFinite(meleeDamageThreshold) || meleeDamageThreshold < 0F)
            meleeDamageThreshold = -1F;
        super.read(file);
        engine = readValue("Engine", engine, file).trim();
        requiredEngine = readValue("RequiredEngine", requiredEngine, file).trim();
        shotsInheritSpeed = readValue("ShotsInheritSpeed", shotsInheritSpeed, file);
        readSeats(file);
        readTroopHold(file);
        optics = VehicleOpticsReader.read(file, seats, warning -> logError(warning, file), issue -> logRecoverable(issue, file));
        readWheels(file);
        readPartsAndRecipes(file);
        readWeapons(file);
        readMovement(file);
        readSounds(file);
        readCollisionMeshes(file);
        readParticles(file);
        readRealWorldSpec(file);
        readArmorAndHealthSpec(file);
        hullDeflector = HullDeflectorType.read(file);
        readAttachments(file);
        // After the armour, which decides where the key is absent.
        closedCrew = readValue("ClosedCrew", isClosedByDefault(), file);
        finishDerivedValues();
    }

    /**
     * Reads the optional real-world keys. This touches no key that already
     * existed, so legacy parsing is unchanged, and a malformed optional value is
     * reported and dropped rather than aborting the content pack load.
     */
    private void readRealWorldSpec(TypeFile file)
    {
        RealWorldSpecReader.Result result = RealWorldSpecReader.read(file, readsLabjacWingKeys(file));
        realWorldSpec = result.spec();
        for (String warning : result.warnings())
            logError(warning, file);
        authoredMassKg = file.hasConfigLine("Mass") ? readValue("Mass", 0F, file) * legacyMassKilogramsPerUnit() : null;
    }

    /** What {@code ClosedCrew} is for a definition that does not say. Asked once armour and service dates are read. */
    protected boolean isClosedByDefault()
    {
        return ClosedCrew.byArmor(armorSpec);
    }

    private void readArmorAndHealthSpec(TypeFile file)
    {
        VehicleArmorSpecReader.Result armorResult = VehicleArmorSpecReader.read(file);
        armorSpec = armorResult.spec();
        for (String warning : armorResult.warnings())
            logError(warning, file);

        useRealisticVehicleHealth = readValue("UseRealisticVehicleHealth", false, file);
        if (useRealisticVehicleHealth && realWorldSpec.massKg() == null)
            logError("UseRealisticVehicleHealth requires a valid RealMassKg; authored hitbox health will be retained", file);
        // Missing per-part health is no longer fatal: the scaler falls back to hitbox volume
    }

    private void readSeats(TypeFile file)
    {
        List<String[]> passengerLines = readValuesInLines("Passenger", file).orElse(List.of());
        int largestId = passengerLines.stream().filter(values -> values != null && values.length > 0).mapToInt(values -> parseInt(values[0], 0, "Passenger id", file)).max().orElse(0);
        int requestedPassengers = Math.max(0, readValue("NumPassengers", passengerLines.size(), file));
        requestedPassengers = Math.max(0, readValue("Passengers", requestedPassengers, file));
        numPassengers = Math.max(requestedPassengers, largestId);

        for (int i = 0; i <= numPassengers; i++)
            seats.add(null);

        for (String[] values : passengerLines)
        {
            if (values == null || values.length < 5)
            {
                logError("Passenger requires: id x y z part [minYaw maxYaw minPitch maxPitch [gunType gunName]]", file);
                continue;
            }
            try
            {
                int id = Integer.parseInt(values[0]);
                if (id <= 0 || id >= seats.size())
                {
                    logError("Passenger id " + id + " is outside 1.." + numPassengers, file);
                    continue;
                }
                float minYaw = values.length > 5 ? Float.parseFloat(values[5]) : -360F;
                float maxYaw = values.length > 6 ? Float.parseFloat(values[6]) : 360F;
                float minPitch = values.length > 7 ? Float.parseFloat(values[7]) : -89F;
                float maxPitch = values.length > 8 ? Float.parseFloat(values[8]) : 89F;
                String gunType = values.length > 9 ? values[9] : StringUtils.EMPTY;
                String gunName = values.length > 10 ? values[10] : StringUtils.EMPTY;
                SeatInfo seat = new SeatInfo(id, modelVector(values, 1), EnumDriveablePart.getPart(values[4]), false, minYaw, maxYaw, minPitch, maxPitch, gunType, gunName, contentPack);
                if (StringUtils.isNotBlank(gunType))
                {
                    seat.setGunnerID(numPassengerGunners++);
                    driveableRecipe.add(RecipeIngredient.parse(gunType, 1, contentPack));
                }
                seats.set(id, seat);
            }
            catch (RuntimeException ex)
            {
                logError("Could not parse Passenger definition", file, ex);
            }
        }

        String driverPartName = readValue("DriverPart", "core", file);
        String driverGun = readValue("DriverGun", readValue("PilotGun", StringUtils.EMPTY, file), file);
        List<String[]> drivers = new ArrayList<>();
        drivers.addAll(readValuesInLines("Driver", file).orElse(List.of()));
        drivers.addAll(readValuesInLines("Pilot", file).orElse(List.of()));
        SeatInfo driver;
        if (drivers.isEmpty() || drivers.get(0) == null || drivers.get(0).length < 3)
        {
            logError("No valid Driver or Pilot definition; using model origin", file);
            driver = new SeatInfo(0, new Vector3f(), EnumDriveablePart.getPart(driverPartName), true, -360F, 360F, -89F, 89F, null, driverGun, contentPack);
        }
        else
        {
            String[] values = drivers.get(0);
            try
            {
                float minYaw = values.length > 3 ? Float.parseFloat(values[3]) : -360F;
                float maxYaw = values.length > 4 ? Float.parseFloat(values[4]) : 360F;
                float minPitch = values.length > 5 ? Float.parseFloat(values[5]) : -89F;
                float maxPitch = values.length > 6 ? Float.parseFloat(values[6]) : 89F;
                driver = new SeatInfo(0, modelVector(values, 0), EnumDriveablePart.getPart(driverPartName), true, minYaw, maxYaw, minPitch, maxPitch, null, driverGun, contentPack);
            }
            catch (RuntimeException ex)
            {
                logError("Could not parse Driver/Pilot definition; using model origin", file, ex);
                driver = new SeatInfo(0, new Vector3f(), EnumDriveablePart.CORE, true, -360F, 360F, -89F, 89F, null, driverGun, contentPack);
            }
        }
        seats.set(0, driver);

        driver.setGunOrigin(scaledVector("DriverGunOrigin", driver.getGunOrigin(), file));
        driver.setRotatedOffset(scaledVector("RotatedDriverOffset", driver.getRotatedOffset(), file));
        driver.setAimingSpeed(readVector("DriverAimSpeed", driver.getAimingSpeed(), file));
        driver.setLegacyAiming(readValue("DriverLegacyAiming", driver.isLegacyAiming(), file));
        driver.setYawBeforePitch(readValue("DriverYawBeforePitch", driver.isYawBeforePitch(), file));
        driver.setLatePitch(readValue("DriverLatePitch", driver.isLatePitch(), file));
        driver.setTraverseSounds(readValue("DriverTraverseSounds", driver.isTraverseSounds(), file));

        readSeatVectorLines("RotatedPassengerOffset", file, SeatInfo::setRotatedOffset, true);
        readSeatVectorLines("PassengerTurnAxis", file, SeatInfo::setTurnAxis, true);
        readSeatVectorLines("PassengerAimSpeed", file, SeatInfo::setAimingSpeed, false);
        readSeatVectorLines("GunOrigin", file, SeatInfo::setGunOrigin, true);
        readSeatBooleanLines("invisiblePassenger", file, SeatInfo::setInvisiblePassenger);
        readSeatBooleanLines("SetPassengerInvisible", file, SeatInfo::setInvisiblePassenger);
        hijackablePilot = readValue("hijackablePilot", hijackablePilot, file);
        if (readValue("SetDriverInvincible", false, file))
            driver.setInvincible(true);
        readSeatBooleanLines("invincible", file, SeatInfo::setInvincible);
        readSeatBooleanLines("hasHUD", file, SeatInfo::setHasHud);
        readSeatBooleanLines("AddHeliStabilizerToSeat", file, SeatInfo::setHeliStabilizer);
        readSeatBooleanLines("carrier", file, SeatInfo::setCarrierSpot);
        readSeatBooleanLines("helipad", file, SeatInfo::setHelipad);
        readSeatBooleanLines("hardpoint", file, SeatInfo::setHardpoint);
        readSeatBooleanLines("VehicleClamp", file, SeatInfo::setVehicleClamp);
        readSeatBooleanLines("VehicleBay", file, SeatInfo::setVehicleBay);
        readSeatIntLines("hudColorR", file, (seat, value) -> seat.setHudColor(withChannel(seat.getHudColor(), 16, value)));
        readSeatIntLines("hudColorG", file, (seat, value) -> seat.setHudColor(withChannel(seat.getHudColor(), 8, value)));
        readSeatIntLines("hudColorB", file, (seat, value) -> seat.setHudColor(withChannel(seat.getHudColor(), 0, value)));
        readSeatIntLines("barrels", file, (seat, count) -> seat.setAuthoredBarrels(Math.max(1, Math.min(64, count))));
        readSeatIntLines("SeatGuns", file, (seat, count) -> seat.setAuthoredBarrels(Math.max(1, Math.min(64, count))));
        readSeatBooleanLines("PassengerHasParticles", file, SeatInfo::setPassengerHasParticles);
        readSeatBooleanLines("SharedGun", file, SeatInfo::setSharedGun);
        readSeatBooleanLines("SeparateGunMounts", file, SeatInfo::setSeparateGunMounts);
        readSeatVectorLines("GunBattery", file, SeatInfo::addBatteryMount, true);
        for (String key : List.of("barrelSpread", "SeatGunSpread"))
            forEachLine(key, file, 2, values ->
            {
                SeatInfo seat = getSeat(Integer.parseInt(values[0]));
                float value = Float.parseFloat(values[1]);
                if (seat != null && Float.isFinite(value))
                {
                    seat.setBarrelSpread(value);
                }
            });
        readSeatBooleanLines("PassengerLegacyAiming", file, SeatInfo::setLegacyAiming);
        readSeatBooleanLines("PassengerYawBeforePitch", file, SeatInfo::setYawBeforePitch);
        readSeatBooleanLines("PassengerLatePitch", file, SeatInfo::setLatePitch);
        readSeatBooleanLines("PassengerTraverseSounds", file, SeatInfo::setTraverseSounds);
        readSeatIntLines("PassengerYawSoundLength", file, SeatInfo::setYawSoundLength);
        readSeatIntLines("PassengerPitchSoundLength", file, SeatInfo::setPitchSoundLength);
        readSeatStringLines("PassengerYawSound", file, (seat, sound) -> seat.setYawSound(registerConfiguredSound(sound, file)));
        readSeatStringLines("PassengerPitchSound", file, (seat, sound) -> seat.setPitchSound(registerConfiguredSound(sound, file)));
    }

    private void readWheels(TypeFile file)
    {
        List<String[]> lines = new ArrayList<>();
        lines.addAll(readValuesInLines("Wheel", file).orElse(List.of()));
        lines.addAll(readValuesInLines("WheelPosition", file).orElse(List.of()));
        int maxIndex = lines.stream().filter(v -> v != null && v.length > 0).mapToInt(v -> parseInt(v[0], -1, "wheel index", file)).max().orElse(-1);
        for (int i = 0; i <= maxIndex; i++)
            wheelPositions.add(null);
        for (String[] values : lines)
        {
            if (values == null || values.length < 4)
                continue;
            try
            {
                int index = Integer.parseInt(values[0]);
                if (index < 0)
                    continue;
                while (wheelPositions.size() <= index)
                    wheelPositions.add(null);
                EnumDriveablePart part = values.length > 4 ? EnumDriveablePart.getPart(values[4]) : EnumDriveablePart.CORE_WHEEL;
                wheelPositions.set(index, new DriveablePosition(modelVector(values, 1), part));
            }
            catch (RuntimeException ex)
            {
                logError("Could not parse wheel definition", file, ex);
            }
        }
    }

    private void readPartsAndRecipes(TypeFile file)
    {
        readPartBoxes("SetupPart", file, 0F);
        readPartBoxes("SetupArmoredPart", file, 0F);
        readPartBoxes(SETUP_CREWED_PART, file, 1F);
        readPartBoxes("SetupAnimalPart", file, 1F);
        readPartBoxes("SetupCompositeArmoredPart", file, 0F);
        readPartBoxes(SETUP_CREWED_PART_TYPO, file, 1F);

        forEachLine("PartDeathExplosion", file, 4, values ->
        {
            EnumDriveablePart part = EnumDriveablePart.getPart(values[0]);
            if (part == null)
                return;
            float living = values.length > 4 ? Float.parseFloat(values[4]) : 1F;
            float player = values.length > 5 ? Float.parseFloat(values[5]) : living;
            float plane = values.length > 6 ? Float.parseFloat(values[6]) : 1F;
            float vehicle = values.length > 7 ? Float.parseFloat(values[7]) : plane;
            partDeathExplosions.put(part, new DriveableExplosion(Float.parseFloat(values[1]), Float.parseFloat(values[2]), parseBoolean(values[3]), living, player, plane, vehicle));
        });

        forEachLine("PartDamageEffect", file, 2, values ->
        {
            EnumDriveablePart part = EnumDriveablePart.getPart(values[0]);
            PartDamageKind kind = PartDamageKind.parse(values[1]).orElse(null);
            if (part == null || kind == null)
                logError("PartDamageEffect names an unknown part or damage effect: " + String.join(" ", values), file);
            else
                partDamageKinds.put(part, kind);
        });

        forEachLine("MagazineParts", file, 1, values ->
        {
            for (String value : values)
            {
                EnumDriveablePart part = EnumDriveablePart.getPart(value);
                if (part == null)
                    logError("MagazineParts names an unknown part: " + value, file);
                else
                    magazineParts.add(part);
            }
        });

        readPartRecipes("AddRecipeParts", file);
        readPartRecipes("AddRecipePart", file);
        readPartRecipes("AddRecipieParts", file);
        forEachLine("AddDye", file, 2, values ->
        {
            int amount = Integer.parseInt(values[0]);
            driveableRecipe.add(RecipeIngredient.parse("minecraft:" + normalizeDye(values[1]) + "_dye", amount, contentPack));
        });
    }

    private void addPartRecipe(String[] values, TypeFile file, String context)
    {
        if (values.length > 2 && values[0].equalsIgnoreCase(values[1]))
        {
            logRecoverable("Part name '" + values[0] + "' is repeated in " + context, file);
            addPartRecipe(Arrays.copyOfRange(values, 1, values.length), file, context);
            return;
        }
        EnumDriveablePart part = EnumDriveablePart.getPart(values[0]);
        List<RecipeIngredient> refs;
        if (values.length == 2 && !isInteger(values[1]))
            refs = List.of(RecipeIngredient.parse(values[1], 1, contentPack));
        else
            refs = RecipeParser.parseAmountThenItemReferences(values, 1, contentPack, file, context);
        driveableRecipe.addAll(refs);
        if (part == null)
        {
            logRecoverable("Unknown driveable part in " + context + ": " + values[0] + "; assigning ingredients to core", file);
            part = EnumDriveablePart.CORE;
        }
        partwiseRecipe.computeIfAbsent(part, ignored -> new ArrayList<>()).addAll(refs);
    }

    private void readPartRecipes(String key, TypeFile file)
    {
        for (String[] values : readValuesInLines(key, file).orElse(List.of()))
        {
            if (values.length == 0)
                continue;
            if (values.length == 1)
            {
                EnumDriveablePart part = EnumDriveablePart.getPart(values[0]);
                if (part != null)
                    partwiseRecipe.computeIfAbsent(part, ignored -> new ArrayList<>());
                continue;
            }
            try
            {
                addPartRecipe(values, file, key);
            }
            catch (RuntimeException ex)
            {
                logError(COULD_NOT_PARSE + key, file, ex);
            }
        }
    }

    private void readCrew(TypeFile file)
    {
        mobileInfantry = readValue("mobileInfantry", mobileInfantry, file);
        damageVsCrew = Math.max(0F, readValue("damageVsCrew", damageVsCrew, file));
        crewEngine = readValue("crewEngine", crewEngine, file);
    }

    /**
     * Men in each {@code SetupCrewedPart}, for machines whose crew matters: ships and those driven by their crew. Empty for
     * every other machine.
     */
    public Map<EnumDriveablePart, Integer> getCrewComplements()
    {
        if (mobileInfantry || !epicShip && !crewEngine)
            return Map.of();
        return Collections.unmodifiableMap(crewedParts);
    }

    /** Men that fall while a part loses all its health, counted in authored hit points so scaled health does not change it. */
    public float crewLossOverHealth(EnumDriveablePart part)
    {
        CollisionBox box = authoredHealth.getOrDefault(part, health.get(part));
        return box == null ? 0F : damageVsCrew * box.getHealth();
    }

    private void readPartBoxes(String key, TypeFile file, float defaultCrewMultiplier)
    {
        forEachLine(key, file, 8, values ->
        {
            int start = values[0].equalsIgnoreCase(key) ? 1 : 0;
            if (values.length - start < 8)
            {
                logError(key + " expects part health x y z width height depth [resistance] [crew multiplier]", file);
                return;
            }
            EnumDriveablePart part = EnumDriveablePart.getPart(values[start]);
            if (part == null)
            {
                logError("Unknown driveable part in " + key + ": " + values[start], file);
                return;
            }
            // Composite hitboxes store two armour thicknesses here, read by VehicleArmorSpecReader.
            // They are neither a legacy penetration budget nor a crew damage multiplier.
            boolean composite = key.equals(VehicleArmorSpecReader.SETUP_COMPOSITE_ARMORED_PART);
            float resistance = !composite && values.length > start + 8 ? parseLegacyFloat(values[start + 8]) : 5F;
            float crew = !composite && values.length > start + 9 ? parseLegacyFloat(values[start + 9]) : defaultCrewMultiplier;
            CollisionBox box = readPartBox(values, start, resistance, crew);
            health.put(part, this instanceof PlaneType ? applyPlaneModelFacing(box) : box);
            noteCrew(key, part, crew);
        });
    }

    /** @return the box of the values {@code part health x y z width height depth}, which begin at an index */
    static CollisionBox readPartBox(String[] values, int start, float resistance, float crew)
    {
        return new CollisionBox(parseLegacyFloat(values[start + 1]), parseLegacyFloat(values[start + 2]), parseLegacyFloat(values[start + 3]), parseLegacyFloat(values[start + 4]),
            parseLegacyFloat(values[start + 5]), parseLegacyFloat(values[start + 6]), parseLegacyFloat(values[start + 7]), resistance, crew);
    }

    /**
     * The boxes an attachment adds, in the frame of this vehicle. When this vehicle derives its health from its mass, they derive theirs from the mass of the attachment
     * in the same way. Without that mass their health is scaled like that of the vehicle's own parts. The parts of the vehicle stay as they are in both cases.
     */
    public Map<EnumDriveablePart, CollisionBox> fitAttachmentBoxes(VehicleAttachmentType attachment)
    {
        Map<EnumDriveablePart, CollisionBox> authored = attachment.getParts();
        float scale = 1F;
        if (resolvedHealth.enabled() && attachment.getMassKg() != null)
            authored = VehicleHealthScaler.resolve(true, attachment.getMassKg(), authored, ModCommonConfig.realisticVehicleHealthScale()).boxes();
        else if (resolvedHealth.enabled())
        {
            float total = 0F;
            for (CollisionBox own : authoredHealth.values())
                total += own.getHealth();
            scale = total > 0F ? resolvedHealth.totalHp() / total : 1F;
        }
        Map<EnumDriveablePart, CollisionBox> fitted = new EnumMap<>(EnumDriveablePart.class);
        for (Map.Entry<EnumDriveablePart, CollisionBox> entry : authored.entrySet())
        {
            CollisionBox box = this instanceof PlaneType ? applyPlaneModelFacing(entry.getValue()) : entry.getValue();
            fitted.put(entry.getKey(), CollisionBox.inWorldUnits(box.getHealth() * scale, box.getX(), box.getY(), box.getZ(), box.getWidth(), box.getHeight(), box.getDepth(),
                box.getPenetrationResistance(), box.getCrewDamageMultiplier()));
        }
        return fitted;
    }

    private void readAttachments(TypeFile file)
    {
        Map<String, Integer> points = new LinkedHashMap<>();
        for (String[] values : readValuesInLines("AttachmentPoint", file, 1).orElse(List.of()))
        {
            int room = values.length > 1 ? parseInt(values[1], 1, "AttachmentPoint", file) : 1;
            points.put(ArmorPatch.name(values[0]), Math.max(1, room));
        }
        attachmentPoints = Collections.unmodifiableMap(points);
        Map<Integer, List<String>> names = new HashMap<>();
        for (String[] values : readValuesInLines("DefaultAttachment", file, 1).orElse(List.of()))
        {
            Paintjob paintjob = values.length > 1 ? findPaintjob(values[1]) : null;
            if (values.length > 1 && paintjob == null)
                logError("DefaultAttachment names '" + values[1] + "', which is no paintjob of the vehicle; ignoring it", file);
            else
                names.computeIfAbsent(paintjob == null ? EVERY_PAINTJOB : paintjob.getId(), unused -> new ArrayList<>()).add(values[0]);
        }
        defaultAttachmentNames = Collections.unmodifiableMap(names);
    }

    public boolean hasAttachmentPoints()
    {
        return !attachmentPoints.isEmpty();
    }

    /** @return how many attachments fit at a point, 0 when the vehicle does not have it */
    public int getAttachmentRoom(String point)
    {
        return attachmentPoints.getOrDefault(point, 0);
    }

    public boolean takesAttachment(VehicleAttachmentType attachment)
    {
        return attachmentPoints.containsKey(attachment.getPoint()) && attachment.fits(this);
    }

    /**
     * What a new vehicle in a paintjob carries. One that belongs to the paintjob takes the place of the general ones at the same
     * point. Only to be asked once every definition is loaded.
     */
    public List<VehicleAttachmentType> getDefaultAttachments(int paintjobId)
    {
        if (defaultAttachmentNames.isEmpty())
            return List.of();
        return defaultAttachments.computeIfAbsent(defaultAttachmentNames.containsKey(paintjobId) ? paintjobId : EVERY_PAINTJOB, this::resolveDefaultAttachments);
    }

    /** @return each set of attachments a new vehicle can carry, by its paintjob */
    public List<List<VehicleAttachmentType>> getEveryDefaultAttachments()
    {
        return defaultAttachmentNames.keySet().stream().map(this::getDefaultAttachments).distinct().toList();
    }

    private List<VehicleAttachmentType> resolveDefaultAttachments(int paintjobId)
    {
        List<VehicleAttachmentType> general = resolveAttachments(defaultAttachmentNames.getOrDefault(EVERY_PAINTJOB, List.of()));
        if (paintjobId == EVERY_PAINTJOB)
            return general;
        List<VehicleAttachmentType> own = resolveAttachments(defaultAttachmentNames.get(paintjobId));
        return Stream.concat(general.stream().filter(attachment -> own.stream().noneMatch(other -> other.getPoint().equals(attachment.getPoint()))), own.stream()).toList();
    }

    private List<VehicleAttachmentType> resolveAttachments(List<String> names)
    {
        List<VehicleAttachmentType> resolved = new ArrayList<>();
        for (String name : names)
        {
            if (getInfoType(name, contentPack) instanceof VehicleAttachmentType attachment && takesAttachment(attachment))
                resolved.add(attachment);
            else
                FlansLog.log.warn("DefaultAttachment '{}' of {} does not exist or does not fit", name, this);
        }
        return List.copyOf(resolved);
    }

    /** A part has a crew only while its last definition is a crewed one. */
    private void noteCrew(String key, EnumDriveablePart part, float crew)
    {
        if (key.equals(SETUP_CREWED_PART) || key.equals(SETUP_CREWED_PART_TYPO))
            crewedParts.put(part, Math.max(0, Math.round(crew)));
        else
            crewedParts.remove(part);
    }

    /** Plane models face the opposite way to the simulation frame, as seats and wheels already account for. */
    private static CollisionBox applyPlaneModelFacing(CollisionBox box)
    {
        return CollisionBox.inWorldUnits(box.getHealth(), -(box.getX() + box.getWidth()), box.getY(), -(box.getZ() + box.getDepth()), box.getWidth(), box.getHeight(), box.getDepth(),
            box.getPenetrationResistance(), box.getCrewDamageMultiplier());
    }

    private void readWeapons(TypeFile file)
    {
        resolvedAmmoCache.set(null);
        acceptAllAmmo = readValue("AllowAllAmmo", acceptAllAmmo, file);
        acceptAllAmmo = readValue("AcceptAllAmmo", acceptAllAmmo, file);
        readLines("AddAmmo", file).ifPresent(lines -> lines.stream().filter(StringUtils::isNotBlank).map(String::trim).forEach(ammo::add));
        ShootableType.readAmmoGroups(file, ammoGroups);
        ammoOverrides = readAmmoOverrides(file);
        removedAmmo = RemovedAmmo.read(file);

        primary = EnumWeaponType.parse(readOptionalValue("Primary", primary.name(), file), primary);
        secondary = EnumWeaponType.parse(readOptionalValue("Secondary", secondary.name(), file), secondary);
        defaultMuzzleFlash = "DefaultFlash".equalsIgnoreCase(readValue("FlashModel", StringUtils.EMPTY, file));
        shellMuzzleFlash = readValue("ShellMuzzleFlash", shellMuzzleFlash, file);
        muzzleFlashPrimary = readValue("MuzzleFlashPrimary", muzzleFlashPrimary, file);
        muzzleFlashSecondary = readValue("MuzzleFlashSecondary", muzzleFlashSecondary, file);
        damageMultiplierPrimary = readValue("DamageMultiplierPrimary", damageMultiplierPrimary, file);
        damageMultiplierPrimary = readValue("DamageModifierPrimary", damageMultiplierPrimary, file);
        damageMultiplierPrimary = readValue("DammageModifierPrimary", damageMultiplierPrimary, file);
        damageMultiplierSecondary = readValue("DamageMultiplierSecondary", damageMultiplierSecondary, file);
        damageMultiplierSecondary = readValue("DamageModifierSecondary", damageMultiplierSecondary, file);
        int launchDelay = readValue("LaunchDelay", 0, file);
        launchDelayPrimary = Math.max(0, readValue("LaunchDelayPrimary", launchDelay, file));
        launchDelaySecondary = Math.max(0, readValue("LaunchDelaySecondary", launchDelay, file));
        BankTiming primaryTiming = resolveBankTiming(file, shootDelayPrimary, "ShootDelayPrimarySeconds", "RoundsPerMinPrimary", "ShootDelayPrimary", "ShellDelay", "BombDelay");
        shootDelayPrimary = primaryTiming.delay();
        shootDelayDeclaredPrimary = primaryTiming.declared();
        longestDeclaredDelayPrimary = primaryTiming.longestDeclared();
        BankTiming secondaryTiming = resolveBankTiming(file, shootDelaySecondary, "ShootDelaySecondarySeconds", "RoundsPerMinSecondary", "ShootDelaySecondary", "ShootDelay");
        shootDelaySecondary = secondaryTiming.delay();
        shootDelayDeclaredSecondary = secondaryTiming.declared();
        longestDeclaredDelaySecondary = secondaryTiming.longestDeclared();
        readWeaponsFromGunTypes = readValue("ReadSecondaryWeaponFromGunType", readWeaponsFromGunTypes, file);
        readWeaponsFromGunTypes = readValue("ReadWeaponsFromGunTypes", readWeaponsFromGunTypes, file);
        gunsFireIndependently = readValue("GunsFireIndependently", gunsFireIndependently, file);
        readWeaponsFromGunTypes |= gunsFireIndependently;
        placeTimePrimary = Math.max(0, readOptionalValue("PlaceTimePrimary", placeTimePrimary, file));
        placeTimeSecondary = Math.max(0, readOptionalValue("PlaceTimeSecondary", placeTimeSecondary, file));
        reloadTimeShared = Math.max(0, readOptionalValue("ReloadTime", reloadTimeShared, file));
        reloadTimePrimary = Math.max(0, readOptionalValue("ReloadTimePrimary", reloadTimePrimary, file));
        reloadTimeSecondary = Math.max(0, readOptionalValue("ReloadTimeSecondary", reloadTimeSecondary, file));
        reloadRoundsPrimary = Math.max(0, readOptionalValue("ReloadRounds", reloadRoundsPrimary, file));
        reloadRoundsSecondary = reloadRoundsPrimary;
        reloadRoundsPrimary = Math.max(0, readOptionalValue("ReloadRoundsPrimary", reloadRoundsPrimary, file));
        reloadRoundsSecondary = Math.max(0, readOptionalValue("ReloadRoundsSecondary", reloadRoundsSecondary, file));
        alternatePrimary = readValue("AlternatePrimary", alternatePrimary, file);
        alternateSecondary = readValue("AlternateSecondary", alternateSecondary, file);
        modePrimary = EnumFireMode.getFireMode(readValue("ModePrimary", modePrimary.name(), file));
        modeSecondary = EnumFireMode.getFireMode(readValue("ModeSecondary", modeSecondary.name(), file));
        bulletSpeed = readValue("BulletSpeed", bulletSpeed, file);
        bulletSpread = readValue("BulletSpread", bulletSpread, file);
        rangingGun = readValue("RangingGun", rangingGun, file);
        recoilTime = Math.max(0F, readValue("RecoilTime", recoilTime, file));
        cannonRecoil = readScreenShake("cannonRecoil", 0, file);
        primaryScreenShake = readScreenShake("PrimaryScreenShake", cannonRecoil, file);
        secondaryScreenShake = readScreenShake("SecondaryScreenShake", readScreenShake("cannonRecoilCoax", 0, file), file);
        fancyScreenShake = readValue("FancyScreenShake", fancyScreenShake, file);
        coaxRecoil = readValue("CoaxRecoil", coaxRecoil, file);
        fancyScreenShakePrimaryIntensity = Math.max(0F, readValue("FancyScreenShakePrimaryIntensity", fancyScreenShakePrimaryIntensity, file));
        fancyScreenShakePrimaryDuration = Math.max(0F, readValue("FancyScreenShakePrimaryDuration", fancyScreenShakePrimaryDuration, file));
        fancyScreenShakeCoaxIntensity = Math.max(0F, readValue("FancyScreenShakeCoaxIntensity", fancyScreenShakeCoaxIntensity, file));
        fancyScreenShakeCoaxDuration = Math.max(0F, readValue("FancyScreenShakeCoaxDuration", fancyScreenShakeCoaxDuration, file));
        fancyScreenShakeRange = Math.max(0F, readValue("FancyScreenShakeRange", fancyScreenShakeRange, file));

        readShootPoints("ShootPointPrimary", shootPointsPrimary, file);
        readShootPoints("ShootPointSecondary", shootPointsSecondary, file);
        readShootParticles("ShootParticlesPrimary", shootParticlesPrimary, file);
        readShootParticles("ShootParticlesSecondary", shootParticlesSecondary, file);
        readShootParticles("ShootParticleSecondary", shootParticlesSecondary, file);
        forEachLine("ShootParticlesPassenger", file, 5, values ->
        {
            int seat = Integer.parseInt(values[0]);
            if (seat > 0 && getSeat(seat) != null)
                shootParticlesPassenger.computeIfAbsent(seat, ignored -> new ArrayList<>())
                    .add(new ShootParticle(values[1], Float.parseFloat(values[2]), Float.parseFloat(values[3]), Float.parseFloat(values[4])));
        });
        forEachLine("PassengerShootParticles", file, 7, values ->
        {
            int seat = Integer.parseInt(values[0]);
            if (seat > 0 && getSeat(seat) != null && getSeat(seat).isPassengerHasParticles())
                shootParticlesPassenger.computeIfAbsent(seat, ignored -> new ArrayList<>())
                    .add(new ShootParticle(values[1], Float.parseFloat(values[4]), Float.parseFloat(values[5]), Float.parseFloat(values[6]), Float.parseFloat(values[2]), Float.parseFloat(values[3])));
        });
        readLegacyGuns(file);
        readLegacyWeaponPosition("BombPosition", EnumDriveablePart.CORE, EnumWeaponType.BOMB, file);
        readLegacyWeaponPosition("BarrelPosition", EnumDriveablePart.TURRET, EnumWeaponType.SHELL, file);
        // Last, so that the guns of attachments come after those of the driveable, whose ammunition slots keep their numbers.
        readAttachmentShootPoints(file);
        // 1.7.10 fires a bank's mounted guns whatever weapon type the bank declares, so a definition naming guns in
        // ShootPointPrimary/Secondary without a Primary/Secondary line still fires them; treat such a bank as a gun bank.
        primary = inferGunBank(primary, shootPointsPrimary);
        secondary = inferGunBank(secondary, shootPointsSecondary);

        setPlayerInvisible = readValue("SetPlayerInvisible", setPlayerInvisible, file);
        setPlayerInvisibleOnDoorOpen = readValue("SetPlayerInvisibleOnDoorOpen", setPlayerInvisibleOnDoorOpen, file);
        setPlayerInvisibleOnDoorClose = readValue("SetPlayerInvisibleOnDoorClose", setPlayerInvisibleOnDoorClose, file);
        it1 = readValue("IT1", it1, file);
        fixedPrimaryFire = readValue("FixedPrimary", fixedPrimaryFire, file);
        fixedSecondaryFire = readValue("FixedSecondary", fixedSecondaryFire, file);
        pilotAimedPrimary = readValue("planeCoaxPrimary", pilotAimedPrimary, file);
        pilotAimedSecondary = readValue("planeCoaxSecondary", pilotAimedSecondary, file);
        primaryFireAngle = readVector("PrimaryAngle", primaryFireAngle, file);
        secondaryFireAngle = readVector("SecondaryAngle", secondaryFireAngle, file);
    }

    private void readMovement(TypeFile file)
    {
        vehicleGunModelScale = readValue("VehicleGunModelScale", vehicleGunModelScale, file);
        reloadSoundTick = readValue("VehicleGunReloadTick", reloadSoundTick, file);
        explosionWhenDestroyed = readValue("IsExplosionWhenDestroyed", explosionWhenDestroyed, file);
        deathFireRadius = aliasFloat(deathFireRadius, file, "DeathFireRadius", "DeathFire");
        deathExplosionRadius = aliasFloat(deathExplosionRadius, file, "isExplosionWhenDestroyedRadius", "DeathExplosionRadius", "DeathExplosion");
        // Labjac: a positive radius alone turns the death explosion on.
        if (readOptionalValue("isExplosionWhenDestroyedRadius", 0F, file) > 0F)
            explosionWhenDestroyed = true;
        deathExplosionPower = readValue("DeathExplosionPower", deathExplosionPower, file);
        deathExplosionBreaksBlocks = readValue("DeathExplosionBreaksBlocks", deathExplosionBreaksBlocks, file);
        deathExplosionDamageVsLiving = readValue("DeathExplosionDamageVsLiving", deathExplosionDamageVsLiving, file);
        deathExplosionDamageVsPlayer = readValue("DeathExplosionDamageVsPlayer", deathExplosionDamageVsPlayer, file);
        deathExplosionDamageVsPlane = readValue("DeathExplosionDamageVsPlane", deathExplosionDamageVsPlane, file);
        deathExplosionDamageVsVehicle = readValue("DeathExplosionDamageVsVehicle", deathExplosionDamageVsVehicle, file);
        cookOff = readValue("CookOff", cookOff, file);
        if (hasValueForConfigField("AmmoDetonation", file))
            ammoDetonation = readValue("AmmoDetonation", true, file);
        turretTossChance = readValue("TurretTossChance", turretTossChance, file);
        // Labjac LeaveWreck is the inverse of NoWreck; the fork's wrecks are opt-in, ours are on unless a type opts out.
        noWreck = !readValue("LeaveWreck", !noWreck, file);
        noWreck = readValue("NoWreck", noWreck, file);
        wreckLifetime = Math.max(0, readValue("WreckLifetime", wreckLifetime, file));
        wreckSmoke = readValue("WreckSmoke", wreckSmoke, file);
        for (DeathBlast blast : DeathBlast.values())
        {
            if (readValue(blast.getKey(), false, file))
            {
                deathBlasts.add(blast);
                registerConfiguredSound(blast.getSound(), file);
            }
        }
        explosionResistance = readValue("explosionResistance", explosionResistance, file);
        if (!Float.isFinite(explosionResistance) || explosionResistance < 0F)
        {
            logError("explosionResistance must be a finite non-negative multiplier; using 1", file);
            explosionResistance = 1F;
        }
        radar = readValue("hasRadar", radar, file);
        planeRadar = readValue("hasPlaneRadar", planeRadar, file);
        radar |= planeRadar;
        radarRange = RadarRules.range(readValue("radarRange", radarRange, file));
        radarRefreshDelay = RadarRules.refreshDelay(readValue("radarRefreshDelay", radarRefreshDelay, file));
        radarVisible = readValue("radarVisible", radarVisible, file);
        centralControl = readValue("centralControl", centralControl, file);
        canStab = readValue("canStab", canStab, file);
        needsThrottle = readValue("needsThrottle", needsThrottle, file);
        magicArtilleryMode = readValue("hasMagicArtilleryMode", magicArtilleryMode, file);
        float recoilStrength = readValue("primaryRecoilStrength", primaryRecoilStrength, file);
        primaryRecoilStrength = Float.isFinite(recoilStrength) ? Math.max(0F, Math.min(45F, recoilStrength)) : 0F;
        artilleryCalculator = readValue("artilleryCalculator", false, file) || readValue("walterCalculator", false, file) || readValue("walterMortar", false, file);
        if (readValue("earRape", false, file))
            loudCannonLevel = 2;
        else if (readValue("loudCannon", false, file))
            loudCannonLevel = 1;
        weightLimit = Math.max(0, readValue("weightLimit", weightLimit, file));
        vehicleWeightLimit = Math.max(0, readValue("VehicleWeightLimit", vehicleWeightLimit, file));
        Vector3f baySize = scaledVector("VehicleBaySize", null, file);
        vehicleBaySize = baySize == null ? vehicleBaySize : new Vec3(baySize.x, baySize.y, baySize.z);
        Vector3f clamp = scaledVector("ClampPoint", null, file);
        clampPoint = clamp == null ? clampPoint : LegacyDriveableCoordinates.toLocal(clamp);
        Vector3f hook = scaledVector("TowHook", null, file);
        towHook = hook == null ? towHook : new Vec3(hook.x, hook.y, hook.z);
        towCapacityKg = Math.max(0F, readValue("TowCapacity", towCapacityKg, file));
        Vector3f eye = scaledVector("TowEye", null, file);
        towEye = eye == null ? towEye : new Vec3(eye.x, eye.y, eye.z);
        towLift = Math.max(0F, readValue("TowLift", towLift * 16F, file) / 16F);
        towDeployTicks = Math.max(0, Math.round(readValue("TowDeployTime", towDeployTicks / 20F, file) * 20F));
        evilGolem = readValue("evilGolem", evilGolem, file);
        evilRange = Math.max(1, readValue("evilRange", evilRange, file));
        evilGravity = readValue("evilGravity", evilGravity, file);
        float explosionPush = readValue("explosionPush", -1F, file);
        if (Float.isFinite(explosionPush) && explosionPush >= 0F)
            explosionPushFactor = Math.min(8F, explosionPush / LABJAC_DEFAULT_EXPLOSION_PUSH);
        fallDamageFactor = readValue("FallDamageFactor", fallDamageFactor, file);

        maxThrottle = readValue("MaxThrottle", maxThrottle, file);
        maxNegativeThrottle = readValue("MaxNegativeThrottle", maxNegativeThrottle, file);
        clutchBrake = readValue("ClutchBrake", clutchBrake, file);
        maxThrottleInWater = readFloatOrBoolean("MaxThrottleInWater", maxThrottleInWater, file);
        maxDepth = readValue("MaxDepth", maxDepth, file);
        drag = Math.max(0F, readValue("Drag", drag, file));
        turretOrigin = scaledVector("TurretOrigin", turretOrigin, file);
        turretOriginOffset = scaledVector("TurretOriginOffset", turretOriginOffset, file);

        readPositionLines("CollisionPoint", collisionPoints, file, false);
        readPositionLines("AddCollisionPoint", collisionPoints, file, false);
        readPositionLines("CollisoinPoint", collisionPoints, file, false);
        readPositionLines("ollisionPoint", collisionPoints, file, false);
        collisionDamageEnable = readValue("CollisionDamageEnable", collisionDamageEnable, file);
        collisionDamageThrottle = readValue("CollisionDamageThrottle", collisionDamageThrottle, file);
        collisionDamageTimes = readValue("CollisionDamageTimes", collisionDamageTimes, file);
        canLockOnAngle = readValue("CanLockAngle", canLockOnAngle, file);
        canLockOnAngle = readValue("CanLockOnAngle", canLockOnAngle, file);
        lockOnSoundTime = readValue("LockOnSoundTime", lockOnSoundTime, file);
        maxRangeLockOn = readValue("MaxRangeLockOn", maxRangeLockOn, file);
        boolean allDriveables = readValue("LockOnToDriveables", false, file);
        lockOnToVehicles = readValue("LockOnToVehicles", allDriveables || lockOnToVehicles, file);
        lockOnToPlanes = readValue("LockOnToPlanes", allDriveables || lockOnToPlanes, file);
        lockOnToMechas = readValue("LockOnToMechas", allDriveables || lockOnToMechas, file);
        lockOnToPlayers = readValue("LockOnToPlayers", lockOnToPlayers, file);
        lockOnToLivings = readValue("LockOnToLivings", lockOnToLivings, file);
        lockedOnSoundRange = readValue("LockedOnSoundRange", lockedOnSoundRange, file);
        canRoll = readValue("CanRoll", canRoll, file);

        hasFlare = readValue("HasFlare", hasFlare, file);
        flareDelay = Math.max(1, readValue("FlareDelay", flareDelay, file));
        timeFlareUsing = Math.max(1, readValue("TimeFlareUsing", timeFlareUsing, file));

        if (file.hasConfigLine("Boat"))
        {
            placeableOnLand = false;
            placeableOnWater = true;
            floatOnWater = true;
            wheelStepHeight = 0F;
        }
        placeableOnLand = readValue("PlaceableOnLand", placeableOnLand, file);
        placeableOnWater = readValue("PlaceableOnWater", placeableOnWater, file);
        placeableOnSponge = readValue("PlaceableOnSponge", placeableOnSponge, file);
        placeableOnPumpkin = readValue("PlaceableOnPumpkin", placeableOnPumpkin, file);
        worksUnderWater = readValue("WorksUnderwater", worksUnderWater, file);
        worksUnderWater = readValue("WorksUnderWater", worksUnderWater, file);
        floatOnWater = readValue("FloatOnWater", floatOnWater, file);
        buoyancy = readValue("Buoyancy", buoyancy, file);
        epicShip = readValue("EpicShip", epicShip, file);
        floodingList = readValue("FloodingList", floodingList, file);
        rudderJams = readValue("RudderJams", rudderJams, file);
        readCrew(file);
        canRepair = readValue("canRepair", canRepair, file);
        canRepair = readValue("NewRepairSystem", canRepair, file);
        repairTime = Math.max(1, readValue("RepairTime", repairTime, file));
        shipRepairTime = Math.max(1, readValue("ShipRepairTime", shipRepairTime, file));
        repairRange = Mth.clamp(readValue("RepairRange", repairRange, file), 0F, MAX_REPAIR_RANGE);
        supplyRange = Mth.clamp(readValue("SupplyRange", supplyRange, file), 0F, MAX_SUPPLY_RANGE);
        floatOffset = readValue("FloatOffset", floatOffset, file);
        canMountEntity = readValue("CanMountEntity", canMountEntity, file);
        wheelStepHeight = aliasFloat(wheelStepHeight, file, "WheelRadius", "WheelStepHeight");
        wheelSpringStrength = aliasFloat(wheelSpringStrength, file, "WheelSpringStrength", "SpringStrength");
        animFrames = Math.max(1, readValue("TrackFrames", animFrames, file));

        harvestBlocks = readValue("Harvester", harvestBlocks, file);
        collectHarvest = readValue("CollectHarvest", collectHarvest, file);
        dropHarvest = readValue("DropHarvest", dropHarvest, file);
        readLines("HarvestMaterial", file).ifPresent(lines -> lines.stream().filter(StringUtils::isNotBlank).map(value -> value.trim().toLowerCase(Locale.ROOT)).forEach(materialsHarvested::add));
        readLines("HarvestToolType", file).ifPresent(lines -> lines.stream().filter(StringUtils::isNotBlank).forEach(this::addHarvestToolType));
        readValues("HarvestBox", file, 2).ifPresent(values ->
        {
            try
            {
                harvestBoxSize = parseVector(values[0], 1F / 16F);
                harvestBoxPos = parseVector(values[1], 1F / 16F);
            }
            catch (RuntimeException ex)
            {
                logError("Could not parse HarvestBox", file, ex);
            }
        });

        numCargoSlots = Math.max(0, readValue("CargoSlots", numCargoSlots, file));
        numBombSlots = Math.max(0, aliasInt(numBombSlots, file, "BombSlots", "MineSlots"));
        numMissileSlots = Math.max(0, aliasInt(numMissileSlots, file, "MissileSlots", "ShellSlots"));
        fuelTankSize = Math.max(0, readValue("FuelTankSize", fuelTankSize, file));
        refuelFromInventory = readValue("RefuelFromInventory", refuelFromInventory, file);
        engineStartTime = Math.max(0, readValue("EngineStartTime", engineStartTime, file));
        filterAmmunition = readValue("FilterAmmunitionInput", filterAmmunition, file);
        bulletDetectionRadius = readValue("BulletDetection", bulletDetectionRadius, file);
        yOffset = readValue("YOffset", yOffset, file);
        cameraDistance = Math.max(1F, readValue("CameraDistance", cameraDistance, file));
        trackLinkLength = readValue("TrackLinkLength", trackLinkLength, file);
        readVectorValueLines("LeftLinkPoint", leftTrackPoints, file, 1F);
        readVectorValueLines("RightLinkPoint", rightTrackPoints, file, 1F);
    }

    private void readSounds(TypeFile file)
    {
        startSoundRange = readValue("StartSoundRange", startSoundRange, file);
        startSoundLength = readSoundLength("StartSoundLength", startSoundLength, file);
        startEngineSoundLength = readSoundLength("StartEngineSoundLength", startEngineSoundLength, file);
        engineSoundRange = readValue("EngineSoundRange", engineSoundRange, file);
        engineSoundLength = readSoundLength("EngineSoundLength", engineSoundLength, file);
        float configuredPitchRange = readValue("EngineSoundPitchRange", engineSoundPitchRange, file);
        engineSoundPitchRange = Float.isFinite(configuredPitchRange) ? Math.max(0F, configuredPitchRange) : Float.NaN;
        float configuredPitchBase = readValue("EngineSoundPitchBase", engineSoundPitchBase, file);
        engineSoundPitchBase = Float.isFinite(configuredPitchBase) ? Math.max(0F, configuredPitchBase) : Float.NaN;
        engineSoundPitchAt50 = readValue("EngineSoundPitchAt50", engineSoundPitchAt50, file);
        engineSoundPitchAt100 = readValue("EngineSoundPitchAt100", engineSoundPitchAt100, file);
        idleSoundLength = readSoundLength("IdleSoundLength", idleSoundLength, file);
        idleSoundLength = readSoundLength("IdleEngineSoundLength", idleSoundLength, file);
        exitSoundLength = readSoundLength("ExitSoundLength", exitSoundLength, file);
        backSoundRange = readValue("BackSoundRange", backSoundRange, file);
        backSoundLength = readSoundLength("BackSoundLength", backSoundLength, file);
        soundTime = readValue("SoundTime", soundTime, file);

        SeatInfo driver = getSeat(0);
        if (driver != null)
        {
            driver.setYawSoundLength(readSoundLength("YawSoundLength", driver.getYawSoundLength(), file));
            driver.setPitchSoundLength(readSoundLength("PitchSoundLength", driver.getPitchSoundLength(), file));
            driver.setYawSound(readSound("YawSound", driver.getYawSound(), file));
            driver.setPitchSound(readSound("PitchSound", driver.getPitchSound(), file));
        }
        startSound = readSound("StartSound", startSound, file);
        startEngineSound = readSound("StartEngineSound", startEngineSound, file);
        engineSound = readSound("EngineSound", engineSound, file);
        idleSound = aliasSound(idleSound, file, "IdleSound", "IdleEngineSound");
        exitSound = readSound("ExitSound", exitSound, file);
        backSound = readSound("BackSound", backSound, file);
        shootSound = readSound("ShootSound", shootSound, file);
        overheatLimit = Math.max(0, readValue("OverheatLimit", overheatLimit, file));
        overheatPenalty = Math.max(0, readValue("OverheatPenalty", overheatPenalty, file));
        coolingBonus = Math.max(0, readValue("CoolingBonus", coolingBonus, file));
        overheatSound = readSound("OverheatSound", overheatSound, file);
        distantShootSoundPrimary = aliasSound(distantShootSoundPrimary, file, "farSound", "DistantSoundPrimary");
        distantShootSoundSecondary = readSound("DistantSoundSecondary", distantShootSoundSecondary, file);
        distantSoundRange = readValue("DistantSoundRange", distantSoundRange, file);
        distantSoundRange = readValue("farSoundRange", distantSoundRange, file);
        shellSound = readSound("ShellSound", shellSound, file);
        bombSound = readSound("BombSound", bombSound, file);
        shootSoundPrimary = aliasSound(shootSoundPrimary, file, "ShootMainSound", "ShootSoundPrimary");
        shootReloadSound = readSound("ShootReloadSound", shootReloadSound, file);
        shootSoundSecondary = aliasSound(shootSoundSecondary, file, "ShootSecondarySound", "ShootSoundSecondary");
        placeSoundPrimary = readSound("PlaceSoundPrimary", placeSoundPrimary, file);
        placeSoundSecondary = readSound("PlaceSoundSecondary", placeSoundSecondary, file);
        reloadSoundShared = readSound("ReloadSound", reloadSoundShared, file);
        reloadSoundPrimary = readSound("ReloadSoundPrimary", reloadSoundPrimary, file);
        reloadSoundSecondary = readSound("ReloadSoundSecondary", reloadSoundSecondary, file);
        lockedOnSound = readSound("LockedOnSound", lockedOnSound, file);
        lockOnSound = readSound("LockOnSound", lockOnSound, file);
        lockingOnSound = readSound("LockingOnSound", lockingOnSound, file);
        flareSound = readSound("FlareSound", flareSound, file);

        registerSoundTimer("StartSoundLength", () -> startSound, () -> startSoundLength, length -> startSoundLength = length);
        registerSoundTimer("StartEngineSoundLength", () -> startEngineSound, () -> startEngineSoundLength, length -> startEngineSoundLength = length);
        registerSoundTimer("EngineSoundLength", () -> engineSound, () -> engineSoundLength, length -> engineSoundLength = length);
        registerSoundTimer("IdleSoundLength", () -> idleSound, () -> idleSoundLength, length -> idleSoundLength = length);
        registerSoundTimer("ExitSoundLength", () -> exitSound, () -> exitSoundLength, length -> exitSoundLength = length);
        registerSoundTimer("BackSoundLength", () -> backSound, () -> backSoundLength, length -> backSoundLength = length);
        if (driver != null)
        {
            registerSoundTimer("YawSoundLength", driver::getYawSound, driver::getYawSoundLength, driver::setYawSoundLength);
            registerSoundTimer("PitchSoundLength", driver::getPitchSound, driver::getPitchSoundLength, driver::setPitchSoundLength);
        }
    }

    private void readCollisionMeshes(TypeFile file)
    {
        collisionProfile.set(null);
        fancyCollision = readValue("FancyCollision", fancyCollision, file);
        readMeshLines("AddCollisionMesh", EnumDriveablePart.CORE, file);
        readMeshLines("AddTurretCollisionMesh", EnumDriveablePart.TURRET, file);
        readRawMeshLines("AddCollisionMeshRaw", EnumDriveablePart.CORE, file);
        readRawMeshLines("AddTurretCollisionMeshRaw", EnumDriveablePart.TURRET, file);
    }

    private void readParticles(TypeFile file)
    {
        emittersRequireOccupant = readValue("EmittersRequireOccupant", emittersRequireOccupant, file);
        Consumer<String[]> parser = values ->
        {
            if (isPlainNumber(values[0]))
            {
                logRecoverable("Particle emitter names no particle; ignoring the line", file);
                return;
            }
            Vector3f origin = parseVector(values[2], 1F / 16F);
            Vector3f extents = parseVector(values[3], 1F / 16F);
            Vector3f velocity = parseVector(values[4], 1F / 16F);
            // The part the emitter dies with is optional; established packs leave it off for hull-mounted effects.
            EnumDriveablePart part = values.length > 9 ? EnumDriveablePart.getPart(values[9]) : EnumDriveablePart.CORE;
            emitters.add(new ParticleEmitter(values[0], Integer.parseInt(values[1]), origin, extents, velocity, Float.parseFloat(values[5]), Float.parseFloat(values[6]), Float.parseFloat(values[7]),
                Float.parseFloat(values[8]), part));
        };
        Consumer<String[]> afterburnParser = values -> afterburnEmitters.add(new ParticleEmitter(values[0], Integer.parseInt(values[1]), parseVector(values[2], 1F / 16F), parseVector(values[3], 1F / 16F),
            parseVector(values[4], 1F / 16F), -1F, 1F, 0F, 1F, EnumDriveablePart.getPart(values[5])));
        forEachLine("particleAfterBurn", file, 6, afterburnParser);
        forEachLine("particleTrailBurner", file, 6, afterburnParser);
        forEachLine("AddParticle", file, 9, parser);
        forEachLine("AddEmitter", file, 9, parser);
    }

    /**
     * Finalization stage. Subclasses call this again after their own reads so
     * that physics resolution sees the complete definition; every step here is
     * idempotent, which is what makes the second call safe.
     */
    protected void finishDerivedValues()
    {
        if (authoredHealth.isEmpty() && !health.isEmpty())
            authoredHealth.putAll(health);
        if (!authoredHealth.isEmpty())
        {
            health.clear();
            health.putAll(authoredHealth);
        }
        if (bulletDetectionRadius < 0F)
        {
            bulletDetectionRadius = 0F;
            for (CollisionBox box : health.values())
                bulletDetectionRadius = Math.max(bulletDetectionRadius, box.getRootPosition().length() + box.getRadius());
            bulletDetectionRadius += 1F;
        }
        hullReach = (float) health.values().stream().filter(Objects::nonNull).map(CollisionBox::asAabb).mapToDouble(DriveableType::farthestCorner).max().orElse(0D);
        if (!isLargeHull())
        {
            synchronized (DriveableType.class)
            {
                maxBulletDetectionRadius = Math.max(maxBulletDetectionRadius, bulletDetectionRadius);
            }
        }
        deriveWheelContactClearance();
        resolvedPhysics = VehiclePhysicsResolver.resolve(physicsCategory(), realWorldSpec, deriveGeometry(), legacyPhysicsHints());
        resolvedArmor = VehicleArmorResolver.resolve(armorSpec, authoredHealth.keySet());
        resolvedHealth = VehicleHealthScaler.resolve(useRealisticVehicleHealth, realWorldSpec.massKg(), authoredHealth, ModCommonConfig.realisticVehicleHealthScale());
        health.clear();
        health.putAll(resolvedHealth.boxes());
    }

    static double farthestCorner(AABB box)
    {
        return new Vec3(Math.max(Math.abs(box.minX), Math.abs(box.maxX)), Math.max(Math.abs(box.minY), Math.abs(box.maxY)), Math.max(Math.abs(box.minZ), Math.abs(box.maxZ))).length();
    }

    /**
     * Whether the hull reaches so far that its centre says little about where it is, as with a warship of hundreds of metres.
     * It is then loaded, sent, drawn and hit by its hull rather than by its centre.
     */
    public boolean isLargeHull()
    {
        return Math.max(hullReach, bulletDetectionRadius) > LARGE_HULL_REACH;
    }

    public float getTotalHp()
    {
        if (resolvedHealth != null && resolvedHealth.enabled())
            return resolvedHealth.totalHp();

        float total = 0F;
        for (CollisionBox box : health.values())
        {
            if (box != null)
                total += box.getHealth();
        }
        return total;
    }

    /**
     * Mass outside pushes, knockback and collisions are weighed against:
     * {@code RealMassKg}, then a plausible legacy {@code Mass} in kilograms, then
     * the configured fallback for the class. Resolved on each call so a server
     * override of the fallback applies without reloading content.
     */
    public VehicleImpulsePhysics.ImpulseMass getImpulseMass()
    {
        return VehicleImpulsePhysics.resolveMass(realWorldSpec.massKg(), authoredMassKg, ModCommonConfig.fallbackImpulseMassKg(physicsCategory()));
    }

    /**
     * Kilograms per unit of the legacy {@code Mass} key. Aircraft definitions
     * descend from packs that authored it in kilograms, so that is the default;
     * vehicle packs used tonnes and override it.
     */
    protected float legacyMassKilogramsPerUnit()
    {
        return 1F;
    }

    /** Whether the Labjac fork's fixed-wing {@code area} and {@code climbRate} may fill in the real-world wing area and climb rate. */
    @SuppressWarnings("java:S1172") // PlaneType reads its Mode from the file; other driveables never take these keys
    protected boolean readsLabjacWingKeys(TypeFile file)
    {
        return false;
    }

    /** Which coupled real-world profile this type can qualify for. */
    protected EnumVehicleCategory physicsCategory()
    {
        return EnumVehicleCategory.OTHER;
    }

    /** The legacy fields the resolver needs in order to pick its fallbacks. */
    protected LegacyPhysicsHints legacyPhysicsHints()
    {
        return new LegacyPhysicsHints(false, false, maxNegativeThrottle, floatOnWater, false, false);
    }

    /**
     * Derives physical dimensions from data the definition already declares, so
     * no new parsing keys are needed for length, width, beam, wheelbase or track.
     * Length, width and height come from the core collision box; the wheelbase and
     * track come from the spread of the declared wheel positions, whose legacy X
     * is the fore-aft axis and legacy Z the lateral one.
     * <p>
     * Parts whose collision boxes describe where a driveable meets the ground.
     */
    private static final Set<EnumDriveablePart> GROUND_CONTACT_PARTS = EnumSet.of(EnumDriveablePart.CORE_WHEEL, EnumDriveablePart.FRONT_WHEEL, EnumDriveablePart.BACK_WHEEL,
        EnumDriveablePart.FRONT_LEFT_WHEEL, EnumDriveablePart.FRONT_RIGHT_WHEEL, EnumDriveablePart.BACK_LEFT_WHEEL, EnumDriveablePart.BACK_RIGHT_WHEEL, EnumDriveablePart.LEFT_TRACK,
        EnumDriveablePart.RIGHT_TRACK, EnumDriveablePart.TAIL_WHEEL, EnumDriveablePart.LEFT_WING_WHEEL, EnumDriveablePart.RIGHT_WING_WHEEL, EnumDriveablePart.SKIDS);

    /**
     * Measures {@link #wheelContactClearance} from the authored geometry.
     *
     * <p>
     * The contact plane is the lower of the two things a type declares about
     * where it meets the ground: its wheel anchors and the bottoms of its wheel
     * and track boxes. Taking the lower of the two is what makes the measurement
     * safe against either one being authored loosely, since a box that stops
     * short of the anchors is a tight box rather than a driveable that hovers.
     * The upper bound then stops a single mis-authored box from levitating the
     * whole driveable.
     * </p>
     */
    private void deriveWheelContactClearance()
    {
        float lowestBox = Float.NaN;
        for (Map.Entry<EnumDriveablePart, CollisionBox> entry : authoredHealth.entrySet())
        {
            if (!GROUND_CONTACT_PARTS.contains(entry.getKey()))
                continue;
            float bottom = entry.getValue().getY();
            if (Float.isNaN(lowestBox) || bottom < lowestBox)
                lowestBox = bottom;
        }
        float lowestAnchor = Float.NaN;
        for (DriveablePosition wheel : wheelPositions)
        {
            if (wheel == null)
                continue;
            float anchor = wheel.getPosition().y;
            if (Float.isNaN(lowestAnchor) || anchor < lowestAnchor)
                lowestAnchor = anchor;
        }
        wheelContactClearance = Float.isNaN(lowestBox) || Float.isNaN(lowestAnchor) ? Float.NaN : Math.max(0F, Math.min(0.5F, lowestAnchor - lowestBox));
    }

    private VehicleGeometry deriveGeometry()
    {
        int wheelCount = 0;
        for (DriveablePosition wheel : wheelPositions)
        {
            if (wheel != null)
                ++wheelCount;
        }
        Float wheelbase = null;
        Float trackWidth = null;
        if (wheelCount >= 2)
        {
            float[] forward = new float[wheelCount];
            float[] lateral = new float[wheelCount];
            int index = 0;
            for (DriveablePosition wheel : wheelPositions)
            {
                if (wheel == null)
                    continue;
                forward[index] = wheel.getPosition().x;
                lateral[index] = wheel.getPosition().z;
                ++index;
            }
            wheelbase = VehiclePhysicsResolver.deriveWheelbase(forward);
            trackWidth = VehiclePhysicsResolver.deriveTrackWidth(lateral);
        }

        CollisionBox core = health.get(EnumDriveablePart.CORE);
        if (core == null)
            return new VehicleGeometry(null, null, null, wheelbase, trackWidth);
        return VehicleGeometry.fromCoreBox(core.getWidth(), core.getHeight(), core.getDepth(), wheelbase, trackWidth);
    }

    public List<BulletType> getAmmoTypes()
    {
        int revision = ShootableType.getAmmoGroupRevision();
        ResolvedAmmoCache cached = resolvedAmmoCache.get();
        if (cached != null && cached.groupRevision() == revision)
            return cached.types();

        List<BulletType> result = new ArrayList<>();
        for (String shortName : ammo)
        {
            InfoType resolved = InfoType.getInfoType(shortName, contentPack);
            if (resolved instanceof BulletType bulletType)
                result.add(bulletType);
        }
        for (ShootableType ammoInGroup : ShootableType.findAmmoTypesInGroups(ammoGroups))
        {
            if (ammoInGroup instanceof BulletType bulletType && !result.contains(bulletType))
                result.add(bulletType);
        }
        // RemoveAmmo is applied last so it overrides Ammo, AddAmmo and every ammo group.
        if (!removedAmmo.isEmpty())
            result.removeIf(bulletType -> removedAmmo.removes(bulletType.getOriginalShortName()));
        List<BulletType> resolved = List.copyOf(result);
        resolvedAmmoCache.set(new ResolvedAmmoCache(revision, resolved));
        return resolved;
    }

    public boolean isValidAmmo(@Nullable BulletType bulletType)
    {
        return bulletType != null && (acceptAllAmmo || getAmmoTypes().contains(bulletType));
    }

    public boolean isValidAmmo(@Nullable BulletType bulletType, @Nullable EnumWeaponType weaponType)
    {
        return isValidAmmo(bulletType) && weaponType != null && Objects.requireNonNull(bulletType).getWeaponType() == weaponType;
    }

    public int getNumAmmoSlots()
    {
        return numPassengerGunners + pilotGuns.size();
    }

    /** @return whether the ammunition aboard can be set off by hits and decides how the machine goes up: the type's own setting before the server's */
    public boolean ammoDetonates()
    {
        return ammoDetonation != null ? ammoDetonation : cookOff && ModCommonConfig.ammoDetonationEnabled();
    }

    /** @return whether the pack gave the death explosion a damage of its own, rather than leaving it at the token default */
    public boolean hasDeathExplosionDamage()
    {
        return Math.max(Math.max(deathExplosionDamageVsLiving, deathExplosionDamageVsPlayer), Math.max(deathExplosionDamageVsPlane, deathExplosionDamageVsVehicle)) > 1F;
    }

    public int ammoSlots()
    {
        return getNumAmmoSlots();
    }

    /**
     * Resolves the mounted gun fed by an ammo inventory slot. Legacy driveable
     * inventories store passenger guns first, ordered by their automatically
     * assigned gunner id, followed by the pilot guns.
     */
    @Nullable
    public GunType getGunTypeForAmmoSlot(int ammoSlot)
    {
        if (ammoSlot < 0 || ammoSlot >= getNumAmmoSlots())
            return null;
        if (ammoSlot < numPassengerGunners)
        {
            for (SeatInfo seat : seats)
            {
                if (seat != null && seat.getGunnerID() == ammoSlot)
                    return seat.getGunType();
            }
            return null;
        }

        int pilotGunIndex = ammoSlot - numPassengerGunners;
        return pilotGunIndex < pilotGuns.size() ? pilotGuns.get(pilotGunIndex).getType() : null;
    }

    /** The gun definition, rather than the vehicle AddAmmo list, owns this rule. */
    public boolean isValidGunAmmo(int ammoSlot, @Nullable ShootableType ammoType)
    {
        GunType gunType = getGunTypeForAmmoSlot(ammoSlot);
        return gunType != null && ammoType != null && gunType.getAmmoTypes().contains(ammoType);
    }

    @Nullable
    public SeatInfo getSeat(int id)
    {
        return id >= 0 && id < seats.size() ? seats.get(id) : null;
    }

    /**
     * Appends the troop hold: one hidden, shielded seat per soldier of {@code troopCapacity} at the {@code DeploymentPoint},
     * after every authored seat, so the authored seat numbers keep their meaning.
     */
    private void readTroopHold(TypeFile file)
    {
        troopCapacity = Math.max(0, Math.min(TroopHold.MAX_CAPACITY, readValue("troopCapacity", troopCapacity, file)));
        troopType = readValue("troopType", troopType, file).trim();
        readValuesInLines("DeploymentPoint", file).flatMap(lines -> lines.stream().filter(values -> values != null && values.length >= 3).findFirst()).ifPresent(values ->
        {
            try
            {
                deploymentPoint = modelVector(values, 0);
            }
            catch (RuntimeException ex)
            {
                logError("DeploymentPoint requires: x y z", file, ex);
            }
        });
        deployTroopSound = readSound("deployTroopSound", deployTroopSound, file);
        remountTroopSound = readSound("remountTroopSound", remountTroopSound, file);
        firstTroopHoldSeat = seats.size();
        for (int slot = 0; slot < troopCapacity; slot++)
        {
            SeatInfo hold = new SeatInfo(seats.size(), new Vector3f(deploymentPoint.x, deploymentPoint.y, deploymentPoint.z), EnumDriveablePart.CORE, false, -360F, 360F, -89F, 89F, null, null,
                contentPack);
            hold.setTroopHold(true);
            hold.setInvisiblePassenger(true);
            hold.setInvincible(true);
            seats.add(hold);
        }
    }

    @Override
    public Optional<IBotType> getTroopBotType()
    {
        return Optional.ofNullable(BotType.getBotType(troopType));
    }

    @Override
    public boolean isEvil()
    {
        return evilGolem;
    }

    /** @return whether the seat at this index is a troop hold seat */
    public boolean isTroopHoldSeat(int id)
    {
        SeatInfo seat = getSeat(id);
        return seat != null && seat.isTroopHold();
    }

    /** @return how many of this machine's seats are spots where aircraft park */
    public int countAircraftSpots()
    {
        return (int) seats.stream().filter(CarrierDocking::isSpot).count();
    }

    /** @return how many of this machine's seats are spots for ground vehicles */
    public int countVehicleSpots()
    {
        return (int) seats.stream().filter(VehicleClamps::isSpot).count();
    }

    @Nullable
    public DriveablePosition getWheelPosition(int id)
    {
        return id >= 0 && id < wheelPositions.size() ? wheelPositions.get(id) : null;
    }

    /** @return what the part shows as it is damaged: the type file's {@code PartDamageEffect}, or the default for its name */
    public PartDamageKind getPartDamageKind(@Nullable EnumDriveablePart part)
    {
        PartDamageKind kind = part == null ? null : partDamageKinds.get(part);
        return kind != null ? kind : PartDamageKind.defaultFor(part);
    }

    /** Whether the loss of a hull section sends it to the bottom: ships with naval damage, and submarines with or without it. */
    public boolean isSinkable()
    {
        return isEpicShip();
    }

    /** Water-only hulls qualify; amphibious ground vehicles and aircraft with flight controls do not. */
    @Override
    public boolean isShip()
    {
        if (!(this instanceof VehicleType || this instanceof PlaneType))
            return false;
        if (isEpicShip())
            return true;
        if (!isPlaceableOnWater() || isPlaceableOnLand() || !isFloatOnWater())
            return false;
        return this instanceof VehicleType
            || this instanceof PlaneType plane && plane.getLookUpModifier() == 0F && plane.getLookDownModifier() == 0F && plane.getRollLeftModifier() == 0F && plane.getRollRightModifier() == 0F;
    }

    @Override
    public DriveableKind getDriveableKind()
    {
        return DriveableKind.VEHICLE;
    }

    /** Height of the lowest wheel anchor above the origin, in unscaled blocks, or NaN without wheels. */
    public float getLowestWheelAnchor()
    {
        float lowest = Float.NaN;
        for (DriveablePosition wheel : wheelPositions)
        {
            if (wheel != null && (Float.isNaN(lowest) || wheel.getPosition().y < lowest))
                lowest = wheel.getPosition().y;
        }
        return lowest;
    }

    /**
     * Height at which a wheel anchor rests above the surface below it, in blocks.
     * Like the anchors themselves, ModelScale does not apply to it.
     *
     * <p>
     * Packs disagree on what WheelPosition means, so this prefers the value
     * measured from the type's own wheel and track collision boxes and only
     * falls back to a convention when there are none to measure. Aircraft
     * landing gear is authored on the strut, above the tyre's contact patch,
     * so that convention keeps the historical 6/16 block.
     * </p>
     */
    public float getWheelGroundClearance()
    {
        return Float.isNaN(wheelContactClearance) ? DEFAULT_WHEEL_GROUND_CLEARANCE : wheelContactClearance;
    }

    /**
     * Takes the lowest point the model draws of the parts this driveable rests on, in model pixels,
     * as the model measurement finds it while the content loads.
     *
     * @return whether the measurement was kept
     */
    public boolean applyMeasuredModelDepth(float pixels)
    {
        if (!Float.isFinite(pixels) || pixels <= 0F)
            return false;
        measuredModelDepth = pixels;
        return true;
    }

    /**
     * How far below the origin the model draws the parts this driveable rests on, in blocks, with
     * {@code ModelScale} applied as the renderer applies it.
     *
     * <p>
     * This is where the driveable meets the ground, taken from the model the player sees rather
     * than inferred from the definition, which is why it is the one height that follows
     * {@code ModelScale}: the renderer scales the model about the origin, so a model drawn at twice
     * its size reaches twice as far below it.
     * </p>
     *
     * @return the depth, or {@link Float#NaN} when the model was never measured or measures implausibly
     */
    public float getMeasuredContactDepth()
    {
        if (Float.isNaN(measuredModelDepth))
            return Float.NaN;
        float depth = measuredModelDepth / 16F * Math.max(1.0E-4F, getModelScale());
        return depth > 0F && depth <= MAX_MEASURED_CONTACT_DEPTH ? depth : Float.NaN;
    }

    @Override
    public float getMeleeDamageThreshold()
    {
        return meleeDamageThreshold < 0F ? ModCommonConfig.driveableMeleeDamageThreshold() : meleeDamageThreshold;
    }

    @Override
    public Optional<PartArmor> getPartArmor(String part, Vec3 outwardNormal)
    {
        EnumDriveablePart selected = EnumDriveablePart.getPart(part);
        EnumArmorFacing facing = EnumArmorFacing.fromOutwardNormal(outwardNormal);
        if (!resolvedArmor.isPlateConfigured(selected, facing))
            return Optional.empty();
        ArmorPlate plate = resolvedArmor.plate(selected, facing).authored();
        return Optional.of(new PartArmor(plate.thicknessMm(), plate.heatThicknessMm()));
    }

    @Override
    public float getRestingHeight()
    {
        float lowestAnchor = getLowestWheelAnchor();
        return Float.isNaN(lowestAnchor) ? yOffset : getWheelGroundClearance() - lowestAnchor;
    }

    /**
     * @return the draft flotation settles this hull at, in blocks: the resolved draft capped to what the scaled core
     *         box can carry, or null without a draft
     */
    @Nullable
    public Float getModelDraftM()
    {
        Float draft = getResolvedPhysics().draftM();
        CollisionBox core = health.get(EnumDriveablePart.CORE);
        if (draft == null || core == null)
            return draft;
        return (float) MarineDraftPhysics.modelDraft(draft, core.getHeight() * Math.max(1.0E-4F, getModelScale()));
    }

    @Override
    public float getFloatingHeight()
    {
        if (!floatOnWater)
            return getRestingHeight();
        // As Driveable#applyGravityAndBuoyancy: a declared draft settles the core box bottom that far below the
        // surface, otherwise the lowest wheel anchor floats at the surface, lowered by FloatOffset for vehicles.
        ResolvedVehiclePhysics physics = getResolvedPhysics();
        CollisionBox core = health.get(EnumDriveablePart.CORE);
        if (physics.draftM() != null && !ModCommonConfig.forceLegacyMovement(physics.category()) && core != null && core.getWidth() > 0F && core.getHeight() > 0F && core.getDepth() > 0F)
            return (float) (-getModelDraftM() - core.asAabb().minY * Math.max(1.0E-4F, getModelScale()));
        float lowestAnchor = getLowestWheelAnchor();
        if (Float.isNaN(lowestAnchor))
            return getRestingHeight();
        return (this instanceof VehicleType ? floatOffset : 0F) - lowestAnchor;
    }

    @Override
    public Optional<AABB> getCoreBounds()
    {
        CollisionBox core = health.get(EnumDriveablePart.CORE);
        return core == null ? Optional.empty() : Optional.of(core.asAabb());
    }

    @Override
    public Optional<AABB> getBounds()
    {
        return health.values().stream().filter(Objects::nonNull).map(CollisionBox::asAabb).reduce(AABB::minmax);
    }

    public List<ShootPoint> shootPoints(boolean secondaryWeapon)
    {
        return Collections.unmodifiableList(secondaryWeapon ? shootPointsSecondary : shootPointsPrimary);
    }

    /**
     * Moves one shoot point to {@code modelPixels}, for the shoot-point debug command.
     *
     * <p>
     * Rewrites the point's offset rather than its root so the mount itself is
     * left alone: a root that is a {@link PilotGun} stays the same object, keeps
     * its ammunition and stays out of {@link #pilotGuns} twice. Since the firing
     * path reads root plus offset as the muzzle, the point lands exactly where
     * asked either way.
     * </p>
     *
     * @param modelPixels
     *            the new muzzle, in the units and convention of a type file
     * @return false when this weapon bank has no point at {@code index}
     */
    public boolean setDebugShootPoint(boolean secondaryWeapon, int index, Vector3f modelPixels)
    {
        List<ShootPoint> points = secondaryWeapon ? shootPointsSecondary : shootPointsPrimary;
        if (index < 0 || index >= points.size())
            return false;
        rememberAuthoredShootPoints(secondaryWeapon);
        moveShootPoint(points, index, modelPixels, true);
        return true;
    }

    /**
     * Moves one shoot point onto a muzzle measured off the model while the content
     * is loading. Unlike the debug overrides this becomes the type's baseline, so
     * {@code /flansdebug shootpoint reset} keeps it.
     *
     * @param modelPixels
     *            the measured muzzle, in the units and convention of a type file
     * @return false when this weapon bank has no point at {@code index}
     */
    public boolean applyMeasuredShootPoint(boolean secondaryWeapon, int index, Vector3f modelPixels)
    {
        List<ShootPoint> points = secondaryWeapon ? shootPointsSecondary : shootPointsPrimary;
        if (index < 0 || index >= points.size())
            return false;
        moveShootPoint(points, index, modelPixels, false);
        return true;
    }

    /**
     * Moves one seat's {@code GunOrigin} onto the muzzle measured off the model
     * while the content is loading, as the new baseline of the type.
     *
     * @return false when the seat does not exist or mounts no gun
     */
    public boolean applyMeasuredGunOrigin(int seatIndex, Vector3f modelPixels)
    {
        SeatInfo seat = getSeat(seatIndex);
        if (!isGunOfTheModel(seat) || seat.getAuthoredBarrels() > 0)
            return false;
        seat.setGunOrigin(new Vector3f(modelPixels.x / 16F, modelPixels.y / 16F, modelPixels.z / 16F));
        return true;
    }

    /**
     * Gives one shoot point the barrels of a twin or quad mount measured off the
     * model, so it fires from each of them in turn.
     *
     * @param offsetPixels
     *            each barrel's muzzle relative to the point's, in type-file pixels
     * @return false when this weapon bank has no point at {@code index}
     */
    public boolean applyMeasuredBarrels(boolean secondaryWeapon, int index, List<Vector3f> offsetPixels)
    {
        List<ShootPoint> points = secondaryWeapon ? shootPointsSecondary : shootPointsPrimary;
        if (index < 0 || index >= points.size())
            return false;
        points.set(index, points.get(index).withBarrels(toBlocks(offsetPixels)));
        return true;
    }

    /**
     * Gives one seat's gun the barrels of a twin or quad mount measured off the model.
     *
     * @param offsetPixels
     *            each barrel's muzzle relative to the seat's {@code GunOrigin}, in type-file pixels
     * @return false when the seat does not exist or mounts no gun
     */
    public boolean applyMeasuredGunBarrels(int seatIndex, List<Vector3f> offsetPixels)
    {
        SeatInfo seat = getSeat(seatIndex);
        if (!isGunOfTheModel(seat))
            return false;
        seat.setGunBarrels(toBlocks(offsetPixels));
        return true;
    }

    /**
     * Gives a seat gun the point its model turns it round as it aims, measured off the model.
     *
     * @param pixels
     *            the pivot in type-file pixels, in the frame of the seat's {@code GunOrigin}
     */
    public boolean applyMeasuredGunPivot(int seatIndex, Vector3f pixels)
    {
        SeatInfo seat = getSeat(seatIndex);
        if (!isGunOfTheModel(seat))
            return false;
        seat.setGunPivot(new Vector3f(pixels.x / 16F, pixels.y / 16F, pixels.z / 16F));
        return true;
    }

    /** Whether the model holds this seat's gun. Of a handheld gun it holds only the mount, whose end is no muzzle. */
    private static boolean isGunOfTheModel(@Nullable SeatInfo seat)
    {
        return seat != null && seat.getGunType() != null && !HandheldGunMount.isMounted(seat);
    }

    private static List<Vector3f> toBlocks(List<Vector3f> pixels)
    {
        return pixels.stream().map(offset -> new Vector3f(offset.x / 16F, offset.y / 16F, offset.z / 16F)).toList();
    }

    /**
     * Rewrites a point's offset rather than its root, so the mount keeps its
     * identity while the firing path, which reads root plus offset, lands on
     * {@code modelPixels}. Its barrels move with it.
     */
    private static void moveShootPoint(List<ShootPoint> points, int index, Vector3f modelPixels, boolean debugOverride)
    {
        ShootPoint point = points.get(index);
        DriveablePosition root = point.getRootPos();
        Vector3f offset = new Vector3f(modelPixels.x / 16F - root.getPosition().x, modelPixels.y / 16F - root.getPosition().y, modelPixels.z / 16F - root.getPosition().z);
        points.set(index, point.movedTo(offset, debugOverride));
    }

    /**
     * Appends a shoot point at {@code modelPixels}, for the shoot-point debug command.
     * Needed because a definition that declares none, as a {@code BarrelPosition}-only
     * tank does for its secondary bank, has nothing to move.
     *
     * @return the index of the new point
     */
    public int addDebugShootPoint(boolean secondaryWeapon, Vector3f modelPixels, @Nullable EnumDriveablePart part)
    {
        List<ShootPoint> points = secondaryWeapon ? shootPointsSecondary : shootPointsPrimary;
        rememberAuthoredShootPoints(secondaryWeapon);

        Vector3f position = new Vector3f(modelPixels.x / 16F, modelPixels.y / 16F, modelPixels.z / 16F);
        points.add(new ShootPoint(new DriveablePosition(position, part), new Vector3f(), true));
        return points.size() - 1;
    }

    /**
     * Moves one seat's {@code GunOrigin}, for the shoot-point debug command.
     *
     * @return false when the seat does not exist or mounts no gun
     */
    public boolean setDebugGunOrigin(int seatIndex, Vector3f modelPixels)
    {
        SeatInfo seat = getSeat(seatIndex);
        if (seat == null || seat.getGunType() == null)
            return false;
        authoredGunOrigins.computeIfAbsent(seatIndex, ignored -> seat.getGunOrigin());
        seat.setGunOrigin(new Vector3f(modelPixels.x / 16F, modelPixels.y / 16F, modelPixels.z / 16F));
        return true;
    }

    public boolean isGunOriginOverridden(int seatIndex)
    {
        return authoredGunOrigins.containsKey(seatIndex);
    }

    public boolean hasDebugOverrides()
    {
        return !authoredShootPoints.isEmpty() || !authoredGunOrigins.isEmpty();
    }

    /** Restores every shoot point and {@code GunOrigin} the debug command has moved. */
    public void resetDebugOverrides()
    {
        for (Map.Entry<Boolean, List<ShootPoint>> entry : authoredShootPoints.entrySet())
        {
            List<ShootPoint> points = Boolean.TRUE.equals(entry.getKey()) ? shootPointsSecondary : shootPointsPrimary;
            points.clear();
            points.addAll(entry.getValue());
        }
        authoredShootPoints.clear();

        for (Map.Entry<Integer, Vector3f> entry : authoredGunOrigins.entrySet())
        {
            SeatInfo seat = getSeat(entry.getKey());
            if (seat != null)
                seat.setGunOrigin(entry.getValue());
        }
        authoredGunOrigins.clear();
    }

    private void rememberAuthoredShootPoints(boolean secondaryWeapon)
    {
        authoredShootPoints.computeIfAbsent(secondaryWeapon, s -> List.copyOf(BooleanUtils.isTrue(s) ? shootPointsSecondary : shootPointsPrimary));
    }

    public boolean alternate(boolean secondaryWeapon)
    {
        return secondaryWeapon ? alternateSecondary : alternatePrimary;
    }

    /**
     * The cadence between shots of a weapon bank.
     *
     * <p>
     * A bank firing mounted guns takes its cadence from the gun, because the
     * gun is what fires: the vehicle only overrides that by stating a rate of its
     * own for the bank. {@code ReadWeaponsFromGunTypes} removes even that, handing
     * the gun the last word. A bank firing the vehicle's own ordnance has no gun
     * to defer to and always uses the bank's figure.
     */
    public float shootDelay(boolean secondaryWeapon)
    {
        if (firesIndependently(secondaryWeapon))
            return (float) shootPoints(secondaryWeapon).stream().filter(point -> !point.needsAttachment()).mapToDouble(this::gunDelay).min().orElse(1D);
        GunType gunType = getPilotGunType(secondaryWeapon);
        if (gunType != null && (readWeaponsFromGunTypes || !shootDelayDeclared(secondaryWeapon)))
            return gunType.getShootDelay(null);
        return secondaryWeapon ? shootDelaySecondary : shootDelayPrimary;
    }

    /** @return whether each gun of the bank keeps its own rate of fire */
    public boolean firesIndependently(boolean secondaryWeapon)
    {
        return gunsFireIndependently && weaponType(secondaryWeapon) == EnumWeaponType.GUN;
    }

    /** @return ticks between two shots of the gun at a point, in a bank whose guns fire independently */
    public float gunDelay(ShootPoint point)
    {
        GunType gun = point.getRootPos() instanceof PilotGun pilotGun ? pilotGun.getType() : null;
        return gun == null ? 1F : gun.getShootDelay(null);
    }

    /** @return the ammunition slots of the bomb racks and rocket launchers that attachments bring, whose loads are seen from outside */
    public List<Integer> getAttachmentStoreSlots()
    {
        return Stream.of(false, true).filter(bank -> weaponType(bank) != EnumWeaponType.GUN).flatMap(bank -> shootPoints(bank).stream()).filter(ShootPoint::needsAttachment).map(this::getAmmoSlot)
            .filter(slot -> slot >= 0).toList();
    }

    /** @return the ammunition slot of the gun at a shoot point, or -1 for a point without a gun */
    public int getAmmoSlot(ShootPoint point)
    {
        return point.getRootPos() instanceof PilotGun gun ? numPassengerGunners + pilotGuns.indexOf(gun) : -1;
    }

    /** @return the attachment that brings the gun of an ammunition slot, or an empty name for a gun of the driveable itself */
    public String getAttachmentOfAmmoSlot(int ammoSlot)
    {
        return attachmentGuns.getOrDefault(ammoSlot - numPassengerGunners, StringUtils.EMPTY);
    }

    /** @return ticks between pulling the bank's trigger and the round leaving; 0 for at once */
    public int launchDelay(boolean secondaryWeapon)
    {
        return secondaryWeapon ? launchDelaySecondary : launchDelayPrimary;
    }

    /** @return whether the bank fires where the pilot looks rather than where the driveable points */
    public boolean isPilotAimed(boolean secondaryWeapon)
    {
        return secondaryWeapon ? pilotAimedSecondary : pilotAimedPrimary;
    }

    public boolean shootDelayDeclared(boolean secondaryWeapon)
    {
        return secondaryWeapon ? shootDelayDeclaredSecondary : shootDelayDeclaredPrimary;
    }

    /**
     * How long a full reload of this bank takes, in ticks.
     *
     * <p>
     * For the vehicle's own ordnance this is the longest figure the pack states
     * anywhere for the bank - its reload keys and every one of its timing keys -
     * so a pack that expresses a tank's cycle as {@code ShellDelay} alone keeps the
     * cycle it always had, and one that states both gets the slower of the two
     * rather than whichever key happens to be read last.
     *
     * <p>
     * For a bank firing mounted guns the gun's own reload time stands in,
     * unless the vehicle states a reload time for the bank;
     * {@code ReadWeaponsFromGunTypes} again hands the gun the last word.
     *
     * <p>
     * A bank firing {@code magazineRounds} of one reloads after every shot, so the
     * shorter of reload and cadence wins; see {@link GunHandlingTiming#reloadWait}.
     */
    public float reloadTime(boolean secondaryWeapon, int magazineRounds)
    {
        int bankReload = secondaryWeapon ? reloadTimeSecondary : reloadTimePrimary;
        GunType gunType = getPilotGunType(secondaryWeapon);
        if (gunType != null && (readWeaponsFromGunTypes || bankReload <= 0 && reloadTimeShared <= 0))
            return GunHandlingTiming.reloadWait(gunType.getReloadTime(), gunType.getShootDelay(null), magazineRounds);

        float longestDelay = secondaryWeapon ? longestDeclaredDelaySecondary : longestDeclaredDelayPrimary;
        return GunHandlingTiming.reloadWait(Math.max(bankReload, reloadTimeShared), Math.max(longestDelay, shootDelay(secondaryWeapon)), magazineRounds);
    }

    /**
     * Rounds this bank fires between full reloads, or zero to let the loaded
     * ammunition item's own round count decide.
     */
    public int reloadRounds(boolean secondaryWeapon)
    {
        return Math.max(0, secondaryWeapon ? reloadRoundsSecondary : reloadRoundsPrimary);
    }

    /** The sound a full reload of this bank plays, preferring the bank's own over the shared one. */
    public String reloadSound(boolean secondaryWeapon)
    {
        return StringUtils.firstNonBlank(secondaryWeapon ? reloadSoundSecondary : reloadSoundPrimary, reloadSoundShared, StringUtils.EMPTY);
    }

    /** The GunType referenced by the AddGun/PilotGun mount used for this weapon bank, if any. */
    @Nullable
    public GunType getPilotGunType(boolean secondaryWeapon)
    {
        for (ShootPoint point : shootPoints(secondaryWeapon))
        {
            if (point.getRootPos() instanceof PilotGun pilotGun)
            {
                GunType gunType = pilotGun.getType();
                if (gunType != null)
                    return gunType;
            }
        }
        return null;
    }

    /**
     * @param serverLifetime the server's wreck lifetime in ticks, 0 when wrecks are off
     * @return ticks this machine's wreck lasts: its own lifetime when shorter than the server's, which also turns wrecks off
     */
    public int wreckLifetimeTicks(int serverLifetime)
    {
        return resolveWreckLifetime(serverLifetime, wreckLifetime);
    }

    /** @return the authored wreck lifetime capped by the server's, the server's when none is authored, 0 when wrecks are off */
    public static int resolveWreckLifetime(int serverLifetime, int authoredLifetime)
    {
        if (serverLifetime <= 0)
            return 0;
        return authoredLifetime > 0 ? Math.min(serverLifetime, authoredLifetime) : serverLifetime;
    }

    public boolean hidesOccupants(boolean doorsOpen)
    {
        return setPlayerInvisible || (doorsOpen ? setPlayerInvisibleOnDoorOpen : setPlayerInvisibleOnDoorClose);
    }

    public boolean hidesOccupants(boolean doorsOpen, int seatIndex)
    {
        SeatInfo seat = getSeat(seatIndex);
        return hidesOccupants(doorsOpen) || seat != null && seat.isInvisiblePassenger();
    }

    public String shootSound(boolean secondaryWeapon)
    {
        String bankSound = secondaryWeapon ? shootSoundSecondary : shootSoundPrimary;
        if (StringUtils.isNotBlank(bankSound))
            return bankSound;
        EnumWeaponType bankType = weaponType(secondaryWeapon);
        if (bankType == EnumWeaponType.SHELL && StringUtils.isNotBlank(shellSound))
            return shellSound;
        if (bankType == EnumWeaponType.BOMB && StringUtils.isNotBlank(bombSound))
            return bombSound;
        return shootSound;
    }

    public List<ShootParticle> shootParticle(boolean secondaryWeapon)
    {
        return Collections.unmodifiableList(secondaryWeapon ? shootParticlesSecondary : shootParticlesPrimary);
    }

    public EnumFireMode fireMode(boolean secondaryWeapon)
    {
        return secondaryWeapon ? modeSecondary : modePrimary;
    }

    public boolean hasDefaultMuzzleFlash(boolean secondaryWeapon)
    {
        return defaultMuzzleFlash && (secondaryWeapon ? muzzleFlashSecondary : muzzleFlashPrimary);
    }

    public EnumWeaponType weaponType(boolean secondaryWeapon)
    {
        return secondaryWeapon ? secondary : primary;
    }

    @Override
    public boolean hasBarrelRecoil(boolean secondaryWeapon)
    {
        return weaponType(secondaryWeapon) == EnumWeaponType.SHELL;
    }

    @Override
    public boolean hasCartridgeEjection(boolean secondaryWeapon)
    {
        EnumWeaponType weapon = weaponType(secondaryWeapon);
        return weapon == EnumWeaponType.GUN || weapon == EnumWeaponType.SHELL;
    }

    private int readScreenShake(String key, int fallback, TypeFile file)
    {
        float value = readValue(key, (float) fallback, file);
        return Float.isFinite(value) ? Math.round(Mth.clamp(value, 0F, MAX_SCREEN_SHAKE)) : fallback;
    }

    /** @return the field-of-view punch a shot from this bank gives all who hear it, fading with distance; 0 for none */
    public int simpleScreenShake(boolean secondaryWeapon)
    {
        return secondaryWeapon ? secondaryScreenShake : primaryScreenShake;
    }

    /** @return the {@code cannonRecoil} punch a main gun shot gives those within {@link #CANNON_RECOIL_RANGE}; 0 when the fancy kick replaces it */
    public int cannonRecoilShake(boolean secondaryWeapon)
    {
        return secondaryWeapon || fancyScreenShake ? 0 : cannonRecoil;
    }

    /**
     * The camera kick a shot from the given bank sends to nearby players, or null when it sends none.
     * Shells and missiles from either bank, and guns on the primary bank, kick like the main gun; guns
     * on the secondary bank kick like the coaxial machine gun, and only when {@code CoaxRecoil} is set.
     */
    @Nullable
    public ScreenShake screenShake(boolean secondaryWeapon)
    {
        if (!fancyScreenShake || fancyScreenShakeRange <= 0F)
            return null;
        ScreenShake shake = switch (weaponType(secondaryWeapon))
        {
            case SHELL, MISSILE -> new ScreenShake(fancyScreenShakePrimaryIntensity, fancyScreenShakePrimaryDuration);
            case GUN -> {
                if (!secondaryWeapon)
                    yield new ScreenShake(fancyScreenShakePrimaryIntensity, fancyScreenShakePrimaryDuration);
                yield coaxRecoil ? new ScreenShake(fancyScreenShakeCoaxIntensity, fancyScreenShakeCoaxDuration) : null;
            }
            default -> null;
        };
        return shake == null || shake.intensity() <= 0F || shake.durationSeconds() <= 0F ? null : shake;
    }

    public int numEngines()
    {
        return 1;
    }

    public int getNumEngines()
    {
        return numEngines();
    }

    /** Whether the driveable can be crafted with this engine. */
    public boolean acceptsEngine(PartType part)
    {
        if (part.getCategory() != PartType.Category.ENGINE || !part.worksWith(getType()))
            return false;
        return requiredEngine.isEmpty() || requiredEngine.equalsIgnoreCase(part.getOriginalShortName()) || part == InfoType.getInfoType(requiredEngine, contentPack);
    }

    /** The engine of one that was not crafted: the only one it takes, or else the one chosen by definition and configuration. */
    @Nullable
    public PartType findDefaultEngine()
    {
        if (!requiredEngine.isEmpty() && InfoType.getInfoType(requiredEngine, contentPack) instanceof PartType required && acceptsEngine(required))
            return required;
        return PartType.getDefaultEngine(getType(), contentPack, engine);
    }

    // Base implementation of a hook; overriding subclasses use the parameter.
    @SuppressWarnings("java:S1172")
    public List<ItemStack> getItemsRequired(DriveablePart part, @Nullable PartType engine)
    {
        if (part == null)
            return List.of();
        List<ItemStack> stacks = resolveRecipe(partwiseRecipe.getOrDefault(part.getType(), List.of()));
        for (int index = 0; index < pilotGuns.size(); index++)
        {
            PilotGun gun = pilotGuns.get(index);
            if (gun.getPart() == part.getType() && !attachmentGuns.containsKey(index))
                ModUtils.getItemStack(gun.getType()).ifPresent(stacks::add);
        }
        for (SeatInfo seat : seats)
        {
            if (seat != null && seat.getPart() == part.getType())
                ModUtils.getItemStack(seat.getGunType()).ifPresent(stacks::add);
        }
        return stacks;
    }

    public float getRecommendedScale()
    {
        return 100F / Math.max(1F, cameraDistance);
    }

    public List<ItemStack> getDriveableRecipe()
    {
        return resolveRecipe(driveableRecipe);
    }

    public void validateRecipeIngredients()
    {
        getDriveableRecipe();
        partwiseRecipe.values().forEach(this::resolveRecipe);
    }

    private List<ItemStack> resolveRecipe(List<RecipeIngredient> refs)
    {
        List<ItemStack> stacks = new ArrayList<>();
        for (RecipeIngredient ref : refs)
        {
            ItemStack stack = ref.resolve();
            if (!stack.isEmpty())
                stacks.add(stack);
        }
        return stacks;
    }

    private void readShootPoints(String key, List<ShootPoint> destination, TypeFile file)
    {
        for (String[] values : readValuesInLines(key, file).orElse(List.of()))
        {
            if (values.length == 0)
                continue;
            if (values.length == 1 && "none".equalsIgnoreCase(values[0]))
                continue;
            if (values.length < 3)
            {
                logError(key + " expects at least x y z", file);
                continue;
            }
            try
            {
                destination.add(parseShootPoint(values, true));
            }
            catch (RuntimeException ex)
            {
                logError(COULD_NOT_PARSE + key, file, ex);
            }
        }
    }

    /** Reads {@code AttachmentShootPoint <attachment> <Primary|Secondary> x y z [part] [gun] [offset x y z]}. */
    private void readAttachmentShootPoints(TypeFile file)
    {
        for (String[] values : readValuesInLines("AttachmentShootPoint", file, 5).orElse(List.of()))
        {
            boolean secondaryBank = "Secondary".equalsIgnoreCase(values[1]);
            if (!secondaryBank && !"Primary".equalsIgnoreCase(values[1]))
            {
                logError("AttachmentShootPoint expects an attachment, Primary or Secondary, and x y z", file);
                continue;
            }
            try
            {
                ShootPoint point = parseShootPoint(Arrays.copyOfRange(values, 2, values.length), false).onAttachment(values[0]);
                if (point.getRootPos() instanceof PilotGun)
                    attachmentGuns.put(pilotGuns.size() - 1, values[0]);
                (secondaryBank ? shootPointsSecondary : shootPointsPrimary).add(point);
            }
            catch (RuntimeException ex)
            {
                logError(COULD_NOT_PARSE + "AttachmentShootPoint", file, ex);
            }
        }
    }

    /**
     * @param values
     *            {@code x y z [part] [gun] [offset x y z]}
     * @param inRecipe
     *            whether the driveable is crafted with its gun
     */
    private ShootPoint parseShootPoint(String[] values, boolean inRecipe)
    {
        Vector3f root = modelVector(values, 0);
        int cursor = 3;
        EnumDriveablePart part = EnumDriveablePart.CORE;
        if (cursor < values.length)
        {
            EnumDriveablePart parsedPart = EnumDriveablePart.getPart(values[cursor]);
            if (parsedPart != null)
            {
                part = parsedPart;
                cursor++;
            }
        }

        DriveablePosition rootPosition;
        if (cursor < values.length && !isFloat(values[cursor]))
        {
            String gunName = values[cursor++];
            PilotGun gun = new PilotGun(root, part, gunName, contentPack);
            pilotGuns.add(gun);
            rootPosition = gun;
            if (inRecipe)
                driveableRecipe.add(RecipeIngredient.parse(gunName, 1, contentPack));
        }
        else
            rootPosition = new DriveablePosition(root, part);

        Vector3f offset = values.length >= cursor + 3 ? modelVector(values, cursor) : new Vector3f();
        return new ShootPoint(rootPosition, offset);
    }

    static EnumWeaponType inferGunBank(EnumWeaponType declared, List<ShootPoint> points)
    {
        if (declared == EnumWeaponType.NONE && points.stream().anyMatch(point -> point.getRootPos() instanceof PilotGun))
            return EnumWeaponType.GUN;
        return declared;
    }

    private void readLegacyGuns(TypeFile file)
    {
        for (String[] values : readValuesInLines("AddGun", file).orElse(List.of()))
        {
            if (values.length == 0)
                continue;
            try
            {
                Vector3f position;
                EnumDriveablePart part;
                String gunName;
                Vector3f offset = new Vector3f();
                if (values.length == 1)
                {
                    position = new Vector3f();
                    part = EnumDriveablePart.CORE;
                    gunName = values[0];
                }
                else if (values.length >= 5)
                {
                    position = modelVector(values, 0);
                    part = EnumDriveablePart.getPart(values[3]);
                    gunName = values[4];
                    if (values.length >= 8)
                        offset = modelVector(values, 5);
                }
                else
                {
                    logError("AddGun expects either a gun name or x y z part gun [offset x y z]", file);
                    continue;
                }
                PilotGun gun = new PilotGun(position, part, gunName, contentPack);
                pilotGuns.add(gun);
                shootPointsSecondary.add(new ShootPoint(gun, offset));
                driveableRecipe.add(RecipeIngredient.parse(gunName, 1, contentPack));
                secondary = EnumWeaponType.GUN;
            }
            catch (RuntimeException ex)
            {
                logError("Could not parse AddGun", file, ex);
            }
        }
    }

    /** Explicit particles for one passenger gun; absent seats preserve legacy visuals. */
    public List<ShootParticle> getShootParticlesPassenger(int seat)
    {
        return Collections.unmodifiableList(shootParticlesPassenger.getOrDefault(seat, List.of()));
    }

    private void readShootParticles(String key, List<ShootParticle> destination, TypeFile file)
    {
        forEachLine(key, file, 4, values -> destination.add(new ShootParticle(values[0], Float.parseFloat(values[1]), Float.parseFloat(values[2]), Float.parseFloat(values[3]))));
    }

    private void readLegacyWeaponPosition(String key, EnumDriveablePart part, EnumWeaponType weapon, TypeFile file)
    {
        List<String[]> lines = readValuesInLines(key, file).orElse(List.of());
        if (!lines.isEmpty())
            primary = weapon;
        for (String[] values : lines)
        {
            if (values == null || values.length < 3)
                continue;
            try
            {
                Vector3f offset = values.length >= 6 ? modelVector(values, 3) : new Vector3f();
                shootPointsPrimary.add(new ShootPoint(new DriveablePosition(modelVector(values, 0), part), offset));
            }
            catch (RuntimeException ex)
            {
                logError(COULD_NOT_PARSE + key, file, ex);
            }
        }
    }

    private void readPositionLines(String key, List<DriveablePosition> destination, TypeFile file, boolean indexed)
    {
        forEachLine(key, file, indexed ? 5 : 4, values ->
        {
            int start = indexed ? 1 : 0;
            destination.add(new DriveablePosition(modelVector(values, start), EnumDriveablePart.getPart(values[start + 3])));
        });
    }

    private void readVectorValueLines(String key, List<Vector3f> destination, TypeFile file, float scale)
    {
        readLines(key, file).ifPresent(lines -> lines.stream().filter(StringUtils::isNotBlank).forEach(value ->
        {
            try
            {
                destination.add(parseVector(value, scale));
            }
            catch (RuntimeException ex)
            {
                logError(COULD_NOT_PARSE + key, file, ex);
            }
        }));
    }

    /** Reads shapes of the solid hull. An optional part name after the corners lets a shape vanish with that part. */
    private void readMeshLines(String key, EnumDriveablePart defaultPart, TypeFile file)
    {
        forEachLine(key, file, 10, values ->
        {
            Vector3f position = parseVector(values[0], 1F / 16F);
            Vector3f size = parseVector(values[1], 1F / 16F);
            List<Vector3f> vertices = new ArrayList<>(8);
            for (int i = 2; i < 10; i++)
                vertices.add(parseVector(values[i], 1F / 16F));
            EnumDriveablePart part = values.length > 10 ? EnumDriveablePart.getPart(values[10]) : defaultPart;
            if (part == null)
            {
                logError("Unknown driveable part in " + key + ": " + values[10], file);
                part = defaultPart;
            }
            collisionMeshes.add(new CollisionMesh(position, size, vertices, part));
        });
    }

    private void readRawMeshLines(String key, EnumDriveablePart part, TypeFile file)
    {
        // Some generators include an unused compatibility token after size,
        // while documented raw lines contain exactly 30 numeric values.
        forEachLine(key, file, 30, values ->
        {
            Vector3f position = modelVector(values, 0);
            Vector3f size = modelVector(values, 3);
            int vertexStart = values.length >= 31 ? 7 : 6;
            List<Vector3f> vertices = new ArrayList<>(8);
            for (int i = 0; i < 8 && vertexStart + i * 3 + 2 < values.length; i++)
                vertices.add(modelVector(values, vertexStart + i * 3));
            if (vertices.size() == 8)
                collisionMeshes.add(new CollisionMesh(position, size, vertices, part));
        });
    }

    /** Lazily compiled once per immutable content type and shared by entities. */
    public DriveableCollisionProfile getCollisionProfile()
    {
        DriveableCollisionProfile cached = collisionProfile.get();
        if (cached == null)
        {
            synchronized (this)
            {
                cached = collisionProfile.get();
                if (cached == null)
                {
                    cached = DriveableCollisionProfile.compile(this);
                    collisionProfile.set(cached);
                }
            }
        }
        return cached;
    }

    private void readSeatVectorLines(String key, TypeFile file, SeatVectorSetter setter, boolean modelUnits)
    {
        int minimumValues = 4;
        forEachLine(key, file, minimumValues, values ->
        {
            SeatInfo seat = getSeat(Integer.parseInt(values[0]));
            if (seat != null)
            {
                Vector3f vector = new Vector3f(parseLegacyFloat(values[1]), parseLegacyFloat(values[2]), values.length > 3 ? parseLegacyFloat(values[3]) : 0F);
                if (modelUnits)
                    vector.scale(1F / 16F);
                setter.set(seat, vector);
            }
        });
    }

    /** @return the colour with one 8-bit channel, at this bit shift, replaced by the value clamped to 0-255 */
    static int withChannel(int rgb, int shift, int value)
    {
        return (rgb & ~(0xFF << shift)) | (Mth.clamp(value, 0, 255) << shift);
    }

    /** Reads the open mounts that carry a seat's gun as the weapon soldiers hold. The other keys belong to the {@code HandheldGun} of their seat. */
    protected void readHandheldGuns(TypeFile file)
    {
        readSeatVectorLines("HandheldGun", file, (seat, pivot) -> seat.setHandheldGun(new HandheldGunMount(pivot)), true);
        readSeatVectorLines("HandheldGunAxis", file, (seat, axis) -> updateHandheldGun(seat, mount -> mount.setAxis(axis)), true);
        readSeatVectorLines("HandheldGunGrip", file, (seat, grip) -> updateHandheldGun(seat, mount -> mount.setGrip(grip)), false);
        forEachLine("HandheldGunScale", file, 2, values ->
        {
            float scale = parseLegacyFloat(values[1]);
            updateHandheldGun(getSeat(Integer.parseInt(values[0])), mount -> mount.setScale(scale));
        });
    }

    private static void updateHandheldGun(@Nullable SeatInfo seat, Consumer<HandheldGunMount> update)
    {
        if (seat != null && seat.getHandheldGun() != null)
            update.accept(seat.getHandheldGun());
    }

    /** @return whether the driver shares the gun of any passenger seat */
    public boolean hasSharedGun()
    {
        for (SeatInfo seat : seats)
            if (seat != null && !seat.isDriver() && seat.isSharedGun())
                return true;
        return false;
    }

    private void readSeatBooleanLines(String key, TypeFile file, SeatBooleanSetter setter)
    {
        forEachLine(key, file, 2, values ->
        {
            SeatInfo seat = getSeat(Integer.parseInt(values[0]));
            if (seat != null)
                setter.set(seat, parseBoolean(values[1]));
        });
    }

    private void readSeatIntLines(String key, TypeFile file, SeatIntSetter setter)
    {
        forEachLine(key, file, 2, values ->
        {
            SeatInfo seat = getSeat(Integer.parseInt(values[0]));
            if (seat != null)
                setter.set(seat, Integer.parseInt(values[1]));
        });
    }

    private void readSeatStringLines(String key, TypeFile file, SeatStringSetter setter)
    {
        forEachLine(key, file, 2, values ->
        {
            SeatInfo seat = getSeat(Integer.parseInt(values[0]));
            if (seat != null)
                setter.set(seat, values[1]);
        });
    }

    private void forEachLine(String key, TypeFile file, int minimumValues, Consumer<String[]> consumer)
    {
        for (String[] values : readValuesInLines(key, file).orElse(List.of()))
        {
            // Empty repeated directives occur in several established packs as
            // placeholders. They carry no data and are equivalent to omission.
            if (values == null || values.length == 0)
                continue;
            if (values.length < minimumValues)
            {
                String message = key + " expects at least " + minimumValues + " values";
                if (isIgnorableIncompleteLine(key))
                    logRecoverable(message, file);
                else
                    logError(message, file);
                continue;
            }
            try
            {
                consumer.accept(values);
            }
            catch (RuntimeException ex)
            {
                logError(COULD_NOT_PARSE + key, file, ex);
            }
        }
    }

    /** Incomplete lines of these keys cannot be interpreted and leave the driveable as if they were omitted. */
    private static boolean isIgnorableIncompleteLine(String key)
    {
        return switch (key)
        {
            case "SetupPart", "SetupArmoredPart", "RotatedPassengerOffset", "PassengerAimSpeed" -> true;
            default -> false;
        };
    }

    private static Vector3f rawVector(String[] values, int start)
    {
        return new Vector3f(parseLegacyFloat(values[start]), parseLegacyFloat(values[start + 1]), parseLegacyFloat(values[start + 2]));
    }

    private static Vector3f modelVector(String[] values, int start)
    {
        return rawVector(values, start).scale(1F / 16F);
    }

    private static Vector3f parseVector(String raw, float scale)
    {
        String cleaned = raw.trim().replace('[', ' ').replace(']', ' ').replace(',', ' ');
        String[] values = cleaned.trim().split("\\s+");
        if (values.length < 3)
            throw new IllegalArgumentException("Expected three vector values");
        return new Vector3f(parseVectorComponent(values[0], raw) * scale, parseVectorComponent(values[1], raw) * scale, parseVectorComponent(values[2], raw) * scale);
    }

    private static float parseVectorComponent(String component, String vector)
    {
        try
        {
            return Float.parseFloat(component);
        }
        catch (NumberFormatException exception)
        {
            Double recovered = recoverDecimal(component);
            if (recovered == null)
                throw exception;
            logRecoverable("vector '" + vector + "': reading '" + component + "' as " + recovered);
            return recovered.floatValue();
        }
    }

    private static boolean parseBoolean(String raw)
    {
        return "1".equals(raw) || Boolean.parseBoolean(raw);
    }

    private static float readFloatOrBoolean(String key, float fallback, TypeFile file)
    {
        String raw = readValue(key, null, file);
        if (raw == null)
            return fallback;
        if (raw.equalsIgnoreCase("true"))
            return 1F;
        if (raw.equalsIgnoreCase("false"))
            return 0F;
        try
        {
            return parseLegacyFloat(raw);
        }
        catch (RuntimeException ex)
        {
            logError("Invalid " + key + ": " + raw, file);
            return fallback;
        }
    }

    private static boolean isFloat(String raw)
    {
        try
        {
            parseLegacyFloat(raw);
            return true;
        }
        catch (RuntimeException ignored)
        {
            return false;
        }
    }

    private static boolean isInteger(String raw)
    {
        try
        {
            Integer.parseInt(raw);
            return true;
        }
        catch (RuntimeException ignored)
        {
            return false;
        }
    }

    protected static float parseLegacyFloat(String raw)
    {
        String value = raw.trim();
        int commaIndex = value.indexOf(',');
        if (commaIndex >= 0 && commaIndex == value.lastIndexOf(',') && value.indexOf('.') < 0)
            value = value.replace(',', '.');
        return Float.parseFloat(value);
    }

    private static int parseInt(String raw, int fallback, String context, TypeFile file)
    {
        try
        {
            return Integer.parseInt(raw);
        }
        catch (RuntimeException ex)
        {
            logError("Invalid " + context + ": " + raw, file);
            return fallback;
        }
    }

    private static String normalizeDye(String raw)
    {
        return raw.trim().toLowerCase(Locale.ROOT).replace("lightblue", "light_blue").replace("lightgray", "light_gray").replace("silver", "light_gray");
    }

    /**
     * Maps the old material-based harvesting presets onto stable 1.20 block and
     * mineable-tag name fragments. Keeping the generic tool fragment as well
     * makes this compatible with modded {@code mineable/*} tags.
     */
    private void addHarvestToolType(String raw)
    {
        String tool = raw.trim().toLowerCase(Locale.ROOT);
        switch (tool)
        {
            case "axe" -> Collections.addAll(materialsHarvested, "axe", "wood", "log", "plank", MATERIAL_PLANT, "vine");
            case "pickaxe", "drill" -> Collections.addAll(materialsHarvested, "pickaxe", "stone", "ore", "iron", "anvil", "rock");
            case "spade", "shovel", "excavator" -> Collections.addAll(materialsHarvested, "shovel", "dirt", "grass", "sand", "gravel", "snow", "clay", "ground");
            case "hoe", "combine" -> Collections.addAll(materialsHarvested, "hoe", "crop", MATERIAL_PLANT, "leaves", "vine", "cactus", "pumpkin", "melon", "gourd");
            case "tank" -> Collections.addAll(materialsHarvested, "axe", "wood", "log", "plank", MATERIAL_PLANT, "leaves", "cactus");
            default -> materialsHarvested.add(tool);
        }
    }

    private Vector3f scaledVector(String key, Vector3f fallback, TypeFile file)
    {
        Vector3f vector = readVector(key, null, file);
        return vector == null ? fallback : vector.scale(1F / 16F);
    }

    /**
     * Resolves a weapon bank's shoot delay under a deliberate, descending
     * precedence: an explicit delay in seconds first, then the rounds-per-minute
     * rate, then the bank's own delay key, then the legacy delay keys it
     * inherited. The first key actually present in the file wins, so a pack
     * that carries several of them for backwards compatibility still gets the
     * reading it intends.
     *
     * <p>
     * {@link #aliasFloat} cannot express this, because it lets the
     * <em>last</em> key present win.
     * <p>
     * What one weapon bank's timing keys add up to.
     *
     * @param delay
     *            the cadence between shots, by the precedence above
     * @param declared
     *            whether the pack stated any of these keys at all
     * @param longestDeclared
     *            the longest delay any stated key works out to, in ticks
     */
    private record BankTiming(float delay, boolean declared, float longestDeclared)
    {}

    private static BankTiming resolveBankTiming(TypeFile file, float current, String secondsKey, String roundsPerMinKey, String... delayKeys)
    {
        float chosen = -1F;
        float longest = 0F;

        Float seconds = readOptionalFloat(secondsKey, file);
        if (seconds != null)
        {
            chosen = ShotCooldown.clampDelay(seconds * 20F);
            longest = Math.max(longest, chosen);
        }
        Float roundsPerMin = readOptionalFloat(roundsPerMinKey, file);
        if (roundsPerMin != null)
        {
            float fromRate = delayFromRoundsPerMin(roundsPerMin);
            if (chosen < 0F)
                chosen = fromRate;
            longest = Math.max(longest, fromRate);
        }
        for (String key : delayKeys)
        {
            Float delay = readOptionalFloat(key, file);
            if (delay == null)
                continue;
            float fromDelay = ShotCooldown.clampDelay(delay);
            if (chosen < 0F)
                chosen = fromDelay;
            longest = Math.max(longest, fromDelay);
        }

        if (chosen >= 0F)
            return new BankTiming(chosen, true, longest);
        return new BankTiming(current >= 0F ? current : delayFromRoundsPerMin(DEFAULT_ROUNDS_PER_MIN), false, 0F);
    }

    /** A number of legacy vehicle definitions declare unused delay fields with no value. */
    private static Float readOptionalFloat(String key, TypeFile file)
    {
        return hasValueForConfigField(key, file) ? readFloat(key, file) : null;
    }

    private static float delayFromRoundsPerMin(float roundsPerMin)
    {
        return ShotCooldown.clampDelay(1200F / Math.max(1F, roundsPerMin));
    }

    private static float aliasFloat(float fallback, TypeFile file, String... keys)
    {
        float result = fallback;
        for (String key : keys)
            result = readOptionalValue(key, result, file);
        return result;
    }

    private static int aliasInt(int fallback, TypeFile file, String... keys)
    {
        int result = fallback;
        for (String key : keys)
            result = readValue(key, result, file);
        return result;
    }

    private static String aliasSound(String fallback, TypeFile file, String... keys)
    {
        String result = fallback;
        for (String key : keys)
            result = readSound(key, result, file);
        return result;
    }

    /** Sound played once when this driveable's engine finishes starting. */
    public String getEngineStartupSound()
    {
        return startEngineSound;
    }

    /** Length of {@link #getEngineStartupSound()}, used to defer the continuous engine loop. */
    public int getEngineStartupSoundLength()
    {
        return startEngineSoundLength;
    }

    /** Continuous sound used by a running engine while the throttle is neutral. */
    public String getEngineIdleLoopSound()
    {
        return StringUtils.firstNonBlank(idleSound, startSound, engineSound);
    }

    /** Legacy pitch range for dedicated idle sounds; engine fallbacks use the engine pitch curve. */
    public float getEngineIdleLoopPitchRange()
    {
        return 0F;
    }

    public boolean usesEngineSoundAsIdleLoop()
    {
        return StringUtils.isBlank(idleSound) && StringUtils.isBlank(startSound);
    }

    public EngineSoundPitch getEngineSoundPitchCurve(EngineSoundPitch defaults)
    {
        float base = Float.isFinite(engineSoundPitchBase) ? engineSoundPitchBase : defaults.base();
        float full;
        if (Float.isFinite(engineSoundPitchAt100))
        {
            full = Math.max(0F, engineSoundPitchAt100);
        }
        else
        {
            if (Float.isFinite(engineSoundPitchRange))
                full = base + engineSoundPitchRange;
            else
                full = defaults.full();
        }
        float half;
        if (Float.isFinite(engineSoundPitchAt50))
        {
            half = Math.max(0F, engineSoundPitchAt50);
        }
        else
        {
            if (Float.isFinite(engineSoundPitchRange))
                half = base + engineSoundPitchRange * 0.5F;
            else
                half = Float.isFinite(engineSoundPitchAt100) ? (base + full) * 0.5F : defaults.half();
        }
        return new EngineSoundPitch(base, half, full);
    }

    @FunctionalInterface
    private interface SeatVectorSetter
    {
        void set(SeatInfo seat, Vector3f value);
    }
    @FunctionalInterface
    private interface SeatBooleanSetter
    {
        void set(SeatInfo seat, boolean value);
    }
    @FunctionalInterface
    private interface SeatIntSetter
    {
        void set(SeatInfo seat, int value);
    }
    @FunctionalInterface
    private interface SeatStringSetter
    {
        void set(SeatInfo seat, String value);
    }

    @Override
    public void addLoot(LootTable table)
    {
        // Driveables are intentionally excluded from generic dungeon loot.
    }
}
