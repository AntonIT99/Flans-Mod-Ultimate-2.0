package com.flansmodultimate.compat.adastra;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class PlanetGravityTest
{
    @Test
    void onlyTheGravityOfAPlanetDiffersFromEarth()
    {
        float moon = 1.622F / 9.807F;
        FlightEnvironment flight = PlanetGravity.environment(moon);
        assertNotNull(flight);
        assertEquals(moon, flight.gravityFactor(), 1.0E-6D);
        assertEquals(FlightEnvironment.DEFAULT.dragFactor(), flight.dragFactor());
        assertTrue(flight.air(), "wings carry on the Moon too");
        assertTrue(Double.isNaN(flight.zeroHeight()));
        assertEquals(FlightEnvironment.DEFAULT.climbStrength(), flight.climbStrength());
    }

    @ParameterizedTest
    @ValueSource(floats = {1F, 0F, -1F, Float.NaN, Float.POSITIVE_INFINITY})
    void isAsOnEarthWithoutAUsefulValue(float gravity)
    {
        assertNull(PlanetGravity.environment(gravity));
    }
}
