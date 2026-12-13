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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

class InfoTypeRecipeParsingTest
{
    @TempDir
    static Path configFolder;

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
    void parsesRecipePrefixedRowsAsOneRecipe()
    {
        InfoType type = load(List.of("ShortName test_recipe", "Recipe M minecraft:iron_ingot", "Recipe   M", "Recipe MMM", "Recipe   M", "RecipeOutput 1"));

        assertEquals(List.of("M", "minecraft:iron_ingot"), type.getRecipeTokens());
        assertEquals(' ', type.getRecipeGrid()[0][0]);
        assertEquals('M', type.getRecipeGrid()[0][2]);
        assertEquals('M', type.getRecipeGrid()[1][0]);
        assertEquals('M', type.getRecipeGrid()[2][2]);
    }

    @Test
    void keepsBareRecipeRowsCompatible()
    {
        InfoType type = load(List.of("ShortName test_recipe", "Recipe M minecraft:iron_ingot", "  M", "MMM", "  M"));

        assertEquals(List.of("M", "minecraft:iron_ingot"), type.getRecipeTokens());
        assertEquals(' ', type.getRecipeGrid()[0][0]);
        assertEquals('M', type.getRecipeGrid()[0][2]);
    }

    @Test
    void commentedOutGridRegistersNoRecipe()
    {
        InfoType type = load(List.of("ShortName test_recipe", "Recipe I ingotIron", "//I  ", "// I ", "//  I", "NumGuns 1"));

        assertEquals(List.of(), type.getRecipeTokens());
        assertEquals(' ', type.getRecipeGrid()[0][2]);
    }

    @Test
    void commentAfterFirstRowEndsTheGrid()
    {
        InfoType type = load(List.of("ShortName test_recipe", "Recipe M minecraft:iron_ingot", "MMM", "// shape below", "M M"));

        assertEquals('M', type.getRecipeGrid()[0][0]);
        assertEquals(' ', type.getRecipeGrid()[1][0]);
        assertEquals(' ', type.getRecipeGrid()[2][0]);
    }

    @Test
    void indentedGridDropsItsSharedIndentation()
    {
        InfoType type = load(List.of("ShortName test_recipe", "Recipe I iron C coal", " CIC", " CCC", " CCC"));

        assertEquals('C', type.getRecipeGrid()[0][0]);
        assertEquals('I', type.getRecipeGrid()[0][1]);
        assertEquals('C', type.getRecipeGrid()[2][2]);
    }

    @Test
    void leadingEmptySlotsWithinTheGridAreKept()
    {
        InfoType type = load(List.of("ShortName test_recipe", "Recipe M minecraft:iron_ingot", " M", " M", " M"));

        assertEquals(' ', type.getRecipeGrid()[0][0]);
        assertEquals('M', type.getRecipeGrid()[0][1]);
    }

    @Test
    void symbolsDeclaredOnSeveralRecipeLinesMakeOneRecipe()
    {
        InfoType type = load(List.of("ShortName test_recipe", "Recipe F fiberglass", "Recipe R redstone", "FFF", "FFF", " R "));

        assertEquals(List.of("F", "fiberglass", "R", "redstone"), type.getRecipeTokens());
        assertEquals('F', type.getRecipeGrid()[0][0]);
        assertEquals('F', type.getRecipeGrid()[1][2]);
        assertEquals('R', type.getRecipeGrid()[2][1]);
    }

    private static InfoType load(List<String> lines)
    {
        InfoType type = new InfoType()
        {};
        TypeFile file = new TypeFile("test_recipe", EnumType.GUN, new ContentPack("test", Path.of("build", "test-packs", "recipe-parsing")), lines);
        type.load(file);
        return type;
    }
}
