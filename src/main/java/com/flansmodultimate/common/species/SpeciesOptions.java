package com.flansmodultimate.common.species;

import com.flansmodultimate.common.abilities.AbilityAlignment;
import com.flansmodultimate.common.abilities.AbilitySide;
import com.flansmodultimate.common.types.TypeFile;
import lombok.Getter;
import org.apache.commons.lang3.EnumUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * What the people of a species can choose about their look: groups such as hair, markings and trousers, each with entries that are
 * painted over the skin, and colours for the grey parts of them. The groups are drawn in the order of the definition, so a jacket
 * that comes after a shirt lies over it.
 * <p>
 * Groups can belong to a set, such as implants, which most people have nothing of. A look drawn at random has several matching
 * things of a set or none at all.
 * </p>
 */
public final class SpeciesOptions
{
    /** Options of other mods, which only the client that has the mod knows. The server keeps them as they are. */
    public static final String FOREIGN_PREFIX = "cnpc.";
    public static final SpeciesOptions NONE = new SpeciesOptions();

    private static final int DEFAULT_CHANCE = 50;
    /** Stands for the value of the group the entries are taken from. */
    private static final int INHERITED_CHANCE = -1;
    private static final SpeciesLook.Pick INHERITED = new SpeciesLook.Pick("inherited", StringUtils.EMPTY);
    private static final int MAX_FOREIGN = 16;

    /** Whose body an entry is made for. */
    public enum Sex
    {
        BOTH, MALE, FEMALE;

        boolean fits(boolean female)
        {
            return this == BOTH || (this == FEMALE) == female;
        }
    }

    /**
     * One thing to pick.
     *
     * @param skinLayer
     *            name of the sheet painted over the skin, or an empty string for none
     * @param modelLayer
     *            name of the sheet painted over that of the species' own parts, or an empty string for none
     * @param hides
     *            the groups that are not drawn while this is worn
     * @param style
     *            what it has to have in common with the other things of its set, or an empty string when it goes with all of them
     * @param attachment
     *            short name of an armor attachment whose model is worn on the bare body, or an empty string for none
     * @param skinTexture
     *            the first sheet, known on the client only
     * @param modelTexture
     *            the second sheet, known on the client only
     */
    public record Entry(String name, String skinLayer, String modelLayer, Sex sex, Set<String> hides, String style, String attachment, @Nullable ResourceLocation skinTexture, @Nullable ResourceLocation modelTexture)
    {
        public boolean fits(boolean female)
        {
            return sex.fits(female);
        }
    }

    /**
     * Entries of which one is picked.
     *
     * @param from
     *            the species whose entries and colours of the same group are there too, or an empty string
     * @param coloursOf
     *            the group whose colour these entries have unless they are given one, or an empty string
     * @param usual
     *            what someone has who picked nothing
     * @param required
     *            whether there always is one of them
     * @param chance
     *            how likely a look drawn at random has one of them, in percent; for a group of a set, among those who have the set
     * @param set
     *            the set the group belongs to, or an empty string
     * @param glow
     *            whether its solid pixels on the body shine in the dark
     * @param side
     *            the side of the abilities a player has to lean to for this; neutral for everyone
     * @param offset
     *            where the attachments of its entries sit on the faces of the species, in pixels from where they sit on a player's
     *            own skin, or null for the same place
     * @param colours
     *            the colours by name; the first one is the usual one
     */
    public record Group(String name, String from, String coloursOf, SpeciesLook.Pick usual, boolean required, int chance, String set, boolean glow, AbilitySide side,
        @Nullable Vector3f offset, Map<String, Entry> entries, Map<String, Integer> colours)
    {
        /** Whether something of it is worn, so that it goes with the skin a player brings along as well. */
        public boolean isWorn()
        {
            return entries.values().stream().anyMatch(entry -> !entry.attachment().isEmpty());
        }

        /** Whether someone with this body can have picked this. */
        boolean offers(SpeciesLook.Pick pick, boolean female)
        {
            if (pick.isNothing())
                return !required;
            Entry entry = entries.get(pick.name());
            return entry != null && entry.fits(female);
        }

        public List<Entry> entries(boolean female)
        {
            return entries.values().stream().filter(entry -> entry.fits(female)).toList();
        }
    }

    /**
     * What is drawn of a look.
     *
     * @param colour
     *            the colour of its grey parts as RGB, or null when they stay grey
     */
    public record Layer(Group group, Entry entry, @Nullable Integer colour)
    {}

