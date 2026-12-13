package com.flansmodultimate.common.recipe;

import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

/** Hand-written definitions break the {@code <amount> <item>} order often enough to be worth recovering from. */
class RecipeParserToleranceTest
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
    void readsAmountThenItemPairs()
    {
        List<RecipeIngredient> parsed = parse("AddRecipeParts", "core", "1", "smallChassis", "2", "vehicleSeat");

        assertEquals(2, parsed.size());
        assertEquals("smallChassis", parsed.get(0).getItemName());
        assertEquals(1, parsed.get(0).getAmount());
        assertEquals("vehicleSeat", parsed.get(1).getItemName());
        assertEquals(2, parsed.get(1).getAmount());
    }

    @Test
    void readsASwappedPairTheWayItWasMeant()
    {
        List<RecipeIngredient> parsed = parse("AddRecipeParts", "core", "Coin", "10");

        assertEquals(1, parsed.size());
        assertEquals("Coin", parsed.get(0).getItemName());
        assertEquals(10, parsed.get(0).getAmount());
    }

    @Test
    void readsAnItemWithoutAnAmountAsOne()
    {
        List<RecipeIngredient> parsed = parse("GunBox recipe", "rgd5", "ingotIron", "3", "gunpowder");

        assertEquals(2, parsed.size());
        assertEquals("ingotIron", parsed.get(0).getItemName());
        assertEquals(1, parsed.get(0).getAmount());
        assertEquals("gunpowder", parsed.get(1).getItemName());
        assertEquals(3, parsed.get(1).getAmount());
    }

    @Test
    void keepsTheIngredientsBeforeAndAfterAMissingAmount()
    {
        List<RecipeIngredient> parsed = parse("GunBox recipe", "m320Ammo", "1", "LeadIngot", "iron", "3", "gunpowder");

        assertEquals(3, parsed.size());
        assertEquals("LeadIngot", parsed.get(0).getItemName());
        assertEquals(1, parsed.get(0).getAmount());
        assertEquals("iron", parsed.get(1).getItemName());
        assertEquals(1, parsed.get(1).getAmount());
        assertEquals("gunpowder", parsed.get(2).getItemName());
        assertEquals(3, parsed.get(2).getAmount());
    }

    private static List<RecipeIngredient> parse(String context, String... values)
    {
        TypeFile file = new TypeFile("recipe_tolerance", EnumType.GUN, new ContentPack("test", Path.of("build", "test-packs", "recipe-tolerance")), List.of());
        return RecipeParser.parseAmountThenItemReferences(values, 1, null, file, context);
    }
}
