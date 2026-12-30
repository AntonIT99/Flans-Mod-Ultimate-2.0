package com.flansmodultimate.common.species;

import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.InfoType;
import com.flansmodultimate.common.types.SpeciesType;
import com.flansmodultimate.common.types.TypeFile;
import com.flansmodultimate.content.IContentProvider;
import com.flansmodultimate.util.FlansLog;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static com.flansmodultimate.util.TypeReaderUtils.logError;
import static com.flansmodultimate.util.TypeReaderUtils.readValuesInLines;

/**
 * The species whoever takes a player class can be, from its {@code Species <name> [<weight>] [<set>=<percent>...]
 * [<looks>...]} lines. One of them is drawn for every spawn, unless the wearer picks one. A class without such lines makes its wearer human.
 * <p>
 * The names are looked up when they are first needed, because the content packs they come from can load after the class.
 * </p>
 */
public final class ClassSpecies
{
    public static final int DEFAULT_WEIGHT = 1;
    public static final int MAX_WEIGHT = 1_000_000;
    public static final int ALWAYS = 100;
    public static final ClassSpecies NONE = new ClassSpecies(List.of(), null, StringUtils.EMPTY);

    /**
     * One line of a class.
     *
     * @param species
     *            the name of a species, or {@code human}
     * @param weight
     *            how often it is drawn, compared with the others
     * @param looks
     *            the skins it is drawn with, or the armors for a species that is a worn armor; empty for all it has
     * @param chances
     *            how many of those drawn have something of a set of options, such as implants, in percent; the species says it
     *            for the sets that are not named
     */
    public record Entry(String species, int weight, List<String> looks, Map<String, Integer> chances)
    {
        public Entry
        {
            // Sorted, so that equal entries are written the same way.
            chances = Collections.unmodifiableMap(new TreeMap<>(chances));
        }

        public Entry(String species, int weight, List<String> looks)
        {
            this(species, weight, looks, Map.of());
        }
    }

    /** What an entry stands for with the content that is installed; nothing when that is missing. */
    private record Option(Entry entry, List<SpeciesChoice> choices)
    {}

    private final List<Entry> entries;
    @Nullable
    private final IContentProvider provider;
    private final String owner;
    private final AtomicReference<List<Option>> options = new AtomicReference<>();

    /**
     * @param provider
     *            the content pack the names are written in, whose own content they mean first, or null for none
     * @param owner
     *            the definition named in warnings
     */
    public ClassSpecies(List<Entry> entries, @Nullable IContentProvider provider, String owner)
    {
        this.entries = List.copyOf(entries);
        this.provider = provider;
        this.owner = owner;
    }

    public static ClassSpecies read(TypeFile file, @Nullable IContentProvider provider)
    {
        List<Entry> entries = new ArrayList<>();
        for (String[] values : readValuesInLines("Species", file, 1).orElse(List.of()))
        {
            boolean weighted = values.length > 1 && StringUtils.isNumeric(values[1]);
            int weight = weighted ? parseWeight(values[1]) : DEFAULT_WEIGHT;
            List<String> looks = new ArrayList<>();
            Map<String, Integer> chances = new HashMap<>();
            for (String value : Arrays.copyOfRange(values, weighted ? 2 : 1, values.length))
            {
                Integer chance = SpeciesOptions.parseChance(StringUtils.substringAfter(value, "="));
                if (!value.contains("="))
                    looks.add(value);
                else if (chance != null)
                    chances.putIfAbsent(StringUtils.substringBefore(value, "=").toLowerCase(Locale.ROOT), chance);
                else
                    logError("'" + value + "' of the Species '" + values[0] + "' needs a percentage, such as implants=10; ignoring it", file);
            }
            entries.add(new Entry(values[0], weight, List.copyOf(looks), chances));
        }
        return entries.isEmpty() ? NONE : new ClassSpecies(entries, provider, file.getName());
    }

    private static int parseWeight(String value)
    {
        // Too many digits for a number are as many as there can be.
        return value.length() > 7 ? MAX_WEIGHT : Math.min(MAX_WEIGHT, Integer.parseInt(value));
    }

    /** The entries with the names their content has in this game, which mean the same in every content pack. */
    public List<Entry> describe()
    {
        return options().stream().map(ClassSpecies::describe).toList();
    }

    private static Entry describe(Option option)
    {
        Entry entry = option.entry();
        if (option.choices().isEmpty())
            return entry;
        List<String> looks = entry.looks().isEmpty() ? List.of() : option.choices().stream().map(SpeciesChoice::skin).filter(look -> !look.isEmpty()).toList();
        return new Entry(option.choices().get(0).species(), entry.weight(), looks, entry.chances());
    }

