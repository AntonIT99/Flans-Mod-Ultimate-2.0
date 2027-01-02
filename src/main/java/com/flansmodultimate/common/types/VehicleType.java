package com.flansmodultimate.common.types;

import com.flansmod.common.vector.Vector3f;
import com.flansmodultimate.common.driveables.EnumDriveablePart;
import com.flansmodultimate.common.driveables.SeatInfo;
import com.flansmodultimate.common.driveables.SurfaceOnlyWeapons;
import com.flansmodultimate.common.driveables.armor.VehicleArmorSpecReader;
import com.flansmodultimate.common.driveables.damage.AmmoRackCookOff;
import com.flansmodultimate.common.driveables.optics.FcsReadout;
import com.flansmodultimate.common.driveables.optics.Periscope;
import com.flansmodultimate.common.driveables.physics.AirshipLift;
import com.flansmodultimate.common.driveables.physics.CliffClimb;
import com.flansmodultimate.common.driveables.physics.EnumVehicleCategory;
import com.flansmodultimate.common.driveables.physics.HoverSpec;
import com.flansmodultimate.common.driveables.physics.LabjacThrottle;
import com.flansmodultimate.common.driveables.physics.LegacyPhysicsHints;
import com.flansmodultimate.common.driveables.physics.VehiclePhysicsUnits;
import com.flansmodultimate.common.driveables.physics.WalkerLeap;
import com.flansmodultimate.config.ModCommonConfig;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

import static com.flansmodultimate.util.TypeReaderUtils.*;

@Getter
@NoArgsConstructor
public class VehicleType extends DriveableType
{
    /**
     * Rests the model on the lowest point it draws, so that a vehicle of any size or
     * {@code ModelScale} stands on its own wheels and tracks.
     *
     * <p>
     * Only the fallback is the old convention, {@code max(YOffset, -lowest wheel anchor)}:
     * 1.7.10 vehicles rested their origin at a fixed height above the ground, the root
     * bounding box hanging {@code YOffset} below the origin while each wheel stood on the
     * ground at its anchor. {@code YOffset} defaults to 10/16 and hardly any pack states
     * it, so that convention parked almost every vehicle at the same height whatever its
     * model measured, which buried large or scaled-up models and left shallow ones hovering.
     * </p>
     */
    @Override
    public float getWheelGroundClearance()
    {
        float lowestAnchor = getLowestWheelAnchor();
        if (Float.isNaN(lowestAnchor))
            return 0F;
        float measured = getMeasuredContactDepth();
        // The clearance is what the suspension holds between an unscaled anchor and the
        // surface, so measuring from the origin leaves exactly the anchor to take off.
        return Float.isNaN(measured) ? Math.max(0F, getYOffset() + lowestAnchor) : measured + lowestAnchor;
    }

    /**
     * Legacy turret speed is a mouse-turn coefficient. The smooth aiming replacement used
     * {@code DriverAimSpeed 2} for vehicles that previously used {@code TurretRotationSpeed 0.06}.
     */
    private static final float LEGACY_TURRET_ROTATION_TO_AIM_SPEED = 100F / 3F;
    /** Longest legs a definition can give a walker, in blocks it strides over. */
    private static final float MAX_STRIDE_HEIGHT = 8F;

    public record SmokePoint(Vector3f position, Vector3f direction, int detonationTime, EnumDriveablePart part)
    {}

