package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import net.minecraft.util.RandomSource;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac fork's G-meter, overload penalties and overspeed shudder. */
class AircraftOverloadTest
{
    @Test
    void theGMeterRisesWithTurnRateAndAirspeed()
    {
        assertEquals(1F, AircraftOverload.gLoad(150F, 0F, 0F, 0F, 300F, false), "straight flight is one g");
        // 0.9 * 4 degrees of pitch / 5 = 0.72; 150 m/s * 1.1 * 0.72 / 18 + 1 = 7.6
        assertEquals(7.6F, AircraftOverload.gLoad(150F, 0F, 4F, 0F, 300F, false), 1.0E-4F);
        assertEquals(1F + 6.6F * 0.75F, AircraftOverload.gLoad(150F, 0F, 4F, 0F, 300F, true), 1.0E-4F, "flaps make it less sensitive");
        assertEquals(1F + 6.6F * 0.5F, AircraftOverload.gLoad(150F, 0F, 4F, 0F, 1500F, false), 1.0E-4F, "and so does a fast jet");
        assertEquals(1F, AircraftOverload.gLoad(0F, 3F, 3F, 3F, 300F, false));
    }

    @Test
    void fastJetsTakeMoreGBeforeOverload()
    {
        assertEquals(6F, AircraftOverload.defaultMaxG(0F));
        assertEquals(6F, AircraftOverload.defaultMaxG(700F));
        assertEquals(7.5F, AircraftOverload.defaultMaxG(900F));
        assertEquals(9F, AircraftOverload.defaultMaxG(1500F));
        assertEquals(1000F, AircraftOverload.mph(1609.344F), 1.0E-3F);
        assertEquals(0F, AircraftOverload.mph(Float.NaN));
    }

    @Test
    void overloadCostsAuthorityThenTheAirframe()
    {
        assertEquals(1F, AircraftOverload.controlAuthority(4F, 6F));
        assertEquals(0.99F, AircraftOverload.controlAuthority(5F, 6F), 1.0E-6F);
        assertEquals(0.99F * 0.98F * 0.9F * 0.8F, AircraftOverload.controlAuthority(8F, 6F), 1.0E-6F);
        assertEquals(0F, AircraftOverload.overstressDamage(7.4F, 6F, 100F), "no damage below 1.25 times the limit");
        assertEquals(1F + 2F * 0.003F * 100F, AircraftOverload.overstressDamage(8F, 6F, 100F), 1.0E-5F);
        assertTrue(AircraftOverload.overloaded(6.5F, 6F));
        assertFalse(AircraftOverload.overstressed(6.5F, 6F));
        assertTrue(AircraftOverload.overstressed(7.5F, 6F));
    }

    @Test
    void onlyAnAirframePastItsLimitShudders()
    {
        assertEquals(0F, AircraftOverload.shudderDegrees(1.0D, 1.0D, RandomSource.create(1L)));
        float jolt = AircraftOverload.shudderDegrees(1.1D, 1.0D, RandomSource.create(1L));
        assertTrue(Math.abs(jolt) <= 0.5F + 1.0E-6F, "a tenth over shudders by up to half a degree");
        assertEquals(jolt, AircraftOverload.shudderDegrees(1.1D, 1.0D, RandomSource.create(1L)), "the same seed shudders alike on server and client");
    }
}
