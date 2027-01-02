package com.flansmodultimate.common.driveables;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The weapons of a diving vehicle that cannot fire while it is submerged, such as its deck gun:
 * {@code SurfaceOnlyWeapons <Primary|Secondary|Seats|seat number> ...}.
 *
 * @param seats
 *            whether the guns of all seats are locked
 * @param seatIndices
 *            the seats whose guns are locked besides
 */
public record SurfaceOnlyWeapons(boolean primary, boolean secondary, boolean seats, Set<Integer> seatIndices)
{
    public static final SurfaceOnlyWeapons NONE = new SurfaceOnlyWeapons(false, false, false, Set.of());

    /** @param lines the values of every {@code SurfaceOnlyWeapons} line; they add up */
    public static SurfaceOnlyWeapons read(List<String[]> lines, Consumer<String> warn)
    {
        boolean primary = false;
        boolean secondary = false;
        boolean seats = false;
        Set<Integer> indices = new HashSet<>();
        for (String[] values : lines)
        {
            for (String value : values)
            {
                switch (value.toLowerCase(Locale.ROOT))
                {
                    case "primary" -> primary = true;
                    case "secondary" -> secondary = true;
                    case "seats" -> seats = true;
                    default -> readSeat(value, indices, warn);
                }
            }
        }
        return new SurfaceOnlyWeapons(primary, secondary, seats, Set.copyOf(indices));
    }

    private static void readSeat(String value, Set<Integer> indices, Consumer<String> warn)
    {
        try
        {
            indices.add(Integer.parseInt(value));
        }
        catch (NumberFormatException ex)
        {
            warn.accept("SurfaceOnlyWeapons knows Primary, Secondary, Seats and seat numbers, not " + value);
        }
    }

    public boolean locksBank(boolean ofSecondary)
    {
        return ofSecondary ? secondary : primary;
    }

    public boolean locksSeat(int seat)
    {
        return seats || seatIndices.contains(seat);
    }
}
