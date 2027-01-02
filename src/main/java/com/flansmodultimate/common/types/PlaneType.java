package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.api.driveables.DriveableKind;
import com.flansmodultimate.api.driveables.HoverManoeuvre;
import com.flansmodultimate.common.driveables.*;
import com.flansmodultimate.common.driveables.damage.DriveableExplosion;
import com.flansmodultimate.common.driveables.physics.*;
import com.flansmodultimate.common.eras.IssueDates;
import com.flansmodultimate.common.recipe.RecipeIngredient;
import com.flansmodultimate.config.ModCommonConfig;
import com.flansmodultimate.util.FlansLog;
import com.flansmodultimate.util.ModUtils;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.flansmodultimate.util.TypeReaderUtils.*;

@Getter
@NoArgsConstructor
public class PlaneType extends DriveableType
{
    /** The fork's quadcopter defaults: 80 km/h, 8 m/s climb, 35 degrees of tilt and 4 degrees of yaw a tick. */
    public static final QuadcopterPhysics.Profile DEFAULT_QUADCOPTER = new QuadcopterPhysics.Profile(80F, 8F, 35F, 4F);
    /** Greatest height in blocks at which a landing may begin to be heard. */
    public static final int MAX_LANDING_SOUND_HEIGHT = 64;
    protected String stukaSound = "";
    protected int stukaSoundLength = 1;
    protected int stukaSoundRange = 50;
    protected float stukaSpeed = 9000F;
    /** Labjac {@code flightCeiling}: blocks above sea level the aircraft levels off at. 0 means none. */
    protected float flightCeiling;
    /** Labjac {@code carrierLandable}: the aircraft can park on, take off from and land on carrier decks. */
    protected boolean carrierLandable;
    /** Labjac {@code helipadLandable}: the aircraft lands vertically and can also use helipads. */
    protected boolean helipadLandable;
    /** Labjac {@code parasitePlane}: a fighter that hangs from a mothership's hardpoint. */
    protected boolean parasitePlane;
    /** Labjac {@code projectileMass}: kilograms per cannon round, whose recoil slows the aircraft; 0 for none. */
    protected float projectileMass;
    /** Labjac {@code muzzleVelocity}: metres per second of the aircraft's cannon rounds, for their recoil. */
    protected float gunMuzzleVelocity = 1000F;
    /**
     * Labjac {@code missileVisible}: the last missile or bomb loaded hangs under each wing, at {@code missileWingSpan} to either
     * side, {@code missileForward} and {@code missileElevation}, in the frame the fork drew it in.
     */
    protected boolean missileVisible;
    protected float missileWingSpan = 4F;
    protected float missileForward = -1F;
    protected float missileElevation = -1F;
    /** Labjac {@code maxG}: the load the airframe takes before the pilot loses authority and it is overstressed; NaN for the fork's default. */
    protected float maxG = Float.NaN;
    /** Labjac {@code sonicBoomSound}: what those around hear when an afterburning aircraft goes fast; vanilla thunder when the pack has none. */
    protected String sonicBoomSound = "sonicboom";
    /** Labjac {@code RemoteDrone}: the aircraft can be flown from afar through a linked {@code RemoteDroneController}. */
    protected boolean remoteDrone;
    /** Labjac {@code RemoteDroneFlightMode}: the flight model it flies by; it forces {@link #mode} unless it inherits it. */
    protected EnumRemoteDroneFlightMode remoteDroneFlightMode = EnumRemoteDroneFlightMode.INHERIT;
    /** Labjac {@code RemoteDroneBreakBlocks}: whether a remote drone breaks the blocks it flies into, as other aircraft do. */
    protected boolean remoteDroneBreakBlocks;
    /** Labjac {@code RemoteDronePilotHUD}: whether a remote drone's pilot sees the aircraft's HUD over its camera feed. */
    protected boolean remoteDronePilotHud = true;
    /** Labjac {@code RemoteDroneStaticSound}: what a remote drone's pilot hears when its feed is lost to static; none when blank. */
    protected String remoteDroneStaticSound = StringUtils.EMPTY;
    /** Labjac {@code Kamikaze} warhead, or null for an aircraft without one. */
    @Nullable
    protected KamikazeWarhead kamikaze;
    /** Labjac {@code kamikazeBonus}: damage added to every ram, for an aircraft built to be flown into its target. */
    protected float ramBonusDamage;
    /** Labjac {@code QuadcopterMaxSpeedKmh}, {@code QuadcopterMaxClimbMps}, {@code QuadcopterMaxTiltDegrees} and {@code QuadcopterYawRate}. */
    protected QuadcopterPhysics.Profile quadcopterProfile = DEFAULT_QUADCOPTER;
    /** Weight weighed against a ship's {@code weightLimit}: the authored {@code Mass}, or the fork's 4000 kg. */
    protected float dockingMass = CarrierDocking.DEFAULT_AIRCRAFT_MASS;

    /** @return the traits the carrier rules read */
    public CarrierDocking.Aircraft getDockingTraits()
    {
        return new CarrierDocking.Aircraft(dockingMass, carrierLandable, helipadLandable, parasitePlane);
    }

    @Override
    public DriveableKind getDriveableKind()
    {
        return DriveableKind.PLANE;
    }

    @Override
    public boolean isHelicopter()
    {
        return mode == EnumPlaneMode.HELI;
    }