    /** Everything a wearer can be, in the order of the definition. */
    public List<SpeciesChoice> getChoices()
    {
        return options().stream().flatMap(option -> option.choices().stream()).distinct().toList();
    }

    /** The first of the choices that comes by chance, for showing a wearer whose species is left open. */
    public Optional<SpeciesChoice> getExample()
    {
        return options().stream().filter(option -> option.entry().weight() > 0).flatMap(option -> option.choices().stream()).findFirst();
    }

    /** Everything a wearer can be as far as it is allowed. */
    public List<SpeciesChoice> getChoices(Predicate<InfoType> allowed)
    {
        return getChoices().stream().filter(choice -> isAllowed(choice, allowed)).toList();
    }

    /** The choice of the class a wish means, whichever way it is spelled. A wish for a species alone can mean several. */
    private List<SpeciesChoice> matching(SpeciesChoice wish, Predicate<InfoType> allowed)
    {
        List<SpeciesChoice> choices = getChoices(allowed);
        // Humans without a skin named are those who keep their own, not any of those with another one.
        if (wish.skin().isBlank() && SpeciesType.HUMAN.equalsIgnoreCase(wish.species()) && choices.contains(SpeciesChoice.HUMAN))
            return List.of(SpeciesChoice.HUMAN);
        return choices.stream().filter(choice -> choice.species().equalsIgnoreCase(wish.species()) && (wish.skin().isBlank() || choice.skin().equalsIgnoreCase(wish.skin()))).toList();
    }

    /**
     * What a wearer becomes.
     *
     * @param wish
     *            what they would like to be, or null for nothing in particular
     * @param random
     *            draws one when the wish names nothing the class allows them; null to leave it open
     * @return the choice, or empty when it is left open or the class says nothing of species
     */
    public Optional<SpeciesChoice> choose(@Nullable SpeciesChoice wish, Predicate<InfoType> allowed, @Nullable RandomSource random)
    {
        List<SpeciesChoice> wished = wish == null ? List.of() : matching(wish, allowed);
        if (!wished.isEmpty())
        {
            SpeciesChoice found = wished.get(random == null ? 0 : random.nextInt(wished.size()));
            return Optional.of(random != null && wish.look().isDefault() ? drawLook(found, random, chancesOf(found)) : dress(found, wish.look()));
        }
        return random == null ? Optional.empty() : draw(allowed, random);
    }

    private Map<String, Integer> chancesOf(SpeciesChoice choice)
    {
        return options().stream().filter(option -> option.choices().contains(choice)).findFirst().map(option -> option.entry().chances()).orElse(Map.of());
    }

    private static SpeciesChoice dress(SpeciesChoice choice, SpeciesLook look)
    {
        SpeciesType type = choice.findType();
        return type == null || look.isDefault() ? choice : choice.withLook(type.clean(look));
    }

    /** Gives someone whose species was drawn a look of their own. Humans with the skin of their class or their own keep it. */
    private static SpeciesChoice drawLook(SpeciesChoice choice, RandomSource random, Map<String, Integer> chances)
    {
        SpeciesType type = choice.isHuman() ? null : choice.findType();
        return type == null || type.isArmorBody() ? choice : choice.withLook(type.randomLook(random, chances));
    }

    /** One of the choices of an entry. Of humans who keep their own skin, those with something of a set are given another one, as nothing is painted on their own. */
    private static SpeciesChoice drawFrom(Option option, RandomSource random)
    {
        List<SpeciesChoice> choices = option.choices();
        Map<String, Integer> chances = option.entry().chances();
        if (choices.size() == 1 || !choices.contains(SpeciesChoice.HUMAN))
            return drawLook(choices.get(random.nextInt(choices.size())), random, chances);
        Map<String, Integer> drawn = new HashMap<>();
        chances.forEach((set, chance) -> drawn.put(set, random.nextInt(ALWAYS) < chance ? ALWAYS : 0));
        if (!drawn.containsValue(ALWAYS))
            return SpeciesChoice.HUMAN;
        List<SpeciesChoice> created = choices.stream().filter(choice -> !choice.isHuman()).toList();
        return drawLook(created.get(random.nextInt(created.size())), random, drawn);
    }

