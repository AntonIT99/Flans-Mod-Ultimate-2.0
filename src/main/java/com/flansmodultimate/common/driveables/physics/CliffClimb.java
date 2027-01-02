package com.flansmodultimate.common.driveables.physics;

import lombok.Getter;

/**
 * A heavy walker that climbs steep and vertical rock. Its feet lie in a plane, which is laid against whatever is in front of and below it while the
 * walker moves along: at the foot of a cliff the plane turns up the wall, at the top it turns back over the edge. Works in the vertical plane the walker
 * moves in, with {@code x} forwards and {@code y} upwards. No world access.
 */
public final class CliffClimb
{
    /** Steepest pose the walk over ordinary ground leaves, and the one at which a climb ends. */
    public static final float GROUND_ANGLE = 30F;
    /** Ticks a wall has to stop the walker before it climbs. */
    private static final int WALL_TICKS = 6;
    /** Ticks the walker has to raise itself onto the wall before level ground ends the climb. */
    private static final int RAISING_TICKS = 60;
    private static final int LOOSE_TICKS = 20;
    /** Places along the feet at which the rock is probed. */
    private static final int PROBES = 9;
    /** How far above and below the plane of the feet rock is looked for, in blocks. */
    private static final double PROBE_ABOVE = 1.5D;
    private static final double PROBE_BELOW = 2D;
    /** Degrees the walker turns along the rock each tick at most. */
    private static final float TURN_RATE = 1.5F;
    /** Blocks the walker moves towards or away from the rock each tick at most. */
    private static final double SETTLE_RATE = 0.2D;

    /** Whether the walker holds on to rock. */
    @Getter
    private boolean climbing;
    private int blockedTicks;
    private int looseTicks;
    /** Ticks since the climb began. It cannot end while the walker still stands at the foot of the wall. */
    private int climbedTicks;

    /** The rock in the plane the walker moves in. */
    @FunctionalInterface
    public interface Rock
    {
        /**
         * @return how far along the line rock is met first, from 0 to 1; 0 for a line that starts in rock and above 1 where there is none
         */
        double clip(double fromX, double fromY, double toX, double toY);
    }

    /**
     * What a tick of climbing does.
     *
     * @param x
     *            movement forwards, in blocks
     * @param y
     *            movement upwards
     * @param pitch
     *            new pitch in degrees, nose up positive
     */
    public record Step(double x, double y, float pitch)
    {}

    /** Lets a walker that was saved on a cliff hold on to it. */
    public void resume(float pitch, float steepest)
    {
        if (!climbing && steepest > GROUND_ANGLE && pitch > GROUND_ANGLE + 5F)
        {
            climbing = true;
            climbedTicks = RAISING_TICKS;
        }
    }

    public void letGo()
    {
        climbing = false;
        blockedTicks = 0;
        looseTicks = 0;
        climbedTicks = 0;
    }

    /**
     * Counts how long a wall has stopped the walker while it tries to go on.
     *
     * @return whether it starts to climb
     */
    public boolean meetWall(boolean forwards, boolean blocked)
    {
        blockedTicks = forwards && blocked ? blockedTicks + 1 : 0;
        if (blockedTicks < WALL_TICKS)
            return false;
        climbing = true;
        blockedTicks = 0;
        looseTicks = 0;
        climbedTicks = 0;
        return true;
    }

    /**
     * Moves the walker along the rock.
     *
     * @param pitch
     *            in degrees, nose up positive
     * @param front
     *            distance from the origin of the walker to its front feet, in blocks
     * @param rear
     *            distance to its rear feet
     * @param speed
     *            along the rock in blocks per tick, negative for backing down
     * @param steepest
     *            steepest pitch it climbs at
     */
    public Step step(Rock rock, float pitch, double front, double rear, double speed, float steepest)
    {
        double angle = Math.toRadians(pitch);
        double forwardX = Math.cos(angle);
        double forwardY = Math.sin(angle);
        double upX = -forwardY;
        double upY = forwardX;
        double sumS = 0D;
        double sumD = 0D;
        double sumSS = 0D;
        double sumSD = 0D;
        double highest = Double.NEGATIVE_INFINITY;
        int held = 0;
        for (int index = 0; index < PROBES; index++)
        {
            double s = -rear + (front + rear) * index / (PROBES - 1);
            double baseX = forwardX * s;
            double baseY = forwardY * s;
            double share = rock.clip(baseX + upX * PROBE_ABOVE, baseY + upY * PROBE_ABOVE, baseX - upX * PROBE_BELOW, baseY - upY * PROBE_BELOW);
            double distance;
            if (share > 1D)
            {
                distance = -PROBE_BELOW / 2D;
            }
            else
            {
                distance = PROBE_ABOVE - share * (PROBE_ABOVE + PROBE_BELOW);
                highest = Math.max(highest, distance);
                held++;
            }
            sumS += s;
            sumD += distance;
            sumSS += s * s;
            sumSD += s * distance;
        }
        looseTicks = held == 0 ? looseTicks + 1 : 0;
        climbedTicks++;
        double slope = (PROBES * sumSD - sumS * sumD) / (PROBES * sumSS - sumS * sumS);
        float turn = (float) Math.toDegrees(Math.atan(slope)) * 0.3F;
        float turned = Math.max(0F, Math.min(steepest, pitch + Math.max(-TURN_RATE, Math.min(TURN_RATE, turn))));
        // The feet rest on the line through the rock, and never sink deeper than the rock that reaches highest lets them
        double lift = held == 0 ? -0.1D : Math.max(sumD / PROBES, highest - 0.6D) * 0.35D;
        lift = Math.max(-SETTLE_RATE, Math.min(SETTLE_RATE, lift));
        return new Step(forwardX * speed + upX * lift, forwardY * speed + upY * lift, turned);
    }

    /**
     * Ends the climb once the walker stands on ordinary ground again or has lost the rock.
     *
     * @param onGround
     *            whether the ground below carries it
     */
    public void finish(float pitch, float steepestGround, boolean onGround)
    {
        if (looseTicks > LOOSE_TICKS || climbedTicks > RAISING_TICKS && onGround && pitch < GROUND_ANGLE && steepestGround < GROUND_ANGLE)
            letGo();
    }
}
