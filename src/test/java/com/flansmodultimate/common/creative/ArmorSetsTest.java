package com.flansmodultimate.common.creative;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmorSetsTest
{
    private static final int HEAD = 0;
    private static final int CHEST = 1;
    private static final int LEGS = 2;
    private static final int FEET = 3;

    private static ArmorSets.Piece<String> piece(String id, String name, int slot)
    {
        return new ArmorSets.Piece<>(id, id, name, slot, false);
    }

    private static List<List<String>> shown(List<ArmorSets.Piece<String>> pieces, List<List<String>> outfits)
    {
        return ArmorSets.find(pieces, outfits).stream().map(ArmorSets.ArmorSet::shown).toList();
    }

    @Test
    void shortNamesMakeSetsFromHeadToFeet()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("clone41Armor", "A", CHEST), piece("clone41Boots", "B", FEET), piece("clone41Helmet", "C", HEAD), piece("clone41iiArmor", "D", CHEST),
            piece("clone41iiHelmet", "E", HEAD), piece("clone41Pants", "F", LEGS));
        assertEquals(List.of(List.of("clone41Helmet", "clone41Armor", "clone41Pants", "clone41Boots"), List.of("clone41iiHelmet", "clone41iiArmor")), shown(pieces, List.of()));
    }

    @Test
    void displayNamesHelpWhereShortNamesDoNot()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("x1", "Royal Guard Helmet", HEAD), piece("x2", "Royal Guard (Coat)", CHEST), piece("x3", "Balaclava", HEAD));
        assertEquals(List.of(List.of("x1", "x2")), shown(pieces, List.of()));
    }

    @Test
    void severalPiecesForOneSlotAreNeverInOneSet()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("a1", "Guard Cap", HEAD), piece("a2", "Guard Helmet", HEAD), piece("a3", "Guard Tunic", CHEST));
        assertEquals(List.of(List.of("a1", "a3")), shown(pieces, List.of()));
    }

    @Test
    void displayNamesCompleteAndJoinSetsFoundByShortNames()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("jediHelmet", "Jedi Helmet", HEAD), piece("jediBoots", "Jedi Boots", FEET), piece("pack_jediCoat", "Jedi Coat", CHEST),
            piece("pack_jediPants", "Jedi Pants", LEGS), piece("sithHelmet", "Sith Helmet", HEAD), piece("sithPants", "Sith Pants", LEGS), piece("sithTop", "Sith Robe", CHEST));
        assertEquals(List.of(List.of("jediHelmet", "pack_jediCoat", "pack_jediPants", "jediBoots"), List.of("sithHelmet", "sithTop", "sithPants")), shown(pieces, List.of()));
    }

    @Test
    void setsOfTheSameNameStayApartWhenTheyNeedTheSameSlots()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("rebelHelmet", "Rebel Helmet", HEAD), piece("rebelPants", "Rebel Pants", LEGS), piece("snowrebelHelmet", "Rebel Helmet", HEAD),
            piece("snowrebelPants", "Rebel Pants", LEGS), piece("rebelTop", "Rebel Coat", CHEST), piece("snowrebelTop", "Rebel Coat", CHEST));
        assertEquals(List.of(List.of("rebelHelmet", "rebelTop", "rebelPants"), List.of("snowrebelHelmet", "snowrebelTop", "snowrebelPants")), shown(pieces, List.of()));
    }

    @Test
    void classesCompleteAndJoinSets()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("emperorHood", "Emperor Hood", HEAD), piece("emperorArmor", "Emperor Robe", CHEST), piece("lowerPants", "Lower Robe", LEGS),
            piece("lowerBoots", "Emperor Boots", FEET), piece("scoutHelmet", "Scout Helmet", HEAD), piece("greatcoat", "Overcoat", CHEST));
        assertEquals(List.of(List.of("emperorHood", "emperorArmor", "lowerPants", "lowerBoots"), List.of("scoutHelmet", "greatcoat")),
            shown(pieces, List.of(List.of("emperorHood", "emperorArmor", "lowerPants", "lowerBoots"), List.of("scoutHelmet", "greatcoat"))));
    }

    @Test
    void setsBorrowWhatTheyLackFromTheirOutfitWithoutTearingAnotherSetApart()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("cloneHelmet", "A", HEAD), piece("cloneArmor", "B", CHEST), piece("clonePants", "C", LEGS), piece("codyHelmet", "D", HEAD), piece("codyArmor", "E", CHEST));
        assertEquals(List.of(new ArmorSets.ArmorSet<>(List.of("cloneHelmet", "cloneArmor", "clonePants"), List.of("cloneHelmet", "cloneArmor", "clonePants")),
            new ArmorSets.ArmorSet<>(List.of("codyHelmet", "codyArmor"), List.of("codyHelmet", "codyArmor", "clonePants"))),
            ArmorSets.find(pieces, List.of(List.of("codyHelmet", "codyArmor", "clonePants"))));
    }

    @Test
    void aSinglePieceIsShownWithTheOutfitItBelongsTo()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("cloneHelmet", "A", HEAD), piece("cloneArmor", "B", CHEST), piece("clonePants", "C", LEGS), piece("officerHelmet", "D", HEAD), piece("fez", "E", HEAD));
        assertEquals(List.of(new ArmorSets.ArmorSet<>(List.of("cloneHelmet", "cloneArmor", "clonePants"), List.of("cloneHelmet", "cloneArmor", "clonePants")),
            new ArmorSets.ArmorSet<>(List.of("officerHelmet"), List.of("officerHelmet", "cloneArmor", "clonePants"))),
            ArmorSets.find(pieces, List.of(List.of("officerHelmet", "cloneArmor", "clonePants"))));
    }

    @Test
    void aFreePieceUsedByAnOutfitGetsOneSetOnly()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("redHelmet", "A", HEAD), piece("redArmor", "B", CHEST), piece("blueHelmet", "C", HEAD), piece("blueArmor", "D", CHEST), piece("sandals", "E", FEET));
        List<ArmorSets.ArmorSet<String>> sets = ArmorSets.find(pieces, List.of(List.of("redHelmet", "redArmor", "sandals"), List.of("blueHelmet", "blueArmor", "sandals")));
        assertEquals(List.of(List.of("blueHelmet", "blueArmor", "sandals"), List.of("redHelmet", "redArmor", "sandals")), sets.stream().map(ArmorSets.ArmorSet::shown).toList());
        assertEquals(1, sets.stream().filter(set -> set.own().contains("sandals")).count());
    }

    @Test
    void piecesWithReadyMadeVersionsAreOnlyBorrowed()
    {
        List<ArmorSets.Piece<String>> pieces = List.of(piece("pilotCap", "Pilot Cap", HEAD), piece("pilotPants", "Pilot Pants", LEGS), new ArmorSets.Piece<>("pilotTunic", "pilotTunic", "Pilot Tunic", CHEST, true));
        assertEquals(List.of(new ArmorSets.ArmorSet<>(List.of("pilotCap", "pilotPants"), List.of("pilotCap", "pilotTunic", "pilotPants"))),
            ArmorSets.find(pieces, List.of(List.of("pilotCap", "pilotTunic", "pilotPants"))));
    }

    /** About twenty times the armor of all packs together. Comparing every set with every outfit would take minutes. */
    @Test
    void manyPiecesAndOutfitsAreSortedQuickly()
    {
        int count = 30_000;
        List<ArmorSets.Piece<String>> pieces = new ArrayList<>();
        List<List<String>> outfits = new ArrayList<>();
        for (int i = 0; i < count; i++)
        {
            pieces.add(piece("unit" + i + "Helmet", "Unit " + i + " Helmet", HEAD));
            pieces.add(piece("unit" + i + "Armor", "Unit " + i + " Armor", CHEST));
            pieces.add(piece("officer" + i, "Officer Cap", HEAD));
            pieces.add(piece("pants" + i, "Old Pants", LEGS));
            outfits.add(List.of("unit" + i + "Helmet", "unit" + i + "Armor", "pants" + i, "sharedBoots"));
            outfits.add(List.of("officer" + i, "unit" + i + "Armor", "pants" + i, "sharedBoots"));
        }
        pieces.add(piece("sharedBoots", "Shared Boots", FEET));

        List<ArmorSets.ArmorSet<String>> sets = assertTimeout(Duration.ofSeconds(10), () -> ArmorSets.find(pieces, outfits));
        assertEquals(2 * count, sets.size());
        assertTrue(sets.stream().allMatch(set -> set.shown().size() == 4));
    }
}
