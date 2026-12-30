package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.phys.Vec3;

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
    /** Turn of the nose up to which it counts as held steady, and from which on the aircraft is in a loop and not on its way up. In degrees per tick. */
    public static final double STEADY_TURN = 0.4D;
    public static final double LOOP_TURN = 0.8D;
    /** How much of the turn in a tick counts at once. */
    private static final double TURN_BLEND = 0.2D;
    /** Share of the way from where the help begins to the border after which there is all of it. */
    public static final double FULL_SHARE = 0.5D;
    /** Growth of the added climb in a tick: 120 blocks per second in a second. */
    public static final double GROWTH = 0.3D;
    /** Loss of the added climb in a tick once the nose drops or the throttle closes. */
    public static final double FALL = 0.3D;

    /** @return how much of the help there is at this height, from 0 to 1 */
    public static double heightShare(FlightEnvironment environment, double y)
    {
        double top = environment.climbTop();
        if (top <= 0D)
            return 0D;
        double start = top * environment.climbStart();
        return share(y, start, start + (top - start) * FULL_SHARE);
    }

    /** @param noseUp vertical part of the direction the nose points in */
    public static double noseShare(double noseUp)
    {
        return share(Math.toDegrees(Math.asin(Math.max(-1D, Math.min(1D, noseUp)))), START_ANGLE, FULL_ANGLE);
    }

    /** @return how fast the nose turns, in degrees per tick, evened out over the last ticks */
    public static double turnRate(double before, Vec3 lastNose, Vec3 nose)
    {
        double turn = Math.toDegrees(Math.atan2(lastNose.cross(nose).length(), lastNose.dot(nose)));
        return before + (turn - before) * TURN_BLEND;
    }

    /** @return how much of the help is left while the nose turns this fast, so that no loop of a dogfight ends in orbit */
    public static double steadyShare(double turnRate)
    {
        return 1D - share(turnRate, STEADY_TURN, LOOP_TURN);
    }

    /**
     * @param added climb added in the last tick
     * @param wanted climb the aircraft is helped to in thin air, its speed in space times its throttle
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
