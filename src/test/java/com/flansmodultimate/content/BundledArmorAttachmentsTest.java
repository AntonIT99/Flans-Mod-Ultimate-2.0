package com.flansmodultimate.content;

import com.flansmodultimate.common.types.EnumType;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A class hands out its armour as the creative tab shows it, so it names an attachment only where it differs. Bundled packs must not
 * name one that is missing, that nothing in the class can wear, or that every piece comes with already.
 */
@Tag("starwars")
class BundledArmorAttachmentsTest
{
    private static final Set<String> SLOTS = Set.of("hat", "chest", "legs", "shoes");

    /** Where an attachment goes, whether it has a colour, whether its model sits right on every piece, and the layouts it has an image or model for. */
    private record Attachment(String name, String point, boolean tinted, boolean everywhere, Set<String> layouts)
    {}

    private record Piece(Set<String> points, Set<String> masks, Set<String> layouts, List<String> defaults)
    {
        boolean takes(Attachment attachment)
        {
            return points.contains(attachment.point()) && (attachment.tinted() && masks.contains(attachment.point()) || attachment.everywhere()
                || attachment.layouts().isEmpty() && !attachment.tinted() || attachment.layouts().stream().anyMatch(layouts::contains));
        }

        /** The piece as a merged definition wore it, whose own attachments take the place of the default ones at their point. */
        Piece wearing(List<String> own, Map<String, Attachment> attachments, Path file, List<String> mistakes)
        {
            List<String> worn = new ArrayList<>(defaults);
            for (String name : own.stream().map(BundledArmorAttachmentsTest::lower).toList())
            {
                // A minus names a default the merged piece did not wear.
                if (name.startsWith("-"))
                {
                    if (!worn.remove(name.substring(1)))
                        mistakes.add(file + " replaces a piece without " + name.substring(1) + ", which it does not come with");
                    continue;
                }
                Attachment attachment = attachments.get(name);
                if (attachment == null || !takes(attachment))
                {
                    mistakes.add(file + " replaces a piece that wore " + name + ", which does not exist or does not fit");
                    continue;
                }
                worn.removeIf(other -> attachments.containsKey(other) && attachments.get(other).point().equals(attachment.point()));
                worn.add(name);
            }
            return new Piece(points, masks, layouts, worn);
        }
    }

    @Test
    void bundledPacksNameAttachmentsThatShow() throws IOException
    {
        List<String> mistakes = new ArrayList<>();
        for (Path definitions : BundledPackShortNamesTest.definitionFolders())
        {
            Map<String, Attachment> attachments = readAttachments(definitions);
            Map<String, Piece> pieces = readPieces(definitions, attachments, mistakes);
            for (Path file : files(definitions, EnumType.PLAYER_CLASS))
                checkClass(file, attachments, pieces, mistakes);
        }
        assertTrue(mistakes.isEmpty(), String.join("\n", mistakes));
    }

    /** The game writes recipes only for packs in the Flan folder. Bundled packs ship theirs, in the folder and notation of each Minecraft version. */
    @Test
    void bundledAttachmentsShipTheirRecipe() throws IOException
    {
        List<String> mistakes = new ArrayList<>();
        for (Path definitions : BundledPackShortNamesTest.definitionFolders())
            for (Path file : files(definitions, EnumType.ARMOR_ATTACHMENT))
                for (String[] recipe : BundledPackShortNamesTest.values(file, "ShapelessRecipe"))
                {
                    checkRecipe(file, definitions.resolveSibling("data/flansmod/recipes"), "item", recipe, mistakes);
                    checkRecipe(file, definitions.resolveSibling("data/flansmod/recipe"), "id", recipe, mistakes);
                }
        assertTrue(mistakes.isEmpty(), String.join("\n", mistakes));
    }

    private static void checkRecipe(Path definition, Path folder, String resultKey, String[] recipe, List<String> mistakes) throws IOException
    {
        String name = lower(BundledPackShortNamesTest.shortName(definition));
        Path file = folder.resolve(name + "_shapeless.json");
        if (!Files.isRegularFile(file))
        {
            mistakes.add(definition + " has a recipe, but " + file + " is missing");
            return;
        }
        JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        List<String> ingredients = new ArrayList<>();
        json.getAsJsonArray("ingredients").forEach(ingredient -> ingredients.add(ingredient.getAsJsonObject().get("item").getAsString()));
        List<String> expected = Stream.of(recipe).skip(1).map(item -> "minecraft:" + lower(item)).toList();
        if (!ingredients.equals(expected) || !json.getAsJsonObject("result").get(resultKey).getAsString().equals("flansmod:" + name))
            mistakes.add(file + " differs from the recipe in " + definition);
    }

