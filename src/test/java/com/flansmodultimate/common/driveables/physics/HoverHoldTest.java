package com.flansmodultimate.common.driveables.physics;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HoverHoldTest
{
    @Test
    void aHelicopterBelowItsHeldHeightClimbsAtMostTheCappedRate()
    {
        Vec3 held = Vec3.ZERO;
        for (int tick = 0; tick < 200; tick++)
            held = HoverHold.hold(new Vec3(0D, held.y, 0D), 50D);
        assertEquals(HoverHold.MAX_VERTICAL_SPEED, held.y, 1.0E-6D);
    }

    @Test
    void aHelicopterAboveItsHeldHeightSinksBackTowardsIt()
    {
        Vec3 held = HoverHold.hold(new Vec3(0D, 0.1D, 0D), -2D);
        assertTrue(held.y < 0.1D);
        assertEquals(0.1D + (-0.16D - 0.1D) * HoverHold.VERTICAL_RESPONSE, held.y, 1.0E-9D);
    }

    @Test
    void driftIsDampedEachTick()
    {
        Vec3 held = HoverHold.hold(new Vec3(1D, 0D, -2D), 0D);
        assertEquals(HoverHold.DRIFT_RETENTION, held.x, 1.0E-9D);
        assertEquals(-2D * HoverHold.DRIFT_RETENTION, held.z, 1.0E-9D);
        assertEquals(0D, held.y, 1.0E-9D);
    }

    @Test
    void anUnknownHeightLeavesTheVelocityAlone()
    {
        Vec3 velocity = new Vec3(0.3D, -0.4D, 0.2D);
        assertSame(velocity, HoverHold.hold(velocity, Double.NaN));
    }

    @Test
    void anAircraftKeptInPlaceGathersForwardSpeedOnItsWingsOnly()
    {
        Vec3 velocity = new Vec3(0.5D, -0.05D, 0D);
        assertEquals(0.5D, HoverHold.station(true, Vec3.ZERO, velocity, 0D).x, 1.0E-9D);
        assertEquals(0.5D * HoverHold.DRIFT_RETENTION, HoverHold.station(false, Vec3.ZERO, velocity, 0D).x, 1.0E-9D);
    }

    @Test
    void theWeightOfAnAircraftKeptInPlaceDoesNotPullItDown()
    {
        for (boolean winged : new boolean[] { true, false })
        {
            Vec3 velocity = new Vec3(0D, -0.3D, 0D);
            double height = 0D;
            for (int tick = 0; tick < 400; tick++)
            {
                velocity = HoverHold.station(winged, velocity, velocity.add(0D, -0.1D, 0D), -height);
                height += velocity.y;
            }
            assertEquals(0D, height, 0.01D);
        }
    }

    @Test
    void anAircraftKeptInPlaceIsLetGoOnceItCarriesItself()
    {
        Vec3 falling = new Vec3(0D, -0.05D, 0D);
        Vec3 rising = new Vec3(0D, 0.02D, 0D);
        Vec3 fast = new Vec3(0.6D, 0D, 0.8D);
        assertFalse(HoverHold.carriesItself(false, 0.2F, Vec3.ZERO, falling, 1D));
        assertTrue(HoverHold.carriesItself(false, 0.6F, Vec3.ZERO, rising, 1D));
        assertFalse(HoverHold.carriesItself(true, 0.6F, Vec3.ZERO, rising, 1D));
        assertTrue(HoverHold.carriesItself(true, 0.6F, Vec3.ZERO, fast, 0.9D));
        assertFalse(HoverHold.carriesItself(true, 0F, Vec3.ZERO, fast, 0.9D));
    }
}
