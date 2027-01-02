package com.wolffsmod.npcs.names;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class DroidDesignationsTest
{
    private static final List<Pattern> PATTERNS = List.of(Pattern.compile("B1-[0-9]{3,4}|[0-9]{4}|3B3-(?:[0-9]{2}|[0-9]{4})"), Pattern.compile("B1-[0-9]{3,4}|OOM-[0-9]{1,3}"),
        Pattern.compile("B2-[0-9]{4}"), Pattern.compile("BX-[0-9]{4}"), Pattern.compile("TX-[0-9]{2}|TA-[0-9]{3}"), Pattern.compile("IG-100-[0-9]{4}"), Pattern.compile("Droideka-[0-9]{4}"));

    @Test
    void differentModelFamiliesKeepTheirDisplayConventions()
    {
        for (int index = 0; index < PATTERNS.size(); index++)
            for (int gender = 0; gender <= 2; gender++)
                for (int sample = 0; sample < 100; sample++)
                {
                    String name = SoldierNames.generate(63 + index, gender);
                    assertTrue(PATTERNS.get(index).matcher(name).matches(), name);
                }
    }

    @Test
    void chameleonDroidsHaveTheirOwnDesignation()
    {
        Pattern designation = Pattern.compile("Chameleon-[0-9]{4}");
        for (int sample = 0; sample < 100; sample++)
            assertTrue(designation.matcher(SoldierNames.generate(91, 0)).matches());
    }

    @Test
    void hkDroidsHaveTheirOwnNames()
    {
        for (int sample = 0; sample < 100; sample++)
        {
            assertEquals("HK-47", SoldierNames.generate(80, 0));
            assertTrue(SoldierNames.generate(81, 0).matches("HK-51-[0-9]{4}"));
            assertTrue(SoldierNames.generate(86, 0).matches("HK-50-[0-9]{4}"));
            assertEquals("HK-55", SoldierNames.generate(87, 0));
            assertEquals("M1-4X", SoldierNames.generate(88, 0));
            assertEquals("T3-M4", SoldierNames.generate(89, 0));
        }
    }

    @Test
    void warDroidsOfTheOldRepublicEraHaveTheirOwnDesignations()
    {
        for (int sample = 0; sample < 100; sample++)
        {
            assertTrue(SoldierNames.generate(82, 0).matches("X9-[0-9]{4}"));
            assertTrue(SoldierNames.generate(83, 0).matches("IBD-[0-9]{4}"));
            assertTrue(SoldierNames.generate(84, 0).matches("SWD-[0-9]{4}"));
            assertTrue(SoldierNames.generate(85, 0).matches("ZST-[0-9]{4}"));
        }
    }
}
