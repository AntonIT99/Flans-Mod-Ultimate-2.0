package com.flansmodultimate.common.recipe;

import com.flansmodultimate.content.ContentManager;
import com.flansmodultimate.platform.PlatformPaths;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

import net.minecraft.resources.ResourceLocation;

import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

class RecipeResolverTest
{
    @BeforeAll
    static void registries(@TempDir Path folder) throws ReflectiveOperationException
    {
        EntityTestBootstrap.initialize();
        // ContentManager reads the game and config folders as it initializes, and no loader has set them here.
        try (MockedStatic<PlatformPaths> paths = mockStatic(PlatformPaths.class))
        {
            paths.when(PlatformPaths::gameDir).thenReturn(folder);
            paths.when(PlatformPaths::configDir).thenReturn(folder.resolve("config"));
            ContentManager.getContentPacks();
        }
    }

    @Test
    void findsVanillaItemsWhoseNameLacksItsUnderscores()
    {
        assertEquals(Optional.of(ResourceLocation.tryParse("minecraft:iron_horse_armor")), RecipeResolver.resolveItemId("ironHorseArmor", null));
        assertEquals(Optional.of(ResourceLocation.tryParse("minecraft:iron_horse_armor")), RecipeResolver.resolveItemId("minecraft:iron_horsearmor", null));
    }

    @ParameterizedTest
    @CsvSource({"beefRaw,beef", "beefCooked,cooked_beef", "porkchopRaw,porkchop", "porkchopCooked,cooked_porkchop", "chickenRaw,chicken", "chickenCooked,cooked_chicken"})
    void findsMeatByItsLegacyName(String legacyName, String item)
    {
        assertEquals(Optional.of(ResourceLocation.tryParse("minecraft:" + item)), RecipeResolver.resolveItemId(legacyName, null));
    }

    @Test
    void leavesUnknownNamesUnresolved()
    {
        assertEquals(Optional.empty(), RecipeResolver.resolveItemId("27072_Part_Wheel_Car", null));
    }
}