    protected float turnLeftModifier = 1F;
    protected float turnRightModifier = 1F;
    /** Sustained hull yaw rate at full steering, in degrees per second; zero means unspecified. */
    protected float realTurnRateDegPerSec;
    protected boolean squashMobs;
    protected boolean fourWheelDrive;
    protected boolean rotateWheels;
    protected boolean tank;
    /** Whether it goes on legs, which stop it as soon as nothing tells them to walk. */
    protected boolean walker;
    /** How high a walker leaps with the brake key, in blocks; 0 for one that cannot. */
    protected float jumpHeight;
    /** Most blocks a walker strides over without raising its body; 0 for one that steps up as a wheeled vehicle does. */
    protected float strideHeight;
    /** Steepest rock a walker climbs, in degrees; 0 for one that cannot climb. */
    protected float climbAngle;
    /** Speed of that climb, in km/h. */
    protected float climbSpeedKmh = 6F;
    /** How it hovers on repulsors, or null for a vehicle on wheels, tracks or legs. */
    @Nullable
    protected HoverSpec hover;
    /** Played when a hover vehicle boosts. */
    protected String boostSound = StringUtils.EMPTY;
    protected float throttleDecay = 0.0035F;
    /** Walking-speed movement for a crew-pushed emplacement, in km/h. */
    protected float pushSpeedKmh;
    protected int vehicleShootDelay;
    protected int vehicleShellDelay;
    protected boolean hasDoor;
    protected float mass = 1000F;
    protected boolean useRealisticAcceleration;
    protected float brakingModifier = 1F;
    /** Labjac {@code AccelerationSpeed} and {@code DecelerationSpeed}: the fork's pedal rates, or NaN for the usual pedal. */
    protected float accelerationSpeed = Float.NaN;
    protected float decelerationSpeed = Float.NaN;
    /** Labjac {@code BrakeMultiplier}, as how many times the default brake's strength. */
    protected float labjacBrakeStrength = 1F;
    /** Labjac {@code terrainPenalty}: the most of its speed the vehicle keeps off the paved road; 1 for no penalty. */
    protected float terrainPenalty = 1F;
    protected float maxFallSpeed = 0.85F;
    protected float gravity = 0.175F;
    protected Vector3f doorPos1 = new Vector3f();
    protected Vector3f doorPos2 = new Vector3f();
    protected Vector3f doorRot1 = new Vector3f();
    protected Vector3f doorRot2 = new Vector3f();
    protected Vector3f doorRate = new Vector3f();
    protected Vector3f doorRotRate = new Vector3f();
    protected Vector3f door2Pos1 = new Vector3f();
    protected Vector3f door2Pos2 = new Vector3f();
    protected Vector3f door2Rot1 = new Vector3f();
    protected Vector3f door2Rot2 = new Vector3f();
    protected Vector3f door2Rate = new Vector3f();
    protected Vector3f door2RotRate = new Vector3f();
    /** The door arms the weapons: they fire only while it is open, as in 1.7.10. */
    protected boolean shootWithOpenDoor;
    protected int trackLinkFix = 5;
    /** Seconds, doubled as in the Labjac fork, that a destroyed ammunition rack takes to burn its core or turret down. */
    protected float weakspotCookTime = 3F;
    /**
     * Labjac {@code needsTurret}: losing the turret burns the hull down. The fork does so to every vehicle but ships; here it
     * is the default only of definitions that use the fork's damage model.
     */
    protected boolean needsTurret;
    /** Labjac {@code fancyAmmoRackCookoff}: a burning ammunition rack throws up a column of fire, smoke and flares. */
    protected boolean fancyAmmoRackCookoff = true;
    /** The driver's turret aim stays fixed in world space while the hull turns, as the Labjac fork's stabiliser. */
    protected boolean turretStabilization;
    /** Whether the fire control raises the driver's gun shots to the ballistic solution for the lased range ({@code FCSMode AdjustingBarrel}). */
    protected boolean fireControlAdjustsBarrel;
    /** Farthest the fire control lases, in blocks. */
    protected float fireControlMaxRange = 400F;
    /** Largest elevation correction the fire control applies, in degrees. */
    protected float fireControlMaxCorrection = 20F;
    /** Share of the computed correction applied, as the fork's {@code FCSDropScale}. */
    protected float fireControlDropScale = 1F;
    /** Where the fire control's range and label are drawn in the gunner's sight. */
    protected FcsReadout fcsReadout = new FcsReadout();
    /** Whether the driver can dive and surface the vehicle in water, as the Labjac fork's submarines; {@code MaxDepth} is then its crush depth. */
    protected boolean canDive;
    /** Authored dive and surface speeds; the hull moves by half of them per tick at full depth rate. */
    protected float diveSpeed = 1F;
    protected float surfaceSpeed = 1F;
    /** Ticks of oxygen the crew has while submerged. */
    protected float maxOxygen = 9001F;
    protected boolean unlimitedOxygen;
    /** What the driver of a submerged diving vehicle looks through, or null without a periscope. */
    @Nullable
    protected Periscope periscope;
    /** The weapons that cannot fire while the vehicle is submerged. */
    protected SurfaceOnlyWeapons surfaceOnlyWeapons = SurfaceOnlyWeapons.NONE;
    /** Seconds the battery drives the submerged hull at full power, or 0 for an engine that runs at any depth. */
    protected float batterySeconds;
    /** Seconds the engine needs on the surface to fill the empty battery. */
    protected float batteryChargeSeconds;
    /** Share of the surface speed the submerged hull reaches. */
    protected float submergedSpeed = 1F;
    /** Labjac {@code airship}: gas carries the vehicle, whose driver climbs and sinks with the surface and dive keys. */
    protected boolean airship;
    /** Labjac {@code maxAltitude}: the height an airship climbs to. */
    protected float maxAltitude = AirshipLift.DEFAULT_MAX_ALTITUDE;
    /** Labjac {@code HasPassiveAPS}: a soft-kill protection system that throws incoming wire- and beam-guided missiles off course. */
    protected boolean hasPassiveAPS;
    /** Labjac {@code PassiveAPSCanForceAim}: the system covers every side, not just the vehicle's front. */
    protected boolean passiveAPSCanForceAim;
    /** Labjac {@code autoSmoke}: the smoke launchers answer the protection system only, not the crew's key. */
    protected boolean autoSmoke;
    protected final List<SmokePoint> smokers = new ArrayList<>();
    protected String stompSoundFrontRight = StringUtils.EMPTY;
    protected String stompSoundFrontLeft = StringUtils.EMPTY;
    protected String stompSoundBackRight = StringUtils.EMPTY;
    protected String stompSoundBackLeft = StringUtils.EMPTY;

