package com.flansmodultimate.common.guns.parts;

import com.flansmodultimate.common.recipe.RecipeDataCompatibility;
import com.flansmodultimate.common.recipe.RecipeDataCompatibility.Format;
import com.flansmodultimate.platform.entity.EntityTestBootstrap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The recipes that make the lightsabers of the Star Wars pack obtainable in survival. The pack is a repository of its own, which not every checkout holds. */
@Tag("starwars")
class StarWarsLightsaberRecipesTest
{
    private static final Path PACK = Path.of("src", "wolffstarwarspack", "resources", "flans_content", "wolffstarwars");
    private static final Path DATA = PACK.resolve("data/flansmod");
    private static final Set<String> WEAPONS = Set.of("flansmod:lightsaber", "flansmod:lightsaberdouble");

    private static Map<String, JsonObject> legacy;
    private static Map<String, JsonObject> modern;

    @BeforeAll
    static void readRecipes() throws ReflectiveOperationException, IOException
    {
        assumeTrue(Files.isDirectory(PACK));
        EntityTestBootstrap.initialize();
        legacy = readFolder("recipes");
        modern = readFolder("recipe");
    }

    private static Map<String, JsonObject> readFolder(String folder) throws IOException
    {
        Map<String, JsonObject> found = new TreeMap<>();
        try (Stream<Path> files = Files.list(DATA.resolve(folder)))
        {
            for (Path file : files.toList())
                found.put(file.getFileName().toString(), JsonParser.parseString(Files.readString(file)).getAsJsonObject());
        }
        return found;
    }

    /** What is accepted for each item that the recipe takes. */
    private static List<Set<String>> ingredients(JsonObject recipe)
    {
        List<Set<String>> ingredients = new ArrayList<>();
        if (recipe.has("ingredients"))
            recipe.getAsJsonArray("ingredients").forEach(ingredient -> ingredients.add(choices(ingredient)));
        else
            for (JsonElement row : recipe.getAsJsonArray("pattern"))
                row.getAsString().chars().filter(key -> key != ' ').forEach(key -> ingredients.add(choices(recipe.getAsJsonObject("key").get(Character.toString(key)))));
        return ingredients;
    }

    private static Set<String> choices(JsonElement ingredient)
    {
        Set<String> choices = new HashSet<>();
        if (ingredient instanceof JsonArray list)
            list.forEach(choice -> choices.addAll(choices(choice)));
        else
            choices.add(ingredient.getAsJsonObject().get("item").getAsString());
        return choices;
    }

    private static String result(JsonObject modernRecipe)
    {
        return modernRecipe.getAsJsonObject("result").get("id").getAsString();
    }

    private static boolean isObtainable(String item, Set<String> made)
    {
        return made.contains(item) || item.startsWith("minecraft:");
    }

    private static List<String> definition(Path file) throws IOException
    {
        return Files.readAllLines(file).stream().map(String::trim).toList();
    }

    private static String value(List<String> definition, String key)
    {
        return definition.stream().filter(line -> line.startsWith(key + " ")).findFirst().orElseThrow().substring(key.length() + 1).trim().toLowerCase(Locale.ROOT);
    }

    private static List<List<String>> definitions(String folder, String line) throws IOException
    {
        List<List<String>> found = new ArrayList<>();
        try (Stream<Path> files = Files.list(PACK.resolve("definitions").resolve(folder)))
        {
            for (Path file : files.sorted().toList())
            {
                List<String> definition = definition(file);
                if (definition.stream().anyMatch(other -> other.startsWith(line)))
                    found.add(definition);
            }
        }
        return found;
    }

    @Test
    void bothVersionsHaveTheSameRecipes()
    {
        assertFalse(legacy.isEmpty());
        assertEquals(legacy.keySet(), modern.keySet());
        legacy.forEach((name, recipe) ->
        {
            JsonObject expected = RecipeDataCompatibility.convert(recipe, Format.MODERN).orElseThrow();
            JsonObject actual = modern.get(name).deepCopy();
            JsonElement tag = expected.getAsJsonObject("result").remove("nbt");
            JsonElement components = actual.getAsJsonObject("result").remove("components");
            assertEquals(tag, components == null ? null : components.getAsJsonObject().get("minecraft:custom_data"), name);
            assertEquals(expected, actual, name);
        });
    }

