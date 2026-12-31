package com.flansmodultimate.client.search;

import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** Reads the lines of many entries bit by bit and keeps them, so that they are at hand when all are needed at once. */
final class PreparedLines<T, L>
{
    private final Function<T, List<L>> reader;
    private final Map<T, List<L>> linesByEntry = new IdentityHashMap<>();
    /** Entries share most of their lines, so each is kept once. */
    private final Map<L, L> knownLines = new HashMap<>();
    private Iterator<T> remaining = List.<T>of().iterator();

    PreparedLines(Function<T, List<L>> reader)
    {
        this.reader = reader;
    }

    /** Forgets all lines and starts over with these entries. */
    void restart(Collection<T> entries)
    {
        linesByEntry.clear();
        knownLines.clear();
        remaining = List.copyOf(entries).iterator();
    }

    /** Reads entries while time is left, at least one. */
    void advance(BooleanSupplier timeLeft)
    {
        while (remaining.hasNext())
        {
            read(remaining.next());
            if (!timeLeft.getAsBoolean())
                return;
        }
    }

    boolean isDone()
    {
        return !remaining.hasNext();
    }

    int size()
    {
        return linesByEntry.size();
    }

    /** @return the lines of this very entry, or null when they were not read yet */
    @Nullable
    List<L> get(T entry)
    {
        return linesByEntry.get(entry);
    }

    private void read(T entry)
    {
        List<L> lines;
        try
        {
            lines = reader.apply(entry);
        }
        catch (RuntimeException e)
        {
            // Left out, so that a broken tooltip only shows where the game itself reads it.
            return;
        }
        linesByEntry.put(entry, lines.stream().map(line -> knownLines.computeIfAbsent(line, Function.identity())).toList());
    }
}
