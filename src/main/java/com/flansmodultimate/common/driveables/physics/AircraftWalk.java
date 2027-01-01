package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * An aircraft that walks on its landing legs. Nothing here needs a world, so the server and the pilot's own screen calculate the same.
 * Speeds are in blocks per tick.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AircraftWalk
{
    /** Turn rate in degrees per second of an aircraft without one of its own. */
    public static final float DEFAULT_TURN_RATE = 45F;
    /** Share of its walking speed it walks backwards with. */
    private static final double BACKWARD_SHARE = 0.5D;
    /** Ticks it takes to reach its walking speed from standing still. */
    private static final double PACE_TICKS = 20D;
    /** Speed at which the feet are lifted as high as they go. */
    private static final double FULL_LIFT_SPEED = 0.1D;

    /**
     * @param speed
     *            speed along its heading, negative backwards
     * @param direction
     *            1 to walk forwards, -1 backwards, 0 to stop
     * @param top
     *            its walking speed
     * @return the speed after one tick
     */
    public static double pace(double speed, int direction, double top)
    {
        if (!Double.isFinite(speed) || top <= 0D)
            return 0D;
        double wanted = Integer.signum(direction) * (direction < 0 ? top * BACKWARD_SHARE : top);
        double step = top / PACE_TICKS;
        // Whoever comes to the ground faster than it walks is braked at least as hard as one that only lands.
        double braked = HoverFlight.brake(new Vec3(speed, 0D, 0D)).x;
        if (Math.abs(speed) > top && Math.abs(braked) < Math.abs(speed) - step)
            return braked;
        return speed + Mth.clamp(wanted - speed, -step, step);
    }

    /**
     * @param velocity
     *            velocity before this tick
     * @param heading
     *            where it looks along the ground, of length 1
     * @return the velocity after one tick: at its pace along its heading, braked across it. Its rise and fall stay as they are.
     */
    public static Vec3 velocity(Vec3 velocity, Vec3 heading, int direction, double top)
    {
        double along = velocity.x * heading.x + velocity.z * heading.z;
        Vec3 across = HoverFlight.brake(new Vec3(velocity.x - heading.x * along, 0D, velocity.z - heading.z * along));
        double pace = pace(along, direction, top);
        return new Vec3(heading.x * pace + across.x, velocity.y, heading.z * pace + across.z);
    }

    /**
     * @param sideBefore
     *            direction from the middle to the legs of a side, before this tick
     * @param side
     *            the same now
     * @param distance
     *            how far out these legs are, in blocks
     * @return how far the hull went forwards over the feet of that side, which in a turn is more on one side than on the other
     */
    public static double step(Vec3 moved, Vec3 heading, Vec3 sideBefore, Vec3 side, double distance)
    {
        return (moved.x + (side.x - sideBefore.x) * distance) * heading.x + (moved.z + (side.z - sideBefore.z) * distance) * heading.z;
    }

    /** @return how high the feet are lifted for steps of this length on either side, from 0 for one that stands to 1 */
    public static float lift(double step, double otherStep)
    {
        return (float) Math.min(1D, Math.max(Math.abs(step), Math.abs(otherStep)) / FULL_LIFT_SPEED);
    }
}
