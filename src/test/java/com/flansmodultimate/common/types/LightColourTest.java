package com.flansmodultimate.common.types;

import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class LightColourTest
{
    private static final ContentPack PACK = new ContentPack("test", Path.of("build", "test-packs", "lights"));

    @TempDir
    static Path configFolder;

    @BeforeAll
    static void loadConfigOutsideTheGame()
    {
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::configDir).thenReturn(configFolder);
            ContentLoadingConfig.isShowAllParsingIssuesInErrorLog();
        }
    }

    @Test
    void readsTheColourInBothSpellings()
    {
        assertEquals(new LightColour(1F, 0.5F, 0F), read("LightColor 1 0.5 0"));
        assertEquals(new LightColour(0F, 0.25F, 1F), read("LightColour 0 0.25 1"));
    }

    @Test
    void anUnsetColourIsLeftToTheSource()
    {
        assertNull(read("LightLevel 12"));
        assertNull(read("LightColor 1 0.5"), "incomplete");
    }

    @Test
    void noneKeepsTheLightWhite()
    {
        LightColour none = read("LightColor None");

        assertNotNull(none);
        assertFalse(none.visible());
    }

    @Test
    void valuesAreKeptWithinRange()
    {
        assertEquals(new LightColour(1F, 0F, 0F), new LightColour(7F, -1F, Float.NaN));
    }

    private static LightColour read(String... lines)
    {
        return LightColour.read(new TypeFile("testLight", EnumType.ATTACHMENT, PACK, List.of(lines)));
    }
}
