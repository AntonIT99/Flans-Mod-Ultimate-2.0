package com.flansmodultimate.common.abilities;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

import static org.junit.jupiter.api.Assertions.*;

/** The numbers behind images that stand beside the caster, and behind how long fear holds somebody. */
class AbilityImageTest
{
    @Test
    void imagesStandInALineOnBothSides()
    {
        // At an angle of 0 somebody looks south, along z, and has the west on their right.
        Vec3 right = AbilityProjection.beside(0, 0F);
        Vec3 left = AbilityProjection.beside(1, 0F);
        assertTrue(right.x < 0D);
        assertEquals(-right.x, left.x, 1.0E-9D);
        assertEquals(right.z, left.z, 1.0E-9D);
        assertTrue(right.z < 0D);
        assertTrue(AbilityProjection.beside(2, 0F).length() > right.length());
        assertEquals(right.length(), AbilityProjection.beside(0, 137F).length(), 1.0E-9D);
    }

    @Test
    void theNearerImageFoolsMore()
    {
        assertTrue(AbilityProjection.fooled(2D, 10D) > AbilityProjection.fooled(10D, 2D));
        assertTrue(AbilityProjection.fooled(500D, 0D) > 0F);
        assertTrue(AbilityProjection.fooled(0D, 500D) < 1F);
    }

    @Test
    void playersAreNotAfraidForLong()
    {
        assertEquals(300, AbilityFear.durationFor(300, false));
        assertTrue(AbilityFear.durationFor(300, true) < 300);
        assertEquals(60, AbilityFear.durationFor(60, true));
    }
}
