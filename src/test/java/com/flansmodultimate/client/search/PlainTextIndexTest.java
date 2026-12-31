package com.flansmodultimate.client.search;

import org.junit.jupiter.api.Test;

import net.minecraft.client.searchtree.SuffixArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class PlainTextIndexTest
{
    /** Mixins do not apply in unit tests, so the game's own search is here to compare with. */
    @Test
    void findsWhatTheGameFinds()
    {
        Random random = new Random(7);
        PlainTextIndex<Integer> index = new PlainTextIndex<>();
        SuffixArray<Integer> original = new SuffixArray<>();
        for (int entry = 0; entry < 100; entry++)
        {
            for (int line = 0; line < 4; line++)
            {
                String text = randomText(random, 1 + random.nextInt(12));
                index.add(entry, text);
                original.add(entry, text);
            }
        }
        original.generate();

        List<String> queries = new ArrayList<>(List.of("a", "ab", "zzz"));
        for (int i = 0; i < 200; i++)
            queries.add(randomText(random, 1 + random.nextInt(4)));
        for (String query : queries)
            assertEquals(original.search(query), index.search(query), query);
    }

    @Test
    void listsAnEntryOnceInTheSequenceOfTheEntries()
    {
        PlainTextIndex<String> index = new PlainTextIndex<>();
        index.add("tiger", "heavy tank");
        index.add("tiger", "tank gun");
        index.add("mg 42", "machine gun");
        index.add("panther", "heavy tank");

        assertEquals(List.of("tiger", "panther"), index.search("tank"));
        assertEquals(List.of("tiger", "mg 42"), index.search("gun"));
        assertEquals(List.of(), index.search("heavy tank gun"), "a text does not reach over two lines");
        assertEquals(List.of(), new PlainTextIndex<String>().search("tank"));
    }

    private static String randomText(Random random, int length)
    {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < length; i++)
            text.append((char) ('a' + random.nextInt(3)));
        return text.toString();
    }
}
