package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class GlobalHitKnockbackTest
{
    private static final Vec3 BEFORE = new Vec3(0.1D, 0D, 0D);
    private static final Vec3 PUSHED = new Vec3(0.5D, 0.2D, 0D);

    @Test
    void zeroModifierCancelsHitKnockback()
    {
        assertVec(BEFORE, ShootingHelper.knockbackMotion(BEFORE, PUSHED, 0F));
    }

    @Test
    void modifierKeepsItsShareOfThePush()
    {
        assertVec(new Vec3(0.3D, 0.1D, 0D), ShootingHelper.knockbackMotion(BEFORE, PUSHED, 0.5F));
    }

    @Test
    void fullModifierLeavesVanillaKnockbackUntouched()
    {
        assertSame(PUSHED, ShootingHelper.knockbackMotion(BEFORE, PUSHED, 1F));
    }

    private static void assertVec(Vec3 expected, Vec3 actual)
    {
        assertEquals(expected.x, actual.x, 1E-9D);
        assertEquals(expected.y, actual.y, 1E-9D);
        assertEquals(expected.z, actual.z, 1E-9D);
    }
}
