package com.flansmodultimate.common.driveables.physics;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The Labjac fork's quadcopter flight model ({@code RemoteDroneFlightMode Quadcopter}): the stick flies the drone along and across
 * its heading, the throttle climbs and sinks at a capped rate, and the drone holds its height when let go. The airframe banks with
 * a strafe and levels itself, and its nose stays where the pilot pitched it; flying forward follows the nose up or down.
 *
 * <p>
 * Velocities are in blocks per tick and angles in degrees. The thrust build-up, drags and gains are the fork's.
 * </p>
 */
public final class QuadcopterPhysics
{
    /** Ticks a held stick takes to build full thrust. */
    static final int RAMP_TICKS = 5;
    static final float THRUST_GAIN = 0.3F;
    static final float THRUST_RETENTION = 0.7F;
    static final double AIR_DRAG = 0.965D;
    static final double GROUND_DRAG = 0.8D;
    static final double THRUST_ACCELERATION = 0.017D;
    /** How much of the climb rate full forward thrust trades for the nose's slope. */
    static final double NOSE_CLIMB_SHARE = 1D / 3.5D;
    /** Blocks per tick an unpowered drone falls faster each tick. */
    static final double UNPOWERED_FALL = 0.06D;
    static final float MAX_PITCH = 80F;
    /** The fork never banks a quadcopter beyond this, whatever its {@code QuadcopterMaxTiltDegrees}. */
    static final float BANK_LIMIT = 30F;
    static final float AIR_LEVELING = 0.9F;
    static final float GROUND_LEVELING = 0.63F;
    private static final double MIN_RATE = 0.05D;
    private static final double MIN_CLIMB_STEP = 0.025D;
    private static final double CLIMB_RESPONSE = 0.2D;

    private QuadcopterPhysics()
    {}

    /** The flight profile a quadcopter type authors. */
    public record Profile(float maxSpeedKmh, float maxClimbMps, float maxTiltDegrees, float yawRate)
    {
        /** @return the top speed in blocks per tick, the fork's {@code km/h / 72} */
        double maxHorizontal()
        {
            return Math.max(MIN_RATE, maxSpeedKmh / 72D);
        }

        /** @return the top climb or sink rate in blocks per tick */
        double maxVertical()
        {
            return Math.max(MIN_RATE, maxClimbMps / 20D);
        }
    }

    /**
     * One tick of stick input, each in {@code [-1, 1]}: forward along the heading, strafe to the right, climb, yaw to the right
     * and nose up, the last two as shares of the yaw rate.
     */
    public record Controls(float forward, float strafeRight, float climb, float yawRight, float pitchUp)
    {
        public static final Controls NONE = new Controls(0F, 0F, 0F, 0F, 0F);
    }

    /** The thrust built up from held sticks, kept from tick to tick. */
    public static final class State
    {
        float forwardThrust;
        float strafeThrust;
        int forwardTicks;
        int strafeTicks;
        int climbTicks;
    }

    /**
     * The drone's new velocity and attitude after one tick.
     *
     * @param yawRight
     *            degrees to turn right this tick
     */
    public record Step(Vec3 velocity, float pitchUp, float rollRight, float yawRight)
    {}

    /**
     * The drone as it flies into this tick.
     *
     * @param powered
     *            whether someone flies it with its engine running; otherwise it only falls and levels
     * @param heading
     *            the direction the nose points in; only its horizontal part counts
     * @param pitchUp
     *            the nose's angle above the horizon now
     * @param rollRight
     *            the bank to the right now
     * @param gravityFactor
     *            the server's gravity multiplier, applied to an unpowered fall
     */
    public record Flight(boolean powered, boolean airborne, Vec3 velocity, Vec3 heading, float pitchUp, float rollRight, double gravityFactor)
    {}