    @Override
    public String getEngineStartupSound()
    {
        return StringUtils.firstNonBlank(startEngineSound, startSound);
    }

    @Override
    public int getEngineStartupSoundLength()
    {
        return StringUtils.isNotBlank(startEngineSound) ? startEngineSoundLength : startSoundLength;
    }

    @Override
    public String getEngineIdleLoopSound()
    {
        return StringUtils.firstNonBlank(idleSound, engineSound);
    }

    @Override
    public float getEngineIdleLoopPitchRange()
    {
        if (!StringUtils.isBlank(idleSound))
            return 0F;
        return Float.isFinite(engineSoundPitchRange) ? engineSoundPitchRange : 1F;
    }

    @Override
    public boolean usesEngineSoundAsIdleLoop()
    {
        return StringUtils.isBlank(idleSound);
    }

    protected EnumPlaneMode mode = EnumPlaneMode.PLANE;
    protected float lookDownModifier = 1F;
    protected float lookUpModifier = 1F;
    protected float rollLeftModifier = 1F;
    protected float rollRightModifier = 1F;
    protected float turnLeftModifier = 1F;
    protected float turnRightModifier = 1F;
    /** Full ground-steering yaw rate at 10 km/h; does not affect flight controls. */
    protected float realTurnRateDegPerSec;
    protected float restingPitch;
    protected boolean spinWithoutTail;
    protected boolean heliThrottlePull = true;
    protected boolean newFlightControl;
    protected float lift = 1F;
    protected float takeoffSpeed = 0.5F;
    protected float maxSpeed = 2F;
    protected boolean supersonic;
    protected float wingArea = 1F;
    protected float maxThrust = 50F;
    protected float mass = 1000F;
    protected float emptyDrag = 1F;
    protected int planeShootDelay;
    protected int planeBombDelay;

    protected Vector3f wingPos1 = new Vector3f();
    protected Vector3f wingPos2 = new Vector3f();
    protected Vector3f wingRot1 = new Vector3f();
    protected Vector3f wingRot2 = new Vector3f();
    protected Vector3f wingRate = new Vector3f();
    protected Vector3f wingRotRate = new Vector3f();
    protected Vector3f wingWheelPos1 = new Vector3f();
    protected Vector3f wingWheelPos2 = new Vector3f();
    protected Vector3f wingWheelRot1 = new Vector3f();
    protected Vector3f wingWheelRot2 = new Vector3f();
    protected Vector3f wingWheelRate = new Vector3f();
    protected Vector3f wingWheelRotRate = new Vector3f();
    protected Vector3f bodyWheelPos1 = new Vector3f();
    protected Vector3f bodyWheelPos2 = new Vector3f();
    protected Vector3f bodyWheelRot1 = new Vector3f();
    protected Vector3f bodyWheelRot2 = new Vector3f();
    protected Vector3f bodyWheelRate = new Vector3f();
    protected Vector3f bodyWheelRotRate = new Vector3f();
    protected Vector3f tailWheelPos1 = new Vector3f();
    protected Vector3f tailWheelPos2 = new Vector3f();
    protected Vector3f tailWheelRot1 = new Vector3f();
    protected Vector3f tailWheelRot2 = new Vector3f();
    protected Vector3f tailWheelRate = new Vector3f();
    protected Vector3f tailWheelRotRate = new Vector3f();
    protected Vector3f wheelCoverPos1 = new Vector3f();
    protected Vector3f wheelCoverPos2 = new Vector3f();
    protected Vector3f wheelCoverRot1 = new Vector3f();
    protected Vector3f wheelCoverRot2 = new Vector3f();
    protected Vector3f wheelCoverRate = new Vector3f();
    protected Vector3f wheelCoverRotRate = new Vector3f();
    protected Vector3f wingFlapPos1 = new Vector3f();
    protected Vector3f wingFlapPos2 = new Vector3f();
    protected Vector3f wingFlapRot1 = new Vector3f();
    protected Vector3f wingFlapRot2 = new Vector3f();
    protected Vector3f wingFlapRate = new Vector3f();
    protected Vector3f wingFlapRotRate = new Vector3f();
    /** Retracts the wing wheels before closing their covers, and opens the covers before lowering the wheels */
    protected boolean gearCoverPriority;
    protected Vector3f doorPos1 = new Vector3f();
    protected Vector3f doorPos2 = new Vector3f();
    protected Vector3f doorRot1 = new Vector3f();
    protected Vector3f doorRot2 = new Vector3f();
    protected Vector3f doorRate = new Vector3f();
    protected Vector3f doorRotRate = new Vector3f();

