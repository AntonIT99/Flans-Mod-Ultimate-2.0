package com.flansmodultimate.common.driveables.physics;

/**
 * The Labjac fork's throttle keys in its own rates: {@code AccelerationSpeed} and {@code DecelerationSpeed} scale how far the
 * pedal travels each tick, and {@code BrakeMultiplier} how fast the brake pulls the throttle back to idle.
 */
public final class LabjacThrottle
{
    /** Pedal travel per tick at a speed of one: a land vehicle's either way, an epic ship's or a submarine's forward and back. */
    static final float LAND_STEP = 0.1F;
    static final float HEAVY_HULL_FORWARD_STEP = 0.01F;
    static final float HEAVY_HULL_BACKWARD_STEP = 0.02F;
    /** The fork's brake keeps {@code 0.91 / (BrakeMultiplier + 0.01)} of the throttle each tick. */
    private static final double BRAKE_KEEP = 0.91D;
    private static final double BRAKE_OFFSET = 0.01D;
    private static final double DEFAULT_BRAKE_DECAY = Math.log((1D + BRAKE_OFFSET) / BRAKE_KEEP);
    /** A brake this many times the default stops any throttle within a tick or two; harder means nothing more. */
    static final float MAX_BRAKE_STRENGTH = 10F;

    private LabjacThrottle()
    {}

    /**
     * @param speed     the authored {@code AccelerationSpeed} or {@code DecelerationSpeed}
     * @param forward   whether the pedal is opening the throttle rather than closing it
     * @param heavyHull an epic ship or a submarine, whose pedal the fork moves a tenth as far
     * @return the pedal's travel per tick
     */
    public static float pedalStep(float speed, boolean forward, boolean heavyHull)
    {
        if (!Float.isFinite(speed) || speed <= 0F)
            return 0F;
        float base;
        if (!heavyHull)
            base = LAND_STEP;
        else if (forward)
            base = HEAVY_HULL_FORWARD_STEP;
        else
            base = HEAVY_HULL_BACKWARD_STEP;
        return speed * base;
    }

    /**
     * The fork's brake takes a share of the throttle away each tick; the target's takes a fixed step. This is how many
     * times faster than the fork's default brake it decays the throttle, so it scales the target's step alike.
     *
     * @return 1 for {@code BrakeMultiplier 1}, 0 where the fork's brake would not slow the vehicle at all
     */
    public static float brakeStrength(float brakeMultiplier)
    {
        if (!Float.isFinite(brakeMultiplier))
            return 1F;
        double share = (brakeMultiplier + BRAKE_OFFSET) / BRAKE_KEEP;
        if (share <= 1D)
            return 0F;
        return (float) Math.min(MAX_BRAKE_STRENGTH, Math.log(share) / DEFAULT_BRAKE_DECAY);
    }
}
