package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** The geometry of a push and the damage of what it throws against a wall. */
class AbilityPushTest
{
    private static final Vec3 LOOK = new Vec3(0D, 0D, 1D);

    @Test
    void theConeTakesWhatLiesWithinItsAngle()
    {
        assertTrue(AbilityTargets.isInCone(new Vec3(1D, 0D, 5D), Vec3.ZERO, LOOK, 12F));
        assertFalse(AbilityTargets.isInCone(new Vec3(2D, 0D, 5D), Vec3.ZERO, LOOK, 12F));
        assertFalse(AbilityTargets.isInCone(new Vec3(0D, 0D, -5D), Vec3.ZERO, LOOK, 45F));
        assertTrue(AbilityTargets.isInCone(new Vec3(0D, 0D, -5D), Vec3.ZERO, LOOK, 180F));
        // Whoever stands inside the caster has no direction worth the name.
        assertTrue(AbilityTargets.isInCone(new Vec3(0D, 0D, -0.2D), Vec3.ZERO, LOOK, 12F));
    }

    @Test
    void halfTheStrengthIsLeftAtTheEndOfTheRange()
    {
        assertEquals(1D, AbilityPush.falloff(0D, 10D));
        assertEquals(0.75D, AbilityPush.falloff(5D, 10D), 1.0E-9D);
        assertEquals(0.5D, AbilityPush.falloff(20D, 10D), 1.0E-9D);
    }

    @Test
    void fastRoundsAreMetOnTheirWayAndNotOnlyWhereTheyStand()
    {
        Vec3 met = AbilityPush.meetingPoint(new Vec3(0D, 0D, 20D), new Vec3(0D, 0D, -40D), Vec3.ZERO, 5D);
        assertNotNull(met);
        assertEquals(5D, met.z, 1.0E-9D);
        assertNull(AbilityPush.meetingPoint(new Vec3(0D, 0D, 20D), new Vec3(0D, 0D, -10D), Vec3.ZERO, 5D));
        assertNull(AbilityPush.meetingPoint(new Vec3(0D, 0D, 20D), new Vec3(0D, 0D, 40D), Vec3.ZERO, 5D));
        assertNull(AbilityPush.meetingPoint(new Vec3(8D, 0D, 20D), new Vec3(0D, 0D, -40D), Vec3.ZERO, 5D));
        Vec3 inside = new Vec3(0D, 1D, 0D);
        assertEquals(inside, AbilityPush.meetingPoint(inside, new Vec3(0D, 0D, 1D), Vec3.ZERO, 5D));
    }

    @Test
    void onlyAHardImpactHurts()
    {
        assertEquals(0F, AbilityImpacts.impactDamage(0.4D, 6F));
        assertEquals(6F, AbilityImpacts.impactDamage(1.45D, 6F), 1.0E-4F);
    }
}