    protected final List<Propeller> propellers = new ArrayList<>();
    protected final List<Propeller> heliPropellers = new ArrayList<>();
    protected final List<Propeller> heliTailPropellers = new ArrayList<>();
    /**
     * Legacy HasGear only chose whether the mount hint advertised the gear key;
     * the gear itself was always retractable, so the great majority of type
     * files never declare it. Defaulting to true keeps those planes working,
     * while a pack that opts out with {@code HasGear False} (helicopter skids,
     * fixed undercarriages) still keeps its gear planted.
     */
    protected boolean hasGear = true;
    /**
     * HasDoor is the same kind of legacy hint as {@link #hasGear}: it only chose
     * whether the toggle printed a message, while the automatic door handling
     * ran on every plane. No shipped type file declares it, so gating behaviour
     * on it switches the doors off everywhere.
     */
    protected boolean hasDoor = true;
    /**
     * Air brakes are standard equipment on this model: every fixed-wing type has
     * them unless a pack opts out with {@code HasAirBrake False}. A helicopter has
     * no airframe surface to stand into the airflow, so {@code Mode Heli} defaults
     * the other way. The deployed brake area itself comes from
     * {@code RealAirBrakeAreaM2}, or from wing area when that is not researched.
     */
    protected boolean hasAirBrake = true;
    private static final int DEFAULT_HYPERDRIVE_TANK = 1000;
    private static final float KILOWATTS_PER_HORSEPOWER = 0.7457F;
    private static final float KILOWATTS_PER_PS = 0.7355F;

    protected boolean hasAfterBurner;
    protected String afterBurnName = "Afterburner";
    /** Fuel burned while lit, relative to the same throttle without it */
    protected float afterBurnFuelPenalty = 1.5F;
    protected boolean afterburnWing;
    protected boolean afterburnWingFlipped;
    /** Rating without the afterburner or war emergency power; zero when not authored */
    protected float realDryThrustKn;
    protected float realDryPowerKw;
    /** Legacy cruise speed as a share of top speed; zero when not authored */
    protected float afterburnCruiseRatio;
    protected float airBrakeStrengthMultiplier = 1F;
    /** Whether the aircraft stops in the air and hovers there on its pilot's key. */
    protected boolean hasHover;
    /** What it is heard doing between the ground, its hover and free flight, besides its engine. */
    @Getter(AccessLevel.NONE)
    protected final Map<HoverManoeuvre, String> manoeuvreSounds = new EnumMap<>(HoverManoeuvre.class);
    @Getter(AccessLevel.NONE)
    protected final Map<HoverManoeuvre, Integer> manoeuvreSoundRanges = new EnumMap<>(HoverManoeuvre.class);
    /** Blocks above the ground at which the landing begins to be heard. */
    protected int landingSoundHeight = 15;
    /** What is heard of it once when it passes somebody closely at speed. */
    protected String flybySound = "";
    protected int flybySoundRange = -1;
    /** Least speed in km/h at which it is heard passing. */
    protected float flybySoundMinSpeed = 150F;
    /** Whether it flies to a goal and lands by itself on its pilot's key, for which it has to hover. */
    protected boolean hasAutopilot;
    /** Whether it pulls up by itself before it flies into the ground, unless its pilot switches that off. */
    protected boolean hasCrashPrevention;
    /** Speed in km/h at which it walks on its landing legs. 0 when it cannot. */
    protected float walkSpeedKmh;
    /** Whether it comes to its owner, follows and defends them while nobody sits in it, for which it has to walk and to have an autopilot. */
    protected boolean companion;
    /** Name of the plan of the rooms inside, or empty. Nothing here uses this and the entrance below; mods that build such rooms do. */
    protected String roomsPlan = "";
    /** The way into these rooms, or null. */
    @Nullable
    protected AccessPoint accessPoint;
    /** Whether it can leave the atmosphere. Nothing here uses this and the three values below; mods with a space of their own do. */
    protected boolean canReachOrbit;
    /** Whether it gets to orbit by itself. One that does not is carried there, and only comes down from it. */
    protected boolean canClimbToOrbit = true;
    /** Hyperdrive class after the lore: 1 is normal, 0.5 twice as fast, 2 half as fast. 0 without a hyperdrive. */
    protected float hyperdriveClass;
    /** Units of {@link PartType#getHyperdriveFuel() hyperdrive fuel} its hyperdrive holds, apart from the fuel tank. 0 without a hyperdrive. */
    protected int hyperdriveTankSize;
    /** Speed in space after the lore, in MGLT. 0 when it is as fast there as in the air. */
    protected float spaceSpeedMglt;
    protected boolean hasWing;
    protected boolean foldWingForLand;
    protected boolean flyWithOpenDoor;
    protected boolean autoOpenDoorsNearGround = true;
    protected boolean autoDeployLandingGearNearGround = true;
    protected boolean valkyrie;
    protected boolean invInflight = true;

    /** @return how far its legs stand from its middle, in blocks */
    public double getWalkTrack()
    {
        double widest = 0D;
        for (DriveablePosition wheel : getWheelPositions())
        {
            if (wheel != null)
                widest = Math.max(widest, Math.abs(wheel.getPosition().z));
        }
        return widest;
    }

    /** What an aircraft is heard doing besides its engine, each with its range. */
    private void readManoeuvreSounds(TypeFile file)
    {
        for (HoverManoeuvre manoeuvre : HoverManoeuvre.values())
        {
            String key = switch (manoeuvre)
            {
                case TAKEOFF -> "TakeoffSound";
                case FLY_AWAY -> "FlyAwaySound";
                case APPROACH -> "ApproachSound";
                case LANDING -> "LandingSound";
            };
            manoeuvreSounds.put(manoeuvre, readSound(key, getManoeuvreSound(manoeuvre), file));
            manoeuvreSoundRanges.put(manoeuvre, readValue(key + "Range", manoeuvreSoundRanges.getOrDefault(manoeuvre, -1), file));
        }
        flybySound = readSound("FlybySound", flybySound, file);
        flybySoundRange = readValue("FlybySoundRange", flybySoundRange, file);
        flybySoundMinSpeed = readNonNegative("FlybySoundMinSpeed", flybySoundMinSpeed, file);
        landingSoundHeight = Mth.clamp(readValue("LandingSoundHeight", landingSoundHeight, file), 1, MAX_LANDING_SOUND_HEIGHT);
    }