    public static Step step(State state, Profile profile, Controls controls, Flight flight)
    {
        Controls input = flight.powered() ? controls : Controls.NONE;
        boolean airborne = flight.airborne();
        float yawRate = Math.max(0F, profile.yawRate());
        float pitch = Mth.clamp(flight.pitchUp() + Mth.clamp(input.pitchUp(), -1F, 1F) * yawRate, -MAX_PITCH, MAX_PITCH);

        state.forwardTicks = airborne && input.forward() != 0F ? Math.min(state.forwardTicks + 1, RAMP_TICKS) : 0;
        state.strafeTicks = airborne && input.strafeRight() != 0F ? Math.min(state.strafeTicks + 1, RAMP_TICKS) : 0;
        state.forwardThrust = (state.forwardThrust + THRUST_GAIN * state.forwardTicks * input.forward()) * THRUST_RETENTION;
        state.strafeThrust = (state.strafeThrust + THRUST_GAIN * state.strafeTicks * input.strafeRight()) * THRUST_RETENTION;
        state.climbTicks = input.climb() == 0F ? 0 : Math.min(state.climbTicks + 1, RAMP_TICKS);

        double drag = airborne ? AIR_DRAG : GROUND_DRAG;
        Vec3 velocity = flight.velocity().multiply(drag, 1D, drag);
        if (flight.powered())
            velocity = thrust(state, profile, input, airborne, velocity, flight.heading(), Math.toRadians(pitch));
        else
            velocity = velocity.subtract(0D, UNPOWERED_FALL * flight.gravityFactor(), 0D);

        float tilt = Math.min(BANK_LIMIT, Math.max(0F, profile.maxTiltDegrees()));
        float roll = Mth.clamp(flight.rollRight() * (airborne ? AIR_LEVELING : GROUND_LEVELING) + state.strafeThrust, -tilt, tilt);
        return new Step(limit(velocity, profile), pitch, roll, Mth.clamp(input.yawRight(), -1F, 1F) * yawRate);
    }

    /** The climb toward the throttle's and the nose's rate, and the thrust along and across the heading. */
    private static Vec3 thrust(State state, Profile profile, Controls input, boolean airborne, Vec3 velocity, Vec3 heading, double pitchRadians)
    {
        double maxVertical = profile.maxVertical();
        // Flying forward follows the nose; the throttle stays an independent climb.
        double target = input.climb() * maxVertical * state.climbTicks / RAMP_TICKS + Math.sin(pitchRadians) * state.forwardThrust * NOSE_CLIMB_SHARE * maxVertical;
        target = Mth.clamp(target, -maxVertical, maxVertical);
        if (!airborne && input.climb() <= 0F)
            target = 0D;
        double y = approach(velocity.y, target, Math.max(MIN_CLIMB_STEP, maxVertical * CLIMB_RESPONSE));

        double length = Math.sqrt(heading.x * heading.x + heading.z * heading.z);
        if (length <= 1.0E-6D)
            return new Vec3(velocity.x, y, velocity.z);
        double forwardX = heading.x / length;
        double forwardZ = heading.z / length;
        // To the right of a heading (x, z) lies (-z, x).
        double along = Math.cos(pitchRadians) * state.forwardThrust * THRUST_ACCELERATION;
        double across = state.strafeThrust * THRUST_ACCELERATION;
        return new Vec3(velocity.x + forwardX * along - forwardZ * across, y, velocity.z + forwardZ * along + forwardX * across);
    }

    /** Caps the speed at the top speed and the climb or sink at the top rate. */
    private static Vec3 limit(Vec3 velocity, Profile profile)
    {
        double maxHorizontal = profile.maxHorizontal();
        double horizontal = velocity.horizontalDistance();
        double scale = horizontal > maxHorizontal ? maxHorizontal / horizontal : 1D;
        double maxVertical = profile.maxVertical();
        return new Vec3(velocity.x * scale, Mth.clamp(velocity.y, -maxVertical, maxVertical), velocity.z * scale);
    }

    /** @return how far, in degrees, the nose points above the horizon */
    public static float pitchUp(Vec3 nose)
    {
        return (float) Math.toDegrees(Math.asin(Mth.clamp(nose.normalize().y, -1D, 1D)));
    }

    /** @return how far, in degrees, the airframe banks to the right: how far its roof leans toward the right of its heading */
    public static float rollRight(Vec3 nose, Vec3 roof)
    {
        Vec3 right = new Vec3(-nose.z, 0D, nose.x);
        if (right.lengthSqr() < 1.0E-12D)
            return 0F;
        return (float) Math.toDegrees(Math.asin(Mth.clamp(roof.normalize().dot(right.normalize()), -1D, 1D)));
    }

    private static double approach(double current, double target, double maxStep)
    {
        return current + Mth.clamp(target - current, -maxStep, maxStep);
    }
}
