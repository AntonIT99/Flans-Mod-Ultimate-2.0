package com.flansmodultimate.common.entity;

import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The Labjac fork's aircraft ramming. */
class PlaneRammingTest
{
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void ramDamageGrowsWithEnergyAndHitsShipsHarder()
    {
        // A ten tonne fighter at 100 m/s: 100^2 * 0.05 * 10 = 5000, over 200 is 25 against a tank.
        assertEquals(25F, Plane.ramDamage(100D, 10000F, false, 0F), 1.0E-3F);
        // 100^2 * 0.5 * 10 = 50000, over 40 is 1250 against a ship.
        assertEquals(1250F, Plane.ramDamage(100D, 10000F, true, 0F), 1.0E-3F);
        assertEquals(4F * 25F, Plane.ramDamage(200D, 10000F, false, 0F), 1.0E-3F, "speed counts squared");
        assertEquals(31999F, Plane.ramDamage(5000D, 100000F, true, 0F), "capped as in the fork");
        assertEquals(0F, Plane.ramDamage(100D, 0F, false, 0F));
        assertEquals(0F, Plane.ramDamage(Double.NaN, 10000F, false, 0F));
    }

    @Test
    void aSuicideAircraftAddsItsBonusBelowTheCap()
    {
        assertEquals(10025F, Plane.ramDamage(100D, 10000F, false, 10000F), 1.0E-2F);
        assertEquals(11250F, Plane.ramDamage(100D, 10000F, true, 10000F), 1.0E-2F);
        assertEquals(31999F, Plane.ramDamage(100D, 10000F, true, 40000F));
        assertEquals(0F, Plane.ramDamage(100D, 0F, false, 10000F));
    }
}
