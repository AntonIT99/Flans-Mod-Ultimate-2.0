package com.flansmodultimate.client.creative;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Places guns in the nine columns of a creative tab, each followed by its paintjobs and the ammunition it takes. Sets share a row as far as they
 * fit, with an empty slot between them. Behind the sets of a content pack come its guns without paintjobs and ammunition, then the ammunition that no gun takes.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GunTabLayout
{
    private static final int COLUMNS = ArmorTabLayout.COLUMNS;

    /**
     * @param items
     *            sorted by pack, with the painted versions of a gun behind it
     * @param typeOf
     *            the definition shared by the versions of a gun
     * @param ammoOf
     *            what a gun takes; only what is among the items is shown
     * @param empty
     *            stands for an empty slot
     */
    public static <T, K> List<T> arrange(List<T> items, Function<T, String> packOf, Function<T, K> typeOf, Predicate<K> isGun, Function<K, ? extends Collection<? extends K>> ammoOf,
        T empty)
    {
        Map<K, List<T>> ammo = new LinkedHashMap<>();
        Map<String, Map<K, List<T>>> packs = new LinkedHashMap<>();
        for (T item : items)
        {
            K type = typeOf.apply(item);
            Map<K, List<T>> guns = packs.computeIfAbsent(packOf.apply(item), pack -> new LinkedHashMap<>());
            (isGun.test(type) ? guns : ammo).computeIfAbsent(type, key -> new ArrayList<>()).add(item);
        }

        Set<K> taken = new HashSet<>();
        Map<String, List<T>> single = new LinkedHashMap<>();
        packs.forEach((pack, guns) -> guns.entrySet().removeIf(gun ->
        {
            List<T> set = gun.getValue();
            for (K type : new LinkedHashSet<K>(ammoOf.apply(gun.getKey())))
            {
                if (ammo.containsKey(type))
                {
                    set.addAll(ammo.get(type));
                    taken.add(type);
                }
            }
            if (set.size() > 1)
                return false;
            single.computeIfAbsent(pack, key -> new ArrayList<>()).addAll(set);
            return true;
        }));
        ammo.forEach((type, stacks) ->
        {
            if (!taken.contains(type))
                single.computeIfAbsent(packOf.apply(stacks.get(0)), key -> new ArrayList<>()).addAll(stacks);
        });

        List<T> cells = new ArrayList<>();
        packs.forEach((pack, guns) ->
        {
            for (List<T> set : guns.values())
            {
                int column = cells.size() % COLUMNS;
                fill(cells, column + 1 + set.size() > COLUMNS ? startOfRow(cells.size()) : cells.size() + (column == 0 ? 0 : 1), empty);
                cells.addAll(set);
            }
            fill(cells, startOfRow(cells.size()), empty);
            cells.addAll(single.getOrDefault(pack, List.of()));
            fill(cells, startOfRow(cells.size()), empty);
        });
        return cells;
    }

    /** @return the first cell of the next row that is still empty */
    private static int startOfRow(int cells)
    {
        return (cells + COLUMNS - 1) / COLUMNS * COLUMNS;
    }

    private static <T> void fill(List<T> cells, int size, T empty)
    {
        while (cells.size() < size)
            cells.add(empty);
    }
}
