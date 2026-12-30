package com.flansmodultimate.client.creative;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GunTabLayoutTest
{
    private static final String NONE = "-";

    /** Items are written as pack/type or pack/type/paintjob. Types that begin with "gun" are guns. */
    private static List<String> arrange(Map<String, List<String>> ammo, List<String> items)
    {
        return GunTabLayout.arrange(items, item -> item.split("/")[0], item -> item.split("/")[1], type -> type.startsWith("gun"), type -> ammo.getOrDefault(type, List.of()), NONE);
    }

    @Test
    void setsShareARowWithAnEmptySlotBetween()
    {
        assertEquals(List.of("a/gun1", "a/gun1/red", "a/mag", NONE, "a/gun2", "a/mag", NONE, NONE, NONE),
            arrange(Map.of("gun1", List.of("mag"), "gun2", List.of("mag")), List.of("a/mag", "a/gun1", "a/gun1/red", "a/gun2")));
    }

    @Test
    void aSetThatDoesNotFitBeginsARow()
    {
        List<String> cells = arrange(Map.of("gun1", List.of("mag"), "gun2", List.of("m1", "m2", "m3", "m4"), "gun3", List.of("mag")),
            List.of("a/gun1", "a/gun2", "a/gun3", "a/mag", "a/m1", "a/m2", "a/m3", "a/m4"));
        assertEquals(0, cells.indexOf("a/gun1"));
        assertEquals(3, cells.indexOf("a/gun2"));
        assertEquals(9, cells.indexOf("a/gun3"));
    }

    @Test
    void aFullRowIsNotFollowedByAnEmptyOne()
    {
        List<String> ammo = List.of("m1", "m2", "m3", "m4", "m5", "m6", "m7", "m8");
        List<String> items = new ArrayList<>(List.of("a/gun1", "a/gun2"));
        ammo.forEach(type -> items.add("a/" + type));
        assertEquals(9, arrange(Map.of("gun1", ammo, "gun2", ammo), items).indexOf("a/gun2"));
    }

    @Test
    void whatIsInNoSetFollowsTheSetsOfItsPack()
    {
        assertEquals(List.of("a/gun1", "a/mag", NONE, NONE, NONE, NONE, NONE, NONE, NONE, "a/gunKnife", "a/loose", NONE, NONE, NONE, NONE, NONE, NONE, NONE, "b/other", NONE, NONE, NONE,
            NONE, NONE, NONE, NONE, NONE), arrange(Map.of("gun1", List.of("mag", "hidden")), List.of("a/loose", "a/mag", "a/gun1", "a/gunKnife", "b/other")));
    }

    @Test
    void ammunitionOfAnotherPackIsShownWithTheGun()
    {
        List<String> cells = arrange(Map.of("gun1", List.of("mag")), List.of("a/gun1", "b/mag"));
        assertEquals(List.of("a/gun1", "b/mag"), cells.subList(0, 2));
        assertEquals(1, cells.stream().filter("b/mag"::equals).count());
    }

    @Test
    void manyGunsAreArrangedQuickly()
    {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < 50_000; i++)
        {
            items.add("a/gun" + i);
            items.add("a/mag" + i);
        }
        List<String> cells = assertTimeout(Duration.ofSeconds(10), () -> GunTabLayout.arrange(items, item -> "a", item -> item.substring(2), type -> type.startsWith("gun"),
            type -> List.of("mag" + type.substring(3)), NONE));
        assertTrue(cells.containsAll(List.of("a/gun49999", "a/mag49999")));
        assertEquals((50_000 + 2) / 3 * 9, cells.size());
    }
}
