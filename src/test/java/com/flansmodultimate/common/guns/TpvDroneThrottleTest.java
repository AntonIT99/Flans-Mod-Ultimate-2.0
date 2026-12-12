package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class TpvDroneThrottleTest
{
    private static final Vec3 CRUISE = new Vec3(0D, 0D, 0.3D);
    private static final double EPSILON = 1.0E-6D;

    @Test
    void aPositiveSignalSpeedsTheDroneUp()
    {
        TpvDroneThrottle.Result result = TpvDroneThrottle.apply(CRUISE, 1.5F, 10D);
        assertEquals(0.33D, result.velocity().z, EPSILON, "a fifteenth of the signal more a tick");
        assertFalse(result.braking());
        assertEquals(1F, result.penalty());
    }

    @Test
    void aNegativeSignalBrakesItTowardAHover()
    {
        TpvDroneThrottle.Result result = TpvDroneThrottle.apply(new Vec3(0.3D, 0.1D, 0D), -1F, 10D);
        assertTrue(result.braking());
        assertEquals(0.24D, result.velocity().x, EPSILON);
        assertEquals(0.09D, result.velocity().y, EPSILON);
        assertFalse(TpvDroneThrottle.apply(CRUISE, -0.1F, 10D).braking(), "a fifth of a tap does not brake");
    }

    @Test
    void anOverspeedingDroneIsSlowedTheHarderTheFurtherOver()
    {
        assertEquals(0.9F, TpvDroneThrottle.apply(CRUISE, 0F, 0.2D).penalty());
        assertEquals(0.27D, TpvDroneThrottle.apply(CRUISE, 0F, 0.2D).velocity().z, EPSILON);
        assertEquals(0.7F, TpvDroneThrottle.apply(CRUISE, 0F, 0.1D).penalty());
        assertEquals(1F, TpvDroneThrottle.apply(CRUISE, 0F, -1D).penalty(), "no top speed before the third tick");
    }
}
