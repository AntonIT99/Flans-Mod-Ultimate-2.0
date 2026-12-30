package com.flansmodultimate.common;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StarterKitTest
{
    @Test
    void readsAnItemAndHowMany()
    {
        assertEquals(Optional.of(new StarterKit.Entry("minecraft:bread", 16)), StarterKit.parse("minecraft:bread 16"));
        assertEquals(Optional.of(new StarterKit.Entry("flansmod:handbook", 1)), StarterKit.parse(" flansmod:handbook "));
        assertEquals(Optional.of(new StarterKit.Entry(StarterKit.RANDOM_GUN, 1)), StarterKit.parse("gun"));
    }

    @Test
    void refusesWhatIsNoItem()
    {
        assertFalse(StarterKit.isValidEntry("bread"));
        assertFalse(StarterKit.isValidEntry("minecraft:bread 0"));
        assertFalse(StarterKit.isValidEntry("minecraft:bread 100"));
        assertFalse(StarterKit.isValidEntry("minecraft:Bread x"));
        assertFalse(StarterKit.isValidEntry(3));
    }

    @Test
    void acceptsItsOwnDefaults()
    {
        assertTrue(StarterKit.DEFAULT_ITEMS.stream().allMatch(StarterKit::isValidEntry));
    }
}
