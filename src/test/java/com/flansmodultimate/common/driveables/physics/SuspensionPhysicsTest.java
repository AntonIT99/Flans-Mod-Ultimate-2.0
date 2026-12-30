package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuspensionPhysicsTest
{
    private static final double EPSILON = 1.0E-6D;

    @Test
    void boundsStepResponseInsteadOfLaunchingVehicle()
    {
        double velocity = SuspensionPhysics.dampVerticalVelocity(-0.04D, 1D, 0.5F, 0.4D);

        assertTrue(velocity > 0D);
        assertTrue(velocity < 0.3D);
    }

    @Test
    void dampsStoredUpwardVelocityAtRest()
    {
        double velocity = SuspensionPhysics.dampVerticalVelocity(0.3D, 0D, 0.5F, 0D);

        assertTrue(velocity >= 0D);
        assertTrue(velocity < 0.1D);
    }

    @Test
    void limitsTerrainAngleAndPerTickRotation()
    {
        float target = SuspensionPhysics.terrainAngle(10D, 0.5D);
        float firstTick = SuspensionPhysics.smoothTerrainAngle(0F, target, 0.5F);

        assertEquals(35F, target, EPSILON);
        assertTrue(firstTick > 0F);
        assertTrue(firstTick <= 3F);
    }

    @Test
    void tailDraggerPitchIncludesWheelMountHeights()
    {
        float pitch = SuspensionPhysics.supportAngle(0D, 3D, -0.3125D, true);

        assertEquals(-5.946863F, pitch, 1.0E-5D);
        double radians = Math.toRadians(pitch);
        double frontHeight = -0.125D * Math.sin(radians) - 0.8125D * Math.cos(radians);
        double tailHeight = -(-2.875D) * Math.sin(radians) - 0.5D * Math.cos(radians);
        assertEquals(frontHeight, tailHeight, EPSILON);
    }

    @Test
    void equalHeightVehicleWheelsFollowTerrainSlope()
    {
        float pitch = SuspensionPhysics.supportAngle(0.5D, 3D, 0D, false);

        assertTrue(pitch > 0F);
        assertEquals((float) Math.toDegrees(Math.asin(0.5D / 3D)), pitch, 1.0E-5D);
    }

    @Test
    void rejectsInvalidNumbersAtPhysicsBoundary()
    {
        assertEquals(0D, SuspensionPhysics.dampVerticalVelocity(Double.NaN, 1D, 0.5F, 1D), EPSILON);
        assertEquals(0F, SuspensionPhysics.terrainAngle(Double.POSITIVE_INFINITY, 1D), EPSILON);
        assertEquals(0F, SuspensionPhysics.supportAngle(0D, Double.NaN, 0D, false), EPSILON);
    }

    /** Settles a resting driveable and returns how far its wheel ends up from its supports. */
    private static double settledSupportOffset(double gravity, boolean compensate)
    {
        return settledSupportOffset(gravity, compensate, 0.5F, 0.5D);
    }

    private static double settledSupportOffset(double gravity, boolean compensate, float spring, double start)
    {
        double height = start;
        double velocity = 0D;
        for (int tick = 0; tick < 4000; tick++)
        {
            velocity = SuspensionPhysics.dampVerticalVelocity(velocity - gravity, -height, spring, 0D, compensate ? gravity : 0D);
            height += velocity;
        }
        return height;
    }

    @Test
    void proportionalResponseAloneParksTheDriveableBelowItsSupports()
    {
        // 0.175 Gravity, the stock vehicle value, becomes 0.014 per tick.
        double offset = settledSupportOffset(0.014D, false);

        assertTrue(offset < -0.018D, "expected a standing error, got " + offset);
        assertTrue(offset > -0.019D, "expected a standing error, got " + offset);
    }

    @Test
    void gravityCompensationSettlesExactlyOnTheSupports()
    {
        assertEquals(0D, settledSupportOffset(0.014D, true), 1.0E-9D);
        assertEquals(0D, settledSupportOffset(0.08D, true), 1.0E-9D);
    }

    @Test
    void weakSpringsHoldAHeavilyPulledAircraftOnTheGround()
    {
        // A VTOL ship that climbs 100 m/s drops this much per tick at rest, whether it lands or was already pressed in.
        assertEquals(0D, settledSupportOffset(0.4545D, true, 0.125F, 0.5D), 1.0E-9D);
        assertEquals(0D, settledSupportOffset(0.4545D, true, 0.125F, -1.4D), 1.0E-9D);
    }

    @Test
    void heldWeightDoesNotSpeedUpTheRiseOutOfTheGround()
    {
        double light = SuspensionPhysics.dampVerticalVelocity(0D, 1D, 0.125F, 0D, 0D);
        double heavy = SuspensionPhysics.dampVerticalVelocity(-0.4545D, 1D, 0.125F, 0D, 0.4545D);

        assertEquals(light, heavy, EPSILON);
    }

    @Test
    void gravityCompensationStillRejectsInvalidNumbers()
    {
        assertEquals(0D, SuspensionPhysics.dampVerticalVelocity(Double.NaN, 1D, 0.5F, 1D, 0.014D), EPSILON);
        assertEquals(SuspensionPhysics.dampVerticalVelocity(0D, 1D, 0.5F, 1D, 0D), SuspensionPhysics.dampVerticalVelocity(0D, 1D, 0.5F, 1D, Double.NaN), EPSILON);
    }
}