    /**
     * The model of an armor attachment that is part of a look.
     *
     * @param attachment
     *            short name of the attachment
     * @param offset
     *            see {@link Group}
     */
    public record Worn(String attachment, @Nullable Vector3f offset)
    {}

    private final Map<String, Group> groups;
    /** How likely a look drawn at random has something of a set, in percent. */
    private final Map<String, Integer> sets;
    /** Whether something of a look can shine in the dark. */
    @Getter
    private final boolean glowing;
    /** The groups that not everyone can have something of. */
    private final List<Group> sided;
    /** The groups that have something to wear. */
    private final List<Group> wearable;

    private SpeciesOptions()
    {
        this(Map.of(), Map.of());
    }

    private SpeciesOptions(Map<String, Group> groups, Map<String, Integer> sets)
    {
        this.groups = groups;
        this.sets = sets;
        glowing = groups.values().stream().anyMatch(Group::glow);
        sided = groups.values().stream().filter(group -> group.side() != AbilitySide.NEUTRAL).toList();
        wearable = groups.values().stream().filter(Group::isWorn).toList();
    }

    /** Reads the {@code OptionSet}, {@code OptionGroup}, {@code Option} and {@code OptionColor} lines. What cannot be read is reported and left out. */
    public static SpeciesOptions read(TypeFile file, UnaryOperator<String> sanitizer)
    {
        Map<String, Group> groups = new LinkedHashMap<>();
        for (String[] values : readValuesInLines("OptionGroup", file, 1).orElse(List.of()))
        {
            String name = values[0].toLowerCase(Locale.ROOT);
            if (!SpeciesLook.isName(name) || name.startsWith(FOREIGN_PREFIX) || groups.containsKey(name))
                logError("OptionGroup '" + values[0] + "' has a name that is invalid or used twice; ignoring it", file);
            else
                groups.put(name, readGroup(name, values, file));
        }
        for (String[] values : readValuesInLines("Option", file, 3).orElse(List.of()))
        {
            Group group = groups.get(values[0].toLowerCase(Locale.ROOT));
            String name = values[1].toLowerCase(Locale.ROOT);
            if (group == null || !SpeciesLook.isName(name) || SpeciesLook.NONE.equals(name))
                logError("Option '" + String.join(" ", values) + "' needs a group that an OptionGroup line names and a valid name; ignoring it", file);
            else
                group.entries().putIfAbsent(name, readEntry(name, values, sanitizer, file));
        }
        readColours(groups, file);
        return groups.isEmpty() ? NONE : new SpeciesOptions(groups, readSets(file));
    }

    private static Map<String, Integer> readSets(TypeFile file)
    {
        Map<String, Integer> sets = new LinkedHashMap<>();
        for (String[] values : readValuesInLines("OptionSet", file, 2).orElse(List.of()))
        {
            Integer chance = StringUtils.startsWithIgnoreCase(values[1], "Chance=") ? parseChance(StringUtils.substringAfter(values[1], "=")) : null;
            if (chance == null || !SpeciesLook.isName(values[0].toLowerCase(Locale.ROOT)))
                logError("OptionSet '" + String.join(" ", values) + "' needs a valid name and a chance such as Chance=10; ignoring it", file);
            else
                sets.putIfAbsent(values[0].toLowerCase(Locale.ROOT), chance);
        }
        return sets;
    }

    /** The percentage a text stands for, at most 100, or null when it is something else. */
    @Nullable
    public static Integer parseChance(String text)
    {
        return StringUtils.isNumeric(text) && text.length() < 4 ? Integer.valueOf(Math.min(100, Integer.parseInt(text))) : null;
    }

    private static void readColours(Map<String, Group> groups, TypeFile file)
    {
        for (String[] values : readValuesInLines("OptionColor", file, 3).orElse(List.of()))
        {
            Group group = groups.get(values[0].toLowerCase(Locale.ROOT));
            String name = values[1].toLowerCase(Locale.ROOT);
            Integer colour = parseColour(values[2]);
            if (group == null || !SpeciesLook.isName(name) || colour == null)
                logError("OptionColor '" + String.join(" ", values) + "' needs a group that an OptionGroup line names, a valid name and a colour such as 5A3B1C; ignoring it", file);
            else
                group.colours().putIfAbsent(name, colour);
        }
    }

