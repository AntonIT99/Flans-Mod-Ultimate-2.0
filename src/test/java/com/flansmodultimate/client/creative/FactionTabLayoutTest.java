package com.flansmodultimate.client.creative;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class FactionTabLayoutTest
{
    private static final String NONE = "-";

    /** Items are written as type or type@paintjob. One that the tab lacks in its paintjob is shown with a star. */
    private static List<String> arrange(List<String> items, List<List<String>> factions)
    {
        return FactionTabLayout.arrange(FactionTabLayout.group(items, item -> item, used -> used.split("@")[0], factions), (item, issued) -> issued == null ? item : "*" + issued, NONE);
    }

    private static List<String> row(String... items)
    {
        List<String> row = new ArrayList<>(List.of(items));
        row.addAll(Collections.nCopies(ArmorTabLayout.COLUMNS - items.length, NONE));
        return row;
    }

    private static List<String> join(List<List<String>> rows)
    {
        return rows.stream().flatMap(List::stream).toList();
    }

    @Test
    void eachFactionHasABlockAndTheRestComesLast()
    {
        assertEquals(join(List.of(row("rifle", "helmet"), row(), row("pistol", "rifle"), row(), List.of("unused"))),
            arrange(List.of("helmet", "pistol", "rifle", "unused"), List.of(List.of("rifle", "helmet"), List.of("pistol", "rifle"))));
    }

    @Test
    void aPaintjobTheTabLacksIsShownInsteadOfThePlainItem()
    {
        assertEquals(List.of("*helmet@blue", "gun@red"), arrange(List.of("helmet", "gun@red"), List.of(List.of("helmet@blue", "gun@red", "hidden@red"))));
    }

    @Test
    void factionsWithNothingOrTheSameItemsGetNoBlock()
    {
        assertEquals(List.of("rifle", "pistol"), arrange(List.of("pistol", "rifle"), List.of(List.of("tank"), List.of("rifle", "pistol"), List.of("rifle", "pistol", "tank"))));
    }

    @Test
    void aFullRowIsFollowedByOneEmptyRow()
    {
        List<String> nine = List.of("1", "2", "3", "4", "5", "6", "7", "8", "9");
        List<String> items = new ArrayList<>(nine);
        items.add("10");
        assertEquals(18, arrange(items, List.of(nine)).indexOf("10"));
    }

    @Test
    void manyFactionsAreArrangedQuickly()
    {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < 50_000; i++)
            items.add("item" + i);
        List<List<String>> factions = new ArrayList<>();
        for (int i = 0; i < 1_000; i++)
            factions.add(items.subList(i * 40, i * 40 + 100));
        assertTimeout(Duration.ofSeconds(3), () -> arrange(items, factions));
    }
}
