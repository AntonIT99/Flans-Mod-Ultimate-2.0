package com.flansmodultimate.common.driveables.physics;

import lombok.Getter;

/**
 * The leap of a light walker: when it may take off, how fast, and when it has landed. Both the server and the predicting
 * client step one of their own. No world access.
 */
public final class WalkerLeap
{
    /** Ticks the legs need after a landing before they can leap again. */
    public static final int RECOVERY_TICKS = 8;
    /** Highest leap a definition can ask for, in blocks. */
    public static final float MAX_HEIGHT = 16F;

    /** Whether the walker is in the air from a leap. */
    @Getter
    private boolean airborne;
    private int recovery;

    /**
     * Ends a leap that has come down. Called once a tick, before {@link #takeOff}.
     *
     * @param verticalSpeed
     *            speed the last tick left, positive upwards
     * @param supported
     *            whether the walker stands on something or is in water
     * @return whether it landed in this tick
     */
    public boolean land(double verticalSpeed, boolean supported)
    {
        if (recovery > 0)
            --recovery;
        if (!airborne || verticalSpeed > 0D || !supported)
            return false;
        airborne = false;
        recovery = RECOVERY_TICKS;
        return true;
    }

    /** @return whether the walker leaves the ground in this tick */
    public boolean takeOff(boolean wanted, boolean standing)
    {
        if (!wanted || !standing || airborne || recovery > 0)
            return false;
        airborne = true;
        return true;
    }

    /**
     * @param height
     *            rise of the leap, in blocks
     * @param gravity
     *            downward speed gained per tick, before each move
     * @return upward speed in blocks per tick, before the first tick's gravity, whose whole ticks add up to that height
     */
    public static double takeOffSpeed(double height, double gravity)
    {
        if (!Double.isFinite(height) || !Double.isFinite(gravity) || height <= 0D || gravity <= 0D)
            return 0D;
        return gravity / 2D + Math.sqrt(gravity * gravity / 4D + 2D * gravity * height);
    }
}
