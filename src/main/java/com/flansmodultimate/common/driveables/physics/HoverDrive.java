package com.flansmodultimate.common.driveables.physics;

import lombok.Getter;

/**
 * The repulsors of a ground vehicle: the height they hold, the cushion that holds it, the lean into turns and the boost. Both the server and the
 * predicting client step one of their own. No world access.
 */
public final class HoverDrive
{
    /** Energy a boost needs to start, so that an empty bar does not stutter. */
    public static final float MINIMUM_BOOST_ENERGY = 0.2F;
    /** Blocks per tick the vehicle rises from the ground when its engine starts, and settles when it stops. */
    private static final float SETTLE_RATE = 0.04F;
    /** Share of the whole range the height lever moves each tick, between the limits below. */
    private static final float LEVER_SHARE = 0.01F;
    private static final float MINIMUM_LEVER_RATE = 0.03F;
    private static final float MAXIMUM_LEVER_RATE = 0.25F;

    /** Upward speed gained each tick for each block the vehicle hangs too low. */
    private static final double STIFFNESS = 0.05D;
    /** Share of the speed towards or away from the ground that the cushion takes out each tick. */
    private static final double DAMPING = 0.34D;
    /** Most the cushion changes the vertical speed in a tick. */
    private static final double MAXIMUM_PUSH = 0.3D;
    private static final double MAXIMUM_RISE = 1.2D;
    /** A jump of the ground under the wheels by more than this is an edge, not a slope the cushion has to follow at once. */
    private static final double MAXIMUM_GROUND_STEP = 0.7D;
    /** Share of gravity the repulsors do not carry with nothing below them to push against. */
    private static final double SINK_GRAVITY = 0.35D;
    private static final double SINK_SPEED = 0.45D;
    /** Most the vehicle hangs too high, in blocks, for the cushion to let it down faster. */
    private static final double MAXIMUM_DROP = 1.5D;

    /** Share of the lean the vehicle takes on each tick. */
    private static final float LEAN_RESPONSE = 0.12F;
    /** How far the nose dips under full brakes and rises in a boost, as a share of the lean in turns. */
    private static final float BRAKING_DIP = 0.5F;

    /** Share of the steering that stays each tick after the key is let go. */
    public static final float STEERING_RETURN = 0.75F;
    /** Degrees its nose may point away from its path before the steering gives way, and at which it turns no further. */
    private static final double FREE_SLIP = 20D;
    private static final double FULL_SLIP = 50D;
    /** Speeds in blocks per tick between which the path begins to matter. Slower vehicles, also strafing ones, turn freely. */
    private static final double SLIP_SPEED = 0.35D;
    private static final double FULL_SLIP_SPEED = 0.7D;
    /** Share of the speed a slide loses that the lean turns into speed along the new heading. */
    private static final double CARVED_SHARE = 0.6D;
    /** Ticks ahead at which the repulsors notice a ledge, and how fast they can lift the vehicle over it. */
    private static final int[] LEDGE_TICKS = {2, 4, 6};
    private static final double MAXIMUM_LEDGE_RISE = 0.6D;

    /** Height the repulsors hold now, in blocks; 0 for a vehicle that sits on the ground. */
    @Getter
    private float ride;
    /** Height the driver has chosen, or NaN before the first tick. */
    private float lever = Float.NaN;
    /** Boost energy left, from 0 to 1. */
    @Getter
    private float energy = 1F;
    @Getter
    private boolean boosting;
    /** Lean in degrees, nose up and leaning to the right. */
    @Getter
    private float leanPitch;
    @Getter
    private float leanRoll;
    private double previousError = Double.NaN;

    /** @return the height the driver has chosen */
    public float lever(HoverSpec spec)
    {
        return Float.isNaN(lever) ? spec.height() : lever;
    }

    /** Takes over the state another side has reached. */
    public void adopt(float ride, float lever, float energy, boolean boosting)
    {
        this.ride = Math.max(0F, ride);
        this.lever = lever;
        this.energy = Math.max(0F, Math.min(1F, energy));
        this.boosting = boosting;
        previousError = Double.NaN;
    }

    /**
     * Moves the height lever and lets the vehicle rise to it, or settle without power.
     *
     * @param direction
     *            1 to raise, -1 to lower, 0 to keep the height
     */
    public void stepHeight(HoverSpec spec, boolean powered, int direction)
    {
        float chosen = lever(spec);
        float rate = clamp((spec.maxHeight() - spec.minHeight()) * LEVER_SHARE, MINIMUM_LEVER_RATE, MAXIMUM_LEVER_RATE);
        if (powered && spec.adjustable())
            chosen += direction * rate;
        lever = clamp(chosen, spec.minHeight(), spec.maxHeight());
        ride = approach(ride, powered ? lever : 0F, powered ? Math.max(SETTLE_RATE, rate) : Math.max(SETTLE_RATE, ride * 0.04F));
        if (ride > 0F)
            return;
        previousError = Double.NaN;
        leanPitch = 0F;
        leanRoll = 0F;
    }

    /** Starts a boost where there is energy for one, or ends the running one. */
    public void toggleBoost(HoverSpec spec)
    {
        boosting = !boosting && spec.boosts() && ride > 0F && energy >= MINIMUM_BOOST_ENERGY;
    }

