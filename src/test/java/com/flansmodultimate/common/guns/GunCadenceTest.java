package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GunCadenceTest
{
    private static final int SECONDS = 60;

    @Test
    void everyGunKeepsItsOwnRateUnderOneTrigger()
    {
        float[] roundsPerMinute = {700F, 1200F, 1500F};
        int[] shots = fire(roundsPerMinute, new int[]{9999, 9999, 9999});
        for (int gun = 0; gun < shots.length; gun++)
            assertEquals(roundsPerMinute[gun], shots[gun], 1F, "rounds in a minute, but for the rounding of the delays");
    }

    @Test
    void anEmptyGunDoesNotSlowTheOthers()
    {
        int[] shots = fire(new float[]{700F, 1200F}, new int[]{9999, 10});
        assertEquals(700, shots[0], 1);
        assertEquals(10, shots[1]);
    }

    /** Pulls the trigger for a minute the way a weapon bank does, which waits out the shortest delay. */
    private static int[] fire(float[] roundsPerMinute, int[] belts)
    {
        GunCadence cadence = new GunCadence();
        int[] shots = new int[roundsPerMinute.length];
        float bank = 0F;
        for (int tick = 0; tick < SECONDS * 20; tick++)
        {
            bank = ShotCooldown.tick(bank);
            cadence.tick();
            boolean fired = true;
            while (fired && ShotCooldown.isReady(bank))
            {
                fired = false;
                for (int gun = 0; gun < shots.length; gun++)
                {
                    if (shots[gun] >= belts[gun] || !cadence.isReady(gun))
                        continue;
                    shots[gun]++;
                    cadence.charge(gun, 1200F / roundsPerMinute[gun]);
                    fired = true;
                }
                if (fired)
                    bank = cadence.untilNext();
            }
        }
        return shots;
    }
}
