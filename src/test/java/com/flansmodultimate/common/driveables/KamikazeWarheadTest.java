package com.flansmodultimate.common.driveables;

import com.flansmodultimate.common.driveables.damage.DriveableExplosion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KamikazeWarheadTest
{
    private static final KamikazeWarhead.DirectHit TAP_FPV = new KamikazeWarhead.DirectHit(true, 900, 100F, 550F, 5550F);

    @Test
    void armourStopsTheStrikeAsInTheFork()
    {
        assertEquals(550F, TAP_FPV.throughArmor(550F, 0F), "unarmoured");
        assertEquals(550F, TAP_FPV.throughArmor(550F, 899F), "the strike gets through");
        assertEquals(275F, TAP_FPV.throughArmor(550F, 900F), "the whole armour halves it");
        assertEquals(275F, TAP_FPV.throughArmor(550F, 999F));
        assertEquals(0F, TAP_FPV.throughArmor(550F, 1000F), "nine tenths of the armour stop it");
        assertEquals(550F, TAP_FPV.throughArmor(550F, Float.NaN));
    }

    @Test
    void theWarheadArmsAfterItsDelay()
    {
        KamikazeWarhead warhead = new KamikazeWarhead(true, 40, 0.1F, new KamikazeWarhead.Fuse(true, true, true), TAP_FPV, new DriveableExplosion(0F, 2F, false, 1F, 2.5F, 5F, 1.5F));
        assertFalse(warhead.isArmed(39));
        assertTrue(warhead.isArmed(40));
    }
}
