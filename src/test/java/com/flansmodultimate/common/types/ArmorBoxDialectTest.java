package com.flansmodultimate.common.types;

import com.flansmodultimate.config.ContentLoadingConfig;
import com.flansmodultimate.content.ContentPack;
import com.flansmodultimate.platform.PlatformPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mockStatic;

class ArmorBoxDialectTest
{
    @TempDir
    static Path configFolder;

    @BeforeAll
    static void bootstrapRegistries()
    {
        SharedConstants.tryDetectVersion();
        try
        {
            Bootstrap.bootStrap();
        }
        catch (ExceptionInInitializerError error)
        {
            // Plain JUnit lacks Forge's NetworkEvent transformer; vanilla registries are initialized first.
            Throwable cause = error;
            while (cause.getCause() != null)
                cause = cause.getCause();
            if (!(cause instanceof NoSuchMethodException) || !cause.getMessage().equals("net.minecraftforge.network.NetworkEvent.<init>()"))
                throw error;
        }
    }

    /** Recovered issues are logged through the content-loading config, which reads its file once. */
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
    void readsPageFollowedByFourPieceLines()
    {
        ArmorBoxType box = load(List.of("ShortName ww2armourbox", "AddArmour american American", "americanHelmet cloth 5", "americanCoat cloth 8", "americanPants cloth 7",
            "americanBoots cloth 4"));

        assertEquals(1, box.getPages().size());
        assertEquals("american", box.getPages().get(0).getShortName());
        assertArrayEquals(new String[]{"americanhelmet", "americancoat", "americanpants", "americanboots"}, box.getPages().get(0).armors);
    }

    @Test
    void readsOneAddArmourLinePerPieceAsPagesOfFour()
    {
        ArmorBoxType box = load(List.of("ShortName danisharmorbox", "addarmor danishhat", "addarmor danishtunic", "addarmor danishpants", "addarmor danishboots",
            "addarmor frederikivhat", "addarmor frederikivboots", "addarmor"));

        assertEquals(2, box.getPages().size());
        assertArrayEquals(new String[]{"danishhat", "danishtunic", "danishpants", "danishboots"}, box.getPages().get(0).armors);
        assertEquals("frederikivhat", box.getPages().get(1).getShortName());
        assertEquals("frederikivboots", box.getPages().get(1).armors[1]);
        assertNull(box.getPages().get(1).armors[2]);
    }

    private static ArmorBoxType load(List<String> lines)
    {
        ArmorBoxType box = new ArmorBoxType();
        TypeFile file = new TypeFile("armour_box", EnumType.ARMOR_BOX, new ContentPack("test", Path.of("build", "test-packs", "armour-box-dialect")), lines);
        box.load(file);
        return box;
    }
}
