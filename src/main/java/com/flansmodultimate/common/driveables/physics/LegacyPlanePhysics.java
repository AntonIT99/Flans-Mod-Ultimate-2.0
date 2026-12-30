package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.common.driveables.EnumPlaneMode;

import net.minecraft.util.Mth;

/** Pure 1.7.10 aircraft control calculations used by the authoritative plane simulation. */
public final class LegacyPlanePhysics
{
    public static final float GRAVITY = 0.98F / 10F;
    public static final float MAX_FLAP_ANGLE = 20F;
    /** Blocks per tick at which legacy fixed-wing aircraft gain full control authority. */
    public static final float FULL_CONTROL_AUTHORITY_SPEED = 0.2F;
    /** Rudder authority for fixed-wing aircraft, relative to their previous control rate. */
    public static final float FIXED_WING_YAW_AUTHORITY_SCALE = 0.8F;
    /** Maximum pitch or roll recovery on the landing roll, in degrees per tick. */
    public static final float LANDING_ATTITUDE_RECOVERY_DEG_PER_TICK = 0.25F;
    /** Maximum passive airborne roll correction for a reference aircraft, in degrees per tick. */
    public static final float PASSIVE_ROLL_LEVEL_MAX_DEG_PER_TICK = 0.12F;
    /** Proportional roll correction below the maximum rate. */
    private static final float PASSIVE_ROLL_LEVEL_PROPORTION = 0.01F;
    private static final double PROPELLER_FULL_THROTTLE_RADIANS = 1.5D;
    private static final double PROPELLER_THROTTLE_EXPONENT = 0.4D;
    private static final double ROTOR_THROTTLE_DIVISOR = 7D;
    /** The legacy renderer scaled the raw rotor accumulator by this factor. */
    private static final double ROTOR_RENDER_SCALE = 1440D / Math.PI;
    /** Legacy-model planes buffeted above this many blocks per tick. */
    public static final double HIGH_SPEED_TURBULENCE = 2D;
    /** NewFlightControl planes buffeted between these speeds, their "sound barrier". */
    public static final double SOUND_BARRIER_BUFFET_MIN = 1.9D;
    public static final double SOUND_BARRIER_BUFFET_MAX = 2.05D;

    private LegacyPlanePhysics()
    {}

    /** One random turbulence kick, in degrees, from a uniform sample in [0, 1). */
    public static float turbulenceKick(float uniform)
    {
        return (finite(uniform) - 0.5F) / 4F;
    }

    public static float flap(float current, float input)
    {
        return Mth.clamp((finite(current) + finite(input)) * 0.9F, -MAX_FLAP_ANGLE, MAX_FLAP_ANGLE);
    }

    /**
     * Combines a mouse-stick deflection with a keyboard axis in the same
     * normalised control range. Mouse packets carry a flap angle for historical
     * compatibility, while a key contributes {@code -1}, {@code 0} or
     * {@code 1}; normalising before combining prevents the mouse's 20-degree
     * range from overpowering the keyboard's nine-degree steady deflection.
     */
    public static float combinedControlInput(float mouseDeflection, float keyboardInput)
    {
        float mouse = finite(mouseDeflection) / MAX_FLAP_ANGLE;
        return Mth.clamp(mouse + finite(keyboardInput), -1F, 1F);
    }

    /**
     * Degrees a propeller turns in one tick. Blades stand still on standby and
     * spin up sharply off idle, which is what the legacy throttle^0.4 curve
     * describes; the propeller always turns the same way, even in reverse.
     */
    public static float propellerStep(float throttle)
    {
        float magnitude = Math.abs(finite(throttle));
        return magnitude == 0F ? 0F : (float) (Math.pow(magnitude, PROPELLER_THROTTLE_EXPONENT) * PROPELLER_FULL_THROTTLE_RADIANS * (180D / Math.PI));
    }

    /** Supplies a small visual idle speed while the engine is active, without affecting thrust. */
    public static float engineAnimationThrottle(boolean engineActive, float throttle, float idleThrottle)
    {
        if (!engineActive)
            return 0F;
        float value = finite(throttle);
        float idle = Math.abs(finite(idleThrottle));
        float direction = value == 0F ? 1F : value;
        return Math.abs(value) < idle ? Math.copySign(idle, direction) : value;
    }

    /** Degrees a rotor turns in one tick. Unlike the propeller this is linear and signed. */
    public static float rotorStep(float throttle)
    {
        float rate = finite(throttle);
        return rate == 0F ? 0F : (float) (rate / ROTOR_THROTTLE_DIVISOR * ROTOR_RENDER_SCALE);
    }

