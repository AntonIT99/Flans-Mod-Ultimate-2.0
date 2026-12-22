package com.wolffsmod.npcs.presets;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.wolffsmod.npcs.NpcsMod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.BiPredicate;

/**
 * Names for the cloner's numbered tabs, so that they can be used as folders, and tags on clones, by which the cloner filters
 * them. Kept in a file of its own beside the tab folders of a clone directory: the server's, or a player's own. Clones stay
 * where Custom NPCs keeps them, by tab and name, so bots, crews, spawners and scripts find them as before.
 */
public final class CloneCatalog
{
    public static final String FILE = "wolffsmodnpcs_catalog.json";
    public static final int MAX_TAB_NAME = 12;
    public static final int MAX_TAG = 24;
    public static final int MAX_TAGS = 8;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String TABS_TAG = "Tabs";
    private static final String TAGS_TAG = "Tags";

    private final Map<Integer, String> tabNames = new TreeMap<>();
    /** Tags by clone, keyed by {@link #key}. */
    private final Map<String, Set<String>> tags = new TreeMap<>();

    /** @return the name given to the tab, or an empty one */
    public String tabName(int tab)
    {
        return tabNames.getOrDefault(tab, "");
    }

    public void setTabName(int tab, String name)
    {
        String trimmed = name.trim();
        if (trimmed.length() > MAX_TAB_NAME)
            trimmed = trimmed.substring(0, MAX_TAB_NAME).trim();
        if (trimmed.isEmpty())
            tabNames.remove(tab);
        else
            tabNames.put(tab, trimmed);
    }

    public Set<String> tags(int tab, String clone)
    {
        return Collections.unmodifiableSet(tags.getOrDefault(key(tab, clone), Set.of()));
    }

    public void setTags(int tab, String clone, Collection<String> values)
    {
        Set<String> cleaned = new TreeSet<>();
        for (String value : values)
        {
            String tag = cleanTag(value);
            if (!tag.isEmpty() && cleaned.size() < MAX_TAGS)
                cleaned.add(tag);
        }
        if (cleaned.isEmpty())
            tags.remove(key(tab, clone));
        else
            tags.put(key(tab, clone), cleaned);
    }

    /** Takes the tags of a clone along when it moves to another tab. */
    public void move(int tab, String clone, int target)
    {
        Set<String> moved = tags.remove(key(tab, clone));
        if (moved != null)
            tags.put(key(target, clone), moved);
    }

    /**
     * Forgets the tags of clones that are gone, as after Custom NPCs' own Remove.
     *
     * @return whether any were forgotten
     */
    public boolean prune(BiPredicate<Integer, String> exists)
    {
        return tags.keySet().removeIf(key ->
        {
            int split = key.indexOf('/');
            try
            {
                return !exists.test(Integer.parseInt(key.substring(0, split)), key.substring(split + 1));
            }
            catch (RuntimeException exception)
            {
                return true;
            }
        });
    }

    /** @return comma-separated tags as they are stored: trimmed, lower case and without duplicates */
    public static List<String> parseTags(String text)
    {
        return Arrays.stream(text.split(",")).map(CloneCatalog::cleanTag).filter(tag -> !tag.isEmpty()).distinct().limit(MAX_TAGS).toList();
    }

    /**
     * Whether a clone fits the cloner's filter: every word of it starts one of its tags or is part of its name, whatever the
     * case. An empty filter fits every clone.
     */
    public static boolean matches(String clone, Set<String> cloneTags, String filter)
    {
        String name = clone.toLowerCase(Locale.ROOT);
        for (String word : filter.toLowerCase(Locale.ROOT).trim().split("\\s+"))
            if (!word.isEmpty() && !name.contains(word) && cloneTags.stream().noneMatch(tag -> tag.startsWith(word)))
                return false;
        return true;
    }

    private static String cleanTag(String value)
    {
        String tag = value.trim().toLowerCase(Locale.ROOT).replace(',', ' ');
        return tag.length() > MAX_TAG ? tag.substring(0, MAX_TAG).trim() : tag;
    }

