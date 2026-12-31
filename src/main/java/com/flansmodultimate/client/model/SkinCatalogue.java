package com.flansmodultimate.client.model;

import com.flansmodultimate.api.teams.SkinOverrideVariant;
import com.flansmodultimate.client.WebImages;
import com.flansmodultimate.common.species.SkinTexture;
import com.flansmodultimate.common.types.BotType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.platform.PlatformEnvironment;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The player skins that are installed besides those of the species: the ones content packs give their classes and soldiers, and the ones
 * of Custom NPCs. Each is offered to the species it shows. Client only.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SkinCatalogue
{
    private static final String CUSTOM_NPCS = "customnpcs";
    private static final String CUSTOM_NPCS_NAME = "Custom NPCs";
    private static final String CUSTOM_NPCS_FOLDER = "textures/entity";
    /** Folders of Custom NPCs with humans that are not named after them. */
    private static final Set<String> HUMAN_FOLDERS = Set.of("alex_skins", "importantpeople");
    /** Skins in those folders that are none of a human. */
    private static final Set<String> NO_HUMANS = Set.of("dati", "goodbird");
    /** What class skins show when it is no human. They are offered to a species of that name alone. */
    private static final Set<String> MONSTERS = Set.of("arachnid", "creeper", "enderman", "skeleton", "spider", "zombie", "zombiepigman");
    private static final String MALE = "male";
    private static final String FEMALE = "female";

    /**
     * An installed skin.
     *
     * @param texture
     *            see {@link SkinTexture}
     * @param name
     *            what it is called in the lists
     * @param source
     *            the content pack or mod it is from
     * @param gender
     *            {@code male} or {@code female}, or empty when it is not known
     */
    public record Entry(String texture, String name, String source, String gender)
    {
        /** Whether it is known to be the skin of a woman. */
        public boolean female()
        {
            return gender.equals(FEMALE);
        }
    }

    @Nullable
    private static Map<SpeciesType, List<Entry>> found;

    /** The skins offered to a species, by source, gender and name. */
    @SuppressWarnings("java:S2696") // Only the screens ask, on the render thread.
    public static List<Entry> of(@Nullable SpeciesType species)
    {
        if (species == null || !species.isHumanoidBody())
            return List.of();
        if (found == null)
            found = search();
        return found.getOrDefault(species, List.of());
    }

    /** Forgets what was found, so that reloaded resource packs are searched again. */
    static void clear()
    {
        found = null;
    }

    private static Map<SpeciesType, List<Entry>> search()
    {
        Map<SpeciesType, Map<String, Entry>> entries = new HashMap<>();
        PlayerClass.values().forEach(type -> addOverrides(entries, type, type.getSkinOverrideVariants()));
        BotType.values().forEach(type -> addOverrides(entries, type, type.getSkinOverrideVariants()));
        if (PlatformEnvironment.isModLoaded(CUSTOM_NPCS))
            addCustomNpcs(entries);
        Map<SpeciesType, List<Entry>> sorted = new HashMap<>();
        entries.forEach((species, skins) -> sorted.put(species, skins.values().stream()
            .sorted(Comparator.comparing(Entry::source, String.CASE_INSENSITIVE_ORDER).thenComparing(Entry::gender).thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER)).toList()));
        return sorted;
    }

    private static void addOverrides(Map<SpeciesType, Map<String, Entry>> entries, InfoType owner, Collection<SkinOverrideVariant> skins)
    {
        int number = 0;
        for (SkinOverrideVariant skin : skins)
        {
            number++;
            SpeciesType species = speciesOfOverride(skin.name());
            if (skin.texture() == null || species == null)
                continue;
            // Named after the class, since the names of the files were never meant to be read.
            String name = owner.getNameComponent().getString() + (skins.size() > 1 ? " " + number : StringUtils.EMPTY);
            add(entries, species, skin.texture(), new Entry(skin.texture().toString(), name, owner.getContentPack() == null ? StringUtils.EMPTY : owner.getContentPack().getName(), StringUtils.EMPTY));
        }
    }

    private static void addCustomNpcs(Map<SpeciesType, Map<String, Entry>> entries)
    {
        Collection<ResourceLocation> textures = Minecraft.getInstance().getResourceManager()
            .listResources(CUSTOM_NPCS_FOLDER, location -> location.getNamespace().equals(CUSTOM_NPCS) && location.getPath().endsWith(".png")).keySet();
        for (ResourceLocation texture : textures)
        {
            String[] path = texture.getPath().substring(CUSTOM_NPCS_FOLDER.length() + 1).split("/");
            if (path.length != 2)
                continue;
            String file = StringUtils.removeEnd(path[1], ".png");
            SpeciesType species = speciesOfFolder(path[0], file);
            if (species != null)
                add(entries, species, texture, new Entry(texture.toString(), StringUtils.capitalize(file.replace('_', ' ')), CUSTOM_NPCS_NAME, genderOfFolder(path[0])));
        }
    }

    /** The species a class skin shows, or null when it is a monster that no species is named after. */
    @Nullable
    static SpeciesType speciesOfOverride(String name)
    {
        String word = name.toLowerCase(Locale.ROOT).replaceAll("[0-9_]", StringUtils.EMPTY);
        SpeciesType species = named(word);
        return species == null && !MONSTERS.contains(word) ? SpeciesType.human() : species;
    }

    /** The species of a skin of Custom NPCs, whose folders are named as in {@code humanfemale}, or null when none matches. */
    @Nullable
    static SpeciesType speciesOfFolder(String folder, String file)
    {
        if (HUMAN_FOLDERS.contains(folder))
            return NO_HUMANS.contains(file) ? null : SpeciesType.human();
        // The one word ends with the other.
        String word = StringUtils.removeEnd(folder, genderOfFolder(folder));
        return word.equals(folder) ? null : named(word);
    }

    /** Whether the folder is one of men or of women, or empty for neither. */
    static String genderOfFolder(String folder)
    {
        if (folder.endsWith(FEMALE))
            return FEMALE;
        return folder.endsWith(MALE) ? MALE : StringUtils.EMPTY;
    }

    @Nullable
    private static SpeciesType named(String word)
    {
        if (word.equals(SpeciesType.HUMAN))
            return SpeciesType.human();
        return SpeciesType.values().stream().filter(species -> species.isHumanoidBody() && species.getOriginalShortName().toLowerCase(Locale.ROOT).replace("_", StringUtils.EMPTY).equals(word))
            .findFirst().orElse(null);
    }

    private static void add(Map<SpeciesType, Map<String, Entry>> entries, SpeciesType species, ResourceLocation texture, Entry entry)
    {
        Map<String, Entry> known = entries.computeIfAbsent(species, ignored -> new LinkedHashMap<>());
        if (!SkinTexture.of(entry.texture).isEmpty() && !known.containsKey(entry.texture) && isSkin(texture))
            known.put(entry.texture, entry);
    }

    private static boolean isSkin(ResourceLocation texture)
    {
        Resource resource = Minecraft.getInstance().getResourceManager().getResource(texture).orElse(null);
        if (resource == null)
            return false;
        try (InputStream stream = resource.open())
        {
            WebImages.Size size = WebImages.size(stream);
            return size != null && ChosenSkins.isSkin(size.width(), size.height());
        }
        catch (IOException exception)
        {
            return false;
        }
    }

    /** The entry of a texture, or null when it is not offered to the species. */
    @Nullable
    public static Entry find(@Nullable SpeciesType species, String texture)
    {
        return of(species).stream().filter(entry -> entry.texture.equals(texture)).findFirst().orElse(null);
    }
}