    private float readPedalRate(String key, TypeFile file)
    {
        if (!file.hasConfigLine(key))
            return Float.NaN;
        float rate = readValue(key, Float.NaN, file);
        if (Float.isFinite(rate) && rate > 0F)
            return rate;
        logError(key + " must be a finite value greater than zero; ignoring it", file);
        return Float.NaN;
    }

    /**
     * @return how far the pedal moves the throttle each tick in that direction at the Labjac fork's authored rate, or NaN when
     *         no rate is authored for it
     */
    public float labjacPedalStep(boolean forward)
    {
        float rate = forward ? accelerationSpeed : decelerationSpeed;
        if (Float.isNaN(rate))
            return Float.NaN;
        return LabjacThrottle.pedalStep(rate, forward, isEpicShip() || canDive || airship);
    }

    private void readCookOff(TypeFile file)
    {
        float cookTime = readValue("WeakspotCookTime", weakspotCookTime, file);
        if (Float.isFinite(cookTime) && cookTime > 0F)
            weakspotCookTime = cookTime;
        fancyAmmoRackCookoff = readValue("fancyAmmoRackCookoff", fancyAmmoRackCookoff, file);
        boolean labjacDamageModel = file.hasConfigLine("WeakspotCookTime") || file.hasConfigLine("SetupArmoredPart")
            || file.hasConfigLine(VehicleArmorSpecReader.SETUP_COMPOSITE_ARMORED_PART) || AmmoRackCookOff.hasRack(health);
        needsTurret = readValue("needsTurret", labjacDamageModel, file) && !isEpicShip();
    }

    private void readPassiveAps(TypeFile file)
    {
        hasPassiveAPS = readValue("HasPassiveAPS", hasPassiveAPS, file);
        autoSmoke = readValue("autoSmoke", autoSmoke, file);
        passiveAPSCanForceAim = readValue("PassiveAPSCanForceAim", passiveAPSCanForceAim, file);
    }

    private void readDiving(TypeFile file)
    {
        canDive = readValue("CanDive", canDive, file);
        float dive = readValue("DiveSpeed", diveSpeed, file);
        if (Float.isFinite(dive) && dive >= 0F)
            diveSpeed = dive;
        float surface = readValue("SurfaceSpeed", surfaceSpeed, file);
        if (Float.isFinite(surface) && surface >= 0F)
            surfaceSpeed = surface;
        float oxygen = readValue("MaxOxygen", maxOxygen, file);
        if (Float.isFinite(oxygen) && oxygen > 0F)
            maxOxygen = oxygen;
        unlimitedOxygen = readValue("UnlimitedOxygen", unlimitedOxygen, file);
        if (canDive)
            readSubmarine(file);
        airship = readValue("airship", airship, file);
        float altitude = readValue("maxAltitude", maxAltitude, file);
        if (Float.isFinite(altitude))
            maxAltitude = altitude;
    }

