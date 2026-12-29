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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Finds out which armor pieces of a content pack belong together, so that the creative tab can show them side by side. Definitions do not say it, so it is
 * read from their short names, then from their display names, and at last from what the player classes wear.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmorSets
{
    /** The set of a piece that belongs to none. Sorts behind every set. */
    public static final int NONE = Integer.MAX_VALUE;

    private static final int SMALLEST_SET = 2;
    /** Short names are written in one word, so only words that hardly occur inside others count. */
    private static final Pattern SLOT_IN_ID = Pattern.compile("helmet|chestplate|chest|body|tunic|jacket|armou?r|leggings|legs|pants|trousers|boots|shoes|hat$");
    private static final Pattern SLOT_IN_NAME = Pattern.compile("\\b(?:helmets?|hats?|heads?|caps?|hoods?|masks?|chestplates?|chests?|body|tunics?|coats?|jackets?|vests?|shirts?|torso|uniforms?|robes?"
        + "|armou?rs?|leggings?|legs?|pants|trousers|boots?|shoes?|feet)\\b");
    private static final Pattern NOT_A_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    /** Fixed once registration has ended, like the items themselves. */
    private static final Supplier<Map<ArmorType, Integer>> SETS = Suppliers.memoize(ArmorSets::findAll);

    /** An armor piece as the search sees it, with its place on the body from 0 for the head to 3 for the feet. */
    record Piece<T>(T armor, String id, String name, int slot)
    {}

    /** @return a number shared by the pieces of one set and ascending in the order of the sets, or {@link #NONE}. Only to be asked once every definition is loaded. */
    public static int getSet(ArmorType type)
    {
        return SETS.get().getOrDefault(type, NONE);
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

    private static Map<ArmorType, Integer> findAll()
    {
        Map<IContentProvider, List<Piece<ArmorType>>> pieces = new LinkedHashMap<>();
        for (Supplier<?> entry : FlansMod.getItems(EnumType.ARMOR))
        {
            // A piece shown in several ready-made versions needs more room than its place in a set
            if (entry.get() instanceof CustomArmorItem item && item.getConfigType().getReadyMade().isEmpty())
            {
                ArmorType type = item.getConfigType();
                pieces.computeIfAbsent(type.getContentPack(), pack -> new ArrayList<>()).add(new Piece<>(type, type.getOriginalShortName(), type.getName(), getSlot(type)));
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
        int number = 0;
        for (Map.Entry<IContentProvider, List<Piece<ArmorType>>> pack : pieces.entrySet())
        {
            for (List<ArmorType> set : find(pack.getValue(), outfits.getOrDefault(pack.getKey(), List.of())))
            {
                for (ArmorType type : set)
                    numbers.put(type, number);
                number++;
            }
        }
        return numbers;
    }

    /**
     * @param outfits
     *            what is worn together, with at most one piece per slot counting
     * @return the sets in the order of their short names, each from head to feet with one piece per slot at most. A piece is in one set only.
     */
    static <T> List<List<T>> find(Collection<Piece<T>> pieces, Collection<? extends Collection<T>> outfits)
    {
        Map<T, Piece<T>> free = new LinkedHashMap<>();
        pieces.stream().sorted(Comparator.comparing(piece -> piece.id().toLowerCase(Locale.ROOT))).forEach(piece -> free.put(piece.armor(), piece));
        Map<T, Piece<T>> known = Map.copyOf(free);

        List<List<Piece<T>>> sets = new ArrayList<>();
        takeSets(free, sets, piece -> withoutSlot(piece.id(), SLOT_IN_ID));
        takeSets(free, sets, piece -> withoutSlot(piece.name(), SLOT_IN_NAME));
        for (Collection<T> outfit : outfits)
            joinOutfit(outfit, known, free, sets);

        sets.forEach(set -> set.sort(Comparator.comparingInt(Piece::slot)));
        sets.sort(Comparator.comparing(set -> set.stream().map(piece -> piece.id().toLowerCase(Locale.ROOT)).min(Comparator.naturalOrder()).orElseThrow()));
        return sets.stream().map(set -> set.stream().map(Piece::armor).toList()).toList();
    }

    /** Makes sets of the free pieces that share a stem. Several pieces for one slot make several sets. */
    private static <T> void takeSets(Map<T, Piece<T>> free, List<List<Piece<T>>> sets, Function<Piece<T>, String> stemOf)
    {
        Map<String, Map<Integer, List<Piece<T>>>> byStem = new LinkedHashMap<>();
        for (Piece<T> piece : free.values())
        {
            String stem = stemOf.apply(piece);
            if (!stem.isEmpty())
                byStem.computeIfAbsent(stem, key -> new TreeMap<>()).computeIfAbsent(piece.slot(), key -> new ArrayList<>()).add(piece);
        }
        for (Map<Integer, List<Piece<T>>> bySlot : byStem.values())
        {
            int most = bySlot.values().stream().mapToInt(List::size).max().orElse(0);
            for (int i = 0; i < most; i++)
            {
                int index = i;
                List<Piece<T>> set = new ArrayList<>(bySlot.values().stream().filter(candidates -> index < candidates.size()).map(candidates -> candidates.get(index)).toList());
                if (set.size() < SMALLEST_SET)
                    break;
                sets.add(set);
                set.forEach(piece -> free.remove(piece.armor()));
            }
        }
    }

    /** Puts the sets that are worn whole in an outfit together with each other and with its free pieces. */
    private static <T> void joinOutfit(Collection<T> outfit, Map<T, Piece<T>> known, Map<T, Piece<T>> free, List<List<Piece<T>>> sets)
    {
        Map<Integer, Piece<T>> worn = new TreeMap<>();
        for (T armor : outfit)
        {
            Piece<T> piece = known.get(armor);
            if (piece != null)
                worn.putIfAbsent(piece.slot(), piece);
        }
        List<List<Piece<T>>> wornWhole = sets.stream().filter(set -> worn.values().containsAll(set)).toList();
        List<Piece<T>> single = worn.values().stream().filter(piece -> free.containsKey(piece.armor())).toList();
        if (wornWhole.size() + single.size() < SMALLEST_SET)
            return;

        List<Piece<T>> joined = new ArrayList<>(single);
        wornWhole.forEach(joined::addAll);
        sets.removeAll(wornWhole);
        sets.add(joined);
        single.forEach(piece -> free.remove(piece.armor()));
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
