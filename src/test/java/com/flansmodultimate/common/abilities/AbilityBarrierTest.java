package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** What a barrier stops, what a hit costs it, and how somebody is lifted and an ability closed to them. */
class AbilityBarrierTest
{
    private static final Vec3 LOOK = new Vec3(0D, 0D, 1D);

    @Test
    void onlyWhatComesInFromOutsideMeetsTheShell()
    {
        Vec3 met = BarrierShells.entry(new Vec3(0D, 0D, 20D), new Vec3(0D, 0D, -40D), Vec3.ZERO, 4D);
        assertNotNull(met);
        assertEquals(4D, met.z, 1.0E-9D);
        assertNull(BarrierShells.entry(new Vec3(0D, 0D, 2D), new Vec3(0D, 0D, 40D), Vec3.ZERO, 4D));
        assertNull(BarrierShells.entry(new Vec3(0D, 0D, 2D), new Vec3(0D, 0D, -40D), Vec3.ZERO, 4D));
        assertNull(BarrierShells.entry(new Vec3(0D, 0D, 20D), new Vec3(0D, 0D, -10D), Vec3.ZERO, 4D));
    }

    @Test
    void whatRestsJustBeforeTheShellStillMeetsIt()
    {
        assertNotNull(BarrierShells.entry(new Vec3(0D, 0D, 4.1D), new Vec3(0D, 0D, -1D), Vec3.ZERO, 4D));
    }

    @Test
    void aSmallShieldLeavesTheBackOpen()
    {
        assertTrue(BarrierShells.covers(new Vec3(0D, 0D, 3D), Vec3.ZERO, LOOK, 50F));
        assertFalse(BarrierShells.covers(new Vec3(0D, 0D, -3D), Vec3.ZERO, LOOK, 50F));
        assertTrue(BarrierShells.covers(new Vec3(0D, 0D, -3D), Vec3.ZERO, LOOK, 180F));
    }

    @Test
    void aHeavyShellCostsMoreThanABulletButNotByItsWholeMass()
    {
        assertEquals(1F, AbilityBarrier.weigh(0D));
        assertEquals(1F, AbilityBarrier.weigh(10D));
        assertTrue(AbilityBarrier.weigh(46D) > 1.5F);
        float shell = AbilityBarrier.weigh(7000D);
        assertTrue(shell > 8F && shell < 20F);
    }

    @Test
    void aVictimRisesQuicklyAndComesToRest()
    {
        assertEquals(0D, AbilityVictims.ease(0D));
        assertEquals(1D, AbilityVictims.ease(3D));
        assertTrue(AbilityVictims.ease(0.5D) > 0.8D);
    }
}
