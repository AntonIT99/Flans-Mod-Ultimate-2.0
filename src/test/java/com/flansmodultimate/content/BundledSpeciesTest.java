package com.flansmodultimate.content;

import com.flansmodultimate.common.species.SpeciesBody;
import com.flansmodultimate.common.species.SpeciesBodyKeys;
import com.flansmodultimate.common.species.SpeciesHitbox;
import com.flansmodultimate.common.species.SpeciesLook;
import com.flansmodultimate.common.species.SpeciesOptions;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.util.ResourceUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
 * Armor of bundled packs that makes its wearer a species must name one its pack has, and leave hiding the body to it. The looks a
 * species offers must have their textures.
 */
@Tag("starwars")
class BundledSpeciesTest
{
    /** How far hit boxes may lie apart from the height of the body they are on, in blocks */
    private static final float TOLERANCE = 0.1F;
    /**
     * Bodies that collide lower than they are on purpose, by the lower case name of their armor or species, with the height of their model in blocks: the Basilisk fits
     * through gates three blocks high, but is hit up to the tips of its wings.
     */
    private static final Map<String, Float> TALLER_THAN_THEY_COLLIDE = Map.of("basiliskdroidchassis", 5F);
    private static final Path SKINS = Path.of("assets", "flansmod", "textures", "skins");
    private static final int SKIN_WIDTH = 64;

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
            {
                for (String[] line : BundledPackShortNamesTest.values(file, "Species"))
                    check(file, line[1], species, mistakes);
                for (String[] line : BundledPackShortNamesTest.values(file, "SpeciesModel"))
                    checkSpeciesModel(file, line, species, definitions.getParent().getParent().getParent().resolveSibling("java"), mistakes);
            }
        }
        assertTrue(mistakes.isEmpty(), String.join("\n", mistakes));
    }

    /** A species or look a class names in vain is only logged in the game. */
    @Test
    void bundledClassesNameSpeciesAndLooksOfTheirPack() throws IOException
    {
        List<String> mistakes = new ArrayList<>();
        for (Path definitions : BundledPackShortNamesTest.definitionFolders())
        {
            Map<String, Set<String>> looks = new HashMap<>();
            looks.put(SpeciesType.HUMAN, new HashSet<>());
            Set<String> sets = new HashSet<>();
            for (Path file : files(definitions, EnumType.SPECIES))
                BundledPackShortNamesTest.values(file, "OptionSet").forEach(set -> sets.add(set[1].toLowerCase(Locale.ROOT)));
            for (Path file : files(definitions, EnumType.SPECIES))
                for (String[] skin : BundledPackShortNamesTest.values(file, "Skin"))
                    looks.computeIfAbsent(BundledPackShortNamesTest.shortName(file).toLowerCase(Locale.ROOT), name -> new HashSet<>()).add(skin[1].toLowerCase(Locale.ROOT));
            for (Path file : files(definitions, EnumType.ARMOR))
                for (String[] line : BundledPackShortNamesTest.values(file, "Species"))
                    looks.computeIfAbsent(line[1].toLowerCase(Locale.ROOT), name -> new HashSet<>()).add(BundledPackShortNamesTest.shortName(file).toLowerCase(Locale.ROOT));
            for (Path file : files(definitions, EnumType.PLAYER_CLASS))
                for (String[] line : BundledPackShortNamesTest.values(file, "Species"))
                    checkClass(file, line, looks.get(line[1].toLowerCase(Locale.ROOT)), sets, mistakes);
        }
        assertTrue(mistakes.isEmpty(), String.join("\n", mistakes));
    }

    private static void checkClass(Path file, String[] line, @Nullable Set<String> looks, Set<String> sets, List<String> mistakes)
    {
        if (looks == null)
        {
            mistakes.add(file + " names the species " + line[1] + ", which its pack does not have");
            return;
        }
        for (int i = line.length > 2 && StringUtils.isNumeric(line[2]) ? 3 : 2; i < line.length; i++)
            if (line[i].contains("="))
            {
                if (!sets.contains(StringUtils.substringBefore(line[i], "=").toLowerCase(Locale.ROOT)) || SpeciesOptions.parseChance(StringUtils.substringAfter(line[i], "=")) == null)
                    mistakes.add(file + " has the entry " + line[i] + ", which is no chance of an option set");
            }
            else if (!looks.contains(line[i].toLowerCase(Locale.ROOT)))
                mistakes.add(file + " names the look " + line[i] + ", which the species " + line[1] + " does not have");
    }

    private static void check(Path file, String name, Set<String> species, List<String> mistakes) throws IOException
    {
        if (!species.contains(name.toLowerCase(Locale.ROOT)))
            mistakes.add(file + " names the species " + name + ", which its pack does not have");
        if (BundledPackShortNamesTest.values(file, "Invisible").stream().anyMatch(line -> line[1].equalsIgnoreCase("true")))
            mistakes.add(file + " still makes its wearer invisible, although the species hides the body");

        TypeFile type = new TypeFile(file.getFileName().toString(), EnumType.ARMOR, new ContentPack("test", Path.of("build", "test-packs", "bundled-species")),
            Files.readAllLines(file, StandardCharsets.ISO_8859_1));
        checkHitboxes(file, SpeciesBodyKeys.read(type, "BodyHeight", "BodyEyeHeight").applyTo(SpeciesBody.STANDARD), mistakes);
    }

    private static void checkSpeciesModel(Path file, String[] line, Set<String> species, Path sources, List<String> mistakes)
    {
        for (String name : line[1].split(","))
            if (!species.contains(name.toLowerCase(Locale.ROOT)))
                mistakes.add(file + " has a model for the species " + name + ", which its pack does not have");
        checkModel(file, line[2], sources, mistakes);
    }

    private static void checkHitboxes(Path file, SpeciesBody body, List<String> mistakes) throws IOException
    {
        int boxes = BundledPackShortNamesTest.values(file, SpeciesHitbox.KEY).size();
        if (body.hitboxes().size() != boxes)
            mistakes.add(file + " has a hit box that cannot be read");
        float height = TALLER_THAN_THEY_COLLIDE.getOrDefault(BundledPackShortNamesTest.shortName(file).toLowerCase(Locale.ROOT), body.height());
        if (boxes > 0 && Math.abs(body.hitHeight() - height) > TOLERANCE)
            mistakes.add(file + " has hit boxes up to " + body.hitHeight() + " blocks on a body of " + height);
    }

    @Test
    void bundledSpeciesHaveEverythingTheyOffer() throws IOException
    {
        List<String> mistakes = new ArrayList<>();
        Map<String, SpeciesOptions> read = new HashMap<>();
        Map<String, Path> files = new HashMap<>();
        for (Path definitions : BundledPackShortNamesTest.definitionFolders())
        {
            Path skins = definitions.getParent().getParent().getParent().resolve(SKINS);
            Set<String> attachments = new HashSet<>();
            for (Path file : files(definitions, EnumType.ARMOR_ATTACHMENT))
                attachments.add(BundledPackShortNamesTest.shortName(file).toLowerCase(Locale.ROOT));
            for (Path file : files(definitions, EnumType.SPECIES))
            {
                TypeFile type = new TypeFile(file.getFileName().toString(), EnumType.SPECIES, new ContentPack("test", Path.of("build", "test-packs", "bundled-species")),
                    Files.readAllLines(file, StandardCharsets.ISO_8859_1));
                SpeciesOptions options = SpeciesOptions.read(type, ResourceUtils::sanitize);
                checkRead(file, options, mistakes);
                checkHitboxes(file, SpeciesBodyKeys.read(type, "Height", "EyeHeight").applyTo(SpeciesBody.STANDARD), mistakes);
                checkTextures(file, options, skins, attachments, mistakes);
                checkModels(file, definitions.getParent().getParent().getParent().resolveSibling("java"), mistakes);
                String name = BundledPackShortNamesTest.shortName(file).toLowerCase(Locale.ROOT);
                read.put(name, options);
                files.put(name, file);
            }
        }
        read.forEach((name, options) -> checkChoices(files.get(name), options, options.resolve(read::get), mistakes));
        assertTrue(mistakes.isEmpty(), String.join("\n", mistakes));
    }

    /** Lines the parser leaves out are only logged in the game. */
    private static void checkRead(Path file, SpeciesOptions options, List<String> mistakes) throws IOException
    {
        int groups = BundledPackShortNamesTest.values(file, "OptionGroup").size();
        int entries = BundledPackShortNamesTest.values(file, "Option").size();
        int colours = BundledPackShortNamesTest.values(file, "OptionColor").size();
        if (options.groups().size() != groups || options.groups().stream().mapToInt(group -> group.entries().size()).sum() != entries
            || options.groups().stream().mapToInt(group -> group.colours().size()).sum() != colours)
            mistakes.add(file + " has option lines that cannot be read or are there twice");
    }

    private static void checkTextures(Path file, SpeciesOptions options, Path skins, Set<String> attachments, List<String> mistakes) throws IOException
    {
        for (SpeciesOptions.Group group : options.groups())
        {
            for (SpeciesOptions.Entry entry : group.entries().values())
            {
                checkTexture(file, skins, entry.skinLayer(), true, mistakes);
                checkTexture(file, skins, entry.modelLayer(), false, mistakes);
                if (!entry.attachment().isEmpty() && !attachments.contains(entry.attachment().toLowerCase(Locale.ROOT)))
                    mistakes.add(file + " wears the attachment " + entry.attachment() + ", which its pack does not have");
            }
        }
        Set<String> names = new HashSet<>();
        for (String[] skin : BundledPackShortNamesTest.values(file, "Skin"))
            names.add(skin[1]);
        List<String[]> looks = new ArrayList<>(BundledPackShortNamesTest.values(file, "Skin"));
        for (String[] skin : BundledPackShortNamesTest.values(file, "FemaleSkin"))
        {
            looks.add(skin);
            if (!names.contains(skin[1]))
                mistakes.add(file + " has a skin of women with the name " + skin[1] + ", which no other skin has");
        }
        // The texture of a body of its own has the layout of the model.
        boolean free = BundledPackShortNamesTest.values(file, "Body").stream().anyMatch(line -> line[1].equalsIgnoreCase("Free"));
        for (String[] skin : looks)
        {
            checkTexture(file, skins, skin[2], !free, mistakes);
            checkTexture(file, skins, skin.length > 3 ? skin[3] : "", false, mistakes);
        }
        for (String[] body : BundledPackShortNamesTest.values(file, "FemaleBody"))
            for (int i = 2; i < body.length; i++)
                checkTexture(file, skins, SpeciesLook.NONE.equals(body[i]) ? "" : body[i], i != 3, mistakes);
    }

    private static void checkModels(Path file, Path sources, List<String> mistakes) throws IOException
    {
        for (String key : List.of("Model", "FemaleModel"))
        {
            for (String[] model : BundledPackShortNamesTest.values(file, key))
                checkModel(file, model[1], sources, mistakes);
        }
    }

    private static void checkModel(Path file, String model, Path sources, List<String> mistakes)
    {
        Path source = sources.resolve(Path.of("com", "flansmod", "client", "model", StringUtils.replaceOnce(model, ".", "/Model") + ".java"));
        if (!Files.isRegularFile(source))
            mistakes.add(file + " has no model " + source);
    }

    private static void checkTexture(Path file, Path skins, String name, boolean skin, List<String> mistakes) throws IOException
    {
        if (name.isEmpty())
            return;
        Path texture = skins.resolve(ResourceUtils.sanitize(name) + ".png");
        BufferedImage image = Files.isRegularFile(texture) ? ImageIO.read(texture.toFile()) : null;
        if (image == null)
            mistakes.add(file + " has no texture " + texture);
        else if (skin && (image.getWidth() != image.getHeight() || image.getWidth() % SKIN_WIDTH != 0))
            mistakes.add(texture + " does not have the size of a skin");
    }

    private static void checkChoices(Path file, SpeciesOptions options, SpeciesOptions whole, List<String> mistakes)
    {
        for (SpeciesOptions.Group group : options.groups())
        {
            SpeciesOptions.Group resolved = whole.group(group.name());
            if (resolved == null)
                mistakes.add(file + " has nothing to offer in the group " + group.name());
            else if (!resolved.usual().isNothing()
                && (!resolved.entries().containsKey(resolved.usual().name()) || !resolved.usual().colour().isEmpty() && !resolved.colours().containsKey(resolved.usual().colour())))
                mistakes.add(file + " has the default " + resolved.usual() + " in the group " + group.name() + ", which is not there");
            else if (resolved.entries().values().stream().flatMap(entry -> entry.hides().stream()).anyMatch(hidden -> whole.group(hidden) == null))
                mistakes.add(file + " hides a group it does not have with " + group.name());
        }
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
