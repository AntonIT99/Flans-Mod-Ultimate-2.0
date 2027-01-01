package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class SpaceFlightTest
{
    private static final Vec3 NOSE = new Vec3(0D, 0D, 1D);

    @ParameterizedTest
    @CsvSource({"100, 18, 15, 25", "110, 18, 17, 27.5", "0, 18, 15, 15", "300, 40, 15, 32"})
    void theLoreSaysHowFastItIs(double mglt, double kmhPerMglt, double airTop, double expected)
    {
        assertEquals(expected, SpaceFlight.topSpeed(mglt, kmhPerMglt, airTop), 1.0E-6D);
    }

    @Test
    void anAircraftWithoutDataReachesItsTopSpeedInEightSeconds()
    {
        double speed = 0D;
        for (int tick = 0; tick < 160; tick++)
            speed = SpaceFlight.speed(speed, SpaceFlight.legacyAcceleration(speed, 1D, 15D), true, 15D);
        assertEquals(15D * 0.95D, speed, 0.15D);
    }

    @Test
    void anAircraftThatNeedsAirSinksSlowlyWhateverItsSpeedWas()
    {
        for (Vec3 start : new Vec3[]{Vec3.ZERO, new Vec3(5D, 3D, -4D), new Vec3(0D, -6D, 0D)})
        {
            Vec3 velocity = start;
            for (int tick = 0; tick < 1200; tick++)
                velocity = SpaceFlight.withoutAir(velocity);
            assertEquals(0D, velocity.horizontalDistance(), 0.01D);
            assertEquals(-SpaceFlight.SINKING_SPEED, velocity.y, 0.01D);
        }
    }

    @Test
    void itStopsWithItsThrottleClosed()
    {
        double speed = 25D;
        int ticks = 0;
        while (speed > 0D)
        {
            speed = SpaceFlight.speed(speed, SpaceFlight.legacyAcceleration(speed, 0D, 25D), false, 25D);
            assertTrue(++ticks < 2400);
        }
        assertEquals(Vec3.ZERO, SpaceFlight.velocity(new Vec3(0D, 0D, 0.01D), NOSE, speed));
    }

    @Test
    void itFliesWhereItsNosePointsWithoutLosingHeight()
    {
        Vec3 velocity = new Vec3(20D, 0D, 0D);
        for (int tick = 0; tick < 40; tick++)
            velocity = SpaceFlight.velocity(velocity, NOSE, 20D);
        assertEquals(20D, velocity.length(), 1.0E-6D);
        assertEquals(20D, velocity.z, 1.0E-3D);
        assertEquals(0D, velocity.y);
    }

    @Test
    void itTurnsAroundEvenWhenItFliesBackwards()
    {
        Vec3 velocity = SpaceFlight.velocity(NOSE.scale(-5D), NOSE, 5D);
        assertEquals(5D, velocity.length(), 1.0E-6D);
        assertTrue(velocity.z > 0D);
    }

    @Test
    void theFasterTurnWins()
    {
        assertEquals(-3F, SpaceFlight.stronger(-3F, -2F));
        assertEquals(4F, SpaceFlight.stronger(1F, 4F));
    }
}
