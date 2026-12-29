package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AirshipAndRamTest
{
    @Test
    void anIntactAirshipFloatsClimbsAndSinksWithItsDriver()
    {
        assertEquals(0D, AirshipLift.verticalVelocity(0F, 1F, 0.8F, 0.7F, true, true));
        assertEquals(0.35D, AirshipLift.verticalVelocity(1F, 1F, 0.8F, 0.7F, true, true), 1.0E-6D);
        assertEquals(-0.4D, AirshipLift.verticalVelocity(-1F, 1F, 0.8F, 0.7F, true, true), 1.0E-6D);
    }

    @Test
    void theCeilingOnlyStopsTheClimbAndAnAbandonedShipStays()
    {
        assertEquals(0D, AirshipLift.verticalVelocity(1F, 1F, 0.8F, 0.7F, true, false));
        assertTrue(AirshipLift.verticalVelocity(-1F, 1F, 0.8F, 0.7F, true, false) < 0D);
        assertEquals(0D, AirshipLift.verticalVelocity(1F, 1F, 0.8F, 0.7F, false, true));
    }

    @Test
    void aLeakingGasBagLosesLift()
    {
        assertEquals(-0.25D, AirshipLift.verticalVelocity(0F, 0.5F, 0.8F, 0.7F, false, true), 1.0E-6D, "it sinks on its own");
        assertEquals(0D, AirshipLift.verticalVelocity(1F, 0.5F, 0.8F, 0.7F, true, true), 1.0E-6D);
        assertTrue(AirshipLift.verticalVelocity(1F, 0.2F, 0.8F, 0.7F, true, true) < 0D);
        assertEquals(-0.8D, AirshipLift.verticalVelocity(-1F, 0F, 0.8F, 0.7F, true, true), 1.0E-6D);
    }

    @Test
    void aRamNeedsSpeedAndThrowsTheShipBack()
    {
        assertFalse(RammingThrottle.canRam(0.7F));
        assertTrue(RammingThrottle.canRam(0.75F));
        assertEquals(-1F, RammingThrottle.reboundThrottle(RammingThrottle.REBOUND_TICKS));
        assertEquals(-0.225F, RammingThrottle.reboundThrottle(10), 1.0E-6F);
        assertEquals(-0.1F, RammingThrottle.reboundThrottle(1), 1.0E-3F);
    }
}
