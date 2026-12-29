package com.flansmodultimate.content;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** An item in a paintjob shows the model its override names. Without that model file, the icon is the purple and black square. */
class BundledItemModelsTest
{
    private static final Pattern OVERRIDE_MODEL = Pattern.compile("\"model\"\\s*:\\s*\"flansmod:([^\"]+)\"");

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

    private static List<Path> modelFolders() throws IOException
    {
        try (Stream<Path> packs = Files.list(Path.of("src")))
        {
            return packs.map(pack -> pack.resolve("resources/assets/flansmod/models")).filter(models -> Files.isDirectory(models.resolve("item"))).toList();
        }
    }
}
