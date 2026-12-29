package com.flansmodultimate.content;

import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.species.SpeciesBodyKeys;
import com.flansmodultimate.common.species.SpeciesHitbox;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.TypeFile;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Armor of bundled packs that makes its wearer a species must name one its pack has, and leave hiding the body to it. */
class BundledSpeciesTest
{
    /** How far hit boxes may lie apart from the height of the body they are on, in blocks */
    private static final float TOLERANCE = 0.1F;

    @Test
    void bundledArmorNamesASpeciesOfItsPack() throws IOException
    {
        List<String> mistakes = new ArrayList<>();
        for (Path definitions : BundledPackShortNamesTest.definitionFolders())
        {
            Set<String> species = new HashSet<>();
            for (Path file : files(definitions, EnumType.SPECIES))
                species.add(BundledPackShortNamesTest.shortName(file).toLowerCase(Locale.ROOT));
            for (Path file : files(definitions, EnumType.ARMOR))
                for (String[] line : BundledPackShortNamesTest.values(file, "Species"))
                    check(file, line[1], species, mistakes);
        }
        assertTrue(mistakes.isEmpty(), String.join("\n", mistakes));
    }

    private static void check(Path file, String name, Set<String> species, List<String> mistakes) throws IOException
    {
        if (!species.contains(name.toLowerCase(Locale.ROOT)))
            mistakes.add(file + " names the species " + name + ", which its pack does not have");
        if (BundledPackShortNamesTest.values(file, "Invisible").stream().anyMatch(line -> line[1].equalsIgnoreCase("true")))
            mistakes.add(file + " still makes its wearer invisible, although the species hides the body");

        TypeFile type = new TypeFile(file.getFileName().toString(), EnumType.ARMOR, new ContentPack("test", Path.of("build", "test-packs", "bundled-species")),
            Files.readAllLines(file, StandardCharsets.ISO_8859_1));
        int boxes = BundledPackShortNamesTest.values(file, SpeciesHitbox.KEY).size();
        SpeciesBody body = SpeciesBodyKeys.read(type, "BodyHeight", "BodyEyeHeight").applyTo(SpeciesBody.STANDARD);
        if (body.hitboxes().size() != boxes)
            mistakes.add(file + " has a hit box that cannot be read");
        if (boxes > 0 && Math.abs(body.hitHeight() - body.height()) > TOLERANCE)
            mistakes.add(file + " has hit boxes up to " + body.hitHeight() + " blocks on a body of " + body.height());
    }

    private static List<Path> files(Path definitions, EnumType type) throws IOException
    {
        Path folder = definitions.resolve(type.getConfigFolderName());
        if (!Files.isDirectory(folder))
            return List.of();
        try (Stream<Path> files = Files.walk(folder))
        {
            return files.filter(file -> file.getFileName().toString().endsWith(".txt")).toList();
        }
    }
}