    private Optional<SpeciesChoice> draw(Predicate<InfoType> allowed, RandomSource random)
    {
        List<Option> open = options().stream().map(option -> new Option(option.entry(), option.choices().stream().filter(choice -> isAllowed(choice, allowed)).toList()))
            .filter(option -> option.entry().weight() > 0 && !option.choices().isEmpty()).toList();
        long total = open.stream().mapToLong(option -> option.entry().weight()).sum();
        if (total <= 0L)
            return Optional.empty();
        long pick = (long) (random.nextDouble() * total);
        for (Option option : open)
        {
            pick -= option.entry().weight();
            if (pick < 0L)
                return Optional.of(drawFrom(option, random));
        }
        return Optional.empty();
    }

    /** The armors in the way of someone who may be none of the species; empty when there is one they may be. */
    public List<InfoType> getBlockedTypes(Predicate<InfoType> allowed)
    {
        List<SpeciesChoice> choices = getChoices();
        if (choices.isEmpty() || choices.stream().anyMatch(choice -> isAllowed(choice, allowed)))
            return List.of();
        return choices.stream().<InfoType>map(SpeciesChoice::findArmor).filter(armor -> armor != null && !allowed.test(armor)).distinct().toList();
    }

    private static boolean isAllowed(SpeciesChoice choice, Predicate<InfoType> allowed)
    {
        ArmorType armor = choice.findArmor();
        return armor == null || allowed.test(armor);
    }

    private List<Option> options()
    {
        List<Option> found = options.get();
        if (found == null)
        {
            found = entries.stream().map(entry -> new Option(entry, resolve(entry))).toList();
            options.set(found);
        }
        return found;
    }

    private List<SpeciesChoice> resolve(Entry entry)
    {
        boolean human = SpeciesType.HUMAN.equalsIgnoreCase(entry.species());
        // Humans keep their own skin or that of the class, unless the class names others.
        if (human && entry.looks().isEmpty())
            return resolveHuman(entry);
        SpeciesType type = human ? SpeciesType.human() : SpeciesType.find(entry.species(), provider);
        if (type == null)
        {
            FlansLog.log.warn("Ignoring Species '{}' of {}: no content pack has a species of that name", entry.species(), owner);
            return List.of();
        }
        checkSets(type, entry);
        Set<String> looks = new LinkedHashSet<>();
        for (String name : entry.looks())
        {
            String look = findLook(type, name);
            if (look == null)
                FlansLog.log.warn("Ignoring '{}' of the Species '{}' of {}: the species has no such skin or armor", name, entry.species(), owner);
            else
                looks.add(look);
        }
        if (looks.isEmpty() && type.isArmorBody())
            SpeciesArmors.of(type).forEach(armor -> looks.add(armor.getShortName()));
        else if (looks.isEmpty() && !human)
            looks.addAll(type.getSkinNames());
        // Without an armor nobody can be a species that is one; without skins there is still the one look of the others.
        if (looks.isEmpty() && !type.isArmorBody())
            looks.add(StringUtils.EMPTY);
        return looks.stream().map(look -> new SpeciesChoice(type.getShortName(), look)).toList();
    }

    /** Humans with their own skin, and with those they need to have something of a set, if the class gives it to some. */
    private List<SpeciesChoice> resolveHuman(Entry entry)
    {
        if (entry.chances().isEmpty())
            return List.of(SpeciesChoice.HUMAN);
        List<SpeciesChoice> choices = new ArrayList<>(List.of(SpeciesChoice.HUMAN));
        SpeciesType human = SpeciesType.human();
        checkSets(human, entry);
        if (entry.chances().entrySet().stream().anyMatch(chance -> chance.getValue() > 0 && human.getOptions().sets().containsKey(chance.getKey())))
            human.getSkinNames().forEach(skin -> choices.add(new SpeciesChoice(SpeciesType.HUMAN, skin)));
        return choices;
    }

    private void checkSets(SpeciesType type, Entry entry)
    {
        entry.chances().keySet().stream().filter(set -> !type.getOptions().sets().containsKey(set))
            .forEach(set -> FlansLog.log.warn("Ignoring '{}' of the Species '{}' of {}: the species has no such set of options", set, entry.species(), owner));
    }

    @Nullable
    private String findLook(SpeciesType type, String name)
    {
        return type.isArmorBody() ? findArmor(type, name) : type.getSkinNames().stream().filter(name::equalsIgnoreCase).findFirst().orElse(null);
    }

    @Nullable
    private String findArmor(SpeciesType type, String name)
    {
        return InfoType.getInfoType(name, provider) instanceof ArmorType armor && armor.getBodyState() != null && armor.getBodyState().species() == type ? armor.getShortName() : null;
    }
}
