package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.phys.Vec3;

/**
 * An aircraft where there is no air: it flies where its nose points, needs as long to reach its top speed as in the air, and
 * comes to a stop with its throttle closed. Speeds are in blocks per tick. Nothing here needs a world, so the server and the
 * pilot's own screen calculate the same.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpaceFlight
{
    /** Share of the way from the flight path to the nose the velocity swings in a tick. */
    public static final double ALIGNMENT = 0.5D;
    /** Speed lost each tick with the throttle closed at the least, so that the aircraft really stops. */
    public static final double COASTING_LOSS = 0.0025D;
    /**
     * Share of its thrust that makes an aircraft in the air faster, as the rest is lost while its velocity swings after its nose. It
     * keeps the time to top speed the same.
     */
    public static final double THRUST_SHARE = 0.72D;
    /** Speed with which an aircraft sinks whose engine needs air. */
    public static final double SINKING_SPEED = 0.25D;
    private static final double SINKING_ACCELERATION = 0.005D;
    /** Share of its speed such an aircraft keeps in a tick. */
    private static final double GLIDING = 0.99D;
    /** Ticks in which an aircraft without a real-world profile reaches 95 % of its top speed. */
    private static final double LEGACY_TICKS = 160D;
    /** Inverse hyperbolic tangent of 95 %: how many times speed over acceleration that takes against a drag that grows with the square. */
    private static final double LEGACY_REACH = 1.83D;

    /**
     * @param mglt speed in space after the lore, 0 for an aircraft that is as fast there as in the air
     * @param airTop top speed in the air
     * @return the top speed in space
     */
    public static double topSpeed(double mglt, double kmhPerMglt, double airTop)
    {
        double top = mglt > 0D && kmhPerMglt > 0D ? VehiclePhysicsUnits.kmhToBlocksPerTick(mglt * kmhPerMglt) : airTop;
        return Math.min(Math.max(0D, top), VehiclePhysicsConstants.REAL_WORLD_MOVEMENT_CLAMP_BLOCKS_PER_TICK);
    }

    /** @return the change of speed in a tick of an aircraft whose thrust and drag nobody has told */
    public static double legacyAcceleration(double speed, double throttle, double top)
    {
        if (top <= 0D)
            return 0D;
        double share = speed / top;
        return top * LEGACY_REACH / LEGACY_TICKS * (Math.max(0D, throttle) - share * share);
    }

    /**
     * @param acceleration change of speed in a tick from thrust and drag together
     * @param powered whether the engine pushes at all
     */
    public static double speed(double speed, double acceleration, boolean powered, double top)
    {
        double change = powered ? acceleration : Math.min(acceleration, -COASTING_LOSS);
        return Math.max(0D, Math.min(top, speed + change));
    }

    /** @return the velocity of an aircraft that swings its flight path after its nose at this speed */
    public static Vec3 velocity(Vec3 current, Vec3 nose, double speed)
    {
        if (speed <= 0D)
            return Vec3.ZERO;
        Vec3 swung = current.scale(1D - ALIGNMENT).add(nose.scale(ALIGNMENT * speed));
        double length = swung.length();
        return length < 1.0E-7D ? nose.scale(speed) : swung.scale(speed / length);
    }

    /** @return the velocity of an aircraft whose engine needs air: it glides on for a while and sinks slowly, back to where there is some */
    public static Vec3 withoutAir(Vec3 current)
    {
        double sinking = current.y > -SINKING_SPEED ? Math.max(-SINKING_SPEED, current.y - SINKING_ACCELERATION) : Math.min(-SINKING_SPEED, current.y * GLIDING);
        return new Vec3(current.x * GLIDING, sinking, current.z * GLIDING);
    }

    /** @return the turn rate of the two that turns faster, in the direction asked for */
    public static float stronger(float first, float second)
    {
        return Math.abs(first) >= Math.abs(second) ? first : second;
    }
}
