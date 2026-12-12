package com.flansmodultimate.common.guns;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.world.phys.Vec3;

/**
 * The Labjac fork's TPV drone throttle: a positive missile up and down signal speeds the drone up, a negative one past a fifth of a tap
 * brakes it toward a hover, and a drone over its top speed is slowed hard, the harder the further over it is.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TpvDroneThrottle
{
    /** The signal under which the drone brakes. */
    static final float BRAKE_SIGNAL = -0.2F;
    /** A signal of this much doubles the speed's growth to a fifteenth a tick. */
    static final float ACCELERATION_DIVISOR = 15F;
    static final double BRAKE_HORIZONTAL = 0.8D;
    static final double BRAKE_VERTICAL = 0.9D;
    static final float OVERSPEED_PENALTY = 0.9F;
    static final float FAR_OVERSPEED_PENALTY = 0.7F;
    static final double FAR_OVERSPEED = 1.8D;

    /**
     * @param velocity
     *            the drone's velocity after this tick
     * @param braking
     *            whether it brakes, which slows its turns
     * @param penalty
     *            what it was slowed by for flying over its top speed, 1 if it was not
     */
    public record Result(Vec3 velocity, boolean braking, float penalty)
    {}

    /** @param maxSpeed the top speed in blocks per tick, or not above zero before it is known */
    public static Result apply(Vec3 velocity, float pitchSignal, double maxSpeed)
    {
        Vec3 result = velocity;
        if (pitchSignal > 0F)
            result = result.scale(1D + pitchSignal / ACCELERATION_DIVISOR);
        boolean braking = pitchSignal < BRAKE_SIGNAL;
        if (braking)
            result = result.multiply(BRAKE_HORIZONTAL, BRAKE_VERTICAL, BRAKE_HORIZONTAL);
        float penalty = 1F;
        double speed = result.length();
        if (maxSpeed > 0D && speed > maxSpeed)
        {
            penalty = speed > FAR_OVERSPEED * maxSpeed ? FAR_OVERSPEED_PENALTY : OVERSPEED_PENALTY;
            result = result.scale(penalty);
        }
        return new Result(result, braking, penalty);
    }
}