    /** @return the sound of the manoeuvre, or an empty text for none */
    public String getManoeuvreSound(HoverManoeuvre manoeuvre)
    {
        return manoeuvreSounds.getOrDefault(manoeuvre, StringUtils.EMPTY);
    }

    /** @return how far the manoeuvre is heard in blocks, as far as the engine unless the definition says otherwise */
    public float getManoeuvreSoundRange(HoverManoeuvre manoeuvre)
    {
        return rangeOrEngine(manoeuvreSoundRanges.getOrDefault(manoeuvre, -1));
    }

    /** @return how far a pass is heard in blocks, as far as the engine unless the definition says otherwise */
    public float getFlybySoundRange()
    {
        return rangeOrEngine(flybySoundRange);
    }

    private float rangeOrEngine(int range)
    {
        return range > 0 ? ModCommonConfig.packSoundRange(range, configEngineSoundRange()) : getEngineSoundRange();
    }

    /** The Labjac remote drone keys; a drone's flight mode forces its {@link #mode}. */
    private void readRemoteDroneKeys(TypeFile file)
    {
        remoteDrone = readValue("RemoteDrone", remoteDrone, file);
        remoteDroneBreakBlocks = readValue("RemoteDroneBreakBlocks", remoteDroneBreakBlocks, file);
        remoteDronePilotHud = readValue("RemoteDronePilotHUD", remoteDronePilotHud, file);
        remoteDroneStaticSound = readSound("RemoteDroneStaticSound", remoteDroneStaticSound, file);
        for (String key : List.of("DroneFlightMode", "RemoteDroneFlightModel", "RemoteDroneFlightMode"))
        {
            if (file.hasConfigLine(key))
                remoteDroneFlightMode = EnumRemoteDroneFlightMode.parse(readValue(key, remoteDroneFlightMode.name(), file));
        }
        if (remoteDrone)
            mode = remoteDroneFlightMode.planeMode(mode);
        // The fork's limits; QuadcopterMassKg, QuadcopterLinearDrag, QuadcopterAttitudeResponse and the mouse keys are never read there.
        quadcopterProfile = new QuadcopterPhysics.Profile(readPositive("QuadcopterMaxSpeedKmh", DEFAULT_QUADCOPTER.maxSpeedKmh(), Float.MAX_VALUE, file),
            readPositive("QuadcopterMaxClimbMps", DEFAULT_QUADCOPTER.maxClimbMps(), Float.MAX_VALUE, file), readPositive("QuadcopterMaxTiltDegrees", DEFAULT_QUADCOPTER.maxTiltDegrees(), 75F, file),
            readPositive("QuadcopterYawRate", DEFAULT_QUADCOPTER.yawRate(), 20F, file));
    }

    /**
     * Reads the fork's {@code Kamikaze*} keys, and their {@code Kamakazi*} spellings, under the fork's validation.
     *
     * @return the warhead, or null when the aircraft has none
     */
    @Nullable
    private static KamikazeWarhead readKamikaze(TypeFile file)
    {
        if (!readValue(kamikazeKey("", file), false, file))
            return null;
        float impactSpeed = readValue(kamikazeKey("ImpactSpeed", file), KamikazeWarhead.DEFAULT_IMPACT_SPEED, file);
        impactSpeed = Float.isFinite(impactSpeed) && impactSpeed > 0F ? Math.min(KamikazeWarhead.MAX_IMPACT_SPEED, impactSpeed) : KamikazeWarhead.DEFAULT_IMPACT_SPEED;
        KamikazeWarhead.Fuse fuse = new KamikazeWarhead.Fuse(readValue(kamikazeKey("DetonateOnBlockImpact", file), true, file),
            readValue(kamikazeKey("DetonateOnEntityImpact", file), true, file), readValue(kamikazeKey("DetonateOnDriveableImpact", file), true, file));
        KamikazeWarhead.DirectHit direct = new KamikazeWarhead.DirectHit(readValue(kamikazeKey("HEAT", file), false, file),
            Mth.clamp(readValue(kamikazeKey("ArmorPen", file), 2, file), 0, KamikazeWarhead.MAX_ARMOR_PEN), readNonNegative(kamikazeKey("DamageVsLiving", file), 0F, file),
            readNonNegative(kamikazeKey("DamageVsVehicles", file), 0F, file), readNonNegative(kamikazeKey("DamageVsPlanes", file), 0F, file));
        DriveableExplosion blast = new DriveableExplosion(0F, Math.min(KamikazeWarhead.MAX_EXPLOSION_RADIUS, readNonNegative(kamikazeKey("ExplosionRadius", file), 0F, file)),
            readValue(kamikazeKey("ExplosionBreaksBlocks", file), false, file), readNonNegative(kamikazeKey("ExplosionDamageVsLiving", file), 1F, file),
            readNonNegative(kamikazeKey("ExplosionDamageVsPlayer", file), 1F, file), readNonNegative(kamikazeKey("ExplosionDamageVsPlane", file), 1F, file),
            readNonNegative(kamikazeKey("ExplosionDamageVsVehicle", file), 1F, file));
        return new KamikazeWarhead(readValue(kamikazeKey("ManualDetonation", file), false, file),
            Mth.clamp(readValue(kamikazeKey("ArmDelay", file), 20, file), 0, KamikazeWarhead.MAX_ARM_DELAY), impactSpeed, fuse, direct, blast);
    }

