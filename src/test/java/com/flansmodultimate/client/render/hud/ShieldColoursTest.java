package com.flansmodultimate.client.render.hud;

import com.flansmodultimate.common.driveables.damage.HullDeflector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShieldColoursTest
{
    private static final int BLUE = 0x4D9BFF;

    @Test
    void strongSidesShowTheirColourAndBrokenOnesBlink()
    {
        HullDeflector shield = new HullDeflector(2);
        assertEquals(0xFF000000 | BLUE, ShieldColours.of(shield, HullDeflector.FRONT, BLUE, 0L));
        shield.hit(HullDeflector.FRONT, HullDeflector.Load.of(10F, 0F, 1F, 1F, 0F), 10F);
        assertNotEquals(ShieldColours.of(shield, HullDeflector.FRONT, BLUE, 0L), ShieldColours.of(shield, HullDeflector.FRONT, BLUE, 400L));
        assertEquals(0xFF000000 | BLUE, ShieldColours.of(shield, HullDeflector.REAR, BLUE, 400L));
    }
}
