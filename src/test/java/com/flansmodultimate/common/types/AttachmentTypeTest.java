package com.flansmodultimate.common.types;

import com.flansmodultimate.common.guns.EnumFireMode;
import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

class AttachmentTypeTest
{
    private static final ContentPack PACK = new ContentPack("test", Path.of("build", "test-packs", "attachments"));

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

    private static AttachmentType read(String... lines)
    {
        AttachmentType attachment = new AttachmentType();
        attachment.read(new TypeFile("testAttachment", EnumType.ATTACHMENT, PACK, List.of(lines)));
        return attachment;
    }

    @Test
    void omittedFireModeLeavesTheGunModeUnchanged()
    {
        assertNull(read("AttachmentType sights").modeOverride);
    }

    @Test
    void directiveWithoutAValueLeavesTheGunModeUnchanged()
    {
        assertNull(read("ModeOverride").modeOverride);
    }

    @Test
    void beamsAreVisibleToEveryoneUnlessTheyAreInfrared()
    {
        assertFalse(read("Toggleable True").isInfraredBeam());
        assertTrue(read("Toggleable True", "InfraredBeam True").isInfraredBeam());
    }

    @Test
    void secondaryAmmoIsKeptUnderTheNamesRoundsAreRegisteredWith()
    {
        assertEquals(List.of("gspgr30", "gpzgr30"), read("SecondaryAmmo Gspgr30", "SecondaryAmmo Gpzgr30").getSecondaryAmmo());
        assertEquals(List.of(), read("SecondaryAmmo").getSecondaryAmmo());
    }

    @Test
    void explicitFireModesOverrideTheGunMode()
    {
        assertEquals(EnumFireMode.SEMIAUTO, read("ModeOverride SemiAuto").modeOverride);
        assertEquals(EnumFireMode.FULLAUTO, read("ModeOverride FullAuto").modeOverride);
        assertEquals(EnumFireMode.BURST, read("ModeOverride Burst").modeOverride);
    }
}
