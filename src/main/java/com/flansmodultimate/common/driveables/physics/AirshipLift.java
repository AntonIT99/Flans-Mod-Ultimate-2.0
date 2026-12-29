package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

/**
 * Lift of the Labjac fork's airships ({@code airship}). No world access.
 *
 * <p>
 * The driver moves the same rate from -1 (down) to 1 (up) as a submarine's, see {@link SubmarineDiving#stepRate}. Around zero
 * the ship floats at its height. Gas lost from a shot gas bag slows the climb, turns it into a descent below half, and lets
 * the ship sink on its own.
 * </p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AirshipLift
{
    /** Rates smaller than this leave the ship floating. */
    public static final float FLOATING_RATE = 0.1F;
    /** Highest altitude an airship climbs to without an authored {@code maxAltitude}. */
    public static final float DEFAULT_MAX_ALTITUDE = 269F;

    /**
     * @param rate         the driver's rate, from -1 (down) to 1 (up)
     * @param gas          the gas bag's health share, 1 for a ship without one
     * @param diveSpeed    the authored {@code DiveSpeed}
     * @param surfaceSpeed the authored {@code SurfaceSpeed}
     * @param driven       whether a player is at the controls; a leftover rate moves nothing without one
     * @param belowCeiling whether the ship is below its highest altitude
     * @return the vertical velocity in blocks per tick
     */
    public static double verticalVelocity(float rate, float gas, float diveSpeed, float surfaceSpeed, boolean driven, boolean belowCeiling)
    {
        float share = Mth.clamp(gas, 0F, 1F);
        if (Math.abs(rate) <= FLOATING_RATE)
            return 0.5D * (share - 1F);
        if (!driven)
            return 0D;
        if (rate < 0F)
            return 0.5D * rate * diveSpeed * (2F - share);
        return belowCeiling ? 0.5D * rate * surfaceSpeed * (2F * share - 1F) : 0D;
    }
}
