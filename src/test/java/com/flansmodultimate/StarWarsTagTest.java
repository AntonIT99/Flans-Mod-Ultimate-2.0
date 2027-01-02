package com.flansmodultimate;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * GitHub runs the tests that read the Star Wars pack in a job of their own, chosen by their tag. Without it, a test runs only where the pack
 * is missing and never checks it.
 */
class StarWarsTagTest
{
    /** Names the pack, or looks through the folders of all packs. */
    private static final Pattern READS_THE_PACK = Pattern.compile("\"[^\"\\n]*wolffstarwars|Path\\.of\\(\"src\"\\)|\\bdefinitionFolders\\(\\)");
    /** Looks through all packs, but only at compiled legacy models, and this pack has none. */
    private static final Set<String> EXEMPT = Set.of("BundledModelLinkageTest.java");
    private static final String TAG = "@Tag(\"starwars\")";

    @Test
    void everyTestThatReadsThePackHasItsTag() throws IOException
    {
        List<String> untagged = new ArrayList<>();
        for (Path root : SourceTree.roots("src/test/java"))
            for (Path file : tests(root))
            {
                String source = Files.readString(file);
                if (READS_THE_PACK.matcher(source).find() && !source.contains(TAG) && !EXEMPT.contains(file.getFileName().toString()))
                    untagged.add(file.toString());
            }
        assertEquals(List.of(), untagged, "These tests read the Star Wars pack and need " + TAG);
    }

    /** The job with the pack does not run the tests of the NPC module. */
    @Test
    void noTestOfTheNpcModuleReadsThePack() throws IOException
    {
        List<String> readers = new ArrayList<>();
        for (Path root : SourceTree.roots("src/npcs/test/java"))
            for (Path file : tests(root))
                if (READS_THE_PACK.matcher(Files.readString(file)).find())
                    readers.add(file.toString());
        assertEquals(List.of(), readers, "These tests would never run with the Star Wars pack on GitHub");
    }

    private static List<Path> tests(Path root) throws IOException
    {
        try (Stream<Path> files = Files.walk(root))
        {
            return files.filter(file -> file.toString().endsWith("Test.java") && !file.endsWith("StarWarsTagTest.java")).toList();
        }
    }
}