    /** @return the key with this suffix, as {@code Kamikaze} or, failing that, the fork's accepted misspelling {@code Kamakazi} */
    private static String kamikazeKey(String suffix, TypeFile file)
    {
        String key = "Kamikaze" + suffix;
        String misspelt = "Kamakazi" + suffix;
        return !file.hasConfigLine(key) && file.hasConfigLine(misspelt) ? misspelt : key;
    }

    private static float readNonNegative(String key, float fallback, TypeFile file)
    {
        float value = readValue(key, fallback, file);
        return Float.isFinite(value) && value >= 0F ? value : fallback;
    }

    /** @return whether it stops in the air and stays there; a drone is flown in another way */
    public boolean canHover()
    {
        return hasHover && !remoteDrone;
    }

    /** @return whether this remote drone flies by the quadcopter flight model */
    public boolean isQuadcopter()
    {
        return remoteDrone && remoteDroneFlightMode == EnumRemoteDroneFlightMode.QUADCOPTER;
    }

    /** A positive finite value capped at {@code max}, or the default otherwise, as the fork validates its quadcopter profile. */
    private float readPositive(String key, float fallback, float max, TypeFile file)
    {
        float value = readValue(key, fallback, file);
        return Float.isFinite(value) && value > 0F ? Math.min(max, value) : fallback;
    }

    @Override
    protected boolean readsLabjacWingKeys(TypeFile file)
    {
        // The fork's helicopters fly without them; their area is a rough rotor disc.
        return EnumPlaneMode.parse(readValue("Mode", mode.name(), file)) != EnumPlaneMode.HELI;
    }

    /** @return the real top speed in miles per hour, from a complete aircraft profile, or 0 when unknown */
    public float topSpeedMph()
    {
        return getResolvedPhysics().hasAircraftProfile() ? AircraftOverload.mph(getResolvedPhysics().maxSpeedKmh()) : 0F;
    }

    /** @return the authored {@code maxG}, or the fork's default for the aircraft's top speed */
    public float overloadLimit()
    {
        return Float.isNaN(maxG) ? AircraftOverload.defaultMaxG(topSpeedMph()) : maxG;
    }

    private float readFiniteValue(String key, float fallback, TypeFile file)
    {
        float value = readValue(key, fallback, file);
        return Float.isFinite(value) ? value : fallback;
    }

    private float readControlBoost(String key, TypeFile file)
    {
        float boost = readValue(key, 1F, file);
        if (Float.isFinite(boost) && boost > 0F)
            return boost;
        logError(key + " must be a finite value greater than zero; ignoring it", file);
        return 1F;
    }

    /** @return the number of the key, or 0 with a warning when it is not above 0 */
    private float readPositive(String key, TypeFile file)
    {
        if (!file.hasConfigLine(key))
            return 0F;
        float value = readValue(key, 0F, file);
        if (Float.isFinite(value) && value > 0F)
            return value;
        FlansLog.log.warn("Ignoring {} of {}: it has to be a number above 0", key, getOriginalShortName());
        return 0F;
    }

