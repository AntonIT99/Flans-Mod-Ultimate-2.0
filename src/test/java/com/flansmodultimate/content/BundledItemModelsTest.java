package com.flansmodultimate.content;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** An item in a paintjob shows the model its override names. Without that model file, the icon is the purple and black square. */
@Tag("starwars")
class BundledItemModelsTest
{
    private static final Pattern OVERRIDE_MODEL = Pattern.compile("\"model\"\\s*:\\s*\"flansmod:([^\"]+)\"");

    private static final List<String> MERGING_FOLDERS = List.of("armorFiles", "guns");

    /** The pack with most merged items. It has a repository of its own, so a checkout may lack it. */
    private static final Path MERGING_PACK = Path.of("src/wolffgermanypack");

    /** An armour piece or gun merged into another one stays registered under its old name, for those that still lie in chests. */
    private static final Pattern REPLACED = Pattern.compile("(?m)^Replaces\\s+(\\S+)");

    @Test
    void everyPaintjobIconHasItsModel() throws IOException
    {
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (Path models : modelFolders())
        {
            try (Stream<Path> files = Files.list(models.resolve("item")))
            {
                for (Path file : files.filter(f -> f.getFileName().toString().endsWith(".json")).toList())
                {
                    Matcher override = OVERRIDE_MODEL.matcher(Files.readString(file));
                    while (override.find())
                    {
                        checked++;
                        if (!Files.exists(models.resolve(override.group(1) + ".json")))
                            missing.add(file + " names " + override.group(1));
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), missing.size() + " icon models are missing:\n" + String.join("\n", missing));
        assertTrue(checked > 0, "no icon model was found");
    }

    @Test
    void everyMergedItemKeepsItsIcon() throws IOException
    {
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (Path models : modelFolders())
        {
            Path content = models.resolve("../../../flans_content").normalize();
            if (!Files.isDirectory(content))
                continue;
            try (Stream<Path> files = Files.walk(content))
            {
                for (Path file : files.filter(f -> Files.isRegularFile(f) && MERGING_FOLDERS.contains(f.getParent().getFileName().toString())).toList())
                {
                    Matcher replaced = REPLACED.matcher(Files.readString(file, StandardCharsets.ISO_8859_1));
                    while (replaced.find())
                    {
                        checked++;
                        if (!Files.exists(models.resolve("item/" + replaced.group(1).toLowerCase(Locale.ROOT) + ".json")))
                            missing.add(file + " replaces " + replaced.group(1));
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), missing.size() + " old names have no icon model:\n" + String.join("\n", missing));
        assumeTrue(checked > 0 || Files.isDirectory(MERGING_PACK), "No pack with merged items in this checkout");
        assertTrue(checked > 0, "no merged item was found");
    }

    private static List<Path> modelFolders() throws IOException
    {
        try (Stream<Path> packs = Files.list(Path.of("src")))
        {
            return packs.map(pack -> pack.resolve("resources/assets/flansmod/models")).filter(models -> Files.isDirectory(models.resolve("item"))).toList();
        }
    }
}
