package com.flansmodultimate.common.driveables.visual;

/**
 * The ground below the feet of a walker, for its legs to reach. The model says where its feet are while it is drawn, the vehicle looks up the ground there
 * each tick. Client side, without world access.
 */
public final class FootContacts
{
    /** Most feet a walker can have. */
    public static final int MAX_FEET = 8;
    /** Blocks a foot moves towards its ground in a tick. */
    private static final float RATE = 0.3F;

    private final float[] forward = new float[MAX_FEET];
    private final float[] side = new float[MAX_FEET];
    private final float[] offset = new float[MAX_FEET];
    private final float[] previous = new float[MAX_FEET];
    private final boolean[] asked = new boolean[MAX_FEET];

    /** Looks up the ground at a point below the hull. */
    @FunctionalInterface
    public interface Ground
    {
        /** @return how far the ground there is above the plane the walker stands on, in blocks; below 0 where it lies lower */
        float above(float forward, float side);
    }

    /**
     * @param foot
     *            index of the foot
     * @param x
     *            where it is along the hull, in blocks
     * @param z
     *            where it is across the hull
     * @return how far to raise the foot, in blocks
     */
    public float offset(int foot, float x, float z, float partialTick)
    {
        if (foot < 0 || foot >= MAX_FEET)
            return 0F;
        forward[foot] = x;
        side[foot] = z;
        asked[foot] = true;
        return previous[foot] + (offset[foot] - previous[foot]) * partialTick;
    }

    /**
     * @param standing
     *            whether the legs carry the walker; in the air they take their ordinary pose
     */
    public void tick(Ground ground, boolean standing)
    {
        for (int foot = 0; foot < MAX_FEET; foot++)
        {
            previous[foot] = offset[foot];
            // A foot that is not drawn, as on a walker out of sight, needs no look-up
            float target = standing && asked[foot] ? ground.above(forward[foot], side[foot]) : 0F;
            asked[foot] = false;
            offset[foot] += Math.max(-RATE, Math.min(RATE, target - offset[foot]));
        }
    }
}