    /** What only real submarines have. None of it is assumed, so that packs without these keys keep their balance. */
    private void readSubmarine(TypeFile file)
    {
        periscope = Periscope.read(key -> readValuesInLines(key, file).orElse(List.of()), optics.overlay(0), warning -> logError(warning, file));
        surfaceOnlyWeapons = SurfaceOnlyWeapons.read(readValuesInLines("SurfaceOnlyWeapons", file).orElse(List.of()), warning -> logError(warning, file));
        float battery = readValue("BatterySeconds", batterySeconds, file);
        batterySeconds = Float.isFinite(battery) ? Math.max(0F, battery) : 0F;
        float charging = readValue("BatteryChargeSeconds", batterySeconds, file);
        batteryChargeSeconds = Float.isFinite(charging) && charging > 0F ? charging : batterySeconds;
        float speed = readValue("SubmergedSpeed", submergedSpeed, file);
        if (Float.isFinite(speed) && speed > 0F)
            submergedSpeed = speed;
    }

    public boolean hasBattery()
    {
        return batterySeconds > 0F;
    }

    private void readFireControl(TypeFile file)
    {
        String mode = readValue("FCSMode", "Off", file);
        fcsReadout = FcsReadout.read(key -> readValuesInLines(key, file).orElse(List.of()), warning -> logError(warning, file));
        fireControlAdjustsBarrel = "AdjustingBarrel".equalsIgnoreCase(mode) || "Barrel".equalsIgnoreCase(mode) || "AutoBarrel".equalsIgnoreCase(mode);
        float maxRange = readValue("FCSMaxRange", fireControlMaxRange, file);
        if (Float.isFinite(maxRange) && maxRange > 0F)
            fireControlMaxRange = maxRange;
        float maxCorrection = readValue("FCSBarrelMaxCorrection", fireControlMaxCorrection, file);
        if (Float.isFinite(maxCorrection) && maxCorrection >= 0F)
            fireControlMaxCorrection = Math.min(45F, maxCorrection);
        float dropScale = readValue("FCSDropScale", fireControlDropScale, file);
        if (Float.isFinite(dropScale) && dropScale >= 0F)
            fireControlDropScale = dropScale;
    }

    @Override
    public boolean isSinkable()
    {
        return super.isSinkable() || canDive;
    }

    @Override
    public boolean isTracked()
    {
        return tank;
    }