    private static Group readGroup(String name, String[] values, TypeFile file)
    {
        String from = StringUtils.EMPTY;
        String coloursOf = StringUtils.EMPTY;
        SpeciesLook.Pick usual = INHERITED;
        boolean required = false;
        int chance = INHERITED_CHANCE;
        String set = StringUtils.EMPTY;
        boolean glow = false;
        AbilitySide side = AbilitySide.NEUTRAL;
        Vector3f offset = null;
        for (int i = 1; i < values.length; i++)
        {
            String value = StringUtils.substringAfter(values[i], "=");
            switch (StringUtils.substringBefore(values[i], "=").toLowerCase(Locale.ROOT))
            {
                case "from" -> from = value.toLowerCase(Locale.ROOT);
                case "colorsof" -> coloursOf = value.toLowerCase(Locale.ROOT);
                case "default" -> usual = Objects.requireNonNullElse(SpeciesLook.Pick.parse(value), usual);
                case "required" -> required = true;
                case "chance" -> chance = Objects.requireNonNullElse(parseChance(value), chance);
                case "set" -> set = value.toLowerCase(Locale.ROOT);
                case "glow" -> glow = true;
                case "side" -> side = readSide(name, value, file);
                case "offset" -> offset = readOffset(name, value, file);
                default -> logError("Unknown entry '" + values[i] + "' of the OptionGroup '" + name + "'", file);
            }
        }
        return new Group(name, from, coloursOf, usual, required, chance, set, glow, side, offset, new LinkedHashMap<>(), new LinkedHashMap<>());
    }

    private static AbilitySide readSide(String group, String value, TypeFile file)
    {
        AbilitySide side = EnumUtils.getEnumIgnoreCase(AbilitySide.class, value);
        if (side == null)
            logError("'" + value + "' of the OptionGroup '" + group + "' is no side of the abilities", file);
        return side == null ? AbilitySide.NEUTRAL : side;
    }

    @Nullable
    private static Vector3f readOffset(String group, String value, TypeFile file)
    {
        String[] parts = StringUtils.split(value, ',');
        if (parts.length == 3 && Arrays.stream(parts).allMatch(NumberUtils::isParsable))
            return new Vector3f(Float.parseFloat(parts[0]), Float.parseFloat(parts[1]), Float.parseFloat(parts[2]));
        logError("The offset of the OptionGroup '" + group + "' needs three numbers such as 0,-0.5,0", file);
        return null;
    }

    private static Entry readEntry(String name, String[] values, UnaryOperator<String> sanitizer, TypeFile file)
    {
        String skinLayer = layer(values[2], sanitizer);
        String modelLayer = StringUtils.EMPTY;
        Sex sex = Sex.BOTH;
        Set<String> hides = Set.of();
        String style = StringUtils.EMPTY;
        String attachment = StringUtils.EMPTY;
        for (int i = 3; i < values.length; i++)
        {
            if (values[i].equalsIgnoreCase("Male"))
                sex = Sex.MALE;
            else if (values[i].equalsIgnoreCase("Female"))
                sex = Sex.FEMALE;
            else if (StringUtils.startsWithIgnoreCase(values[i], "Hides="))
                hides = Set.of(StringUtils.split(StringUtils.substringAfter(values[i], "=").toLowerCase(Locale.ROOT), ','));
            else if (StringUtils.startsWithIgnoreCase(values[i], "Style="))
                style = StringUtils.substringAfter(values[i], "=").toLowerCase(Locale.ROOT);
            else if (StringUtils.startsWithIgnoreCase(values[i], "Attachment="))
                attachment = StringUtils.substringAfter(values[i], "=");
            else if (i == 3)
                modelLayer = layer(values[i], sanitizer);
            else
                logError("Unknown entry '" + values[i] + "' of the Option '" + name + "'", file);
        }
        return new Entry(name, skinLayer, modelLayer, sex, hides, style, attachment, null, null);
    }

    private static String layer(String name, UnaryOperator<String> sanitizer)
    {
        return SpeciesLook.NONE.equalsIgnoreCase(name) ? StringUtils.EMPTY : sanitizer.apply(name);
    }

