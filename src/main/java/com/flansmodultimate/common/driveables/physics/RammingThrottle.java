package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Ramming of the Labjac fork's {@code needsThrottle} vehicles: the primary weapon is a ram, which strikes only at speed and
 * throws the ship back into reverse. No world access.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RammingThrottle
{
    /** Throttle above which the ram strikes. */
    public static final float MIN_THROTTLE = 0.7F;
    /** Ticks a ram drives the ship back. */
    public static final int REBOUND_TICKS = 20;

    public static boolean canRam(float throttle)
    {
        return throttle > MIN_THROTTLE;
    }

    /** @return the throttle while this many ticks of the rebound are left: full reverse at first, easing off to a crawl */
    public static float reboundThrottle(int ticksLeft)
    {
        return Math.max(-1F, -(ticksLeft * ticksLeft * ticksLeft) * 0.000125F - 0.1F);
    }
}
