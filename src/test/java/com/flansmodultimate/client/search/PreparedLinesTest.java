package com.flansmodultimate.client.search;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PreparedLinesTest
{
    private final List<String> read = new ArrayList<>();
    private final PreparedLines<String, String> lines = new PreparedLines<>(entry ->
    {
        read.add(entry);
        if (entry.equals("broken"))
            throw new IllegalStateException("broken tooltip");
        return List.of(entry, new String("shared"));
    });

    @Test
    void readsAFewEntriesAtATimeAndEachOnce()
    {
        lines.restart(List.of("m4", "tiger", "m1"));
        lines.advance(() -> false);
        assertEquals(List.of("m4"), read, "one entry even without time");
        assertNull(lines.get("tiger"));
        assertFalse(lines.isDone());

        lines.advance(() -> true);
        lines.advance(() -> true);
        assertTrue(lines.isDone());
        assertEquals(List.of("m4", "tiger", "m1"), read);
        assertEquals(List.of("tiger", "shared"), lines.get("tiger"));
        assertSame(lines.get("m4").get(1), lines.get("m1").get(1), "equal lines are kept once");
    }

    @Test
    void aRestartForgetsEverything()
    {
        lines.restart(List.of("m4"));
        lines.advance(() -> true);
        lines.restart(List.of("tiger"));
        assertNull(lines.get("m4"));
        assertFalse(lines.isDone());
    }

    @Test
    void aBrokenEntryIsLeftToTheSearch()
    {
        lines.restart(List.of("broken", "m4"));
        lines.advance(() -> true);
        assertTrue(lines.isDone());
        assertNull(lines.get("broken"));
        assertNotNull(lines.get("m4"));
    }
}
