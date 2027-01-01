package com.flansmodultimate.common.driveables.companion;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** How an aircraft without a rider goes with its owner and points its weapons. Distances in blocks, angles in degrees. No world access. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class CompanionRules
{
    /** Blocks it goes on standing for after its owner has walked away from it. */
    public static final double SLACK = 4D;
    /** Distance to its owner from which it flies instead of walking. */
    public static final double FLY_DISTANCE = 48D;
    /** The same when it finds no way on the ground. */
    public static final double SHORT_FLIGHT = 24D;
    /** Furthest it shoots. */
    public static final double REACH = 64D;
    /** How far to the side of its nose its weapons reach before it has to turn. */
    public static final float AIM_SIDE = 15F;
    /** How far above and below its nose its weapons reach. */
    public static final float AIM_HEIGHT = 50F;
    /** How far a shot leaves the line of its barrel at most. */
    private static final double MOST_BENT = 65D;
    /** How far off its way it does not turn. */
    private static final float ON_COURSE = 4F;
    /** How far off its way it still walks on while it turns. */
    private static final float WALKS_ON = 35F;
    /** Flying there is worth it again once the owner is this far from where the last flight was to go. */
    private static final double MOVED_ON = 16D;

    public enum Move
    {
        STAND,
        WALK,
        FLY
    }

    /**
     * @param distance
     *            along the ground to the owner
     * @param stop
     *            distance at which it has arrived
     * @param walking
     *            whether it is on its way
     * @param called
     *            whether the owner called it and it has not arrived since
     * @param noWay
     *            whether it found no way on the ground
     * @param mayFly
     *            whether it can fly now, and the owner can be flown to
     * @param sinceFlight
     *            how far the owner went from where it last flew to, or infinity
     */
    public record Following(double distance, double stop, boolean walking, boolean called, boolean noWay, boolean mayFly, double sinceFlight)
    {}

    public static Move follow(Following now)
    {
        if (now.distance <= now.stop || !now.walking && !now.called && now.distance <= now.stop + SLACK)
            return Move.STAND;
        double least = now.noWay ? SHORT_FLIGHT : FLY_DISTANCE;
        if (now.mayFly && now.distance > least && (now.called || now.sinceFlight > MOVED_ON))
            return Move.FLY;
        return now.noWay ? Move.STAND : Move.WALK;
    }

    /**
     * @param off
     *            how far its goal lies to the right of its nose
     * @param coast
     *            how far it still turns to the right once the key is let go
     * @return 1 to turn right, -1 to turn left, 0 to leave it
     */
    public static int turn(float off, float coast)
    {
        float left = off - coast;
        return Math.abs(left) < ON_COURSE ? 0 : (int) Math.signum(left);
    }

    /** @return whether it walks on towards a goal this far to the side */
    public static boolean walksOn(float off)
    {
        return Math.abs(off) < WALKS_ON;
    }

    /** @return the height of a direction above the horizon */
    public static float elevation(Vec3 direction)
    {
        return (float) Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance()));
    }

    /** @return whether weapons that point along the ground hit something this far to the side and up */
    public static boolean isInAim(float off, float elevation)
    {
        return Math.abs(off) <= AIM_SIDE && Math.abs(elevation) <= AIM_HEIGHT;
    }

    /** @return the direction to a target, or that of the barrel if it lies too far beside it */
    public static Vec3 bend(Vec3 barrel, Vec3 toTarget)
    {
        if (toTarget.lengthSqr() < 1.0E-6D)
            return barrel;
        Vec3 wanted = toTarget.normalize();
        double angle = Math.toDegrees(Math.acos(Mth.clamp(wanted.dot(barrel.normalize()), -1D, 1D)));
        return angle <= MOST_BENT ? wanted : barrel;
    }

    /**
     * @param velocity
     *            how the target moves, in blocks per tick
     * @param speed
     *            how fast the shot flies, in blocks per tick
     * @return where the target will be when the shot gets there
     */
    public static Vec3 lead(Vec3 muzzle, Vec3 target, Vec3 velocity, double speed)
    {
        return speed <= 0D ? target : target.add(velocity.scale(Math.min(20D, muzzle.distanceTo(target) / speed)));
    }
}
