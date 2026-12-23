package com.flansmodultimate.compat.sable;

import org.junit.jupiter.api.Test;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class SableVehicleContactTest
{
    @Test
    void weightOverOneSecondEqualsMassTimesGravity()
    {
        Vec3 tick = SableVehicleContact.weightImpulse(40D, new Vec3(0, -10, 0));
        assertEquals(0D, tick.scale(20D).distanceTo(new Vec3(0, -400, 0)), 1e-9);
    }

    @Test
    void strikePushesIntoTheStruckFaceAndNeverExceedsEitherBodysMomentum()
    {
        // 20 t closing at 0.5 blocks per tick, which is 10 m/s.
        Vec3 heavyHull = SableVehicleContact.strikeImpulse(20D, 1.0E9D, 0.5D, Direction.EAST);
        assertEquals(-200D, heavyHull.x, 1e-3);
        assertEquals(0D, heavyHull.y + heavyHull.z, 1e-12);

        Vec3 lightHull = SableVehicleContact.strikeImpulse(20D, 5D, 0.5D, Direction.UP);
        assertEquals(-40D, lightHull.y, 1e-9);

        assertEquals(Vec3.ZERO, SableVehicleContact.strikeImpulse(20D, 5D, 0D, Direction.UP));
        assertEquals(Vec3.ZERO, SableVehicleContact.strikeImpulse(20D, 0D, 0.5D, Direction.UP));
    }

    @Test
    void onlyARealDescentLoadsTheDeckOnTouchdown()
    {
        assertEquals(Vec3.ZERO, SableVehicleContact.touchdownImpulse(10D, 90D, -0.5D));
        assertEquals(Vec3.ZERO, SableVehicleContact.touchdownImpulse(10D, 90D, 3D));
        assertEquals(-36D, SableVehicleContact.touchdownImpulse(10D, 90D, -4D).y, 1e-9);
    }

    @Test
    void weightStopsOnceTheDeckHoldsStillAndResumesWhenItMoves()
    {
        DeckRest rest = new DeckRest();
        for (int tick = 0; tick < DeckRest.SETTLE_TICKS; tick++)
            assertTrue(rest.presses(0D, 0D));
        assertFalse(rest.presses(0D, 0D));
        assertTrue(rest.presses(0.01D, 0D));
        assertTrue(rest.presses(0D, 0D));
    }
}
