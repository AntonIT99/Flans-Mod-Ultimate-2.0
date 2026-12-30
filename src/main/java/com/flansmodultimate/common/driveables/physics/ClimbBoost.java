package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Lifts an aircraft that reaches orbit out of the atmosphere faster and faster the higher it gets. What it adds to the climb is
 * kept apart from what the flight model makes, or drag would eat it up again in the next tick. Speeds are in blocks per tick.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClimbBoost
{
    /** Angle of the nose above the horizon from which on the climb is helped, and at which it is helped fully. */
    public static final double START_ANGLE = 10D;
    public static final double FULL_ANGLE = 30D;
    /** Growth of the added climb in a tick: 60 blocks per second in a second. */
    public static final double GROWTH = 0.15D;
    /** Loss of the added climb in a tick once the nose drops or the throttle closes. */
    public static final double FALL = 0.3D;

    /** @return how much of the help there is at this height, from 0 to 1 */
    public static double heightShare(FlightEnvironment environment, double y)
    {
        double top = environment.climbTop();
        if (top <= 0D)
            return 0D;
        double start = top * environment.climbStart();
        return share(y, start, top);
    }

    /** @param noseUp vertical part of the direction the nose points in */
    public static double noseShare(double noseUp)
    {
        return share(Math.toDegrees(Math.asin(Math.max(-1D, Math.min(1D, noseUp)))), START_ANGLE, FULL_ANGLE);
    }

    /**
     * @param added climb added in the last tick
     * @param wanted climb the aircraft is helped to at the border, its speed in space times its throttle
     * @param climb climb its flight model makes by itself
     * @param share how much of the help it gets
     * @return the climb to add in this tick
     */
    public static double next(double added, double wanted, double climb, double share)
    {
        double own = Math.max(0D, climb);
        double target = Math.max(0D, Math.min(wanted, VehiclePhysicsConstants.REAL_WORLD_MOVEMENT_CLAMP_BLOCKS_PER_TICK) - own) * share;
        double next = target > added ? Math.min(target, added + GROWTH) : Math.max(target, added - FALL);
        return Math.max(0D, Math.min(next, VehiclePhysicsConstants.REAL_WORLD_MOVEMENT_CLAMP_BLOCKS_PER_TICK - own));
    }

    private static double share(double value, double start, double full)
    {
        if (full <= start)
            return value >= full ? 1D : 0D;
        return Math.max(0D, Math.min(1D, (value - start) / (full - start)));
    }
}