    private static Map<String, Attachment> readAttachments(Path definitions) throws IOException
    {
        Map<String, Attachment> attachments = new HashMap<>();
        for (Path file : files(definitions, EnumType.ARMOR_ATTACHMENT))
        {
            Set<String> layouts = words(file, "Patch");
            layouts.addAll(words(file, "ModelOffset"));
            layouts.addAll(words(file, "ModelOnLayout"));
            String name = lower(BundledPackShortNamesTest.shortName(file));
            boolean everywhere = !words(file, "Model").isEmpty() && words(file, "ModelOffset").isEmpty();
            attachments.put(name, new Attachment(name, words(file, "Point").stream().findFirst().orElse(""), !words(file, "Tint").isEmpty(), everywhere, layouts));
        }
        return attachments;
    }

    private static Map<String, Piece> readPieces(Path definitions, Map<String, Attachment> attachments, List<String> mistakes) throws IOException
    {
        Map<String, Piece> pieces = new HashMap<>();
        for (Path file : files(definitions, EnumType.ARMOR))
        {
            Set<String> layouts = new HashSet<>();
            for (String[] line : BundledPackShortNamesTest.values(file, "AttachmentLayout"))
                List.of(line).subList(1, line.length).forEach(layout -> layouts.add(lower(layout)));
            Set<String> general = Set.copyOf(layouts);
            Map<String, Set<String>> byPaintjob = new HashMap<>();
            for (String[] line : BundledPackShortNamesTest.values(file, "PaintjobLayout"))
                List.of(line).subList(2, line.length).forEach(layout -> byPaintjob.computeIfAbsent(lower(line[1]), unused -> new HashSet<>()).add(lower(layout)));
            byPaintjob.values().forEach(layouts::addAll);
            List<String> defaults = BundledPackShortNamesTest.values(file, "DefaultAttachment").stream().map(line -> lower(line[1])).toList();
            Piece piece = new Piece(words(file, "AttachmentPoint"), words(file, "TintMask"), layouts, defaults);
            Set<String> named = new HashSet<>(defaults);
            named.addAll(words(file, "PaintedAttachment"));
            for (String name : named)
                if (!attachments.containsKey(name) || !piece.takes(attachments.get(name)))
                    mistakes.add(file + " comes with " + name + ", which does not exist or does not fit");
            for (String[] line : BundledPackShortNamesTest.values(file, "DefaultAttachment"))
            {
                Set<String> shown = line.length > 2 ? byPaintjob.getOrDefault(lower(line[2]), general) : general;
                Attachment attachment = attachments.get(lower(line[1]));
                if (attachment != null && piece.takes(attachment) && !new Piece(piece.points(), piece.masks(), shown, defaults).takes(attachment))
                    mistakes.add(file + " comes with " + lower(line[1]) + " in a paintjob that has no layout for it");
            }
            if (!words(file, "PaintedAttachment").isEmpty() && words(file, "BareTint").isEmpty())
                mistakes.add(file + " has no BareTint, so its painted color stays when the attachment is taken off");
            pieces.put(lower(BundledPackShortNamesTest.shortName(file)), piece);
            for (String[] line : BundledPackShortNamesTest.values(file, "Replaces"))
                pieces.put(lower(line[1]), piece.wearing(List.of(line).subList(Math.min(3, line.length), line.length), attachments, file, mistakes));
        }
        return pieces;
    }

    private static void checkClass(Path file, Map<String, Attachment> attachments, Map<String, Piece> pieces, List<String> mistakes) throws IOException
    {
        List<Piece> worn = new ArrayList<>();
        for (String slot : SLOTS)
            BundledPackShortNamesTest.values(file, slot).forEach(line -> addPiece(line[1], pieces, worn));
        for (String key : List.of("ArmourVariant", "ArmourOption"))
            for (String[] line : BundledPackShortNamesTest.values(file, key))
                for (String word : line)
                    if (word.contains("=") && SLOTS.contains(lower(word.substring(0, word.indexOf('=')))))
                        addPiece(word.substring(word.indexOf('=') + 1), pieces, worn);
        // A class without armour of its own wears that of its team.
        if (worn.isEmpty())
            return;
        for (String name : words(file, "ArmourAttachment"))
        {
            Attachment attachment = attachments.get(name);
            List<Piece> takers = attachment == null ? List.of() : worn.stream().filter(piece -> piece.takes(attachment)).toList();
            if (takers.isEmpty())
                mistakes.add(file + " names " + name + ", which does not exist or fits nothing the class wears");
            else if (takers.stream().allMatch(piece -> piece.defaults().contains(name)))
                mistakes.add(file + " names " + name + ", which everything it fits comes with already");
        }
    }

    private static void addPiece(String reference, Map<String, Piece> pieces, List<Piece> worn)
    {
        Piece piece = pieces.get(lower(reference.split("[@+]")[0]));
        if (piece != null)
            worn.add(piece);
    }

    /** The first value of every line with that key, in lower case. */
    private static Set<String> words(Path file, String key) throws IOException
    {
        Set<String> words = new HashSet<>();
        BundledPackShortNamesTest.values(file, key).forEach(line -> words.add(lower(line[1])));
        return words;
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

    private static String lower(String name)
    {
        return name.toLowerCase(Locale.ROOT);
    }
}
