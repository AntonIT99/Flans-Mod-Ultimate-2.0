package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CarrierOperationsTest
{
    @Test
    void arrestStopsALandingWithinTheRunOutOfItsDeceleration()
    {
        // 55 m/s over the deck at 3 g stops in about 51 m.
        double speed = 55D / 20D;
        double run = 0D;
        int ticks = 0;
        while (speed > 0D && ticks++ < 200)
        {
            speed = CarrierOperations.arrestedSpeed(speed, 29.4D);
            run += speed;
        }
        assertEquals(0D, speed);
        assertEquals(51.4D, run, 3D);
        assertEquals(1D, CarrierOperations.arrestedSpeed(1D, -5D));
    }

    @Test
    void catapultReachesLaunchSpeedWithinItsStrokeAndThenOnlyHoldsIt()
    {
        double takeoff = 2D;
        double speed = 0D;
        for (int tick = 0; tick < CarrierOperations.CATAPULT_TICKS; tick++)
            speed += CarrierOperations.catapultStep(speed, takeoff, 1.2D);
        assertEquals(2.4D, speed, 1e-9);
        assertEquals(0D, CarrierOperations.catapultStep(3D, takeoff, 1.2D));
    }

    @Test
    void typesWithoutATakeoffSpeedStillLaunch()
    {
        assertTrue(CarrierOperations.catapultStep(0D, 0D, 1.2D) > 0D);
        assertTrue(CarrierOperations.catapultStep(0D, Double.NaN, 1.2D) > 0D);
    }
}