    @Override
    protected boolean isClosedByDefault()
    {
        return ClosedCrew.byYear(servicePeriod, IssueDates.eras());
    }

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        stukaSound =readSound("StukaSound", stukaSound, file);
        stukaSoundLength = Math.max(1, readValue("StukaSoundLength", stukaSoundLength, file));
        stukaSoundRange = Math.max(0, readValue("StukaSoundRange", stukaSoundRange, file));
        stukaSpeed = Math.max(0F, readValue("StukaSpeed", stukaSpeed, file));
        flightCeiling = readValue("flightCeiling", flightCeiling, file);
        if (!Float.isFinite(flightCeiling) || flightCeiling < 0F)
        {
            logError("flightCeiling must be a finite non-negative altitude; ignoring it", file);
            flightCeiling = 0F;
        }
        mode = EnumPlaneMode.parse(readValue("Mode", mode.name(), file));
        readRemoteDroneKeys(file);
        readManoeuvreSounds(file);
        kamikaze = readKamikaze(file);
        ramBonusDamage = readNonNegative("kamikazeBonus", ramBonusDamage, file);
        newFlightControl = readValue("NewFlightControl", newFlightControl, file);
        turnLeftModifier = readOptionalValue("TurnLeftSpeed", turnLeftModifier, file);
        turnRightModifier = readValue("TurnRightSpeed", turnRightModifier, file);
        String groundTurnKey = file.hasConfigLine("RealTurnRateDegPerSec") ? "RealTurnRateDegPerSec" : "TurnRateDegPerSec";
        float groundTurnRate = readValue(groundTurnKey, 0F, file);
        realTurnRateDegPerSec = Float.isFinite(groundTurnRate) && groundTurnRate > 0F ? groundTurnRate : 0F;
        lookUpModifier = readValue("LookUpSpeed", lookUpModifier, file);
        lookDownModifier = readValue("LookDownSpeed", lookDownModifier, file);
        rollLeftModifier = readValue("RollLeftSpeed", rollLeftModifier, file);
        rollRightModifier = readValue("RollRightSpeed", rollRightModifier, file);
        // Labjac pitchBoost, rollBoost and yawBoost scale both directions of their axis on top of these trims, as the fork does.
        float yawBoost = readControlBoost("yawBoost", file);
        float pitchBoost = readControlBoost("pitchBoost", file);
        float rollBoost = readControlBoost("rollBoost", file);
        turnLeftModifier *= yawBoost;
        turnRightModifier *= yawBoost;
        lookUpModifier *= pitchBoost;
        lookDownModifier *= pitchBoost;
        rollLeftModifier *= rollBoost;
        rollRightModifier *= rollBoost;
        lift = readValue("Lift", lift, file);
        takeoffSpeed = readValue("TakeoffSpeed", takeoffSpeed, file);
        maxSpeed = readValue("MaxSpeed", maxSpeed, file);
        maxSpeed = readValue("MaximumSpeed", maxSpeed, file);
        supersonic = readValue("Supersonic", supersonic, file);
        maxThrust = readValue("MaxThrust", maxThrust, file);
        mass = Math.max(1F, readValue("Mass", mass, file));
        dockingMass = file.hasConfigLine("Mass") ? mass : CarrierDocking.DEFAULT_AIRCRAFT_MASS;
        carrierLandable = readValue("carrierLandable", carrierLandable, file);
        helipadLandable = readValue("helipadLandable", helipadLandable, file);
        parasitePlane = readValue("parasitePlane", parasitePlane, file);
        wingArea = Math.max(0F, readValue("WingArea", wingArea, file));
        heliThrottlePull = readValue("HeliThrottlePull", heliThrottlePull, file);
        emptyDrag = Math.max(0F, readValue("EmptyDrag", emptyDrag, file));
        planeShootDelay = Math.max(0, Math.round(readValue("ShootDelay", (float) planeShootDelay, file)));
        planeBombDelay = Math.max(0, Math.round(readValue("BombDelay", (float) planeBombDelay, file)));

        readPropellers("Propeller", propellers, file);
        readPropellers("HeliPropeller", heliPropellers, file);
        readPropellers("HeliTailPropeller", heliTailPropellers, file);
        engineSoundLength = readSoundLength("PropSoundLength", engineSoundLength, file);
        engineSound = readSound("PropSound", engineSound, file);
        registerSoundTimer("PropSoundLength", () -> engineSound, () -> engineSoundLength, length -> engineSoundLength = length);

