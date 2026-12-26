package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

class ImpactSparksTest
{
    private static final float EPSILON = 1.0E-6F;

    @Test
    void valuesStayWithinTheirLimits()
    {
        ImpactSparks sparks = new ImpactSparks(5000, 2F, -1F, Float.NaN, 100F);
        assertEquals(ImpactSparks.MAX_COUNT, sparks.count());
        assertEquals(1F, sparks.red(), EPSILON);
        assertEquals(0F, sparks.green(), EPSILON);
        assertEquals(0F, sparks.blue(), EPSILON);
        assertEquals(ImpactSparks.MAX_SIZE, sparks.size(), EPSILON);
        assertFalse(new ImpactSparks(-3, 1F, 1F, 1F, 1F).visible());
        assertFalse(new ImpactSparks(3, 1F, 1F, 1F, Float.NaN).visible());
    }

    @Test
    void sparksSprayOutOfTheSurfaceAndAwayFromTheShooterOnGlancingHits()
    {
        Vec3 up = new Vec3(0D, 1D, 0D);
        assertEquals(1D, ImpactSparks.sprayDirection(new Vec3(0D, -15D, 0D), up).y, EPSILON);

        Vec3 glancing = ImpactSparks.sprayDirection(new Vec3(15D, -2D, 0D), up);
        assertTrue(glancing.y > 0D);
        assertTrue(glancing.x > 0D);
        assertEquals(1D, glancing.length(), EPSILON);
    }

    @Test
    void sparksFlyBackFromATargetWithoutASurface()
    {
        Vec3 incoming = new Vec3(0D, 0D, 15D);
        assertEquals(-1D, ImpactSparks.sprayDirection(incoming, incoming.scale(-1D)).z, EPSILON);
    }
}
