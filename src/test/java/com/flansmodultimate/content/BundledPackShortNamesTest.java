package com.flansmodultimate.content;

import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.util.ResourceUtils;
import com.flansmodultimate.util.TextDecoding;
import org.junit.jupiter.api.Tag;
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
 * classes and the other itemless types each have their own. Items also claim the IDs of the pieces merged into them.
 */
@Tag("starwars")
class BundledPackShortNamesTest
{
    private static final Path SOURCES = Path.of("src");
    private static final String CONTENT = "flans_content";
    private static final String DEFINITIONS = "definitions";
    private static final Path PAINTJOB_ORDER = SOURCES.resolve("test/resources/armor-paintjobs.txt");

    /** One definition file that writes an ID. */
    private record Definition(String pack, Path file)
    {}

    /** The split lines of a file. */
    private record Words(Path file, List<String[]> lines)
    {}

    /** The last file read, as the checks ask for one key of a file after the other. All files together would not fit into memory. */
    private static Words last = new Words(Path.of(""), List.of());
    private static List<Path> folders;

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
                            if (type.get() == EnumType.ARMOR || type.get() == EnumType.GUN)
                                for (String[] replaced : values(file, "Replaces"))
                                    byId.computeIfAbsent(space + " '" + ResourceUtils.sanitize(replaced[1]) + "'", ignored -> new ArrayList<>()).add(new Definition(pack, file));
                        }
                    }
                }
            }
        }

        List<String> conflicts = byId.entrySet().stream().filter(entry -> entry.getValue().size() > 1)
            .map(entry -> entry.getKey() + ": " + entry.getValue().stream().map(definition -> definition.file().toString()).toList()).toList();
        assertTrue(conflicts.isEmpty(), conflicts.size() + " IDs are written by several definitions:\n" + String.join("\n", conflicts));
    }

    /**
     * Pieces in worlds keep the number of their paintjob, so {@code armor-paintjobs.txt} records the order and new paintjobs go to the end
     * of a definition and of its record. Pieces from before a merge are given the paintjob their name stood for.
     */
    @Test
    void armourKeepsTheOrderOfItsPaintjobs() throws IOException
    {
        Map<String, String> recorded = new TreeMap<>();
        for (String line : Files.readAllLines(PAINTJOB_ORDER))
            recorded.put(line.substring(0, line.indexOf(':')), line.substring(line.indexOf(':') + 1).trim());
        List<String> mistakes = new ArrayList<>();
        for (Path definitions : definitionFolders())
        {
            Path folder = definitions.resolve(EnumType.ARMOR.getConfigFolderName());
            if (!Files.isDirectory(folder))
                continue;
            try (Stream<Path> files = Files.walk(folder))
            {
                for (Path file : files.filter(f -> f.getFileName().toString().endsWith(".txt")).toList())
                    checkPaintjobs(file, recorded, mistakes);
            }
        }
        assertTrue(mistakes.isEmpty(), String.join("\n", mistakes));
    }

    private static void checkPaintjobs(Path file, Map<String, String> recorded, List<String> mistakes) throws IOException
    {
        List<String> added = Stream.concat(values(file, "Paintjob").stream(), values(file, "AdvPaintJob").stream()).map(values -> values[1]).toList();
        List<String> names = new ArrayList<>(added);
        values(file, "PaintjobName").forEach(values -> names.add(values[1]));
        // A default paintjob without a name is found by its texture, as in PaintableType#findPaintjob
        values(file, "ArmourTexture").forEach(values -> names.add(values[1]));
        for (String[] replaced : values(file, "Replaces"))
            if (replaced.length > 2 && !names.contains(replaced[2]))
                mistakes.add(file + " replaces " + replaced[1] + " with the unknown paintjob " + replaced[2]);
        String id = ResourceUtils.sanitize(shortName(file));
        if (!recorded.getOrDefault(id, "").equals(String.join(" ", added)))
            mistakes.add(file + " has the paintjobs " + added + ", but " + PAINTJOB_ORDER + " records " + recorded.get(id));
    }

    private static List<String[]> lines(Path file) throws IOException
    {
        if (!last.file().equals(file))
            last = new Words(file, TextDecoding.readLines(file).stream().map(line -> line.trim().split("\\s+")).toList());
        return last.lines();
    }

    /** The words of every line with that key, the key included. */
    static List<String[]> values(Path file, String key) throws IOException
    {
        return lines(file).stream().filter(split -> split.length > 1 && split[0].equalsIgnoreCase(key)).toList();
    }

    /** Every {@code flans_content/<pack>/definitions} folder of the source sets and nested pack repositories. */
    static List<Path> definitionFolders() throws IOException
    {
        if (folders != null)
            return folders;
        List<Path> found = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(SOURCES, 6))
        {
            for (Path content : paths.filter(path -> path.getFileName().toString().equals(CONTENT) && Files.isDirectory(path)).toList())
            {
                try (Stream<Path> packs = Files.list(content))
                {
                    packs.map(pack -> pack.resolve(DEFINITIONS)).filter(Files::isDirectory).forEach(found::add);
                }
            }
        }
        folders = List.copyOf(found);
        return folders;
    }

    /** The last ShortName line wins, and a name split by spaces is joined, as the parser reads it. */
    static String shortName(Path file) throws IOException
    {
        String value = "";
        for (String[] split : lines(file))
        {
            if (split.length > 1 && split[0].equalsIgnoreCase("ShortName"))
                value = String.join("", List.of(split).subList(1, split.length));
        }
        return value;
    }
}
