package com.flansmodultimate.common.guns;

import java.util.Arrays;

/**
 * Keeps each gun of one trigger at its own rate of fire, such as the machine guns and the slower cannon of a fighter. Every gun
 * has a cooldown that follows the rule of {@link ShotCooldown}; the trigger waits for the gun that is ready first.
 */
public final class GunCadence
{
    private float[] cooldowns = new float[0];
    /** The guns that fired since the last {@link #untilNext()}, whose cooldown counts even when it has run down already. */
    private boolean[] fired = new boolean[0];

    public void tick()
    {
        for (int gun = 0; gun < cooldowns.length; gun++)
            cooldowns[gun] = ShotCooldown.tick(cooldowns[gun]);
    }

    public boolean isReady(int gun)
    {
        return gun >= cooldowns.length || ShotCooldown.isReady(cooldowns[gun]);
    }

    /** Charges one shot of a gun with its own delay, in ticks. */
    public void charge(int gun, float delay)
    {
        if (gun >= cooldowns.length)
        {
            cooldowns = Arrays.copyOf(cooldowns, gun + 1);
            fired = Arrays.copyOf(fired, gun + 1);
        }
        cooldowns[gun] = ShotCooldown.charge(cooldowns[gun], delay);
        fired[gun] = true;
    }

    /**
     * Ends a volley.
     *
     * @return the ticks until the next gun that has been firing is ready, 0 or less for at once. An empty gun holds nobody up
     */
    public float untilNext()
    {
        float next = Float.MAX_VALUE;
        for (int gun = 0; gun < cooldowns.length; gun++)
        {
            if (fired[gun] || cooldowns[gun] > 0F)
                next = Math.min(next, cooldowns[gun]);
            fired[gun] = false;
        }
        return next == Float.MAX_VALUE ? 0F : next;
    }
}
