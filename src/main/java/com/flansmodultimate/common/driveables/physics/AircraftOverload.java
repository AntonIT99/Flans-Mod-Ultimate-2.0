package com.flansmodultimate.common.driveables.physics;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * The Labjac fork's aircraft limits: a G-meter worked out from how hard the airframe is being turned at its airspeed, with
 * control authority fading past three quarters of the aircraft's {@code maxG} and the airframe overstressed past a quarter
 * above it; and an airframe that shudders once it is driven past the speed it may never exceed. The G-meter is the fork's
 * own gameplay measure, not a physical load factor: game turn rates are far quicker than real ones, which a physical load
 * would turn into a constant overload.
 */
public final class AircraftOverload
{
    /** Kilometres per hour per mile per hour. */
    public static final float KMH_PER_MPH = 1.609344F;
    /** The load the fork lets any aircraft pull without its own {@code maxG}, and its raised limits for fast jets. */
    static final float DEFAULT_MAX_G = 6F;
    static final float FAST_MAX_G = 7.5F;
    static final float VERY_FAST_MAX_G = 9F;
    /** Past this share of {@code maxG} the airframe takes damage every tick. */
    public static final float OVERSTRESS_SHARE = 1.25F;
    /** Landing flaps make the G-meter less sensitive, as in the fork. */
    private static final float FLAPS_SENSITIVITY = 0.75F;

    private AircraftOverload()
    {}

    /** @return the fork's {@code maxG} for an aircraft of this top speed that authors none */
    public static float defaultMaxG(float topSpeedMph)
    {
        if (topSpeedMph > 1000F)
            return VERY_FAST_MAX_G;
        return topSpeedMph > 800F ? FAST_MAX_G : DEFAULT_MAX_G;
    }

    /** @return the fork's damping of the G-meter for fast aircraft, which pull through turns more easily */
    static float fastAircraftSensitivity(float topSpeedMph)
    {
        if (topSpeedMph > 1200F)
            return 0.5F;
        if (topSpeedMph > 1000F)
            return 0.6F;
        if (topSpeedMph > 800F)
            return 0.7F;
        if (topSpeedMph > 600F)
            return 0.8F;
        return topSpeedMph > 400F ? 0.9F : 1F;
    }

    /**
     * @param airspeedMs                  the airframe's speed, metres per second
     * @param yawDegrees                  the yaw it turned this tick, as are the pitch and roll
     * @param topSpeedMph                 its top speed, or 0 when unknown
     * @param flapsDeployed               whether the landing flaps are out
     * @return the G-meter reading: 1 in straight flight, rising with turn rate and airspeed
     */
    public static float gLoad(float airspeedMs, float yawDegrees, float pitchDegrees, float rollDegrees, float topSpeedMph, boolean flapsDeployed)
    {
        if (!Float.isFinite(airspeedMs) || airspeedMs <= 0F)
            return 1F;
        float turnRate = (0.35F * Math.abs(yawDegrees) + 0.4F * Math.abs(rollDegrees) + 0.9F * Math.abs(pitchDegrees)) / 5F;
        float load = (flapsDeployed ? FLAPS_SENSITIVITY : 1F) * fastAircraftSensitivity(topSpeedMph) * airspeedMs * 1.1F * turnRate / 18F + 1F;
        return Float.isFinite(load) ? clampLoad(load) : 1F;
    }

    /** @return the share of its control authority the pilot keeps at this load: down to about seven tenths when overstressed */
    @SuppressWarnings("java:S1940") // the negated comparisons also reject NaN
    public static float controlAuthority(float gLoad, float maxG)
    {
        if (!(maxG > 0F) || !Float.isFinite(gLoad))
            return 1F;
        float authority = 1F;
        if (gLoad > maxG * 0.75F)
            authority *= 0.99F;
        if (gLoad > maxG)
            authority *= 0.98F;
        if (gLoad > maxG * 1.1F)
            authority *= 0.9F;
        if (gLoad > maxG * OVERSTRESS_SHARE)
            authority *= 0.8F;
        return authority;
    }

    /** @return the damage an overstressed airframe of this health takes this tick, or 0 within its limits */
    @SuppressWarnings("java:S1940") // the negated comparisons also reject NaN
    public static float overstressDamage(float gLoad, float maxG, float partMaxHealth)
    {
        if (!(maxG > 0F) || !(gLoad > maxG * OVERSTRESS_SHARE))
            return 0F;
        return 1F + (gLoad - maxG) * 0.003F * Math.max(0F, partMaxHealth);
    }

    /**
     * @param speed      the airframe's speed, in any unit
     * @param neverExceed the speed it may never exceed, in the same unit
     * @return how far to jolt each axis this tick, degrees, growing with the excess; 0 below the limit
     */
    @SuppressWarnings("java:S1940") // the negated comparisons also reject NaN
    public static float shudderDegrees(double speed, double neverExceed, RandomSource random)
    {
        if (!(neverExceed > 0D) || !(speed > neverExceed))
            return 0F;
        float excess = (float) Math.min(20D * (speed / neverExceed - 1D), 20D);
        return excess * (random.nextFloat() - 0.5F) / 4F;
    }

    /** @return whether the G-meter shows an overload, and whether it is the extreme kind that overstresses the airframe */
    public static boolean overloaded(float gLoad, float maxG)
    {
        return maxG > 0F && gLoad > maxG;
    }

    public static boolean overstressed(float gLoad, float maxG)
    {
        return maxG > 0F && gLoad >= maxG * OVERSTRESS_SHARE;
    }

    /** @return a top speed in miles per hour from kilometres per hour, or 0 for an unknown one */
    public static float mph(float kmh)
    {
        return Float.isFinite(kmh) && kmh > 0F ? kmh / KMH_PER_MPH : 0F;
    }

    /** Clamps a reading for display and storage. */
    static float clampLoad(float gLoad)
    {
        return Mth.clamp(gLoad, 1F, 99F);
    }
}
