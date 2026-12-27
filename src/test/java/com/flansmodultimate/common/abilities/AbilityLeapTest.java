package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** Where a leap carries its caster and a pull its target. */
class AbilityLeapTest
{
    private static final Vec3 AHEAD = new Vec3(0D, 0D, 1D);

    @Test
    void aLeapAlwaysRisesAndGoesTheFartherTheStrongerItIs()
    {
        assertTrue(AbilityLeap.velocity(new Vec3(0D, -1D, 0D), 1D).y > 0.4D);
        assertTrue(AbilityLeap.velocity(new Vec3(0D, 0.6D, 0.8D), 1D).y > AbilityLeap.velocity(AHEAD, 1D).y);
        assertTrue(AbilityLeap.reach(1D) > 5D && AbilityLeap.reach(1D) < 15D);
        assertTrue(AbilityLeap.reach(2.3D) > 1.5D * AbilityLeap.reach(1D));
    }

    @Test
    void aMobLooksDownToLeapLessFar()
    {
        double reach = AbilityLeap.reach(1.5D);
        assertEquals(0D, MobAbilities.leapLook(Vec3.ZERO, AHEAD.scale(reach * 2D), 1.5D).y, 1.0E-6D);
        Vec3 look = MobAbilities.leapLook(Vec3.ZERO, AHEAD.scale(reach * 0.6D), 1.5D);
        assertEquals(1D, look.length(), 1.0E-6D);
        // What is left along the ground covers just the distance to the goal.
        assertEquals(1.5D * 0.6D, AbilityLeap.velocity(look, 1.5D).z, 1.0E-6D);
        assertTrue(MobAbilities.leapLook(Vec3.ZERO, new Vec3(0D, 6D, 10D), 1.5D).y > 0D);
    }

    @Test
    void aPullStopsInFrontOfTheCaster()
    {
        Vec3 far = AbilityPull.velocity(new Vec3(0D, 0D, 20D), Vec3.ZERO, 1.2D);
        Vec3 near = AbilityPull.velocity(new Vec3(0D, 0D, 4D), Vec3.ZERO, 1.2D);
        assertEquals(-1.2D, far.z, 1.0E-6D);
        assertTrue(near.z < 0D && near.z > far.z);
        assertTrue(far.y > 0D);
        assertEquals(Vec3.ZERO, AbilityPull.velocity(new Vec3(0D, 0D, 0.5D), Vec3.ZERO, 1.2D));
    }
}
