package com.flansmodultimate.common.outside;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * Picks the nearest of many up to a limit. What already shows may be somewhat further away than the rest, so that nothing at the edge
 * comes and goes all the time.
 */
final class OutsideChoice<T>
{
    /** How much further away something may be that already shows. */
    private static final double KEEP = 1.15D;

    private final int limit;
    private final Predicate<T> shown;
    private final List<Candidate<T>> candidates = new ArrayList<>();

    private record Candidate<T>(T value, double rank)
    {}

    OutsideChoice(int limit, Predicate<T> shown)
    {
        this.limit = limit;
        this.shown = shown;
    }

    void offer(T value, double distanceSquared, double range)
    {
        if (range <= 0D || limit <= 0)
            return;
        double reach = range * KEEP;
        if (distanceSquared > reach * reach)
            return;
        boolean kept = shown.test(value);
        if (kept || distanceSquared <= range * range)
            candidates.add(new Candidate<>(value, kept ? distanceSquared / (KEEP * KEEP) : distanceSquared));
    }

    List<T> nearest()
    {
        if (candidates.size() > limit)
            candidates.sort(Comparator.comparingDouble(Candidate::rank));
        return candidates.stream().limit(limit).map(Candidate::value).toList();
    }
}
