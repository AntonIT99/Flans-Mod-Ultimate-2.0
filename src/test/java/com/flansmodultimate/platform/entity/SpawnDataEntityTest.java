package com.flansmodultimate.platform.entity;

import com.flansmodultimate.SourceTree;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SpawnDataEntityTest
{
    private static final Pattern PLAIN_BASE = Pattern.compile("class \\w+ extends FlanEntity implements [^{]*\\bSpawnDataEntity\\b");

    /** Only the bases with a spawn packet of their own send the extra data on every version; {@link FlanEntity} drops it silently. */
    @Test
    void entitiesWithSpawnDataUseABaseThatSendsIt() throws IOException
    {
        List<String> silent = new ArrayList<>();
        for (Path root : SourceTree.roots("src/main/java"))
        {
            try (Stream<Path> files = Files.walk(root))
            {
                for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList())
                {
                    if (PLAIN_BASE.matcher(Files.readString(file)).find())
                        silent.add(SourceTree.logicalPath(file));
                }
            }
        }
        assertTrue(silent.isEmpty(), "Extend FlanSpawnEntity instead of FlanEntity:\n" + String.join("\n", silent));
    }
}
