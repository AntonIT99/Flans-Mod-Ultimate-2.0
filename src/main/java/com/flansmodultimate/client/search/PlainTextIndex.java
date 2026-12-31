package com.flansmodultimate.client.search;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the entries with a line that contains a text, by looking through the lines.
 * <p>
 * The game sorts every ending of every line instead, which makes a search instant but takes many seconds for the tooltips of
 * thousands of items. Looking through them takes milliseconds, because items share most of their lines and each is kept once.
 */
public final class PlainTextIndex<T>
{
    private final List<T> entries = new ArrayList<>();
    private final Map<String, IntList> entriesByLine = new LinkedHashMap<>();

    /** Adds a line of an entry. The lines of an entry come one after the other. */
    public void add(T entry, String line)
    {
        if (entries.isEmpty() || entries.get(entries.size() - 1) != entry)
            entries.add(entry);
        entriesByLine.computeIfAbsent(line, key -> new IntArrayList(1)).add(entries.size() - 1);
    }

    /** @return the entries with a line that contains the text, each once and in the sequence they were added */
    public List<T> search(String text)
    {
        BitSet found = new BitSet(entries.size());
        entriesByLine.forEach((line, indexes) ->
        {
            if (line.contains(text))
                indexes.forEach(found::set);
        });
        Set<T> results = new LinkedHashSet<>();
        found.stream().forEach(index -> results.add(entries.get(index)));
        return new ArrayList<>(results);
    }
}