    @Override
    protected void read(TypeFile file)
    {
        super.read(file);
        readHandheldGuns(file);
        applyLegacyTurretRotationSpeed(file);
        turnLeftModifier = readOptionalValue("TurnLeftSpeed", turnLeftModifier, file);
        turnRightModifier = readValue("TurnRightSpeed", turnRightModifier, file);
        String turnRateKey = file.hasConfigLine("RealTurnRateDegPerSec") ? "RealTurnRateDegPerSec" : "TurnRateDegPerSec";
        float configuredTurnRate = readValue(turnRateKey, 0F, file);
        realTurnRateDegPerSec = Float.isFinite(configuredTurnRate) && configuredTurnRate > 0F ? configuredTurnRate : 0F;
        squashMobs = readValue("SquashMobs", squashMobs, file);
        readCookOff(file);
        turretStabilization = readValue("TurretStabilization", turretStabilization, file);
        readFireControl(file);
        readDiving(file);
        readPassiveAps(file);
        fourWheelDrive = readValue("FourWheelDrive", fourWheelDrive, file);
        tank = readValue("Tank", tank, file);
        tank = readValue("TankMode", tank, file);
        walker = readValue("Walker", walker, file);
        float leap = readValue("JumpHeight", jumpHeight, file);
        jumpHeight = walker && Float.isFinite(leap) ? Mth.clamp(leap, 0F, WalkerLeap.MAX_HEIGHT) : 0F;
        strideHeight = walker ? finite(readValue("StrideHeight", strideHeight, file), 0F, MAX_STRIDE_HEIGHT) : 0F;
        climbAngle = walker ? finite(readValue("ClimbAngle", climbAngle, file), 0F, 90F) : 0F;
        if (climbAngle <= CliffClimb.GROUND_ANGLE)
            climbAngle = 0F;
        climbSpeedKmh = finite(readValue("ClimbSpeed", climbSpeedKmh, file), 0F, 40F);
        hover = readHover(file);
        boostSound = readSound("HoverBoostSound", boostSound, file);
        throttleDecay = Math.max(0F, readValue("ThrottleDecay", throttleDecay, file));
        float configuredPushSpeed = readValue("PushSpeedKmh", pushSpeedKmh, file);
        pushSpeedKmh = Float.isFinite(configuredPushSpeed) ? Math.max(0F, configuredPushSpeed) : 0F;
        // The water default is meant for vehicles that drive; one that cannot leave its place on land needs an authored value.
        if (maxThrottle <= 0F && !file.hasConfigLine("MaxThrottleInWater"))
            maxThrottleInWater = 0F;
        mass = Math.max(1F, readValue("Mass", mass, file));
        useRealisticAcceleration = readValue("UseRealisticAcceleration", useRealisticAcceleration, file);
        gravity = readValue("Gravity", gravity, file);
        maxFallSpeed = Math.max(0F, readValue("MaxFallSpeed", maxFallSpeed, file));
        brakingModifier = Math.max(0F, readValue("BrakingModifier", brakingModifier, file));
        accelerationSpeed = readPedalRate("AccelerationSpeed", file);
        decelerationSpeed = readPedalRate("DecelerationSpeed", file);
        if (file.hasConfigLine("BrakeMultiplier"))
            labjacBrakeStrength = LabjacThrottle.brakeStrength(readValue("BrakeMultiplier", 1F, file));
        float offRoad = readValue("terrainPenalty", terrainPenalty, file);
        // The fork leaves epic ships alone; a speed bonus off the road is not a penalty.
        terrainPenalty = Float.isFinite(offRoad) && !isEpicShip() ? Mth.clamp(offRoad, 0F, 1F) : 1F;
        hasDoor = readValue("HasDoor", hasDoor, file);
        shootWithOpenDoor = readValue("ShootWithOpenDoor", shootWithOpenDoor, file);
        rotateWheels = readValue("RotateWheels", rotateWheels, file);
        trackLinkFix = readValue("FixTrackLink", trackLinkFix, file);
        trackLinkFix = readValue("TrackLinkFix", trackLinkFix, file);
        vehicleShootDelay = Math.max(0, Math.round(readValue("ShootDelay", (float) vehicleShootDelay, file)));
        vehicleShellDelay = Math.max(0, Math.round(readValue("ShellDelay", (float) vehicleShellDelay, file)));

        doorPos1 = readVector("DoorPosition1", doorPos1, file);
        doorPos2 = readVector("DoorPosition2", doorPos2, file);
        doorRot1 = readVector("DoorRotation1", doorRot1, file);
        doorRot2 = readVector("DoorRotation2", doorRot2, file);
        doorRate = readVector("DoorRate", doorRate, file);
        doorRotRate = readVector("DoorRotRate", doorRotRate, file);
        door2Pos1 = readVector("Door2Position1", door2Pos1, file);
        door2Pos2 = readVector("Door2Position2", door2Pos2, file);
        door2Rot1 = readVector("Door2Rotation1", door2Rot1, file);
        door2Rot2 = readVector("Door2Rotation2", door2Rot2, file);
        door2Rate = readVector("Door2Rate", door2Rate, file);
        door2RotRate = readVector("Door2RotRate", door2RotRate, file);

        readSmokePoints("AddSmokePoint", file);
        readSmokePoints("AddSmokeDispenser", file);
        stompSoundFrontRight = readSound("StompSoundFrontRight", stompSoundFrontRight, file);
        stompSoundFrontLeft = readSound("StompSoundFrontLeft", stompSoundFrontLeft, file);
        stompSoundBackRight = readSound("StompSoundBackRight", stompSoundBackRight, file);
        stompSoundBackLeft = readSound("StompSoundBackLeft", stompSoundBackLeft, file);

        // Re-run finalization now that Tank, FourWheelDrive and the rest are read,
        // so physics resolution sees the complete definition.
        finishDerivedValues();
    }

    /**
     * Whether it is a fixed weapon or structure, which nothing moves from where it was placed: no throttle in any
     * direction, no crew to push it and no real-world propulsion.
     */
    public boolean isAnchored()
    {
        return maxThrottle <= 0F && maxNegativeThrottle <= 0F && maxThrottleInWater <= 0F && pushSpeedKmh <= 0F && !airship && !canDive
            && !getResolvedPhysics().hasGroundPropulsion() && !getResolvedPhysics().hasMarineProfile();
    }

    /** Independent of a complete propulsion profile; rolling steering needs a reference speed. */
    public boolean usesRealTurnRate(boolean forceLegacy, boolean pushed, boolean tracked)
    {
        Float referenceSpeed = getRealWorldSpec().maxSpeedKmh();
        return !forceLegacy && !pushed && realTurnRateDegPerSec > 0F && (tracked || (referenceSpeed != null && Float.isFinite(referenceSpeed) && referenceSpeed > 0F));
    }

