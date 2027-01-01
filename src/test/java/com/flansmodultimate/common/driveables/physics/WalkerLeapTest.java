package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class WalkerLeapTest
{
    @ParameterizedTest
    @CsvSource({"3, 0.056", "3, 0.014", "1.2, 0.08", "8, 0.056"})
    void aLeapRisesToItsHeight(double height, double gravity)
    {
        double speed = WalkerLeap.takeOffSpeed(height, gravity);
        double y = 0D;
        for (speed -= gravity; speed > 0D; speed -= gravity)
            y += speed;
        assertEquals(height, y, gravity);
    }

    @Test
    void withoutHeightOrGravityThereIsNoTakeOffSpeed()
    {
        assertEquals(0D, WalkerLeap.takeOffSpeed(0D, 0.05D));
        assertEquals(0D, WalkerLeap.takeOffSpeed(3D, 0D));
        assertEquals(0D, WalkerLeap.takeOffSpeed(Double.NaN, 0.05D));
    }

    @Test
    void itOnlyTakesOffFromTheGround()
    {
        WalkerLeap leap = new WalkerLeap();
        assertFalse(leap.takeOff(true, false));
        assertFalse(leap.takeOff(false, true));
        assertTrue(leap.takeOff(true, true));
        assertTrue(leap.isAirborne());
        assertFalse(leap.takeOff(true, true), "already in the air");
    }

    @Test
    void itLandsOnceItComesDownOnSomething()
    {
        WalkerLeap leap = new WalkerLeap();
        assertFalse(leap.land(0D, true), "it never left");
        leap.takeOff(true, true);
        assertFalse(leap.land(0.5D, true), "still rising past a ledge");
        assertFalse(leap.land(-0.5D, false), "still falling");
        assertTrue(leap.land(-0.2D, true));
        assertFalse(leap.isAirborne());
    }

    @Test
    void theLegsRecoverBeforeTheNextLeap()
    {
        WalkerLeap leap = new WalkerLeap();
        leap.takeOff(true, true);
        leap.land(0D, true);
        for (int tick = 1; tick < WalkerLeap.RECOVERY_TICKS; tick++)
        {
            leap.land(0D, true);
            assertFalse(leap.takeOff(true, true));
        }
        leap.land(0D, true);
        assertTrue(leap.takeOff(true, true));
    }
}