    @Test
    void everythingForALightsaberCanBeMade() throws IOException
    {
        Set<String> wanted = new HashSet<>(WEAPONS);
        for (String folder : List.of("attachments", "blocks"))
            for (List<String> definition : definitions(folder, folder.equals("blocks") ? "Drops saberCrystal" : "PartSlot "))
                wanted.add("flansmod:" + value(definition, "ShortName"));
        for (List<String> definition : definitions("blocks", "Opens PartWorkbench"))
            wanted.add("flansmod:" + value(definition, "ShortName"));

        // Raw coaxium is mined, then crafted into vials. Stormglass and kyber crystals are found on planets.
        Set<String> mined = new HashSet<>();
        for (String source : List.of("coaxiumOre", "stormglass", "kyberCrystalBlue", "kyberCrystalGreen", "kyberCrystalPurple", "kyberCrystalRed"))
            for (List<String> block : definitions("blocks", "ShortName " + source))
                mined.add("flansmod:" + value(block, "Drops").split(" ")[0]);
        Set<String> made = new HashSet<>(mined);
        while (modern.values().stream().anyMatch(recipe -> ingredients(recipe).stream().allMatch(choices -> choices.stream().anyMatch(item -> isObtainable(item, made))) && made.add(result(recipe))))
            assertTrue(made.size() <= modern.size() + mined.size());
        // The starship parts share the recipe folder.
        for (List<String> part : definitions("parts", "ShortName "))
            assertTrue(made.remove("flansmod:" + value(part, "ShortName")), value(part, "ShortName"));
        assertEquals(wanted, made);
    }

    @Test
    void recipesNameItemsOfThisMinecraftVersion()
    {
        modern.forEach((name, recipe) -> ingredients(recipe).stream().flatMap(Set::stream).filter(item -> item.startsWith("minecraft:"))
            .forEach(item -> assertTrue(BuiltInRegistries.ITEM.containsKey(ResourceLocation.tryParse(item)), name + ": " + item)));
    }

    /** A crafted lightsaber is an empty hilt core. Without that data it would come with all parts of the default one. */
    @Test
    void aCraftedLightsaberHasNoParts()
    {
        JsonObject core = JsonParser.parseString("{\"" + WeaponParts.NBT_PARTS + "\": {}}").getAsJsonObject();
        for (JsonObject recipe : legacy.values())
        {
            JsonObject result = recipe.getAsJsonObject("result");
            assertEquals(WEAPONS.contains(result.get("item").getAsString()) ? core : null, result.get("nbt"));
        }
    }

    @Test
    void crystalBlocksGiveBackWhatTheyAreMadeOf() throws IOException
    {
        List<List<String>> blocks = definitions("blocks", "Drops saberCrystal");
        Set<String> crystals = new HashSet<>();
        for (List<String> crystal : definitions("attachments", "PartSlot crystal"))
            crystals.add(value(crystal, "ShortName"));
        assertEquals(crystals, blocks.stream().map(block -> value(block, "Drops").split(" ")[0]).collect(Collectors.toSet()));
        assertEquals(2 * crystals.size(), blocks.size(), "each colour has grown crystals and a full block");
        for (List<String> block : blocks)
        {
            String[] drops = value(block, "Drops").split(" ");
            String name = "flansmod:" + value(block, "ShortName");
            JsonObject recipe = modern.values().stream().filter(other -> result(other).equals(name)).findFirst().orElseThrow();
            long taken = ingredients(recipe).stream().filter(Set.of("flansmod:" + drops[0])::equals).count();
            assertEquals(drops.length > 1 ? Integer.parseInt(drops[1]) : 1, taken, name);
        }
    }

    @Test
    void theRecipeBookLearnsEveryRecipe() throws IOException
    {
        for (String folder : List.of("advancements/recipes", "advancement/recipes"))
        {
            Map<String, JsonObject> unlocks = readFolder(folder);
            assertEquals(legacy.keySet(), unlocks.keySet());
            unlocks.forEach((name, unlock) -> assertEquals("flansmod:" + name.replace(".json", ""), unlock.getAsJsonObject("rewards").getAsJsonArray("recipes").get(0).getAsString()));
        }
    }
}
