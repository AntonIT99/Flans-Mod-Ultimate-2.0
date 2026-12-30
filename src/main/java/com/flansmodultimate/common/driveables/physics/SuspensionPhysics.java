package com.flansmodultimate.common.driveables.physics;

/**
 * Allocation-free suspension response functions shared by driveable physics.
 * The response is deliberately over-damped: terrain displacement is converted
 * into a bounded target speed instead of being added to the current velocity.
 */
public final class SuspensionPhysics
{
    /** Steepest terrain angle, in degrees, a driveable follows unless its physics profile says otherwise. */
    public static final float DEFAULT_TERRAIN_ANGLE = 35F;

    private SuspensionPhysics()
    {}

    public static double dampVerticalVelocity(double velocity, double supportError, float springStrength, double horizontalSpeed)
    {
        return dampVerticalVelocity(velocity, supportError, springStrength, horizontalSpeed, 0D);
    }

    /**
     * As above, compensating for the gravity applied earlier in the same tick.
     *
     * <p>
     * A purely proportional response can only hold a load up by keeping a
     * standing error: the spring has to see the driveable sitting below its
     * supports before it pushes hard enough to cancel the tick's gravity. That
     * parks every vehicle a fraction of a pixel low. Feeding the same gravity
     * forward makes zero support error the equilibrium instead, without
     * changing how the response reacts to real terrain displacement.
     * </p>
     * <p>
     * The holding share stands outside the limits of the response: a fast climber
     * at rest is pulled down several times as hard as a vehicle, and a limit on
     * both together would let it press its wheels into the ground.
     * </p>
     */
    public static double dampVerticalVelocity(double velocity, double supportError, float springStrength, double horizontalSpeed, double appliedGravity)
    {
        if (!Double.isFinite(velocity) || !Double.isFinite(supportError) || !Double.isFinite(horizontalSpeed))
            return 0D;

        double spring = clamp(springStrength, 0D, 1D);
        double response = 0.16D + spring * 0.30D;
        double maximumRise = 0.16D + spring * 0.07D + Math.min(0.12D, Math.max(0D, horizontalSpeed) * 0.25D);
        double damping = 0.62D + spring * 0.18D;
        double gravity = Double.isFinite(appliedGravity) ? Math.max(0D, appliedGravity) : 0D;
        double holdingVelocity = gravity * (1D - damping) / damping;
        double targetVelocity = clamp(supportError * response, -0.18D, maximumRise) + holdingVelocity;
        return velocity + (targetVelocity - velocity) * damping;
    }

    public static float terrainAngle(double heightDifference, double distance)
    {
        if (!Double.isFinite(heightDifference) || !Double.isFinite(distance))
            return 0F;
        return (float) clamp(Math.toDegrees(Math.atan2(heightDifference, Math.max(0.5D, distance))), -DEFAULT_TERRAIN_ANGLE, DEFAULT_TERRAIN_ANGLE);
    }

    /**
     * Finds the rotation which puts two wheel groups on their sampled support
     * heights. Unlike a terrain-only angle, this includes the difference in
     * the wheels' authored Y positions, which makes tail-dragger aircraft rest
     * on both their main gear and tail wheel on level ground.
     */
    public static float supportAngle(double supportHeightDifference, double axisDistance, double mountHeightDifference, boolean invertRotation)
    {
        return supportAngle(supportHeightDifference, axisDistance, mountHeightDifference, invertRotation, DEFAULT_TERRAIN_ANGLE);
    }

    /**
     * As above, for a driveable that follows terrain up to its own steepest angle.
     *
     * @param limit
     *            steepest angle followed, in degrees; anything unusable falls back to {@link #DEFAULT_TERRAIN_ANGLE}
     */
    public static float supportAngle(double supportHeightDifference, double axisDistance, double mountHeightDifference, boolean invertRotation, float limit)
    {
        if (!Double.isFinite(supportHeightDifference) || !Double.isFinite(axisDistance) || !Double.isFinite(mountHeightDifference))
            return 0F;
        double distance = Math.max(0.5D, Math.abs(axisDistance));
        double radius = Math.hypot(distance, mountHeightDifference);
        double supportAngle = Math.asin(clamp(supportHeightDifference / radius, -1D, 1D));
        double mountAngle = Math.atan2(mountHeightDifference, distance);
        double result = Math.toDegrees(supportAngle - mountAngle);
        if (invertRotation)
            result = -result;
        double steepest = Float.isFinite(limit) && limit > 0F ? limit : DEFAULT_TERRAIN_ANGLE;
        return (float) clamp(result, -steepest, steepest);
    }

    public static float smoothTerrainAngle(float current, float target, float springStrength)
    {
        if (!Float.isFinite(current) || !Float.isFinite(target))
            return 0F;
        float spring = (float) clamp(springStrength, 0D, 1D);
        float response = 0.08F + spring * 0.18F;
        float desired = current + (target - current) * response;
        float maximumChange = 2F + spring * 2F;
        return (float) clamp(desired, current - maximumChange, current + maximumChange);
    }

    /**
     * Moves a drawn model's vertical offset toward the one that puts its wheels on their support, with the same
     * over-damped feel as {@link #dampVerticalVelocity}.
     *
     * @param current
     *            current offset, blocks
     * @param supportError
     *            how far the supporting wheel sits below its support at the current offset, blocks
     * @param scale
     *            entity scale, so large models settle as fast as small ones look to
     */
    public static float smoothLift(float current, double supportError, float springStrength, double scale)
    {
        if (!Float.isFinite(current) || !Double.isFinite(supportError))
            return 0F;
        double spring = clamp(springStrength, 0D, 1D);
        double response = 0.25D + spring * 0.35D;
        double maximumChange = (0.12D + spring * 0.08D) * Math.max(0.1D, Double.isFinite(scale) ? scale : 1D);
        return (float) (current + clamp(supportError * response, -maximumChange, maximumChange));
    }

    private static double clamp(double value, double minimum, double maximum)
    {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