    /**
     * Uses or refills the boost energy for a tick.
     *
     * @param driving
     *            whether the vehicle hovers and is driven forwards; a boost ends with it
     */
    public void stepBoost(HoverSpec spec, boolean driving)
    {
        if (!driving)
            boosting = false;
        if (boosting)
        {
            energy = Math.max(0F, energy - 1F / Math.max(1, spec.boostTicks()));
            boosting = energy > 0F;
        }
        else
        {
            energy = Math.min(1F, energy + 1F / Math.max(1, spec.rechargeTicks()));
        }
    }

    /**
     * @param topSpeed
     *            the vehicle's own top speed, in blocks per tick
     * @return how many times that speed the running boost reaches; 1 without one
     */
    public double speedFactor(HoverSpec spec, double topSpeed)
    {
        return boosting && topSpeed > 0D ? Math.max(1D, spec.boostSpeed() / topSpeed) : 1D;
    }

    /**
     * The soft spring that holds the vehicle above ground or water. It follows a slope without lagging behind it, and lets the vehicle bob where
     * the ground changes at once.
     *
     * @param verticalSpeed
     *            speed the last tick left, without this tick's gravity
     * @param error
     *            how far the vehicle hangs below the height it should have, in blocks
     */
    public double cushion(double verticalSpeed, double error)
    {
        double rate = Double.isNaN(previousError) ? -verticalSpeed : clamp(error - previousError, -MAXIMUM_GROUND_STEP, MAXIMUM_GROUND_STEP);
        previousError = error;
        // Close to the ground it pushes back harder
        double depth = error > 0D ? Math.min(1D, error / Math.max(0.25D, ride)) : 0D;
        double push = clamp(Math.max(-MAXIMUM_DROP, error) * STIFFNESS * (1D + 2D * depth * depth) + rate * DAMPING, -MAXIMUM_PUSH, MAXIMUM_PUSH);
        return Math.min(MAXIMUM_RISE, verticalSpeed + push);
    }

    /** Vertical speed with nothing in reach below: the repulsors still carry most of the weight, so that the vehicle sinks instead of falling. */
    public double sink(double verticalSpeed, double gravity)
    {
        previousError = Double.NaN;
        double sinking = verticalSpeed - Math.max(0D, gravity) * SINK_GRAVITY;
        return sinking < -SINK_SPEED ? Math.min(-SINK_SPEED, verticalSpeed + MAXIMUM_PUSH / 3D) : sinking;
    }

    /**
     * Leans the vehicle into its turn and dips its nose while it brakes.
     *
     * @param turn
     *            how hard it turns, from -1 (left) to 1 (right)
     * @param speedShare
     *            its speed as a share of its top speed
     * @param braking
     *            how hard it brakes, from 0 to 1, or below 0 while it is boosted
     */
    public void stepLean(HoverSpec spec, float turn, float speedShare, float braking)
    {
        float share = ride > 0F ? clamp(speedShare, 0F, 1F) : 0F;
        leanRoll += (spec.leanAngle() * clamp(turn, -1F, 1F) * share - leanRoll) * LEAN_RESPONSE;
        leanPitch += (-spec.leanAngle() * BRAKING_DIP * clamp(braking, -1F, 1F) * share - leanPitch) * LEAN_RESPONSE;
    }

    /**
     * Keeps a fast vehicle from spinning out: the further its nose points away from its path, the less it turns further away.
     *
     * @param forwardSpeed
     *            speed along its heading, in blocks per tick
     * @param sideSpeed
     *            speed to its right
     * @param yawDelta
     *            how far the steering would turn it this tick, to the right positive
     * @return share of that turn it makes
     */
    public static float steeringShare(double forwardSpeed, double sideSpeed, float yawDelta)
    {
        // Towards its path it always turns
        if (yawDelta * sideSpeed >= 0D)
            return 1F;
        double slip = Math.toDegrees(Math.atan2(Math.abs(sideSpeed), Math.abs(forwardSpeed)));
        double held = clamp((slip - FREE_SLIP) / (FULL_SLIP - FREE_SLIP), 0D, 1D);
        double fast = clamp((Math.hypot(forwardSpeed, sideSpeed) - SLIP_SPEED) / (FULL_SLIP_SPEED - SLIP_SPEED), 0D, 1D);
        return (float) (1D - held * fast);
    }

    /** @return forward speed a leaning vehicle gains from the slide its grip takes out this tick, in blocks per tick */
    public static double carvedSpeed(double forwardSpeed, double sideSpeed, double grip)
    {
        double speed = Math.hypot(forwardSpeed, sideSpeed);
        if (forwardSpeed <= 0D || speed < 1.0E-6D)
            return 0D;
        return (speed - Math.hypot(forwardSpeed, sideSpeed * (1D - grip))) * CARVED_SHARE * forwardSpeed / speed;
    }

    /** The ground ahead of the vehicle. */
    @FunctionalInterface
    public interface Ledge
    {
        /** @return blocks the vehicle has to rise to clear what it reaches in some ticks; 0 or less for free ground, or a wall it cannot clear */
        double rise(int ticks);
    }

    /** @return vertical speed that takes the vehicle over the ledges in its way in time */
    public static double clearLedges(double verticalSpeed, Ledge ledge)
    {
        double speed = verticalSpeed;
        for (int ticks : LEDGE_TICKS)
        {
            double rise = ledge.rise(ticks);
            if (rise > 0D)
                speed = Math.max(speed, Math.min(MAXIMUM_LEDGE_RISE, rise / ticks));
        }
        return speed;
    }

    private static float approach(float value, float target, float step)
    {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    private static float clamp(float value, float minimum, float maximum)
    {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double clamp(double value, double minimum, double maximum)
    {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