    /** Partial engine/propeller loss reduces powered flight without removing a glider's aerodynamic lift. */
    public static float propellerThrottle(float throttle, float intactFraction)
    {
        return finite(throttle) * Mth.clamp(finite(intactFraction), 0F, 1F);
    }

    public static ControlRates controlRates(EnumPlaneMode mode, float speed, float horizontalSpeed, float throttle, float flapYaw, float flapPitch, float flapRoll, float turnLeft, float turnRight,
        float lookUp, float lookDown, float rollLeft, float rollRight)
    {
        float sensitivity;
        float yawSensitivity;
        if (mode == EnumPlaneMode.HELI)
        {
            sensitivity = throttle > 0.5F ? 1.5F - throttle : 4F * throttle - 1F;
            sensitivity = Math.max(0F, sensitivity);
            yawSensitivity = sensitivity;
        }
        else
        {
            float safeSpeed = Math.max(0F, finite(speed));
            sensitivity = fixedWingSensitivity(safeSpeed);
            float divisor = (float) Math.sqrt(Math.max(1.0E-4F, finite(turnRight)));
            yawSensitivity = horizontalSpeed < 0.7F ? Math.max(sensitivity, 2.5F * safeSpeed / divisor) : sensitivity;
        }
        sensitivity *= 0.125F;
        yawSensitivity *= 0.125F * (mode == EnumPlaneMode.PLANE ? FIXED_WING_YAW_AUTHORITY_SCALE : 1F);
        return new ControlRates(finite(flapYaw) * finite(flapYaw > 0F ? turnLeft : turnRight) * yawSensitivity, finite(flapPitch) * finite(flapPitch > 0F ? lookUp : lookDown) * sensitivity,
            finite(flapRoll) * finite(flapRoll > 0F ? rollLeft : rollRight) * sensitivity);
    }

    /**
     * Control rates for an aircraft running the real-world profile.
     *
     * <p>
     * Identical in shape to {@link #controlRates}, but the speed-dependent
     * sensitivity is supplied by the caller as a normalised authority in
     * {@code [0, 1]} derived from the aircraft's own terminal speed, instead of
     * the legacy curve's fixed 0.5 / 1 / 3 blocks-per-tick breakpoints. Those
     * breakpoints assumed a two blocks-per-tick top speed and drop authority to
     * zero above three, which is what made fast aircraft uncontrollable.
     *
     * <p>
     * The three axes are also scaled separately. The legacy model used one
     * sensitivity for all of them, which left a fighter rolling at about twenty
     * degrees per second; a real aircraft rolls fastest, pitches more slowly and
     * yaws slowest, because the rudder is the smallest surface.
     *
     * <p>
     * Legacy aircraft use a comparable arcade-biased control curve expressed
     * in absolute blocks per tick; they never reach this normalized method.
     */
    public static ControlRates derivedControlRates(float authority, float flapYaw, float flapPitch, float flapRoll, float turnLeft, float turnRight, float lookUp, float lookDown, float rollLeft,
        float rollRight)
    {
        float sensitivity = Mth.clamp(finite(authority), 0F, 1F) * 0.125F;
        return new ControlRates(finite(flapYaw) * finite(flapYaw > 0F ? turnLeft : turnRight) * sensitivity * VehiclePhysicsConstants.DERIVED_YAW_AUTHORITY_SCALE * FIXED_WING_YAW_AUTHORITY_SCALE,
            finite(flapPitch) * finite(flapPitch > 0F ? lookUp : lookDown) * sensitivity * VehiclePhysicsConstants.DERIVED_PITCH_AUTHORITY_SCALE,
            finite(flapRoll) * finite(flapRoll > 0F ? rollLeft : rollRight) * sensitivity * VehiclePhysicsConstants.DERIVED_ROLL_AUTHORITY_SCALE);
    }

    public static float approachMomentum(float current, float target)
    {
        return approachMomentum(current, target, 1F);
    }

    /**
     * Angular momentum slew with a response multiplier. A multiplier of one is
     * the legacy behaviour exactly; the real-world path passes a factor derived
     * from wing span and mass so a heavy, long-winged aircraft rolls in more
     * slowly than a light one.
     */
    public static float approachMomentum(float current, float target, float responseScale)
    {
        if (!Float.isFinite(current) || !Float.isFinite(target) || !Float.isFinite(responseScale))
            return 0F;
        float step = Math.max(0.05F, responseScale);
        return Mth.clamp(current < target ? Math.min(target, current + step) : Math.max(target, current - step), -20F, 20F);
    }

