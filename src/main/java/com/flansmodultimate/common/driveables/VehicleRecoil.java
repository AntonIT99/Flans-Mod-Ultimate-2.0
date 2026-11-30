package com.flansmodultimate.common.driveables;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The Labjac fork's hull recoil ({@code primaryRecoilStrength}) and aircraft gun recoil ({@code projectileMass}). A vehicle
 * that fires its main gun rocks back away from it and settles; an aircraft firing its cannon loses a little speed.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VehicleRecoil
{
    /** Ticks after a shot past which the hull has settled for good. */
    public static final int SETTLED_TICKS = 60;
    /** How fast the rock builds up, per tick, as in the fork. */
    private static final double RISE = 0.5D;
    /** How much of the rock is left each tick, as in the fork. */
    private static final double DECAY = 0.9D;

    /**
     * @param strength
     *            the type's {@code primaryRecoilStrength}, the height the rock would reach without decay, in degrees
     * @param ticksSinceShot
     *            ticks since the main gun fired, partial ticks included
     * @return how far the hull tips away from the gun, in degrees: it rises fast and dies away over a few seconds
     */
    public static float hullRockDegrees(float strength, float ticksSinceShot)
    {
        if (!(strength > 0F) || !(ticksSinceShot > 0F) || ticksSinceShot > SETTLED_TICKS)
            return 0F;
        return (float) (strength * (1D - Math.exp(-RISE * ticksSinceShot)) * Math.pow(DECAY, ticksSinceShot));
    }

    /**
     * @param projectileMass
     *            the aircraft's {@code projectileMass}, in kilograms per round
     * @param muzzleVelocity
     *            the aircraft's {@code muzzleVelocity}, in metres per second
     * @param aircraftMass
     *            the aircraft's mass, in kilograms
     * @return the speed the aircraft loses to one shot, in metres per second: the round's momentum over the aircraft's mass
     */
    public static double gunRecoilSpeedLoss(float projectileMass, float muzzleVelocity, float aircraftMass)
    {
        if (!(projectileMass > 0F) || !(muzzleVelocity > 0F) || !(aircraftMass > 0F))
            return 0D;
        return (double) projectileMass * muzzleVelocity / aircraftMass;
    }
}