    /** @return the repulsors of a vehicle with a {@code HoverHeight}, or null */
    @Nullable
    private static HoverSpec readHover(TypeFile file)
    {
        float height = finite(readValue("HoverHeight", 0F, file), 0F, HoverSpec.MAX_HEIGHT);
        if (height <= 0F)
            return null;
        float minimum = finite(readValue("HoverMinHeight", height, file), Math.min(0.1F, height), height);
        float maximum = finite(readValue("HoverMaxHeight", height, file), height, HoverSpec.MAX_HEIGHT);
        float grip = finite(readValue("HoverGrip", 0.08F, file), 0.01F, 1F);
        float lean = finite(readValue("HoverLean", 12F, file), 0F, 45F);
        double strafe = VehiclePhysicsUnits.kmhToBlocksPerTick(finite(readValue("HoverStrafeSpeed", 0F, file), 0F, 200F));
        double boost = VehiclePhysicsUnits.kmhToBlocksPerTick(finite(readValue("HoverBoostSpeed", 0F, file), 0F, 1000F));
        int boostTicks = Math.round(finite(readValue("HoverBoostTime", 3F, file), 0.5F, 60F) * 20F);
        int rechargeTicks = Math.round(finite(readValue("HoverBoostRecharge", 6F, file), 0.5F, 600F) * 20F);
        return new HoverSpec(height, minimum, maximum, grip, lean, strafe, boost, boostTicks, rechargeTicks);
    }

    private static float finite(float value, float minimum, float maximum)
    {
        return Float.isFinite(value) ? Mth.clamp(value, minimum, maximum) : minimum;
    }

    private void applyLegacyTurretRotationSpeed(TypeFile file)
    {
        if (file.hasConfigLine("DriverAimSpeed") || !file.hasConfigLine("TurretRotationSpeed"))
            return;

        SeatInfo driver = getSeat(0);
        if (driver == null)
            return;

        float legacySpeed = readOptionalValue("TurretRotationSpeed", Float.NaN, file);
        if (!Float.isFinite(legacySpeed))
            return;

        Vector3f aimingSpeed = driver.getAimingSpeed();
        driver.setAimingSpeed(new Vector3f(legacySpeed * LEGACY_TURRET_ROTATION_TO_AIM_SPEED, aimingSpeed.y, aimingSpeed.z));
    }

    /**
     * Boats are vehicles in this repository, so they share the ground category
     * and reach the marine draft override through {@code FloatOnWater}.
     */
    @Override
    protected EnumVehicleCategory physicsCategory()
    {
        return EnumVehicleCategory.GROUND;
    }

    /** Vehicle packs authored the legacy Mass in tonnes, as their template comment says. */
    @Override
    protected float legacyMassKilogramsPerUnit()
    {
        return (float) ModCommonConfig.KILOGRAMS_PER_TON;
    }

    @Override
    protected LegacyPhysicsHints legacyPhysicsHints()
    {
        return new LegacyPhysicsHints(tank, fourWheelDrive, maxNegativeThrottle, floatOnWater, false, useRealisticAcceleration);
    }

    /** Anything that drives on land clears at least a one-block ledge; boats keep what they declare. */
    @Override
    public float getWheelStepHeight()
    {
        return placeableOnLand ? Math.max(1F, wheelStepHeight) : wheelStepHeight;
    }

    private void readSmokePoints(String key, TypeFile file)
    {
        for (String[] values : readValuesInLines(key, file).orElse(List.of()))
        {
            if (values == null || values.length < 4)
                continue;
            try
            {
                Vector3f position = parseBracketVector(values[0]).scale(1F / 16F);
                Vector3f direction = parseBracketVector(values[1]);
                smokers.add(new SmokePoint(position, direction, Integer.parseInt(values[2]), EnumDriveablePart.getPart(values[3])));
            }
            catch (RuntimeException ex)
            {
                logError("Could not parse " + key, file, ex);
            }
        }
    }

    private static Vector3f parseBracketVector(String raw)
    {
        String[] values = raw.replace('[', ' ').replace(']', ' ').replace(',', ' ').trim().split("\\s+");
        return new Vector3f(Float.parseFloat(values[0]), Float.parseFloat(values[1]), Float.parseFloat(values[2]));
    }

    /**
     * Whether the vehicle's own weapons may fire with its door in the given state. Only vehicles marked
     * ShootWithOpenDoor care: their door arms the weapons. Every other vehicle fires with the door open or shut.
     */
    public boolean doorAllowsFiring(boolean doorOpen)
    {
        return !shootWithOpenDoor || doorOpen;
    }
}
