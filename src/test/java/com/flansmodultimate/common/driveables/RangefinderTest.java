package com.flansmodultimate.common.driveables;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RangefinderTest
{
    private static final Vec3 LOOK = new Vec3(0D, 0D, 1D);

    @Test
    void gunsConvergeOnTheNearerOfGroundAndTarget()
    {
        assertEquals(200D, Rangefinder.range(300D, 200D, 512D));
        assertEquals(150D, Rangefinder.range(150D, 200D, 512D));
    }

    @Test
    void anEmptySkyAndAWallInFrontOfTheBridgeKeepTheRangeWithinItsLimits()
    {
        assertEquals(512D, Rangefinder.range(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 512D));
        assertEquals(Rangefinder.MIN_RANGE, Rangefinder.range(3D, Double.POSITIVE_INFINITY, 512D));
    }

    @Test
    void aLedTargetStillGivesTheRange()
    {
        // 100 blocks away, 10 beside the look, which is about six degrees.
        assertTrue(Rangefinder.alignment(new Vec3(10D, 0D, 100D), LOOK, 512D) > 0.9D);
        assertEquals(-1D, Rangefinder.alignment(new Vec3(30D, 0D, 100D), LOOK, 512D));
        assertEquals(-1D, Rangefinder.alignment(new Vec3(0D, 0D, -100D), LOOK, 512D));
        assertEquals(-1D, Rangefinder.alignment(new Vec3(0D, 0D, 600D), LOOK, 512D));
    }

    @Test
    void theTargetClosestToTheLookWins()
    {
        assertTrue(Rangefinder.alignment(new Vec3(1D, 0D, 300D), LOOK, 512D) > Rangefinder.alignment(new Vec3(5D, 0D, 50D), LOOK, 512D));
    }
}