    public static float drag(float configuredDrag)
    {
        return Mth.clamp(1F - 0.05F * Math.max(0F, finite(configuredDrag)), 0F, 1F);
    }

    private static float fixedWingSensitivity(float safeSpeed)
    {
        if (safeSpeed < FULL_CONTROL_AUTHORITY_SPEED)
            return safeSpeed / FULL_CONTROL_AUTHORITY_SPEED;
        if (safeSpeed < 1F)
            return 1F;
        return safeSpeed < 3F ? 1.5F - safeSpeed * 0.5F : 0F;
    }

    public static float thrust(float throttle, float forwardPower, float reversePower, float waterPower, float engineSpeed, boolean underWater)
    {
        float forward = underWater ? waterPower : forwardPower;
        float configured = throttle > 0F ? forward : reversePower;
        return 0.01F * Math.max(0F, finite(configured) + finite(engineSpeed));
    }

    public static boolean isLiftingOff(EnumPlaneMode mode, double speed, double takeoffSpeed, double forwardVertical, double verticalSpeed)
    {
        if (mode != EnumPlaneMode.PLANE || !Double.isFinite(speed) || !Double.isFinite(forwardVertical) || !Double.isFinite(verticalSpeed))
            return false;
        double requiredSpeed = Math.max(0.15D, Double.isFinite(takeoffSpeed) ? takeoffSpeed : 0D);
        return speed >= requiredSpeed && forwardVertical > 0.02D && verticalSpeed > 0D;
    }

    /**
     * Whether folded wings slow the aircraft. On a jump jet the key that switches to forward flight moves the wings as well,
     * so they never say that it is not ready to fly.
     */
    public static boolean foldedWingsBrake(EnumPlaneMode mode, boolean folded)
    {
        return folded && mode != EnumPlaneMode.VTOL;
    }

    /** Eases one attitude axis toward its authored resting angle without overshooting. */
    public static float landingAttitudeAngle(float current, float resting)
    {
        if (!Float.isFinite(current) || !Float.isFinite(resting))
            return 0F;
        return current < resting ? Math.min(resting, current + LANDING_ATTITUDE_RECOVERY_DEG_PER_TICK) : Math.max(resting, current - LANDING_ATTITUDE_RECOVERY_DEG_PER_TICK);
    }

    /**
     * Airspeed along the aircraft's nose axis. A vertical fall past a level
     * wing is not usable forward airflow and must not restore lift merely
     * because the resulting world velocity is large.
     */
    public static double forwardAirspeed(double velocityX, double velocityY, double velocityZ, double forwardX, double forwardY, double forwardZ)
    {
        if (!Double.isFinite(velocityX) || !Double.isFinite(velocityY) || !Double.isFinite(velocityZ) || !Double.isFinite(forwardX) || !Double.isFinite(forwardY) || !Double.isFinite(forwardZ))
            return 0D;
        double forwardLength = Math.sqrt(forwardX * forwardX + forwardY * forwardY + forwardZ * forwardZ);
        if (forwardLength <= 1.0E-8D)
            return 0D;
        return Math.abs((velocityX * forwardX + velocityY * forwardY + velocityZ * forwardZ) / forwardLength);
    }

    /**
     * Weak roll rate that eases an uncontrolled airborne aircraft toward level.
     * Authority gates the effect on usable wing airflow or rotor lift, while the
     * response factor lets lifting-surface span and mass slow or quicken it.
     */
    public static float passiveRollLevelingRate(float rollDegrees, boolean rollInputActive, float authority, float responseFactor)
    {
        if (rollInputActive || !Float.isFinite(rollDegrees) || !Float.isFinite(authority) || !Float.isFinite(responseFactor))
            return 0F;
        float usableAuthority = Mth.clamp(authority, 0F, 1F);
        float usableResponse = Mth.clamp(responseFactor, VehiclePhysicsConstants.MIN_ROLL_INERTIA_FACTOR, VehiclePhysicsConstants.MAX_ROLL_INERTIA_FACTOR);
        float scale = usableAuthority * (float) Math.sqrt(usableResponse);
        float maximum = PASSIVE_ROLL_LEVEL_MAX_DEG_PER_TICK * scale;
        return Mth.clamp(Mth.wrapDegrees(rollDegrees) * PASSIVE_ROLL_LEVEL_PROPORTION * scale, -maximum, maximum);
    }

    private static float finite(float value)
    {
        return Float.isFinite(value) ? value : 0F;
    }

    public record ControlRates(float yaw, float pitch, float roll)
    {}
}