    /** The colour six hexadecimal digits stand for, or null when it is something else. */
    @Nullable
    public static Integer parseColour(String text)
    {
        String digits = StringUtils.removeStart(StringUtils.removeStart(text, "#"), "0x");
        try
        {
            return digits.length() == 6 && digits.charAt(0) != '-' && digits.charAt(0) != '+' ? Integer.valueOf(digits, 16) : null;
        }
        catch (NumberFormatException exception)
        {
            return null;
        }
    }

    /** The same options with the sheets their layers name. Client only. */
    public SpeciesOptions withTextures(Function<String, ResourceLocation> textures)
    {
        if (groups.isEmpty())
            return this;
        Map<String, Group> loaded = new LinkedHashMap<>();
        groups.forEach((name, group) ->
        {
            Map<String, Entry> entries = new LinkedHashMap<>();
            group.entries().forEach((entryName, entry) -> entries.put(entryName, new Entry(entryName, entry.skinLayer(), entry.modelLayer(), entry.sex(), entry.hides(), entry.style(), entry.attachment(),
                entry.skinLayer().isEmpty() ? null : textures.apply(entry.skinLayer()), entry.modelLayer().isEmpty() ? null : textures.apply(entry.modelLayer()))));
            loaded.put(name, withContent(group, entries, group.colours()));
        });
        return new SpeciesOptions(loaded, sets);
    }

    private static Group withContent(Group group, Map<String, Entry> entries, Map<String, Integer> colours)
    {
        return new Group(group.name(), group.from(), group.coloursOf(), group.usual(), group.required(), group.chance(), group.set(), group.glow(), group.side(), group.offset(), entries, colours);
    }

    /** These options and those of another definition of the same species. Of two with the same name the first one counts. */
    public SpeciesOptions merge(SpeciesOptions other)
    {
        if (groups.isEmpty())
            return other;
        Map<String, Group> merged = new LinkedHashMap<>(groups);
        other.groups.forEach((name, group) -> merged.merge(name, group, SpeciesOptions::merge));
        return new SpeciesOptions(merged, mergeSets(sets, other.sets));
    }

    private static Map<String, Integer> mergeSets(Map<String, Integer> first, Map<String, Integer> second)
    {
        Map<String, Integer> merged = new LinkedHashMap<>(first);
        second.forEach(merged::putIfAbsent);
        return merged;
    }

    private static Group merge(Group first, Group second)
    {
        Map<String, Entry> entries = new LinkedHashMap<>(first.entries());
        second.entries().forEach(entries::putIfAbsent);
        Map<String, Integer> colours = new LinkedHashMap<>(first.colours());
        second.colours().forEach(colours::putIfAbsent);
        return withContent(first, entries, colours);
    }

    /**
     * The same options with everything they take from other species and other groups.
     *
     * @param species
     *            finds the options of another species as its definition has them, or null for a species that is not installed
     */
    public SpeciesOptions resolve(Function<String, SpeciesOptions> species)
    {
        if (groups.isEmpty())
            return this;
        Map<String, Group> resolved = new LinkedHashMap<>();
        for (Group group : groups.values())
        {
            SpeciesOptions source = sourceOf(group, species);
            Group borrowed = source.groups.get(group.name());
            Group whole = inherit(borrowed == null ? group : borrow(group, borrowed), borrowed);
            // A group whose entries come from a content pack that is missing has nothing to offer.
            if (!whole.entries().isEmpty())
                resolved.put(whole.name(), whole);
        }
        resolved.replaceAll((name, group) ->
        {
            Group source = group.colours().isEmpty() ? resolved.get(group.coloursOf()) : null;
            return source == null ? group : withContent(group, group.entries(), source.colours());
        });
        return resolved.isEmpty() ? NONE : new SpeciesOptions(resolved, resolveSets(resolved.values(), species));
    }

    /** What a group offers together with one of another species. With colours of its own it leaves those of the other one out, as hair of a species does. */
    private static Group borrow(Group group, Group borrowed)
    {
        Group whole = merge(group, borrowed);
        return group.colours().isEmpty() ? whole : withContent(whole, whole.entries(), group.colours());
    }

    /** The options of the species a group borrows from. */
    private static SpeciesOptions sourceOf(Group group, Function<String, SpeciesOptions> species)
    {
        return group.from().isEmpty() ? NONE : Objects.requireNonNullElse(species.apply(group.from()), NONE);
    }

