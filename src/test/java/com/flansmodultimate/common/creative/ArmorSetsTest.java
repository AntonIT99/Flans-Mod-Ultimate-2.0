package com.flansmodultimate.common.creative;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArmorSetsTest
{
    private static final int HEAD = 0;
    private static final int CHEST = 1;
    private static final int LEGS = 2;
    private static final int FEET = 3;

    private static ArmorSets.Piece<String> piece(String id, String name, int slot)
    {
        return new ArmorSets.Piece<>(id, id, name, slot);
    }

    @Test
    void shortNamesMakeSetsFromHeadToFeet()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("clone41Armor", "A", CHEST), piece("clone41Boots", "B", FEET), piece("clone41Helmet", "C", HEAD), piece("clone41iiArmor", "D", CHEST),
            piece("clone41iiHelmet", "E", HEAD), piece("clone41Pants", "F", LEGS));
        assertEquals(List.of(List.of("clone41Helmet", "clone41Armor", "clone41Pants", "clone41Boots"), List.of("clone41iiHelmet", "clone41iiArmor")), ArmorSets.find(pieces, List.of()));
    }

    @Test
    void displayNamesHelpWhereShortNamesDoNot()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("x1", "Royal Guard Helmet", HEAD), piece("x2", "Royal Guard (Coat)", CHEST), piece("x3", "Balaclava", HEAD));
        assertEquals(List.of(List.of("x1", "x2")), ArmorSets.find(pieces, List.of()));
    }

    @Test
    void severalPiecesForOneSlotAreNeverInOneSet()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("a1", "Guard Cap", HEAD), piece("a2", "Guard Helmet", HEAD), piece("a3", "Guard Tunic", CHEST));
        assertEquals(List.of(List.of("a1", "a3")), ArmorSets.find(pieces, List.of()));
    }

    @Test
    void classesCompleteAndJoinSets()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("emperorHood", "Emperor Hood", HEAD), piece("emperorArmor", "Emperor Robe", CHEST), piece("lowerPants", "Lower Robe", LEGS),
            piece("lowerBoots", "Emperor Boots", FEET), piece("scoutHelmet", "Scout Helmet", HEAD), piece("greatcoat", "Overcoat", CHEST));
        assertEquals(List.of(List.of("emperorHood", "emperorArmor", "lowerPants", "lowerBoots"), List.of("scoutHelmet", "greatcoat")),
            ArmorSets.find(pieces, List.of(List.of("emperorHood", "emperorArmor", "lowerPants", "lowerBoots"), List.of("scoutHelmet", "greatcoat"))));
    }

    @Test
    void anOutfitDoesNotTearAnotherSetApart()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("cloneHelmet", "A", HEAD), piece("cloneArmor", "B", CHEST), piece("clonePants", "C", LEGS), piece("codyHelmet", "D", HEAD), piece("codyArmor", "E", CHEST));
        assertEquals(List.of(List.of("cloneHelmet", "cloneArmor", "clonePants"), List.of("codyHelmet", "codyArmor")),
            ArmorSets.find(pieces, List.of(List.of("codyHelmet", "codyArmor", "clonePants"))));
    }
}