        hasGear = readValue("HasGear", hasGear, file);
        hasGear = readValue("HasLandingGear", hasGear, file);
        // Labjac needsGear false: primitive gear that is always out, so neither retracts nor drags differently.
        if (file.hasConfigLine("needsGear") && !readValue("needsGear", true, file))
            hasGear = false;
        projectileMass = Math.max(0F, readValue("projectileMass", projectileMass, file));
        gunMuzzleVelocity = Math.max(0F, readValue("muzzleVelocity", gunMuzzleVelocity, file));
        missileVisible = readValue("missileVisible", missileVisible, file);
        missileWingSpan = readFiniteValue("missileWingSpan", missileWingSpan, file);
        missileForward = readFiniteValue("missileForward", missileForward, file);
        missileElevation = readFiniteValue("missileElevation", missileElevation, file);
        float authoredMaxG = readValue("maxG", Float.NaN, file);
        maxG = Float.isFinite(authoredMaxG) && authoredMaxG > 0F ? authoredMaxG : Float.NaN;
        sonicBoomSound = readSound("sonicBoomSound", sonicBoomSound, file);
        hasDoor = readValue("HasDoor", hasDoor, file);
        hasAirBrake = readValue("HasAirBrake", mode != EnumPlaneMode.HELI, file);
        hasAirBrake = readValue("AirBrake", hasAirBrake, file);
        hasAfterBurner = readValue("HasAfterBurner", hasAfterBurner, file);
        afterBurnName = readValue("AfterBurnName", afterBurnName, file);
        afterBurnFuelPenalty = Math.max(0F, readValue("AfterBurnFuelPenalty", afterBurnFuelPenalty, file));
        afterburnWing = readValue("AfterburnWing", afterburnWing, file);
        afterburnWingFlipped = readValue("AfterburnWingFlipped", afterburnWingFlipped, file);
        realDryThrustKn = readValue("RealDryThrustKn", realDryThrustKn, file);
        realDryPowerKw = readValue("RealDryPowerKw", 0F, file);
        if (realDryPowerKw <= 0F)
            realDryPowerKw = readValue("RealDryPowerHp", 0F, file) * KILOWATTS_PER_HORSEPOWER;
        if (realDryPowerKw <= 0F)
            realDryPowerKw = readValue("RealDryPowerPS", 0F, file) * KILOWATTS_PER_PS;
        Float cruiseSpeed = readFloat("cruiseSpeed", file);
        Float topSpeed = readFloat("maxSpeed", file);
        if (cruiseSpeed != null && topSpeed != null && cruiseSpeed > 0F && topSpeed > 0F)
            afterburnCruiseRatio = Math.min(1F, cruiseSpeed / topSpeed);
        airBrakeStrengthMultiplier = readValue("AirBrakeStrengthMultiplier", airBrakeStrengthMultiplier, file);
        if (!Float.isFinite(airBrakeStrengthMultiplier) || airBrakeStrengthMultiplier < 0F)
            airBrakeStrengthMultiplier = 1F;
        hasWing = readValue("HasWing", hasWing, file);
        foldWingForLand = readValue("FoldWingForLand", foldWingForLand, file);
        flyWithOpenDoor = readValue("FlyWithOpenDoor", flyWithOpenDoor, file);
        autoOpenDoorsNearGround = readValue("AutoOpenDoorsNearGround", autoOpenDoorsNearGround, file);
        autoDeployLandingGearNearGround = readValue("AutoDeployLandingGearNearGround", autoDeployLandingGearNearGround, file);
        restingPitch = readValue("RestingPitch", restingPitch, file);
        spinWithoutTail = readValue("SpinWithoutTail", spinWithoutTail, file);
        valkyrie = readValue("Valkyrie", valkyrie, file);
        hasHover = readValue("HasHover", hasHover, file);
        if (hasHover && mode == EnumPlaneMode.HELI && !hasWing && !valkyrie)
        {
            FlansLog.log.warn("Ignoring HasHover of {}: helicopters hold their height on the mode key", getOriginalShortName());
            hasHover = false;
        }
        hasAutopilot = readValue("HasAutopilot", hasAutopilot, file);
        if (hasAutopilot && !hasHover)
        {
            FlansLog.log.warn("Ignoring HasAutopilot of {}: it needs HasHover to stop and land", getOriginalShortName());
            hasAutopilot = false;
        }
        hasCrashPrevention = readValue("HasCrashPrevention", hasCrashPrevention, file);
        if (hasCrashPrevention && !hasHover)
        {
            FlansLog.log.warn("Ignoring HasCrashPrevention of {}: it needs HasHover to stop where it is too late to pull up", getOriginalShortName());
            hasCrashPrevention = false;
        }
        walkSpeedKmh = readPositive("WalkSpeedKmh", file);
        if (walkSpeedKmh > 0F && !hasHover)
        {
            FlansLog.log.warn("Ignoring WalkSpeedKmh of {}: it needs HasHover to lift off from its legs", getOriginalShortName());
            walkSpeedKmh = 0F;
        }
        companion = readValue("IsCompanion", companion, file);
        if (companion && (!hasAutopilot || walkSpeedKmh <= 0F))
        {
            FlansLog.log.warn("Ignoring IsCompanion of {}: it needs HasAutopilot and WalkSpeedKmh to come to its owner", getOriginalShortName());
            companion = false;
        }
        roomsPlan = readValue("RoomsPlan", roomsPlan, file);
        readValues("AccessPoint", file, 6).ifPresent(values -> accessPoint = AccessPoint.read(values, getOriginalShortName()));
        if (roomsPlan.isEmpty() != (accessPoint == null))
            FlansLog.log.warn("{} needs both RoomsPlan and AccessPoint to have rooms inside", getOriginalShortName());
        canReachOrbit = readValue("CanReachOrbit", canReachOrbit, file);
        canClimbToOrbit = readValue("CanClimbToOrbit", canClimbToOrbit, file);
        spaceSpeedMglt = readPositive("SpaceSpeedMglt", file);
        hyperdriveClass = readPositive("HyperdriveClass", file);
        hyperdriveTankSize = hyperdriveClass > 0F ? Math.max(0, readValue("HyperdriveTankSize", DEFAULT_HYPERDRIVE_TANK, file)) : 0;
        if (hyperdriveClass > 0F && !canReachOrbit)
            FlansLog.log.warn("{} has a HyperdriveClass but not CanReachOrbit, where every jump starts", getOriginalShortName());
        invInflight = readValue("InflightInventory", invInflight, file);
        invInflight = readValue("InvInflight", invInflight, file);

