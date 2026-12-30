package com.flansmodultimate.common.creative;

import com.flansmodultimate.FlansMod;
import com.flansmodultimate.common.item.CustomArmorItem;
import com.flansmodultimate.common.types.ArmorType;
import com.flansmodultimate.common.types.EnumType;
import com.flansmodultimate.common.types.PlayerClass;
import com.flansmodultimate.content.IContentProvider;
import com.google.common.base.Suppliers;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Finds out which armor pieces of a content pack belong together, so that the creative tab can show them side by side. Definitions do not say it, so it is
 * read from their short names, then from their display names, and at last from what the player classes wear. A set that lacks a piece borrows it from the
 * outfit it is worn in, so one pair of boots can be shown in many sets.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmorSets
{
    /** The set of a piece that belongs to none. Sorts behind every set. */
    public static final int NONE = Integer.MAX_VALUE;

    private static final int SMALLEST_SET = 2;
    private static final int SLOTS = 4;
    /** Short names are written in one word, so words that also occur inside others only count at the end. */
    private static final Pattern SLOT_IN_ID = Pattern.compile("helmet|chestplate|chest|body|tunic|jacket|armou?r|leggings|legs|pants|trousers|boots|shoes"
        + "|(?:hat|cap|coat|vest|robe|uniform)$");
    private static final Pattern SLOT_IN_NAME = Pattern.compile("\\b(?:helmets?|hats?|heads?|caps?|hoods?|masks?|chestplates?|chests?|body|tunics?|coats?|jackets?|vests?|shirts?|torso|uniforms?|robes?"
        + "|armou?rs?|leggings?|legs?|pants|trousers|boots?|shoes?|feet)\\b");
    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    /** Fixed once registration has ended, like the items themselves. */
    private static final Supplier<AllSets> SETS = Suppliers.memoize(ArmorSets::findAll);

    /**
     * An armor piece as the search sees it, with its place on the body from 0 for the head to 3 for the feet.
     *
     * @param onlyBorrowed
     *            whether sets may borrow it although it has no set of its own
     */
    record Piece<T>(T armor, String id, String name, int slot, boolean onlyBorrowed)
    {}

    /**
     * A set from head to feet with one piece per slot at most.
     *
     * @param own
     *            the pieces whose set this is; every piece has one set at most
     * @param shown
     *            the own pieces and those borrowed from the outfit the set is worn in
     */
    record ArmorSet<T>(List<T> own, List<T> shown)
    {}

    /** Pieces that belong together as far as is known, with one per slot. Compared by identity. */
    private static final class Group<T>
    {
        private final Map<Integer, Piece<T>> bySlot = new TreeMap<>();

        private Group(List<Piece<T>> pieces)
        {
            pieces.forEach(piece -> bySlot.put(piece.slot(), piece));
        }

        private void add(Group<T> other)
        {
            bySlot.putAll(other.bySlot);
        }

        private Piece<T> first()
        {
            return bySlot.values().iterator().next();
        }

        private boolean isSet()
        {
            return bySlot.size() >= SMALLEST_SET;
        }

        /** The taken slots, one bit each. */
        private int slots()
        {
            return bySlot.keySet().stream().mapToInt(slot -> 1 << slot).sum();
        }

        private boolean contains(Piece<T> piece)
        {
            return bySlot.get(piece.slot()) == piece;
        }

        private boolean isWornIn(Map<Integer, Piece<T>> outfit)
        {
            return bySlot.entrySet().stream().allMatch(entry -> outfit.get(entry.getKey()) == entry.getValue());
        }

        private void removeFrom(Map<T, Piece<T>> free)
        {
            bySlot.values().forEach(piece -> free.remove(piece.armor()));
        }
    }

    /** Finds the groups of a name that lack certain slots without looking at the others, since hundreds of pieces can share a name. */
    private static final class NameIndex<T>
    {
        private final Map<Key, NavigableMap<Integer, Group<T>>> groups = new HashMap<>();
        private final Map<Group<T>, Set<String>> stemsOf = new HashMap<>();
        private final Map<Group<T>, Integer> numbers = new HashMap<>();

        /** @param slots the taken slots, one bit each */
        private record Key(String stem, int slots)
        {}

        private void put(Group<T> group, Set<String> stems)
        {
            int numberOfNext = numbers.size();
            int number = numbers.computeIfAbsent(group, key -> numberOfNext);
            Set<String> all = stemsOf.computeIfAbsent(group, key -> new LinkedHashSet<>());
            all.addAll(stems);
            for (String stem : all)
                groups.computeIfAbsent(new Key(stem, group.slots()), key -> new TreeMap<>()).put(number, group);
        }

        /** @return the earliest group with one of the names and room for the part, which is no longer in the index then, or null */
        @Nullable
        private Group<T> takeWithRoomFor(Group<T> part, Set<String> stems)
        {
            for (String stem : stems)
            {
                Map.Entry<Integer, Group<T>> earliest = null;
                for (int slots = 0; slots < 1 << SLOTS; slots++)
                {
                    NavigableMap<Integer, Group<T>> candidates = (slots & part.slots()) == 0 ? groups.get(new Key(stem, slots)) : null;
                    if (candidates != null && !candidates.isEmpty() && (earliest == null || candidates.firstKey() < earliest.getKey()))
                        earliest = candidates.firstEntry();
                }
                if (earliest != null)
                {
                    Group<T> group = earliest.getValue();
                    for (String name : stemsOf.get(group))
                        groups.get(new Key(name, group.slots())).remove(earliest.getKey());
                    return group;
                }
            }
            return null;
        }
    }

    private record AllSets(Map<ArmorType, Integer> numbers, List<List<ArmorType>> shown)
    {}

    /** @return a number shared by the pieces of one set and ascending in the order of the sets, or {@link #NONE}. Only to be asked once every definition is loaded. */
    public static int getSet(ArmorType type)
    {
        return SETS.get().numbers().getOrDefault(type, NONE);
    }

    /** @return the pieces to show for a set from head to feet, among them those borrowed from other sets */
    public static List<ArmorType> getShownPieces(int set)
    {
        return SETS.get().shown().get(set);
    }

    /** @return the place on the body, from 0 for the head to 3 for the feet */
    public static int getSlot(ArmorType type)
    {
        return switch (type.getArmorItemType())
        {
            case HELMET -> 0;
            case LEGGINGS -> 2;
            case BOOTS -> 3;
            default -> 1;
        };
    }

    private static AllSets findAll()
    {
        Map<IContentProvider, List<Piece<ArmorType>>> pieces = new LinkedHashMap<>();
        for (Supplier<?> entry : FlansMod.getItems(EnumType.ARMOR))
        {
            if (entry.get() instanceof CustomArmorItem item)
            {
                ArmorType type = item.getConfigType();
                // A piece shown in several ready-made versions needs more room than its place in a set
                boolean onlyBorrowed = !type.getReadyMade().isEmpty();
                pieces.computeIfAbsent(type.getContentPack(), pack -> new ArrayList<>()).add(new Piece<>(type, type.getOriginalShortName(), type.getName(), getSlot(type), onlyBorrowed));
            }
        }

        // An outfit can mix the pieces of several packs, while a set stays within one
        Map<IContentProvider, List<List<ArmorType>>> outfits = new HashMap<>();
        PlayerClass.packValues().stream().sorted(Comparator.comparing(PlayerClass::getShortName)).flatMap(playerClass -> playerClass.getOutfits().stream()).forEach(outfit ->
        {
            Map<IContentProvider, List<ArmorType>> byPack = new LinkedHashMap<>();
            outfit.forEach(type -> byPack.computeIfAbsent(type.getContentPack(), pack -> new ArrayList<>()).add(type));
            byPack.forEach((pack, worn) -> outfits.computeIfAbsent(pack, key -> new ArrayList<>()).add(worn));
        });

        Map<ArmorType, Integer> numbers = new HashMap<>();
        List<List<ArmorType>> shown = new ArrayList<>();
        for (Map.Entry<IContentProvider, List<Piece<ArmorType>>> pack : pieces.entrySet())
        {
            for (ArmorSet<ArmorType> set : find(pack.getValue(), outfits.getOrDefault(pack.getKey(), List.of())))
            {
                set.own().forEach(type -> numbers.put(type, shown.size()));
                shown.add(set.shown());
            }
        }
        return new AllSets(numbers, shown);
    }

    /**
     * @param outfits
     *            what is worn together, with at most one piece per slot counting
     * @return the sets in the order of their short names
     */
    static <T> List<ArmorSet<T>> find(Collection<Piece<T>> pieces, Collection<? extends Collection<T>> outfits)
    {
        Map<T, Piece<T>> free = new LinkedHashMap<>();
        pieces.stream().sorted(Comparator.comparing(piece -> piece.id().toLowerCase(Locale.ROOT))).forEach(piece -> free.put(piece.armor(), piece));
        Map<T, Piece<T>> known = Map.copyOf(free);
        free.values().removeIf(Piece::onlyBorrowed);

        List<Group<T>> sets = joinByName(free, takeSetsById(free));
        List<Map<Integer, Piece<T>>> worn = outfits.stream().map(outfit -> bySlot(outfit, known)).toList();
        return borrow(worn, free, joinByOutfit(worn, free, sets));
    }

    /** Fills the empty slots of the sets, and those beside the free pieces, from the outfits they are worn in. A free piece used for this gets its set there. */
    private static <T> List<ArmorSet<T>> borrow(List<Map<Integer, Piece<T>>> outfits, Map<T, Piece<T>> free, Collection<Group<T>> sets)
    {
        Map<T, List<Map<Integer, Piece<T>>>> outfitsWith = new HashMap<>();
        for (Map<Integer, Piece<T>> outfit : outfits)
            outfit.values().forEach(piece -> outfitsWith.computeIfAbsent(piece.armor(), key -> new ArrayList<>()).add(outfit));

        List<Group<T>> groups = new ArrayList<>(sets);
        free.values().forEach(piece -> groups.add(new Group<>(List.of(piece))));
        Map<ArmorSet<T>, String> firstIds = new LinkedHashMap<>();
        for (Group<T> group : groups)
        {
            // An earlier set may have taken the free piece
            if (!group.isSet() && !free.containsKey(group.first().armor()))
                continue;

            Map<Integer, Piece<T>> shown = new TreeMap<>();
            for (Map<Integer, Piece<T>> outfit : outfitsWith.getOrDefault(group.first().armor(), List.of()))
            {
                if (outfit.size() > shown.size() && group.isWornIn(outfit))
                    shown = new TreeMap<>(outfit);
            }
            shown.putAll(group.bySlot);
            if (shown.size() < SMALLEST_SET)
                continue;

            List<T> own = shown.values().stream().filter(piece -> group.contains(piece) || free.containsKey(piece.armor())).map(Piece::armor).toList();
            own.forEach(free::remove);
            firstIds.put(new ArmorSet<>(own, shown.values().stream().map(Piece::armor).toList()),
                group.bySlot.values().stream().map(piece -> piece.id().toLowerCase(Locale.ROOT)).min(Comparator.naturalOrder()).orElseThrow());
        }
        return firstIds.entrySet().stream().sorted(Map.Entry.comparingByValue()).map(Map.Entry::getKey).toList();
    }

    private static <T> Map<Integer, Piece<T>> bySlot(Collection<T> outfit, Map<T, Piece<T>> known)
    {
        Map<Integer, Piece<T>> worn = new TreeMap<>();
        for (T armor : outfit)
        {
            Piece<T> piece = known.get(armor);
            if (piece != null)
                worn.putIfAbsent(piece.slot(), piece);
        }
        return worn;
    }

    /** Makes sets of the pieces whose short names differ only in the body part. Several pieces for one slot make several sets. */
    private static <T> List<Group<T>> takeSetsById(Map<T, Piece<T>> free)
    {
        Map<String, Map<Integer, List<Piece<T>>>> byStem = new LinkedHashMap<>();
        for (Piece<T> piece : free.values())
        {
            String stem = withoutSlot(piece.id(), SLOT_IN_ID);
            if (!stem.isEmpty())
                byStem.computeIfAbsent(stem, key -> new TreeMap<>()).computeIfAbsent(piece.slot(), key -> new ArrayList<>()).add(piece);
        }

        List<Group<T>> sets = new ArrayList<>();
        for (Map<Integer, List<Piece<T>>> bySlot : byStem.values())
        {
            int most = bySlot.values().stream().mapToInt(List::size).max().orElse(0);
            for (int i = 0; i < most; i++)
            {
                int index = i;
                Group<T> set = new Group<>(bySlot.values().stream().filter(candidates -> index < candidates.size()).map(candidates -> candidates.get(index)).toList());
                if (!set.isSet())
                    break;
                sets.add(set);
                set.removeFrom(free);
            }
        }
        return sets;
    }

    /** Joins sets and free pieces whose display names differ only in the body part, as long as they do not need the same slot. */
    private static <T> List<Group<T>> joinByName(Map<T, Piece<T>> free, List<Group<T>> sets)
    {
        List<Group<T>> parts = new ArrayList<>(sets);
        free.values().forEach(piece -> parts.add(new Group<>(List.of(piece))));

        List<Group<T>> joined = new ArrayList<>();
        NameIndex<T> index = new NameIndex<>();
        for (Group<T> part : parts)
        {
            Set<String> stems = part.bySlot.values().stream().map(piece -> withoutSlot(piece.name(), SLOT_IN_NAME)).filter(stem -> !stem.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
            Group<T> set = index.takeWithRoomFor(part, stems);
            if (set == null)
            {
                set = part;
                joined.add(set);
            }
            else
                set.add(part);
            index.put(set, stems);
        }

        joined.removeIf(set -> !set.isSet());
        joined.forEach(set -> set.removeFrom(free));
        return joined;
    }

    /** Puts the sets that are worn whole in an outfit together with each other and with its free pieces. */
    private static <T> Collection<Group<T>> joinByOutfit(List<Map<Integer, Piece<T>>> outfits, Map<T, Piece<T>> free, List<Group<T>> sets)
    {
        Set<Group<T>> joined = new LinkedHashSet<>(sets);
        Map<T, Group<T>> setOf = new HashMap<>();
        for (Group<T> set : sets)
            set.bySlot.values().forEach(piece -> setOf.put(piece.armor(), set));

        for (Map<Integer, Piece<T>> outfit : outfits)
        {
            Set<Group<T>> wornWhole = outfit.values().stream().map(piece -> setOf.get(piece.armor())).filter(set -> set != null && set.isWornIn(outfit))
                .collect(Collectors.toCollection(LinkedHashSet::new));
            List<Piece<T>> single = outfit.values().stream().filter(piece -> free.containsKey(piece.armor())).toList();
            if (wornWhole.size() + single.size() < SMALLEST_SET)
                continue;

            Group<T> set = new Group<>(single);
            wornWhole.forEach(set::add);
            joined.removeAll(wornWhole);
            joined.add(set);
            set.bySlot.values().forEach(piece -> setOf.put(piece.armor(), set));
            set.removeFrom(free);
        }
        return joined;
    }

    /** @return what is left of a name without the words for a body part, or nothing when it has none */
    private static String withoutSlot(String name, Pattern slot)
    {
        String lowerCase = name.toLowerCase(Locale.ROOT);
        if (!slot.matcher(lowerCase).find())
            return "";
        return NOT_A_WORD.matcher(slot.matcher(lowerCase).replaceAll(" ")).replaceAll(" ").strip();
    }
}
