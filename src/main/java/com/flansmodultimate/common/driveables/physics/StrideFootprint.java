package com.flansmodultimate.common.driveables.physics;

import java.util.Arrays;

/**
 * The ground a long-legged walker strides over, as heights on a grid below it. Its body rides above the height that half of the ground reaches: a wall
 * or a trench narrower than half its stride leaves the body where it is and is left to the legs. No world access.
 */
public final class StrideFootprint
{
    /** Share of the slope of the ground the body takes on. */
    public static final float BODY_TILT = 0.25F;
    /** Most the legs raise or lower the body in a tick, in blocks. */
    private static final double MAXIMUM_STEP = 0.3D;
    /** Share of the height difference they make up in a tick. */
    private static final double RESPONSE = 0.2D;
    /** Most the legs change the vertical speed in a tick. They catch a fall over some ticks. */
    private static final double MAXIMUM_PUSH = 0.5D;

    private final double[] heights;
    private final double[] front;
    private final double[] rear;
    private int count;
    private int frontCount;
    private int rearCount;

    /**
     * @param capacity
     *            number of samples
     */
    public StrideFootprint(int capacity)
    {
        heights = new double[capacity];
        front = new double[capacity];
        rear = new double[capacity];
    }

    /**
     * @param share
     *            where along the stride the sample was taken, from -1 (rear) to 1 (front)
     * @param height
     *            height of the ground there, or negative infinity where the legs reach none
     */
    public void add(double share, double height)
    {
        heights[count++] = height;
        if (share > 0.3D)
            front[frontCount++] = height;
        else if (share < -0.3D)
            rear[rearCount++] = height;
    }

    /** @return the height that carries the body; negative infinity where less than half of the ground is in reach */
    public double height()
    {
        return median(heights, count);
    }

    /**
     * @param distance
     *            from the middle of the front samples to that of the rear ones
     * @return slope of the ground in degrees, nose up positive; 0 where an end has no ground
     */
    public float slope(double distance)
    {
        double rise = median(front, frontCount) - median(rear, rearCount);
        return Double.isFinite(rise) && distance > 0D ? (float) Math.toDegrees(Math.atan2(rise, distance)) : 0F;
    }

    /**
     * @param verticalSpeed
     *            speed after this tick's gravity
     * @param error
     *            how far the body hangs below the height that carries it
     * @return the speed the legs leave it
     */
    public static double carry(double verticalSpeed, double error)
    {
        double wanted = Math.max(-MAXIMUM_STEP, Math.min(MAXIMUM_STEP, error * RESPONSE));
        return verticalSpeed + Math.max(-MAXIMUM_PUSH, Math.min(MAXIMUM_PUSH, wanted - verticalSpeed));
    }

    private static double median(double[] values, int size)
    {
        if (size == 0)
            return Double.NEGATIVE_INFINITY;
        double[] sorted = Arrays.copyOf(values, size);
        Arrays.sort(sorted);
        return sorted[size / 2];
    }
}