        wingPos1 = readVector("WingPosition1", wingPos1, file);
        wingPos2 = readVector("WingPosition2", wingPos2, file);
        wingRot1 = readVector("WingRotation1", wingRot1, file);
        wingRot2 = readVector("WingRotation2", wingRot2, file);
        wingRate = readVector("WingRate", wingRate, file);
        wingRotRate = readVector("WingRotRate", wingRotRate, file);
        wingWheelPos1 = readVector("WingWheelPosition1", wingWheelPos1, file);
        wingWheelPos2 = readVector("WingWheelPosition2", wingWheelPos2, file);
        wingWheelRot1 = readVector("WingWheelRotation1", wingWheelRot1, file);
        wingWheelRot2 = readVector("WingWheelRotation2", wingWheelRot2, file);
        wingWheelRate = readVector("WingWheelRate", wingWheelRate, file);
        wingWheelRotRate = readVector("WingWheelRotRate", wingWheelRotRate, file);
        bodyWheelPos1 = readVector("BodyWheelPosition1", bodyWheelPos1, file);
        bodyWheelPos2 = readVector("BodyWheelPosition2", bodyWheelPos2, file);
        bodyWheelRot1 = readVector("BodyWheelRotation1", bodyWheelRot1, file);
        bodyWheelRot2 = readVector("BodyWheelRotation2", bodyWheelRot2, file);
        bodyWheelRate = readVector("BodyWheelRate", bodyWheelRate, file);
        bodyWheelRotRate = readVector("BodyWheelRotRate", bodyWheelRotRate, file);
        tailWheelPos1 = readVector("TailWheelPosition1", tailWheelPos1, file);
        tailWheelPos2 = readVector("TailWheelPosition2", tailWheelPos2, file);
        tailWheelRot1 = readVector("TailWheelRotation1", tailWheelRot1, file);
        tailWheelRot2 = readVector("TailWheelRotation2", tailWheelRot2, file);
        tailWheelRate = readVector("TailWheelRate", tailWheelRate, file);
        tailWheelRotRate = readVector("TailWheelRotRate", tailWheelRotRate, file);
        wheelCoverPos1 = readVector("WheelCoverPosition1", wheelCoverPos1, file);
        wheelCoverPos2 = readVector("WheelCoverPosition2", wheelCoverPos2, file);
        wheelCoverRot1 = readVector("WheelCoverRotation1", wheelCoverRot1, file);
        wheelCoverRot2 = readVector("WheelCoverRotation2", wheelCoverRot2, file);
        wheelCoverRate = readVector("WheelCoverRate", wheelCoverRate, file);
        wheelCoverRotRate = readVector("WheelCoverRotRate", wheelCoverRotRate, file);
        wingFlapPos1 = readVector("WingFlapPosition1", wingFlapPos1, file);
        wingFlapPos2 = readVector("WingFlapPosition2", wingFlapPos2, file);
        wingFlapRot1 = readVector("WingFlapRotation1", wingFlapRot1, file);
        wingFlapRot2 = readVector("WingFlapRotation2", wingFlapRot2, file);
        wingFlapRate = readVector("WingFlapRate", wingFlapRate, file);
        wingFlapRotRate = readVector("WingFlapRotRate", wingFlapRotRate, file);
        gearCoverPriority = readValue("GearCoverPriority", gearCoverPriority, file);
        doorPos1 = readVector("DoorPosition1", doorPos1, file);
        doorPos2 = readVector("DoorPosition2", doorPos2, file);
        doorRot1 = readVector("DoorRotation1", doorRot1, file);
        doorRot2 = readVector("DoorRotation2", doorRot2, file);
        doorRate = readVector("DoorRate", doorRate, file);
        doorRotRate = readVector("DoorRotRate", doorRotRate, file);

        // Re-run finalization now that Mode, propellers and NewFlightControl are
        // read, so physics resolution sees the complete definition.
        finishDerivedValues();
    }

    @Override
    protected EnumVehicleCategory physicsCategory()
    {
        return EnumVehicleCategory.AIRCRAFT;
    }

    @Override
    protected LegacyPhysicsHints legacyPhysicsHints()
    {
        return new LegacyPhysicsHints(false, false, maxNegativeThrottle, floatOnWater, newFlightControl, false);
    }

    /** Restores the space some definitions lack between the z coordinate and the part name. */
    private static String[] repairPropellerLine(String key, String[] values, TypeFile file)
    {
        if (values == null || values.length != 5)
            return values;
        String[] zAndPart = splitNumberThenName(values[3]);
        if (zAndPart == null || EnumDriveablePart.getPart(zAndPart[1]) == null)
            return values;
        logRecoverable(key + ": missing space in '" + values[3] + "'", file);
        return new String[]{values[0], values[1], values[2], zAndPart[0], zAndPart[1], values[4]};
    }

    /** Whether the plane defines a landing flap movement that its pilot can toggle */
    public boolean hasLandingFlaps()
    {
        return !isZero(wingFlapRate) || !isZero(wingFlapRotRate);
    }

    private static boolean isZero(Vector3f vector)
    {
        return vector.x == 0F && vector.y == 0F && vector.z == 0F;
    }

    private void readPropellers(String key, List<Propeller> destination, TypeFile file)
    {
        for (String[] line : readValuesInLines(key, file).orElse(List.of()))
        {
            String[] values = repairPropellerLine(key, line, file);
            if (values == null || values.length < 6)
            {
                logError(key + " expects id x y z part item", file);
                continue;
            }
            try
            {
                Propeller propeller = new Propeller(Integer.parseInt(values[0]), new Vector3f(parseLegacyFloat(values[1]) / 16F, parseLegacyFloat(values[2]) / 16F, parseLegacyFloat(values[3]) / 16F),
                    EnumDriveablePart.getPart(values[4]), values[5], contentPack);
                destination.add(propeller);
                driveableRecipe.add(RecipeIngredient.parse(values[5], 1, contentPack));
            }
            catch (RuntimeException ex)
            {
                logError("Could not parse " + key, file, ex);
            }
        }
    }

    @Override
    public int numEngines()
    {
        return switch (mode)
        {
            case VTOL -> Math.max(propellers.size(), heliPropellers.size());
            case PLANE, SIXDOF -> propellers.size();
            case HELI -> heliPropellers.size();
        };
    }

    @Override
    public List<ItemStack> getItemsRequired(DriveablePart part, PartType engine)
    {
        List<ItemStack> stacks = new ArrayList<>(super.getItemsRequired(part, engine));
        if (part == null)
            return stacks;
        for (Propeller propeller : propellers)
        {
            if (propeller.getPlanePart() != part.getType())
                continue;
            ModUtils.getItemStack(propeller.getItemType()).ifPresent(stacks::add);
            ModUtils.getItemStack(engine).ifPresent(stacks::add);
        }
        return stacks;
    }
}
