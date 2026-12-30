package com.flansmodultimate.common.driveables.physics;

import com.flansmodultimate.api.driveables.FlightEnvironment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class ClimbBoostTest
{
    private static final FlightEnvironment ATMOSPHERE = FlightEnvironment.atmosphere(18D, 3000D, 0.5D, 1D);

    @ParameterizedTest
    @CsvSource({"64, 0", "1500, 0", "2250, 0.5", "3000, 1", "3500, 1"})
    void itBeginsHalfWayUp(double y, double share)
    {
        assertEquals(share, ClimbBoost.heightShare(ATMOSPHERE, y), 1.0E-9D);
        assertEquals(0D, ClimbBoost.heightShare(FlightEnvironment.DEFAULT, y));
    }

    @ParameterizedTest
    @CsvSource({"-90, 0", "0, 0", "10, 0", "20, 0.5", "30, 1", "90, 1"})
    void theNoseHasToPointUp(double angle, double share)
    {
        assertEquals(share, ClimbBoost.noseShare(Math.sin(Math.toRadians(angle))), 1.0E-6D);
    }

    @Test
    void itGrowsSlowlyToTheSpeedInSpace()
    {
        double added = 0D;
        for (int tick = 0; tick < 20; tick++)
            added = ClimbBoost.next(added, 25D, 5D, 1D);
        assertEquals(3D, added, 1.0E-9D);
        for (int tick = 0; tick < 200; tick++)
            added = ClimbBoost.next(added, 25D, 5D, 1D);
        assertEquals(25D, 5D + added, 1.0E-9D);
    }

    @Test
    void itEndsWhenTheThrottleCloses()
    {
        double added = 10D;
        for (int tick = 0; tick < 34; tick++)
            added = ClimbBoost.next(added, 0D, 5D, 1D);
        assertEquals(0D, added);
    }

    @Test
    void noShipClimbsFasterThanTheModAllows()
    {
        double added = 0D;
        for (int tick = 0; tick < 1000; tick++)
            added = ClimbBoost.next(added, 90D, 10D, 1D);
        assertEquals(32D, 10D + added, 1.0E-9D);
        assertEquals(0D, ClimbBoost.next(0D, 25D, 30D, 1D));
    }
}