    private static String key(int tab, String clone)
    {
        return tab + "/" + clone;
    }

    // Storage

    /** @return the catalog of a clone directory, empty when it has none or it cannot be read */
    public static CloneCatalog load(Path directory)
    {
        CloneCatalog catalog = new CloneCatalog();
        Path file = directory.resolve(FILE);
        if (!Files.isRegularFile(file))
            return catalog;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8))
        {
            Stored stored = GSON.fromJson(reader, Stored.class);
            if (stored != null)
                catalog.read(stored);
        }
        catch (IOException | JsonParseException exception)
        {
            NpcsMod.log.warn("Could not read the clone catalog {}", file, exception);
        }
        return catalog;
    }

    /** @return whether the catalog was written */
    public boolean save(Path directory)
    {
        Path file = directory.resolve(FILE);
        Path written = directory.resolve(FILE + "_new");
        try
        {
            Files.createDirectories(directory);
            try (Writer writer = Files.newBufferedWriter(written, StandardCharsets.UTF_8))
            {
                GSON.toJson(stored(), writer);
            }
            CloneFiles.replace(written, file);
            return true;
        }
        catch (IOException exception)
        {
            NpcsMod.log.warn("Could not write the clone catalog {}", file, exception);
            return false;
        }
    }

    public CompoundTag toTag()
    {
        CompoundTag tag = new CompoundTag();
        CompoundTag tabs = new CompoundTag();
        tabNames.forEach((tab, name) -> tabs.putString(Integer.toString(tab), name));
        tag.put(TABS_TAG, tabs);
        CompoundTag cloneTags = new CompoundTag();
        tags.forEach((key, values) ->
        {
            ListTag list = new ListTag();
            values.forEach(value -> list.add(StringTag.valueOf(value)));
            cloneTags.put(key, list);
        });
        tag.put(TAGS_TAG, cloneTags);
        return tag;
    }

    public static CloneCatalog fromTag(CompoundTag tag)
    {
        Stored stored = new Stored();
        CompoundTag tabs = tag.getCompound(TABS_TAG);
        for (String tab : tabs.getAllKeys())
            stored.tabs.put(tab, tabs.getString(tab));
        CompoundTag cloneTags = tag.getCompound(TAGS_TAG);
        for (String key : cloneTags.getAllKeys())
        {
            List<String> values = new ArrayList<>();
            ListTag list = cloneTags.getList(key, Tag.TAG_STRING);
            for (int index = 0; index < list.size(); index++)
                values.add(list.getString(index));
            stored.tags.put(key, values);
        }
        CloneCatalog catalog = new CloneCatalog();
        catalog.read(stored);
        return catalog;
    }

    private void read(Stored stored)
    {
        if (stored.tabs != null)
            stored.tabs.forEach(this::readTabName);
        if (stored.tags != null)
            stored.tags.forEach(this::readTags);
    }

    private void readTabName(String tab, String name)
    {
        try
        {
            setTabName(Integer.parseInt(tab), name == null ? "" : name);
        }
        catch (NumberFormatException exception)
        {
            // A hand-edited file; the entry is dropped.
        }
    }

    private void readTags(String key, List<String> values)
    {
        int split = key.indexOf('/');
        if (split <= 0 || values == null)
            return;
        try
        {
            setTags(Integer.parseInt(key.substring(0, split)), key.substring(split + 1), values);
        }
        catch (NumberFormatException exception)
        {
            // A hand-edited file; the entry is dropped.
        }
    }

    private Stored stored()
    {
        Stored stored = new Stored();
        tabNames.forEach((tab, name) -> stored.tabs.put(Integer.toString(tab), name));
        tags.forEach((key, values) -> stored.tags.put(key, List.copyOf(values)));
        return stored;
    }

    /** The file's layout. */
    private static final class Stored
    {
        private Map<String, String> tabs = new TreeMap<>();
        private Map<String, List<String>> tags = new TreeMap<>();
    }
}
