package com.flansmodultimate.content;

import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.util.ResourceUtils;
import com.flansmodultimate.util.TextDecoding;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The conflict solver exists for community packs. Packs this repository publishes must not need it: an ID written twice in one pack
 * loses the second definition, and one written in two packs gives the second a runtime alias. Items share one ID space; teams, player
 * classes and the other itemless types each have their own.
 */
class BundledPackShortNamesTest
{
    private static final Path SOURCES = Path.of("src");
    private static final String CONTENT = "flans_content";
    private static final String DEFINITIONS = "definitions";

    /** One definition file that writes an ID. */
    private record Definition(String pack, Path file)
    {}

    @Test
    void bundledPacksNeverWriteTheSameIdTwice() throws IOException
    {
        Map<String, List<Definition>> byId = new TreeMap<>();
        for (Path definitions : definitionFolders())
        {
            String pack = definitions.getParent().getFileName().toString();
            try (Stream<Path> folders = Files.list(definitions))
            {
                for (Path folder : folders.filter(Files::isDirectory).toList())
                {
                    Optional<EnumType> type = EnumType.getType(folder.getFileName().toString());
                    if (type.isEmpty())
                        continue;
                    String space = type.get().isHasItem() ? "item" : type.get().getIdentifier();
                    try (Stream<Path> files = Files.walk(folder))
                    {
                        for (Path file : files.filter(f -> f.getFileName().toString().endsWith(".txt")).toList())
                        {
                            String id = ResourceUtils.sanitize(shortName(file));
                            if (!id.isBlank())
                                byId.computeIfAbsent(space + " '" + id + "'", ignored -> new ArrayList<>()).add(new Definition(pack, file));
                        }
                    }
                }
            }
        }

        List<String> conflicts = byId.entrySet().stream().filter(entry -> entry.getValue().size() > 1)
            .map(entry -> entry.getKey() + ": " + entry.getValue().stream().map(definition -> definition.file().toString()).toList()).toList();
        assertTrue(conflicts.isEmpty(), conflicts.size() + " IDs are written by several definitions:\n" + String.join("\n", conflicts));
    }

    /** Every {@code flans_content/<pack>/definitions} folder of the source sets and nested pack repositories. */
    private static List<Path> definitionFolders() throws IOException
    {
        List<Path> folders = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(SOURCES, 6))
        {
            for (Path content : paths.filter(path -> path.getFileName().toString().equals(CONTENT) && Files.isDirectory(path)).toList())
            {
                try (Stream<Path> packs = Files.list(content))
                {
                    packs.map(pack -> pack.resolve(DEFINITIONS)).filter(Files::isDirectory).forEach(folders::add);
                }
            }
        }
        return folders;
    }

    /** The last ShortName line wins, and a name split by spaces is joined, as the parser reads it. */
    private static String shortName(Path file) throws IOException
    {
        String value = "";
        for (String line : TextDecoding.readLines(file))
        {
            String[] split = line.trim().split("\\s+");
            if (split.length > 1 && split[0].equalsIgnoreCase("ShortName"))
                value = String.join("", List.of(split).subList(1, split.length));
        }
        return value;
    }
}
