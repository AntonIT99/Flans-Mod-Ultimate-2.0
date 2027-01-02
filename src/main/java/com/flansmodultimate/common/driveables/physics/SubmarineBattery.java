package com.flansmodultimate.common.driveables.physics;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import net.minecraft.util.Mth;

/**
 * Battery of a diving vehicle that has one ({@code BatterySeconds}): it drives the submerged hull, and the engine charges it
 * on the surface. Charge is counted in seconds at full power. No world access.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SubmarineBattery
{
    /** Throttle whose fuel the engine burns on top of its own while it charges. */
    public static final float CHARGING_THROTTLE = 0.5F;
    private static final float TICKS_PER_SECOND = 20F;
    /** Share of full power the hull uses lying still. */
    private static final float IDLE_LOAD = 0.05F;

    /**
     * @param throttle
     *            share of full throttle, in either direction
     * @return the share of full power it takes. It grows with the square of the throttle, so that creeping goes farther.
     */
    public static float load(float throttle)
    {
        float share = Mth.clamp(Math.abs(throttle), 0F, 1F);
        return IDLE_LOAD + (1F - IDLE_LOAD) * share * share;
    }

    /** @return the charge left after one tick at that throttle */
    public static float drain(float charge, float throttle)
    {
        return Math.max(0F, charge - load(throttle) / TICKS_PER_SECOND);
    }

    /** @return the charge after one tick of charging, which fills an empty battery in {@code chargeSeconds} */
    public static float charge(float charge, float capacity, float chargeSeconds)
    {
        return Mth.clamp(charge + capacity / (Math.max(1F, chargeSeconds) * TICKS_PER_SECOND), 0F, capacity);
    }
}