    /** The sets that have a group, with their own chance or that of the species they are borrowed from. */
    private Map<String, Integer> resolveSets(Collection<Group> resolved, Function<String, SpeciesOptions> species)
    {
        Map<String, Integer> found = new LinkedHashMap<>();
        for (Group group : resolved)
            if (!group.set().isEmpty())
                found.computeIfAbsent(group.set(), set -> sets.getOrDefault(set, sourceOf(group, species).sets.getOrDefault(set, DEFAULT_CHANCE)));
        return found;
    }

    private static Group inherit(Group group, @Nullable Group source)
    {
        Group parent = source == null ? group : source;
        SpeciesLook.Pick usual = group.usual() == INHERITED ? parent.usual() : group.usual();
        if (usual == INHERITED)
            usual = SpeciesLook.Pick.NOTHING;
        int chance = group.chance() == INHERITED_CHANCE ? parent.chance() : group.chance();
        if (chance == INHERITED_CHANCE)
            chance = DEFAULT_CHANCE;
        String coloursOf = group.coloursOf().isEmpty() ? parent.coloursOf() : group.coloursOf();
        boolean required = group.required() || parent.required();
        String set = group.set().isEmpty() ? parent.set() : group.set();
        boolean glow = group.glow() || parent.glow();
        AbilitySide side = group.side() == AbilitySide.NEUTRAL ? parent.side() : group.side();
        Vector3f offset = group.offset() == null ? parent.offset() : group.offset();
        return new Group(group.name(), group.from(), coloursOf, usual, required, chance, set, glow, side, offset, group.entries(), group.colours());
    }

    /** The sets of the groups, each with how likely a look drawn at random has something of it, in percent. */
    public Map<String, Integer> sets()
    {
        return Collections.unmodifiableMap(sets);
    }

    public Collection<Group> groups()
    {
        return groups.values();
    }

    @Nullable
    public Group group(String name)
    {
        return groups.get(name);
    }

    /** What someone has of a group: what they picked if it is there for their body, else what the species usually has. Null for nothing. */
    @Nullable
    public Entry entry(SpeciesLook look, Group group)
    {
        SpeciesLook.Pick pick = look.options().get(group.name());
        if (pick != null && pick.isNothing() && !group.required())
            return null;
        Entry entry = pick == null ? null : group.entries().get(pick.name());
        if (entry != null && entry.fits(look.female()))
            return entry;
        entry = group.entries().get(group.usual().name());
        if (entry != null && entry.fits(look.female()))
            return entry;
        return group.required() ? group.entries(look.female()).stream().findFirst().orElse(null) : null;
    }

    /** The name of the colour someone has in a group, or an empty string when it has none. */
    public String colour(SpeciesLook look, Group group)
    {
        if (group.colours().isEmpty())
            return StringUtils.EMPTY;
        SpeciesLook.Pick pick = look.options().get(group.name());
        if (pick != null && group.colours().containsKey(pick.colour()))
            return pick.colour();
        Group source = groups.get(group.coloursOf());
        // Two groups that point at each other must not ask one another for ever.
        if (source != null && !source.coloursOf().equals(group.name()))
        {
            String shared = colour(look, source);
            if (group.colours().containsKey(shared))
                return shared;
        }
        return group.colours().containsKey(group.usual().colour()) ? group.usual().colour() : group.colours().keySet().iterator().next();
    }

    /** What is painted over the skin, from the lowest layer to the highest. */
    public List<Layer> layers(SpeciesLook look)
    {
        if (groups.isEmpty())
            return List.of();
        List<Layer> layers = new ArrayList<>();
        Set<String> hidden = new HashSet<>();
        for (Group group : groups.values())
        {
            Entry entry = entry(look, group);
            if (entry == null)
                continue;
            layers.add(new Layer(group, entry, group.colours().get(colour(look, group))));
            hidden.addAll(entry.hides());
        }
        layers.removeIf(layer -> hidden.contains(layer.group().name()));
        return layers;
    }

    /** The attachments that are part of a look. */
    public List<Worn> worn(SpeciesLook look)
    {
        // Asked for on every frame, and hardly anyone has one.
        if (wearable.isEmpty() || look.options().isEmpty())
            return List.of();
        List<Worn> worn = new ArrayList<>();
        for (Group group : wearable)
        {
            Entry entry = entry(look, group);
            if (entry != null && !entry.attachment().isEmpty())
                worn.add(new Worn(entry.attachment(), group.offset()));
        }
        return worn;
    }

