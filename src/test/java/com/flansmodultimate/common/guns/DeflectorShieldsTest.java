package com.flansmodultimate.common.guns;

import com.flansmodultimate.common.types.DeflectorType;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DeflectorShieldsTest
{
    private static final Vec3 CENTRE = new Vec3(0D, 1D, 0D);

    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
    }

    @Test
    void squareHitComesStraightBack()
    {
        Vec3 motion = new Vec3(10D, 0D, 0D);
        Vec3 at = DeflectorShields.entry(new Vec3(-5D, 1D, 0D), motion, CENTRE, 1.25D);
        assertNotNull(at);
        assertEquals(-1.25D, at.x, 1.0E-6D);
        assertEquals(0D, DeflectorShields.mirror(motion, at.subtract(CENTRE)).distanceTo(motion.reverse()), 1.0E-6D);
    }

    @Test
    void grazingHitFliesOnPastTheShieldAtItsSpeed()
    {
        Vec3 motion = new Vec3(10D, 0D, 0D);
        Vec3 at = DeflectorShields.entry(new Vec3(-5D, 1D, 1.2D), motion, CENTRE, 1.25D);
        assertNotNull(at);
        Vec3 away = DeflectorShields.mirror(motion, at.subtract(CENTRE));
        assertTrue(away.x > 0D && away.z > 0D);
        assertEquals(10D, away.length(), 1.0E-6D);
        assertNull(DeflectorShields.entry(at.add(away.scale(0.01D)), away, CENTRE, 1.25D));
    }

    @Test
    void missesAndShotsFromInsidePass()
    {
        Vec3 motion = new Vec3(10D, 0D, 0D);
        assertNull(DeflectorShields.entry(new Vec3(-5D, 1D, 1.3D), motion, CENTRE, 1.25D));
        assertNull(DeflectorShields.entry(new Vec3(0D, 1.5D, 0D), motion, CENTRE, 1.25D));
        assertNull(DeflectorShields.entry(new Vec3(-20D, 1D, 0D), motion, CENTRE, 1.25D));
        assertNull(DeflectorShields.entry(new Vec3(5D, 1D, 0D), motion, CENTRE, 1.25D));
    }

    @Test
    void shieldBreaksUnderFireAndReturnsWhenRecovered()
    {
        DeflectorType type = type(100F);
        ShieldStrain strain = new ShieldStrain();
        assertFalse(strain.take(60F, type, 0L));
        assertTrue(strain.take(60F, type, 5L));
        assertTrue(strain.isBroken());
        int restoredAt = -1;
        for (int time = 6; time < 200 && restoredAt < 0; time++)
            if (strain.recover(type, time))
                restoredAt = time;
        // Hit at 5, a pause of 60 ticks, then 100 ticks to recover
        assertEquals(164, restoredAt, 1);
        assertTrue(strain.isRested());
    }

    @Test
    void hitsHoldBackTheRecovery()
    {
        DeflectorType type = type(100F);
        ShieldStrain strain = new ShieldStrain();
        strain.take(50F, type, 0L);
        for (int time = 1; time < 60; time++)
            strain.recover(type, time);
        assertTrue(strain.take(50F, type, 59L));
    }

    @Test
    void shieldWithoutStrengthNeverBreaks()
    {
        ShieldStrain strain = new ShieldStrain();
        assertFalse(strain.take(10000F, type(0F), 0L));
        assertTrue(strain.isRested());
    }

    private static DeflectorType type(float strength)
    {
        DeflectorType type = mock(DeflectorType.class);
        when(type.getStrength()).thenReturn(strength);
        when(type.recoveryDelayTicks()).thenReturn(60);
        when(type.recoveryTicks()).thenReturn(100);
        return type;
    }
}
