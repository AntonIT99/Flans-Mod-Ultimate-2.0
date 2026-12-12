package com.flansmodultimate.common.update;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A module version the way its release tags and its mod metadata write it: dot separated numbers, optionally
 * followed by a label such as {@code -beta2}. Missing numbers count as zero, so {@code 2.4} and {@code 2.4.0}
 * are the same version, and a labelled version comes before the plain version it leads up to.
 */
public record ReleaseVersion(List<Integer> numbers, String label) implements Comparable<ReleaseVersion>
{
    /** Keeps a number inside an int, so that a tag of digits alone cannot overflow the comparison. */
    private static final int MAX_DIGITS = 9;

    /** The version {@code text} names, or null when it names none, as the {@code NONE} of a development build does. */
    @Nullable
    public static ReleaseVersion parse(@Nullable String text)
    {
        if (text == null)
            return null;

        String trimmed = text.strip();
        if (!trimmed.isEmpty() && (trimmed.charAt(0) == 'v' || trimmed.charAt(0) == 'V'))
            trimmed = trimmed.substring(1);

        int end = 0;
        while (end < trimmed.length() && (Character.isDigit(trimmed.charAt(end)) || trimmed.charAt(end) == '.'))
            end++;

        List<Integer> numbers = new ArrayList<>();
        for (String part : trimmed.substring(0, end).split("\\.", -1))
        {
            if (part.isEmpty() || part.length() > MAX_DIGITS)
                return null;
            numbers.add(Integer.parseInt(part));
        }
        return numbers.isEmpty() ? null : new ReleaseVersion(List.copyOf(numbers), trimmed.substring(end));
    }

    @Override
    public int compareTo(ReleaseVersion other)
    {
        for (int index = 0; index < Math.max(numbers.size(), other.numbers.size()); index++)
        {
            int compared = Integer.compare(number(index), other.number(index));
            if (compared != 0)
                return compared;
        }
        // A release outranks the pre-releases leading up to it, which carry a label
        if (label.isEmpty() != other.label.isEmpty())
            return label.isEmpty() ? 1 : -1;
        return label.compareToIgnoreCase(other.label);
    }

    public boolean isNewerThan(ReleaseVersion other)
    {
        return compareTo(other) > 0;
    }

    private int number(int index)
    {
        return index < numbers.size() ? numbers.get(index) : 0;
    }

    @Override
    public String toString()
    {
        StringBuilder text = new StringBuilder();
        for (int number : numbers)
        {
            if (!text.isEmpty())
                text.append('.');
            text.append(number);
        }
        return text.append(label).toString();
    }
}
