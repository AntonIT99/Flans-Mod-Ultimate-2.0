package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** The way of a thrown blade. */
class AbilitySaberTest
{
    @Test
    void theBladeReachesItsGoalAndStopsThere()
    {
        Vec3 goal = new Vec3(3D, 1D, -4D);
        Vec3 at = Vec3.ZERO;
        int steps = 0;
        while (!at.equals(goal) && steps < 20)
        {
            Vec3 next = AbilitySaberThrow.towards(at, goal, 1D);
            assertTrue(next.distanceTo(at) <= 1D + 1.0E-9D);
            at = next;
            steps++;
        }
        assertEquals(goal, at);
        assertEquals(6, steps);
    }

    @Test
    void aStepFromTheGoalToItselfStaysThere()
    {
        assertEquals(Vec3.ZERO, AbilitySaberThrow.towards(Vec3.ZERO, Vec3.ZERO, 1D));
    }

    @Test
    void theCircleWidensUpToTheRange()
    {
        assertTrue(AbilitySaberThrow.circleAt(0, 9D) < 2D);
        assertTrue(AbilitySaberThrow.circleAt(5, 9D) > AbilitySaberThrow.circleAt(4, 9D));
        assertEquals(9D, AbilitySaberThrow.circleAt(100, 9D));
        assertEquals(1D, AbilitySaberThrow.circleAt(100, 1D));
    }
}
