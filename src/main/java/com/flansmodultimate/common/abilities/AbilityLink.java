package com.flansmodultimate.common.abilities;

import java.util.ArrayList;
import java.util.List;

/**
 * One reach of a held ability from an entity to another, by their ids.
 *
 * @param blocked whether the other one stops it with a raised blade
 */
public record AbilityLink(int from, int to, boolean blocked)
{
    private static final int NUMBERS = 3;

    /** Links as plain numbers for a message. */
    public static int[] pack(List<AbilityLink> links)
    {
        int[] numbers = new int[links.size() * NUMBERS];
        int i = 0;
        for (AbilityLink link : links)
        {
            numbers[i++] = link.from;
            numbers[i++] = link.to;
            numbers[i++] = link.blocked ? 1 : 0;
        }
        return numbers;
    }

    public static List<AbilityLink> unpack(int[] numbers)
    {
        List<AbilityLink> links = new ArrayList<>(numbers.length / NUMBERS);
        for (int i = 0; i + NUMBERS <= numbers.length; i += NUMBERS)
            links.add(new AbilityLink(numbers[i], numbers[i + 1], numbers[i + 2] != 0));
        return links;
    }
}
