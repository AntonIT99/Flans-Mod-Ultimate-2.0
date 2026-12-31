package com.flansmodultimate.client.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void onlyWholePixelsOfAGlowingLayerShine()
    {
        SpeciesSkins.Pixels sheet = SpeciesSkins.Pixels.empty(2, 2);
        SpeciesSkins.Pixels eyes = SpeciesSkins.Pixels.empty(2, 2);
        eyes.colours()[0] = 0xFFFFFFFF;
        eyes.colours()[1] = 0x80FFFFFF;
        eyes.colours()[2] = 0xFFFFFFFF;
        SpeciesSkins.paintGlow(sheet, eyes, 0xFF0000, true, true);
        assertEquals(0xFF0000FF, sheet.colours()[0]);
        assertEquals(0, sheet.colours()[1] >>> 24);

        SpeciesSkins.Pixels hood = SpeciesSkins.Pixels.empty(2, 2);
        hood.colours()[0] = 0xFF202020;
        SpeciesSkins.paintGlow(sheet, hood, null, false, true);
        assertEquals(0, sheet.colours()[0] >>> 24, "covered");
        assertEquals(0xFF0000FF, sheet.colours()[2]);
    }

    @Test
    void theGlowOfAModelIsAsLargeAsItsTexture()
    {
        SpeciesSkins.Pixels model = SpeciesSkins.Pixels.empty(8, 5);
        List<SpeciesSkins.Pixels> eyes = List.of(SpeciesSkins.Pixels.empty(3, 2));
        SpeciesSkins.Pixels sheet = SpeciesSkins.emptyGlow(model, eyes, false);
        assertEquals(8, sheet.width());
        assertEquals(5, sheet.height());

        SpeciesSkins.Pixels skin = SpeciesSkins.emptyGlow(SpeciesSkins.Pixels.empty(SIDE, SIDE), List.of(SpeciesSkins.Pixels.empty(2 * SIDE, 2 * SIDE)), true);
        assertEquals(2 * SIDE, skin.width(), "a finer layer keeps its detail");
        assertEquals(2 * SIDE, skin.height());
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

    @Test
    void narrowArmsAreFoundAndCanBeWidened()
    {
        SpeciesSkins.Pixels wide = SpeciesSkins.Pixels.empty(64, 64);
        for (int i = 0; i < wide.colours().length; i++)
            wide.colours()[i] = 0xFF000000 | i;
        assertFalse(ChosenSkins.hasNarrowArms(wide));
        SpeciesSkins.Pixels narrow = new SpeciesSkins.Pixels(64, 64, wide.colours().clone());
        SpeciesSkins.narrowArms(narrow);
        assertTrue(ChosenSkins.hasNarrowArms(narrow));

        SpeciesSkins.Pixels widened = new SpeciesSkins.Pixels(64, 64, narrow.colours().clone());
        SpeciesSkins.widenArms(widened);
        assertFalse(ChosenSkins.hasNarrowArms(widened));
        // Nothing is lost on the way to the wide arms and back.
        SpeciesSkins.narrowArms(widened);
        assertArrayEquals(narrow.colours(), widened.colours());
    }

    @Test
    void picturesOfOtherSizesAreNoSkins()
    {
        assertTrue(ChosenSkins.isSkin(64, 64));
        assertTrue(ChosenSkins.isSkin(64, 32));
        assertTrue(ChosenSkins.isSkin(128, 128));
        assertFalse(ChosenSkins.isSkin(64, 48));
        assertFalse(ChosenSkins.isSkin(32, 32));
        assertFalse(ChosenSkins.isSkin(100, 100));
    }
}
