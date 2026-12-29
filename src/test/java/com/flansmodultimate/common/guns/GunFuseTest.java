package com.flansmodultimate.common.guns;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GunFuseTest
{
    @Test
    void theRoundLeavesWhenTheFuseHasBurntDown()
    {
        GunFuse fuse = new GunFuse();
        for (int shot = 0; shot < 2; shot++)
        {
            for (int tick = 0; tick < 3; tick++)
                assertEquals(EnumFireDecision.NO_ACTION, fuse.tick(EnumFireDecision.SHOOT, 3));
            assertEquals(EnumFireDecision.SHOOT, fuse.tick(EnumFireDecision.SHOOT, 3));
            assertFalse(fuse.isLit());
        }
    }

    @Test
    void whateverStopsTheGunPutsTheFuseOut()
    {
        GunFuse fuse = new GunFuse();
        fuse.tick(EnumFireDecision.SHOOT, 3);
        assertTrue(fuse.isLit());
        assertEquals(EnumFireDecision.RELOAD, fuse.tick(EnumFireDecision.RELOAD, 3));
        assertFalse(fuse.isLit());
        assertEquals(EnumFireDecision.NO_ACTION, fuse.tick(EnumFireDecision.NO_ACTION, 3));
        assertFalse(fuse.isLit());
    }

    @Test
    void noLengthMeansNoFuse()
    {
        assertEquals(EnumFireDecision.SHOOT, new GunFuse().tick(EnumFireDecision.SHOOT, 0));
    }
}
