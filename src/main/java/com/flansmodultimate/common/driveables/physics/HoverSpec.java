package com.flansmodultimate.common.driveables.physics;

/**
 * How a ground vehicle on repulsors hovers, as its definition states it. Lengths are in blocks, speeds in blocks per tick.
 *
 * @param height
 *            height of its underside above ground or water while it is driven
 * @param minHeight
 *            lowest height the driver can choose
 * @param maxHeight
 *            highest height the driver can choose; equal to the lowest where the height is fixed
 * @param grip
 *            share of its sideways slide it loses each tick
 * @param leanAngle
 *            most it leans into a turn, in degrees
 * @param strafeSpeed
 *            sideways speed; 0 for a vehicle that cannot strafe
 * @param boostSpeed
 *            top speed of a boost; 0 for a vehicle without one
 * @param boostTicks
 *            how long a full energy bar lasts
 * @param rechargeTicks
 *            how long an empty one takes to fill up again
 */
public record HoverSpec(float height, float minHeight, float maxHeight, float grip, float leanAngle, double strafeSpeed, double boostSpeed, int boostTicks, int rechargeTicks)
{
    /** Highest a definition can let a vehicle hover, in blocks. */
    public static final float MAX_HEIGHT = 50F;

    public boolean adjustable()
    {
        return maxHeight > minHeight;
    }

    public boolean boosts()
    {
        return boostSpeed > 0D;
    }
}
