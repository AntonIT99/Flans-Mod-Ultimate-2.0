package com.flansmodultimate.common;

import com.flansmodultimate.common.ForeignTargets.RoundClass;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** How Flan's rounds are presented to other mods' vehicles and armour. */
class ForeignTargetsTest
{
    @Test
    void roundsAreSortedByPenetration()
    {
        assertEquals(RoundClass.SMALL_ARMS, ForeignTargets.classify(8F, false, 20D, 100D));
        assertEquals(RoundClass.ARMOUR_PIERCING, ForeignTargets.classify(20F, false, 20D, 100D));
        assertEquals(RoundClass.ARMOUR_PIERCING, ForeignTargets.classify(99F, false, 20D, 100D));
        assertEquals(RoundClass.SHELL, ForeignTargets.classify(100F, false, 20D, 100D));
    }

    @Test
    void shapedChargesAreShellsOnceTheyPierceArmour()
    {
        assertEquals(RoundClass.SHELL, ForeignTargets.classify(60F, true, 20D, 100D));
        assertEquals(RoundClass.SMALL_ARMS, ForeignTargets.classify(5F, true, 20D, 100D));
    }

    @Test
    void unratedRoundsKeepTheirOwnDamageType()
    {
        assertNull(ForeignTargets.classify(0F, false, 20D, 100D));
        assertNull(ForeignTargets.classify(-1F, true, 20D, 100D));
        assertNull(ForeignTargets.classify(Float.NaN, false, 20D, 100D));
    }

    @Test
    void bulletResistanceOfBothModsReducesDamage()
    {
        assertEquals(10F, ForeignTargets.resisted(10F, 0D, 0D));
        assertEquals(5F, ForeignTargets.resisted(10F, 0.5D, 0D), 1.0E-5F);
        assertEquals(2F, ForeignTargets.resisted(10F, 0D, 1D), 1.0E-5F, "Superb Warfare stops four fifths at most");
        assertEquals(1F, ForeignTargets.resisted(10F, 0.5D, 1D), 1.0E-5F);
        assertEquals(10F, ForeignTargets.resisted(10F, Double.NaN, -3D));
        assertEquals(0F, ForeignTargets.resisted(10F, 7D, 0D));
    }
}
