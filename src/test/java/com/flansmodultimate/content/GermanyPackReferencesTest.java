package com.flansmodultimate.content;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Wolff's Germany Pack works without the Classic Packs, which are only an optional dependency, so it uses nothing of theirs.
 */
class GermanyPackReferencesTest
{
    /** The packs have repositories of their own, so a checkout may lack one. */
    private static final Path PACK = Path.of("src/wolffgermanypack/resources");
    private static final Path CLASSIC_PACKS = Path.of("src/officialpacks/resources");

    /** Lines of free text, names of the pack's own, and {@code Primary}, {@code Secondary} and {@code Category}, which name a kind of weapon or part. */
    private static final Set<String> OTHER_KEYS = Set.of("shortname", "name", "namesuffix", "description", "replaces", "primary", "secondary", "category");

    /** A class with this line is left out without the Classic Packs, so it may use anything of theirs. */
    private static final String OPTIONAL_CLASS = "requirespack";
    private static final String TEAM_LINK = "addtoteam";

    @BeforeAll
    static void requirePacks()
    {
        assumeTrue(Files.isDirectory(PACK) && Files.isDirectory(CLASSIC_PACKS), "Wolff's Germany Pack or the Classic Packs are not in this checkout");
    }

    @Test
    void noClassicItemIsUsed() throws IOException
    {
        Set<String> own = shortNames(PACK);
        Set<String> classic = shortNames(CLASSIC_PACKS);
        Set<String> used = new TreeSet<>();
        for (List<String[]> definition : definitions(PACK))
        {
            if (hasKey(definition, OPTIONAL_CLASS))
                continue;
            definition.stream().filter(line -> !OTHER_KEYS.contains(line[0]) && !TEAM_LINK.equals(line[0]) && !isSound(line)).flatMap(line -> Arrays.stream(line).skip(1)).flatMap(value -> Arrays.stream(value.split("[+=,:]")))
                .filter(name -> classic.contains(name) && !own.contains(name)).forEach(used::add);
        }
        assertEquals(Set.of(), used);
    }

    @Test
    void noClassicSoundIsUsed() throws IOException
    {
        Set<String> own = sounds(PACK);
        Set<String> classic = sounds(CLASSIC_PACKS);
        Set<String> used = new TreeSet<>();
        for (List<String[]> definition : definitions(PACK))
            definition.stream().filter(GermanyPackReferencesTest::isSound).flatMap(line -> Arrays.stream(line).skip(1)).filter(name -> classic.contains(name) && !own.contains(name)).forEach(used::add);
        assertEquals(Set.of(), used);
    }

    @Test
    void classesOfClassicTeamsAreOptional() throws IOException
    {
        List<List<String[]>> linked = definitions(PACK).stream().filter(definition -> hasKey(definition, TEAM_LINK)).toList();
        assertFalse(linked.isEmpty(), "no class joins a team of the Classic Packs");
        assertEquals(List.of(), linked.stream().filter(definition -> !hasKey(definition, OPTIONAL_CLASS)).map(definition -> definition.get(0)[1]).toList());
    }

    /** A wrong name would only show as a tank without its skirts. */
    @Test
    void vehicleAttachmentsHaveTheirModelsAndFitTheVehiclesThatCarryThem() throws IOException
    {
        List<List<String[]>> definitions = definitions(PACK);
        List<List<String[]>> attachments = definitions.stream().filter(definition -> hasKey(definition, "modelonvehicle")).toList();
        assertFalse(attachments.isEmpty());
        Set<String> models = new HashSet<>();
        try (Stream<Path> files = Files.walk(PACK.resolveSibling("java")))
        {
            files.forEach(file -> models.add(file.getFileName().toString().toLowerCase(Locale.ROOT)));
        }
        Set<String> pairs = new HashSet<>();
        for (List<String[]> attachment : attachments)
        {
            for (String[] line : attachment.stream().filter(line -> line[0].equals("modelonvehicle")).toList())
            {
                assertTrue(models.contains("model" + line[2].substring(line[2].lastIndexOf('.') + 1) + ".java"), line[2]);
                pairs.add(value(attachment, "shortname") + " at " + value(attachment, "point") + " on " + line[1]);
            }
        }
        for (List<String[]> vehicle : definitions.stream().filter(definition -> hasKey(definition, "setuppart") && !hasKey(definition, "modelonvehicle")).toList())
        {
            for (String[] line : vehicle.stream().filter(line -> line[0].equals("defaultattachment")).toList())
                assertTrue(pairs.contains(line[1] + " at " + value(vehicle, "attachmentpoint") + " on " + value(vehicle, "shortname")), line[1]);
        }
    }

    /** With the same ingredients the crafting table would only ever offer one of them. */
    @Test
    void vehicleAttachmentsHaveRecipesOfTheirOwn() throws IOException
    {
        List<List<String>> recipes = definitions(PACK).stream().filter(definition -> hasKey(definition, "modelonvehicle")).flatMap(List::stream)
            .filter(line -> line[0].equals("shapelessrecipe")).map(line -> Arrays.stream(line).skip(1).sorted().toList()).toList();
        assertFalse(recipes.isEmpty());
        assertEquals(List.of(), recipes.stream().filter(recipe -> Collections.frequency(recipes, recipe) > 1).distinct().toList());
    }

    private static String value(List<String[]> definition, String key)
    {
        return definition.stream().filter(line -> line[0].equals(key)).findFirst().orElseThrow()[1];
    }

    private static boolean isSound(String[] line)
    {
        return line[0].contains("sound");
    }

    private static boolean hasKey(List<String[]> definition, String key)
    {
        return definition.stream().anyMatch(line -> line[0].equals(key));
    }

    private static Set<String> shortNames(Path resources) throws IOException
    {
        Set<String> names = new HashSet<>();
        for (List<String[]> definition : definitions(resources))
            definition.stream().filter(line -> line[0].equals("shortname") || line[0].equals("replaces")).forEach(line -> names.add(line[1]));
        return names;
    }

    private static Set<String> sounds(Path resources) throws IOException
    {
        Set<String> names = new HashSet<>();
        String json = Files.readString(resources.resolve("assets/flansmod/sounds.json"));
        JsonParser.parseString(json).getAsJsonObject().keySet().forEach(name -> names.add(name.toLowerCase(Locale.ROOT)));
        return names;
    }

    /** The lines with a value of every definition, in lower case and split at whitespace. */
    private static List<List<String[]>> definitions(Path resources) throws IOException
    {
        try (Stream<Path> files = Files.walk(resources.resolve("flans_content")))
        {
            List<List<String[]>> result = new ArrayList<>();
            for (Path file : files.filter(path -> path.toString().endsWith(".txt")).toList())
                result.add(Files.readString(file, StandardCharsets.ISO_8859_1).lines().map(line -> line.replaceFirst("//.*", "").trim().toLowerCase(Locale.ROOT).split("\\s+"))
                    .filter(line -> line.length > 1).toList());
            return result;
        }
    }
}
