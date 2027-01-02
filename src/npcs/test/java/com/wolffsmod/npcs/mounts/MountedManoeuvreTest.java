package com.wolffsmod.npcs.mounts;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class MountedManoeuvreTest
{
    private static final Vec3 TARGET = new Vec3(100D, 64D, 50D);

    @Test
    void aChargePassesBesideItsTargetAndEndsBeyondIt()
    {
        Vec3 rider = TARGET.add(-9D, 1D, 0D);
        Vec3 way = MountedManoeuvre.direction(rider, TARGET);
        assertEquals(0D, way.distanceTo(new Vec3(1D, 0D, 0D)), 1.0E-9D);
        for (int side : new int[]{1, -1})
        {
            Vec3 goal = MountedManoeuvre.through(TARGET, way, side);
            assertEquals(TARGET.x + MountedManoeuvre.RIDE_THROUGH, goal.x, 1.0E-9D);
            assertEquals(TARGET.z + side * MountedManoeuvre.PASSING_SIDE, goal.z, 1.0E-9D);
            assertTrue(MountedManoeuvre.isThrough(goal, TARGET, way));
        }
        assertFalse(MountedManoeuvre.isThrough(rider, TARGET, way));
        assertFalse(MountedManoeuvre.isThrough(TARGET, TARGET, way));
    }

    @Test
    void aSkirmisherGoesRoundItsTargetEitherWay()
    {
        Vec3 rider = TARGET.add(12D, 0D, 0D);
        Vec3 right = MountedManoeuvre.circle(rider, TARGET, 16D, 1);
        Vec3 left = MountedManoeuvre.circle(rider, TARGET, 16D, -1);
        assertEquals(16D, right.distanceTo(TARGET), 1.0E-9D);
        assertEquals(16D, left.distanceTo(TARGET), 1.0E-9D);
        assertTrue(right.z > TARGET.z && left.z < TARGET.z);
        // Close in, a step never leads across the target.
        assertTrue(MountedManoeuvre.circle(rider, TARGET, 2D, 1).x > TARGET.x);
    }

    @Test
    void fallingBackLeadsAwayFromTheTarget()
    {
        Vec3 rider = TARGET.add(0D, 0D, 4D);
        for (double turn : new double[]{0D, 0.7D, -0.7D, 1.4D, -1.4D})
            assertTrue(MountedManoeuvre.away(rider, TARGET, turn).distanceTo(TARGET) > MountedManoeuvre.FALL_BACK);
    }

    @Test
    void ridersAboveTheirTargetStillHaveAWay()
    {
        assertEquals(1D, MountedManoeuvre.direction(TARGET.add(0D, 2D, 0D), TARGET).length(), 1.0E-9D);
    }
}