    /** Whether a group has something to wear, see {@link Group#isWorn}. */
    public boolean isWorn(String group)
    {
        return groups.containsKey(group) && groups.get(group).isWorn();
    }

    /** The look without what belongs to a side the player does not lean to. */
    public SpeciesLook allowed(SpeciesLook look, Supplier<AbilityAlignment> alignment)
    {
        SpeciesLook allowed = look;
        for (Group group : sided)
            if (allowed.options().containsKey(group.name()) && !alignment.get().leansTo(group.side()))
                allowed = allowed.with(group.name(), null);
        return allowed;
    }

    /** The look without what the species does not have. Options of other mods stay, as only the clients know them. */
    public SpeciesLook clean(SpeciesLook look, boolean female)
    {
        if (look.options().isEmpty())
            return look.withFemale(female);
        SpeciesLook cleaned = new SpeciesLook(female, look.size(), Map.of(), look.texture());
        int foreign = 0;
        for (Map.Entry<String, SpeciesLook.Pick> option : look.options().entrySet())
        {
            SpeciesLook.Pick pick = option.getValue();
            Group group = groups.get(option.getKey());
            if (option.getKey().startsWith(FOREIGN_PREFIX))
            {
                if (++foreign <= MAX_FOREIGN && (pick.colour().isEmpty() || parseColour(pick.colour()) != null))
                    cleaned = cleaned.with(option.getKey(), pick);
            }
            else if (group != null && group.offers(pick, female))
                cleaned = cleaned.with(option.getKey(), group.colours().containsKey(pick.colour()) ? pick : new SpeciesLook.Pick(pick.name(), StringUtils.EMPTY));
        }
        return cleaned;
    }

    /**
     * A look drawn at random, as the chances of the groups have it.
     *
     * @param chances
     *            how likely it has something of a set, in percent, for those sets where it is not as likely as usual
     */
    public SpeciesLook random(boolean female, RandomSource random, Map<String, Integer> chances)
    {
        Set<String> ofSets = drawSets(female, random, chances);
        Map<String, String> styles = new HashMap<>();
        SpeciesLook look = new SpeciesLook(female, 0, Map.of());
        for (Group group : groups.values())
        {
            List<Entry> entries = group.entries(female);
            boolean drawn = group.set().isEmpty() ? random.nextInt(100) < group.chance() : ofSets.contains(group.name());
            boolean worn = !entries.isEmpty() && (group.required() || drawn);
            String name = SpeciesLook.NONE;
            if (worn)
            {
                List<Entry> matching = matching(entries, styles.get(group.set()));
                Entry entry = matching.get(random.nextInt(matching.size()));
                name = entry.name();
                if (!group.set().isEmpty() && !entry.style().isEmpty())
                    styles.putIfAbsent(group.set(), entry.style());
            }
            // A group with the colours of another one matches it, as a beard does the hair.
            boolean coloured = worn && !group.colours().isEmpty() && !groups.containsKey(group.coloursOf());
            String colour = coloured ? List.copyOf(group.colours().keySet()).get(random.nextInt(group.colours().size())) : StringUtils.EMPTY;
            look = look.with(group.name(), new SpeciesLook.Pick(name, colour));
        }
        return look;
    }

    /** The entries that go with a style, or all when none does. */
    private static List<Entry> matching(List<Entry> entries, @Nullable String style)
    {
        List<Entry> matching = entries.stream().filter(entry -> style == null || entry.style().isEmpty() || entry.style().equals(style)).toList();
        return matching.isEmpty() ? entries : matching;
    }

    /** The groups someone has something of because they have the set. Whoever has a set has at least one thing of it. */
    private Set<String> drawSets(boolean female, RandomSource random, Map<String, Integer> chances)
    {
        Set<String> drawn = new HashSet<>();
        sets.forEach((set, chance) ->
        {
            if (random.nextInt(100) >= chances.getOrDefault(set, chance))
                return;
            List<Group> open = groups.values().stream().filter(group -> group.set().equals(set) && group.chance() > 0 && !group.entries(female).isEmpty()).toList();
            List<String> worn = open.stream().filter(group -> random.nextInt(100) < group.chance()).map(Group::name).toList();
            if (!worn.isEmpty())
                drawn.addAll(worn);
            else if (!open.isEmpty())
                drawn.add(open.get(random.nextInt(open.size())).name());
        });
        return drawn;
    }
}
