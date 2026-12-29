package com.flansmodultimate.client.creative;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmorTabLayoutTest
{
    /** Items are written as pack, set or a dash for none, slot and an optional letter. */
    private static String arrange(String... items)
    {
        return String.join("|", ArmorTabLayout.arrange(List.of(items),
            item -> new ArmorTabLayout.Place(item.substring(0, 1), item.charAt(1) == '-' ? null : Integer.valueOf(item.substring(1, 2)), item.charAt(2) - '0'), "."));
    }

    @Test
    void twoSetsShareARowWithAnEmptyColumnBetween()
    {
        assertEquals("a00|a01|a02|a03|.|a10|a11|a12|a13", arrange("a00", "a01", "a02", "a03", "a10", "a11", "a12", "a13"));
    }

    @Test
    void missingPiecesLeaveTheirSlotEmpty()
    {
        assertEquals("a00|.|a02|.|.|.|a11|.|.|a20", arrange("a00", "a02", "a11", "a20"));
    }

    @Test
    void piecesWithoutASetFollowCloseTogetherInTheirOwnRow()
    {
        assertEquals("a00|a01|.|.|.|.|.|.|.|a-0x|a-0y|a-3z", arrange("a00", "a01", "a-0x", "a-0y", "a-3z"));
    }

    @Test
    void everyPackStartsInANewRow()
    {
        assertEquals("a-0|.|.|.|.|.|.|.|.|b10|b11|.|.|.|.|.|.|.|c20|c21", arrange("a-0", "b10", "b11", "c20", "c21"));
    }

    @Test
    void nothingStaysNothing()
    {
        assertTrue(ArmorTabLayout.arrange(List.<String>of(), item -> null, ".").isEmpty());
    }
}
