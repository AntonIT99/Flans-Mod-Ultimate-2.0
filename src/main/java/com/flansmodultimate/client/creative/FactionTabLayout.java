package com.flansmodultimate.client.creative;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** Places what each faction uses in a block of its own, with an empty row between the blocks. What no faction uses comes last. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FactionTabLayout
{
    private static final int COLUMNS = ArmorTabLayout.COLUMNS;

    /**
     * An item in the block of a faction.
     *
     * @param issued
     *            what the faction uses, when the tab only has the plain version of it; else null
     */
    public record Entry<T, K>(T item, @Nullable K issued)
    {}

    /**
     * @param keyOf
     *            what an item is; several items may be the same
     * @param plainOf
     *            the plain version of what a faction uses
     * @param factions
     *            what each faction uses, in the sequence in which it is shown
     * @return a block for each faction that uses any of the items, without repeating a block that looks the same as one before, and a last one with the other items
     */
    public static <T, K> List<List<Entry<T, K>>> group(Collection<T> items, Function<T, K> keyOf, UnaryOperator<K> plainOf, Collection<? extends Collection<K>> factions)
    {
        Map<K, List<T>> byKey = new HashMap<>();
        for (T item : items)
            byKey.computeIfAbsent(keyOf.apply(item), key -> new ArrayList<>()).add(item);

        Set<List<Entry<T, K>>> blocks = new LinkedHashSet<>();
        Set<T> placed = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Collection<K> faction : factions)
        {
            List<Entry<T, K>> block = new ArrayList<>();
            for (K used : faction)
            {
                if (byKey.containsKey(used))
                    byKey.get(used).forEach(item -> block.add(new Entry<>(item, null)));
                else if (byKey.containsKey(plainOf.apply(used)))
                    block.add(new Entry<>(byKey.get(plainOf.apply(used)).get(0), used));
            }
            block.forEach(entry -> placed.add(entry.item()));
            if (!block.isEmpty())
                blocks.add(block);
        }

        List<List<Entry<T, K>>> result = new ArrayList<>(blocks);
        result.add(items.stream().filter(item -> !placed.contains(item)).map(item -> new Entry<T, K>(item, null)).toList());
        return result;
    }

    /**
     * @param show
     *            makes the item of a cell from an item of the tab and what the faction uses instead of it, which can be null
     * @param empty
     *            stands for an empty slot
     */
    public static <T, K> List<T> arrange(List<List<Entry<T, K>>> blocks, BiFunction<T, K, T> show, T empty)
    {
        List<T> cells = new ArrayList<>();
        for (List<Entry<T, K>> block : blocks)
        {
            if (block.isEmpty())
                continue;
            int start = cells.isEmpty() ? 0 : ((cells.size() + COLUMNS - 1) / COLUMNS + 1) * COLUMNS;
            while (cells.size() < start)
                cells.add(empty);
            block.forEach(entry -> cells.add(show.apply(entry.item(), entry.issued())));
        }
        return cells;
    }
}
