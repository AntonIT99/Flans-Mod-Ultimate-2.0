package com.flansmodultimate.client.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpeciesSkinsTest
{
    private static final int SIDE = 64;

    @Test
    void onlyGreyTakesAColour()
    {
        assertEquals(0xFF1C3B5A, SpeciesSkins.tint(0xFFFFFFFF, 0x5A3B1C), "the bytes are the other way round");
        assertEquals(0x80000000, SpeciesSkins.tint(0x80000000, 0x5A3B1C));
        assertEquals(0xFF102030, SpeciesSkins.tint(0xFF102030, 0x5A3B1C));
    }

    @Test
    void layersCoverAndShineThrough()
    {
        assertEquals(0xFF000010, SpeciesSkins.blend(0xFFFFFFFF, 0xFF000010));
        assertEquals(0x40000010, SpeciesSkins.blend(0, 0x40000010));
        assertEquals(0xFF7F7F7F, SpeciesSkins.blend(0xFFFFFFFF, 0x80000000));
    }

    @Test
    void aCoarseLayerCoversAFinerSheet()
    {
        SpeciesSkins.Pixels sheet = SpeciesSkins.Pixels.empty(4, 4);
        SpeciesSkins.Pixels layer = SpeciesSkins.Pixels.empty(2, 2);
        layer.colours()[3] = 0xFFFFFFFF;
        SpeciesSkins.paintOver(sheet, layer, null, true);
        assertEquals(0xFFFFFFFF, sheet.colours()[2 * 4 + 2]);
        assertEquals(0xFFFFFFFF, sheet.colours()[15]);
        assertEquals(0, sheet.colours()[2 * 4 + 1]);

        SpeciesSkins.Pixels parts = SpeciesSkins.Pixels.empty(4, 4);
        SpeciesSkins.paintOver(parts, layer, 0xFF0000, false);
        assertEquals(0xFF0000FF, parts.colours()[4 + 1], "a model layer lies in the corner");
        assertEquals(0, parts.colours()[15]);
    }

    @Test
    void narrowArmsLoseOneColumn()
    {
        SpeciesSkins.Pixels skin = SpeciesSkins.Pixels.empty(SIDE, SIDE);
        // Each column of the right arm's sides has its own colour, and one pixel of the head must stay.
        for (int x = 0; x < 16; x++)
            skin.colours()[20 * SIDE + 40 + x] = 0xFF000000 | x + 1;
        skin.colours()[0] = 7;
        SpeciesSkins.narrowArms(skin);
        int[] expected = {1, 2, 3, 4, 5, 7, 8, 9, 10, 11, 12, 13, 14, 16, 0, 0};
        for (int x = 0; x < 16; x++)
            assertEquals(expected[x], skin.colours()[20 * SIDE + 40 + x] & 0xFFFFFF, "column " + x);
        assertEquals(7, skin.colours()[0]);
    }
}
