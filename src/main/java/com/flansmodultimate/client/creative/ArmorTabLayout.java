package com.flansmodultimate.client.creative;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntFunction;

/** Places armor in the nine columns of a creative tab: two sets side by side with an empty column between them, then the pieces without a set. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ArmorTabLayout
{
    public static final int COLUMNS = 9;

    private static final int SETS_PER_ROW = 2;
    private static final int SECOND_SET_COLUMN = 5;

    /**
     * Where a piece belongs.
     *
     * @param set
     *            its set, or null for a piece without one
     * @param slot
     *            its place on the body, from 0 for the head to 3 for the feet
     */
    public record Place(String pack, Integer set, int slot)
    {}

    /**
     * @param items
     *            sorted by pack, then by set with the pieces without a set last
     * @param shownBySlot
     *            everything to show for a set, among it the pieces borrowed from other sets
     * @param empty
     *            stands for an empty slot
     */
    public static <T> List<T> arrange(List<T> items, Function<T, Place> placeOf, IntFunction<Map<Integer, T>> shownBySlot, T empty)
    {
        List<T> cells = new ArrayList<>();
        Place previous = null;
        int start = 0;
        int setInPack = 0;
        for (T item : items)
        {
            Place place = placeOf.apply(item);
            boolean newPack = previous == null || !previous.pack().equals(place.pack());
            boolean endOfSets = !newPack && previous.set() != null && place.set() == null;
            if (newPack || endOfSets)
            {
                fill(cells, (cells.size() + COLUMNS - 1) / COLUMNS * COLUMNS, empty);
                start = cells.size();
                setInPack = 0;
            }
            else if (!Objects.equals(previous.set(), place.set()))
                setInPack++;

            if (place.set() == null)
                cells.add(item);
            else
            {
                int firstCell = start + setInPack / SETS_PER_ROW * COLUMNS + setInPack % SETS_PER_ROW * SECOND_SET_COLUMN;
                if (newPack || !Objects.equals(previous.set(), place.set()))
                    shownBySlot.apply(place.set()).forEach((slot, shown) -> put(cells, firstCell + slot, shown, empty));
                put(cells, firstCell + place.slot(), item, empty);
            }
            previous = place;
        }
        return cells;
    }

    private static <T> void put(List<T> cells, int cell, T item, T empty)
    {
        fill(cells, cell + 1, empty);
        cells.set(cell, item);
    }

    private static <T> void fill(List<T> cells, int size, T empty)
    {
        while (cells.size() < size)
            cells.add(empty);
    }
}
