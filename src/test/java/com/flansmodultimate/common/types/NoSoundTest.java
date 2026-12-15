package com.flansmodultimate.common.types;

import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.content.IContentProvider;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NoSoundTest
{
    private static final IContentProvider PACK = new ContentPack("test", Path.of("build", "test-packs", "no-sound"));

    /** An empty value and "None" are the only ways to say "no sound"; anything else names a sound. */
    @Test
    void onlyEmptyValuesAndNoneMeanNoSound()
    {
        assertTrue(InfoType.isNoSound(null));
        assertTrue(InfoType.isNoSound(""));
        assertTrue(InfoType.isNoSound("  "));
        assertTrue(InfoType.isNoSound("None"));
        assertTrue(InfoType.isNoSound("none"));
        assertTrue(InfoType.isNoSound(" NONE "));
        assertFalse(InfoType.isNoSound("null"));
        assertFalse(InfoType.isNoSound("-"));
        assertFalse(InfoType.isNoSound("0"));
        assertFalse(InfoType.isNoSound("kubel_EngineSound"));
    }

    @Test
    void soundKeysSetToNoneOrLeftEmptyPlayNothing()
    {
        VehicleType type = new VehicleType();
        type.read(new TypeFile("synthetic", EnumType.VEHICLE, PACK, List.of("Driver 0 0 0", "StartSound None", "EngineSound", "StartSoundLength None")));

        assertEquals("", type.getStartSound());
        assertEquals("", type.getEngineSound());
        assertEquals(0, type.getStartSoundLength());
    }
}
