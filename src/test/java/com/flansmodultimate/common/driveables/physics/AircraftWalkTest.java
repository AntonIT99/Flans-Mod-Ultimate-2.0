package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** How an aircraft gets along on its legs. */
class AircraftWalkTest
{
    private static final double TOP = 0.2D;
    private static final Vec3 NORTH = new Vec3(0D, 0D, -1D);

    @Test
    void itWalksAtItsSpeedAndBackwardsAtHalfOfIt()
    {
        assertEquals(TOP, after(0D, 1, 40), 1.0E-9D);
        assertEquals(-TOP / 2D, after(0D, -1, 40), 1.0E-9D);
        assertEquals(0D, after(TOP, 0, 40), 1.0E-9D);
        assertTrue(after(0D, 1, 5) < TOP, "not at once");
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1})
    void oneThatComesInTooFastIsOnlyEverBraked(int direction)
    {
        double speed = 3D;
        for (int tick = 0; tick < 600; tick++)
        {
            double next = AircraftWalk.pace(speed, direction, TOP);
            assertTrue(next <= speed || speed <= TOP, "tick " + tick);
            speed = next;
        }
        assertTrue(Math.abs(speed) <= TOP + 1.0E-9D);
    }

    @Test
    void oneThatCannotWalkStandsStill()
    {
        assertEquals(0D, AircraftWalk.pace(0.1D, 1, 0D));
        assertEquals(0D, AircraftWalk.pace(Double.NaN, 1, TOP));
    }

    @Test
    void itStopsSlidingSidewaysAndKeepsFalling()
    {
        Vec3 velocity = new Vec3(0.3D, -0.4D, 0D);
        for (int tick = 0; tick < 100; tick++)
            velocity = AircraftWalk.velocity(velocity, NORTH, 1, TOP);
        assertEquals(0D, velocity.x, 1.0E-6D);
        assertEquals(-0.4D, velocity.y);
        assertEquals(-TOP, velocity.z, 1.0E-9D);
    }

    @Test
    void bothSidesStepAlikeStraightAheadAndAgainstEachOtherInATurnOnTheSpot()
    {
        Vec3 side = new Vec3(1D, 0D, 0D);
        assertEquals(0.2D, AircraftWalk.step(NORTH.scale(0.2D), NORTH, side, side, 0.7D), 1.0E-9D);
        assertEquals(0.2D, AircraftWalk.step(NORTH.scale(0.2D), NORTH, side, side, -0.7D), 1.0E-9D);
        assertEquals(0D, AircraftWalk.step(side.scale(0.2D), NORTH, side, side, 0.7D), 1.0E-9D, "pushed sideways");

        Vec3 turned = side.yRot(0.1F);
        double right = AircraftWalk.step(Vec3.ZERO, NORTH, side, turned, 0.7D);
        assertTrue(right > 0.05D, "the outer side of a left turn goes forwards");
        assertEquals(-right, AircraftWalk.step(Vec3.ZERO, NORTH, side, turned, -0.7D), 1.0E-9D);
    }

    @Test
    void theFeetRiseWithTheStep()
    {
        assertEquals(0F, AircraftWalk.lift(0D, 0D));
        assertEquals(0.5F, AircraftWalk.lift(0D, -0.05D), 1.0E-6F);
        assertEquals(1F, AircraftWalk.lift(0.3D, 0.3D));
    }

    private static double after(double speed, int direction, int ticks)
    {
        double now = speed;
        for (int tick = 0; tick < ticks; tick++)
            now = AircraftWalk.pace(now, direction, TOP);
        return now;
    }
}
